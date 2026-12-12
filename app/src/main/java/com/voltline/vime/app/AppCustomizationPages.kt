package com.voltline.vime.app

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.ime.CustomFontStore
import com.voltline.vime.ime.CustomSkin
import com.voltline.vime.ime.CustomSkinStore
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.keyboard.Palette
import org.json.JSONObject

private val presetSwatches = listOf(
    Color(0xFF2474F5), Color(0xFF34C759), Color(0xFFFF9500), Color(0xFFFF2D55),
    Color(0xFFAF52DE), Color(0xFF30B0C7), Color(0xFF141926), Color(0xFFE8E9EC),
    Color(0xFFFFFFFF), Color(0xFF2C3140), Color(0xFF1F1F1F), Color(0xFF000000),
)

/** 4.4 Skin Editor & `.vimeskin` import/export. */
@Composable
fun SkinsPage(prefs: KeyboardPrefs, colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    var skins by remember { mutableStateOf(CustomSkinStore.load(context)) }
    var editing by remember { mutableStateOf<CustomSkin?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    val importSkin = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val imported = runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@runCatching null
            CustomSkin.fromJson(JSONObject(raw))
        }.getOrNull()
        if (imported != null) {
            skins = CustomSkinStore.upsert(context, imported)
            prefs.customSkinId = imported.id
            status = translateFmt("已导入并启用皮肤「%s」", locale, imported.name)
        } else {
            status = translate("导入失败：无法解析 .vimeskin 文件", locale)
        }
    }

    var pendingExport by remember { mutableStateOf<CustomSkin?>(null) }
    val exportSkin = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val skin = pendingExport ?: return@rememberLauncherForActivityResult
        pendingExport = null
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(skin.toJson().toString(2)) }
            true
        }.getOrDefault(false)
        status = if (ok) translateFmt("已导出「%s.vimeskin」", locale, skin.name) else translate("导出失败", locale)
    }

    val activeEdit = editing
    if (activeEdit != null) {
        SkinEditorCard(
            initial = activeEdit,
            colors = colors,
            onCancel = { editing = null },
            onSave = { saved ->
                skins = CustomSkinStore.upsert(context, saved)
                prefs.customSkinId = saved.id
                editing = null
                status = translateFmt("已保存并启用「%s」", locale, saved.name)
            },
        )
        return
    }

    SectionTitle("自定义皮肤", colors)
    Group(colors) {
        SettingRow("新建皮肤", colors, "自定义背景、按键、功能键与强调色", onClick = {
            editing = CustomSkin.defaultTemplate(dark = colors.dark)
        }) { Text(tr("新建"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        RowDivider(colors)
        SettingRow("导入 .vimeskin", colors, "从本地文件导入皮肤配置", onClick = {
            importSkin.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
        }) { Text(tr("导入"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
    status?.let { Footnote(it, colors) }

    if (skins.isNotEmpty()) {
        SectionTitle(trFmt("已保存皮肤（%d）", skins.size), colors)
        Group(colors) {
            skins.forEachIndexed { idx, skin ->
                if (idx > 0) RowDivider(colors)
                val active = prefs.customSkinId == skin.id
                Column(Modifier.fillMaxWidth().clickable {
                    prefs.customSkinId = if (active) "" else skin.id
                }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(skin.name, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (active) Text(tr("使用中"), color = Color(0xFF34C759), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(10.dp))
                        Text(tr("编辑"), color = colors.tint, fontSize = 14.sp, modifier = Modifier.clickable { editing = skin }.padding(4.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("导出"), color = colors.tint, fontSize = 14.sp, modifier = Modifier.clickable {
                            pendingExport = skin
                            exportSkin.launch("${skin.name}.vimeskin")
                        }.padding(4.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("删除"), color = Color(0xFFFF3B30), fontSize = 14.sp, modifier = Modifier.clickable {
                            skins = CustomSkinStore.delete(context, skin.id)
                            if (prefs.customSkinId == skin.id) prefs.customSkinId = ""
                        }.padding(4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    MiniKeyboardPreview(skin.toPalette())
                }
            }
        }
    }
    Footnote("点击已保存皮肤即可切换启用或取消启用；未启用自定义皮肤时使用「定制」页内置主题。", colors)
}

@Composable
private fun SkinEditorCard(initial: CustomSkin, colors: AppColors, onCancel: () -> Unit, onSave: (CustomSkin) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var dark by remember { mutableStateOf(initial.dark) }
    var board by remember { mutableStateOf(initial.board) }
    var key by remember { mutableStateOf(initial.key) }
    var utility by remember { mutableStateOf(initial.utility) }
    var accent by remember { mutableStateOf(initial.accent) }
    var text by remember { mutableStateOf(initial.text) }

    val unnamed = tr("未命名皮肤")
    val draft = CustomSkin(initial.id, name.ifBlank { unnamed }, dark, board, key, utility, initial.pressed, text, accent)

    SectionTitle("实时预览", colors)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.card).padding(12.dp)) {
        MiniKeyboardPreview(draft.toPalette())
    }

    SectionTitle("基本属性", colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("名称"), color = colors.text, fontSize = 16.sp, modifier = Modifier.width(64.dp))
            BasicTextField(name, { name = it }, Modifier.weight(1f),
                textStyle = TextStyle(color = colors.text, fontSize = 16.sp), cursorBrush = SolidColor(colors.tint), singleLine = true)
        }
        RowDivider(colors)
        ToggleRow("深色基底", colors, dark) { dark = it; text = if (it) Color.White.toArgb() else Color.Black.toArgb() }
    }

    ColorPickerGroup("背景色", board, colors) { board = it }
    ColorPickerGroup("字母键色", key, colors) { key = it }
    ColorPickerGroup("功能键色", utility, colors) { utility = it }
    ColorPickerGroup("强调色", accent, colors) { accent = it }

    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).background(colors.card)
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) { Text(tr("取消"), color = colors.text, fontSize = 16.sp) }
        Box(
            Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).background(colors.tint)
                .clickable { onSave(draft) },
            contentAlignment = Alignment.Center,
        ) { Text(tr("保存并启用"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun ColorPickerGroup(title: String, selectedArgb: Int, colors: AppColors, onSelect: (Int) -> Unit) {
    SectionTitle(title, colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presetSwatches.take(6).forEach { swatch ->
                SwatchDot(swatch, swatch.toArgb() == selectedArgb, colors.tint) { onSelect(swatch.toArgb()) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presetSwatches.drop(6).forEach { swatch ->
                SwatchDot(swatch, swatch.toArgb() == selectedArgb, colors.tint) { onSelect(swatch.toArgb()) }
            }
        }
    }
}

@Composable
private fun SwatchDot(swatch: Color, selected: Boolean, ring: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) ring else Color.Gray.copy(alpha = 0.35f), CircleShape)
            .padding(3.dp).clip(CircleShape).background(swatch).clickable(onClick = onClick)
    )
}

@Composable
fun MiniKeyboardPreview(p: Palette) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.board).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (keys in listOf(6, 5, 4)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(keys) { i ->
                val utility = keys == 4 && (i == 0 || i == 3)
                Box(
                    Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (keys == 4 && i == 3) p.accent else if (utility) p.utility else p.key)
                )
            }
        }
    }
}

/** 4.5 Custom keyboard fonts page. */
@Composable
fun FontsPage(prefs: KeyboardPrefs, colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    var fonts by remember { mutableStateOf(CustomFontStore.list(context)) }
    var status by remember { mutableStateOf<String?>(null) }

    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        var name = "custom_${System.currentTimeMillis()}.ttf"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) name = c.getString(0) ?: name
        }
        val saved = CustomFontStore.importFont(context, uri, name)
        if (saved != null) {
            fonts = CustomFontStore.list(context)
            prefs.customFontFile = saved
            status = translateFmt("已导入并启用字体「%s」", locale, saved)
        } else {
            status = translate("导入失败：请选择有效的 .ttf 或 .otf 字体文件", locale)
        }
    }

    SectionTitle("字体文件", colors)
    Group(colors) {
        SettingRow("导入字体 (.ttf / .otf)", colors, "字体将复制到应用私有目录，仅用于键盘渲染", onClick = {
            pickFont.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream", "*/*"))
        }) { Text(tr("导入"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        RowDivider(colors)
        SettingRow("系统默认字体", colors, onClick = { prefs.customFontFile = "" }) {
            if (prefs.customFontFile.isEmpty()) Text("✓", color = Color(0xFF34C759), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
    status?.let { Footnote(it, colors) }

    if (fonts.isNotEmpty()) {
        SectionTitle(trFmt("已导入字体（%d）", fonts.size), colors)
        Group(colors) {
            fonts.forEachIndexed { idx, font ->
                if (idx > 0) RowDivider(colors)
                val active = prefs.customFontFile == font
                SettingRow(font, colors, onClick = { prefs.customFontFile = font }) {
                    if (active) Text("✓", color = Color(0xFF34C759), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text(tr("删除"), color = Color(0xFFFF3B30), fontSize = 14.sp, modifier = Modifier.clickable {
                        CustomFontStore.delete(context, font)
                        if (prefs.customFontFile == font) prefs.customFontFile = ""
                        fonts = CustomFontStore.list(context)
                    }.padding(4.dp))
                }
            }
        }
    }
}

/** 4.8 Key swipe-up symbol customization page. */
@Composable
fun KeyLayoutPage(prefs: KeyboardPrefs, colors: AppColors) {
    val letters = remember { "qwertyuiopasdfghjklzxcvbnm".map { it.toString() } }
    var overrides by remember { mutableStateOf(prefs.customSwipeSymbols) }
    var selectedKey by remember { mutableStateOf("q") }
    var symbolInput by remember(selectedKey) { mutableStateOf(overrides[selectedKey] ?: "") }

    SectionTitle("选择字母键（自定义上滑符号）", colors)
    Group(colors) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in listOf(letters.subList(0, 10), letters.subList(10, 19), letters.subList(19, 26))) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (letter in row) {
                        val on = letter == selectedKey
                        val custom = overrides[letter]
                        Column(
                            Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (on) colors.tint else colors.fill)
                                .clickable { selectedKey = letter },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(letter.uppercase(), color = if (on) Color.White else colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (!custom.isNullOrEmpty()) {
                                Text(custom, color = if (on) Color.White.copy(alpha = 0.85f) else colors.tint, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    SectionTitle(trFmt("键 %s 的上滑符号", selectedKey.uppercase()), colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                symbolInput,
                { symbolInput = it.take(4) },
                Modifier.weight(1f),
                textStyle = TextStyle(color = colors.text, fontSize = 17.sp),
                cursorBrush = SolidColor(colors.tint),
                singleLine = true,
            )
            Text(tr("保存"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    val next = overrides.toMutableMap()
                    if (symbolInput.isBlank()) next.remove(selectedKey) else next[selectedKey] = symbolInput.trim()
                    overrides = next
                    prefs.customSwipeSymbols = next
                }.padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }

    if (overrides.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Group(colors) {
            SettingRow("恢复全部默认上滑符号", colors, onClick = {
                overrides = emptyMap()
                prefs.customSwipeSymbols = emptyMap()
                symbolInput = ""
            }) { Text(tr("恢复默认"), color = Color(0xFFFF3B30), fontSize = 15.sp) }
        }
    }
    Footnote("留空保存即恢复该键默认符号；修改后重新打开键盘即可生效。", colors)
}

/** 4.9 Number left-rail symbol editor page. */
@Composable
fun NumberSymbolsPage(prefs: KeyboardPrefs, colors: AppColors) {
    var symbols by remember { mutableStateOf(prefs.numberRailSymbols) }
    var newSymbol by remember { mutableStateOf("") }

    SectionTitle("添加符号", colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (newSymbol.isEmpty()) Text(tr("输入符号（如 ¥、%、#）"), color = colors.secondary.copy(alpha = 0.6f), fontSize = 16.sp)
                BasicTextField(newSymbol, { newSymbol = it.take(4) }, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = colors.text, fontSize = 17.sp), cursorBrush = SolidColor(colors.tint), singleLine = true)
            }
            Text(tr("添加"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    val v = newSymbol.trim()
                    if (v.isNotEmpty() && v !in symbols) {
                        symbols = symbols + v
                        prefs.numberRailSymbols = symbols
                        newSymbol = ""
                    }
                }.padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }

    SectionTitle(trFmt("当前数字左栏符号（%d）", symbols.size), colors)
    Group(colors) {
        symbols.forEachIndexed { idx, sym ->
            if (idx > 0) RowDivider(colors)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(sym, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (idx > 0) {
                    Text(tr("上移"), color = colors.tint, fontSize = 14.sp, modifier = Modifier.clickable {
                        val m = symbols.toMutableList()
                        val item = m.removeAt(idx); m.add(idx - 1, item)
                        symbols = m; prefs.numberRailSymbols = m
                    }.padding(horizontal = 6.dp))
                }
                if (idx < symbols.lastIndex) {
                    Text(tr("下移"), color = colors.tint, fontSize = 14.sp, modifier = Modifier.clickable {
                        val m = symbols.toMutableList()
                        val item = m.removeAt(idx); m.add(idx + 1, item)
                        symbols = m; prefs.numberRailSymbols = m
                    }.padding(horizontal = 6.dp))
                }
                Text(tr("删除"), color = Color(0xFFFF3B30), fontSize = 14.sp, modifier = Modifier.clickable {
                    val m = symbols.toMutableList().apply { removeAt(idx) }
                    if (m.isNotEmpty()) { symbols = m; prefs.numberRailSymbols = m }
                }.padding(horizontal = 6.dp))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        SettingRow("恢复默认符号列表", colors, onClick = {
            symbols = KeyboardPrefs.DEFAULT_NUMBER_RAIL_SYMBOLS
            prefs.numberRailSymbols = symbols
        }) { Text(tr("恢复默认"), color = Color(0xFFFF3B30), fontSize = 15.sp) }
    }
}
