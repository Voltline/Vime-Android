package com.voltline.vime.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.voltline.vime.ime.KeyboardLayout
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon
import kotlin.math.roundToInt

private val destructive = Color(0xFFFF3B30)
private val letterRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

@Composable
fun KeyLayoutPage(prefs: KeyboardPrefs, colors: AppColors) {
    val overrides = prefs.customSwipeSymbols
    val row = prefs.bottomRow
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }

    SectionTitle("上滑符号", colors)
    Group(colors) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (letters in letterRows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (letter in letters) {
                        val key = letter.toString()
                        val symbol = overrides[key] ?: KeyboardLayout.swipeDefaults.getValue(key)
                        LetterKey(key, symbol, key in overrides, colors, Modifier.weight(1f)) { editing = key }
                    }
                }
            }
        }
    }
    Footnote("点按字母修改上滑输入的符号，留空则不上滑。", colors)
    Spacer(Modifier.height(18.dp))
    Group(colors) {
        val canAdd = row.count { it.startsWith("symbol:") } < 2
        val tint = if (canAdd) colors.tint else colors.secondary
        Row(Modifier.fillMaxWidth().clickable(enabled = canAdd, role = Role.Button) { adding = true }
            .heightIn(min = 52.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(20.dp)) {
                drawLine(tint, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), StrokeCap.Round)
                drawLine(tint, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx(), StrokeCap.Round)
            }
            Spacer(Modifier.width(16.dp))
            Text(tr("添加符号键"), color = tint, fontSize = 17.sp)
        }
        for (key in listOf("emoji", "punctuation")) {
            HorizontalDivider(Modifier.padding(start = if (key == "emoji") 54.dp else 18.dp, end = 18.dp), .5.dp, colors.divider)
            val checked = key in row
            Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch) { on ->
                prefs.bottomRow = if (on) KeyboardLayout.insert(row, key) ?: row else row - key
            }.heightIn(min = 52.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(keyTitle(key), Modifier.weight(1f).padding(vertical = 10.dp), color = colors.text, fontSize = 17.sp)
                Switch(checked, onCheckedChange = null, colors = SwitchDefaults.colors(
                    checkedTrackColor = colors.tint, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = colors.fill, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
            }
        }
    }
    SectionTitle("底行", colors)
    BottomKeys(row, colors) { prefs.bottomRow = it }
    Footnote("拖动右侧手柄调整顺序。空格和语言切换键不能移除，最多添加 2 个符号键。", colors)
    Spacer(Modifier.height(18.dp))
    val changed = overrides.isNotEmpty() || row != KeyboardLayout.standard
    Group(colors) {
        Text(tr("恢复默认"), Modifier.fillMaxWidth().clickable(enabled = changed, role = Role.Button) { reset = true }
            .padding(horizontal = 18.dp, vertical = 15.dp), color = if (changed) destructive else colors.secondary, fontSize = 17.sp)
    }
    if (reset) {
        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(
            surfaceContainerHigh = colors.card, onSurface = colors.text, primary = colors.tint
        )) {
            ConfirmChange("恢复默认键位？", "恢复默认", { reset = false }) {
                prefs.customSwipeSymbols = emptyMap()
                prefs.bottomRow = KeyboardLayout.standard
                reset = false
            }
        }
    }
    if (adding || editing != null) {
        val key = editing
        val default = KeyboardLayout.swipeDefaults[key]
        SymbolDialog(key, overrides[key] ?: default.orEmpty(), row, colors, { adding = false; editing = null },
            if (key != null && key in overrides) ({ prefs.customSwipeSymbols = overrides - key; editing = null }) else null
        ) { text ->
            if (key == null) {
                KeyboardLayout.insert(row, "symbol:$text")?.let { prefs.bottomRow = it }
                adding = false
            } else {
                prefs.customSwipeSymbols = if (text == default) overrides - key else overrides + (key to text)
                editing = null
            }
        }
    }
}

@Composable
private fun LetterKey(key: String, symbol: String, changed: Boolean, colors: AppColors, modifier: Modifier, edit: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    val label = trFmt("键 %s 的上滑符号", key.uppercase())
    val value = if (symbol.isEmpty()) tr("不上滑") else symbol
    Column(modifier.heightIn(min = 48.dp).clip(shape).background(if (colors.dark) colors.fill else colors.background)
        .then(if (changed) Modifier.border(1.dp, colors.tint.copy(alpha = .65f), shape) else Modifier)
        .clickable(role = Role.Button, onClick = edit)
        .semantics { contentDescription = label; stateDescription = value }
        .padding(horizontal = 1.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        BasicText(symbol.ifEmpty { " " }, Modifier.height(17.dp).clearAndSetSemantics {},
            style = TextStyle(color = if (changed) colors.tint else colors.secondary),
            autoSize = TextAutoSize.StepBased(6.sp, 12.sp), maxLines = 1)
        BasicText(key.uppercase(), Modifier.height(21.dp).clearAndSetSemantics {},
            style = TextStyle(color = colors.text, fontWeight = FontWeight.Medium),
            autoSize = TextAutoSize.StepBased(10.sp, 16.sp), maxLines = 1)
    }
}

@Composable
private fun SymbolDialog(key: String?, initial: String, row: List<String>, colors: AppColors,
                         dismiss: () -> Unit, restore: (() -> Unit)?, save: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    val text = draft.text.trim()
    val duplicate = key == null && "symbol:$text" in row
    val valid = if (key == null) KeyboardLayout.insert(row, "symbol:$text") != null
        else text.isEmpty() || KeyboardLayout.symbol(text)
    AlertDialog(onDismissRequest = dismiss, containerColor = colors.card,
        title = { Text(if (key == null) tr("添加符号键") else trFmt("键 %s 的上滑符号", key.uppercase()),
            color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true, isError = !valid && text.isNotEmpty(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.tint, cursorColor = colors.tint,
                        unfocusedBorderColor = colors.secondary, focusedSupportingTextColor = colors.secondary,
                        unfocusedSupportingTextColor = colors.secondary, errorSupportingTextColor = destructive,
                        errorBorderColor = destructive, errorCursorColor = destructive),
                    textStyle = TextStyle(color = colors.text, fontSize = 18.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onDone = { if (valid) save(text) }),
                    supportingText = { Text(tr(when {
                        duplicate -> "此符号键已存在"
                        key == null -> "输入 1–4 个字符，加在空格左边。"
                        else -> "最多 4 个字符，留空则不上滑。"
                    })) })
                if (restore != null) TextButton(onClick = restore) { Text(tr("恢复默认"), color = colors.tint) }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("取消"), color = colors.secondary) } },
        confirmButton = { TextButton(onClick = { save(text) }, enabled = valid) {
            Text(tr(if (key == null) "添加" else "保存"), color = if (valid) colors.tint else colors.secondary)
        } })
}

