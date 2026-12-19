# Android 与 iOS 对齐清单

## 共享引擎 M6

开发主线默认使用锁定 AAR，源码模式显式选择 source。已发布版本和使用方式见 [README](../README.md)。

## 共享引擎 M3

三个仓库统一使用 `shared-engine`。引擎提交由 `engine/VimeEngine.revision` 锁定。JNI 使用引擎包的 `VimeABI.h`，启动、同步命令和异步状态都由包内 HostABI 提供。Kotlin 保留 JSON 解析和输入框交互。回归增加组字中间编辑和 UTF-16 往返。

## 共享引擎 M2（2026-12-16）

Android 基线为 `d6b8604`，iOS 基线为 `d9e740fd`，两端引用 `Vime-Engine` 的 `c641d45`。引擎保留 Rime 和 azooKey。客户端的 C 入口传递组字内光标和分步删除，具体处理随 Swift 包内的 EngineHost 一起编译。

本地验证覆盖源码指纹 4 项、JVM 25 项、arm64 Android 36 模拟器 68 个场景。20 组既有 iOS 对照数据的首选、前五集合和顺序一致。Debug 和 Release 均通过构建与 ZIP 校验，打包的动态库与新编译的文件逐字节一致，包含两个 INT8 模型。lintDebug 有 22 个警告、3 个提示，零错误。构建仅用于验证。

## 最初拆包记录（2026-12-12）

