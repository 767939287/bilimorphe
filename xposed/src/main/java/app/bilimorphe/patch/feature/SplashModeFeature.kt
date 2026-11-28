package app.bilimorphe.patch.feature

import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 开屏样式（1.23.3 CustomSplashPatch）。
 *
 * 两个宿主钩子，实现在 integrations 的 `SplashPatch`：
 *
 * 1. `BrandShowInfo.getMode()` —— 返回前把 mode 交给 `SplashPatch.getMode()`，
 *    开启 `full_splash` 时改成 `"full"`，宿主就会请求全屏开屏素材。
 * 2. `BaseBrandSplashFragment.onViewCreated(View, Bundle)` —— 视图建好后交给
 *    `SplashPatch.onBrandSplashFragmentViewCreated(view)`：开启 `custom_splash`
 *    且没有自定义图片时把开屏图 alpha 置 0，达到「不显示开屏广告图」的效果。
 */
object SplashModeFeature : Patch(
    name = "Splash style",
    description = "Applies full-screen / custom splash settings to the branded splash fragment.",
    scope = ProcessScope.MAIN_ONLY,
) {

    private const val IMPL = "app.revanced.bilibili.patches.SplashPatch"
    private const val SHOW_INFO = "tv.danmaku.bili.ui.splash.brand.model.BrandShowInfo"
    private const val SPLASH_FRAGMENT = "tv.danmaku.bili.ui.splash.brand.ui.BaseBrandSplashFragment"

    private var implClass: Class<*>? = null

    override fun applyTo(engine: PatchEngine) {
        val impl = runCatching { Class.forName(IMPL, true, javaClass.classLoader) }.getOrNull()
        if (impl == null) {
            Logger.e("[splash_mode] integrations class missing", null)
            return
        }
        implClass = impl

        var hooked = 0
        hooked += hookGetMode(engine)
        hooked += hookFragment(engine)
        Logger.i("[splash_mode] hooked=$hooked")
    }

    /** `BrandShowInfo.getMode(): String` —— 返回前改写。 */
    private fun hookGetMode(engine: PatchEngine): Int {
        val cls = engine.findClass(SHOW_INFO)
        if (cls == null) {
            Logger.i("[splash_mode] $SHOW_INFO missing")
            return 0
        }
        val method = runCatching { cls.getDeclaredMethod("getMode") }.getOrNull()
        if (method == null) {
            Logger.i("[splash_mode] getMode() missing")
            return 0
        }
        method.isAccessible = true
        XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val origin = param.result as? String ?: return
                param.result = invoke("getMode", arrayOf(origin)) as? String ?: origin
            }
        })
        Logger.i("[splash_mode] getMode hooked")
        return 1
    }

    /** `BaseBrandSplashFragment.onViewCreated(View, Bundle)` —— 视图建好后处理。 */
    private fun hookFragment(engine: PatchEngine): Int {
        val cls = engine.findClass(SPLASH_FRAGMENT)
        if (cls == null) {
            Logger.i("[splash_mode] $SPLASH_FRAGMENT missing")
            return 0
        }
        val methods = cls.declaredMethods.filter {
            it.name == "onViewCreated" && it.parameterCount == 2 && !Modifier.isStatic(it.modifiers)
        }
        if (methods.isEmpty()) {
            Logger.i("[splash_mode] onViewCreated missing")
            return 0
        }
        for (method in methods) {
            method.isAccessible = true
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val view = param.args.getOrNull(0) ?: return
                    invoke("onBrandSplashFragmentViewCreated", arrayOf(view))
                }
            })
        }
        Logger.i("[splash_mode] fragment hooked x${methods.size}")
        return methods.size
    }

    private fun invoke(name: String, args: Array<Any?>): Any? {
        val impl = implClass ?: return null
        val method: Method = impl.declaredMethods.firstOrNull {
            it.name == name && Modifier.isStatic(it.modifiers) && it.parameterCount == args.size
        } ?: return null
        return runCatching {
            method.isAccessible = true
            method.invoke(null, *args)
        }.getOrElse {
            Logger.e("[splash_mode] $name failed", it)
            null
        }
    }
}
