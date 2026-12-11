package com.voltline.vime.keyboard

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voltline.vime.engine.Candidate
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel

/** A tap without a ripple, with the key feedback. */
fun Modifier.tap(c: KeyboardController, onLongPress: (() -> Unit)? = null, action: () -> Unit) = pointerInput(action, onLongPress) {
    detectTapGestures(onPress = { c.feedback() }, onTap = { action() }, onLongPress = onLongPress?.let { { _ -> it() } })
}

/** The row above the keys: the toolbar, candidates, or suggestions. */
@Composable
fun Strip(c: KeyboardController, m: Metrics, colors: Palette) {
    val state = c.state
    Box(Modifier.fillMaxWidth().height(m.header)) {
        when {
            c.failed -> StripNote("引擎启动失败", colors, m)
            !c.ready -> StripNote("正在准备词库…", colors, m)
            c.panel == Panel.EmojiSearch -> EmojiSearchStrip(c, m, colors)
            state.composing && state.candidates.isNotEmpty() ->
                CandidateRow(c, m, colors, state.candidates, composing = true, trailing = KeyIcon.ChevronDown) { c.open(Panel.Candidates) }
            !state.composing && state.candidates.isNotEmpty() ->
                CandidateRow(c, m, colors, state.candidates, composing = false, trailing = KeyIcon.Close) { c.dismissSuggestions() }
            c.panel == Panel.Numbers && c.prefs.nineKeyNumbers && !state.composing -> PunctuationRow(c, m, colors)
            else -> Toolbar(c, m, colors)
        }
    }
}

@Composable
private fun StripNote(text: String, colors: Palette, m: Metrics) {
    Box(Modifier.fillMaxSize().padding(horizontal = m.toolbarInset), contentAlignment = Alignment.CenterStart) {
        Text(text, color = colors.secondary, fontSize = m.sp(15f))
    }
}

/** iOS's idle toolbar: the logo (quick settings, and back), then either a
 *  fresh copy offered for pasting, or the script button, ↶ after a line
 *  deletion and ⌄. */
@Composable
private fun Toolbar(c: KeyboardController, m: Metrics, colors: Palette) {
    val offer = c.clipboardOffer
    Row(Modifier.fillMaxSize().padding(horizontal = m.toolbarInset), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(m.toolbarButton).clip(CircleShape).tap(c) { c.toggleSettings() },
            contentAlignment = Alignment.Center,
        ) { VimeLogo(if (colors.dark && c.prefs.theme == com.voltline.vime.ime.KeyboardTheme.System) VimeBlue else colors.accent, m.toolbarButton * 0.82f) }
        if (offer != null) {
            ClipboardOffer(c, m, colors, offer)
            return@Row
        }
        val reading = c.state.reconvert
        if (reading != null) {
            Spacer(Modifier.width(m.h(8f)))
            ReconvertChip(c, m, colors, reading)
        }
        Spacer(Modifier.weight(1f))
        if (c.deletedLine != null) {
            Box(Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key).tap(c) { c.undoLineDeletion() },
                contentAlignment = Alignment.Center) { Icon(KeyIcon.Undo, colors.accent, m.toolbarButton * 0.6f) }
            Spacer(Modifier.width(m.toolbarSpacing - m.toolbarButton))
        }
        val mode = c.state.mode
        if (mode != null) {
            ToolbarButton(c, m, colors) { Text(mode, color = colors.text, fontSize = m.sp(17f)) }
            Spacer(Modifier.width(m.toolbarSpacing - m.toolbarButton))
        }
        Box(Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key).tap(c) { c.hideKeyboard() }, contentAlignment = Alignment.Center) {
            Icon(KeyIcon.ChevronDown, colors.text, m.toolbarButton * 0.7f)
        }
    }
}

/** ClipboardSuggestionView: the copy on one line (line breaks as ↵), a tap
 *  pastes it, ✕ puts it away (it stays in the history). */
@Composable
private fun androidx.compose.foundation.layout.RowScope.ClipboardOffer(c: KeyboardController, m: Metrics, colors: Palette, text: String) {
    val preview = text.take(160).replace("\r", "").replace("\n", " ↵ ").replace("\t", " ")
    Spacer(Modifier.width(m.h(8f)))
    Row(Modifier.weight(1f).fillMaxHeight().tap(c) { c.pasteOffer() }.padding(start = m.h(4f), end = m.h(6f)),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(KeyIcon.Clipboard, colors.secondary, m.v(18f))
        Spacer(Modifier.width(m.h(8f)))
        Text(preview, color = colors.text, fontSize = m.sp(18f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
    Box(Modifier.width(m.h(44f)).fillMaxHeight().tap(c) { c.consumeOffer() }, contentAlignment = Alignment.Center) {
        Icon(KeyIcon.Close, colors.secondary, m.v(14f))
    }
}

@Composable
private fun ToolbarButton(c: KeyboardController, m: Metrics, colors: Palette, content: @Composable () -> Unit) {
    Box(Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key).tap(c) { c.togglePrimaryVariant() },
        contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun ReconvertChip(c: KeyboardController, m: Metrics, colors: Palette, reading: String) {
    Box(
        Modifier.height(m.v(30f)).clip(RoundedCornerShape(m.v(15f))).background(colors.accent.copy(alpha = 0.14f))
            .tap(c) { c.reconvert() }.padding(horizontal = m.h(10f)),
        contentAlignment = Alignment.Center,
    ) { Text("↶ $reading", color = colors.accent, fontSize = m.sp(15f), maxLines = 1) }
}

/** Candidates while composing (the first in a pill), or next-word
 *  suggestions after a commit, with the button pinned on the right. */
@Composable
private fun CandidateRow(
    c: KeyboardController, m: Metrics, colors: Palette, candidates: List<Candidate>, composing: Boolean,
    trailing: KeyIcon, onTrailing: () -> Unit,
) {
    val list = rememberLazyListState()
    LaunchedEffect(candidates.firstOrNull()?.text, composing) { list.scrollToItem(0) }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f).fillMaxHeight(), state = list, verticalAlignment = Alignment.CenterVertically,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = m.h(6f))) {
            val reading = c.state.reconvert
            if (!composing && reading != null) item {
                Box(Modifier.padding(end = m.h(6f))) { ReconvertChip(c, m, colors, reading) }
            }
            itemsIndexed(candidates) { index, candidate ->
                val lead = composing && index == 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0 && !composing) Divider(m, colors)
                    CandidateCell(c, m, colors, candidate, lead, minWidth = m.h(if (composing) 52f else 66f),
                        onLongPress = { c.promptForget(index, expanded = false, it) }) { c.select(index) }
                }
            }
        }
        Divider(m, colors)
        Box(Modifier.width(m.h(44f)).fillMaxHeight().tap(c, action = onTrailing), contentAlignment = Alignment.Center) {
            Icon(trailing, colors.text, m.v(26f))
        }
    }
}

