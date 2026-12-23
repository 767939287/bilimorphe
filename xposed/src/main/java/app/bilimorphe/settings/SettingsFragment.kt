package app.bilimorphe.settings

import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.bilimorphe.R

/**
 * 设置页（照 1.28.6 的 XML 组织方式）。
 *
 * 首版只提供开关与占位入口；开关值由 [SettingsStore] 落到模块私有 SharedPreferences，
 * 宿主进程通过 `RemotePreferences` / 模块进程写入后由各 FeatureInstaller 读取。
 */
class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val page = if (arguments?.getBoolean(ARG_APPEARANCE) == true) {
            R.xml.bilimorphe_appearance
        } else {
            R.xml.bilimorphe_index
        }
        setPreferencesFromResource(page, rootKey)
    }

    /** `android:fragment` / `<extra>` 在 androidx 里都不可靠，跳转统一走映射表。 */
    override fun onPreferenceTreeClick(preference: Preference): Boolean =
        SettingsNavigator.open(this, preference) || super.onPreferenceTreeClick(preference)

    companion object {
        internal const val ARG_APPEARANCE = "appearance"
    }
}
