# 缺口总账：1.23.3 × 1.28.6 交叉核对

> 生成日期：2026-11-27
> 数据源：`docs/data/patch-status-1.23.3.tsv`（89 补丁）、`docs/data/keys_1233.txt`（222 键）、
> `docs/data/keys_1286.txt`（249 键）、模块产物 `xposed-*.apk` 的 `res/xml/*.xml`。
> 复现：见 §1 命令。

---

## 1. 键层面：已经没有缺口

```bash
# 模块里所有设置键
grep -hoE 'android:key="[^"]+"' xposed/src/main/res/xml/*.xml | sed 's/.*="//;s/"//' | sort -u > /tmp/our_keys.txt

comm -23 <(sort -u docs/data/keys_1286.txt) /tmp/our_keys.txt   # 1.28.6 有、我们没有
comm -23 <(sort -u docs/data/keys_1233.txt) /tmp/our_keys.txt   # 1.23.3 有、我们没有
```

结果：模块共 **337 个键**。

| 侧 | 缺的键 | 性质 |
|---|---|---|
| 1.28.6（249） | 8 | `backup_category` `main_func_category` `category_search_result` `search` `reboot`（5 个分组/导航键，非功能）+ `add_thai_animation` `add_thai_movie`（泰区，已决定不做）+ `grpc_proxies`（ADR-002 不做） |
| 1.23.3（222） | 5 | 同为上述 5 个分组/导航键 |

**结论：设置项不缺了，缺的是「点了开关没反应」的那部分实现。**

---

## 2. 1.23.3 的 47 项运行时补丁 — 逐项裁定

分类口径来自 `docs/data/patch-status-1.23.3.tsv` 的 `待移植（运行时 hook）` 组。

### 2.1 已实现（24 项）

> 2026-11-27 第二轮补齐：全量设置同步 + 复制增强 / 开屏样式 / 音乐通知（标 ★）。

| # | 补丁 | 设置键 | 落点 |
|---|---|---|---|
| 1 | Block up recommend ads | `block_up_rcmd_ads` | `PurifyFeature`（`getAdContent()` → null） |
| 2 | ★ Copy enhance | `comment_copy_enhance` | `CopyEnhanceFeature`（DexKit 定位菜单点击 `(Action)V` 与简介复制 `(Z,String)V`） |
| 3 | ★ Custom splash | `custom_splash` | `SplashModeFeature`（`onViewCreated` → 无自定义图时 alpha=0） |
| 4 | Disable auto select | `disable_auto_select` | `IntegrationCallFeature`（auto-select 规则，⚠️ 未验证） |
| 5 | Disable live room double click | `disable_live_room_double_click` | `LiveRoomTweaksFeature` |
| 6 | Dpi | `display_size` | `DpiFeature` |
| 7 | ★ Dark switch | `switch_dark_dialog` | `DarkSwitchFeature`（before 拦下 → 弹确认框 → `invokeOriginalMethod` 重放） |
| 8 | Fake not in multi window mode | `fake_not_in_multi_window` | `FakeMultiWindowFeature` |
| 9 | Forbid live room auto float | `forbid_live_room_auto_float` | `LiveRoomTweaksFeature` |
| 10 | Forbid live room slide left | `forbid_live_room_slide_left` | `LiveRoomTweaksFeature` |
| 11 | Forbid switch live room | `forbid_switch_live_room` | `LiveRoomTweaksFeature` |
| 12 | Force comment time navigable | `time_airborne` | `TimeAirborneFeature` |
| 13 | Force hardware codec | `force_hw_codec` | `IntegrationCallFeature`（hw codec 规则） |
| 14 | Hide follow button | `block_follow_button` | `PurifyFeature` |
| 15 | ★ Music notification | `music_notification` | `MusicNotificationFeature`（样式开关 + 所有返回 `Notification` 的方法） |
| 16 | Number format | `number_format` | `IntegrationCallFeature` |
| 17 | Player toast | `player_toast` | `IntegrationCallFeature` |
| 18 | Remove vip section | `remove_vip_section` | `PurifyFeature` |
| 19 | Save comment images | `save_comment_image` | `IntegrationCallFeature` |
| 20 | Splash | `purify_splash` + `full_splash` | `OkHttpHookPatch`（拦接口回空包）+ ★ `SplashModeFeature`（`getMode()` → `"full"`） |
| 21 | Teenager mode | `disable_teenager_dialog` | `IntegrationCallFeature` |
| 22 | Text fold | `text_unfold` | `TextUnfoldFeature` |
| 23 | Uid copy no prefix | `uid_copy_no_prefix` | `UidCopyFeature` |
| 24 | Video default quality | `video_quality` | `IntegrationCallFeature` |

