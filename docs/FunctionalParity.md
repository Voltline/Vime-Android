# Vime Android 功能对照与验收

2026-12-12 · iOS `a47e1fa` 对照 Android 1.0 beta 1（`versionCode 2`，基于 `c37e0d5`）。历史差异和对应 iOS 类见[对齐清单](UIAlignmentPlan.md)。字段隐私、韩英候选刷新和日语时区补丁只应用于 Android 生成副本。

**按功能实现路径评估，97 / 97 项计入，约 100.0%。** 每项独立用户能力等权，变体与测试次数不重复计分。C10 只统计下文列出的固定样本和运行条件。这是本轮工程估计，无法据此推断候选逐字一致率、双端真机通过率或所有细节均已覆盖。

- 61 项列出对应的设备场景名。68 个场景均通过，使用 API 36 ARM64 临时模拟器、独立包名、真实控制器、原生引擎和测试 EditText。场景验证代表性输入，同行其余分支通过源码核对。多项可引用同一场景。
- 8 项以模拟器界面抽查为主，2 项以 JVM 单测为主，26 项以两端共享实现和 Android 调用链为依据。源码项仍需运行验证。各行只列主要证据。
- 排除 iOS 专有授权、扩展生命周期、商店、快捷指令、系统联系人词表、Apple 专有框架和设备反馈波形。保留 Android 可实现的对应功能。宿主拒绝提供文本或编辑能力时应跳过操作。地区规则使用设备地区，无法复用 App Store 店面信息。
- 对照范围截至 iOS 已有的底排和单键上滑定制。1.6 尚未完成的任意行键位设计和独立引擎仓库迁移另行安排。

## 中文输入

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| Z01 | 全拼整句与首音节 | 计入 | `Chinese FullPinyin`、`full pinyin syllable column and repeated picks`、`pinyin correction zi to zhi and no column in shuangpin` | 展开后列出首音节，区分选中项与纠错建议。候选刷新期间禁止点选旧结果。双拼不显示左栏 |
| Z02 | 九键拼音 | 计入 | `Chinese NineKey`、`nine-key punctuation in all four directions and centre` | 主键盘与展开栏共用音节选择。1 键显示当前方向的单个符号，回到中心恢复默认动作 |
| Z03 | 双拼方案 | 计入 | `Chinese Shuangpin`、`shuangpin flypy`、`shuangpin ziranma`、`shuangpin mspy`、`shuangpin sogou`、`shuangpin abc`、`shuangpin pyjj` | nihc 选择你好，六套方案各以 ni 选你，分号键按方案展示 |
| Z04 | 注音声调 | 计入 | `Chinese Bopomofo` | ㄋㄧˇㄏㄠˇ 选择你好 |
| Z05 | 仓颉 | 计入 | `Chinese Cangjie` | onf 选择你 |
| Z06 | 速成 | 计入 | `Chinese Quick` | of 选择你 |
| Z07 | 五笔 | 计入 | `Chinese Wubi` | wqi 选择你，z 反查由共享引擎处理 |
| Z08 | 粤拼 | 计入 | `Chinese Jyutping` | neihou 选择你好 |
| Z09 | 按方案组记忆简繁 | 计入 | `script preference groups` | KeyboardPrefs 保存两组选择，切换布局复用 |
| Z10 | 模糊音与拼写纠错 | 计入 | 源码 | ConversionPage 的开关经 EngineHost+Preferences 交给 ChineseInputSession |
| Z11 | 拆字查字 | 计入 | 源码 | ConversionPage 的 u 拆字选项经 engineJSON 到共享中文会话 |
| Z12 | 日期时间快捷转换 | 计入 | `calculator and date/time` | rq 和 sj 支持三种日期、两种时间格式，AndroidConversionZone 传入设备时区 |

