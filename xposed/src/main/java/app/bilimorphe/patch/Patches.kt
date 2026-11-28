package app.bilimorphe.patch

import app.bilimorphe.patch.feature.AiSubtitleFeature
import app.bilimorphe.patch.feature.BlockBackFeature
import app.bilimorphe.patch.feature.BottomTabFeature
import app.bilimorphe.patch.feature.ColorOsTransitionsFeature
import app.bilimorphe.patch.feature.CommentTweaksFeature
import app.bilimorphe.patch.feature.ConfigOverrideFeature
import app.bilimorphe.patch.feature.CopyEnhanceFeature
import app.bilimorphe.patch.feature.DarkSwitchFeature
import app.bilimorphe.patch.feature.DisableHotPatchFeature
import app.bilimorphe.patch.feature.DpiFeature
import app.bilimorphe.patch.feature.FakeMultiWindowFeature
import app.bilimorphe.patch.feature.IntegrationCallFeature
import app.bilimorphe.patch.feature.JsonCleanupFeature
import app.bilimorphe.patch.feature.LiveDataCleanupFeature
import app.bilimorphe.patch.feature.LiveRoomTweaksFeature
import app.bilimorphe.patch.feature.MainScreenTweaksFeature
import app.bilimorphe.patch.feature.MiniPlayerProbeFeature
import app.bilimorphe.patch.feature.MossHookFeature
import app.bilimorphe.patch.feature.MusicNotificationFeature
import app.bilimorphe.patch.feature.PicNoFoldFeature
import app.bilimorphe.patch.feature.PlayUrlTweaksFeature
import app.bilimorphe.patch.feature.PurifyFeature
import app.bilimorphe.patch.feature.SettingsEntryFeature
import app.bilimorphe.patch.feature.SettingsSyncFeature
import app.bilimorphe.patch.feature.RemoveVideoScreenshotWatermarkFeature
import app.bilimorphe.patch.feature.SplashModeFeature
import app.bilimorphe.patch.feature.SponsorBlockFeature
import app.bilimorphe.patch.feature.TextUnfoldFeature
import app.bilimorphe.patch.feature.TimeAirborneFeature
import app.bilimorphe.patch.feature.UidCopyFeature
import app.bilimorphe.patch.feature.WebViewClientFeature

/**
 * Patch registry. The order matters: the bridge patch must run first so the
 * integrations runtime is ready before network hooks are installed.
 */
object Patches {
    const val TARGET_PACKAGE = "tv.danmaku.bili"

    private val patches: List<Patch> = listOf(
        StartupProbePatch,
        BridgePatch,
        OkHttpHookPatch,
        DisableHotPatchFeature,
        DarkSwitchFeature,
        BlockBackFeature,
        AiSubtitleFeature,
        RemoveVideoScreenshotWatermarkFeature,
        PicNoFoldFeature,
        ConfigOverrideFeature,
        CommentTweaksFeature,
        CopyEnhanceFeature,
        LiveDataCleanupFeature,
        PlayUrlTweaksFeature,
        MainScreenTweaksFeature,
        BottomTabFeature,
        JsonCleanupFeature,
        ColorOsTransitionsFeature,
        MiniPlayerProbeFeature,
        TimeAirborneFeature,
        PurifyFeature,
        MossHookFeature,
        MusicNotificationFeature,
        IntegrationCallFeature,
        FakeMultiWindowFeature,
        LiveRoomTweaksFeature,
        TextUnfoldFeature,
        SettingsSyncFeature,
        SettingsEntryFeature,
        DpiFeature,
        UidCopyFeature,
        WebViewClientFeature,
        SplashModeFeature,
        SponsorBlockFeature,
    )

    fun forPackage(packageName: String): List<Patch>? =
        if (packageName == TARGET_PACKAGE) patches else null
}
