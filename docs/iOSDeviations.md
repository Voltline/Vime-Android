# 与 iOS 版的有意偏差

Vime Android 的键盘以 iOS 源码为准对齐。下面是 Android **有意**和 iOS 做得不一样的地方，每条写明原因和设置项。尚未对齐的差异记在[对齐清单](UIAlignmentPlan.md)和[功能对照](FunctionalParity.md)里，不放这里。

## 文本编辑面板：全选、复制、剪切、选择

2026-12-13 起，来源：Voltline/Vime-Android#23。

- **Android**：编辑面板有五列三行。第四列放复制和剪切，第三行放「选择」「全选」「粘贴」。
  - 「选择」打开后，方向键、行首行尾和前后一词会移动选区的一端，选区另一端固定在打开时的位置。
  - 没有选区时，复制和剪切显示为灰色，点了没有反应。密码框里也一样。
  - 离开编辑面板时「选择」自动关闭。
- **iOS**：`KeyboardEditPanel.offersCopyAndCut = false`，只有方向键、行首行尾、前后一词、删除、换行和粘贴。
- **原因**：iOS 键盘只能通过 `UITextDocumentProxy` 读到选区的一部分（真机上常常只有第一句），复制会不全，剪切会删掉没读到的部分。Android 用 `InputConnection.performContextMenuAction` 让输入框自己对整个选区执行全选、复制、剪切，不存在截断问题。方向键扩选用带 Shift 的方向键事件，行首行尾和前后一词用 `setSelection`。
- **iOS 如果以后能读到完整选区**：把 `offersCopyAndCut` 打开即可，布局两端一致。「选择」和「全选」需要另做。

## 工具栏自定义与 V 图标齿轮

两端同时实现（不是偏差），规则在这里记一份，Android 实现要和 iOS 保持一致：

- `vime.toolbarItems`：按钮 id 的数组，从左到右排列，整体靠右对齐。可选 `script`（简繁/模式）、`edit`（文本编辑）、`clipboard`（剪贴板）、`emoji`（表情）、`dismiss`（收起键盘）。
  - 默认值是 `["script","dismiss"]`。
  - 读取时忽略未知 id，去掉重复，最多 5 个。
  - `dismiss` 永远排在最右，它在数组里的位置不起作用。
- 这些按钮只在工具栏空闲时显示。以下几种情况会占用工具栏，这时按钮不显示：
  - 正在输入；
  - 显示着联想词或候选；
  - 剪贴板粘贴提示；
  - 重新转换。
  
  用户移除了收起按钮时，它只在空闲时隐藏；输入中、面板中、表情搜索和联想词出现时，收起或返回按钮照常出现在最右。
- `vime.brandGearBadge`：布尔值，默认关闭。打开后，在 V 按钮右上角的 45° 位置画一个小齿轮：
  - 直径约为按钮的 38%，像角标一样压在按钮边缘上；
  - 外圈有 1.5 pt 的键盘底色描边；
  - 八齿圆角，#2474f5，形状来自 Vime-Engine 的 `Docs/logo.svg`；
  - V 标志本身不变。
- Android 与 iOS 的界面差别：Android 的面板（文本编辑、剪贴板、快捷设置）有自己的标题栏，左边是 V，右边是返回按钮，所以打开面板时不显示工具栏按钮。iOS 会把当前面板对应的按钮显示为选中状态。
- 备份：Android 已经把这两个键映射到 `.vimebackup`。iOS 把它们加入 `KeyboardPreferences.sharedKeys` 之后，Android 重新同步引擎，两端就能互相导入；在那之前，Android 导出的备份里不会带上这两项。

## 候选备注的语言

候选下方的引擎备注只显示简体中文原文，例如「用户词典」「个人记忆」「部分转换」「正确读音 ふんいき」。这些文字由引擎的 `String(localized:)` 生成，iOS 按 `Localizable.xcstrings` 翻译；Android 上它返回原文，App 的界面语言不影响它。iOS 新增的引擎备注（如误读纠正的「正确读音 %@」）在 Android 上同样不翻译。

## 个性化

设置 → 转换与联想 → 个性化，三个开关默认都关闭，文案与 iOS 相同，下面几处不同：

- 键名是 `vime.personalization.spelling`、`vime.personalization.corrections`、`vime.personalization.semantic`，iOS 是 `m8.active.*`。两端都不写进备份。
- Android 没有「完全访问」，页脚去掉了这句。
- 统计页没有下拉刷新，改为每次回到页面时重读，另有「刷新」一行。
- 统计和清除走引擎的 `personalization` 命令，在 App 的后台线程上调用，所以引擎必须像 `learned` 那样在进入主线程分支之前处理它，否则进程会崩溃。
