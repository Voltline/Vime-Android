<div align="center">

<img src="https://raw.githubusercontent.com/Voltline/Vime/main/site/static/logo.svg" width="128" height="128" alt="Vime">

# Vime for Android

**简体中文** | [繁體中文](docs/i18n/README.zh-Hant.md) | [English](docs/i18n/README.en.md) | [日本語](docs/i18n/README.ja.md) | [한국어](docs/i18n/README.ko.md)

![Status](https://img.shields.io/badge/status-%E5%BC%80%E5%8F%91%E4%B8%AD-orange) ![Platform](https://img.shields.io/badge/platform-Android%209%2B-3DDC84?logo=android&logoColor=white) ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF) ![Engine](https://img.shields.io/badge/engine-Swift%20%2B%20JNI-orange) ![License](https://img.shields.io/badge/license-GPL--3.0--or--later-green)

</div>

Vime for Android 是 [Vime](https://github.com/Voltline/Vime) 的安卓客户端，一款在本机完成输入的中日英韩输入法，目前仍在开发中。它和 iOS 版共用同一套输入引擎：共享包 `VimeEngine` 的 Swift 代码（排序、纠错、学习、联想）交叉编译成 `libVimeEngine.so`，通过 JNI 供安卓键盘调用；中文输入基于 [librime](https://github.com/rime/librime)，假名汉字转换基于 [azooKey](https://github.com/azooKey/AzooKeyKanaKanjiConverter)。键盘界面用 Jetpack Compose 编写，外观和手势以 iOS 版源码为准逐项对齐。转换、纠错、学习和联想都在本机完成，键盘从不联网。

**当前版本为 1.0.6**（Android 9 及以上，arm64-v8a，`versionCode 16`）。

## 亮点

### 输入

- **中文**：全拼和九宫格，支持整句输入、简拼和未打完音节的补全；全拼和九宫格展开候选后，可在左栏切换首音节。九宫格主界面也可选音节，1 键按住向四周滑动时会预览当前标点。
- **日语**：罗马字全键盘，或假名九宫格（点按あ段，上下左右滑动输入其他段），带 `↶` 回退、`゛゜小` 修饰和 `→` 结束连打键。
- **英文直输与防误触**：点 `中 / A` 切换中英（带快打防误触判定），支持离线补全、表情建议、空格补撇号与退格撤销、句首自动大写和双空格句号。上滑语言键切换已启用的语言。
- **点击纠偏与触控校准**：26 键中/日文支持结合拼音/罗马字先验的邻键纠偏与逐键触控偏移校准，行为与 iOS 版一致。
- **数字页与手势**：数字页可选九宫格或全键盘，数字左栏支持自定义符号；字母上滑输入符号，横滑按键或长按空格拖动可以移动光标。

### 转换与候选

- **端侧语言模型**：已接入 VimeML 中文 v2 与日文 v6 模型，通过轻量级自研 C++17 + ARM64 NEON 运行时（block-32 对称 INT8）完全离线运行，支持结合上文与刚发送消息上下文的候选智能重排、中文整句生成与纠错、下词联想以及日文假名约束束搜索。
- **整句与分段转换**：展开候选后用「缩短 / 延长 / 整句」调整前段范围，确认前段后继续转换后段；自动过滤当前设备系统字体无法渲染的生僻字与 Emoji，避免候选栏出现缺字方块。
- **实时转换**（ライブ変換，默认关闭）和**日语中用拼音查词**（中日混输），行为与 iOS 版一致。
- **纠错与模糊音**：邻键误触、字母顺序打反、漏打或多打一个字母都能找到想要的词；平翘舌、前后鼻音和 n/l 等模糊音可分别开启。
- **简繁切换**：点工具栏上的「简 / 繁」按钮，简繁转换由 OpenCC 完成。
- **本机学习**：选过的词会排得更靠前；长按候选可以逐字选取，或删除这条学习记录。

### 效率工具与人体工学

- **单手模式与键盘高度**：竖屏支持靠左/靠右单手模式与一键恢复全宽，键盘高度支持 85%–160% 连续调节（自动吸附 100%）。
- **剪贴板历史**（默认关闭）：保留最近 24 小时复制的文字与手动固定的条目，只存在本机。
- **文本编辑面板**：用方向键、跳词和行首行尾移动光标，支持粘贴与快捷删除。
- **符号与表情面板**：分类符号、Emoji 和颜文字，自动记住每个表情上次选择的肤色。
- **快捷设置**：点左上角 Vime 标志，可快速切换主题、键盘布局、单手模式、键盘高度、数字布局、输入语言以及声音和振动。

### 主 App

- 「试打」「定制」「设置」三个标签页，配备夜空视觉背景与五种界面语言（简体中文、繁體中文、日本語、English、한국어）。
- **首启 4 步引导与跟打练习**：引导启用与切换键盘，内置中/日/韩文交互式跟打练习卡片。
- **进阶定制**：定制页可拖动调整高度、修改键帽圆角、预览字体和键位。皮肤编辑器支持背景图、逐键图片、`.vimeskin` 导入导出与实时预览。支持自定义 `.ttf`/`.otf` 字体、26 键上滑符号自定义与数字左栏符号编辑。
- **设置**　状态卡显示键盘、模型和词库状态。可直接切换下一词联想、按键声音和剪贴板读取。「手感与布局」中的「键盘顶部圆角」默认关闭，开启后只改变键盘左右上角，键帽圆角仍在「定制」中调整。「学习与隐私」中可管理词库及备份。
- **词库、备份与隐私**：「词库」按语言列出你添加的、导入的和学到的词，可增删、搜索、导出，导入的和学到的可分别清空；导入支持 `.scel`、Rime 文本和 Vime JSON。另有设置 `.vimebackup` 备份/恢复（含中日用户词典，可读取旧版 Android JSON）以及完整隐私政策页。

## 更多输入与设备支持

支持六种双拼、五笔、注音、仓颉、速成、粤拼、韩语两套式与天地人。英文和中文全拼可滑行输入。支持横屏、平板布局、按键音和振动预设。

[功能对照与待验收项](docs/FunctionalParity.md)

## 安装与启用

安装签名 APK 需要 Android 9（API 28）或更高版本及 arm64-v8a。升级需要包名和签名相同。已安装调试版的设备请先备份词典和设置，调试签名与分发签名无法直接互相覆盖。

1. 安装 APK 后打开 Vime，按引导在系统设置中启用 Vime 键盘。
2. 在任意输入框切换输入法，选择「Vime」。

## 常用操作

| 操作 | 行为 |
| --- | --- |
| 空格 | 选择第一个候选；没有输入中的文字时输入空格（英文双击输入句号） |
| 回车 / 确认 | 输入打出的字母或假名；没有输入中的文字时执行输入框的回车动作 |
| 点击候选 | 确认该候选；分段时后段继续保持转换状态 |
| 长按候选 | 逐字选取，或删除这条学习记录 |
| 九宫格点按 / 滑动 | 点按输入あ段，上下左右滑动输入其他段 |
| 字母上滑、横滑按键、长按空格拖动 | 输入符号、移动光标 |
| 上滑退格 | 清空当前输入或这一行 |
| `简` / `繁` | 中文模式下切换简体和繁体 |
| 左上角 Vime 标志 | 快捷设置 |

## 隐私

- 转换、纠错、排序、联想和学习都在设备上完成；键盘从不联网，不上传输入内容或剪贴板。
- 主 App 默认每天检查一次 GitHub Releases 上的新版本（打开 App 时和后台各一次，发现新版本时发送通知，可在「关于 Vime」中关闭），也可在 App 内下载安装包；安装前会校验 SHA-256 和签名。请求不含任何个人信息。
- 完整说明见 Vime 的[隐私政策](https://github.com/Voltline/Vime/blob/main/Docs/Guides/Privacy.md)。

## 项目结构

| 目录 | 内容 |
| --- | --- |
| `app/` | 安卓 App 与键盘（InputMethodService + Jetpack Compose）：按键交给引擎，再把引擎返回的编辑应用到输入框 |
| `engine/` | `libVimeEngine.so`：Vime 的输入会话，经 C 接口和 JNI 提供给安卓 |
| `engine/VimeEngine.sha256` | 共享引擎源码指纹，由构建脚本校验 |
| 外部包 `VimeEngine` | VimeCore、Rime、SentencePiece、Android 会话适配与 VimeMLRuntime |
| `scripts/` | 校验引擎、同步宿主资源、转换 VimeML 模型（`convert_vimeml.py`）、构建引擎、安装到模拟器 |
| `docs/` | 功能与 UI 对齐计划（`UIAlignmentPlan.md`）及多语言 README（`docs/i18n/`） |

`jni.c` 把 Swift 的主队列接到安卓主线程的 Looper 上，输入会话和 iOS 一样在主线程运行。

## 开发

默认使用[已发布的加密 AAR](#使用已发布的-android-引擎)。准备 JDK 21、Android SDK（platform 37.1）、Python 3、GitHub CLI 和授权密钥后执行以下命令。

```bash
python3 scripts/engine_release.py fetch
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

### 源码联调

额外准备 NDK r30、Swift 6.4.3 和 Swift SDK for Android。在当前终端设置下列环境变量，或单次向 Gradle 传入 `-PvimeEngineAar=source`。

```bash
export ORG_GRADLE_PROJECT_vimeEngineAar=source
python3 scripts/verify_engine.py
scripts/build_engine.sh     # 构建 libVimeEngine.so，输出到 app/src/main/jniLibs
scripts/sync_assets.sh      # Rime 数据、azooKey 词典、词表与 VimeML 模型 → App 资源
scripts/test_input_parity.sh # 键盘、输入框、选中框位置和备份规则单元测试，无需设备
scripts/install.sh          # 安装到正在运行的模拟器并选中 Vime
```

源码模式默认从相邻的 `../Vime-Engine` 编译 Swift 包，使用 `engine/VimeEngine.revision` 对应提交。资源默认读取 `../Vime/Shared/Resources`，可通过 `VIME` 指定其他 iOS 工作树。单独检出引擎时，在执行上面命令前分别设置以下路径。

```bash
export VIME_ENGINE_PATH=/absolute/path/to/Vime-Engine
export VIME_RESOURCES=/absolute/path/to/Resources
```

引擎包直接交给 SwiftPM 编译，不再复制 Swift 文件或构建时打补丁。包内已有安卓的学习策略、词表刷新、时区和 C++ 平台适配。引擎更新后，先审查上游改动，确认引擎工作树干净，在 Android 根目录执行 `git -C ../Vime-Engine rev-parse HEAD > engine/VimeEngine.revision` 记录新提交，再执行 `python3 scripts/verify_engine.py --update` 更新源码指纹，并复核 `engine/Package.resolved`。指纹覆盖包内构建输入，不包含测试、文档、宿主资源和外部依赖版本。单独的资源目录须包含预编译词库及本地生成的过滤表。

`sync_assets.sh` 按模型清单中的 `bundle_manifest_sha256` 选择权重，转换后的 `.vimeml` 按该指纹缓存在本地 `vendor/vimeml-models/`；若没有对应缓存且 `../VimeML-kvbatch4`（或 `VIMEML_ROOT` 指定的目录）存在指纹一致的源权重，会自动调用 `scripts/convert_vimeml.py` 转换中文 v2 与日文 v6 模型并打包进 App 资源。更换清单后不会沿用旧模型的权重。

### 签名构建

本地开发可直接构建，未配置正式签名时自动回退为本机 `debug` 密钥。正式签名通过 git-ignored 的根目录 `keystore.properties`（或环境变量 `VIME_KEYSTORE_PATH`、`VIME_KEYSTORE_PASSWORD`、`VIME_KEY_ALIAS`、`VIME_KEY_PASSWORD`）提供：

```properties
storeFile=/path/to/vime-android-release.jks
storePassword=...
keyAlias=vime-release
keyPassword=...
```

分发构建使用 `./gradlew -Pdistribution=true :app:assembleRelease`，缺少签名配置会停止。输出位于 `app/build/outputs/apk/release/app-release.apk`。用 Android SDK 的 `apksigner verify --verbose --print-certs` 核对签名，确认两个语言模型和读音索引随包。请勿分发 `.parity` 测试包。

[设备回归与候选对比](docs/FunctionalParity.md#复查方法)使用独立测试包，会清空测试包内的词典和学习记录。

### 分支规则

分支与合并规则与 [Voltline/Vime](https://github.com/Voltline/Vime) 保持一致，由 `.github/workflows/branch-policy.yml` 和 GitHub Rulesets 强制校验：

- `dev`（默认分支）：日常开发主线，接收 `feat/`、`fix/`、`perf/`、`docs/`、`chore/`、`build/` 的 PR（merge 方式）。
- `release/*`：版本稳定分支，接收 `fix/`、`docs/`、`chore/`、`build/` 的 PR。
- `beta`：测试版发布分支，仅接收 `build/` 的 PR。
- `main`：正式发布主线，受保护，仅由发布流程推进：发布后手动运行 Actions 里的 “Advance main”，填入发布标签（如 `v1.0-beta.2`），工作流用部署密钥把 `main` 快进到该标签。

## 许可与致谢

Vime for Android 以 [GPL-3.0-or-later](LICENSE) 许可发布，与 Vime 相同。中文输入使用 [librime](https://github.com/rime/librime) 和 [OpenCC](https://github.com/BYVoid/OpenCC)，假名汉字转换使用 [AzooKeyKanaKanjiConverter](https://github.com/azooKey/AzooKeyKanaKanjiConverter)；它们及其数据保留各自的许可，详见 Vime 仓库的[第三方声明](https://github.com/Voltline/Vime/blob/main/Shared/Resources/ThirdPartyNotices.txt)。

## 使用已发布的 Android 引擎

准备 Android 工程、JDK 21、Android SDK、Python 3 和已登录的 GitHub CLI。授权开发者将独立密钥放在用户配置目录 `~/.config/vime/engine-android.key`（权限 0600），或通过 `VIME_AAR_KEY_FILE` 指定密钥文件路径。无需下载 Swift SDK 或另外检出 iOS 和引擎源码。

```sh
python3 scripts/engine_release.py fetch
./gradlew -PvimeEngineAar=locked :app:assembleDebug :app:testDebugUnitTest
```

`fetch` 从 Vime-Engine 的预发布下载密文，验证当前桥接代码、密文摘要、AES-256-GCM 认证标签、整包摘要、源码指纹和资源版本，通过后才替换本地 AAR。Gradle 的 `locked` 模式构建前再次验证整包摘要。已解密文件缓存在忽略的 `vendor/engine/`，清理 build 后仍可使用。临时本地包可使用 `-PvimeEngineAar=/absolute/path/to/file.aar`，该模式只核对引擎源码指纹。省略参数默认使用 locked。

### 制包与发布

在有完整资源的构建机运行。密钥独立于应用签名和 iOS 资源密钥。首次初始化或轮换时由维护者执行 `python3 scripts/engine_release.py keygen`，妥善备份并通过私密渠道分发。轮换时用新文件名并保留旧密钥以支持回退。密钥和明文 AAR 都留在仓库外或忽略的构建目录中。加密用于控制开发包的获取，安装 APK 中的资源仍可提取。

1. 按源码构建章节准备两份模型、资源、引擎与 Swift Android SDK。同步并提交 `engine/VimeEngine.revision`、`engine/VimeEngine.sha256` 和桥接修改，确认工作树干净。
2. 执行 `python3 scripts/engine_release.py prepare`。自动制包、构建 Debug APK、运行单测、核对 APK 资源、加密并解密回验。检查 `engine/AndroidRelease.json`，用 locked 模式复测后提交该文件。不要在发布前重跑 prepare，每次生成的密文不同。
3. 执行 `python3 scripts/engine_release.py publish`。脚本复验密文，在 Vime-Engine 对应提交创建带唯一标签的 GitHub 预发布，只上传 .aar.gcm 和版本清单。发布后在干净检出按上方步骤回验。日常提交不会触发发布。
4. 回退时恢复上一版客户端提交及对应的三个版本文件和桥接代码，使用相应密钥重新 fetch 并构建。需要恢复当前版本时重复相同步骤。首次发布以前的版本沿用本地 AAR 或源码方式。
