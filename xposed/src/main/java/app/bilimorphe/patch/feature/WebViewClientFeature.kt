package app.bilimorphe.patch.feature

import android.webkit.WebView
import android.webkit.WebViewClient
import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * WebView 桥（1.23.3 WebViewPatch）。
 *
 * 注意：这个补丁**不是**替换 WebView 实现 —— 宿主本来用的就是系统 WebView。
 * 它在宿主调用 `setWebViewClient` 时套一层代理，顺带注入 JS 桥，支撑两件事：
 *
 * 1. **主题皮肤选择**：`www.bilibili.com/h5/mall/skin/setting` 页里，
 *    用 `MutationObserver` 监听 `.module-item` 点击 → 回调 `hooker.onSelectSkin()`；
 * 2. **笔记页保存图片**：`www.bilibili.com/h5/note-app/view` 页里，
 *    给 `.img-preview` 挂 `contextmenu` → 回调 `hooker.saveImage()`。
 *
 * 实现全部在 integrations 的 `app.revanced.bilibili.patches.webview.WebViewPatch`，
 * 这里只负责把 `WebView.setWebViewClient` 的调用转过去。
 *
 * 与上游一致：`addJavascriptInterface` 会对该 WebView 的所有页面生效，
 * 宿主内加载第三方网页时也会暴露 `hooker` 对象（上游即如此，此处未额外收紧）。
 */
object WebViewClientFeature : Patch(
    name = "WebView bridge",
    description = "Wraps host WebViewClients to inject the skins / note-image JS bridge.",
    scope = ProcessScope.ALL,
) {

    private const val IMPL = "app.revanced.bilibili.patches.webview.WebViewPatch"
    private const val PROXY_MARK = "WebViewClientProxy"

    /** integrations 里会重新赋值 `webViewClient`，会再次触发本 hook，必须防重入。 */
    private val reentrant = ThreadLocal.withInitial { false }

    override fun applyTo(engine: PatchEngine) {
        val impl = runCatching { Class.forName(IMPL, true, javaClass.classLoader) }.getOrNull()
        if (impl == null) {
            Logger.e("[webview] integrations class missing", null)
            return
        }
        val bridge: Method = runCatching {
            impl.getMethod("setWebViewClient", WebView::class.java, WebViewClient::class.java)
        }.getOrNull() ?: run {
            Logger.i("[webview] setWebViewClient bridge missing")
            return
        }
        if (!Modifier.isStatic(bridge.modifiers)) {
            Logger.i("[webview] bridge is not static")
            return
        }

        val webViewClass = runCatching {
            Class.forName("android.webkit.WebView", false, engine.classLoader)
        }.getOrNull() ?: run {
            Logger.i("[webview] android.webkit.WebView missing")
            return
        }
        val target = runCatching {
            webViewClass.getDeclaredMethod("setWebViewClient", WebViewClient::class.java)
        }.getOrNull() ?: run {
            Logger.i("[webview] WebView.setWebViewClient missing")
            return
        }
        target.isAccessible = true

        XposedBridge.hookMethod(target, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (reentrant.get()) return
                val view = param.thisObject as? WebView ?: return
                val client = param.args.getOrNull(0) as? WebViewClient ?: return
                if (client.javaClass.name.contains(PROXY_MARK)) return

                reentrant.set(true)
                try {
                    runCatching { bridge.invoke(null, view, client) }
                        .onFailure { Logger.e("[webview] bridge failed", it) }
                } finally {
                    reentrant.set(false)
                }
            }
        })
        Logger.i("[webview] installed in ${engine.processName}")
    }
}
