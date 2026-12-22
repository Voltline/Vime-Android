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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.onClick as semanticClick
import androidx.compose.ui.semantics.onLongClick as semanticHold
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voltline.vime.engine.Candidate
import com.voltline.vime.app.tr
import com.voltline.vime.app.trFmt
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel
import com.voltline.vime.ime.ToolbarItems
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.spokenLabel(label: String): Modifier {
    val localized = tr(label)
    return semantics { contentDescription = localized }
}

/** A tap without a ripple, with the key feedback. */
fun Modifier.tap(c: KeyboardController, onLongPress: (() -> Unit)? = null, action: () -> Unit) =
    semantics(mergeDescendants = true) {
        role = Role.Button
        semanticClick { c.feedback(); action(); true }
        onLongPress?.let { callback -> semanticHold { callback(); true } }
    }.pointerInput(action, onLongPress) {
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
            c.selectedForConversion != null -> {
                val selected = c.selectedForConversion.orEmpty()
                val shown = if (selected.codePointCount(0, selected.length) > 8)
                    selected.substring(0, selected.offsetByCodePoints(0, 8)) + "…" else selected
                Row(Modifier.fillMaxSize().tap(c) { c.convertSelection() }.padding(horizontal = m.toolbarInset),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(trFmt("重新转换「%s」", shown), color = colors.accent, fontSize = m.sp(17f), maxLines = 1)
                }
            }
            c.panel == Panel.EmojiSearch -> EmojiSearchStrip(c, m, colors)
            c.panel == Panel.Numbers && (state.numberForms.isNotEmpty() || c.assistance.calculations.isNotEmpty()) ->
                PunctuationRow(c, m, colors)
            state.composing && (state.candidates.isNotEmpty() || c.originalSelection != null) ->
                CandidateRow(c, m, colors, state.candidates, composing = true, trailing = KeyIcon.ChevronDown) { c.open(Panel.Candidates) }
            // quickCandidateItems: a glide's other words come first.
            !state.composing && c.glideAlternatives.isNotEmpty() -> {
                val words = c.glideAlternatives
                CandidateRow(c, m, colors, remember(words) { words.mapIndexed { i, w -> Candidate(w, null, i, suggestion = true) } },
                    composing = false, trailing = KeyIcon.Close, onPick = { c.chooseGlideAlternative(it.text) }, forgettable = false) {
                    c.dismissGlideAlternatives()
                }
            }
            !state.composing && c.assistance.words.isNotEmpty() -> {
                val words = c.assistance.words
                CandidateRow(c, m, colors, remember(words) { words.mapIndexed { i, w -> Candidate(w, null, i, suggestion = true) } },
                    composing = false, trailing = KeyIcon.Close, onPick = { c.assistance.pick(it.text) }, forgettable = false) {
                    c.assistance.dismiss()
                }
            }
            !state.composing && state.candidates.isNotEmpty() ->
                CandidateRow(c, m, colors, state.candidates, composing = false, trailing = KeyIcon.Close) { c.dismissSuggestions() }
            c.panel == Panel.Numbers && !state.composing -> PunctuationRow(c, m, colors)
            else -> Toolbar(c, m, colors)
        }
    }
}

@Composable
private fun StripNote(text: String, colors: Palette, m: Metrics) {
    Box(Modifier.fillMaxSize().padding(horizontal = m.toolbarInset), contentAlignment = Alignment.CenterStart) {
        Text(tr(text), color = colors.secondary, fontSize = m.sp(15f))
    }
}

/** iOS's idle toolbar: the logo (quick settings, and back), then either a
 *  fresh copy offered for pasting, or the script button, ↶ after a line
 *  deletion and ⌄. */
