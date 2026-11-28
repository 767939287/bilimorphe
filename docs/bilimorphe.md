# bilimorphe 项目文档

> B 站 LSPosed 运行时模块 · 宿主 `tv.danmaku.bili` 9.21.0 · 最后更新 2026-11-27
> 本文档是**唯一入口**，已合并原 `handover-2026-11-27.md`、`gap-audit-1.23-vs-1.28.md`、`key-diff-1.23-vs-1.28.md`。
> 数据文件见 `docs/data/`，历史文档见 `docs/archive/`。
> 想先看「装上有什么效果」请看 [`README.md`](./README.md)（通俗版），本文是技术手册。

---

## 0. 速览

| 指标 | 值 | 状态 |
|---|---|---|
| 用户功能 | **48 项** | ✅ 已实现（均未实机验证） |
| 基础设施 | 10 项 | ✅ |
| 设置开关 | **223 / 223** | ✅ 全覆盖（模块共 337 键） |
| 设置页 / 文案 | 43 页 / 574 条 | ✅ |
| 1.23.3 运行时补丁 | 25 / 47 已实现 | ⚠️ 10 项指令级注入，hook 做不到 |
| libxposed API | **102**（`minApiVersion=targetApiVersion=102`） | ✅ 已升级 |
| hook 层 API | 1 / 34 迁移到 modern | ⚠️ 其余仍用 legacy `XposedBridge` |
| APK | 7.3 MB | ✅ 可构建 |
| **实机验证** | **0 次** | ❌ 最大风险 |

一句话：**代码全通、功能全列、一次没跑。**

---

## 1. 已实现功能（48 项）

> 所有开关默认关闭。来源：`1.28` = 1.28.6 独有，`1.23` = 1.23.3 能力，`自研` = 两版都没有。

### 1.1 内容净化（8 项）

| 功能 | 设置键 | 实现 | 来源 |
|---|---|---|---|
| 屏蔽 UP 主推荐广告 | `block_up_rcmd_ads` | DexKit 定位 `getAdContent()` → 返回 null | 1.23 |
| 隐藏关注按钮 | `block_follow_button` | `getShowFollowBtn` / `getShowFollow` → false（评论+动态） | 1.23 |
| 移除「我的」页大会员横图 | `remove_vip_section` | `HomeUserCenterFragment.onResume` 后压平 `mine_vip_layout` | 1.23 |
| 直播首页去 banner | `hide_live_banner` | fastjson 出口移除 `cardType=="banner_v2"` | 1.28 |
| 直播间屏蔽信息清空 | `live_no_block` | 同上，`BiliLiveRoomInfo.blockInfo = null` | 1.28 |
| 推荐卡活动标签 | `block_activity_label` | 同上，`headLine.clearLabel()` | 1.28 |
| 关闭通用装扮 | `disable_comm_skin` | 同上，移除 `common_equip` | 1.28 |
| 直接进 UP 主空间 | `direct_owner_space` | 同上，`ab_result` 注入 `view_up_space` | 1.28 |

### 1.2 评论区（8 项）

| 功能 | 设置键 | 实现 | 来源 |
|---|---|---|---|
| 图片不折叠 | `pic_no_fold` | `ReplyInfo.parseFrom` 后清 `foldPictures`（楼中楼 2 层） | 1.28 |
| 隐藏评论搜索入口 | `block_comment_op_search` | `MainListReply.parseFrom` → `clearOperationV2()` + 移除 SEARCH 卡 | 1.28 |
| 隐藏评论评分卡 | `block_comment_rating` | 同上 → `clearEsportsGradeCard()` | 1.28 |
| 显示评论者性别 | `show_sex` | 同上 → IP 属地后追加性别 | 1.28 |
| 时间点空降 | `time_airborne` | Fragment arguments 塞 `enableTimeParser`；`seek*()` 强制 true | 1.23 |
| 保存评论图片 | — | `ImageFragment.onViewCreated` 后绑定长按保存 | 1.23 |
| 评论词搜索 URL | — | `Content.internalGetUrls` 调用前过滤 urls | 1.23 |
| 复制增强 | `comment_copy_enhance` | `CopyEnhanceFeature`：DexKit 定位菜单点击 `(Action)V` + 简介复制 `(Z,String)V` → `CopyEnhancePatch` | 1.23 |

### 1.3 播放（6 项）

| 功能 | 设置键 | 实现 | 来源 |
|---|---|---|---|
| 无损音质优先 | `prefer_lossless` | hook playurl 五个 `PlayViewReply.parseFrom` → `clearDolby()` | 1.28 |
| 清理空音轨 | `clear_audio` | 同上 → 清空 LossLessItem / Dolby | 1.28 |
| 视频默认画质 | — | 引擎规则：`PlayerSettingHelper` 取画质方法 → `getMatchedFullScreenQuality()` | 1.23 |
| 播放器 Toast 屏蔽 | — | 引擎规则：`player show toast: ` 方法 → `onShow(toast)` | 1.23 |
| 强制硬件解码 | — | hook `IIjkMediaPlayerItem$Stub$Proxy.setOptionBundle` 改 option bundle | 1.23 |
| 空降助手 | `sponsor_block` | 网络层取 bvid/avid → 拉 `bsbsb.top/api/skipSegments`；hook `IjkMediaPlayer.getCurrentPosition` → `seekTo(段尾)` | 自研 |

> 1.28.6 本身不实现跳过逻辑（只跳去装 BilibiliSponsorBlock 独立插件），此项为本项目自研。

### 1.4 界面与交互（15 项）