@Composable
private fun keyTitle(key: String) = when (key) {
    "emoji" -> tr("表情键")
    "punctuation" -> tr("逗号键（上滑句号）")
    "space" -> tr("空格")
    "language" -> tr("语言切换键")
    else -> key.substringAfter(':')
}

@Composable
private fun BottomKeys(row: List<String>, colors: AppColors, save: (List<String>) -> Unit) {
    // Keep the handle under the pointer. Only persist the order once the drag ends.
    val density = LocalDensity.current
    val height = with(density) { maxOf(54.dp, 40.sp.toDp() + 14.dp) }
    val step = with(density) { height.toPx() }
    var source by remember(row) { mutableIntStateOf(-1) }
    var distance by remember(row) { mutableFloatStateOf(0f) }
    fun destination() = (source + (distance / step).roundToInt()).coerceIn(row.indices)
    val target = destination()
    val up = tr("上移")
    val down = tr("下移")
    val remove = tr("移除")
    Group(colors) {
        row.forEachIndexed { index, key ->
            key(key) {
                val title = keyTitle(key)
                val dragging = source == index
                val shift = when {
                    source < 0 -> 0f
                    index in (source + 1)..target -> -step
                    index in target until source -> step
                    else -> 0f
                }
                val offset by animateFloatAsState(shift, tween(if (source < 0) 0 else 130), label = "key position")
                Box(Modifier.fillMaxWidth().height(height).zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) distance else offset }
                    .background(if (dragging) colors.fill else colors.card)) {
                    if (index > 0 && !dragging) {
                        val inset = if (key in KeyboardLayout.required) 58.dp else 86.dp
                        HorizontalDivider(Modifier.padding(start = inset, end = 18.dp), .5.dp, colors.divider)
                    }
                    Row(Modifier.fillMaxSize().semantics(mergeDescendants = true) {
                        customActions = buildList {
                            if (index > 0) add(CustomAccessibilityAction(up) { save(KeyboardLayout.move(row, index, index - 1)); true })
                            if (index < row.lastIndex) add(CustomAccessibilityAction(down) { save(KeyboardLayout.move(row, index, index + 1)); true })
                        }
                    }, verticalAlignment = Alignment.CenterVertically) {
                        if (key !in KeyboardLayout.required) {
                            Box(Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = remove) { save(row - key) }
                                .semantics { contentDescription = "$remove $title" }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(20.dp)) {
                                    drawCircle(destructive)
                                    drawLine(Color.White, Offset(size.width * .25f, center.y),
                                        Offset(size.width * .75f, center.y), 2.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        }
                        Box(Modifier.width(if (key in KeyboardLayout.required) 52.dp else 32.dp), contentAlignment = Alignment.Center) {
                            when (key) {
                                "emoji" -> Icon(KeyIcon.Emoji, colors.tint, 21.dp)
                                "language" -> Icon(KeyIcon.Globe, colors.tint, 21.dp)
                                "space" -> Canvas(Modifier.size(23.dp)) {
                                    val y = size.height * .65f
                                    drawLine(colors.tint, Offset(0f, y), Offset(size.width, y), 1.7.dp.toPx())
                                    for (x in listOf(1.dp.toPx(), size.width - 1.dp.toPx()))
                                        drawLine(colors.tint, Offset(x, y), Offset(x, y - 5.dp.toPx()), 1.7.dp.toPx())
                                }
                                "punctuation" -> Text(",", color = colors.tint, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                                else -> Text("#", color = colors.tint, fontSize = 19.sp)
                            }
                        }
                        Text(title, Modifier.weight(1f).padding(start = 6.dp), color = colors.text, fontSize = 16.sp, lineHeight = 20.sp)
                        Box(Modifier.width(52.dp).fillMaxHeight().pointerInput(row, step) {
                            detectVerticalDragGestures(
                                onDragStart = { source = index; distance = 0f },
                                onDragCancel = { source = -1; distance = 0f },
                                onDragEnd = {
                                    val to = destination()
                                    if (source == index && to != index) save(KeyboardLayout.move(row, index, to))
                                    source = -1
                                    distance = 0f
                                }
                            ) { change, delta ->
                                change.consume()
                                distance = (distance + delta).coerceIn(-index * step, (row.lastIndex - index) * step)
                            }
                        }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(19.dp)) {
                                for (line in -1..1) {
                                    val y = center.y + line * 4.dp.toPx()
                                    drawLine(if (dragging) colors.tint else colors.secondary.copy(alpha = .38f),
                                        Offset(0f, y), Offset(size.width, y), 1.6.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
