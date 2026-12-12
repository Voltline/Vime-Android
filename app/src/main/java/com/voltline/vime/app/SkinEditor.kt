package com.voltline.vime.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.ime.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

private val targets = linkedMapOf("background" to "背景", "letter" to "所有字母", "brand" to "左上角设置",
    "space" to "空格", "backspace" to "退格", "return" to "换行", "shift" to "Shift", "emoji" to "表情",
    "numbers" to "数字切换", "language" to "切换语言")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SkinEditor(original: SkinDraft, colors: AppColors, onDismiss: () -> Unit, onSaved: (CustomSkin) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(original) { mutableStateOf(original) }
    val skin = draft.skin
    val art = draft.art
    var discard by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var role by remember { mutableStateOf("background") }
    fun cancel() {
        if (!busy) { if (original == draft) onDismiss() else discard = true }
    }
    fun runEdit(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = true }
            finally { busy = false }
        }
    }
    fun updateImage(uri: android.net.Uri?) = runEdit {
        val previous = draft
        val target = role
        val next = withContext(Dispatchers.IO) { PortableSkin.replaceImage(context, previous, target, uri) }
        draft = next
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) updateImage(uri) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = ::cancel, sheetState = sheet, containerColor = colors.background,
        sheetGesturesEnabled = false, dragHandle = null) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.94f).imePadding().padding(horizontal = 16.dp)) {
            EditorHeader("编辑皮肤", colors, ::cancel, !busy && skin.name.isNotBlank()) {
                runEdit {
                    val value = draft
                    val saved = withContext(Dispatchers.IO) { PortableSkin.save(context, value) }
                    onSaved(saved)
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SkinPreview(skin.toPalette(), art.radius, art, Modifier.height(190.dp))
                SectionTitle("皮肤信息", colors)
                Group(colors) {
                    SkinTextField("名称", skin.name, 60, colors) { draft = draft.copy(skin = skin.copy(name = it)) }
                    RowDivider(colors)
                    SkinTextField("作者（可选）", draft.author, 100, colors) { draft = draft.copy(author = it) }
                }
                SectionTitle("配色", colors)
                Group(colors) {
                    SkinColor("背景", skin.board, colors) { draft = draft.copy(skin = skin.copy(board = it)) }
                    SkinColor("菱格", draft.pattern, colors) { draft = draft.copy(pattern = it, art = art.copy(diamonds = art.diamonds?.let { _ -> it })) }
                    SkinColor("普通按键", skin.key, colors) { draft = draft.copy(skin = skin.copy(key = it)) }
                    SkinColor("功能按键", skin.utility, colors) { draft = draft.copy(skin = skin.copy(utility = it)) }
                    SkinColor("文字", skin.text, colors) { draft = draft.copy(skin = skin.copy(text = it, dark = android.graphics.Color.luminance(it) > .45f)) }
                    SkinColor("强调色", skin.accent, colors) { draft = draft.copy(skin = skin.copy(accent = it)) }
                    SkinColor("按下颜色", skin.pressed, colors) { draft = draft.copy(skin = skin.copy(pressed = it)) }
                }
                SectionTitle("样式", colors)
                Group(colors) {
                    val fonts = listOf("system", "rounded", "handwritten")
                    SegmentRow("字体", colors, listOf("系统", "圆体", "手写"), fonts.indexOf(art.font)) {
                        draft = draft.copy(art = art.copy(font = fonts[it]))
                    }
                    SegmentRow("背景图案", colors, listOf("纯色", "菱格"), if (art.diamonds == null) 0 else 1) {
                        draft = draft.copy(art = art.copy(diamonds = draft.pattern.takeIf { _ -> it == 1 }))
                    }
                    SliderRow("键帽不透明度", colors, art.keyOpacity, (art.keyOpacity * 100).roundToInt().toString() + "%") {
                        draft = draft.copy(art = art.copy(keyOpacity = it))
                    }
                    SliderRow("键帽圆角", colors, art.radius / 24f, "%.1f".format(art.radius)) {
                        draft = draft.copy(art = art.copy(radius = (it * 48).roundToInt() / 2f))
                    }
                    SliderRow("阴影", colors, art.shadow * 2, (art.shadow * 100).roundToInt().toString() + "%") {
                        draft = draft.copy(art = art.copy(shadow = it / 2))
                    }
                }
                SectionTitle("按键文字", colors)
                Group(colors) {
                    val captions = listOf("below", "corner", "hidden")
                    SegmentRow("字母位置", colors, listOf("下方", "右下角", "不显示"), captions.indexOf(art.caption)) {
                        draft = draft.copy(art = art.copy(caption = captions[it]))
                    }
                    ToggleRow("空格显示文字", colors, art.spaceCaption) { draft = draft.copy(art = art.copy(spaceCaption = it)) }
                    ToggleRow("回车显示为图标", colors, art.returnIcon) { draft = draft.copy(art = art.copy(returnIcon = it)) }
                }
                Footnote("只影响贴了图片的按键。", colors)
                SectionTitle("背景和按键图片", colors)
                Group(colors) {
                    ToggleRow("逐字母图片", colors, advanced) {
                        advanced = it
                        if (!it && role.startsWith("letter.")) role = "letter"
                    }
                    var menu by remember { mutableStateOf(false) }
                    val image = if (role == "background") art.background else art.images[role]
                    Box {
                        SettingRow("图片位置", colors, onClick = { menu = true }) {
                            if (image != null) Image(image, null, Modifier.size(32.dp))
                            Text(tr(targets[role] ?: role.takeLast(1).uppercase()) + " ﹀", color = colors.tint)
                        }
                        DropdownMenu(menu, { menu = false }, containerColor = colors.card) {
                            val choices = if (!advanced) targets else targets + ('a'..'z').associate { "letter." + it to it.uppercase() }
                            for ((id, title) in choices) DropdownMenuItem(text = { Text(tr(title), color = colors.text) },
                                onClick = { role = id; menu = false })
                        }
                    }
                    SettingRow("从照片选择图片", colors, onClick = { photo.launch("image/*") })
                    if (image != null) SettingRow("移除当前位置图片", colors, onClick = { updateImage(null) })
                }
                Footnote("单独字母图片优先于所有字母，背景会裁切填满键盘。", colors)
            }
        }
        if (busy) androidx.compose.ui.window.Dialog(onDismissRequest = {}) { CircularProgressIndicator(color = colors.tint) }
        if (discard) ConfirmChange("放弃对这个皮肤的更改？", "放弃更改", { discard = false }, onDismiss)
        if (error) AlertDialog({ error = false }, title = { Text(tr("皮肤操作失败")) },
            confirmButton = { TextButton({ error = false }) { Text(tr("好")) } })
    }
}