| 功能 | 设置键 | 实现 | 来源 |
|---|---|---|---|
| 拦截返回 | `block_back` | 直播间/详情/列表三页 `onBackPressed` 不执行原逻辑 | 1.28 |
| 返回不退出应用 | `not_suicide` | `MainActivityV2.onBackPressed` → `moveTaskToBack(true)` | 1.28 |
| 跳过激励广告页 | `skip_reward_ad` | `RewardAdDisplayActivity.onCreate` 后 `finish()` | 1.28 |
| 底栏默认 tab | `prefer_bottom_tab` | `pagebuild.a.e(Bundle)` 写入 `key_selected_bottom_tab_url` | 1.28 |
| 文本不折叠 | `text_unfold` | `EllipsizingTextView.setMaxLines` + `ReplyControl.setMaxLine` 放开 | 1.23 |
| 伪装未在多窗口 | `fake_not_in_multi_window` | hook 系统 `Activity.isInMultiWindowMode`，6 个播放页返回 false | 1.23 |
| 禁止直播自动小窗 | `forbid_live_room_auto_float` | DexKit 特征串定位小窗开关 → 强制 false | 1.23 |
| 禁止直播左滑切房 | `forbid_live_room_slide_left` | 特征 `LiveRoomTouchDispatchViewModel_slideRightToLeft` → 不执行 | 1.23 |
| 禁止直播双击 | `disable_live_room_double_click` | `onDoubleTap`（类名含 `bililive`）→ false | 1.23 |
| 禁止滑动切房 | `forbid_switch_live_room` | `LiveVerticalPagerView.setUserInputEnabled/setRoomCanScroll` → false | 1.23 |
| 自定义 DPI | `display_size` | `Activity.attachBaseContext` → `ApplicationDelegate.onActivityPreAttachBaseContext` | 1.23 |
| 关闭 ColorOS 无缝转场 | `disable_coloros_transitions` | 反射置空 `OplusViewSeamlessRemoteManager.mSeamlessThirdParty` | 1.28 |
| 旧版收藏入口 | `force_old_favorite` | fastjson 出口改写 `favourite` 的 uri | 1.28 |
| 数字格式化 | `number_format` | `HomeUserCenterFragment.Zf(AccountMine,Z)` → `NumberFormatPatch.onMineBindAccountState` | 1.23 |
| 复制 UID 去前缀 | `uid_copy_no_prefix` | hook 剪贴板 `setText`/`setPrimaryClip`，去掉 `UID:` 前缀 | 1.23 |

### 1.5 系统与配置（11 项）

| 功能 | 设置键 | 实现 | 来源 |
|---|---|---|---|
| 禁止热更新 | `disable_hot_patch` | Application.onCreate 后递归清空 `context.getDir("tribe")` | 1.28 |
| 旧版评论 | `force_old_comments` | 云控覆盖：`comment.kntr.*` 等 12 键 → false | 1.28 |
| 释放音频焦点 | `release_audio_focus` | 云控覆盖：`ff_player_audio_focus_gain` → false | 1.28 |
| 屏蔽暂停页广告 | `block_play_pause_ad` | 云控覆盖：`dd_ad_pausedpage_enable` → false | 1.28 |
| 强制平板模式 | `force_tablet_mode` | 云控覆盖：`dd_screen_adjust_xiaomi_864` → `"large"` | 1.28 |
| 青少年模式弹窗屏蔽 | — | 引擎规则：弹窗判断方法 → `disableTeenagerDialog()` | 1.23 |
| 切换深色确认 | `switch_dark_dialog` | `DarkSwitchFeature`：`HomeUserCenterFragment` 的 `(Z)` 方法 before 拦截 → AlertDialog → `invokeOriginalMethod` 重放 | 1.23 |
| 净化开屏页面 | `purify_splash` | 网络层拦 `/x/v2/splash/{brand/list,list,show}` → 回 `{"data":{}}` | 1.23 |
| 开屏样式 | `full_splash` / `custom_splash` | `SplashModeFeature`：`BrandShowInfo.getMode()` → `"full"`；开屏 Fragment 无图时 alpha=0 | 1.23 |
| 音乐通知 | `music_notification` | `MusicNotificationFeature`：系统媒体样式开关 → true；所有返回 `Notification` 的方法重塑 | 1.23 |
| AI 字幕翻译 | `ai_subtitle_translation` | `AiSubtitleFeature`：`DeviceDecision.getBoolean("ff_player_ai_language_subtitle")` → true；`DanmakuResolveParams.getRequestSubtitle()` 非直播时 → true | IL |

---

## 2. 基础设施（10 项）

| 组件 | 作用 |
|---|---|
| `StartupProbePatch` | 进程启动时打印宿主包名/版本/进程名，排查时的第一条日志 |
| `BridgePatch` | 在宿主进程内初始化 integrations 运行时（`ApplicationDelegate`/`Utils`/`CrossProcessPreferences`）；**必须最先安装** |
| `OkHttpHookPatch` | DexKit 定位宿主 `RealCall.getResponseWithInterceptorChain`，把 HTTP 收发转给 integrations；另负责净化开屏三接口 |
| `MossHookFeature` | hook `KMossServiceImp.blockingUnaryCall`，交 integrations 的 41 个 protobuf hook（区域解锁/番剧 season/弹幕/首页净化的共同底座） |
| `SettingsSyncFeature` | 启动后遍历 integrations `Settings.all`，按类型把模块设置全量回写；**缺它则所有 integrations 开关恒为默认值** |
| `SettingsEntryFeature` | 宿主 `BiliPreferencesActivity` 设置页注入「bilimorphe 模块设置」入口 |
| `IntegrationCallFeature` | 配置化接入引擎（12 种调用模式），一条规则 = 一个宿主 hook |
| `MiniPlayerProbeFeature` | 小窗/AI 探针：观测 `MiniPlayerContainer` 与 AI 判定链的调用 |
| `ModulePrefs` | 宿主进程读模块设置（`XSharedPreferences`）；提供全类型读取与 `read(key, template)` 类型安全同步 |
| `scripts/dex_index.py` | DEX 索引器，5 秒建 233 万方法索引 |

---

## 3. 设置界面

| 项 | 说明 |
|---|---|
| 页面 | 43 个（41 个原样搬自 1.23.3 + 2 个自建：模块新增页、补充页） |
| 开关 | 223 / 223 全覆盖（原为 46） |
| 文案 | 574 条中文（搬入 491 条 + 自建） |
| 入口 | 宿主设置页顶部注入 → 点击进模块设置首页 |
| 数据流 | 设置页写模块进程 prefs；宿主启动时 `SettingsSyncFeature` 全量回写 integrations `Settings`（宿主 `bili` prefs） |

