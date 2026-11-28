package app.bilimorphe.patch.feature

import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 复制增强（1.23.3 CopyEnhancePatch）。
 *
 * 宿主侧有两个「复制」入口需要接管，实现都在 integrations 的 `CopyEnhancePatch`：
 *
 * 1. **评论菜单项点击** —— 宿主里方法签名是 `(CommentItem$MenuItem$Action) -> void`，
 *    命中 `COPY` 时改为弹出可选择/带元数据的增强对话框，原逻辑跳过。
 * 2. **视频简介复制** —— 宿主里是 `(boolean, String) -> void` 且使用 "clipboard"/"text"，```
 *    命中后同样改为增强对话框。
 *
 * 两者都由 integrations 内部按 `comment_copy` / `comment_copy_enhance` 自行判断，
 * 开关关闭时返回 false → 这里不拦截，宿主行为完全不变。
 */
object CopyEnhanceFeature : Patch(
    name = "Copy enhance",
    description = "Routes comment/desc copy actions to the enhanced copy dialog.",
    scope = ProcessScope.ALL,
) {

    private const val IMPL = "app.revanced.bilibili.patches.CopyEnhancePatch"
    private const val ACTION_TYPE = "Lcom/bilibili/app/comment3/data/model/CommentItem\$MenuItem\$Action;"

    /** `onCommentMenuItemClick` 内部会回调原方法，必须防重入。 */
    private val reentrant = ThreadLocal.withInitial { false }

    private var implClass: Class<*>? = null

    override fun applyTo(engine: PatchEngine) {
        val impl = runCatching { Class.forName(IMPL, true, javaClass.classLoader) }.getOrNull()
        if (impl == null) {
            Logger.e("[copy_enhance] integrations class missing", null)
            return
        }
        implClass = impl

        var hooked = 0
        val bridge = DexKitBridge.create(engine.hostApkPath)
        try {
            hooked += installMenuHook(engine, bridge)
            hooked += installDescHook(engine, bridge)
        } catch (t: Throwable) {
            Logger.e("[copy_enhance] dexkit search failed", t)
        } finally {
            runCatching { bridge.close() }
        }
        Logger.i("[copy_enhance] hooked=$hooked in ${engine.processName}")
    }

    /** 评论菜单项点击：`(Action) -> void`。 */
    private fun installMenuHook(engine: PatchEngine, bridge: DexKitBridge): Int {
        val hits = runCatching {
            bridge.findMethod {
                matcher {
                    paramCount = 1
                    returnType = "void"
                    paramTypes = listOf(ACTION_TYPE)
                }
            }
        }.getOrNull() ?: return 0

        var count = 0
        for (data in hits) {
            val method = runCatching { data.getMethodInstance(engine.classLoader) }.getOrNull() ?: continue
            method.isAccessible = true
            val name = method.name
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (reentrant.get()) return
                    val action = param.args.getOrNull(0) as? Enum<*> ?: return
                    if (action.name != "COPY") return
                    reentrant.set(true)
                    try {
                        val handled = invokeBoolean(
                            "onCommentMenuItemClick",
                            arrayOf(param.thisObject, action, name),
                        )
                        if (handled) param.result = null
                    } finally {
                        reentrant.set(false)
                    }
                }
            })
            count++
            Logger.i("[copy_enhance] menu hook: ${method.declaringClass.name}#$name")
        }
        return count
    }

    /** 视频简介复制：`(Z, String) -> void`，使用 "clipboard"/"text"。 */
    private fun installDescHook(engine: PatchEngine, bridge: DexKitBridge): Int {
        val hits = runCatching {
            bridge.findMethod {
                matcher {
                    paramCount = 2
                    returnType = "void"
                    paramTypes = listOf("Z", "Ljava/lang/String;")
                    usingStrings("clipboard", "text")
                }
            }
        }.getOrNull() ?: return 0

        var count = 0
        for (data in hits) {
            val method = runCatching { data.getMethodInstance(engine.classLoader) }.getOrNull() ?: continue
            method.isAccessible = true
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val isBv = param.args.getOrNull(0) as? Boolean ?: return
                    val desc = param.args.getOrNull(1) as? String ?: return
                    if (desc.isEmpty()) return
                    if (invokeBoolean("onCopyDesc", arrayOf(isBv, desc))) {
                        param.result = null
                    }
                }
            })
            count++
            Logger.i("[copy_enhance] desc hook: ${method.declaringClass.name}#${method.name}")
        }
        return count
    }

    private fun invokeBoolean(name: String, args: Array<Any?>): Boolean {
        val impl = implClass ?: return false
        val method: Method = impl.declaredMethods.firstOrNull {
            it.name == name && Modifier.isStatic(it.modifiers) && it.parameterCount == args.size
        } ?: return false
        return runCatching {
            method.isAccessible = true
            method.invoke(null, *args) as? Boolean ?: false
        }.getOrElse {
            Logger.e("[copy_enhance] $name failed", it)
            false
        }
    }
}
