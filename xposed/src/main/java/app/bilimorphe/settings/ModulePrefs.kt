package app.bilimorphe.settings

import app.bilimorphe.util.Logger
import de.robv.android.xposed.XSharedPreferences

/**
 * 宿主进程侧读取模块设置。
 *
 * 设置页运行在模块自己的进程（`app.bilimorphe`），宿主进程需要用
 * [XSharedPreferences] 读取模块私有 SharedPreferences；LSPosed 对其有兼容实现。
 *
 * 注意：每次读取都会 `reload()`，因此开关改动在下一次读取时生效；已注册的 hook
 * 是否生效仍取决于安装时机（见各 Feature 的注释）。
 */
object ModulePrefs {

    /** 模块包名，与 `xposed/build.gradle.kts` 的 applicationId 一致。 */
    private const val MODULE_PACKAGE = "app.bilimorphe"

    private val prefs: XSharedPreferences? by lazy {
        runCatching { XSharedPreferences(MODULE_PACKAGE, SettingsStore.FILE) }
            .onSuccess { Logger.i("module prefs opened: ${SettingsStore.FILE}") }
            .onFailure { Logger.e("module prefs unavailable", it) }
            .getOrNull()
    }

    fun followSelection(): Set<String> {
        val store = prefs ?: return emptySet()
        return runCatching {
            store.reload()
            when (val value = store.all[SettingsKeys.BLOCK_FOLLOW_BUTTON]) {
                is Set<*> -> value.filterIsInstance<String>().toSet()
                true -> setOf("comment", "dynamic")
                else -> emptySet()
            }
        }.getOrDefault(emptySet())
    }

    /** 读取布尔开关；任何异常都按关闭处理（fail-open：不 hook 宿主）。 */
    fun isEnabled(key: String): Boolean = getBoolean(key, false)

    fun getBoolean(key: String, default: Boolean): Boolean {
        val p = prefs ?: return default
        return runCatching {
            p.reload()
            p.getBoolean(key, default)
        }.onFailure { Logger.e("read pref failed: $key", it) }
            .getOrDefault(default)
    }

    /** 读取字符串项（提示词、代理地址等）。 */
    fun getString(key: String, default: String = ""): String {
        val p = prefs ?: return default
        return runCatching {
            p.reload()
            p.getString(key, default) ?: default
        }.onFailure { Logger.e("read pref failed: $key", it) }
            .getOrDefault(default)
    }

    fun getInt(key: String, default: Int = 0): Int {
        val p = prefs ?: return default
        return runCatching {
            p.reload()
            p.getInt(key, default)
        }.onFailure { Logger.e("read pref failed: $key", it) }
            .getOrDefault(default)
    }

    fun getLong(key: String, default: Long = 0L): Long {
        val p = prefs ?: return default
        return runCatching {
            p.reload()
            p.getLong(key, default)
        }.onFailure { Logger.e("read pref failed: $key", it) }
            .getOrDefault(default)
    }

    fun getFloat(key: String, default: Float = 0f): Float {
        val p = prefs ?: return default
        return runCatching {
            p.reload()
            p.getFloat(key, default)
        }.onFailure { Logger.e("read pref failed: $key", it) }
            .getOrDefault(default)
    }

    fun getStringSet(key: String, default: Set<String> = emptySet()): Set<String> {
        val p = prefs ?: return default
        return runCatching {
            p.reload()
            p.getStringSet(key, default) ?: default
        }.onFailure { Logger.e("read pref failed: $key", it) }
            .getOrDefault(default)
    }

    /**
     * 模块 prefs 里是否真的写了这个键。
     *
     * 同步到 integrations 前必须先判断：模块侧没设置过的键要保留 integrations 自己的默认值，
     * 否则会把「默认开启」的功能一并关掉。
     */
    fun contains(key: String): Boolean {
        val p = prefs ?: return false
        return runCatching {
            p.reload()
            p.contains(key)
        }.getOrDefault(false)
    }

    /**
     * 按 [template] 的类型读取同类型值，**类型不匹配时返回 null**。
     *
     * 用于把模块设置同步给 integrations：模块设置页可能用 EditText 存字符串，
     * 而 integrations 期望的是 Float，这时应当跳过而不是退化成默认值。
     */
    fun read(key: String, template: Any): Any? {
        val p = prefs ?: return null
        return runCatching {
            p.reload()
            when (template) {
                is Boolean -> p.getBoolean(key, template)
                is Float -> p.getFloat(key, template)
                is Long -> p.getLong(key, template)
                is Int -> p.getInt(key, template)
                is String -> p.getString(key, template)
                is Set<*> -> p.getStringSet(key, null)
                else -> null
            }
        }.getOrNull()
    }
}
