package app.bilimorphe.patch.feature

import android.app.Notification
import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.settings.ModulePrefs
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 音乐 / 直播通知样式（1.23.3 MusicNotificationPatch）。
 *
 * 两个 hook，实现都在 integrations 的 `MusicNotificationPatch`：
 *
 * 1. 「是否使用系统媒体通知样式」的云控开关（含 `ff_background_use_system_media_controls`
 *    字符串、无参返回 boolean）—— 开启功能时强制返回 true。
 * 2. 所有返回 `android.app.Notification` 的实例方法 —— 返回值交给
 *    `onCreateNotification(self, notification)` 重新组装通知布局。
 *
 * 原补丁还给 `PlaybackStateCompat` 加了自定义 action 方法（指令级注入），
 * 运行时做不到，因此这里只做样式与内容改造。
 */
object MusicNotificationFeature : Patch(
    name = "Music notification",
    description = "Rebuilds media notifications using the integrations implementation.",
    scope = ProcessScope.ALL,
) {

    private const val IMPL = "app.revanced.bilibili.patches.MusicNotificationPatch"
    private const val STYLE_FLAG = "ff_background_use_system_media_controls"
    private const val KEY = "music_notification"

    private var implClass: Class<*>? = null

    override fun applyTo(engine: PatchEngine) {
        val impl = runCatching { Class.forName(IMPL, true, javaClass.classLoader) }.getOrNull()
        if (impl == null) {
            Logger.e("[music_notification] integrations class missing", null)
            return
        }
        implClass = impl

        var hooked = 0
        val bridge = DexKitBridge.create(engine.hostApkPath)
        try {
            hooked += hookStyleFlag(engine, bridge)
            hooked += hookNotifications(engine, bridge)
        } catch (t: Throwable) {
            Logger.e("[music_notification] dexkit search failed", t)
        } finally {
            runCatching { bridge.close() }
        }
        Logger.i("[music_notification] hooked=$hooked in ${engine.processName}")
    }

    /** 强制「使用系统媒体通知样式」为 true（功能开启时）。 */
    private fun hookStyleFlag(engine: PatchEngine, bridge: DexKitBridge): Int {
        val hits = runCatching {
            bridge.findMethod {
                matcher {
                    paramCount = 0
                    returnType = "boolean"
                    usingStrings(STYLE_FLAG)
                }
            }
        }.getOrNull() ?: return 0

        var count = 0
        for (data in hits) {
            val method = runCatching { data.getMethodInstance(engine.classLoader) }.getOrNull() ?: continue
            method.isAccessible = true
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (enabled()) param.result = true
                }
            })
            count++
        }
        return count
    }

    /** 所有返回 Notification 的实例方法 → 交给 integrations 重新组装。 */
    private fun hookNotifications(engine: PatchEngine, bridge: DexKitBridge): Int {
        val hits = runCatching {
            bridge.findMethod {
                matcher {
                    returnType = "android.app.Notification"
                }
            }
        }.getOrNull() ?: return 0

        var count = 0
        for (data in hits) {
            val method = runCatching { data.getMethodInstance(engine.classLoader) }.getOrNull() ?: continue
            if (Modifier.isStatic(method.modifiers)) continue
            method.isAccessible = true
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val old = param.result as? Notification ?: return
                    if (!enabled()) return
                    val replaced = invoke(
                        "onCreateNotification",
                        arrayOf(param.thisObject, old),
                    ) as? Notification ?: return
                    if (replaced !== old) param.result = replaced
                }
            })
            count++
            Logger.i("[music_notification] hook ${method.declaringClass.name}#${method.name}")
        }
        return count
    }

    private fun enabled(): Boolean = ModulePrefs.isEnabled(KEY)

    private fun invoke(name: String, args: Array<Any?>): Any? {
        val impl = implClass ?: return null
        val method: Method = impl.declaredMethods.firstOrNull {
            it.name == name && Modifier.isStatic(it.modifiers) && it.parameterCount == args.size
        } ?: return null
        return runCatching {
            method.isAccessible = true
            method.invoke(null, *args)
        }.getOrElse {
            Logger.e("[music_notification] $name failed", it)
            null
        }
    }
}
