# 安卓与 iOS 功能对齐状态与剩余计划

更新于 2026-12-11。以 `Voltline/Vime` 的 `Shared/`、`Vime/` 源码为准，对照 `Voltline/Vime-Android` 当前分支源码逐文件核对。

## 已完成对齐

| 类别 | 模块 | iOS 来源 | 安卓位置 |
| --- | --- | --- | --- |
| 引擎与模型 | 端侧语言模型（中文 v2 + 日文 v6，block-32 INT8） | `VimeKVBatchLanguageModel.swift`、`ChineseLanguageModel.swift`、`JapaneseLanguageModelV6.swift` | `engine/Sources/VimeMLRuntime/`、`CoreML.swift` |
| 引擎与模型 | 发送消息首句上下文、光标实时上文、中文学习词库持久化 | `KeyboardSentMessage.swift`、`ChineseLearnedWords.swift` | `EngineHost.swift`、`KeyboardController.kt` |
| 引擎与模型 | 26 键点击纠偏（拼音/罗马字先验）与逐键触控校准 | `KeyHitCorrection.swift`、`KeyHitCalibration.swift` | `EngineHost+HitCorrection.swift`、`Keys.kt` |
| 引擎与模型 | 系统字体缺字与不可显示 Emoji 过滤 | `SystemGlyphs`、`KeyboardEmojiAvailability.swift` | `engine/GlyphSupport.kt` |
| 键盘界面 | 按键外观、按下色、预览气泡、停留时间、长按选项、四向小字、圆角缩放 | `KeyboardKey.swift`、`KeyHoldOptionsPopup.swift` | `keyboard/Keys.kt`、`Theme.kt` |
| 键盘界面 | 候选栏、展开三列、九键展开左侧拼音列、缩短/延长/整句、重新转换 | `KeyboardCandidateButton.swift`、`KeyboardCandidatePanelLayout.swift` | `keyboard/Strip.kt` |
| 键盘界面 | 符号、表情（记住肤色）、颜文字、剪贴板、编辑、快捷设置面板 | `KeyboardSymbolPanel.swift`、`KeyboardSettingsPanel.swift`、`KeyboardEditPanel.swift` | `keyboard/SymbolPanels.kt`、`Panels.kt`、`Planes.kt` |
| 键盘界面 | 非字母页隐藏 Vime 标志、键盘内提示条、语言键防误触、TalkBack 标签 | `KeyboardView+Refresh.swift`、`KeyboardView+Notice.swift`、`LanguageSwitchGuard.swift` | `Strip.kt`、`KeyboardScreen.kt`、`LanguageSwitchGuard.kt`、`Keys.kt` |
| 键盘功能 | 单手模式（靠左/靠右 + 恢复全宽栏）、键盘高度调节（85%–120%） | `KeyboardView+OneHanded.swift`、`KeyboardHeightEditor.swift` | `KeyboardScreen.kt`、`Panels.kt`、`Theme.kt` |
| 键盘功能 | 5 种按键声音方案（系统 + 5 套 3 变体 WAV）与 6 种振动风格（点选试听试振） | `Keyboard/KeySoundPlayer.swift`、`KeyboardHaptics.swift` | `ime/KeyFeedback.kt`、`KeyboardPrefs.kt`、`AppScreens.kt`、`Panels.kt` |
| 键盘功能 | 英文句首自动大写、双空格句号 | `KeyboardView+English.swift` | `KeyboardController.kt`、`KeyboardPrefs.kt` |
| 主 App | 首启 4 步引导与完成动效、首页跟打练习、夜空视觉 | `FirstLaunchView.swift`、`VimeCelebration.swift`、`KeyboardHomeView.swift`、`VimeSky.swift` | `app/AppDesign.kt`、`AppExtraPages.kt`、`AppScreens.kt` |
| 主 App | 皮肤编辑器与 `.vimeskin` 导入导出、自定义 `.ttf`/`.otf` 字体 | `KeyboardSkinsView.swift`、`KeyboardFontsView.swift` | `ime/CustomSkinStore.kt`、`app/AppCustomizationPages.kt` |
| 主 App | 用户词典（中/日文增删与文本导入）、学习记录查看/忘记/清除 | `KeyboardUserDictionaryView.swift`、`KeyboardLearnedWordsView.swift` | `app/AppDictionaryPages.kt` |
| 主 App | 按键上滑自定义、数字左栏符号编辑（含键盘端「编辑 ↗」）、剪贴板固定管理 | `KeyboardKeyLayoutView.swift`、`KeyboardNumberSymbolsView.swift`、`KeyboardClipboardPinsView.swift` | `AppCustomizationPages.kt`、`AppExtraPages.kt`、`Panels.kt` |
| 主 App | 设置 JSON 备份/恢复、完整隐私政策页、五种界面语言（简/繁/日/英/韩） | `KeyboardSettingsBackupView.swift`、`PrivacyPolicyView.swift`、`Localizable.xcstrings` | `AppExtraPages.kt`、`AppStrings.kt`、`AppUI.kt` |

