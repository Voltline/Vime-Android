package com.voltline.vime.ime

/** 工具栏按钮 (vime.toolbarItems, shared with iOS): the buttons at the
 *  toolbar's right, left to right. `dismiss` (⌄) always sits rightmost. */
object ToolbarItems {
    const val SCRIPT = "script"
    const val EDIT = "edit"
    const val CLIPBOARD = "clipboard"
    const val EMOJI = "emoji"
    const val DISMISS = "dismiss"
    val all = listOf(SCRIPT, EDIT, CLIPBOARD, EMOJI, DISMISS)
    val defaults = listOf(SCRIPT, DISMISS)
    const val MAX = 5

    /** Unknown ids dropped, no repeats, at most [MAX], ⌄ moved to the end. */
    fun normalized(items: List<String>): List<String> {
        val known = items.filter { it in all }.distinct().take(MAX)
        return known.filter { it != DISMISS } + known.filter { it == DISMISS }
    }

    fun title(id: String) = when (id) {
        SCRIPT -> "简繁切换"
        EDIT -> "文本编辑"
        CLIPBOARD -> "剪贴板"
        EMOJI -> "表情"
        else -> "收起键盘"
    }
}