@Composable
private fun Divider(m: Metrics, colors: Palette) {
    Box(Modifier.width(1.dp).height(m.header / 3).background(colors.divider))
}

@Composable
private fun CandidateCell(
    c: KeyboardController, m: Metrics, colors: Palette, candidate: Candidate, lead: Boolean, minWidth: Dp,
    height: Dp = m.v(36f), start: Boolean = false, onLongPress: (androidx.compose.ui.geometry.Rect) -> Unit = {}, onTap: () -> Unit,
) {
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    Box(
        Modifier.defaultMinSize(minWidth = minWidth).height(height)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .clip(RoundedCornerShape(KEY_RADIUS.dp)).background(if (lead) colors.key else Color.Transparent)
            .tap(c, onLongPress = { onLongPress(bounds) }, action = onTap).padding(horizontal = m.h(10f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally) {
            Text(candidate.text, color = colors.text, fontSize = m.sp(17f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (candidate.note != null) Text(candidate.note, color = colors.secondary, fontSize = m.sp(10f), maxLines = 1)
        }
    }
}

/** Punctuation over the number pad. */
@Composable
private fun PunctuationRow(c: KeyboardController, m: Metrics, colors: Palette) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            for (mark in numberPunctuation) {
                Box(Modifier.width(m.h(48f)).fillMaxHeight().tap(c) { c.literal(mark) }, contentAlignment = Alignment.Center) {
                    Text(mark, color = colors.text, fontSize = m.sp(19f))
                }
            }
        }
        Box(
            Modifier.padding(horizontal = m.toolbarInset).size(m.v(34f)).clip(CircleShape).background(colors.key).tap(c) { c.hideKeyboard() },
            contentAlignment = Alignment.Center,
        ) { Icon(KeyIcon.ChevronDown, colors.text, m.v(24f)) }
    }
}

/** The expanded candidate panel: the reading, 缩短/延长/整句, ⌃, and every
 *  candidate in columns sized to the longest one, the first highlighted. */
@Composable
fun ExpandedCandidates(c: KeyboardController, m: Metrics, colors: Palette) {
    val state = c.state
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight)) {
        Row(Modifier.fillMaxWidth().height(m.header).padding(horizontal = m.toolbarInset), verticalAlignment = Alignment.CenterVertically) {
            Text(state.range ?: state.preedit, color = colors.text, fontSize = m.sp(17f), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (state.range != null) {
                for ((title, delta) in listOf("⇤ 缩短" to -1, "延长 ⇥" to 1, "整句" to 0)) {
                    Box(
                        Modifier.padding(end = m.h(6f)).height(m.v(34f)).clip(RoundedCornerShape(m.v(17f)))
                            .background(colors.key).tap(c) { c.adjustRange(delta) }.padding(horizontal = m.h(12f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(title, color = colors.accent, fontSize = m.sp(16f), maxLines = 1) }
                }
            }
            Box(
                Modifier.size(m.v(34f)).clip(CircleShape).background(colors.key).tap(c) { c.close() },
                contentAlignment = Alignment.Center,
            ) { Icon(KeyIcon.ChevronUp, colors.text, m.v(24f)) }
        }
        val longest = c.expanded.take(40).maxOfOrNull { it.text.length } ?: 1
        val columns = when { longest <= 2 -> 6; longest <= 4 -> 4; else -> 3 }
        LazyVerticalGrid(
            GridCells.Fixed(columns), Modifier.fillMaxWidth().weight(1f).padding(horizontal = m.h(6f)),
        ) {
            gridItemsIndexed(c.expanded) { index, candidate ->
                Box(Modifier.padding(vertical = m.v(4f)), contentAlignment = if (columns == 6) Alignment.Center else Alignment.CenterStart) {
                    CandidateCell(c, m, colors, candidate, lead = index == 0, minWidth = m.h(44f), height = m.v(48f), start = columns != 6,
                        onLongPress = { c.promptForget(index, expanded = true, it) }) { c.selectExpanded(index) }
                }
            }
        }
    }
}