---

## 4. 缺口总账：1.23.3 × 1.28.6

### 4.1 键层面：已经没有缺口

```bash
# 模块里所有设置键
grep -hoE 'android:key="[^"]+"' xposed/src/main/res/xml/*.xml | sed 's/.*="//;s/"//' | sort -u > /tmp/our_keys.txt

comm -23 <(sort -u docs/data/keys_1286.txt) /tmp/our_keys.txt   # 1.28.6 有、我们没有
comm -23 <(sort -u docs/data/keys_1233.txt) /tmp/our_keys.txt   # 1.23.3 有、我们没有
```

结果：模块共 **337 个键**。

| 侧 | 缺的键 | 性质 |
|---|---|---|
| 1.28.6（249） | 8 | `backup_category` `main_func_category` `category_search_result` `search` `reboot`（5 个分组/导航键，非功能）+ `add_thai_animation` `add_thai_movie`（泰区，不做）+ `grpc_proxies`（地区代理，不做） |
| 1.23.3（222） | 5 | 同为上述 5 个分组/导航键 |

**两版差集**（`keys_1233.txt` 222 vs `keys_1286.txt` 249）：

| 项 | 数量 | 校验 |
|---|---|---|
| 仅 1.23 有（1.28 移除/改名） | 14 | 222 = 208 + 14 ✅ |
| 仅 1.28 有（新增） | 41 | 249 = 208 + 41 ✅ |
| 两版共有 | 208 | — |

仅 1.23 有的 14 项：`add_channel`、`custom_server`（→ `grpc_proxies` 改名，均不采用）、`disable_auto_select`、`disable_auto_subscribe`、`external_downloader`、`force_hw_codec`、`fragment_external_downloader`、`old_dm_panel`、`package_name`（构建期参数）、`player_version`、`prefer_stable_cdn`、`prefs_per_app_language`、`save_th_history`（泰区）、`story_ui_style`。

仅 1.28 有的 41 项分组：AI 6 / SponsorBlock 2 / 泰区 2（不做）/ 地区代理 1（不做）/ 小窗迷你 5 / 播放 3 / 广告净化 4 / 界面外观系统 12 / 旧版回退 2 / 杂项 4。
扣除不做项后实际待补 **38 键**。

**结论：设置项不缺了，缺的是「点了开关没反应」的那部分实现。**

### 4.2 1.23.3 的 47 项运行时补丁 — 逐项裁定

口径来自 `docs/data/patch-status-1.23.3.tsv` 的 `待移植（运行时 hook）` 组。

#### 已实现（24 项）

| # | 补丁 | 设置键 | 落点 |
|---|---|---|---|
| 1 | Block up recommend ads | `block_up_rcmd_ads` | `PurifyFeature` |
| 2 | Copy enhance | `comment_copy_enhance` | `CopyEnhanceFeature` |
| 3 | Custom splash | `custom_splash` | `SplashModeFeature` |
| 4 | Disable auto select | `disable_auto_select` | `IntegrationCallFeature`（⚠️ 未验证） |
| 5 | Disable live room double click | `disable_live_room_double_click` | `LiveRoomTweaksFeature` |
| 6 | Dpi | `display_size` | `DpiFeature` |
| 7 | Dark switch | `switch_dark_dialog` | `DarkSwitchFeature` |
| 8 | Fake not in multi window mode | `fake_not_in_multi_window` | `FakeMultiWindowFeature` |
| 9 | Forbid live room auto float | `forbid_live_room_auto_float` | `LiveRoomTweaksFeature` |
| 10 | Forbid live room slide left | `forbid_live_room_slide_left` | `LiveRoomTweaksFeature` |
| 11 | Forbid switch live room | `forbid_switch_live_room` | `LiveRoomTweaksFeature` |
| 12 | Force comment time navigable | `time_airborne` | `TimeAirborneFeature` |
| 13 | Force hardware codec | `force_hw_codec` | `IntegrationCallFeature` |
| 14 | Hide follow button | `block_follow_button` | `PurifyFeature` |
| 15 | Music notification | `music_notification` | `MusicNotificationFeature` |
| 16 | Number format | `number_format` | `IntegrationCallFeature` |
| 17 | Player toast | `player_toast` | `IntegrationCallFeature` |
| 18 | Remove vip section | `remove_vip_section` | `PurifyFeature` |
| 19 | Save comment images | `save_comment_image` | `IntegrationCallFeature` |
| 20 | Splash | `purify_splash` + `full_splash` | `OkHttpHookPatch` + `SplashModeFeature` |
| 21 | Teenager mode | `disable_teenager_dialog` | `IntegrationCallFeature` |
| 22 | Text fold | `text_unfold` | `TextUnfoldFeature` |
| 23 | Uid copy no prefix | `uid_copy_no_prefix` | `UidCopyFeature` |
| 24 | Video default quality | `video_quality` | `IntegrationCallFeature` |

> `no_colorful_danmaku` 不在 47 项内（1.23.3 由 `DmSegMobile` protobuf hook 承载），
> 此前不生效是开关读不到，`SettingsSyncFeature` 已打通。

#### 有设置键、代码里没有实现（11 项）

| # | 补丁 | 设置键 | 1.28.6 参考实现 |
|---|---|---|---|
| 1 | Auto like | `auto_like` | 需定位（高成本） |
| 2 | Custom theme color | `custom_theme` | `kofua.jmr` 直读宿主私有静态 `Map`/`SparseArray` |
| 3 | Default playback speed | `default_playback_speed` | 指令级注入 |
| 4 | Drawer | `drawer` | `kofua.Dxs`/`FXjb`/`SLT` |
| 5 | Forbid auto subscribe | `disable_auto_subscribe` | 仅 1.23 有键 |
| 6 | Long press playback speed | `long_press_playback_speed` | 指令级注入 |
| 7 | Override playback speed | `playback_speed_override` | 需改列表常量 |
| 8 | Remember playback speed | `remember_playback_speed` | 需新增方法 |
| 9 | Subtitle import and save | `subtitle_import_save` | 依赖注入布局 |
| 10 | Trial quality | `trial_vip_quality` | 实为自建 UI |
| 11 | Per app language | `prefs_per_app_language` | 仅 1.23 有键（1.28 已删） |

