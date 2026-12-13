package com.voltline.vime.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.ime.ToolbarItems
import com.voltline.vime.keyboard.BrandGearBadge
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon
import com.voltline.vime.keyboard.VimeLogo

/** 工具栏: which buttons sit at the toolbar's right and in what order
 *  (vime.toolbarItems), and the V's gear (vime.brandGearBadge). */
@Composable
fun ToolbarPage(prefs: KeyboardPrefs, colors: AppColors) {
    val items = prefs.toolbarItems
    ToolbarPreview(items, prefs.brandGearBadge, colors)
    Footnote("按钮靠右排列，只在没有候选词时显示。打字或打开面板时，收起键盘按钮会回到最右边。", colors)
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        ToggleRow("设置图标", colors, prefs.brandGearBadge, subtitle = "在 V 图标右上角加一个小齿轮，表示点按打开快捷设置") {
            prefs.brandGearBadge = it
        }
    }

    val addable = ToolbarItems.all.filter { it !in items }
    if (addable.isNotEmpty()) {
        SectionTitle(trFmt("添加按钮（最多 %d 个）", ToolbarItems.MAX), colors)
        Group(colors) {
            addable.forEachIndexed { index, id ->
                if (index > 0) RowDivider(colors)
                val full = items.size >= ToolbarItems.MAX
                ItemRow(id, colors) {
                    Text(tr("添加"), color = if (full) colors.secondary else colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(enabled = !full) { prefs.toolbarItems = items + id }.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
    }

    SectionTitle(trFmt("当前按钮（%d）", items.size), colors)
    Group(colors) {
        if (items.isEmpty()) {
            Text(tr("没有按钮"), color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp))
        }
        // ⌄ is always rightmost: it is listed last and does not move.
        val movable = items.filter { it != ToolbarItems.DISMISS }
        items.forEachIndexed { index, id ->
            if (index > 0) RowDivider(colors)
            ItemRow(id, colors) {
                val at = movable.indexOf(id)
                fun move(to: Int) {
                    val next = movable.toMutableList().apply { add(to, removeAt(at)) }
                    prefs.toolbarItems = next + items.filter { it == ToolbarItems.DISMISS }
                }
                if (id == ToolbarItems.DISMISS) Text(tr("始终在最右"), color = colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
                if (at > 0) Text(tr("左移"), color = colors.tint, fontSize = 14.sp,
                    modifier = Modifier.clickable { move(at - 1) }.padding(horizontal = 6.dp))
                if (at in 0 until movable.lastIndex) Text(tr("右移"), color = colors.tint, fontSize = 14.sp,
                    modifier = Modifier.clickable { move(at + 1) }.padding(horizontal = 6.dp))
                Text(tr("移除"), color = Color(0xFFFF3B30), fontSize = 14.sp,
                    modifier = Modifier.clickable { prefs.toolbarItems = items - id }.padding(horizontal = 6.dp))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        SettingRow("恢复默认按钮", colors, onClick = { prefs.toolbarItems = ToolbarItems.defaults }) {
            Text(tr("恢复默认"), color = Color(0xFFFF3B30), fontSize = 15.sp)
        }
    }
}

@Composable
private fun ItemRow(id: String, colors: AppColors, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        ItemGlyph(id, colors, 30)
        Spacer(Modifier.width(12.dp))
        Text(tr(ToolbarItems.title(id)), color = colors.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun ItemGlyph(id: String, colors: AppColors, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(colors.fill), contentAlignment = Alignment.Center) {
        when (id) {
            ToolbarItems.SCRIPT -> Text("简", color = colors.secondary, fontSize = (size * 0.5f).sp, fontWeight = FontWeight.SemiBold)
            ToolbarItems.EDIT -> Icon(KeyIcon.Cursor, colors.secondary, (size * 0.58f).dp)
            ToolbarItems.CLIPBOARD -> Icon(KeyIcon.Clipboard, colors.secondary, (size * 0.58f).dp)
            ToolbarItems.EMOJI -> Icon(KeyIcon.Emoji, colors.secondary, (size * 0.58f).dp)
            else -> Icon(KeyIcon.ChevronDown, colors.secondary, (size * 0.7f).dp)
        }
    }
}

/** The toolbar as the keyboard draws it when idle: the V on the left, the buttons right-aligned. */
@Composable
private fun ToolbarPreview(items: List<String>, gear: Boolean, colors: AppColors) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(colors.card).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            VimeLogo(colors.tint, 28.dp)
            if (gear) BrandGearBadge(34.dp, colors.card)
        }
        Spacer(Modifier.weight(1f))
        items.forEach { id ->
            Spacer(Modifier.width(8.dp))
            ItemGlyph(id, colors, 34)
        }
    }
}
