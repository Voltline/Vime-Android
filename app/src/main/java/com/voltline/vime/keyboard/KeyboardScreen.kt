package com.voltline.vime.keyboard

import kotlin.math.roundToInt
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.voltline.vime.ime.CustomFontStore
import com.voltline.vime.ime.CustomSkinStore
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voltline.vime.ime.PortableSkin
import com.voltline.vime.ime.SkinArt
import com.voltline.vime.app.tr
import com.voltline.vime.app.AppLocale
import com.voltline.vime.app.LocalAppLocale
import com.voltline.vime.app.resolveAppLocale
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel

internal val LocalSkinArt = androidx.compose.runtime.staticCompositionLocalOf<SkinArt?> { null }
internal val LocalCandidateFont = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.ui.text.font.FontFamily?> { null }

/** The keyboard: shell B, rounded on top, with the navigation bar in the
 *  keyboard's colour below it. */
@Composable
fun KeyboardScreen(c: KeyboardController) {
    val context = LocalContext.current
    val id = c.prefs.customSkinId
    val revision = c.prefs.skinRevision
    val art by androidx.compose.runtime.key(id, revision) {
        androidx.compose.runtime.produceState<SkinArt?>(null) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { PortableSkin.art(context, id) }.getOrNull()
            }
        }
    }
    val customPalette = remember(id, revision) {
        CustomSkinStore.find(context, c.prefs.customSkinId)?.toPalette()
    }
    val normal = customPalette ?: palette(c.prefs.theme)
    val colors = if (com.voltline.vime.app.highContrastEnabled()) normal.withContrast() else normal
    val customFont = remember(c.prefs.customFontFile) {
        CustomFontStore.loadFontFamily(context, c.prefs.customFontFile)
    } ?: when (art?.font) {
        "rounded" -> androidx.compose.ui.text.font.FontFamily.SansSerif
        "handwritten" -> androidx.compose.ui.text.font.FontFamily.Cursive
        else -> null
    }
    val candidateFont = remember(c.prefs.candidateFontFile, customFont) {
        if (c.prefs.candidateFontFile == c.prefs.customFontFile) customFont
        else CustomFontStore.loadFontFamily(context, c.prefs.candidateFontFile)
    }
    val baseTextStyle = LocalTextStyle.current
    val textStyle = remember(baseTextStyle, customFont) {
        if (customFont != null) baseTextStyle.copy(fontFamily = customFont) else baseTextStyle
    }
    CompositionLocalProvider(LocalTextStyle provides textStyle,
        LocalSkinArt provides art,
        LocalCandidateFont provides (candidateFont ?: androidx.compose.ui.text.font.FontFamily.Default),
        LocalAppLocale provides resolveAppLocale(AppLocale.fromCode(c.prefs.appLanguage))) {
    val overlay = remember(c.state.language, c.layout, c.panel) { KeyOverlay() }
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    overlay.onCursor = c::moveCursor
    overlay.allowsSwipeCursor = { !c.composing }
    overlay.deleteSwipeSwapped = { c.prefs.deleteSwipeSwapped }
    overlay.deleteStepsTaken = { c.deleteStepsTaken }
    overlay.previews = c.prefs.previews
    overlay.previewDwellMs = c.prefs.previewDwellMs
    overlay.resolveLetter = { letter, point, iki -> c.resolveLetter(overlay, letter, point, iki) }
    overlay.onLetterTap = c::letterTapDone
    overlay.allowsGlide = { c.glideTypingActive }
    overlay.onGlideEnd = { points -> c.finishGlide(overlay, points) }
    val boardShape = if (c.prefs.roundedKeyboardTop) RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) else RectangleShape
    // The backing spans the window, the cutout included; the keys keep clear of the cutout.
    Box(Modifier.fillMaxWidth().clip(boardShape).background(colors.board)) {
    BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
        val isPortrait = maxWidth < 600.dp
        val oneHanded = if (isPortrait && c.panel == Panel.Keyboard) c.prefs.oneHanded else 0
        androidx.compose.runtime.SideEffect { c.oneHandedShowing = oneHanded }
        val gutter = if (oneHanded != 0) minOf(maxWidth * 0.18f, 72.dp) else 0.dp
        val contentWidth = (maxWidth - gutter).coerceAtLeast(240.dp)
        // Leave room for the editor. Only an explicit height over 120%
        // raises the portrait cap, up to half the available screen.
        val configuration = LocalConfiguration.current
        val landscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        // The display's height in this orientation; the IME window's own size
        // is the keyboard's, so it cannot say how tall the screen is.
        val display = LocalResources.current.displayMetrics
        val screenHeight = with(LocalDensity.current) { display.heightPixels.toDp() }
        val tablet = configuration.smallestScreenWidthDp >= 600 && contentWidth >= 600.dp
        val full = tablet && configuration.smallestScreenWidthDp >= 1000
        val height = c.prefs.keyboardHeightScale * (if (full) 1.19f else 1f)
        val portraitCap = 0.4f + (height - 1.2f).coerceAtLeast(0f) * 0.25f
        val maxHeight = screenHeight * (if (landscape) 0.65f else portraitCap) - bottomSafeArea()
        val radius = if (customPalette == null) c.prefs.keyCornerRadius else art?.radius ?: KEY_RADIUS
        val m = Metrics.of(contentWidth, height, maxHeight).copy(keyRadius = radius)
        val fullM = Metrics.of(maxWidth, height, maxHeight).copy(keyRadius = radius)
        Box(
            Modifier.fillMaxWidth().clip(boardShape)
                .background(colors.board).padding(bottom = bottomSafeArea())
                .onSizeChanged { overlay.rootWidth = it.width.toFloat() }
                .onGloballyPositioned { origin = it.positionInRoot() },
        ) {
            art?.background?.let {
                androidx.compose.foundation.Image(it, null, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            }
            art?.diamonds?.let { tint ->
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    val step = 32.dp.toPx()
                    var x = -size.height
                    while (x < size.width + size.height) {
                        for (sign in listOf(1, -1)) drawLine(Color(tint), androidx.compose.ui.geometry.Offset(x, 0f),
                            androidx.compose.ui.geometry.Offset(x + sign * size.height, size.height))
                        x += step
                    }
                }
            }
            Column(Modifier.fillMaxWidth()) {
                val feedback = { sound: com.voltline.vime.ime.KeySound -> c.feedback(sound) }
                when (c.panel) {
                    Panel.Candidates -> ExpandedCandidates(c, fullM, colors)
                    Panel.Symbols -> SymbolsPanel(c, fullM, colors)
                    Panel.Emoji -> EmojiPanel(c, fullM, colors)
                    Panel.Settings -> SettingsPanel(c, fullM, colors)
                    Panel.Clipboard -> ClipboardPanel(c, fullM, colors)
                    Panel.Edit -> EditPanel(c, fullM, colors, overlay)
                    else -> {
                        Strip(c, fullM, colors)
                        Row(Modifier.fillMaxWidth()) {
                            if (oneHanded == 2) {
                                OneHandedRestoreRail(c, gutter, m.planeHeight, colors, left = true)
                            }
                            Box(Modifier.size(m.width, m.planeHeight)) {
                                when (c.panel) {
                                    Panel.Numbers -> if (tablet && !c.prefs.nineKeyNumbers && !c.editorField.phone) Plane(tabletPlane(c, full), m, colors, overlay, feedback)
                                        else if (c.prefs.nineKeyNumbers || c.editorField.phone) Plane(numberPlane(c), m, colors, overlay, feedback, reserved = numberRailBox) { OperatorRail(c, m, colors) }
                                        else Plane(fullNumberPlane(c), m, colors, overlay, feedback)
                                    Panel.EmojiSearch -> Plane(qwertyPlane(c, search = true), m, colors, overlay, feedback)
                                    else -> when {
                                        tablet && (c.state.english || !(c.usesKana || c.usesNineKey || c.usesKoreanTenKey)) ->
                                            Plane(tabletPlane(c, full), m, colors, overlay, feedback)
                                        c.state.english -> Plane(qwertyPlane(c), m, colors, overlay, feedback)
                                        c.usesNineKey -> Plane(nineKeyPlane(c), m, colors, overlay, feedback, reserved = nineKeyRailBox) { NineKeyRail(c, m, colors) }
                                        c.usesKana -> Plane(kanaPlane(c), m, colors, overlay, feedback)
                                        c.usesKoreanTenKey -> Plane(cheonjiinPlane(c), m, colors, overlay, feedback)
                                        c.usesBopomofo && c.layoutKeys.bopomofo.isNotEmpty() -> Plane(bopomofoPlane(c), m, colors, overlay, feedback)
                                        else -> Plane(qwertyPlane(c), m, colors, overlay, feedback)
                                    }
                                }
                            }
                            if (oneHanded == 1) {
                                OneHandedRestoreRail(c, gutter, m.planeHeight, colors, left = false)
                            }
                        }
                    }
                }
            }
            // These draw at root coordinates; this box starts past the cutout.
            Box(Modifier.matchParentSize().offset { IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()) }) {
                GlideTrailLayer(overlay, colors)
                OverlayLayer(overlay, m, colors)
                c.forgetPrompt?.let { ForgetPromptLayer(c, it, fullM, colors) }
            }
            c.notice?.let { NoticeBanner(it, colors) }
        }
    }
    }
    }
}