#### 为什么这 11 项难做

它们都是**指令级注入**或**字节码结构修改**，hook 没有等价手段：

| 补丁 | 补丁实际动作 | 为何 hook 不行 |
|---|---|---|
| Custom theme color | 把宿主私有 `Map` 字段改 public 后直接 return；`oiS` 监听设置变化往 map 里**注入新主题** | ① 四个字段靠 `<clinit>` 里的 `"purple"` 定位，混淆一变就失效；② 新主题要构造 `GarbThemeColors`（私有构造器 **15+ 个颜色参数，语义未公开**）；③ `int[]` 各下标含义未知 |
| Drawer | ① `SLT` 改写 `/x/v2/account/mine` 的 `sections_v2`；② `FXjb` 把 `mine` fragment 的 View **移进 DrawerLayout**；③ `Dxs` 给 avatar 挂 `openDrawerEx` | 网络侧改写可做；但 View 树重组需真机反复调 fragment 生命周期与返回栈 |
| Default / Long press playback speed | 在 `onPrepared`、`TripleSpeedService` 内部插 `invoke-static` 改参数 | hook 只能改返回值，会干扰用户手动调速 |
| Override playback speed | 设置页 `TextView` 赋值后插指令替换速度列表 | 需在 UI 构建中间插入 |
| Remember playback speed | 给 `PlaybackStateCompat` 新增方法 | 运行时无法新增方法 |
| Subtitle import and save | 依赖注入后的布局 id 与方法 | 宿主 9.21.0 已无 `PlayerSubtitleFunctionWidget` |
| Auto like | 逻辑量大 + 需播放器事件回调 | 可做但成本高 |

#### 无独立设置键的纯行为补丁（10 项）

两版 `keys_*.txt` 均无对应键，上游是「无条件生效」的行为补丁：

| # | 补丁 | 评估 |
|---|---|---|
| 1 | Add back danmaku system font | 改弹幕引擎 font 枚举，收益低 |
| 2 | Bili adjust layout (codes) | 1.23 是构建期 + 运行时混合 |
| 3 | Enable Key mapping | 番剧播放器按键映射，场景极窄 |
| 4 | Make text selectable | 需替换 TextView，影响面大 |
| 5 | Notification icon | 图标属构建期资源 |
| 6 | Player core | 播放器内核替换，工程浩大 |
| 7 | Player gesture detector hook | 手势层通用钩子，无开关 |
| 8 | Subtitle style | 需自建字幕样式 UI |
| 9 | Upgrade | 更新检查，LSPosed 场景无意义 |
| 10 | ~~Webview~~ | ✅ **已实现**：不替换 WebView，只在 `setWebViewClient` 套一层注入 JS 桥（皮肤选择 / 笔记页存图） |
| 11 | tv.danmaku.bili（字幕按钮） | 同 SubtitleImportSave 按钮入口 |

#### 确认不可行（1 项）

| 补丁 | 原因 |
|---|---|
| Play url | 依赖 `IjkMediaAsset$MediaSegment$Builder`，国内版 9.20/9.21 无此类 |

#### 汇总

| 口径 | 数量 |
|---|---|
| 1.23.3 运行时补丁 | 47 |
| ├ 已实现 | 25 |
| ├ 有键无实现 | 11 |
| ├ 无键纯行为 | 10 |
| └ 确认不可行 | 1 |

### 4.3 1.28.6 独有能力缺口

| 能力 | 键 | 当前状态 |
|---|---|---|
| AI 字幕翻译 | `ai_subtitle_translation` | ✅ **已实现**（`AiSubtitleFeature`）：只解锁客户端资格，语言轨与翻译仍由 B 站服务端完成 —— 做法来自 Bilibili_Innocent_Lab 的 `PlayerAiSubtitleFeatureInstaller` 两处闸门 |
| AI 视频过滤 | `ai_video_filter_enabled` `ai_video_filter_prompt` `ai_config` | ⚠️ 仅探针。IL 的实现有 1583 行（详情页 `UgcIntroduction.neutral` 声明文案判定 + 首页 `creation_tags` 含 `aigc` 启发式 + 补位跳转），属独立工程 |
| 小窗 / 迷你播放 | `always_mini_play` `mini_danmaku` `mini_follow_full` `mini_subtitle` | ⚠️ 仅探针。1.28.6 侧是**渲染层改造**（`kofua.eGI` 在 Canvas 上手绘弹幕、`UBeb` 1279 行的迷你播放器主体），风险与工作量都远超普通 hook |

---

## 5. 未完成与技术障碍

### 5.1 ❌ 零实机验证（最大风险）

只验证到「编译通过 + 类进包」。以下全部未知：hook 是否命中、DexKit 定位耗时、跨进程读设置、解锁链路能否真拿到 playurl。

**实机日志前缀**：`[sponsor]`、`[moss]`、`[integration_call]`、`[probe:*]`、`[settings_sync]`、`[settings_entry]`、`[copy_enhance]`、`[splash_mode]`、`[music_notification]`、`[dark_switch]`、`splash purified`

### 5.2 ❌ 运行时理论做不到

| 项 | 原因 |
|---|---|
| 字幕导入保存 | `PlayerSubtitleFunctionWidget` 在 9.21.0 已不存在；且依赖 1.23.3 注入的布局 id |
| 完全寄生设置页 | Fragment 须继承宿主 `BasePreferenceFragment`（编译期无此类），宿主强转必失败 |
| App icon / Keep data / Play manifest / Inject DocumentsProvider / Append signature | Manifest / 资源 / 签名层面 |
| MultiMethodBytecodePatch / Anti RecyclerView obfuscation | 构建期字节码机制 |

