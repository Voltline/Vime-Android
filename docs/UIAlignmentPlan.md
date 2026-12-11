# 安卓 UI 与 iOS 对齐计划

更新于 2026-12-11。iOS 以 Vime 仓库的 `Shared/UI`（键盘）和 `Vime/`（主 App）源码为准；安卓对照的是 `feat/ui-align-ios` 分支。差异先从代码里找，截图只用来核对结果。表中的判断来自代码与关键字对照，动手前逐项重读 iOS 源码确认。

## 已对齐

| 模块 | iOS 来源 | 安卓位置 |
| --- | --- | --- |
| 按键外观、按下色、预览气泡、长按选项、四向小字 | `Keys/KeyboardKey.swift`、`Keys/KeyHoldOptionsPopup.swift` | `keyboard/Keys.kt` |
| 各平面字号（底行 15、九宫格 20/14、假名 23、返回键 16 中粗） | `Keyboard/KeyboardView+Keys.swift` | `keyboard/Planes.kt` |
| 候选栏、分隔线、⌄ 按钮、重新转换 | `Candidates/KeyboardCandidateButton.swift`、`KeyboardQuickCandidateStrip.swift` | `keyboard/Strip.kt` |
| 展开候选（三列、跨列、两行长句、缩短/延长/整句） | `Candidates/KeyboardCandidatePanelLayout.swift`、`KeyboardCandidateTextMetrics.swift` | `keyboard/Strip.kt` |
| 符号、表情、颜文字面板，肤色选择 | `Symbols/KeyboardSymbolPanel.swift` | `keyboard/SymbolPanels.kt` |
| 快捷设置 | `Settings/KeyboardSettingsPanel.swift` | `keyboard/Panels.kt` |
| 剪贴板面板 | `Clipboard/ClipboardHistoryPanel.swift` | `keyboard/Panels.kt` |
| 编辑面板 | `Keyboard/KeyboardEditPanel.swift` | `keyboard/Planes.kt` |
| 数字键盘列宽与左栏、九键音节栏 | `Keyboard/KeyboardMetrics.swift`、`KeyboardNumberSymbolRail.swift` | `keyboard/Planes.kt`、`keyboard/Panels.kt` |
| 放不下时缩小文字（adjustsFontSizeToFitWidth） | 各处 `minimumScaleFactor` | `keyboard/Keys.kt` 的 `FitText` |

安卓原本就有：长按候选删除学习记录、上滑退格清空、按键校准（点击纠偏）。

## 阶段 1：键盘界面细节（纯 UI，约半天）

| # | 项目 | iOS 来源 | 说明 | 状态 |
| --- | --- | --- | --- | --- |
| 1.1 | 九键展开候选左侧拼音列 | `Keyboard/KeyboardView+Candidates.swift` | 宽 64pt，可点选音节 | 已完成 |
| 1.2 | 数字/符号页隐藏 Vime 标志 | `Keyboard/KeyboardView+Refresh.swift`（hidesBrand） | | 已完成 |
| 1.3 | 按键圆角随屏宽缩放 | `KeyboardKey.baseCornerRadius * scale` | 已改用 `m.h(KEY_RADIUS)` | 已完成 |
| 1.4 | 记住表情上次选的肤色 | `Symbols/Emoji/KeyboardEmojiTones.swift` | 持久化至 `KeyboardPrefs` | 已完成 |
| 1.5 | 候选纠错标记与动画 | `Candidates/VimeCorrectionMarkView.swift`、`VimeCorrectionRingView.swift` | V 标记五色扫光 | 待做 |
| 1.6 | 键盘内提示条 | `Keyboard/KeyboardView+Notice.swift` | 顶部悬浮胶囊提示 | 已完成 |
| 1.7 | 语言键防误触 | `Keys/LanguageSwitchGuard.swift` | 已移植几何与时序判定 | 已完成 |
| 1.8 | 无障碍（TalkBack 标签） | 各按键 | 已为按键与工具栏补齐 `contentDescription` | 已完成 |

## 阶段 2：键盘功能与设置（UI 加设置项，约 1 天）

| # | 项目 | iOS 来源 | 说明 | 状态 |
| --- | --- | --- | --- | --- |
| 2.1 | 单手模式（靠左/靠右） | `Keyboard/KeyboardView+OneHanded.swift` | 快捷设置与主 App 均已提供入口 | 已完成 |
| 2.2 | 键盘高度调节 | `Controls/KeyboardHeightAdjustmentView.swift`、`Vime/Settings/KeyboardHeightEditor.swift` | 支持 85%–120% 连续调节并吸附 100% | 已完成 |
| 2.3 | 5 种声音方案、6 种振动风格 | `Keyboard/KeySoundPlayer.swift`、`KeyboardHaptics.swift`、`Controls/HapticIntensitySlider.swift` | 安卓只有声音开关和振动强度 | 待做 |
| 2.4 | 按键预览停留时间（0–500ms） | `Vime/Settings/KeyboardSettingsView.swift` | 默认 60ms，支持 0–500ms 调节 | 已完成 |
| 2.5 | 英文：自动大写、双空格句号、自动补撇号、单词补全 | `Keyboard/KeyboardView+English.swift` | 已完成自动大写与双空格句号 | 部分完成 |
| 2.6 | 滑行输入 | `Keyboard/KeyboardView+Glide.swift` | 工作量较大，单独排期 | 待做 |
| 2.7 | 剪贴板固定条目 | `Vime/Settings/KeyboardClipboardPinsView.swift` | 主 App 剪贴板页支持查看、取消固定与清空 | 已完成 |
| 2.8 | 横屏与平板布局 | `Keyboard/KeyboardView+PadLayout.swift` | 单独排期 | 待做 |
| 2.9 | 假名注音与释义分开显示 | `Candidates/KeyboardCandidateButton.swift` | 要先改引擎返回的数据（加 ruby 字段）并重编 .so | 待做 |

