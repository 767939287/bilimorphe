package app.bilimorphe

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceFragmentCompat
import app.bilimorphe.settings.SettingsFragment
import app.bilimorphe.settings.SubSettingsFragment

/**
 * 模块设置入口（LSPosed 管理器里点「模块设置」进入）。
 *
 * 内容照 1.28.6 的 XML 风格：单个 PreferenceScreen + 分组，见
 * `res/xml/bilimorphe_settings.xml`。
 *
 * 跳转不依赖 XML：`androidx.preference` 不解析 `<extra>` 标签，键到页面的映射
 * 由 [app.bilimorphe.settings.SettingsNavigator] 维护，Fragment 在
 * `onPreferenceTreeClick` 里调用它。
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, SettingsFragment())
                .commit()
        }

        // 返回/前进时按当前 Fragment 的 title 参数恢复标题，避免「标题残留」。
        supportFragmentManager.addOnBackStackChangedListener { syncTitle() }
        supportFragmentManager.executePendingTransactions()
        syncTitle()
    }

    private fun syncTitle() {
        val current = supportFragmentManager.findFragmentById(android.R.id.content)
        val title = current?.arguments?.getCharSequence(SubSettingsFragment.ARG_TITLE)
        supportActionBar?.title = title ?: getString(R.string.app_name)
    }

    /** 是否还有其他页面可回退。 */
    val canGoBack: Boolean get() = supportFragmentManager.backStackEntryCount > 0

    /** 压入一个子页。 */
    fun push(fragment: androidx.fragment.app.Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment)
            .addToBackStack(null)
            .commit()
    }

}