### 5.3 ⬜ 完全没碰

| 项 | 说明 |
|---|---|
| **1.23.3 的 207 项重合功能** | 原计划靠 IL 基座，决定不用后全部回归自研，未触及 |
| 多进程 | ✅ **已修复**：改为 `ProcessScope` 三档（`ALL`/`MAIN_ONLY`/`SUB_ONLY`）；`SettingsEntryFeature`、`SettingsSyncFeature`、`SplashModeFeature`、`DarkSwitchFeature` 为主进程专属 |

**多进程修复带来的新风险**：DexKit 2.3.0 无缓存目录参数，每个进程独立做全量 dex 查询 → **冷启动可能变慢**。需实机测启动耗时，必要时自己做结果文件缓存（`context.cacheDir`）。

### 5.4 三个已知技术障碍

**① 1.23.3 开源备份缺运行时方法**

`LiveRoomPatch.onDoubleTap`、`TrialQualityPatch.onBindOnline`、`TextFoldPatch.*` 等**只有注入点、没有方法定义**。这份备份来自作者闭源后的社区 fork，不完整。影响：约 20 项无法「照着改写」，只能按行为语义自研或实机反推。

**② 1.23.3 字符串特征与 9.21.0 不一致**

| 原特征 | 9.21.0 实际 |
|---|---|
| `player show toast:` | `player show toast: `（尾随空格） |
| `enable-decoder-switch` + `enable-use-https-when-forbidden` | 前者改名，后者仍在 |
| `player.player.gesture.rotate.player` | `player.player.gesture.brightness.player` |

已救回 PlayerToast 与 HwCodec；同法（前缀模糊匹配）适用于剩余项。

**③ 完全寄生设置页做不到**

1.23.3 用 `extra:key:fragment` 指向自己的 Fragment，运行时不可行：我们的 Fragment 必须继承宿主 `BasePreferenceFragment`（编译期没有该类）；宿主会强转 Fragment 类型，模块自带 androidx 副本必失败；除非引入 DexMaker 运行时生成子类。现状是「入口寄生 + 跳转模块 Activity」。

### 5.5 ⚠️ 技术债：legacy hook API 待迁移

**现状**：模块入口已用 libxposed **API 102**（`XposedModule.onPackageReady`），但 hook 内部
仍大量使用 legacy `de.robv.android.xposed.XposedBridge`。两者可在同一进程共存（LSPosed 同时
提供两套），已在 `StartupProbePatch` 上验证新 API 可用。

**规模**：36 个文件、55 处 `XposedBridge.` 调用。

**迁移对照**：

| legacy | modern（libxposed 102） |
|---|---|
| `XposedBridge.hookMethod(m, object : XC_MethodHook { before/after })` | `module.hook(m).intercept { chain -> val r = chain.proceed(); …; r }` |
| `param.thisObject` / `param.args` | `chain.thisObject` / `chain.args` |
| `param.result = x`（after） | 直接返回 `x` |
| `param.result = null`（before 跳过） | `chain.proceedWith(result)` 或直接返回 |
| `XposedBridge.invokeOriginalMethod(m, self, args)` | 在同一 `intercept` 内 `chain.proceed()`（需重入标志） |
| `XposedHelpers.findClass(name, loader)` | `Class.forName(name, false, loader)`（多数已如此） |
| `XposedHelpers.callMethod(obj, name, …)` | 普通反射 |
| `XSharedPreferences` | **无直接对应**，需另寻方案（见下） |

**难点**：

1. **`XSharedPreferences` 没有 modern 等价物**。当前 `ModulePrefs` 依赖它跨进程读模块 prefs；
   若 legacy 移除，需要改成「设置变更时通过广播/文件同步给宿主进程」。
2. `invokeOriginalMethod` **重入**语义要换成 `chain.proceed()` + 标志位，`DarkSwitchFeature`
   这类「拦下→弹窗→重放」的写法需要逐个重写。
3. 30 个 Feature 一旦迁移，**必须实机回归**，否则无法判断是迁移引入还是原有问题。

**建议节奏**：先在有设备时迁 2–3 个简单补丁验证（`StartupProbePatch` 已作为模板），
再按「无重入、无 prefs」的补丁分批推进；`XSharedPreferences` 方案确定前不要动 `ModulePrefs`。

---

## 6. 下一步（按优先级）

1. **实机验证**（唯一硬门槛）
   ```
   装 APK → LSPosed 授权 → 抓日志
   先验解锁：填 tw_server → 开「解锁番剧限制」→ 重启
              看 [settings_sync] applied=N skipped=M total=K
              看 [moss] blockingUnaryCall hooked
              → 打开地区限制番剧，看能否播放
   ```
2. **确认 `[settings_sync]` 的 covered/total**：这是所有 integrations 功能的总闸；若 covered 明显偏小，说明模块 prefs 写入名与 integrations 键名不一致
3. **剩余 11 项有键无实现**：多数是指令级注入（见 §4.2）；Drawer 的网络改写部分可先落地，UI 部分需实机
4. **1.28.6 独有能力**：AI 字幕翻译 / AI 视频过滤 / 小窗均为 probe 模式，尚未接管
5. **207 项重合功能**：需重新决策（重评 IL 基座 / 按 hook 簇分批自研）

---

## 7. 已知风险

| 风险 | 说明 |
|---|---|
| 零实机验证 | 首次上机可能大面积不生效 |
| DexKit 冷启动 | 每次进程启动都查询，可能拖慢启动 |
| hook 系统方法 | `Activity.attachBaseContext`、`isInMultiWindowMode` 影响面大 |
| `ConfigOverrideFeature` | 只拦 `ConfigManager` 两个出口，宿主换通道即失效 |
| 签名 | 换签名会导致 LSPosed 不识别，发布前需归档 keystore |
| 合规 | 对外内容避免「漫游 / roaming」；vendor 内既有字样不改 |

---

## 8. 索引

### 8.1 代码

