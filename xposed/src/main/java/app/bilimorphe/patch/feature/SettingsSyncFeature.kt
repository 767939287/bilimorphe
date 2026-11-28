package app.bilimorphe.patch.feature

import android.app.Application
import app.bilimorphe.PatchEngine
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.settings.ModulePrefs
import app.bilimorphe.util.Logger
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Field

/**
 * 把模块设置**全量**同步给 integrations 的 `Settings`。
 *
 * 背景：integrations 里的功能实现（`DmSegMobile`、`HwCodecPatch`、`PlaybackSpeedPatch` 等）
 * 一律通过 `Settings.<Xxx>()` 读值，而 `Settings` 用的是 `CrossProcessPreferences("bili")`
 * —— 宿主进程自己的 SharedPreferences。模块设置页写的是模块私有 prefs，两边不通。
 *
 * 早期版本只同步了区域解锁的 8 个键，导致「设置页有开关、功能不生效」。这里改为遍历
 * `Settings.all` 逐项按名推断类型并回写，一次覆盖全部能力（含 1.23.3 的 23 个 patch）。
 *
 * 约束：
 * - 只同步模块 prefs 里**真实存在**的键，避免覆盖 integrations 的默认值；
 * - 类型不匹配一律跳过（编辑框存字符串、integrations 期望 Float 的情况）；
 * - 字符串值不落日志（含 access_key 等凭据）。
 */
object SettingsSyncFeature : Patch(
    name = "Settings sync",
    description = "Copies every module setting into the integrations settings store.",
    scope = ProcessScope.MAIN_ONLY,
) {

    private const val INTEGRATIONS_SETTINGS = "app.revanced.bilibili.settings.Settings"

    override fun applyTo(engine: PatchEngine) {
        val settingsClass = runCatching {
            Class.forName(INTEGRATIONS_SETTINGS, true, SettingsSyncFeature::class.java.classLoader)
        }.getOrNull()
        if (settingsClass == null) {
            Logger.e("[settings_sync] integrations Settings missing", null)
            return
        }

        val appClass = engine.findClass(engine.hostClassName)
        val onCreate = runCatching { appClass?.getMethod("onCreate") }.getOrNull()
        if (onCreate == null) {
            Logger.i("[settings_sync] Application.onCreate not found")
            return
        }

        XposedBridge.hookMethod(onCreate, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.thisObject !is Application) return
                runCatching { syncAll(settingsClass) }
                    .onFailure { Logger.e("[settings_sync] sync failed", it) }
            }
        })
        Logger.i("[settings_sync] armed")
    }

    private fun syncAll(settingsClass: Class<*>) {
        val all = runCatching { collectSettings(settingsClass) }.getOrNull()
        if (all.isNullOrEmpty()) {
            Logger.e("[settings_sync] cannot enumerate integrations settings", null)
            return
        }

        var applied = 0
        var skipped = 0
        for (setting in all) {
            val item = setting ?: continue
            val key = readField(item, "key") as? String ?: continue
            val defValue = readField(item, "defValue") ?: continue
            if (!ModulePrefs.contains(key)) {
                skipped++
                continue
            }
            val value = ModulePrefs.read(key, defValue) ?: run {
                skipped++
                null
            } ?: continue
            if (writeSetting(item, value)) applied++
        }
        Logger.i("[settings_sync] applied=$applied skipped=$skipped total=${all.size}")
    }

    /** `Settings.Companion.getAll()` → `Set<Setting<*>>`。 */
    private fun collectSettings(settingsClass: Class<*>): Set<*>? {
        val companionField = settingsClass.getField("Companion")
        val companion = companionField.get(null) ?: return null
        val all = companion.javaClass.getMethod("getAll").invoke(companion)
        return all as? Set<*>
    }

    private fun readField(target: Any, name: String): Any? =
        runCatching {
            var cls: Class<*>? = target.javaClass
            while (cls != null) {
                val field: Field? = cls.declaredFields.firstOrNull { it.name == name }
                if (field != null) {
                    field.isAccessible = true
                    return field.get(target)
                }
                cls = cls.superclass
            }
            null
        }.getOrNull()

    private fun writeSetting(setting: Any?, value: Any): Boolean {
        if (setting == null) return false
        val save = setting.javaClass.methods.firstOrNull {
            it.name == "save" && it.parameterCount == 1
        } ?: return false
        return runCatching {
            save.invoke(setting, value)
            true
        }.getOrElse {
            Logger.e("[settings_sync] save failed", it)
            false
        }
    }
}