## 日语输入

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| J01 | 罗马字转汉字 | 计入 | `Japanese conversion and reopening` | nihon 选日本 |
| J02 | 假名九键 | 计入 | `kana flick` | 滑动输入，连按、修饰、回退见 Planes 和 KeyboardKanaLayout |
| J03 | 平假名和片假名切换 | 计入 | 源码 | Planes 切换键与 EngineHost+Keyboard 日文命令 |
| J04 | 实时转换与退格 | 计入 | `Japanese live conversion, and backspace leaves a conversion alone` | 预编辑跟随当前首选，手选日本后退格只删字，撤销用候选旁的按钮 |
| J05 | 句读点自定义 | 计入 | `custom Japanese marks, prolonged key` | 按键输出与 KeyboardPrefs.japanesePunctuation 联动 |
| J06 | 长音键 | 计入 | `custom Japanese marks, prolonged key` | 罗马字布局固定显示，字母行与 EngineHost+HitCorrection 校准分组同步 |
| J07 | 日文数字候选 | 计入 | `Japanese number selection` | JapaneseNumberForms 将数字转汉字，选择后只提交一次 |
| J08 | 日语中用拼音查词 | 计入 | 源码 | engineJSON 按中文是否启用传递 pinyinLookupInJapanese |
| J09 | 外来语英文候选 | 计入 | 源码 | ConversionPage、EngineHost+Preferences 和共享片假名英文词表 |

## 韩语及英文

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| K01 | 韩语两套式与 Shift | 计入 | `Korean jamo assembly`、`Korean shift and Cheonjiin` | 字母组装和紧音映射 |
| K02 | 天地人 | 计入 | `Korean shift and Cheonjiin` | 十键布局与 KoreanInputSession，限制英文建议 |
| K03 | 韩英混输 | 计入 | `Korean English suggestions enabled and disabled` | 词表加载结束刷新已有输入，开关控制 hello 召回 |
| K04 | 英文直输、Shift 与锁定 | 计入 | `English shift, caps lock, double space` | KeyboardController.shift 和英文状态切换 |
| K05 | 英文句首自动大写 | 计入 | 单测 | capitalizationAfterPunctuationNeedsWhitespace 与 updateEnglishAutoShift |
| K06 | 双空格句号 | 计入 | `English shift, caps lock, double space` | 含引号、词边界及 600 毫秒限制另有单测 |
| K07 | 缩写撇号补全与撤销 | 计入 | `English contraction undo` | TypingAssistance.space、undo 及上下文校验 |
| K08 | 英文单词补全 | 计入 | `English word and emoji resources` | englishWord 词表，界面选 hel → help |
| K09 | 英文表情建议 | 计入 | `English word and emoji resources` | TypingAssistance.completions 及可显示字形过滤 |
| K10 | 英文滑行输入 | 计入 | `glide and immediate word deletion` | 轨迹解码、替换和立即整词删除，补空格见 consumeSpaceAfterGlide |
| K11 | 中文全拼滑行输入 | 计入 | `full pinyin glide, one word a gesture` | 26 键全拼每次滑行一个词，引擎后台解码；⌫ 撤销最后一次滑行，空格选首选 |

## 候选与上下文

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| C01 | 候选条与展开选词 | 计入 | `expanded candidate selection` | Strip、ExpandedCandidates、selectExpanded |
| C02 | 缩短、延长和整句转换 | 计入 | 源码 | Strip 调用 adjustRange，确认前段后由共享会话继续 |
| C03 | 纠错与读音提示 | 计入 | 源码 | CandidateCell、CorrectionMark 和候选读音 |
| C04 | 长按忘记及逐字上屏 | 计入 | `candidate actions and single character selection` | promptForget、confirmForget 与 EngineHost+Forget |
| C05 | 刚提交的文字回改 | 计入 | `Japanese conversion and reopening` | reconvertCommit 重开组合 |
| C06 | 已有选区再转换及还原 | 计入 | `reconvert and restore 你好`、`reconvert and restore ニホン`、`reconvert and restore 日本`、`stale selection` | 你好、ニホン、日本与过期选区，替换前检查当前选区 |
| C07 | 复杂选区读音 | 计入 | `Chinese phrase readings`、`Japanese mixed readings` | 中文使用 OpenCC、拼音词典和 Rime 词权重，对照 23 例。日语通过 azooKey 离线读音索引解析混写，对照 15 例。ICU 仅在 API 29 及以上补缺，陌生人名仍需实测 |
| C08 | 上文、发送上下文与联想 | 计入 | 源码 | updateLeftContext、KeyboardSentMessage 及中日共享预测会话 |
| C09 | 离线智能排序 | 计入 | 源码 | 中文 v2、日语 v6，EngineHost 调用共享排序和 VimeMLRuntime |
| C10 | 固定样本的候选顺序 | 计入 | `isolated ranking stores and dashboard counts`、`Chinese and Japanese ranking with models off and on` | 以 iOS 的前五项为基准，20/20 有序匹配。脚本逐项比较，详见下文 |
| C11 | 资源释放后重开 | 计入 | `resource release and reopen` | 释放后重新进入输入会话 |

