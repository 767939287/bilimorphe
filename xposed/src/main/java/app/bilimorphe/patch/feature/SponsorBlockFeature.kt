package app.bilimorphe.patch.feature

import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.settings.ModulePrefs
import app.bilimorphe.settings.SettingsKeys
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 空降助手。
 *
 * BiliRoamingX 本身不实现跳过逻辑（它只是引导用户安装独立的
 * BilibiliSponsorBlock 应用），这里直接在进程内完成：
 *
 * 1. 从播放地址请求里提取 bvid；
 * 2. 向 bsbsb.top 拉取观众标注的片段（与 SponsorBlock API 兼容）；
 * 3. 播放进度落入片段区间时，把进度 seek 到片段终点。
 */
object SponsorBlockFeature : Patch(
    name = "SponsorBlock",
    description = "Skips community-marked sponsor segments using bsbsb.top.",
    scope = ProcessScope.ALL,
) {
    private const val API = "https://bsbsb.top/api/skipSegments"
    private const val IJK = "tv.danmaku.ijk.media.player.IjkMediaPlayer"

    /** 当前视频的片段区间，元素为 [startMs, endMs]。 */
    @Volatile
    private var segments: List<LongArray> = emptyList()

    @Volatile
    private var currentBvid: String? = null

    /** 防止 seek 之后被立即再次命中（seek 本身也会触发进度读取）。 */
    @Volatile
    private var lastSkipAt = 0L

    @Volatile
    private var enabled = false

    /**
     * 由网络层在解析播放地址时调用，用于切换当前视频并预取片段。
     */
    fun onPlayUrl(url: String) {
        if (!url.contains("/playurl")) return
        val bvid = extractBvid(url)
        val aid = if (bvid == null) extractAid(url) else null
        if (bvid == null && aid == null) return

        val key = bvid ?: "av$aid"
        if (key == currentBvid) return

        currentBvid = key
        segments = emptyList()
        enabled = ModulePrefs.isEnabled(SettingsKeys.SPONSOR_BLOCK)
        Logger.i("[sponsor] video: $key enabled=$enabled")
        if (!enabled) return

        Thread {
            runCatching {
                val videoId = bvid ?: aid?.let { resolveBvid(it) } ?: return@runCatching
                fetch(videoId)
            }.onFailure { Logger.e("[sponsor] fetch failed: $key", it) }
        }.apply {
            isDaemon = true
            name = "bilimorphe-sponsor"
            start()
        }
    }

    private fun extractBvid(url: String): String? =
        Regex("[?&]bvid=(BV[0-9A-Za-z]+)").find(url)?.groupValues?.get(1)

    private fun extractAid(url: String): Long? =
        Regex("[?&]avid=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()

    /** 播放请求多数只带 avid，这里用官方接口换出 bvid（不依赖本地算法）。 */
    private fun resolveBvid(aid: Long): String? {
        val conn = URL("https://api.bilibili.com/x/web-interface/view?aid=$aid").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            if (conn.responseCode != 200) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(text).optJSONObject("data")?.optString("bvid")?.takeIf { it.isNotEmpty() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun fetch(bvid: String) {
        val conn = URL("$API?videoID=$bvid&categories=%5B%22sponsor%22%5D").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.setRequestProperty("User-Agent", "bilimorphe")
            if (conn.responseCode != 200) {
                Logger.i("[sponsor] no data ($bvid): HTTP ${conn.responseCode}")
                return
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            if (currentBvid != bvid) return

            val array = JSONArray(text)
            val list = ArrayList<LongArray>(array.length())
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                if (item.optString("category") != "sponsor") continue
                val action = item.optString("actionType", "skip")
                if (action != "skip" && action != "full") continue
                val segment = item.optJSONArray("segment") ?: continue
                if (segment.length() < 2) continue
                list += longArrayOf(
                    (segment.getDouble(0) * 1000).toLong(),
                    (segment.getDouble(1) * 1000).toLong(),
                )
            }
            segments = list
            Logger.i("[sponsor] $bvid -> ${list.size} segments")
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    override fun applyTo(engine: PatchEngine) {
        val player = XposedHelpers.findClassIfExists(IJK, engine.classLoader) ?: run {
            Logger.i("[sponsor] IjkMediaPlayer absent in ${engine.processName}")
            return
        }

        // 用户拖动进度条时不打断（否则会在片段内反复回弹）。
        XposedBridge.hookAllMethods(player, "seekTo", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                lastSkipAt = System.currentTimeMillis()
            }
        })

        XposedBridge.hookAllMethods(player, "getCurrentPosition", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val position = param.result as? Long ?: return
                val target = findSegmentEnd(position) ?: return
                if (System.currentTimeMillis() - lastSkipAt < 1500) return

                lastSkipAt = System.currentTimeMillis()
                Logger.i("[sponsor] skip ${position}ms -> ${target}ms")
                runCatching {
                    XposedHelpers.callMethod(param.thisObject, "seekTo", target)
                }.onFailure { Logger.e("[sponsor] seek failed", it) }
            }
        })

        Logger.i("[sponsor] installed in ${engine.processName}")
    }

    /** 返回应该跳转到的毫秒位置；不在任何片段内时返回 null。 */
    private fun findSegmentEnd(positionMs: Long): Long? {
        val snapshot = segments
        if (snapshot.isEmpty()) return null
        for (segment in snapshot) {
            // 距终点不足 1 秒视为已播完，避免尾部抖动。
            if (positionMs >= segment[0] && positionMs < segment[1] - 1000) return segment[1]
        }
        return null
    }
}