@Composable
private fun Toolbar(c: KeyboardController, m: Metrics, colors: Palette) {
    val offer = c.clipboardOffer
    val showBrand = c.panel == Panel.Keyboard || c.panel == Panel.Settings
    Row(Modifier.fillMaxSize().padding(horizontal = m.toolbarInset), verticalAlignment = Alignment.CenterVertically) {
        if (showBrand) {
            Box(
                Modifier.size(m.toolbarButton)
                    .spokenLabel(if (c.panel == Panel.Settings) "返回键盘" else "快捷设置")
                    .tap(c) { c.toggleSettings() },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxSize().clip(CircleShape), contentAlignment = Alignment.Center) {
                    val brand = LocalSkinArt.current?.images?.get("brand")
                    if (brand != null) androidx.compose.foundation.Image(brand, null, Modifier.fillMaxSize())
                    else VimeLogo(if (colors.dark && c.prefs.theme == com.voltline.vime.ime.KeyboardTheme.System) VimeBlue else colors.accent, m.toolbarButton * 0.82f)
                }
                // Over the button's edge, so outside its circular clip.
                if (c.prefs.brandGearBadge) BrandGearBadge(m.toolbarButton, colors.board)
            }
        }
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
            Box(Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key)
                .spokenLabel("撤销整行删除")
                .tap(c) { c.undoLineDeletion() },
                contentAlignment = Alignment.Center) { Icon(KeyIcon.Undo, colors.accent, m.toolbarButton * 0.6f) }
            Spacer(Modifier.width(m.toolbarSpacing - m.toolbarButton))
        }
        // 工具栏按钮 (vime.toolbarItems), right-aligned. The reconversion
        // controls take the toolbar over; ⌄ stays, rightmost.
        val items = if (reading != null) listOf(ToolbarItems.DISMISS) else c.prefs.toolbarItems
        for (id in items) {
            if (id == ToolbarItems.DISMISS) continue
            val shown = when (id) {
                ToolbarItems.SCRIPT -> c.state.mode?.let { mode ->
                    ToolbarButton(c, m, colors) { Text(mode, color = colors.secondary, fontSize = m.sp(17f), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
                }
                ToolbarItems.EDIT -> PanelButton(c, m, colors, KeyIcon.Cursor, "文本编辑") { c.open(Panel.Edit) }
                ToolbarItems.CLIPBOARD -> PanelButton(c, m, colors, KeyIcon.Clipboard, "剪贴板") { c.open(Panel.Clipboard) }
                ToolbarItems.EMOJI -> PanelButton(c, m, colors, KeyIcon.Emoji, "表情") { c.open(Panel.Emoji) }
                else -> null
            }
            if (shown != null) Spacer(Modifier.width(m.toolbarSpacing - m.toolbarButton))
        }
        if (ToolbarItems.DISMISS in items) {
            Box(Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key)
                .spokenLabel("收起键盘")
                .tap(c) { c.hideKeyboard() }, contentAlignment = Alignment.Center) {
                Icon(KeyIcon.ChevronDown, colors.secondary, m.toolbarButton * 0.7f)
            }
        }
    }
}

/** A toolbar button that opens a panel (文本编辑, 剪贴板, 表情). */
@Composable
private fun PanelButton(c: KeyboardController, m: Metrics, colors: Palette, icon: KeyIcon, label: String, open: () -> Unit) {
    Box(Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key).spokenLabel(label).tap(c) { open() },
        contentAlignment = Alignment.Center) { Icon(icon, colors.secondary, m.toolbarButton * 0.58f) }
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
private fun RestoreOriginal(c: KeyboardController, m: Metrics, colors: Palette) {
    if (c.originalSelection != null) {
        Text(tr("原文"), color = colors.accent, fontSize = m.sp(16f),
            modifier = Modifier.tap(c) { c.restoreSelection() }.padding(m.h(8f)))
    }
}