## 数字、符号与表情

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| S01 | 数字九键和全键盘 | 计入 | 源码 | Planes、KeyboardPrefs、快捷设置的数字页布局 |
| S02 | 数字左栏编辑 | 计入 | 源码 | AppCustomizationPages 与 numberRailSymbols |
| S03 | 行尾算式与结果替换 | 计入 | `calculator and date/time` | KeyboardCalculation、TypingAssistance，界面测 12+3*4 替换为 24 |
| S04 | 括号配对、跳过闭符及退格 | 计入 | `paired insertion and delete` | SymbolPairs，嵌套匹配另有单测 |
| S05 | 分类符号及长按变体 | 计入 | `symbols, tones and recent emoji` | SymbolsPanel、VariantsRow |
| S06 | 分类点击和滑动联动 | 计入 | 界面 | Categories 使用当前进度计算灰框，检查横竖屏、末尾分类和同分类多页 |
| S07 | Emoji 分类和肤色 | 计入 | `symbols, tones and recent emoji` | EmojiColumns、TonePicker、设备字形过滤及地区规则 |
| S08 | 最近表情 | 计入 | `symbols, tones and recent emoji` | 排重、限 30 项，空查询展示 |
| S09 | 表情搜索 | 计入 | 源码 | searchEmoji、KeyboardEmojiSearch 及离线读音索引 |
| S10 | 颜文字 | 计入 | 界面 | EmojiPanel 切到颜文字，检查“惊讶”分类 |

## 编辑、字段与隐私

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| E01 | 空格拖动与横滑光标 | 计入 | 源码 | Keys 手势分派到 KeyboardController |
| E02 | 方向、跳词与行首行尾 | 计入 | `caret and word commands` | editStep 和行边界计算 |
| E03 | 连删及整行删除撤销 | 计入 | `line deletion undo` | Keys、deleteLine、discardLineUndo |
| E04 | 编辑面板粘贴 | 计入 | 源码 | Panels 与 insertClipboardText |
| E05 | 剪贴板提示及敏感过滤 | 计入 | 源码 | recordClip、ClipboardStore.accepts、consumeOffer |
| E06 | 历史排重、固定与过期 | 计入 | `clipboard pin, deduplicate, expiration` | SQLite 保留固定项，普通记录 24 小时过期 |
| E07 | 关闭历史与恢复默认 | 计入 | `reset disables history and clears pinned entries` | 关闭开关和确认重置均清空含固定项的历史 |
| E08 | 邮箱、网址适配及恢复 | 计入 | `URL adaptation and restore`、`swipe overrides, address shortcuts and mandatory row` | EditorField 和 KeyboardLayout 临时切英文，替换地址快捷键 |
| E09 | 数字、日期输入框 | 计入 | `numeric field` | EditorField 分流到数字页 |
| E10 | 电话专用键盘 | 计入 | `phone dial keys and restoration` | 电话字段显示数字、拨号符号和停顿键，退出后恢复原布局 |
| E11 | 密码与禁止建议 | 计入 | `private editor` | EditorField 限制上下文、建议、历史及个性化路径 |
| E12 | 禁止个性化学习 | 计入 | `private zh selection does not persist`、`private ja selection does not persist`、`no personalized learning across editors` | field-learning.patch 只应用于 Android 副本，检查私密选词和跨字段恢复 |
| E13 | 回车与宿主动作 | 计入 | 源码 | actionTitle、insertLineBreak 和输入连接动作分派 |

