package com.voltline.vime.app

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.voltline.vime.ime.*
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon
import com.voltline.vime.keyboard.Palette
import com.voltline.vime.keyboard.palette
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

private fun Palette.asSkin(name: String) = CustomSkin(java.util.UUID.randomUUID().toString(), name, dark,
    board.toArgb(), key.toArgb(), utility.toArgb(), pressed.toArgb(), text.toArgb(), accent.toArgb())

private fun shareSkin(context: Context, draft: SkinDraft): Intent {
    val dir = File(context.cacheDir, "shared_skins").apply { mkdirs() }
    val now = System.currentTimeMillis()
    dir.listFiles()?.filter { it.isFile && now - it.lastModified() > 86400000L }?.forEach { it.delete() }
    val file = File.createTempFile("Vime-", ".vimeskin", dir)
    file.writeBytes(PortableSkin.encode(draft))
    val name = draft.skin.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "_") + ".vimeskin"
    val uri = FileProvider.getUriForFile(context, context.packageName + ".skins", file, name)
    return Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        type = "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }, null)
}

@Composable
internal fun CustomizePage(prefs: KeyboardPrefs, colors: AppColors, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = LocalAppLocale.current
    var skins by remember { mutableStateOf(CustomSkinStore.load(context)) }
    val selected = skins.firstOrNull { it.id == prefs.customSkinId }
    val palette = selected?.toPalette() ?: palette(prefs.theme)
    val name = selected?.name ?: tr(prefs.theme.title)
    val current = selected ?: remember(palette, name) { palette.asSkin(name) }
    val art = key(selected?.id, prefs.skinRevision) {
        produceState<SkinArt?>(null) {
            if (selected != null) value = withContext(Dispatchers.IO) {
                runCatching { PortableSkin.art(context, selected.id) }.getOrNull()
            }
        }.value
    }
    val radius = if (selected == null) prefs.keyCornerRadius else art?.radius ?: KeyboardPrefs.DEFAULT_RADIUS
    var height by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SkinDraft?>(null) }
    var deleting by remember { mutableStateOf<CustomSkin?>(null) }
    var exporting by remember { mutableStateOf<CustomSkin?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = translate("皮肤操作失败", locale) }
            finally { busy = false }
        }
    }
    fun activate(skin: CustomSkin) {
        skins = CustomSkinStore.load(context)
        prefs.customSkinId = skin.id
        prefs.skinRevision++
    }
    fun edit(skin: CustomSkin, builtin: Boolean = false) = work {
        val corner = if (builtin) prefs.keyCornerRadius else null
        editing = withContext(Dispatchers.IO) { PortableSkin.draft(context, skin, corner) }
    }
    fun share(skin: CustomSkin, builtin: Boolean) = work {
        val corner = if (builtin) prefs.keyCornerRadius else null
        val intent = withContext(Dispatchers.IO) { shareSkin(context, PortableSkin.draft(context, skin, corner)) }
        context.startActivity(intent)
    }
    var importing by remember { mutableStateOf<PortableSkin.Incoming?>(null) }
    // Opening a .vimeskin shows the skin before anything is saved.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            importing = withContext(Dispatchers.IO) {
                val data = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBounded(PortableSkin.LIMIT) }
                PortableSkin.peek(data)
            }
        }
    }
    fun addImported(incoming: PortableSkin.Incoming, keepBoth: Boolean, select: Boolean) = work {
        importing = null
        val skin = withContext(Dispatchers.IO) {
            val others = CustomSkinStore.load(context).filter { keepBoth || it.id != incoming.skin.id }.map { it.name }.toSet()
            PortableSkin.install(context, incoming, keepBoth, others).also { CustomSkinStore.upsert(context, it) }
        }
        skins = CustomSkinStore.load(context)
        if (select) activate(skin) else prefs.skinRevision++
    }
    importing?.let { incoming ->
        SkinImportDialog(incoming, conflict = skins.any { it.id == incoming.skin.id }, colors,
            onCancel = { importing = null }, onAdd = ::addImported)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val skin = exporting
        exporting = null
        if (uri != null && skin != null) work {
            withContext(Dispatchers.IO) {
                val data = PortableSkin.export(context, skin)
                requireNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(data) }
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(24.dp)).background(colors.card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), color = colors.text, fontWeight = FontWeight.Bold, fontSize = 21.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            val shareLabel = tr("分享当前皮肤")
            IconButton(onClick = { share(current, selected == null) }, modifier = Modifier.semantics { contentDescription = shareLabel }) {
                TransferIcon(colors.tint, true)
            }
            Text(tr("使用中"), Modifier.background(colors.tint.copy(alpha = 0.12f), CircleShape).padding(10.dp, 6.dp),
                color = colors.tint, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        SkinPreview(palette, radius, art, Modifier.height(160.dp))
        val percent = (prefs.keyboardHeightScale * 100).roundToInt()
        AppearanceRow("键盘高度", if (percent == 100) tr("标准") + " 100%" else "$percent%", colors, { height = true }) {
            Icon(KeyIcon.UpDown, Color(0xFF00A6A6), 20.dp)
        }
        val fonts = listOf(prefs.customFontFile, prefs.candidateFontFile).filter { it.isNotEmpty() }.distinct()
        AppearanceRow("字体", if (fonts.isEmpty()) tr("标准") else fonts.joinToString(" · ") {
            translate(CustomFontStore.systemFonts[it] ?: it, locale)
        }, colors, { open(Page.Fonts) }) { Text("ƒ", color = Color(0xFFFF9500), fontWeight = FontWeight.Bold, fontSize = 23.sp) }
        val standard = prefs.customSwipeSymbols.isEmpty() && prefs.bottomRow == KeyboardLayout.standard
        AppearanceRow("键位", tr(if (standard) "标准" else "已自定义"), colors, { open(Page.KeyLayout) }) {
            Icon(KeyIcon.Keyboard, colors.tint, 20.dp)
        }
        AppearanceRow("工具栏", trFmt("%d 个按钮", prefs.toolbarItems.size), colors, { open(Page.Toolbar) }) {
            Icon(KeyIcon.Grid, colors.tint, 20.dp)
        }
        if (selected == null) {
            val view = LocalView.current
            val label = tr("按键圆角")
            val value = if (radius == KeyboardPrefs.DEFAULT_RADIUS) tr("标准") else radius.toString()
            Column(Modifier.background(colors.background, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(20.dp)) {
                        drawRoundRect(Color(0xFF5856D6), Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width * .9f, size.height * .9f),
                            CornerRadius(5.dp.toPx()), style = Stroke(1.7.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 2.dp.toPx()))))
                    }
                    Text(label, Modifier.weight(1f).padding(start = 10.dp), color = colors.text, fontSize = 17.sp)
                    Text(value, color = colors.secondary, fontSize = 16.sp)
                }
                Slider(radius, { raw ->
                    val next = if (abs(raw - KeyboardPrefs.DEFAULT_RADIUS) <= 0.2f) KeyboardPrefs.DEFAULT_RADIUS else round(raw * 2) / 2
                    if ((next < KeyboardPrefs.DEFAULT_RADIUS) != (radius < KeyboardPrefs.DEFAULT_RADIUS))
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    prefs.keyCornerRadius = next
                }, modifier = Modifier.semantics { contentDescription = label; stateDescription = value },
                    valueRange = 0f..KeyboardPrefs.MAX_RADIUS, colors = SliderDefaults.colors(activeTrackColor = colors.tint, thumbColor = colors.tint))
            }
        } else AppearanceRow("编辑皮肤", "", colors, { edit(selected) }) { Icon(KeyIcon.Sliders, colors.tint, 20.dp) }
    }

    SectionTitle("内置外观", colors)
    val window = LocalWindowInfo.current.containerSize
    val columns = with(LocalDensity.current) { if (fontScale > 1.3f || window.width.toDp() < 340.dp) 1 else 2 }
    val builtins = KeyboardTheme.entries.map { theme -> theme to com.voltline.vime.keyboard.palette(theme) }
    SkinGrid(builtins, columns) { (theme, p) ->
        val title = tr(theme.title)
        SkinTile(p, title, selected == null && prefs.theme == theme, colors, {
            prefs.customSkinId = ""
            prefs.theme = theme
        }, listOf("以此新建" to { edit(p.asSkin(title), true) }, "分享" to { share(p.asSkin(title), true) }), false)
    }
    SectionTitle("我的皮肤", colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().clickable { pick.launch(arrayOf("*/*")) }.heightIn(min = 50.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TransferIcon(colors.tint, false)
            Text(tr("导入 .vimeskin 皮肤"), Modifier.weight(1f).padding(horizontal = 10.dp), color = colors.text, fontSize = 16.sp)
            Icon(KeyIcon.ChevronRight, colors.secondary, 14.dp)
        }
    }
    Spacer(Modifier.height(10.dp))
    val defaultName = tr("我的皮肤")
    SkinGrid(skins + listOf(null), columns) { skin ->
        if (skin == null) {
            Column(Modifier.fillMaxWidth().heightIn(min = 122.dp).drawBehind {
                val width = 1.5.dp.toPx()
                drawRoundRect(colors.secondary.copy(alpha = .36f), Offset(width, width), Size(size.width - 2 * width, size.height - 2 * width),
                    CornerRadius(20.dp.toPx()), style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
            }.clip(RoundedCornerShape(20.dp)).clickable { edit(CustomSkin.defaultTemplate(colors.dark).copy(name = defaultName)) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(36.dp).background(colors.tint.copy(alpha = .12f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("+", fontSize = 24.sp, color = colors.tint)
                }
                Text(tr("创建皮肤"), Modifier.padding(top = 8.dp), color = colors.tint, fontWeight = FontWeight.SemiBold)
            }
        } else SkinTile(skin.toPalette(), skin.name, skin.id == selected?.id, colors, { prefs.customSkinId = skin.id },
            listOf("编辑" to { edit(skin) }, "分享" to { share(skin, false) }, "导出" to {
                exporting = skin
                export.launch(skin.name.replace('/', '_') + ".vimeskin")
            }, "删除" to { deleting = skin }), true)
    }
    Footnote(if (skins.isEmpty()) "创建自己的配色，也可以导入别人分享的皮肤。" else "点选即可使用，重新打开键盘后生效。", colors)
    if (height) HeightEditor(palette, radius, art, prefs, colors) { height = false }
    editing?.let { original ->
        SkinEditor(original, colors, onDismiss = { editing = null }, onSaved = { activate(it); editing = null })
    }
    deleting?.let { skin ->
        ConfirmChange("删除这个皮肤？", "删除", { deleting = null }) {
            deleting = null
            work {
                skins = withContext(Dispatchers.IO) {
                    CustomSkinStore.delete(context, skin.id).also { PortableSkin.remove(context, skin.id) }
                }
                if (prefs.customSkinId == skin.id) prefs.customSkinId = ""
            }
        }
    }
    if (busy) androidx.compose.ui.window.Dialog(onDismissRequest = {}) { CircularProgressIndicator(color = colors.tint) }
    error?.let { msg -> AlertDialog({ error = null }, confirmButton = { TextButton({ error = null }) { Text(tr("好")) } }, title = { Text(msg) }) }
}

@Composable
private fun TransferIcon(color: Color, up: Boolean) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val pen = w * .085f
        fun line(x: Float, y: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x * w, y * w), Offset(x2 * w, y2 * w), pen, StrokeCap.Round)
        line(.1f, .40f, .1f, .92f); line(.1f, .92f, .9f, .92f); line(.9f, .92f, .9f, .40f)
        line(.5f, .06f, .5f, .67f)
        for (x in listOf(.27f, .73f)) line(x, if (up) .29f else .44f, .5f, if (up) .06f else .67f)
    }
}