> 另有 `no_colorful_danmaku`（**不在 47 项内**，1.23.3 由 `DmSegMobile` protobuf hook 承载）：
> 此前一直不生效的原因是开关读不到，`SettingsSyncFeature` 已打通。

### 2.2 有设置键、但代码里没有实现（11 项）— **最高优先级缺口**

判断方法：`SettingsKeys.kt` 里无对应常量，且 `grep -rl '"<键>"' xposed/src/main/java | grep -v SettingsKeys` 为 0。

> 2026-11-27 修订：`comment_copy_enhance`、`custom_splash`、`music_notification`、`switch_dark_dialog` 已实现，移入 §2.1。

| # | 补丁 | 设置键 | 两版都有键 | 1.28.6 参考实现 |
|---|---|---|---|---|
| 1 | Auto like | `auto_like` | ✅ | 需定位（高成本） |
| 2 | Custom theme color | `custom_theme` | ✅ | `kofua.jmr` 直读宿主私有静态 `Map`/`SparseArray`（❌ 见 §2.5） |
| 3 | Default playback speed | `default_playback_speed` | ✅ | 待定位（❌ 指令级注入） |
| 5 | Drawer | `drawer` | ✅ | `kofua.Dxs`/`FXjb`/`ZXc`（❌ 需 setSuperClass） |
| 8 | Forbid auto subscribe | `disable_auto_subscribe` | 仅 1.23 | — |
| 9 | Long press playback speed | `long_press_playback_speed` | ✅ | ❌ 指令级注入 |
| 10 | Override playback speed | `playback_speed_override` | ✅ | ❌ 需改列表常量 |
| 11 | Remember playback speed | `remember_playback_speed` | ✅ | ❌ 跨进程 + 播放器两端 |
| 12 | Subtitle import and save | `subtitle_import_save` | ✅ | ❌ 依赖注入布局 |
| 13 | Trial quality | `trial_vip_quality` | ✅ | ❌ 实为自建 UI |
| 14 | Per app language | `prefs_per_app_language` | 仅 1.23（1.28 已删） | — |

### 2.5 为什么「有键无实现」的剩下 11 项难做

这些补丁在 1.23.3 里用的是**指令级注入**或**字节码结构修改**，hook 做不到等价效果：

| 补丁 | 补丁实际动作 | 为何 hook 不行 |
|---|---|---|
| Custom theme color | 把宿主私有 `Map` 字段改 public 后直接 return；`jmr.getAllThemes/getColorArray/getColorIds/getThemeNames` 均直读宿主静态字段；`oiS` 监听设置变化后往这些 map 里 **注入新主题** | 技术上可反射拿字段，但 ① 四个字段靠 `<clinit>` 里的 `"purple"` 特征定位，混淆一变就失效；② 新主题需要构造 `GarbThemeColors`（私有构造器，**15+ 个颜色参数且语义未公开**）；③ 颜色数组 `int[]` 各下标含义未知，只能猜测 |
| Drawer | ① `SLT` 改写 `/x/v2/account/mine` 响应的 `sections_v2`；② `FXjb.GJbb(MainActivityV2)` 把 `mine` fragment 的 View **从原父容器移进 DrawerLayout**；③ `Dxs` 给 avatar 加点击/长按监听并 `openDrawerEx` | 网络侧改写可做（`OkHttpHookPatch` 已有能力）；但 View 树重组需要在真机上反复调 fragment 生命周期与返回栈，无设备时写出来几乎必定要改 |
| Default / Long press playback speed | 在 `onPrepared`、`TripleSpeedService` 内部插入 `invoke-static` 改参数 | hook 只能改方法返回值，无法「只在初始速度处」生效，会干扰用户手动调速 |
| Override playback speed | 在设置页 `TextView` 赋值后插指令替换速度列表 | 需在 UI 构建中间插入 |
| Remember playback speed | 需要给 `PlaybackStateCompat` 新增方法 | 运行时无法新增方法 |
| ~~Dark switch~~ | ~~`listener as Fragment` 强转 + 调 `switchDarkMode_Origin`~~ | ✅ **已绕过**：不复用 integrations，直接在 hook 里弹框并用 `invokeOriginalMethod` 重放 |
| Subtitle import and save | 依赖注入后的布局 id 与方法 | 见 §5.2（宿主已无该类） |
| Auto like | 补丁本身逻辑量大，且需播放器事件回调 | 可做但成本高，暂缓 |