/** The reconversion button: ↶ and the reading in the accent, no backing. */
@Composable
private fun ReconvertChip(c: KeyboardController, m: Metrics, colors: Palette, reading: String) {
    Row(
        Modifier.fillMaxHeight().tap(c) { c.reconvert() }.padding(horizontal = m.h(10f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(KeyIcon.Undo, colors.accent, m.v(15f))
        Spacer(Modifier.width(m.h(4f)))
        Text(reading, color = colors.accent, fontSize = m.sp(17f), maxLines = 1)
    }
}

/** Candidates while composing (the first highlighted), or next-word
 *  suggestions after a commit, with the button pinned on the right.
 *  KeyboardView.layoutSubviews: the strip runs from 4 pt to 22 pt short of
 *  the trailing button's centre, 3 pt below the top and above the bottom. */
@Composable
private fun CandidateRow(
    c: KeyboardController, m: Metrics, colors: Palette, candidates: List<Candidate>, composing: Boolean,
    trailing: KeyIcon, onPick: ((Candidate) -> Unit)? = null, forgettable: Boolean = true, onTrailing: () -> Unit,
) {
    val list = rememberLazyListState()
    // refreshCandidateStrip: at most 20 on the strip; a list that only
    // extends the one shown keeps its scroll position, any other returns
    // to the start. The engine keeps the previous list while it computes
    // (stale), so typing does not blank or reshuffle the strip.
    val shown = remember(candidates) { candidates.take(20) }
    val previous = remember { mutableStateOf<List<Candidate>>(emptyList()) }
    LaunchedEffect(shown, composing) {
        val old = previous.value
        val extends = old.isNotEmpty() && shown.size >= old.size && old.indices.all { old[it].text == shown[it].text }
        if (!extends) list.scrollToItem(0)
        previous.value = shown
    }
    // A stale list keeps its look, but a tap on it must not discard the newer letters.
    val current = !c.state.stale || !forgettable
    val visibility = rememberCandidateVisibility(c, list, active = composing && onPick == null)
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        RestoreOriginal(c, m, colors)
        LazyRow(Modifier.weight(1f).fillMaxHeight().padding(vertical = 3.dp), state = list, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = m.h(4f))) {
            val reading = c.state.reconvert
            if (!composing && reading != null) item { ReconvertChip(c, m, colors, reading) }
            itemsIndexed(shown) { index, candidate ->
                Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    // KeyboardCandidateButton.separator: between suggestions only.
                    if (index > 0 && !composing) Box(Modifier.width(0.5.dp).height(m.v(18f)).background(colors.text.copy(alpha = 0.18f)))
                    CandidateCell(c, m, colors, candidate, highlighted = composing && index == 0, first = composing && index == 0,
                        minWidth = if (composing) 0.dp else m.h(56f), modifier = Modifier.fillMaxHeight(), enabled = current,
                        stillShown = { shown.getOrNull(index)?.text == it.text },
                        onLongPress = { if (forgettable) c.promptForget(candidate.index, expanded = false, it) }) {
                        if (onPick != null) onPick(candidate)
                        else c.select(candidate.index, visibility.seenWith(index).mapNotNull { shown.getOrNull(it)?.index })
                    }
                }
            }
        }
        // The divider, 22 pt left of the trailing button's centre.
        Box(Modifier.width(0.5.dp).height(m.v(24f)).background(colors.separator))
        Spacer(Modifier.width(m.h(22f) - m.toolbarButton / 2))
        // No backing while composing or offering suggestions; the ⌄ and ✕ in secondary ink.
        Box(Modifier.size(m.toolbarButton).clip(CircleShape)
            .spokenLabel(if (trailing == KeyIcon.Close) "关闭联想" else "展开候选词")
            .tap(c, action = onTrailing), contentAlignment = Alignment.Center) {
            Icon(trailing, colors.secondary, if (trailing == KeyIcon.Close) m.v(13f) else m.toolbarButton * 0.7f)
        }
        Spacer(Modifier.width(m.toolbarInset))
    }
}