## 布局、外观和交互

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| L01 | 语言启停与恢复首选 | 计入 | `keyboard language fallback preserves choice` | 首次默认日语，临时禁用首选时使用 enabledLanguages 回退 |
| L02 | 快速切换和防误触 | 计入 | 源码 | LanguageSwitchGuard、Keys 和语言切换命令 |
| L03 | 快捷设置 | 计入 | 界面 | Panels 切换布局、外观与键盘尺寸 |
| L04 | 单键上滑自定义 | 计入 | `swipe overrides, address shortcuts and mandatory row` | 上滑覆盖和中日标点映射 |
| L05 | 底排排序及插入符号 | 计入 | `swipe overrides, address shortcuts and mandatory row` | KeyboardLayout 保留必选键、过滤非法布局 |
| L06 | 单手模式 | 计入 | 源码 | KeyboardScreen 左右靠边、恢复全宽 |
| L07 | 高度及横屏避让 | 计入 | 界面 | 85%–160%，实测 154%，最终高度受窗口上限约束 |
| L08 | 平板和窄窗布局 | 计入 | `tablet plans and Tab` | TabletPlane，模拟 720dp、1080dp 和手机宽度，检查 Tab 及大屏数字行 |
| L09 | 按键预览与圆角 | 计入 | 界面 | 预览停留固定 70 毫秒，内置主题圆角 0–16，检查 15.5 |
| L10 | 按键音 | 计入 | 源码 | KeyFeedback，系统音与五套音包 |
| L11 | 触觉反馈 | 计入 | 源码 | KeyFeedback，六种预设与强度设置 |
| L12 | 触控纠偏与校准 | 计入 | 源码 | resolveLetter、letterTapDone、EngineHost+HitCorrection 按布局分组 |
| L13 | 多指快打纠偏 | 计入 | `overlapping letter order and preview restoration` | 按触点按下次序传递未松手字母，抬起后恢复仍按住的预览。中文、英语和韩语纠偏使用待输入序列。真实多指打字仍需真机验证 |
| L14 | 内置主题和自定义配色 | 计入 | 源码 | Theme、CustomSkinStore 和配色预览 |
| L15 | 图片皮肤导入导出 | 计入 | `portable skin with background and per-key image` | PortableSkin 处理 .vimeskin 背景与单键图，键盘加载 SkinArt |
| L16 | 图片皮肤制作与分享 | 计入 | `portable skin with background and per-key image` | 定制页支持新建、预览、编辑背景与逐键图、保存和分享。自动验证文件读写，已手动新建保存并选用，跨设备分享仍需复核 |
| L17 | 按键和候选字体 | 计入 | `one font for keys and candidates, and an earlier pair` | 按键和候选共用系统或导入字体，支持 TTF、OTF |

## 主应用与数据

| 编号 | 用户功能 | 判定 | 依据 | 对照与边界 |
| --- | --- | --- | --- | --- |
| A01 | 启用引导和自由试打 | 计入 | 界面 | GuidePage、SetupState、TypingPage |
| A02 | 跟打练习 | 计入 | 单测 | 中日韩 17 条练习，提供读音或字母提示、下划线进度、重试、速度和本机最佳成绩。测试短时粘贴与计分 |
| A03 | 五语界面 | 计入 | 界面 | 补齐定制、练习、键盘与辅助操作的五语文案。静态检查资源，抽查英文和韩文页面，仍需多设备排版复核 |
| A04 | 无障碍操作 | 计入 | 界面 | 按键支持替代手势，音节标记选中状态，练习进度支持朗读。抽查 1.35 倍字号、深色、高对比度下的练习、定制及键盘。待真机走通 TalkBack 和粗体 |
| A05 | 词库：中文我添加的 | 计入 | `zh dictionary save and read` | WordLibraryPage，拼音和词条读写 |
| A06 | 词库：日语我添加的 | 计入 | `ja dictionary save and read`、`settings reflects both user dictionaries` | 读音、表记及词性读写 |
| A07 | 词典文件导入导出与合并 | 计入 | 源码 | WordLibraryPage 一个导入入口，按内容识别 .scel、Rime 文本和 Vime JSON |
| A08 | 旧词典迁移 | 计入 | 源码 | AppDictionaryPages.migrationError 处理旧文件和失败路径 |
| A09 | 词库：导入的和学到的 | 计入 | `learned data import, list, export, forget`、`imported words turn learned once chosen, and each kind clears alone`、`words left for the keyboard are merged after a key stopped it` | WordLibraryPage、AndroidLearnedWords，中日韩查询、筛选和逐条删除；中文导入的词选过一次后算学到的，两类分别清空 |
| A10 | 学习记录文件交换 | 计入 | `learned data import, list, export, forget` | 中文导入与导出，其他语言支持导出 |
| A11 | 清空学习与校准 | 计入 | `learning reset` | 按语言清除和全部清除入口，重开时处理清除请求 |
| A12 | 跨端备份格式 | 计入 | `portable archive, invalid dictionary and clipboard opt-in` | PortableSettings、AndroidSettingsArchive，按 iOS 格式构造样本，含中日词典，拒绝异常词典 |
| A13 | 旧设置兼容与校验 | 计入 | `settings round trip and bad input` | SettingsBackup，旧 JSON 缺省键、类型和范围校验 |
| A14 | 隐私说明和许可 | 计入 | 源码 | PrivacyPage、LicensesPage 及随包许可资源 |
| A15 | 本机诊断 | 计入 | 源码 | 仅 Debug 提供。DiagnosticsPage 记录版本、选区与组合范围，手动复制，不记录输入原文 |

