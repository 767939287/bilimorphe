package app.bilimorphe

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.bilimorphe.settings.SettingsFragment

/**
 * 模块设置入口（LSPosed 管理器里点「模块设置」进入）。
 *
 * 内容照 1.28.6 的 XML 风格：单个 PreferenceScreen + 分组，见
 * `res/xml/bilimorphe_settings.xml`。
 *
 * **必须实现 [PreferenceFragmentCompat.OnPreferenceStartFragmentCallback]**：
 * `androidx.preference` 里 `android:fragment` 的跳转不是自动的，只有 Activity
 * 实现了该接口，点带 `android:fragment` 的条目才会有反应；否则点了完全没响应
 * （表现就是「点不中 / 穿透到标题」）。
 */
class SettingsActivity : AppCompatActivity(), PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, SettingsFragment())
                .commit()
        } else {
            supportActionBar?.title =
                savedInstanceState.getCharSequence(TITLE_KEY) ?: getString(R.string.app_name)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putCharSequence(TITLE_KEY, supportActionBar?.title)
    }

    override fun onPreferenceStartFragment(
        caller: PreferenceFragmentCompat,
        pref: Preference,
    ): Boolean {
        val className = pref.fragment ?: return false
        val fragment = runCatching {
            supportFragmentManager.fragmentFactory.instantiate(classLoader, className)
        }.getOrElse {
            Toast.makeText(this, "无法打开：$className", Toast.LENGTH_SHORT).show()
            return false
        }

        // `<extra android:name="page" android:value="xxx" />` 会被解析进 pref.extras
        fragment.arguments = pref.extras
        supportActionBar?.title = pref.title

        supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment)
            .addToBackStack(null)
            .commit()
        return true
    }

    private companion object {
        const val TITLE_KEY = "bilimorphe:title"
    }
}
