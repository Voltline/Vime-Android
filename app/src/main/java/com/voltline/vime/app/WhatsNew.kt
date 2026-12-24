package com.voltline.vime.app

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon
import com.voltline.vime.keyboard.VimeLogo
import kotlinx.coroutines.launch

/** The notes that ship with the app (iOS's WhatsNewView). Shown once after an
 *  update, and any time from 关于 Vime. Nothing is fetched. */
internal object WhatsNew {
    class Item(val icon: KeyIcon, val title: String, val detail: String, val opensConversion: Boolean = false)

    /** Raise this when the notes change. A release that keeps them shows nothing. */
    const val EDITION = 1

    val items = listOf(
        Item(KeyIcon.TextBox, "词库合为一页", "添加、导入和学到的词，都在“设置 › 词库”里管理。"),
        Item(KeyIcon.Person, "个性化", "按你的拼写习惯和兴趣调整中文候选，默认关闭。", opensConversion = true),
    )

    /** Null for notes whose release left the privacy policy as it was (policy section 8.2). */
    val policyNote: String? = "隐私政策已更新，补充了个性化等说明。"

    /** A new user has nothing to compare with. */
    fun shows(seen: Int, newInstall: Boolean) = !newInstall && seen < EDITION

    // Its own file: resetting the settings must not show the notes again.
    private fun store(context: Context) = context.getSharedPreferences("whats_new", Context.MODE_PRIVATE)

    /** Whether to show the notes now. A new install only records the edition. */
    fun isDue(context: Context): Boolean {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val newInstall = info.firstInstallTime == info.lastUpdateTime
        if (newInstall) markSeen(context)
        return shows(store(context).getInt("seen", 0), newInstall)
    }

    fun markSeen(context: Context) = store(context).edit().putInt("seen", EDITION).apply()
}

/** A sheet as tall as its content; it scrolls only when that does not fit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewSheet(colors: AppColors, chinese: Boolean, close: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(Unit) { WhatsNew.markSeen(context) }
    fun leave(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion { close(); then() }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet, containerColor = colors.card,
        contentWindowInsets = { WindowInsets(0) }) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = MARGIN).padding(top = 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VimeLogo(colors.tint, 40.dp)
                Text(tr("更新内容"), color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() })
            }
            for (item in WhatsNew.items) NoteRow(item.icon, colors) {
                Text(tr(item.title), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(tr(item.detail), color = colors.secondary, fontSize = 15.sp, lineHeight = 21.sp)
                if (item.opensConversion && chinese) NoteLink("前往设置", colors) { leave { open(Page.Conversion) } }
            }
            WhatsNew.policyNote?.let { note ->
                NoteRow(KeyIcon.Shield, colors) {
                    Text(tr(note), color = colors.secondary, fontSize = 14.sp, lineHeight = 20.sp)
                    NoteLink("查看隐私政策", colors) { leave { open(Page.PrivacyPolicy) } }
                }
            }
        }
        // As far from the sheet's bottom edge as from its sides; a gesture bar counts
        // toward it, and a taller button bar gets a gap above it.
        val bar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        PrimaryPill(tr("继续使用"), colors, Modifier.fillMaxWidth().padding(horizontal = MARGIN)
            .padding(top = 12.dp, bottom = if (bar > MARGIN) bar + 12.dp else MARGIN)) { leave() }
    }
}

private val MARGIN = 24.dp

@Composable
private fun NoteRow(icon: KeyIcon, colors: AppColors, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, colors.tint, 24.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { content() }
    }
}

@Composable
private fun NoteLink(label: String, colors: AppColors, onClick: () -> Unit) {
    Text(tr(label), color = colors.tint, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onClick).padding(vertical = 6.dp))
}