### 2.3 无独立设置键的纯行为补丁（11 项）— 低价值/难做

两版 `keys_*.txt` 中均无对应键，说明上游是「无条件生效」的行为补丁。

| # | 补丁 | 评估 |
|---|---|---|
| 1 | Add back danmaku system font | 需改弹幕引擎 font 枚举，收益低 |
| 2 | Bili adjust layout (codes) | 1.23 是构建期 + 运行时混合，难 |
| 3 | Enable Key mapping | 番剧播放器按键映射，场景极窄 |
| 4 | Make text selectable | 需替换 TextView 为可选文本控件，影响面大 |
| 5 | Notification icon | 1.28 已无；图标属构建期资源 |
| 6 | Player core | 播放器内核替换，工程浩大 |
| 7 | Player gesture detector hook | 手势层通用钩子，无具体开关 |
| 8 | Subtitle style | 需自建字幕样式 UI |
| 9 | Upgrade | 更新检查，LSPosed 场景无意义 |
| 10 | Webview | 内置 WebView 定制，需注入脚本 |
| 11 | tv.danmaku.bili（字幕按钮） | 即 SubtitleImportSave 的按钮入口，同上 |

### 2.4 确认不可行（1 项）

| # | 补丁 | 原因 |
|---|---|---|
| 1 | Play url | 依赖 `IjkMediaAsset$MediaSegment$Builder`，国内版 9.20/9.21 无此类（已在 §5.2 记录） |

---

## 3. 1.28.6 独有能力的实现缺口

1.23.3 没有、只有 1.28.6 才有的 41 个键里，模块已覆盖开关，但**能力未实现**的有：

| 能力 | 键 | 当前状态 |
|---|---|---|
| AI 字幕翻译 | `ai_subtitle_translation_prompt` `category_ai_subtitle_translation` `auto_select_ai_subtitle` `auto_generate_subtitle` | ❌ 未实现 |
| AI 视频过滤 | `ai_video_filter_enabled` `ai_video_filter_prompt` `ai_config` `ai_provider_configs` | ⚠️ 仅 `MiniPlayerProbeFeature` 里的探测，无实际过滤 |
| 小窗 / 迷你播放 | `always_mini_play` `mini_danmaku` `mini_follow_full` `mini_subtitle` | ⚠️ probe 模式，未接管 `MiniPlayerContainer` |

> `no_colorful_danmaku` 已由 `SettingsSyncFeature` + `DmSegMobile` 打通，见 §2.1。

---

## 4. 汇总

| 口径 | 数量 |
|---|---|
| 1.23.3 运行时补丁 | 47 |
| ├ 已实现 | 24 |
| ├ 有键无实现 | 11 |
| ├ 无键纯行为（低价值/难） | 11 |
| └ 确认不可行 | 1 |
| — | — |
| 1.28.6 独有能力缺口 | 3 类能力（AI×2、小窗） |
| 设置键缺口 | 0（仅缺 5 个分组导航键 + 3 个已决定不做的键） |

**下一步建议顺序**（按「可做 × 用户可见」排序）：

1. `comment_copy_enhance`（Copy enhance，1.28.6 有 `kofua.Uui` 完整实现可抄）
2. `drawer`（侧栏自定义，`kofua.Dxs`/`FXjb`/`ZXc`）
3. `custom_theme`（主题色，`kofua.SLT`/`jmr`/`oiS`）
4. `custom_splash`（自定义开屏图，`kofua.WIP`）
5. `switch_dark_dialog` / `music_notification` / `block_up_rcmd_ads`
6. 小窗探针转实现（4 个 probe 已有观察结果）
7. 其余高成本项（auto_like、remember_playback_speed、trial_vip_quality）暂缓