## 阶段 3：其他输入方案的键盘（引擎加布局，每种约 1–2 小时）

引擎里这些方案的代码已经共享，安卓主要补键盘布局和设置入口。

| # | 项目 | iOS 来源 | 状态 |
| --- | --- | --- | --- |
| 3.1 | 双拼（小鹤、自然码、微软、搜狗、智能 ABC、拼音加加） | `Vime/Settings/KeyboardInputMethodsView.swift` | 待做 |
| 3.2 | 五笔（z 键拼音反查、编码提示） | 同上 | 待做 |
| 3.3 | 注音大千键盘 | `Keyboard/KeyboardView+Bopomofo.swift` | 待做 |
| 3.4 | 仓颉、速成字根键帽 | `Keys/CangjieKeycapView.swift` | 待做 |
| 3.5 | 粤拼 | 同上 | 待做 |
| 3.6 | 韩语两套式、天地人，韩英混输 | `Keyboard/KeyboardView+Cheonjiin.swift` | 待做 |
| 3.7 | 外来语英文、长音键 ー、数字转汉字写法、日期时间格式 | `Vime/Settings/KeyboardSettingsView.swift` | 待做 |

## 阶段 4：主 App（约 1–2 天）

| # | 项目 | iOS 来源 | 安卓现状 | 状态 |
| --- | --- | --- | --- | --- |
| 4.1 | 首启 4 步引导与完成动画 | `Vime/Home/FirstLaunchView.swift`、`Vime/App/VimeCelebration.swift` | 4 步引导 + 完成庆祝动效（支持重看） | 已完成 |
| 4.2 | 首页跟打练习 | `Vime/Home/KeyboardHomeView.swift`、`FirstLaunchDemos.swift` | 试打页已加入中/日文交互式跟打练习卡片 | 已完成 |
| 4.3 | 夜空视觉（设计规范 v2） | `Vime/App/VimeSky.swift`、`VimeDesign.swift`、`AppSettingsLayout.swift` | 深/浅色夜空星点渐变背景 | 已完成 |
| 4.4 | 皮肤编辑器、`.vimeskin` 导入导出与预览 | `Vime/Settings/KeyboardSkinsView.swift`、`KeyboardSkinSharing.swift` | 创建/编辑/实时预览/`.vimeskin` 导入导出并生效于键盘 | 已完成 |
| 4.5 | 自定义字体 | `Vime/Settings/KeyboardFontsView.swift` | 支持导入 `.ttf`/`.otf` 并在键盘实时渲染 | 已完成 |
| 4.6 | 用户词典（日/中，含导入） | `Vime/Settings/KeyboardUserDictionaryView.swift`、`ChineseUserDictionaryView.swift` | 支持中/日文词条增删、文本导入与 RimePending 同步 | 已完成 |
| 4.7 | 学习记录查看与删除 | `Vime/Settings/KeyboardLearnedWordsView.swift`、`KoreanLearnedWordsView.swift` | 支持搜索查看、单条忘记与清除本机学习/校准数据 | 已完成 |
| 4.8 | 按键布局自定义 | `Vime/Settings/KeyboardKeyLayoutView.swift` | 支持 26 键逐键自定义上滑符号并生效于键盘 | 已完成 |
| 4.9 | 数字左栏符号编辑（键盘端的「编辑 ↗」） | `Vime/Settings/KeyboardNumberSymbolsView.swift` | 支持增删排序并直达键盘「编辑 ↗」 | 已完成 |
| 4.10 | 设置备份 | `Vime/Settings/KeyboardSettingsBackupView.swift` | 支持 JSON 导出、导入与恢复默认设置 | 已完成 |
| 4.11 | 完整隐私政策页 | `Vime/About/PrivacyPolicyView.swift` | 已补充完整隐私政策页 | 已完成 |
| 4.12 | 五种界面语言 | `Shared/Resources/Localizable.xcstrings` | 支持简/繁/日/英/韩五种界面语言与跟随系统 | 已完成 |

## 不对齐

- 打赏（TipJar）、商店截图录制（StorefrontRecorder）、中文测评（ZhEvalRunner）。
- 宿主边距补偿（`KeyboardHostPadding.swift`）：iOS 27 特有问题。
- 表情位图字体（`Symbols/Emoji/EmojiBitmap*`）：安卓用系统 emoji。

## 依赖

- 端侧语言模型：已通过自研轻量 C++17 + ARM64 NEON 运行时（`VimeMLRuntime`）接入中文 v2 与日文 v6 模型，「智能排序」、整句生成、纠错与下词联想均已生效。

## 建议顺序

1. 阶段 1 全部。
2. 阶段 2 的 2.1–2.5、2.7；2.6、2.8、2.9 单独排期。
3. 阶段 4 的 4.1–4.3，再做词典、皮肤和管理页面。
4. 阶段 3 按想先支持的输入方案排。