## 剩余缺失功能（源码对比）

### 1. 键盘视觉与反馈细节

| # | 项目 | iOS 来源 | 当前差异与说明 |
| --- | --- | --- | --- |
| 1.5 | 候选纠错标记与扫光动画 | `Candidates/VimeCorrectionMarkView.swift`、`VimeCorrectionRingView.swift` | 尚未绘制纠错 V 标记与五色扫光动效 |
| 2.9 | 假名注音与释义分开显示 | `Candidates/KeyboardCandidateButton.swift` | 引擎已给出独立的 `ruby` 字段（feat/engine-schemes），候选条还要把它画在字上方 |
| 1.6 | 候选条防跳动（界面层） | `Keyboard/KeyboardView+Refresh.swift` `refreshCandidateStrip`、`KeyboardView.swift` `onCandidatesChange` | 引擎层的防跳动（日文 V6 连续性、中文连续锚点）是共享代码，已一致；界面层未对齐：iOS 原地复用按钮，新列表只是旧列表的延长时保留滚动位置，只在列表真正变了时回到开头；候选尚未更新时保留旧列表的外观但禁止点击（`candidatesAreCurrent`）；同一次按键里同步发出的候选更新合并成一次刷新。安卓 `Strip.kt` 用没有 key 的 LazyRow，首个候选一变就滚回开头，也没有禁止点击过期候选。已有用户反馈候选跳动明显 |

### 2. 进阶输入与大屏适配

| # | 项目 | iOS 来源 | 当前差异与说明 |
| --- | --- | --- | --- |
| 2.5 | 英文自动补撇号与单词补全 | `Keyboard/KeyboardView+English.swift` | 已完成自动大写与双空格句号；撇号补全与词表补全待接入 |
| 2.6 | 英文滑行输入 | `Keyboard/KeyboardView+Glide.swift`、`Shared/Resources/EnglishGlideLexicon.txt` | 未实现轨迹绘制、采样与滑行词典解码 |
| 2.8 | 横屏与平板专用布局 | `Keyboard/KeyboardView+PadLayout.swift` | 目前仅按宽度缩放，未提供平板分列/附加键布局 |

### 3. 其他输入方案（引擎已共享，缺安卓键盘布局与设置入口）

| # | 项目 | iOS 来源 | 说明 |
| --- | --- | --- | --- |
| 3.1 | 双拼（小鹤、自然码、微软、搜狗、智能 ABC、拼音加加） | `Vime/Settings/KeyboardInputMethodsView.swift` | 需在 `EngineHost` 传递双拼方案并在设置页提供选择 |
| 3.2 | 五笔（z 键拼音反查、编码提示） | 同上 | 需在设置与键盘提示层接入五笔模式 |
| 3.3 | 注音大千键盘 | `Keyboard/KeyboardView+Bopomofo.swift` | 需新增 41 键注音平面 |
| 3.4 | 仓颉、速成字根键帽 | `Keys/CangjieKeycapView.swift` | 需新增字根键帽绘制与模式切换 |
| 3.5 | 粤拼 | `Vime/Settings/KeyboardInputMethodsView.swift` | 需在设置页开放粤拼入口 |
| 3.6 | 韩语两套式、天地人、韩英混输 | `Keyboard/KeyboardView+Cheonjiin.swift`、`KoreanLexicon.bin` | 需同步韩语词库资源并新增韩语键盘平面 |
| 3.7 | 外来语英文、长音键 `ー` 独立开关、数字转汉字、日期时间格式 | `Vime/Settings/KeyboardSettingsView.swift` | 需同步对应偏好键与引擎透传 |

### 4. 主 App 深度增强

| # | 项目 | 说明 |
| --- | --- | --- |
| 4.A | 细胞词库（`.scel`）解析导入与 Rime `userdb` 直读 | 目前中文用户词典通过 `RimePending` 文本导入同步，尚未直接反查 LevelDB 中全部历史词频 |
| 4.B | 日文用户词典运行时同步 | 目前已支持日文用户词条持久化与导入，需进一步桥接至 `azooKey` 运行时 `installedWords` |
| 4.C | 长段说明与动态详情的 5 语细粒度补全 | 核心导航、标题、设置项、按钮与提示已接入 5 语 `tr()`，部分长段说明可继续逐句补全 |

## 不对齐项（平台差异）

- 打赏（TipJar）、商店截图录制（StorefrontRecorder）、中文离线测评运行器（ZhEvalRunner）。
- 宿主边距补偿（`KeyboardHostPadding.swift`）：仅 iOS 特定系统问题。
- 表情位图解码字体（`EmojiBitmap*`）：安卓直接使用系统 Emoji 渲染与 `Paint.hasGlyph` 检测。
