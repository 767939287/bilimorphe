package app.bilimorphe.patch.feature

import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.settings.ModulePrefs
import app.bilimorphe.settings.SettingsKeys
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Method

/**
 * AI 字幕翻译：只解锁客户端资格，翻译本身仍由 B 站服务端完成。
 *
 * 依据 Bilibili_Innocent_Lab 的 `PlayerAiSubtitleFeatureInstaller`（原文注释：
 * 「Client eligibility only. Language tracks and generation remain owned by the
 * official server.」）。两个闸门：
 *
 * 1. `com.bilibili.lib.dd.DeviceDecision.getBoolean(String, boolean)`
 *    —— 键为 `ff_player_ai_language_subtitle` 时强制返回 true；
 * 2. `tv.danmaku.biliplayerv2.service.Video$DanmakuResolveParams.getRequestSubtitle()`
 *    —— 非直播（`from != "live"`）且 avid/cid 有效时强制返回 true。
 *
 * 两者都是「本来返回 false 才改」，避免影响已经开启的账号。
 */
object AiSubtitleFeature : Patch(
    name = "AI subtitle",
    description = "Unlocks the client-side gates for AI language subtitle tracks.",
    scope = ProcessScope.ALL,
) {

    private const val DEVICE_DECISION = "com.bilibili.lib.dd.DeviceDecision"
    private const val DANMAKU_PARAMS = "tv.danmaku.biliplayerv2.service.Video\$DanmakuResolveParams"
    private const val LANGUAGE_FLAG = "ff_player_ai_language_subtitle"

    override fun applyTo(engine: PatchEngine) {
        var hooked = 0
        hooked += hookDeviceDecision(engine)
        hooked += hookRequestSubtitle(engine)
        Logger.i("[ai_subtitle] hooked=$hooked in ${engine.processName}")
    }

    /** 云控开关：`getBoolean("ff_player_ai_language_subtitle", false)` → true。 */
    private fun hookDeviceDecision(engine: PatchEngine): Int {
        val cls = engine.findClass(DEVICE_DECISION) ?: run {
            Logger.i("[ai_subtitle] $DEVICE_DECISION missing")
            return 0
        }
        val method = cls.declaredMethods.firstOrNull {
            it.name == "getBoolean" && it.parameterCount == 2 &&
                it.parameterTypes[0] == String::class.java &&
                it.parameterTypes[1] == java.lang.Boolean.TYPE
        } ?: run {
            Logger.i("[ai_subtitle] getBoolean(String,boolean) missing")
            return 0
        }
        method.isAccessible = true
        XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.throwable != null) return
                if (param.args.getOrNull(0) != LANGUAGE_FLAG) return
                if (param.result == false && enabled()) {
                    param.result = true
                    Logger.i("[ai_subtitle] gate relaxed: $LANGUAGE_FLAG")
                }
            }
        })
        return 1
    }

    /** 字幕请求开关：非直播且 aid/cid 有效时强制让宿主去要字幕。 */
    private fun hookRequestSubtitle(engine: PatchEngine): Int {
        val cls = engine.findClass(DANMAKU_PARAMS) ?: run {
            Logger.i("[ai_subtitle] $DANMAKU_PARAMS missing")
            return 0
        }
        val request = MethodOrNull(cls, "getRequestSubtitle") ?: run {
            Logger.i("[ai_subtitle] getRequestSubtitle missing")
            return 0
        }
        val from = MethodOrNull(cls, "getFrom")
        val avid = MethodOrNull(cls, "getAvid")
        val cid = MethodOrNull(cls, "getCid")

        request.isAccessible = true
        XposedBridge.hookMethod(request, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.throwable != null) return
                val self = param.thisObject ?: return
                if (!enabled()) return

                val fromValue = from?.let { runCatching { it.invoke(self) as? String }.getOrNull() }
                if (fromValue == null || fromValue == "live") return
                val aidValue = avid?.let { runCatching { it.invoke(self) as? Long ?: 0L }.getOrDefault(0L) } ?: 0L
                val cidValue = cid?.let { runCatching { it.invoke(self) as? Long ?: 0L }.getOrDefault(0L) } ?: 0L
                if (aidValue <= 0 || cidValue <= 0) return

                if (param.result == false) {
                    param.result = true
                    Logger.i("[ai_subtitle] request subtitle: from=$fromValue aid=$aidValue")
                }
            }
        })
        return 1
    }

    private fun MethodOrNull(cls: Class<*>, name: String): Method? =
        cls.declaredMethods.firstOrNull { it.name == name && it.parameterCount == 0 }

    private fun enabled(): Boolean = ModulePrefs.isEnabled(SettingsKeys.AI_SUBTITLE_TRANSLATION)
}
