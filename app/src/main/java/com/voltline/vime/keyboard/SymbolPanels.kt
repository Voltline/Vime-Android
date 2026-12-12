package com.voltline.vime.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import com.voltline.vime.app.tr
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voltline.vime.engine.GlyphSupport
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel
import com.voltline.vime.ime.SymbolGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.roundToInt

// KeyboardSymbolPanel.swift on a portrait phone. The panel covers the toolbar:
// categories from 8 pt down, 30 pt tall, the grid 2 pt below them. The emoji
// panel ends in a 42 pt bar 4 pt above the bottom (ABC, 表情/颜文字, search,
// ⌫); the symbol panel has none, its pages leave the last row's ends to ABC
// and ⌫. Points are on the 440 basis: `m.h` across, `m.v` down.

/** Emoji this device's font draws (KeyboardEmojiAvailability on iOS). */
internal fun drawable(text: String) = GlyphSupport.canDisplayCluster(text)

private const val CATEGORY_TOP = 8f
private const val GRID_TOP = CATEGORY_TOP + 30f + 2f
private const val BOTTOM_GAP = 4f
private const val BAR_HEIGHT = 42f

/** The panel's height in vertical points (the toolbar and key plane). */
private fun Metrics.panelPoints(): Float = header.value / vertical + Metrics.PLANE_HEIGHT

/** 符号: pages of 7 × 5 keys, ABC and ⌫ at the last row's ends. */
@Composable
fun SymbolsPanel(c: KeyboardController, m: Metrics, colors: Palette) {
    val catalogs = c.catalogs
    val groups = remember(catalogs) {
        catalogs?.symbols.orEmpty().map { SymbolGroup(it.name, it.items.filter(GlyphSupport::canDisplayText)) }
            .filter { it.items.isNotEmpty() }
    }
    val gridHeight = m.panelPoints() - GRID_TOP - BOTTOM_GAP
    val spec = PageSpec.of(m, columns = 7, gap = 6f, rows = 5, height = gridHeight, framed = true)
    Box(Modifier.fillMaxWidth().height(m.header + m.planeHeight)) {
        PagedSections(c, m, colors, groups, spec, keyFont = 21f, gridHeight = gridHeight) { symbol ->
            catalogs?.symbolVariants?.get(symbol).orEmpty().filter(GlyphSupport::canDisplayText)
        }
        // ABC and ⌫ hold the ends of the last row, above the pages.
        val keyTop = GRID_TOP + spec.top + (spec.rows - 1) * spec.stride
        Box(
            Modifier.offset(m.h(spec.inset), m.v(keyTop)).size(m.h(spec.width), m.v(spec.cell))
                .clip(RoundedCornerShape(m.h(8f))).background(colors.accent).tap(c) { c.close() },
            contentAlignment = Alignment.Center,
        ) { FitText("ABC", colors.onAccent, m.sp(16f), 0.7f, fontWeight = FontWeight.Medium) }
        DeleteKey(c, m, colors, Modifier.offset(m.h(spec.inset + (spec.columns - 1) * (spec.width + spec.gap)), m.v(keyTop))
            .size(m.h(spec.width), m.v(spec.cell)))
    }
}

/** 表情 and 颜文字: emoji in columns that scroll sideways, kaomoji in pages
 *  of 3 × 4, and the bottom bar. */
