package app.bilimorphe.settings

import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.bilimorphe.R

/**
 * 通用子设置页：按 arguments 里的 `page` 加载对应 XML。
 *
 * 1.23.3 的设置页布局已原样搬入 `res/xml/biliroaming_setting_*.xml`，
 * 键名与 integrations 的 `Settings` 完全一致，因此只要用户改了开关，
 * 宿主侧读到的就是同一份配置（见 [app.bilimorphe.patch.feature.IntegrationCallFeature] 等）。
 */
class SubSettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val page = arguments?.getString(ARG_PAGE)
        if (page.isNullOrEmpty()) return
        val resId = resources.getIdentifier(page, "xml", requireContext().packageName)
        if (resId != 0) {
            if (page == "biliroaming_setting_block_follow") {
                migrateFollowSelection()
                preferenceManager.sharedPreferencesName = SettingsStore.FILE
            }
            setPreferencesFromResource(resId, rootKey)
        } else {
            // 页面名写错时不白屏，给一条可诊断的提示
            preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
                addPreference(androidx.preference.Preference(requireContext()).apply {
                    title = "页面缺失：$page"
                    isEnabled = false
                })
            }
        }
    }

    private fun migrateFollowSelection() {
        val prefs = SettingsStore.of(requireContext())
        val key = SettingsKeys.BLOCK_FOLLOW_BUTTON
        val current = prefs.all[key]
        if (current is Set<*>) return
        val legacy = preferenceManager.sharedPreferences?.all?.get(key)
        val values = when {
            legacy is Set<*> -> legacy.filterIsInstance<String>().toSet()
            ((current as? Boolean) ?: (legacy as? Boolean)) == true ->
                resources.getStringArray(R.array.biliroaming_block_follow_button_values).toSet()
            else -> emptySet()
        }
        prefs.edit().putStringSet(key, values).apply()
    }

    /** 子页内的二级入口（如「显示大小」）同样走映射表。 */
    override fun onPreferenceTreeClick(preference: Preference): Boolean =
        SettingsNavigator.open(this, preference) || super.onPreferenceTreeClick(preference)

    companion object {
        const val ARG_PAGE = "page"
        const val ARG_TITLE = "title"
    }
}