/** KeyboardCandidateButton: 18 pt text (the first candidate medium) with
 *  12 pt either side; the highlight hugs the text, 7 pt wider and 5 pt
 *  taller on each side, rounded up to 10 pt. A reading (ruby) sits centred
 *  over a 17 pt title and takes the note's place. While a finger is down
 *  the cell keeps what it showed, and a release picks that candidate only
 *  if the list still holds it there. */
@Composable
private fun CandidateCell(
    c: KeyboardController, m: Metrics, colors: Palette, candidate: Candidate, highlighted: Boolean, first: Boolean,
    minWidth: Dp, modifier: Modifier = Modifier, start: Boolean = false, lines: Int = 1, enabled: Boolean = true,
    stillShown: (Candidate) -> Boolean = { true },
    onLongPress: (androidx.compose.ui.geometry.Rect) -> Unit = {}, onTap: () -> Unit,
) {
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    // The candidate under the finger, frozen until it lifts.
    var held by remember { mutableStateOf<Candidate?>(null) }
    val touched = remember { arrayOfNulls<Candidate>(1) }
    val shownNow by androidx.compose.runtime.rememberUpdatedState(candidate)
    val enabledNow by androidx.compose.runtime.rememberUpdatedState(enabled)
    val tapNow by androidx.compose.runtime.rememberUpdatedState(onTap)
    val longPressNow by androidx.compose.runtime.rememberUpdatedState(onLongPress)
    val stillNow by androidx.compose.runtime.rememberUpdatedState(stillShown)
    val shown = held ?: candidate
    Box(
        modifier.defaultMinSize(minWidth = minWidth)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
                else {
                    semanticClick {
                        val current = enabledNow && stillNow(shown)
                        if (current) tapNow()
                        current
                    }
                    semanticHold {
                        val current = enabledNow && stillNow(shown)
                        if (current) longPressNow(bounds)
                        current
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        touched[0] = shownNow
                        held = shownNow
                        c.feedback()
                        tryAwaitRelease()
                        held = null
                    },
                    // The release resolves the list touched, never its replacement.
                    onTap = { val was = touched[0]; if (enabledNow && was != null && stillNow(was)) tapNow() },
                    onLongPress = { if (enabledNow) longPressNow(bounds) },
                )
            }
            .padding(horizontal = m.h(5f)),
        contentAlignment = if (start) Alignment.CenterStart else Alignment.Center,
    ) {
        val ruby = shown.ruby
        Column(
            // A background, not a clip: the correction mark overhangs the box.
            Modifier.background(if (highlighted) colors.key else Color.Transparent, RoundedCornerShape(m.v(10f)))
                .padding(horizontal = m.h(7f), vertical = m.v(5f)),
            horizontalAlignment = if (start && ruby == null) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            if (ruby != null) Text(ruby, fontFamily = LocalCandidateFont.current, color = colors.secondary, fontSize = m.sp(10f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            CandidateTitle(m, colors, shown, first, lines, if (ruby != null) 17f else 18f)
            if (ruby == null && shown.note != null) Text(shown.note, fontFamily = LocalCandidateFont.current, color = colors.secondary, fontSize = m.sp(10f), maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The title, with a late correction's changed characters in brand blue
 *  for 1.2 s and the Vime mark over its top-right corner (the lead only). */
@Composable
private fun CandidateTitle(m: Metrics, colors: Palette, candidate: Candidate, first: Boolean, lines: Int, points: Float) {
    val weight = if (first) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal
    val id = candidate.lateId?.takeIf { !candidate.suggestion }
    if (id == null) {
        Text(candidate.text, fontFamily = LocalCandidateFont.current, color = colors.text, fontSize = m.sp(points), maxLines = lines, overflow = TextOverflow.Ellipsis, fontWeight = weight)
        return
    }
    // Only the lead plays; other cells show the settled colours.
    val fresh = remember(id, first) { first && CorrectionPlayback.claim(id) }
    val elapsed = CorrectionPlayback.elapsed(id)
    val still = reducesMotion()
    val blue = remember(id) {
        androidx.compose.animation.core.Animatable(if (elapsed != null && elapsed < CORRECTED_TEXT_MS) 1f else 0f)
    }
    LaunchedEffect(id) {
        val left = CORRECTED_TEXT_MS - (CorrectionPlayback.elapsed(id) ?: CORRECTED_TEXT_MS)
        if (left > 0) {
            kotlinx.coroutines.delay(left)
            if (still) blue.snapTo(0f) else blue.animateTo(0f, androidx.compose.animation.core.tween(CORRECTED_FADE_MS))
        }
    }
    val ink = androidx.compose.ui.graphics.lerp(colors.text, VimeBlue, blue.value)
    val title = androidx.compose.ui.text.buildAnnotatedString {
        var offset = 0
        var at = 0
        val text = candidate.text
        while (at < text.length) {
            val next = text.offsetByCodePoints(at, 1)
            val changed = offset in candidate.lateChanged
            pushStyle(androidx.compose.ui.text.SpanStyle(color = if (changed) ink else colors.text)); append(text, at, next); pop()
            at = next; offset++
        }
    }
    Box {
        Text(title, fontSize = m.sp(points), fontFamily = LocalCandidateFont.current, maxLines = lines, overflow = TextOverflow.Ellipsis, fontWeight = weight)
        if (first) CorrectionMark(play = fresh, Modifier.align(Alignment.TopEnd).offset(x = CorrectionMarkSide - 1.dp, y = -CorrectionMarkSide / 2))
    }
}

/** KeyboardCalculation.symbols: the number page's shortcut symbols. */
private fun numberSymbols(nineKey: Boolean, language: String): List<String> = when {
    nineKey && language == "chinese" -> listOf("。", "？", "！", "…", "-", "&", ".", "%", "：", "=", "@", "¥", "€", "$", "〜", "#", "（", "）", "「", "」", "[", "]")
    nineKey && language == "japanese" -> listOf("。", "？", "！", "…", "「", "」", "-", "：", "%", "&", ".", "=", "@", "¥", "€", "$", "〜", "#", "（", "）", "[", "]")
    nineKey -> listOf(".", "?", "!", "…", "-", "&", ",", "%", ":", "=", "@", "¥", "€", "$", "~", "#", "(", ")", "[", "]")
    language == "chinese" || language == "japanese" -> listOf("+", "−", "×", "÷", "%", "=", "@", "¥", "€", "$", "…", "〜", "#", "（", "）", "「", "」", "[", "]")
    else -> listOf("+", "−", "×", "÷", "%", "=", "@", "¥", "€", "$", "…", "~", "#", "(", ")", "[", "]")
}

/** The number page's quick candidates (KeyboardQuickCandidateStrip): its
 *  symbols in the candidate strip's place, at least 44 pt each, then the
 *  divider and ⌄ on its key backing. */
@Composable
private fun PunctuationRow(c: KeyboardController, m: Metrics, colors: Palette) {
    val symbols = if (c.editorField.phone) listOf("+", "*", "#", "-", "(", ")", ",", ";")
        else numberSymbols(c.prefs.nineKeyNumbers, if (c.state.english) "english" else c.state.language)
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f).fillMaxHeight().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = m.h(4f))) {
            itemsIndexed(c.state.numberForms + c.assistance.calculations) { _, choice ->
                Box(Modifier.defaultMinSize(minWidth = m.h(44f)).fillMaxHeight().tap(c) {
                    if (c.composing) c.chooseNumberForm(choice) else c.assistance.pick(choice)
                }.padding(horizontal = m.h(10f)), contentAlignment = Alignment.Center) {
                    Text(choice, color = colors.accent, fontSize = m.sp(18f), maxLines = 1)
                }
            }
            itemsIndexed(symbols) { index, mark ->
                Box(Modifier.defaultMinSize(minWidth = m.h(44f)).fillMaxHeight().tap(c) { c.numberKey(mark) }.padding(horizontal = m.h(12f)),
                    contentAlignment = Alignment.Center) {
                    Text(mark, color = colors.text, fontSize = m.sp(18f), maxLines = 1,
                        fontWeight = if (index == 0) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal)
                }
            }
        }
        Box(Modifier.width(0.5.dp).height(m.v(24f)).background(colors.separator))
        Spacer(Modifier.width(m.h(22f) - m.toolbarButton / 2))
        Box(Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key).tap(c) { c.hideKeyboard() },
            contentAlignment = Alignment.Center) { Icon(KeyIcon.ChevronDown, colors.secondary, m.toolbarButton * 0.7f) }
        Spacer(Modifier.width(m.toolbarInset))
    }
}