@Composable
fun EmojiPanel(c: KeyboardController, m: Metrics, colors: Palette) {
    val catalogs = c.catalogs
    var kaomoji by remember { mutableStateOf(false) }
    val groups = remember(catalogs) {
        catalogs?.emoji.orEmpty().map { SymbolGroup(it.name, it.items.filter(::drawable)) }.filter { it.items.isNotEmpty() }
    }
    val total = m.panelPoints()
    val barY = total - BOTTOM_GAP - BAR_HEIGHT
    val gridHeight = barY - 4f - GRID_TOP
    var toned by remember { mutableStateOf<Pair<String, Rect>?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxWidth().height(m.header + m.planeHeight).onGloballyPositioned { origin = it.boundsInRoot().topLeft }) {
        if (kaomoji) {
            val spec = PageSpec.of(m, columns = 3, gap = 6f, rows = 4, height = gridHeight, framed = false)
            PagedSections(c, m, colors, catalogs?.kaomoji.orEmpty(), spec, keyFont = 17f, gridHeight = gridHeight) { emptyList() }
        } else {
            EmojiColumns(c, m, colors, groups, gridHeight) { emoji, bounds -> toned = emoji to bounds.translate(-origin) }
        }
        // The bottom bar: ABC as wide as the number page's, ⌫ alike at the
        // right, search a square key 6 pt left of it, the slider between.
        val wide = 59.8f
        val left = 5f
        val right = 435f
        val searchX = right - wide - 6f - BAR_HEIGHT
        Box(
            Modifier.offset(m.h(left), m.v(barY)).size(m.h(wide), m.v(BAR_HEIGHT)).clip(RoundedCornerShape(m.h(8f)))
                .background(colors.accent).tap(c) { c.close() },
            contentAlignment = Alignment.Center,
        ) { FitText("ABC", colors.onAccent, m.sp(16f), 0.7f, fontWeight = FontWeight.Medium) }
        Segmented(
            c, m, colors, listOf("表情", "颜文字"), if (kaomoji) 1 else 0,
            Modifier.offset(m.h(left + wide + 8f), m.v(barY + 3f)).size(m.h(searchX - 8f - left - wide - 8f), m.v(BAR_HEIGHT - 6f)),
        ) { index -> if (kaomoji != (index == 1)) { kaomoji = index == 1; toned = null } }
        Box(
            Modifier.offset(m.h(searchX), m.v(barY)).size(m.h(BAR_HEIGHT), m.v(BAR_HEIGHT)).clip(RoundedCornerShape(m.h(8f)))
                .background(colors.utility).spokenLabel("搜索").tap(c) { c.open(Panel.EmojiSearch) },
            contentAlignment = Alignment.Center,
        ) { Icon(KeyIcon.Search, colors.text, m.v(19f)) }
        DeleteKey(c, m, colors, Modifier.offset(m.h(right - wide), m.v(barY)).size(m.h(wide), m.v(BAR_HEIGHT)))
        toned?.let { (emoji, anchor) ->
            val variants = catalogs?.tones?.get(emoji).orEmpty().filter(GlyphSupport::canDisplayCluster)
            val shown = c.prefs.emojiTones[emoji]?.takeIf { it in variants } ?: emoji
            TonePicker(c, m, colors, variants, base = emoji, shown = shown, anchor = anchor) { toned = null }
        }
    }
}

/** ⌫ in the panels: deletes on touch down, then repeats after 0.45 s every 0.09 s. */
@Composable
private fun DeleteKey(c: KeyboardController, m: Metrics, colors: Palette, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    Box(
        modifier.clip(RoundedCornerShape(m.h(8f))).background(colors.utility).spokenLabel("退格").semantics {
            onClick { c.backspace(); true }
        }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown().consume()
                c.feedback(); c.backspace()
                val repeat = scope.launch {
                    delay(450)
                    while (true) { c.backspace(); delay(90) }
                }
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                repeat.cancel()
            }
        },
        contentAlignment = Alignment.Center,
    ) { Icon(KeyIcon.Backspace, colors.text, m.v(22f)) }
}