@Composable
private fun SkinTextField(title: String, value: String, limit: Int, colors: AppColors, change: (String) -> Unit) {
    val label = tr(title)
    BasicTextField(value, { if (it.codePointCount(0, it.length) <= limit) change(it) },
        Modifier.fillMaxWidth().padding(16.dp).semantics { contentDescription = label }, textStyle = TextStyle(color = colors.text, fontSize = 16.sp),
        cursorBrush = SolidColor(colors.tint), singleLine = true, decorationBox = { inner ->
            Box { if (value.isEmpty()) Text(label, color = colors.secondary); inner() }
        })
}

@Composable
private fun SkinColor(title: String, color: Int, colors: AppColors, update: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    SettingRow(title, colors, onClick = { expanded = !expanded }) {
        Box(Modifier.size(28.dp).background(Color(color), CircleShape).border(1.dp, colors.divider, CircleShape))
    }
    if (expanded) {
        val c = Color(color)
        val channels = listOf(c.red, c.green, c.blue)
        for (index in channels.indices) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val label = "RGB"[index].toString()
                Text(label, color = colors.text, modifier = Modifier.width(24.dp))
                Slider(channels[index], { channel ->
                    val values = channels.toMutableList()
                    values[index] = channel
                    update(Color(values[0], values[1], values[2]).toArgb())
                }, modifier = Modifier.weight(1f).semantics { contentDescription = label })
                Text((channels[index] * 255).roundToInt().toString(), color = colors.secondary, modifier = Modifier.width(34.dp))
            }
        }
    }
}