@Composable
private fun AppearanceRow(title: String, value: String, colors: AppColors, click: () -> Unit, icon: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.background)
        .clickable(onClick = click).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) { icon() }
        val large = LocalDensity.current.fontScale > 1.3f
        Column(Modifier.weight(1f)) {
            Text(tr(title), color = colors.text, fontSize = 17.sp)
            if (large && value.isNotEmpty()) Text(value, color = colors.secondary, fontSize = 15.sp)
        }
        if (!large && value.isNotEmpty()) Text(value, Modifier.widthIn(max = 135.dp), color = colors.secondary,
            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(KeyIcon.ChevronRight, colors.secondary.copy(alpha = .42f), 14.dp)
    }
}

@Composable
private fun <T> SkinGrid(items: List<T>, columns: Int, content: @Composable (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in items.chunked(columns)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (item in row) Box(Modifier.weight(1f)) { content(item) }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SkinTile(p: Palette, name: String, active: Boolean, colors: AppColors, click: () -> Unit,
                     actions: List<Pair<String, () -> Unit>>, custom: Boolean) {
    var menu by remember(name) { mutableStateOf(false) }
    val border = androidx.compose.animation.animateColorAsState(if (active) colors.tint else Color.Transparent, label = "selection")
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(colors.card).border(2.dp, border.value, shape)
        .combinedClickable(onClick = click, onLongClick = { menu = true })
        .semantics { selected = active }.padding(12.dp)) {
        SkinSwatch(p)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (active) Box(Modifier.size(20.dp).background(colors.tint, CircleShape), contentAlignment = Alignment.Center) {
                Icon(KeyIcon.Check, Color.White, 14.dp)
            }
            if (custom) {
                val label = tr("更多操作")
                Box(Modifier.padding(start = 5.dp).size(36.dp).background(colors.fill, CircleShape)
                    .clickable { menu = true }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                    Text("•••", color = colors.text, fontSize = 12.sp)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = colors.card) {
            for ((label, action) in actions) DropdownMenuItem(text = { Text(tr(label), color = if (label == "删除") Color.Red else colors.text) },
                onClick = { menu = false; action() })
        }
    }
}

@Composable
internal fun ConfirmChange(prompt: String, action: String, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text(tr(prompt)) },
        dismissButton = { TextButton(cancel) { Text(tr("取消")) } },
        confirmButton = { TextButton(confirm) { Text(tr(action), color = Color(0xFFDC3545)) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeightEditor(p: Palette, radius: Float, art: SkinArt?, prefs: KeyboardPrefs, colors: AppColors, close: () -> Unit) {
    val height = LocalWindowInfo.current.containerSize.height
    val base = with(LocalDensity.current) { (height.toDp().value * .28f).coerceIn(150f, 245f) }
    var factor by androidx.compose.runtime.saveable.rememberSaveable { mutableFloatStateOf(prefs.keyboardHeightScale) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet, containerColor = colors.background,
        sheetGesturesEnabled = false, dragHandle = null) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            EditorHeader("键盘高度", colors, close) { prefs.keyboardHeightScale = factor; close() }
            Footnote("拖动键盘上方的横条，向上拉高、向下降低", colors)
            val range = KeyboardPrefs.HEIGHT_RANGE
            val label = tr("键盘高度")
            val percent = (factor * 100).roundToInt().toString() + "%"
            Box(Modifier.fillMaxWidth().height((base * range.endInclusive + 54).dp), contentAlignment = Alignment.BottomCenter) {
                Column {
                    Row(Modifier.fillMaxWidth().height(54.dp).semantics {
                        contentDescription = label
                        stateDescription = percent
                        progressBarRangeInfo = ProgressBarRangeInfo(factor, range)
                        setProgress { factor = it.coerceIn(range); true }
                    }.pointerInput(base) {
                        var raw = factor
                        detectVerticalDragGestures(onDragStart = { raw = factor }) { change, dy ->
                            change.consume()
                            raw = (raw - dy / base.dp.toPx()).coerceIn(range)
                            factor = if (abs(raw - 1f) < .025f) 1f else raw
                        }
                    }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(84.dp).height(6.dp).background(colors.tint, CircleShape))
                        Text(percent, Modifier.padding(start = 12.dp), color = colors.tint)
                    }
                    SkinPreview(p, radius, art, Modifier.height((base * factor).dp))
                }
            }
            TextButton({ factor = 1f }, enabled = factor != 1f) { Text(tr("恢复默认高度"), color = if (factor == 1f) colors.secondary else colors.tint) }
        }
    }
}

@Composable
internal fun EditorHeader(title: String, colors: AppColors, cancel: () -> Unit, enabled: Boolean = true, save: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(cancel) { Text(tr("取消"), color = colors.tint) }
        Text(tr(title), fontWeight = FontWeight.SemiBold, color = colors.text, fontSize = 17.sp)
        TextButton(save, enabled = enabled) { Text(tr("保存"), color = if (enabled) colors.tint else colors.secondary) }
    }
}