```
xposed/src/main/java/app/bilimorphe/
├── MainHook.kt                     入口（按 ProcessScope 过滤后逐补丁安装）
├── PatchEngine.kt                  classLoader / findClass / findMethod / processName
├── patch/Patches.kt                补丁注册表（30 个）
├── patch/feature/                  30 个 Feature（48 项功能）
├── settings/SettingsKeys.kt        全部设置键常量
├── settings/ModulePrefs.kt         宿主进程读模块设置（全类型 + read 类型安全）
├── settings/SettingsFragment.kt    设置首页（索引页）
├── settings/SubSettingsFragment.kt 通用子页
└── res/xml/                        43 个设置页

scripts/dex_index.py                DEX 索引器
reference/patches-1.23.3/           1.23.3 补丁源码（只读参考，不构建）
integrations/                       1.23.3 运行时实现（41 protobuf hook + 22 patch）
```

### 8.2 全部补丁清单（注册表 30 项）

> 与 `Patches.kt` 一一对应。作用域：`ALL` = 每个进程都装，`MAIN_ONLY` = 仅主进程。

| # | 类 | 作用域 | 职责 |
|---|---|---|---|
| 1 | `StartupProbePatch` | ALL | 打印宿主包名/版本 |
| 2 | `BridgePatch` | ALL | 初始化 integrations 运行时 |
| 3 | `OkHttpHookPatch` | ALL | HTTP 桥 + 净化开屏接口 |
| 4 | `DisableHotPatchFeature` | ALL | 清空热更新目录 |
| 5 | `BlockBackFeature` | ALL | 拦截返回键 |
| 6 | `AiSubtitleFeature` | ALL | AI 字幕客户端闸门 |
| 7 | `RemoveVideoScreenshotWatermarkFeature` | ALL | 去截图水印 |
| 8 | `PicNoFoldFeature` | ALL | 评论图片不折叠 |
| 9 | `ConfigOverrideFeature` | ALL | 云控键覆盖（4 个开关） |
| 10 | `CommentTweaksFeature` | ALL | 评论卡/性别 |
| 11 | `CopyEnhanceFeature` | ALL | 复制增强（菜单+简介） |
| 12 | `LiveDataCleanupFeature` | ALL | 直播/推荐数据净化 |
| 13 | `PlayUrlTweaksFeature` | ALL | 无损/清空音轨 |
| 14 | `MainScreenTweaksFeature` | ALL | 返回不退出 + 激励广告 |
| 15 | `BottomTabFeature` | ALL | 底栏默认 tab |
| 16 | `JsonCleanupFeature` | ALL | fastjson 出口净化 |
| 17 | `ColorOsTransitionsFeature` | ALL | 关 ColorOS 转场 |
| 18 | `MiniPlayerProbeFeature` | ALL | 小窗/AI 探针 |
| 19 | `TimeAirborneFeature` | ALL | 时间点空降 |
| 20 | `PurifyFeature` | ALL | 推荐广告/关注按钮/VIP 横图 |
| 21 | `MossHookFeature` | ALL | gRPC 通道转 integrations |
| 22 | `MusicNotificationFeature` | ALL | 音乐/直播通知 |
| 23 | `IntegrationCallFeature` | ALL | 规则引擎（12 种模式） |
| 24 | `FakeMultiWindowFeature` | ALL | 伪装未在多窗口 |
| 25 | `LiveRoomTweaksFeature` | ALL | 直播 4 项防误触 |
| 26 | `TextUnfoldFeature` | ALL | 文本不折叠 |
| 27 | `SettingsSyncFeature` | MAIN_ONLY | 全量设置同步 |
| 28 | `SettingsEntryFeature` | MAIN_ONLY | 设置页入口注入 |
| 29 | `DpiFeature` | ALL | 自定义 DPI |
| 30 | `UidCopyFeature` | ALL | 复制 UID 去前缀 |
| 31 | `SplashModeFeature` | MAIN_ONLY | 开屏样式（全屏/自定义） |
| 32 | `SponsorBlockFeature` | ALL | 空降助手 |
| 33 | `DarkSwitchFeature` | MAIN_ONLY | 深色切换确认 |
| 34 | `WebViewClientFeature` | ALL | WebView JS 桥（皮肤选择 / 笔记页存图） |

> 表内 34 行 = 31 个 Feature + 3 个基础设施 Patch（`StartupProbePatch`/`BridgePatch`/`OkHttpHookPatch`）。

### 8.3 数据（`docs/data/`）

| 文件 | 说明 |
|---|---|
| `keys_1233.txt` / `keys_1286.txt` | 两版设置键清单（222 / 249） |
| `patch-status-1.23.3.tsv` | 89 补丁按「已转发 / 已有替代 / 待移植 / 构建期」分类，§4.2 的口径来源 |
| `patches-1.23.3.tsv` | 1.23.3 补丁全表（含 fingerprint） |
| `feature-map-1.28.6.tsv` | 1.28.6 的 249 键 → 混淆字段 → 反编译类映射 |
| `hook-points-verified-9.20.0.md` | 已在 9.20.0 上核对的宿主钩子点 |

### 8.4 历史（`docs/archive/`，只读）

早期路线图（`roadmap.md`、`roadmap-il-base.md`）、早期钩子清单（`hook-points.md`）、指纹验证表（`fingerprint-verify.md`）、38 键旧快照（`feature-status.md`）、分析中间产物（`patch_list.tsv`、`injected-refs.txt`、`new_classes.txt`）。
## 9. 变更记录

> 只记「做了什么、为什么、影响面」。倒序排列。每条都对应一次 git 提交。

### 2026-11-27 · 第五轮：AI 字幕翻译（`ca13eed`）

**做了什么**：新增 `AiSubtitleFeature`，两个客户端闸门。

**为什么能做**：查 `Bilibili_Innocent_Lab` 发现它的 `PlayerAiSubtitleFeatureInstaller` 只有 64 行，
注释明确写着 *"Client eligibility only. Language tracks and generation remain owned by the
official server."* —— 真正的翻译由 B 站服务器完成，客户端只要解锁两个开关。

**钩点**（均在 9.20 索引核实存在）：