/** One-handed mode restore rail (iOS KeyboardView+OneHanded). */
@Composable
private fun OneHandedRestoreRail(c: KeyboardController, width: Dp, height: Dp, colors: Palette, left: Boolean) {
    Box(
        Modifier.size(width, height)
            .spokenLabel("恢复全宽键盘")
            .tap(c) { c.leaveOneHanded() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (left) KeyIcon.ChevronLeft else KeyIcon.ChevronRight, colors.text.copy(alpha = 0.6f), 26.dp)
    }
}

/** Lightweight floating notice capsule inside the keyboard (iOS KeyboardView+Notice). */
@Composable
private fun BoxScope.NoticeBanner(text: String, colors: Palette) {
    Box(
        Modifier.align(Alignment.TopCenter).padding(top = 8.dp).zIndex(18f)
            .shadow(4.dp, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .background(if (colors.dark) Color(0xEE2C2C2E) else Color(0xEEFFFFFF))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(tr(text), color = colors.text, fontSize = 13.sp, maxLines = 1)
    }
}

/** Room below the keys for the navigation bar: its own inset, or the band
 *  of system buttons (hide, switch keyboard) when the system draws them
 *  under a gesture-navigation keyboard, as AOSP and Pixel do. Makers that
 *  draw no buttons report no tappable band, so the keys sit right on the
 *  gesture bar. */
@Composable
private fun bottomSafeArea(): Dp = with(LocalDensity.current) {
    maxOf(WindowInsets.navigationBars.getBottom(this), WindowInsets.tappableElement.getBottom(this)).toDp()
}

/** iOS's KeyboardForgetPrompt: the long-pressed candidate highlighted, and
 *  a bubble under it (above it near the bottom) with each character and
 *  删除学习记录. A touch anywhere else dismisses it without typing. */
@Composable
private fun BoxScope.ForgetPromptLayer(c: KeyboardController, prompt: KeyboardController.ForgetPrompt, m: Metrics, colors: Palette) {
    val density = LocalDensity.current
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(
        Modifier.matchParentSize().zIndex(20f).onSizeChanged { size = it }
            .pointerInput(prompt) { detectTapGestures(onPress = { c.dismissForget() }) },
    ) {
        if (size.width == 0) return@Box
        with(density) {
            val anchor = prompt.anchor
            val pill = minOf(anchor.height, 34.dp.toPx())
            val pillTop = anchor.center.y - pill / 2
            Box(Modifier.offset { IntOffset(anchor.left.roundToInt(), pillTop.roundToInt()) }
                .size(anchor.width.toDp(), pill.toDp()).clip(RoundedCornerShape(50)).background(colors.text.copy(alpha = 0.12f)))
            val cardHeight = 44.dp.toPx()
            val arrow = 8.dp.toPx()
            val confirmWidth = if (prompt.forget != null) 150.dp.toPx() else 0f
            val available = size.width - 16.dp.toPx()
            val count = prompt.characters.size
            val cell = if (count == 0) 0f else maxOf(30.dp.toPx(), minOf(44.dp.toPx(), (available - confirmWidth - 8.dp.toPx()) / count))
            val width = minOf(available, if (count == 0) maxOf(120.dp.toPx(), confirmWidth) else cell * count + confirmWidth + 8.dp.toPx())
            val x = (anchor.center.x - width / 2).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx() - width)
            val below = pillTop + pill + 2.dp.toPx() + arrow + cardHeight <= size.height - 4.dp.toPx()
            val y = if (below) pillTop + pill + 2.dp.toPx() + arrow else pillTop - 2.dp.toPx() - arrow - cardHeight
            val fill = colors.key.copy(alpha = 1f)
            // The arrow toward the candidate.
            val tip = (anchor.center.x - x).coerceIn(12.dp.toPx() + arrow, width - 12.dp.toPx() - arrow)
            androidx.compose.foundation.Canvas(Modifier.offset { IntOffset(x.roundToInt(), (if (below) y - arrow else y + cardHeight).roundToInt()) }
                .size(width.toDp(), arrow.toDp())) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    if (below) { moveTo(tip - arrow, arrow); lineTo(tip, 0f); lineTo(tip + arrow, arrow) }
                    else { moveTo(tip - arrow, 0f); lineTo(tip, arrow); lineTo(tip + arrow, 0f) }
                    close()
                }
                drawPath(path, fill)
            }
            Row(
                Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.size(width.toDp(), cardHeight.toDp())
                    .shadow(8.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(fill)
                    .padding(start = if (count == 0) 0.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                prompt.characters.forEachIndexed { offset, character ->
                    Box(Modifier.size(cell.toDp(), cardHeight.toDp()).pointerInput(offset) { detectTapGestures { c.chooseCandidateCharacter(offset) } },
                        contentAlignment = Alignment.Center) { Text(character, color = colors.text, fontSize = 22.sp, maxLines = 1) }
                }
                if (prompt.forget != null) Box(
                    Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) { detectTapGestures { c.confirmForget() } },
                    contentAlignment = Alignment.Center,
                ) { Text(tr("删除学习记录"), color = Color(0xFFFF3B30), fontSize = 16.sp, maxLines = 1) }
            }
        }
    }
}