/** KeyboardSkinImportView: name, author and images of the file, and when a
 *  skin with its ID is installed, whether to replace it or keep both. */
@Composable
private fun SkinImportDialog(
    incoming: PortableSkin.Incoming, conflict: Boolean, colors: AppColors,
    onCancel: () -> Unit, onAdd: (PortableSkin.Incoming, Boolean, Boolean) -> Unit,
) {
    var keepBoth by remember(incoming) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(tr("导入皮肤")) },
        text = {
            Column {
                SkinPreview(incoming.skin.toPalette(), incoming.art?.radius ?: KeyboardPrefs.DEFAULT_RADIUS, incoming.art,
                    Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.height(12.dp))
                Text(tr("名称") + "：" + incoming.skin.name, color = colors.text, fontSize = 15.sp)
                if (incoming.author.isNotEmpty()) Text(tr("作者") + "：" + incoming.author, color = colors.text, fontSize = 15.sp)
                if (incoming.images > 0) Text(tr("图片") + "：" + trFmt("%d 张", incoming.images), color = colors.text, fontSize = 15.sp)
                if (conflict) {
                    Spacer(Modifier.height(12.dp))
                    Text(tr("已有这款皮肤"), color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    for ((both, label) in listOf(false to "替换原来的", true to "另存一份")) {
                        Row(Modifier.fillMaxWidth().clickable { keepBoth = both }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(keepBoth == both, onClick = { keepBoth = both })
                            Text(tr(label), color = colors.text, fontSize = 15.sp)
                        }
                    }
                    Text(tr(if (keepBoth) "两份都会保留。" else "原来的版本会被覆盖。"), color = colors.secondary, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton({ onAdd(incoming, conflict && keepBoth, true) }) { Text(tr("添加并使用"), fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            Row {
                TextButton(onCancel) { Text(tr("取消")) }
                TextButton({ onAdd(incoming, conflict && keepBoth, false) }) { Text(tr("仅添加")) }
            }
        },
    )
}