| 类 | 方法 | 动作 |
|---|---|---|
| `com.bilibili.lib.dd.DeviceDecision` | `getBoolean(String, boolean)` | key = `ff_player_ai_language_subtitle` 时强制 true |
| `...Video$DanmakuResolveParams` | `getRequestSubtitle()` | `from != "live"` 且 aid/cid > 0 时强制 true |

**影响面**：所有进程；只在模块开关打开且宿主原本返回 false 时介入。

---

### 2026-11-27 · 第四轮：深色切换确认（`dcc4c15`）

**做了什么**：新增 `DarkSwitchFeature`，切深色前弹确认框。

**为什么这样做**：1.23.3 的 `DarkSwitchPatch` 注入形式是
`switchDarkMode(this, report)`，而 integrations 里那份实现要求 `listener as Fragment` 强转，
Proxy 没法同时是 Fragment —— 直接绕开 integrations，在 hook 里自己弹框。

**机制**：`before` 拦截 `HomeUserCenterFragment` 的 `(Z)` 方法 → 保存 `self`/`args` → 弹框 →
确认时 `XposedBridge.invokeOriginalMethod` 重放（`AtomicBoolean` 防重入）→ 取消则不执行。

**只在 `enableDark = true` 时提示**，切回浅色不打扰。

**定位**：DexKit `declaredClass + (Z) + usingStrings("default")`，失败时回退到同类任意 `(Z)` 方法。

---

### 2026-11-27 · 第三轮：全量设置同步 + 三项功能（`edbaf10`）

**最重要的一件事**：`SettingsSyncFeature` 取代只同步 8 个解锁键的 `AreaUnlockFeature`。

**为什么**：integrations 的 `Settings` 读的是宿主 `bili` prefs，模块设置写在模块自己的 prefs，
两边不通。此前**所有 integrations 开关都恒为默认值 false** —— `MossHookFeature` 挂的 41 个
protobuf hook（首页净化、评论净化、弹幕配色、区域解锁…）全都没真正生效。

**做法**：启动后遍历 `Settings.all`，按 `defValue` 的类型（bool/float/int/long/string/stringSet）
从模块 prefs 读取并 `save()`。只同步模块里**真实存在**的键，类型不匹配跳过 —— 避免覆盖
integrations 自己的默认值。

**同批三项功能**：

| 功能 | 类 | 钩点 |
|---|---|---|
| 复制增强 | `CopyEnhanceFeature` | DexKit：`(Action)V` 菜单点击 + `(Z,String)V` 简介复制 |
| 开屏样式 | `SplashModeFeature` | `BrandShowInfo.getMode()` + `BaseBrandSplashFragment.onViewCreated` |
| 音乐通知 | `MusicNotificationFeature` | 系统媒体样式开关 + 所有返回 `Notification` 的方法 |

`no_colorful_danmaku` 无需新代码，同步打通后 `DmSegMobile` 自然生效。

---

### 2026-11-27 · 第二轮：空降助手 + 净化开屏（`b8cc078`）

**空降助手**（`SponsorBlockFeature`）：查证 1.28.6 本身**不实现跳过逻辑**（只 `startActivity`
跳去装 BilibiliSponsorBlock 独立插件），所以自研：

1. 网络层从 playurl 取 `bvid`，只有 `avid` 时走官方 `view` 接口换出
2. 异步拉 `bsbsb.top/api/skipSegments`，过滤 `category=sponsor` 且 `actionType=skip/full`
3. hook `IjkMediaPlayer.getCurrentPosition()`，落入片段就 `seekTo(段尾)`，1.5s 冷却防回弹

**净化开屏**：`OkHttpHookPatch` 拦 `/x/v2/splash/{brand/list,list,show}`，回 `{"code":0,"data":{}}`。

---

### 2026-11-27 · 第一轮：修编译 + 多进程（`0f6ee14` 前后）

- `xposed/build.gradle.kts` 补 `alias(libs.plugins.kotlin.android)` —— 此前模块 `.kt` **从未被编译**
- 去掉 `isFirstPackage` 限制，改 `ProcessScope` 三档（`ALL`/`MAIN_ONLY`/`SUB_ONLY`）
- 设置覆盖 46 → 223 键（导入 40 个 1.23.3 设置页 XML + 491 条文案）

---

### 2026-11-27 · 第六轮：WebView JS 桥（本轮）

**做了什么**：新增 `WebViewClientFeature`。

**先澄清一个误解**：1.23.3 的 `WebViewPatch` **不是**替换 WebView 实现 —— 宿主本来就跑在系统
WebView 上。它的实际动作是把宿主所有 `WebView.setWebViewClient(client)` 调用转成
`integrations.WebViewPatch.setWebViewClient(webView, client)`，后者会：

1. `setWebContentsDebuggingEnabled(Settings.Debug())`
2. `addJavascriptInterface(hooker, "hooker")`
3. 用 `WebViewClientProxy` 包住原 client，在 `onPageFinished` 里按 URL 注入 JS：
   - `h5/mall/skin/setting` → `MutationObserver` 监听 `.module-item` 点击 → `onSelectSkin()`
   - `h5/note-app/view` → 给 `.img-preview` 挂 `contextmenu` → `saveImage()`

所以它支撑的是「自定义主题皮肤选择」与「笔记页长按存图」两个已有功能。

**钩点**：`android.webkit.WebView.setWebViewClient(WebViewClient)`（系统类，进程内可 hook），
after 转发；`ThreadLocal` 防重入（integrations 内部会重新赋值 `webViewClient`）。

**已知风险**：`addJavascriptInterface` 对该 WebView 的所有页面生效，宿主内加载第三方网页时
也会暴露 `hooker` 对象。上游即如此，本次未额外收紧。

**影响面**：所有进程；只调一次代理构造，正常浏览行为不变。

---

### 2026-11-27 · 第七轮：升级到 libxposed API 102（本轮）

**做了什么**：

