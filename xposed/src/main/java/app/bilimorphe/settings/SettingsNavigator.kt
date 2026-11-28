package app.bilimorphe.settings

import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import app.bilimorphe.SettingsActivity

/**
 * 设置页跳转表。
 *
 * **为什么不写在 XML 里**：`androidx.preference` 只认 `android:fragment`，
 * **不解析 `<extra>` 标签**（`Preference.class` 里根本没有 `"extra"` 这个字符串，
 * 只有 `mExtras` 字段）。1.23.3 的 XML 靠宿主自己的 PreferenceInflater 读 `<extra>`，
 * 搬到模块后参数全丢 → 子页拿不到 `page` → 表现为「点了标题变了、内容还是原页」。
 *
 * 因此改为：XML 只留 `android:key`，键到页面的映射由本表维护。
 */
internal object SettingsNavigator {

    /** 条目 key → 要加载的 XML 资源名。 */
    private val PAGES: Map<String, String> = mapOf(
        "about" to "biliroaming_setting_about",
        "backup" to "biliroaming_setting_backup",
        "block_follow" to "biliroaming_setting_block_follow",
        "cover_ratio" to "biliroaming_setting_cover_ratio",
        "customize_bottom" to "biliroaming_setting_customize_bottom",
        "customize_drawer" to "biliroaming_setting_customize_drawer",
        "customize_dynamic" to "biliroaming_setting_customize_dynamic",
        "customize_home" to "biliroaming_setting_customize_home",
        "customize_live_room" to "biliroaming_setting_customize_live_room",
        "customize_mine" to "biliroaming_setting_customize_mine",
        "customize_player" to "biliroaming_setting_customize_player",
        "customize_search" to "biliroaming_setting_customize_search",
        "customize_space" to "biliroaming_setting_customize_space",
        "customize_video_detail" to "biliroaming_setting_customize_video_detail",
        "display_size" to "biliroaming_setting_display_size",
        "display_size_open" to "biliroaming_setting_display_size",
        "external_downloader" to "biliroaming_setting_external_downloader",
        "filter_comment" to "biliroaming_setting_filter_comment",
        "filter_dynamic_by_type" to "biliroaming_setting_filter_dynamic_by_type",
        "filter_home" to "biliroaming_setting_filter_home",
        "filter_home_by_type" to "biliroaming_setting_filter_home_by_type",
        "filter_popular" to "biliroaming_setting_filter_popular",
        "filter_search_type" to "biliroaming_setting_filter_search_type",
        "filter_story" to "biliroaming_setting_filter_story",
        "filter_story_by_type" to "biliroaming_setting_filter_story_by_type",
        "full_screen_quality" to "biliroaming_setting_full_screen_quality",
        "full_screen_quality_mobile" to "biliroaming_setting_full_screen_quality_mobile",
        "full_screen_quality_mobile_open" to "biliroaming_setting_full_screen_quality_mobile",
        "full_screen_quality_open" to "biliroaming_setting_full_screen_quality",
        "half_screen_quality" to "biliroaming_setting_half_screen_quality",
        "half_screen_quality_open" to "biliroaming_setting_half_screen_quality",
        "home_tab" to "biliroaming_setting_home_tab",
        "live_popups" to "biliroaming_setting_live_popups",
        "misc" to "biliroaming_setting_misc",
        "module_extra_settings" to "bilimorphe_extra",
        "module_extras" to "bilimorphe_settings",
        "pegasus_cover_ratio_open" to "biliroaming_setting_cover_ratio",
        "player_version" to "biliroaming_setting_player_version",
        "purify_search_types" to "biliroaming_setting_purify_search_types",
        "space" to "biliroaming_setting_space",
        "story_ui_style" to "biliroaming_setting_story_ui_style",
        "story_ui_style_open" to "biliroaming_setting_story_ui_style",
        "subtitle_translate_server" to "biliroaming_setting_subtitle_translate_server",
        "subtitle_translate_server_open" to "biliroaming_setting_subtitle_translate_server",
        "tool" to "biliroaming_setting_tool",
        "unlock_area_limit" to "biliroaming_setting_unlock_area_limit",
        "upos" to "biliroaming_setting_upos",
        "upos_host_open" to "biliroaming_setting_upos",
        "video_detail_filter" to "biliroaming_setting_video_detail_filter",
        "video_popups" to "biliroaming_setting_video_popups",
    )

    /**
     * 处理一次点击：命中映射表就压栈跳转。
     *
     * @return true 表示已消费该点击
     */
    fun open(caller: PreferenceFragmentCompat, pref: Preference): Boolean {
        val key = pref.key ?: return false
        val page = PAGES[key] ?: return false
        val activity = caller.activity as? SettingsActivity ?: return false

        val fragment = SubSettingsFragment().apply {
            arguments = Bundle().apply {
                putString(SubSettingsFragment.ARG_PAGE, page)
                putCharSequence(SubSettingsFragment.ARG_TITLE, pref.title)
            }
        }
        activity.push(fragment)
        return true
    }
}