/** iOS's UISegmentedControl on the utility colour, the chosen segment on the key colour. */
@Composable
private fun Segmented(
    c: KeyboardController, m: Metrics, colors: Palette, titles: List<String>, selected: Int, modifier: Modifier, onSelect: (Int) -> Unit,
) {
    Row(modifier.clip(RoundedCornerShape(m.v(9f))).background(colors.utility).padding(m.v(2f))) {
        titles.forEachIndexed { index, title ->
            val chosen = index == selected
            Box(
                Modifier.weight(1f).height(m.v(BAR_HEIGHT - 10f)).clip(RoundedCornerShape(m.v(7f)))
                    .background(if (chosen) colors.key else Color.Transparent).tap(c) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(tr(title), color = colors.text, fontSize = m.sp(13f), maxLines = 1,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

/** The category tabs: at least 52 pt, the title's width plus 16; the
 *  utility-coloured indicator slides between neighbours as the grid scrolls
 *  (`progress`: section index plus the fraction into the next). */
@Composable
private fun Categories(
    c: KeyboardController, m: Metrics, colors: Palette, titles: List<String>, progress: Float, onSelect: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val frames = remember(titles) { mutableStateListOf<Pair<Float, Float>>().apply { repeat(titles.size) { add(0f to 0f) } } }
    val selectedIndex = progress.roundToInt().coerceIn(0, (titles.size - 1).coerceAtLeast(0))
    // Progress is a value from the pager/list, not snapshot state. Calculate
    // from this frame's value, just like the selected label above.
    val indicator = categoryIndicator(frames, progress)
    val inset = with(density) { m.h(8f).toPx() }
    // Keep the indicator in the middle of the bar.
    LaunchedEffect(indicator, scroll.maxValue, scroll.viewportSize, inset) {
        val (x, w) = indicator ?: return@LaunchedEffect
        val target = (inset + x + w / 2 - scroll.viewportSize / 2f).roundToInt().coerceIn(0, scroll.maxValue)
        scroll.scrollTo(target)
    }
    Box(Modifier.offset(y = m.v(CATEGORY_TOP)).fillMaxWidth().height(m.v(30f))) {
        Box(Modifier.horizontalScroll(scroll).padding(horizontal = m.h(8f))) {
            indicator?.let { (x, w) ->
                Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToInt(), 0) }
                    .size(with(density) { w.toDp() }, m.v(28f)).clip(RoundedCornerShape(m.v(8f))).background(colors.utility))
            }
            Row {
                titles.forEachIndexed { index, title ->
                    Box(
                        Modifier.padding(end = if (index < titles.lastIndex) m.h(4f) else 0.dp)
                            .onPlaced { frames[index] = it.positionInParent().x to it.size.width.toFloat() }
                            .height(m.v(28f)).defaultMinSize(minWidth = m.h(52f)).semantics { selected = index == selectedIndex }.tap(c) { onSelect(index) }
                            .padding(horizontal = m.h(8f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tr(title), color = if (index == selectedIndex) colors.accent else colors.text, fontSize = m.sp(14f), maxLines = 1)
                    }
                }
            }
        }
    }
}

/** A paged section's geometry (SymbolLayout.Spec and Section), in points. */
private class PageSpec(
    val columns: Int, val rows: Int, val width: Float, val gap: Float, val cell: Float, val stride: Float,
    val top: Float, val inset: Float, val framed: Boolean,
) {
    val perPage get() = columns * rows - if (framed) 2 else 0

    companion object {
        fun of(m: Metrics, columns: Int, gap: Float, rows: Int, height: Float, framed: Boolean): PageSpec {
            val page = m.width.value / m.scale
            val width = floor((page - 12f - (columns - 1) * gap) / columns)
            val rowGap = 8f
            val cell = minOf(46f, (height - 6f - (rows - 1) * rowGap) / rows).coerceAtLeast(1f)
            val top = ((height - rows * cell - (rows - 1) * rowGap) / 2).coerceAtLeast(0f)
            val inset = ((page - columns * (width + gap) + gap) / 2).coerceAtLeast(0f)
            return PageSpec(columns, rows, width, gap, cell, cell + rowGap, top, inset, framed)
        }
    }
}

/** Symbols and kaomoji: every section in pages, the tabs following the pages. */
@Composable
private fun BoxScope.PagedSections(
    c: KeyboardController, m: Metrics, colors: Palette, groups: List<SymbolGroup>, spec: PageSpec, keyFont: Float,
    gridHeight: Float, variants: (String) -> List<String>,
) {
    // (section, items on the page)
    val pages = remember(groups, spec.perPage) {
        groups.flatMapIndexed { section, group -> group.items.chunked(spec.perPage.coerceAtLeast(1)).map { section to it } }
    }
    val starts = remember(pages) { groups.indices.map { section -> pages.indexOfFirst { it.first == section }.coerceAtLeast(0) } }
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val progress by remember(pages) {
        derivedStateOf {
            val page = pager.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            val fraction = pager.currentPageOffsetFraction
            val base = pages.getOrNull(page)?.first ?: 0
            val next = pages.getOrNull(if (fraction >= 0) page + 1 else page - 1)?.first ?: base
            if (next == base) base.toFloat() else if (fraction >= 0) base + fraction else base - 1 + (1 + fraction)
        }
    }
    Categories(c, m, colors, groups.map { it.name }, progress) { index -> c.feedback(); scope.launch { pager.scrollToPage(starts[index]) } }
    var showing by remember { mutableStateOf<List<String>?>(null) }
    HorizontalPager(pager, Modifier.offset(y = m.v(GRID_TOP)).fillMaxWidth().height(m.v(gridHeight)), beyondViewportPageCount = 1) { index ->
        val items = pages.getOrNull(index)?.second.orEmpty()
        Box(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, item ->
                val row = i / spec.columns
                val column = i % spec.columns + if (spec.framed && row == spec.rows - 1) 1 else 0
                val forms = variants(item)
                Box(
                    Modifier.offset(m.h(spec.inset + column * (spec.width + spec.gap)), m.v(spec.top + row * spec.stride))
                        .size(m.h(spec.width), m.v(spec.cell))
                        .drawBehind {
                            // SymbolCell.keyStyle: a key with its bottom shadow.
                            val r = CornerRadius(m.h(7f).toPx())
                            drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(0f, 1.dp.toPx()), size, r)
                            drawRoundRect(colors.key, Offset.Zero, size, r)
                        }
                        .semantics(mergeDescendants = true) {
                            onClick { c.literal(item); true }
                            if (forms.isNotEmpty()) onLongClick { showing = listOf(item) + forms; true }
                        }
                        .pointerInput(item) {
                            detectTapGestures(
                                onPress = { c.feedback() },
                                onLongPress = { if (forms.isNotEmpty()) showing = listOf(item) + forms },
                                onTap = { c.literal(item) },
                            )
                        }
                        .padding(horizontal = m.h(3f), vertical = m.v(2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    FitText(item, colors.text, m.sp(if (item.length > 3) keyFont * 0.7f else keyFont), 0.5f)
                }
            }
        }
    }
    showing?.let { values -> VariantsRow(c, m, colors, values) { showing = null } }
}

/** A held symbol's other forms, chosen with a tap. */
@Composable
private fun VariantsRow(c: KeyboardController, m: Metrics, colors: Palette, values: List<String>, dismiss: () -> Unit) {
    androidx.compose.ui.window.Popup(alignment = Alignment.TopCenter, offset = androidx.compose.ui.unit.IntOffset(0, -140), onDismissRequest = dismiss) {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(colors.key.copy(alpha = 1f)).padding(4.dp)) {
            for (value in values) Box(
                Modifier.size(m.h(40f)).tap(c) { c.literal(value); dismiss() },
                contentAlignment = Alignment.Center,
            ) { Text(value, color = colors.text, fontSize = m.sp(26f)) }
        }
    }
}

/** Emoji fill columns top to bottom: as many columns as 42 pt fit (at least
 *  five), 4 pt apart, each section 6 pt in from its ends. */
@Composable
private fun BoxScope.EmojiColumns(
    c: KeyboardController, m: Metrics, colors: Palette, groups: List<SymbolGroup>, gridHeight: Float,
    onHold: (String, Rect) -> Unit,
) {
    val tones = c.catalogs?.tones.orEmpty()
    val page = m.width.value / m.scale
    val fit = maxOf(5, ((page - 8f) / 42f).toInt())
    val gap = 4f
    val width = floor((page - 12f - (fit - 1) * gap) / fit)
    val rows = 5
    val cell = minOf(40f, (gridHeight - 4f) / rows).coerceAtLeast(1f)
    val top = minOf(2f, ((gridHeight - cell) / 2).coerceAtLeast(0f))
    val stride = if (rows > 1) ((gridHeight - 2 * top - cell) / (rows - 1)).coerceAtLeast(0f) else 0f
    // One list item per column: (section, emoji in it, leading inset, trailing inset).
    class Column(val section: Int, val items: List<String>, val lead: Float, val trail: Float)
    val columns = remember(groups, width) {
        groups.flatMapIndexed { section, group ->
            val chunks = group.items.chunked(rows)
            chunks.mapIndexed { i, items ->
                Column(section, items, if (i == 0) 6f else 0f, if (i == chunks.lastIndex) 6f else gap)
            }
        }
    }
    // Each section's start, in points, for the tabs.
    val starts = remember(columns) {
        var x = 0f
        val result = FloatArray(groups.size)
        columns.forEach { column ->
            if (column.lead > 0) result[column.section] = x
            x += column.lead + width + column.trail
        }
        result
    }
    val offsets = remember(columns) {
        var x = 0f
        columns.map { column -> x.also { x += column.lead + width + column.trail } }
    }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pt = with(density) { m.h(1f).toPx() }
    val progress by remember(columns, pt) {
        derivedStateOf {
            if (columns.isEmpty()) 0f
            else if (list.canScrollBackward && !list.canScrollForward) starts.lastIndex.toFloat()
            else {
                val index = list.firstVisibleItemIndex.coerceIn(0, columns.lastIndex)
                val x = offsets[index] + list.firstVisibleItemScrollOffset / pt
                val lower = starts.indexOfLast { it <= x + 0.5f }.coerceAtLeast(0)
                val upper = (lower + 1).coerceAtMost(starts.lastIndex)
                if (upper == lower) lower.toFloat() else {
                    val sectionWidth = starts[upper] - starts[lower]
                    val transition = minOf(sectionWidth, width + gap).coerceAtLeast(1f)
                    lower + ((x - starts[upper] + transition) / transition).coerceIn(0f, 1f)
                }
            }
        }
    }
    Categories(c, m, colors, groups.map { it.name }, progress) { index ->
        c.feedback()
        scope.launch { list.scrollToItem(columns.indexOfFirst { it.section == index }.coerceAtLeast(0)) }
    }
    LazyRow(Modifier.offset(y = m.v(GRID_TOP)).fillMaxWidth().height(m.v(gridHeight)), state = list) {
        itemsIndexed(columns) { _, column ->
            Box(Modifier.padding(start = m.h(column.lead), end = m.h(column.trail)).width(m.h(width)).height(m.v(gridHeight))) {
                column.items.forEachIndexed { row, emoji ->
                    var bounds by remember { mutableStateOf(Rect.Zero) }
                    val variants = tones[emoji].orEmpty()
                    val holdable = variants.size > 1
                    val shown = c.prefs.emojiTones[emoji]?.takeIf { it in variants } ?: emoji
                    val currentHold by rememberUpdatedState(onHold)
                    Box(
                        Modifier.offset(y = m.v(top + row * stride)).size(m.h(width), m.v(cell))
                            .onGloballyPositioned { bounds = it.boundsInRoot() }
                            .semantics(mergeDescendants = true) {
                                onClick { c.insertEmoji(shown); true }
                                if (holdable) onLongClick { currentHold(emoji, bounds); true }
                            }
                            .pointerInput(emoji, shown) {
                                detectTapGestures(
                                    onPress = { c.feedback() },
                                    onLongPress = { if (holdable) currentHold(emoji, bounds) },
                                    onTap = { c.insertEmoji(shown) },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(shown, fontSize = m.sp(29f), maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

/** EmojiTonePicker: toned forms six to a row in a card above the emoji,
 *  over a faint backdrop that dismisses it; the shown form on the utility colour. */
@Composable
private fun TonePicker(
    c: KeyboardController, m: Metrics, colors: Palette, variants: List<String>, base: String, shown: String, anchor: Rect, dismiss: () -> Unit,
) {
    if (variants.size <= 1) { dismiss(); return }
    val density = LocalDensity.current
    var panel by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(
        Modifier.fillMaxSize().zIndex(5f).onGloballyPositioned { panel = it.size }.background(Color.Black.copy(alpha = 0.08f))
            .pointerInput(Unit) { detectTapGestures { dismiss() } },
    ) {
        with(density) {
            val cell = 40.dp.toPx() * m.scale.coerceAtMost(1.1f)
            val columns = minOf(variants.size, 6)
            val rows = (variants.size + columns - 1) / columns
            val pad = 4.dp.toPx()
            val width = columns * cell + pad * 2
            val height = rows * cell + pad * 2
            var x = anchor.center.x - width / 2
            x = x.coerceIn(4.dp.toPx(), (panel.width - width - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
            var y = anchor.top - height - 4.dp.toPx()
            if (y < 4.dp.toPx()) y = minOf(panel.height - height - 4.dp.toPx(), anchor.bottom + 4.dp.toPx())
            Box(
                Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToInt(), y.roundToInt()) }
                    .size(width.toDp(), height.toDp())
                    .drawBehind {
                        val r = CornerRadius(10.dp.toPx())
                        drawRoundRect(Color.Black.copy(alpha = 0.12f), Offset(0f, 2.dp.toPx()), size, r)
                        drawRoundRect(colors.key.copy(alpha = 1f), Offset.Zero, size, r)
                    }
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                variants.forEachIndexed { index, form ->
                    Box(
                        Modifier.offset((pad + (index % columns) * cell).toDp(), (pad + (index / columns) * cell).toDp())
                            .size(cell.toDp()).clip(RoundedCornerShape(8.dp))
                            .background(if (form == shown) colors.utility else Color.Transparent)
                            .tap(c) {
                                if (!c.editorField.privateInput) c.prefs.chooseEmojiTone(base, form)
                                c.insertEmoji(form)
                                dismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(form, fontSize = m.sp(28f), maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}
