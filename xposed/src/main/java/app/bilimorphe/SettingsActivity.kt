package app.bilimorphe

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment
import app.bilimorphe.settings.SettingsFragment
import app.bilimorphe.settings.SubSettingsFragment

/**
 * 模块设置入口（LSPosed 管理器里点「模块设置」进入）。
 *
 * **布局**：使用 `res/layout/activity_settings.xml`（Toolbar + 独立容器）。
 * 不要把 Fragment 直接塞进 `android.R.id.content` —— 那样会和系统 ActionBar 重叠，
 * 表现为「列表顶到状态栏下面」且「点击被标题栏区域吃掉」。
 *
 * **跳转**：`androidx.preference` 不解析 `<extra>` 标签，键到页面的映射由
 * [app.bilimorphe.settings.SettingsNavigator] 维护，Fragment 在
 * `onPreferenceTreeClick` 里调用它。
 */
class SettingsActivity : AppCompatActivity() {

    private val showAppearance get() = intent.getBooleanExtra(EXTRA_SHOW_APPEARANCE, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val toolbar = findViewById<Toolbar>(R.id.settings_toolbar)
        setSupportActionBar(toolbar)
        title = getString(R.string.app_name)

        // 返回/前进时按当前 Fragment 的 title 参数恢复标题，避免「标题残留」。
        supportFragmentManager.addOnBackStackChangedListener { syncTitle() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsFragment().apply {
                    arguments = Bundle().apply { putBoolean(SettingsFragment.ARG_APPEARANCE, showAppearance) }
                })
                .commit()
        }
        supportFragmentManager.executePendingTransactions()
        syncTitle()
    }

    /** 是否还有其他页面可回退。 */
    val canGoBack: Boolean get() = supportFragmentManager.backStackEntryCount > 0

    /** 压入一个子页。 */
    fun push(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onSupportNavigateUp(): Boolean {
        if (canGoBack) {
            supportFragmentManager.popBackStack()
        } else {
            finish()
        }
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (canGoBack) {
            supportFragmentManager.popBackStack()
        } else {
            super.onBackPressed()
        }
    }

    private fun syncTitle() {
        val current = supportFragmentManager.findFragmentById(R.id.settings_container)
        val subTitle = current?.arguments?.getCharSequence(SubSettingsFragment.ARG_TITLE)
        title = subTitle ?: if (showAppearance) "外观设置" else getString(R.string.app_name)
        supportActionBar?.setDisplayHomeAsUpEnabled(canGoBack || showAppearance)
    }

    companion object {
        internal const val EXTRA_SHOW_APPEARANCE = "app.bilimorphe.extra.SHOW_APPEARANCE"
    }
}
