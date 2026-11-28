package app.bilimorphe.util

import android.content.Context
import de.robv.android.xposed.XposedBridge
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Thin logging wrapper.
 *
 * 三个出口：
 * 1. `XposedBridge.log` → logcat + LSPosed 日志页（始终可用）
 * 2. 宿主外部私有目录下的 `bilimorphe/module.log`（[attach] 之后可用）
 *
 * 落盘的意义：闪退时没有 adb 也能把日志拿出来 —— 路径是
 * `/sdcard/Android/data/tv.danmaku.bili/files/bilimorphe/module.log`
 *
 * 落盘是异步单线程追加，单文件超过 [MAX_BYTES] 会滚动成 `module.log.1`。
 * 任何写盘异常都静默吞掉：日志失败不能影响宿主。
 */
object Logger {
    private const val TAG = "BiliMorphe"
    private const val MAX_BYTES = 1L * 1024 * 1024
    private const val DIR_NAME = "bilimorphe"
    private const val FILE_NAME = "module.log"

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "bilimorphe-log").apply { isDaemon = true }
    }
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val written = AtomicLong(0)

    @Volatile
    private var logFile: File? = null

    /**
     * 绑定宿主进程的落盘位置。由 `BridgePatch` 在 `Application.attachBaseContext` 后调用。
     *
     * 用 `getExternalFilesDir` 而不是 `filesDir`：前者在 `/sdcard/Android/data/...`，
     * 用户用文件管理器或电脑就能直接取；后者在 `/data/data/...`，非 root 取不到。
     */
    fun attach(context: Context) {
        runCatching {
            val dir = File(context.getExternalFilesDir(null), DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, FILE_NAME)
            logFile = file
            written.set(file.length())
            file.appendText("\n===== session ${timeFormat.format(Date())} =====\n")
        }.onFailure { XposedBridge.log("$TAG: log file unavailable: $it") }
    }

    fun i(message: String) {
        XposedBridge.log("$TAG: $message")
        write("I", message, null)
    }

    fun e(message: String, throwable: Throwable? = null) {
        XposedBridge.log("$TAG: $message")
        if (throwable != null) {
            XposedBridge.log(throwable)
        }
        write("E", message, throwable)
    }

    private fun write(level: String, message: String, throwable: Throwable?) {
        val file = logFile ?: return
        val line = buildString {
            append(timeFormat.format(Date()))
            append(' ').append(level).append(' ').append(message).append('\n')
            if (throwable != null) {
                append(throwable.stackTraceToString()).append('\n')
            }
        }
        runCatching {
            executor.execute {
                runCatching {
                    if (written.get() + line.length > MAX_BYTES) roll(file)
                    file.appendText(line)
                    written.addAndGet(line.length.toLong())
                }
            }
        }
    }

    private fun roll(file: File) {
        val backup = File(file.parentFile, "$FILE_NAME.1")
        runCatching { if (backup.exists()) backup.delete() }
        runCatching { file.renameTo(backup) }
        written.set(0)
    }
}