## 复查方法

先在可丢弃的模拟器上运行独立测试包，随后重新构建普通包。设备脚本会操作独立测试包内的词典、历史和学习库。请勿用该脚本生成的 .parity APK 替代日常调试包。

```sh
ANDROID_SERIAL=emulator-5584 scripts/test_device_parity.sh --offline > /tmp/vime-parity.log
python3 scripts/check_parity.py /tmp/vime-parity.log
python3 scripts/compare_candidate_order.py /tmp/vime-parity.log
scripts/test_input_parity.sh --offline :app:assembleDebug :app:assembleRelease :app:lintDebug
git diff --check
```

本轮 JVM 单测 14 项通过，Debug 与 Release 构建成功，Debug Lint 0 错误、10 警告、2 提示。检查脚本只核算表格并校验引用的场景是否在日志中通过。省略日志时仅检查表格。

### 设置页

按 iOS `KeyboardSettingsView` 排列状态卡、常用开关、六个功能入口与底部列表。状态卡从本机读取启用状态、非隐私输入框最近打开时间、模型状态和词库条数，后台统计只回传数字与布尔值。剪贴板开关和详情页共用授权提示，关闭且有固定条目时先确认删除。「已学习」和「添加与导入」都打开词库。备份归入「学习与隐私」。模糊音独立成页，未启用语言、字形和粤拼布局隐藏不适用的选项。

安卓使用系统输入法设置与选择器，保留界面语言入口。没有 iOS 的完全访问授权和商店赞助，问题诊断入口限定 Debug。抽查简中和韩语界面、开关联动、取消授权、状态卡跳转和模糊音返回位置。

### 两端候选顺序

iOS `a47e1fa` 的独立副本与 Android 独立测试包分别输入 5 条中文和 5 条日文，各自开关智能排序，关闭联想，开启日语实时转换。空历史、空用户词典，连续逐键输入，观察异步更新 700 ms。日语日期用 `<today>` 表示，设备另行断言本地日期。

最初 17/20 的前五项顺序相同。以下两种差异均已通过控制条件复现。

- `nihongo` 在两个模式下的差异来自上轮词典测试留下的「にほん → 日本」。第一次运行时「日本後」来自普通转换，排第 5。直接重跑时来源变为 `userDictionary`，升至第 2。恢复空词典后回到第 5。现在每次先清空并断言独立测试包的词典和学习记录，不触碰日常包。
- `nihao` 的差异出现在开启智能排序的首个中文输入。iOS 的 `ChineseInputSession` 在中文模型未就绪时先显示 Rime 顺序，首轮「逆号」排第 2。保持按键节奏，仅在开启组重新预加载模型，iOS 和安卓都得到「你好、你还、你高、👋、逆号」。测试在安卓也等待中文模型就绪，保留产品冷启动逻辑。
- [iOS 基线](ios-candidates.txt)以同条件的实测结果为准。设备脚本调用 `compare_candidate_order.py`，缺失、重复或任一名次不同都会失败。固定样本通过不能推断不同词库、输入节奏、设备负载及全部模型分数都相同。

### 手动复核

1. 按[灰框回归步骤](UIAlignmentPlan.md#后续验收)检查分类。横屏、放大键盘、长分类横向滚动后都要观察灰框位置。
2. 用两台设备交叉验证实际导出的 .vimebackup 和 .vimeskin。当前已覆盖构造样本和 Android 读写。备份包含中日用户词典，排除学习记录、剪贴板及其授权、字体和皮肤。Android 界面语言通过 androidAppLanguage 扩展保存。
3. 重点复测不同历史和冷启动下的候选，以及 API 28–30 的分段上下文、选区突变、宿主拒绝写入、折叠与分屏、长按、低内存、真实触感和首次出词延迟。尚未做 Release 真机验收。