/** The expanded candidate panel (KeyboardView.layoutSubviews, panel ==
 *  .candidates): the range or 候选词, the 缩短/延长/整句 capsules and ⌃ in
 *  the toolbar; below, candidates flowing over three columns. */
@Composable
fun ExpandedCandidates(c: KeyboardController, m: Metrics, colors: Palette) {
    val state = c.state
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight)) {
        Row(Modifier.fillMaxWidth().height(m.header).padding(horizontal = m.toolbarInset), verticalAlignment = Alignment.CenterVertically) {
            RestoreOriginal(c, m, colors)
            Text(state.range ?: tr("候选词"), color = colors.text, fontSize = m.sp(16f), maxLines = 1,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.weight(1f).padding(end = m.h(8f)))
            if (state.range != null) {
                for ((title, delta) in listOf("缩短" to -1, "延长" to 1, "整句" to 0)) {
                    Row(
                        Modifier.padding(end = m.h(8f)).height(m.toolbarButton).defaultMinSize(minWidth = m.h(44f))
                            .clip(RoundedCornerShape(50)).background(colors.key).tap(c) { c.adjustRange(delta) }
                            .padding(horizontal = m.h(10f)),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                    ) {
                        if (delta < 0) { Icon(KeyIcon.LineStart, colors.accent, m.v(13f)); Spacer(Modifier.width(m.h(3f))) }
                        Text(tr(title), color = colors.accent, fontSize = m.sp(15f), maxLines = 1,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                        if (delta > 0) { Spacer(Modifier.width(m.h(3f))); Icon(KeyIcon.LineEnd, colors.accent, m.v(13f)) }
                    }
                }
            }
            Box(
                Modifier.size(m.toolbarButton).clip(CircleShape).background(colors.key)
                    .spokenLabel("收起候选词")
                    .tap(c) { c.close() },
                contentAlignment = Alignment.Center,
            ) { Icon(KeyIcon.ChevronUp, colors.secondary, m.toolbarButton * 0.7f) }
        }
        if (state.syllables.isNotEmpty()) {
            val railWidth = m.h(64f)
            Row(Modifier.fillMaxWidth().weight(1f)) {
                val scroll = rememberScrollState()
                LaunchedEffect(state.syllables) { scroll.scrollTo(0) }
                Column(Modifier.width(railWidth).fillMaxHeight().verticalScroll(scroll)) {
                    state.syllables.forEach { syllable ->
                        val active = syllable == state.syllable
                        val color = when {
                            active -> colors.accent
                            syllable in state.correctedSyllables -> colors.secondary
                            else -> colors.text
                        }
                        val action = if (state.stale || active) Modifier.semantics {
                            role = Role.Button
                            if (state.stale) disabled()
                        } else Modifier.tap(c) { c.chooseSyllable(syllable) }
                        Box(Modifier.fillMaxWidth().height(m.v(46f)).padding(horizontal = m.h(3f), vertical = m.v(2f))
                            .clip(RoundedCornerShape(m.h(6f)))
                            .background(if (active) colors.key else Color.Transparent)
                            .semantics(mergeDescendants = true) { selected = active }.then(action),
                            contentAlignment = Alignment.Center) {
                            FitText(syllable, color, m.sp(17f), 0.7f)
                        }
                    }
                }
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(colors.separator))
                CandidateFlow(c, m, colors, Modifier.weight(1f).fillMaxHeight(), availableWidth = m.width - railWidth)
            }
        } else {
            CandidateFlow(c, m, colors, Modifier.fillMaxWidth().weight(1f), availableWidth = m.width)
        }
    }
}

