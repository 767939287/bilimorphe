package app.bilimorphe.patch.feature

import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.settings.ModulePrefs
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 切换深色模式前的二次确认（1.23.3 DarkSwitchPatch）。
 *
 * 原补丁往 `HomeUserCenterFragment` 的切换方法里插了一段「跟随时系统深色时弹提示」。
 * 运行时等价做法：hook 该方法的 before，先拦下来，弹确认框；
 *
 * - 确认 → 用原方法重放一次（[XposedBridge.invokeOriginalMethod]），不再触发本 hook；
 * - 取消 → 保持拦截（这次切换被吞掉）。
 *
 * 只在「要打开深色」时提示（参数为 true），避免切回浅色也弹。
 */
object DarkSwitchFeature : Patch(
    name = "Dark switch tips",
    description = "Asks for confirmation before switching to dark mode.",
    scope = ProcessScope.MAIN_ONLY,
) {

    private const val KEY = "switch_dark_dialog"
    private const val TARGET = "tv.danmaku.bili.ui.main2.mine.HomeUserCenterFragment"

    private val replaying = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun applyTo(engine: PatchEngine) {
        val method = locate(engine)
        if (method == null) {
            Logger.i("[dark_switch] target method not found")
            return
        }
        Logger.i("[dark_switch] hooked ${method.declaringClass.name}#${method.name}")

        XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (replaying.get()) return
                if (!ModulePrefs.isEnabled(KEY)) return

                val enableDark = param.args.getOrNull(0) as? Boolean ?: return
                if (!enableDark) return

                val self = param.thisObject ?: return
                val args = param.args.copyOf()
                val context = contextOf(self) ?: return

                // 先吞掉这次调用，等用户在对话框里做决定。
                param.result = defaultValueOf(method.returnType)
                mainHandler.post {
                    runCatching { showDialog(context, method, self, args) }
                        .onFailure { Logger.e("[dark_switch] dialog failed", it) }
                }
            }
        })
    }

    private fun showDialog(context: android.content.Context, method: Method, self: Any, args: Array<Any?>) {
        val res = context.resources
        val pkg = context.packageName
        val styleId = res.getIdentifier("AppTheme.Dialog.Alert", "style", pkg)
        val builder = if (styleId > 0) AlertDialog.Builder(context, styleId)
        else AlertDialog.Builder(context)

        val titleId = res.getIdentifier("bili_switch_dark_tips", "string", pkg)
        val message = if (titleId > 0) res.getString(titleId)
        else "开启深色模式后，部分页面需要重新进入才会生效。是否继续？"

        val ok = android.R.string.ok
        val cancel = android.R.string.cancel
        builder.setMessage(message)
            .setNegativeButton(cancel, null)
            .setPositiveButton(ok) { _, _ ->
                runCatching {
                    replaying.set(true)
                    XposedBridge.invokeOriginalMethod(method, self, args)
                }.onFailure { Logger.e("[dark_switch] replay failed", it) }
                    .also { replaying.set(false) }
            }
        runCatching { builder.show() }
    }

    /** DexKit：类名 + `(Z)` + "default" 字符串；找不到就退回任意 `(Z)` 方法。 */
    private fun locate(engine: PatchEngine): Method? {
        val bridge = DexKitBridge.create(engine.hostApkPath)
        try {
            val strict = runCatching {
                bridge.findMethod {
                    matcher {
                        declaredClass = TARGET
                        paramCount = 1
                        paramTypes = listOf("Z")
                        usingStrings("default")
                    }
                }
            }.getOrNull()
            val data = strict?.firstOrNull()
                ?: runCatching {
                    bridge.findMethod {
                        matcher {
                            declaredClass = TARGET
                            paramCount = 1
                            paramTypes = listOf("Z")
                        }
                    }.firstOrNull()
                }.getOrNull()
                ?: return null
            return runCatching { data.getMethodInstance(engine.classLoader) }.getOrNull()
        } finally {
            runCatching { bridge.close() }
        }
    }

    private fun contextOf(self: Any): android.content.Context? {
        runCatching {
            val m = self.javaClass.methods.firstOrNull { it.name == "getContext" && it.parameterCount == 0 }
            (m?.invoke(self) as? android.content.Context)?.let { return it }
        }
        runCatching {
            val m = self.javaClass.methods.firstOrNull { it.name == "getActivity" && it.parameterCount == 0 }
            (m?.invoke(self) as? android.content.Context)?.let { return it }
        }
        return self as? android.content.Context
    }

    private fun defaultValueOf(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Character.TYPE -> ' '
        else -> null
    }
}