1. `module.prop`：`minApiVersion/targetApiVersion` 101 → **102**
2. `PatchEngine` 增加 `module: XposedModule` 字段，补丁可通过它使用 modern API
3. `StartupProbePatch` 迁到 modern 写法，作为后续迁移模板：

```kotlin
engine.module.hook(onCreate).intercept { chain ->
    val result = chain.proceed()
    (chain.thisObject as? Application)?.let { … }
    result
}
```

**为什么现在只升声明、不整体迁移**：legacy `XposedBridge` 与 modern API 在 LSPosed 下共存，
升级 `module.prop` 不影响现有 30 个补丁；但整体迁移涉及 36 文件 / 55 处调用，且
`XSharedPreferences` 没有 modern 对应物，必须在有设备时逐批验证。维护情况记入 §5.5。

**影响面**：仅元数据与 1 个补丁；其余 hook 行为不变。

---

### 2026-11-27 · 第八轮：修设置页点击穿透 + 日志落盘（本轮）

**问题一：设置页点了没反应（"穿过标题"）**

两个根因：

1. **`android:fragment` 跳转不会自动发生**。`androidx.preference` 里只有 Activity 实现了
   `PreferenceFragmentCompat.OnPreferenceStartFragmentCallback`，点带 `android:fragment`
   的条目才会有反应。`SettingsActivity` 之前没实现 → 索引页 **42 个条目全部点不动**。
   修复：实现该回调，`replace(android.R.id.content, fragment)` + `addToBackStack`，
   并把 `<extra>` 解析出的 `pref.extras` 作为 Fragment 参数、同步 ActionBar 标题。
2. **14 个 XML 里用了宿主的自定义 Preference 类**（`RadioGroupPreference` 10 处、
   `BLRadioGroupEntrancePreference` 8 处）。这些类在模块进程里不存在 →
   `setPreferencesFromResource` 抛 `InflateException` → 整页白屏。
   修复：
   - 9 个单选组 → `ListPreference` + `biliroaming_arrays.xml` 里已有的 entries/values（功能完整保留）
   - 8 个入口项 → `Preference` + `android:fragment` + `<extra page="...">`（恢复二级跳转）
   - 1 个无 key 的孤儿单选组 → 注释掉

**问题一补充：点击某些项直接闪退**

还有两类控件在模块进程里**加载即崩**：

- `app.revanced.bilibili.widget.CheckBoxGroupPreference`（12 处，多选组）
- `app.revanced.bilibili.widget.RadioGroupEntrancePreference`（1 处，入口）

它们虽是 integrations 的类、能加载，但 `CheckBoxGroupPreference` 的**静态初始化块**就调用
`Utils.getResId("radioEntrySummaries", "attr")`，而 `Utils.context` 只在宿主进程被赋值 →
模块进程里一点击就 `ExceptionInInitializerError` → 闪退。

修复：

| 原控件 | 处数 | 换成 |
|---|---|---|
| `CheckBoxGroupPreference`（带 entries） | 10 | `MultiSelectListPreference`（entries/values 长度已逐项校验一致） |
| `CheckBoxGroupPreference`（无 entries，宿主动态生成） | 2 | 只读说明项（`showing_bottom_items` / `showing_drawer_items`） |
| `RadioGroupEntrancePreference` | 1 | `Preference` + fragment 跳转 |

**问题一二次修复：点了标题变了、内容还是原页（"UI 穿了"）**

上一版实现 `OnPreferenceStartFragmentCallback` 后标题能变，但子页内容不出现。根因：
**`androidx.preference` 不解析 `<extra>` 标签** —— 反编译 `Preference.class` 只有
`mExtras` 字段，没有 `"extra"` 字符串。1.23.3 的 XML 靠宿主自己的 PreferenceInflater
读 `<extra>`，搬到模块后 `pref.extras` 恒为 null → Fragment 拿不到 `page` → 空白，
返回时标题也不恢复 → 表现为「标题变了内容没变」。

终版方案：

1. XML 只保留 `android:key`，删掉全部 `android:fragment` 与 `<extra>`
2. 新增 `settings/SettingsNavigator.kt`：维护 **50 条** key → XML 页面名映射
   （42 条索引页 + 8 条子页二级入口）
3. `SettingsFragment` / `SubSettingsFragment` 都 override `onPreferenceTreeClick`
   → `SettingsNavigator.open(this, pref)`
4. `SettingsActivity.push(fragment)` 压栈；`OnBackStackChangedListener` 按当前
   Fragment 的 `title` 参数恢复标题，消除「标题残留」
5. 页面名写错时显示「页面缺失：xxx」而不是白屏

**问题二：闪退日志**

原本只有 `XposedBridge.log`（logcat + LSPosed 日志页）。新增**文件落盘**：

```
/sdcard/Android/data/tv.danmaku.bili/files/bilimorphe/module.log
```

`BridgePatch` 在 `attachBaseContext` 后调用 `Logger.attach(app)`，之后所有 `Logger.i/e`
同时异步追加到该文件（1 MB 滚动成 `module.log.1`）。没有 adb 也能把日志取出来。

**影响面**：仅模块自己的设置 Activity 与资源；宿主行为不变。

---

### 文档演进

| 提交 | 说明 |
|---|---|
| `0d5528b` | 归档 8 份过时文档，新建索引 |
| `e66cc3e` | 校正各节计数（47 项 / 29 Feature） |
| `baa3459` | 三份文档合并为单一 `bilimorphe.md`（591 → 388 行） |
| `b5879b6` | 新增通俗版 `README.md`（136 行，面使用者） |
| `f193c32` | 补全补丁清单（33 项）、基础设施漏项、变更记录与维护约定 |

---

## 10. 维护约定

1. **改功能必须同时改三处**：本文 §1（功能表）、§4.2（缺口裁定）、`README.md`（用户视角）
2. **数字要能对上**：§1 各节合计 = 速览「用户功能」= §4.2「已实现」+ 后续缺口
3. **新增 Feature 必须登记**：本文 §8.2 补丁清单 + `Patches.kt` 注册表
4. **本文档只记结论**：验证方法、排查步骤放 §6；历史过程放 §9