/** KeyboardCandidatePanelLayout: each candidate spans the columns its
 *  width needs, a row's last candidate stretches to the row's end, and one
 *  wider than the whole row wraps to two lines. */
@Composable
private fun CandidateFlow(c: KeyboardController, m: Metrics, colors: Palette, modifier: Modifier, availableWidth: Dp = m.width) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val font = m.sp(18f)
    val candidates = c.expanded
    // Portrait phone: 8 pt in from the left, 12 pt from the right, 3 columns 5 pt apart.
    val columns = 3
    val panelWidth = (availableWidth - m.h(20f)).coerceAtLeast(1.dp)
    val cell = panelWidth / columns
    val gap = m.h(5f)
    val rowWidth = cell * columns - gap
    val rows = remember(candidates, m, availableWidth) {
        val spans = candidates.mapIndexed { index, candidate ->
            val weight = if (index == 0) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal
            val text = with(density) {
                measurer.measure(candidate.text, androidx.compose.ui.text.TextStyle(fontSize = font, fontWeight = weight), maxLines = 1)
                    .size.width.toDp()
            }
            val width = text + m.h(24f)
            val span = kotlin.math.ceil(((width + gap) / cell).toDouble()).toInt().coerceIn(1, columns)
            Triple(index, span, if (span == columns && width > rowWidth) 2 else 1)
        }
        buildList {
            var row = mutableListOf<Triple<Int, Int, Int>>()
            var used = 0
            for (item in spans) {
                if (used > 0 && used + item.second > columns) { add(row); row = mutableListOf(); used = 0 }
                row += item; used += item.second
                if (used == columns) { add(row); row = mutableListOf(); used = 0 }
            }
            if (row.isNotEmpty()) add(row)
        }
    }
    // selectCandidate: a pick that leaves input open lists the rest from
    // its top, not at the depth the old list was scrolled to.
    val listState = rememberLazyListState()
    LaunchedEffect(c.state.syllable) { listState.scrollToItem(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.foundation.lazy.LazyColumn(modifier.padding(start = m.h(8f)), state = listState) {
        itemsIndexed(rows) { rowIndex, row ->
            val lines = row.maxOf { it.third }
            val extra = if (lines > 1) m.v(22f) else 0.dp
            val full = rowIndex < rows.lastIndex || row.sumOf { it.second } == columns
            Row(Modifier.padding(bottom = m.v(46f - 41f)), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEachIndexed { position, (index, span, itemLines) ->
                    // A full row's last candidate takes whatever columns are left.
                    val width = if (position == row.lastIndex && full)
                        rowWidth - cell * row.dropLast(1).sumOf { it.second }
                    else cell * span - gap
                    val candidate = candidates[index]
                    CandidateCell(c, m, colors, candidate, highlighted = index == 0, first = index == 0, minWidth = 0.dp,
                        modifier = Modifier.width(width).height(m.v(41f) + extra), lines = itemLines,
                        enabled = !c.state.stale,
                        stillShown = { !c.state.stale && c.expanded.getOrNull(index) == it },
                        onLongPress = { c.promptForget(candidate.index, expanded = true, it) }) {
                        scope.launch { listState.scrollToItem(0) }
                        c.selectExpanded(candidate.index)
                    }
                }
            }
        }
    }
}