本分支用 SwiftPM 引用共享包，删除旧源码同步脚本和构建补丁。安卓仍持有 JNI、C 入口、Compose 键盘和输入框连接。下文同步脚本及文件数量是历史记录，当前构建步骤见 [README](../README.md#开发)。设备回归需覆盖候选顺序、敏感输入框学习隔离、韩英混输、日期时区和词库导入。


当前进度见[功能对照与验收记录](FunctionalParity.md)，包含合并词典分支后的实现、证据与剩余差异。下文保留第一轮历史记录。

2026-12-12。基线为 Vime `a47e1fa` 和 Vime-Android `cbbd1e5`。按设置、键盘、宿主、Swift 桥和资源对照。只统计已合入基线的代码，其他工作区正在进行的词典和首页练习改动另行复核。表内的“已有”表示找到实现，不代表已经逐机验收。文末记录本分支改动。

下面两张表记录改动前的差异。当前状态见[本分支进展](#本分支进展)和[后续验收](#后续验收)。保留旧计划中的编号，方便追踪 2.5、2.8、3.1–3.7、4.A 和 4.B。

## 输入与候选

| 项目 | iOS 依据 | Android 基线、差异和验收重点 |
| --- | --- | --- |
| 共享代码 | Shared、Dependencies | `sync_vime_shared.sh` 优先使用旧的 Vime-port，资源脚本默认使用 Vime。两份输入可能不含同一批 1.6 代码。统一默认来源，保留 VIME 覆盖。 |
| 模型与上下文 | VimeKVBatchLanguageModel、KeyboardSentMessage | VimeMLRuntime、CoreML shim、EngineHost、KeyboardController 已有中日 INT8、上文和发送上下文。两端读到的上文长度不同。模型缺失时回退、热切换、内存压力、延迟和候选顺序待真机对照。 |
| 中文方案 | KeyboardInputMethodsView、ChineseInputSession | Engine.kt、AppScreens、Planes、EngineHost+Keyboard 已有全拼、九键、六种双拼、五笔、注音、仓颉、速成、粤拼。旧表 3.1–3.5 已过期。逐方案验收分号键、ü、简拼、五笔 z 反查、注音声调、字根和港繁。 |
| 中文偏好 | KeyboardPreferences、ChineseSpecialConversions | 模糊音三组、纠错拼音、u 拆字有入口。日期三种、时间两种仅 Swift 有字段。简繁按两组布局记忆，Kotlin 只发送简体组，重开或恢复设置可能覆盖引擎选择。 |
| 日语 | KeyboardSession、KeyboardView+Keys、KeyboardKanaLayout | 罗马字、假名滑动/连按、实时转换、分段、撤销、拼音查词已有。缺外来语英文开关与资源一致性、长音键显隐和按键校准联动、数字直接组字。核对自定义句读点的显示和实打。 |
| 韩语 | KoreanInputSession、KoreanEnglishWords | 两套式、天地人、词库、韩语按键先验和 Shift 映射已有。缺韩英开关透传。英文词表需从解包目录加载。天地人不出英文。检查按键纠偏用的拉丁字母与韩文字母映射、韩语校准分桶。 |
| 英文 | KeyboardView+English、EnglishContractions | Swift 已有 englishWord 命令，Kotlin 未消费。缺词表补全、Emoji、空格补撇号和立即退格撤销。日语切英文后 Shift 仍被当成日语。自动大写和双空格默认值、句尾引号、600 毫秒间隔与 iOS 不同。 |
| 滑行和字段 | KeyboardView+Glide、setField | 轨迹、替换、删词、补空格已有。邮件、URL、密码、禁建议、无个性化学习字段需分层保护。地址专用 @、/、句点和数字/电话键盘仍待适配。 |
| 选择与回改 | KeyboardView+Candidates、KeyboardReconversion | 已有候选栏、展开、九键拼音列、纠错标记、读音、长按忘记和拆字、刚提交回改。选中宿主已有文本再转换和还原缺独立入口。过期候选、滚动与长按冻结需回归。 |
| 数字与符号 | KeyboardCalculation、JapaneseNumberForms、KeyboardView+Keys | 数字页有两种布局、符号条、左栏和长按变体。缺行尾算式结果与等式替换、自动配对括号/跳过闭符/成对退格。标点开关虽有 UI，Swift 上滑映射未读取。 |
| Emoji | KeyboardEmojiAvailability、KeyboardEmojiSearch | 分类、搜索、颜文字、肤色与字形过滤已有。缺最近使用列表；Swift 端英文建议与 Kotlin 肤色需同步。EngineHost 固定过滤部分旗帜，与 iOS 按地区过滤的策略不同，需产品确认。 |
| 学习与隐私 | LearningExclusionPolicy、KeyboardPreferences | 安卓按当前语言模拟商店地区，不等价于 iOS。需另定地区来源。核对敏感输入框不读上下文、不记录词频、不展示历史，以及清空后不回写。 |

## 键盘与主 App

| 项目 | 基线与差异 |
| --- | --- |
| 视觉和反馈 | Keys、Theme、KeyFeedback 已有按下态、预览、长按、五套声音加系统音、六种振动。预览停留默认 Android 60 毫秒、iOS 0。按键圆角自定义、不同设备触觉与按键音延迟需对照。 |
| 屏幕 | 有高度（85%–120%，iOS 为 85%–160%）、左右单手、横屏避让。缺 iPad 对应的平板行列、Tab、括号、大屏数字行、浮动小窗切回手机布局。横屏、分屏、折叠屏和大字号待实测。 |
| 手势与编辑 | 有横划、空格光标、连删、整行删除撤销、逐词/行移动、粘贴。检查组合中上滑删除、已选文本以及多指触控。iOS 已隐藏复制、剪切和转换，不作为当前必补项。 |
| 键位 | 有单键上滑与数字左栏自定义。缺键盘底排排序、插入符号、必选键校验。iOS 尚未完成的任意行键位另排，不预设数据格式。 |
| 剪贴板 | SQLite 记录、24 小时、固定、清空、敏感复制过滤已有。检查关闭后历史与提示条立即消失、过期清理、跨宿主以及系统不允许读取的情形。 |
| 外观 | CustomSkinStore 使用颜色 JSON，同名 .vimeskin 不代表支持 iOS 图片皮肤、按键素材及预览分享。仅一个自定义字体，缺按键/候选分开和系统字体列表。 |
| 词典 | AppDictionaryPages 仍用 user_dictionary.json 与 RimePending。EngineHost+Extras 已有中日词典和 scel 桥。需接通增删、合并、导入导出、旧数据迁移、日语运行时刷新和异常反馈。已有单独开发分支，合入后再核对。 |
| 学习记录 | 页面枚举待导入文件，不能代表 Rime userdb 全量。缺真实中韩学习库的查询、忘记、清空和中文导入导出验证。 |
| 备份 | KeyboardPrefs 仅备份部分开关、布局和肤色；缺上滑、左栏、界面语言、词典、皮肤和字体等可迁移内容。导入需校验错误类型和版本，避免部分覆盖。 |
| 引导、练习 | 有启用引导和跟打。复核按语言选例句、韩文键序、进度标记、失败重试、无颜色提示和无障碍朗读。Android 走系统 IME 选择器。 |
| 本地化、无障碍 | 主 App 有五语表，键盘大量硬编码中文。需补各面板与按键描述、TalkBack 的滑动替代操作、朗读、动态字号、粗体和对比度。 |
| 关于、诊断 | 复核隐私说明、随包第三方声明、许可详情、离线资源版本、测试页、错误反馈。真机质量与性能测评需 Android 自有入口。 |

## 设置与分发细节（首轮基线）

- KeyboardPreferences.inputLanguage 在无存储值时为日语，Android KeyboardPrefs.language 为中文。Android 暂保留首次打开的语言。iOS 会记住被临时停用的首选语言，Android 的 modeChanged 可能将回退语言写回。还要核对停用后重启、重新启用及全部关闭时的行为。
- 数字页、韩语天地人、假名、模糊音、学习开关和智能排序应区分“保存的偏好”和“当前布局实际启用”。例如中文停用时日语拼音查词不生效，但不清除原选择。iOS 的模型版本读取固定为中文 v2 和日语 v6，Android 不必另做版本选择器。智能排序重新开启后的模型重试及清空学习请求仍需验证。
- 设置键名无需逐字一致。例如 previewHold 存秒，previewDwellMs 存毫秒，heightFactor 对应 keyboardHeightScale。iOS 使用 App Group 与扩展，Android 使用 SharedPreferences 和重新打开键盘时刷新。两端备份文件尚不能通用，勿互相覆盖。
- iOS 的分发截图录制、扩展内诊断和离线测评入口不直接迁移。Android 需要单独验证资源更新、升级保留设置、低内存、不同系统字体和 ABI。当前构建目标是 arm64-v8a、API 28 起。
- 英文补全取决于可用词表，iOS 的 UITextChecker、系统联系人和替换短语与 Android 本地词表范围不同。韩语上下文纠偏在 iOS 还包含未松开的按键序列。Android 对英文、中文混输的字母先验和多指触控仍有差异。

## 平台边界

- 无需照搬 iOS 的完全访问开关、App Group 授权、扩展顶边补偿、系统地球键回调、StoreKit 打赏、TestFlight 与快捷指令。对应的 Android 启用、切换、分享和发布各用系统机制。
- 不移植 UIKit/SwiftUI、Apple 字体位图解码、UITextChecker、Core ML、Apple 触觉 API。保留 Compose、系统字形、离线词表、VimeMLRuntime 和 Android 反馈。候选可用性与实际体验仍需验收。
- iOS 文本替换和联系人词库没有直接共用入口，不为对齐索取联系人权限。宿主不提供上下文、选区或编辑能力时跳过依赖这些信息的功能，不猜测替换范围。
- Android 密码字段和无个性化学习标记、平板布局、自定义键位、本地化、词库同步都需要 Android 端实现，不能按平台差异豁免。

## 验收路径

按当前 iOS 源码同步共享层和资源，构建调试包。用同一输入序列对比候选、上屏、撤销、重新打开和切换语言。分别覆盖空字段、光标在词中、选区、地址/密码、强制大写、快速连击和跨 App。只使用合成文本，真机测评与模拟器功能回归分开记录。

## 分类选中框错位

用户截图中“人物”字样已变蓝，网格也显示手势，灰框却留在“表情”。点选或滑动都能触发。符号、表情和颜文字共用 SymbolPanels.kt 的 Categories。原实现按标题缓存计算，闭包一直使用第一次传入的进度。改为按当前进度插值位置与宽度，居中滚动计入左右内边距。回归要覆盖点选、正反向拖动、跨多页、最末分类、横竖屏和面板切换。

## 本分支进展

2026-12-12，`feat/ios-input-parity`。只修改 Android 仓库，继续读取 iOS 工作区，不接入独立引擎目录。以下记录本次已写入代码的范围和验证层级。

| 范围 | 实现与验证 |
| --- | --- |
| 共享层 | `sync_vime_shared.sh` 和资源同步默认使用 `../Vime`，支持 `VIME`。复制前校验关键文件。从 `a47e1fa` 同步 140 个 Swift 文件，使用本机 Rime 和模型缓存构建 ARM64 库和 Debug APK。 |
| 分类灰框 | 已修复。API 36 竖屏点击“人物”，灰框和蓝字一起切换，网格显示手势。反向滑动跨分类、末尾“旗帜”、颜文字“惊讶”、符号“数学”及同分类多页均检查。横屏点选“活动”并滑回“出行”时灰框同步。放大键盘后重测通过。 |
| 2.5 英文 | TypingAssistance 消费 englishWord，显示离线补全与可显示的表情，选择时复核前后文。实测 hel → help、dont → don't → 退格还原 → 再按空格保留 dont、hello 连按空格变为 hello.。修正日语切英文的 Shift，双空格限 600 毫秒内。自动大写和双空格默认关闭，保留已有用户值。 |
| 3.1–3.5 中文 | 已有布局继续使用。简繁两组选择写入 Android 偏好。引擎切换全拼、注音、全拼观察到简、繁、简。上滑默认符号和自定义符号经过同一套中日标点规则。日期和时间分别有三种、两种格式。模拟器上海时间 12 月 12 日 11 时 59 分，rq 返回 2026-12-12，sj 返回 11时59分。修复前 Swift 将 CST 解析为另一时区，AndroidConversionZone 现在使用设备区域名与 UTC 偏移。 |
| 3.6 韩语 | 两套式混输开关、词表资源和独立校准分组已接入。按键先验使用 jamo，键位身份保留 QWERTY。通过调试桥验证 ㅗㄷㅣㅣㅐ 开启时有 hello，关闭时无。天地人禁用英文建议。纠偏效果需真机评测。 |
| 3.7 日语 | 外来语英文、长音键与数字转汉字可配置。长音键显隐同时决定触控校准分组。关闭长音键后已检查键盘。数字页 123 出现百二十三、一二三、壱百弐拾参，点选百二十三只上屏一次。外来语双向召回与自定义句读点仍需逐词验证。 |
| 数字、符号、表情 | 复用 KeyboardCalculation 的 128 字符有界解析器，12+3*4 显示 24 和 12+3*4=24，点 24 替换原式。自动配对开关默认开。模拟器验证插入空括号、成对删除、跳过已有闭符。表情搜索空查询显示最近使用，实测 👋。最多 30 项，排重，不进备份。 |
| 输入框 | 邮箱和网址临时切英文，字母页显示 @ 或 / 和句点。数字、日期和电话进入数字页。密码字段直输、停用校准、上下文辅助和历史入口。无个性化学习标志下屏蔽宿主上下文、历史和触控记录。实测日语 → 邮箱 → 密码 → 普通字段恢复日语。仍需审查中日韩引擎内部的词频写入。 |
| 外观与反馈 | 预览停留默认 0 毫秒。主 App 和快捷设置统一为 85%–160%，默认 100%。为留出编辑区域，设置超过 120% 时竖屏上限由 40% 逐渐放宽到 50%，横屏仍为 65%，实际高度受窗口限制。内置主题按键圆角 0–16，默认 6.2。模拟器验证 154% 高度、15.5 圆角。 |
| 备份 | v1 兼容旧文件，增加界面语言、自定义上滑、数字左栏和新开关。SettingsBackup 按白名单校验，全部通过后只提交一次，未知项忽略。单测覆盖旧文件缺项、非法类型、格式值和布局范围。系统文件选择器导入导出仍待实测。 |

## 后续验收

已按 Vime-Android c37e0d5 重新核对 2.8 平板、4.A / 4.B 词典与学习库、选区再转换、底排、皮肤、字体、引导、隐私与备份。当前默认开启语言为日语，支持 .vimebackup，兼容旧版 Android JSON。首轮的待办、测试数和备份限制由[本轮逐项记录](FunctionalParity.md)更新。

灰框问题需保留界面回归。连续点选“表情 → 人物 → 自然”，再滑回“人物”，核对灰框、蓝字和网格指向同一分类。切换到颜文字和符号页、横屏和末尾分类重复操作。纯插值单测无法捕获 Compose 持有旧进度的情况。

## 2026-12-12 靶向对齐复查

以下操作覆盖上文初查时遗漏的全拼音节列、九键标点反馈和定制页。当前实现范围和未验项以[功能对照](FunctionalParity.md)为准。

1. 26 键全拼输入 xianren，展开候选。对照 iOS KeyboardView+Candidates 的 refreshSyllableColumn，左栏默认高亮 xian，切换 xi 后应出现「西安人」，再选 xia 时右侧回到顶部并刷新。输入 zifu，选纠错音节 zhi，检查「支付」。切换双拼后不留空列。
2. 中文九宫格按住 1，保持同一触点向上、左、右、下移动。逐次显示「？」「。」「！」「…」，松手只提交最后预览的符号。回中心为「，」，组字时中心为分词。取消不提交。
3. 从定制首页直接调内置外观圆角，拖动高度，检查预览及实际键盘。新建外观，调整配色、背景与单键图片，保存后重新编辑，导出再导入。大字号下检查单列布局。
4. 复测多指交叠、电话字段切回文本、选中繁体多音词和日语混写再转换，以及跟打计时与读屏。跨端候选对比命令和剩余顺序差异见[复查方法](FunctionalParity.md#复查方法)。

## 1.0 beta 1 设置和候选复核

按 iOS 的状态卡、常用开关、六个设置入口和底部导航重新分组。设置页保留 Android 输入法选择器和界面语言。检查切换「下一词联想」后卡片与子页同步、首次开启剪贴板的确认，以及从「转换与联想 → 模糊音」返回时保持位置。词典计数包括中日两种语言。

上轮的候选差异已定位到独立测试包的词典残留和中文模型是否预热。设备回归现在逐项核对前五个候选。对比条件、复现和范围见[两端候选顺序](FunctionalParity.md#两端候选顺序)。

### M6 升级回归（2026-12-17）

仅使用可丢弃的模拟器和 `com.voltline.vime.parity`。本轮以 `d6b8604` 的客户端工程配合 beta 4 发布 APK 中经校验的 JNI 和资源建立旧版测试包。测试包装载的是 beta 4 的引擎，使用测试签名和独立包名。正式签名升级需在发布验收中另测。

1. 在新工程执行 `./gradlew -PparityDevice=true :app:assembleDebug :app:assembleDebugAndroidTest`，准备使用相同调试签名的旧版 parity APK。
2. 先安装旧版 parity APK 和新版 androidTest APK。在旧进程内执行以下 seed 命令，检查输出含 PARITY PASSED。
3. 用 adb install -r 覆盖安装新版 parity APK，保留数据。执行 verify 命令，确认中日文用户词典、中文学习记录和韩文开关均保留。
4. 最后运行 `scripts/test_device_parity.sh`。常规回放会重置测试数据，必须放在升级验证之后。本轮 70 项通过，和 20 组 iOS 参考首选、前五顺序一致。

```sh
serial=emulator-5556  # a disposable emulator, never a phone
runner=com.voltline.vime.parity.test/com.voltline.vime.ParityInstrumentation
adb -s "$serial" shell am instrument -w -e migration seed "$runner"
adb -s "$serial" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$serial" shell am instrument -w -e migration verify "$runner"
```
