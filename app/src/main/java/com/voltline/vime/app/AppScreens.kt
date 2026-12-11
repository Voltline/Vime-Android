package com.voltline.vime.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.BuildConfig
import com.voltline.vime.ime.ClipboardStore
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.ime.KeyboardTheme
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon
import com.voltline.vime.keyboard.VimeLogo
import com.voltline.vime.keyboard.palette
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Tab(val title: String) { Typing("试打"), Customize("定制"), Settings("设置") }

/** The pages a settings row opens, as iOS's NavigationStack does. */
enum class Page(val title: String) {
    InputMethods("输入法"), Conversion("转换与联想"), Feel("手感与布局"), Clipboard("剪贴板"),
    Privacy("学习与隐私"), Guide("启用指南"), About("关于 Vime"), Licenses("开源许可"),
}

/** Whether Vime is turned on in the system's keyboard list, and chosen. */
data class SetupState(val enabled: Boolean, val selected: Boolean) {
    companion object {
        fun read(context: Context): SetupState {
            val imm = context.getSystemService(InputMethodManager::class.java)
            val enabled = imm.enabledInputMethodList.any { it.packageName == context.packageName }
            val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
            return SetupState(enabled, current.startsWith(context.packageName + "/"))
        }
    }
}

@Composable
fun VimeApp(prefs: KeyboardPrefs, setup: SetupState, dark: Boolean) {
    val colors = AppColors.of(dark)
    var tab by rememberSaveable { mutableStateOf(Tab.Typing) }
    val pages = remember { mutableStateListOf<Page>() }
    BackHandler(enabled = pages.isNotEmpty()) { pages.removeAt(pages.lastIndex) }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        Box(Modifier.weight(1f)) {
            val page = pages.lastOrNull()
            if (page != null) PageScaffold(page.title, colors, onBack = { pages.removeAt(pages.lastIndex) }) {
                when (page) {
                    Page.InputMethods -> InputMethodsPage(prefs, colors)
                    Page.Conversion -> ConversionPage(prefs, colors)
                    Page.Feel -> FeelPage(prefs, colors)
                    Page.Clipboard -> ClipboardPage(prefs, colors)
                    Page.Privacy -> PrivacyPage(colors) { pages += it }
                    Page.Guide -> GuidePage(setup, colors)
                    Page.About -> AboutPage(colors) { pages += it }
                    Page.Licenses -> LicensesPage(colors)
                }
            } else when (tab) {
                Tab.Typing -> TabScaffold("试打", colors) { TypingPage(prefs, setup, colors) { pages += Page.Guide } }
                Tab.Customize -> TabScaffold("定制", colors) { CustomizePage(prefs, colors) }
                Tab.Settings -> TabScaffold("设置", colors) { SettingsPage(prefs, setup, colors) { pages += it } }
            }
        }
        if (pages.isEmpty()) TabBar(tab, colors) { tab = it }
    }
}

@Composable
private fun TabScaffold(title: String, colors: AppColors, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Text(title, color = colors.text, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
        content()
    }
}

@Composable
private fun PageScaffold(title: String, colors: AppColors, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Row(Modifier.align(Alignment.CenterStart).clickable(onClick = onBack).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(KeyIcon.ChevronLeft, colors.tint, 20.dp)
                Text("返回", color = colors.tint, fontSize = 17.sp)
            }
            Text(title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            content()
        }
    }
}

@Composable
private fun TabBar(selected: Tab, colors: AppColors, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(colors.card)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.divider))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp)) {
            for (tab in Tab.entries) {
                val on = tab == selected
                Column(Modifier.weight(1f).fillMaxSize().clickable { onSelect(tab) }, horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    val glyph = when (tab) { Tab.Typing -> "⌨"; Tab.Customize -> "◐"; Tab.Settings -> "☰" }
                    Text(glyph, color = if (on) colors.tint else colors.secondary, fontSize = 20.sp)
                    Text(tab.title, color = if (on) colors.tint else colors.secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

// 试打

@Composable
private fun TypingPage(prefs: KeyboardPrefs, setup: SetupState, colors: AppColors, openGuide: () -> Unit) {
    val context = LocalContext.current
    val chinese = prefs.language == 0
    if (!setup.enabled || !setup.selected) {
        // The banner until the system reports Vime turned on and chosen.
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(colors.card).clickable(onClick = openGuide).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (!setup.enabled) "还没启用 Vime" else "还没切换到 Vime", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(if (!setup.enabled) "在系统设置中启用 Vime 后再来试打" else "点输入框后，在导航栏的键盘按钮里选择 Vime",
                    color = colors.secondary, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Text("去启用", color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(colors.card).padding(16.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) {
            if (text.isEmpty()) Text("输入一段文字", color = colors.secondary.copy(alpha = 0.6f), fontSize = 17.sp)
            BasicTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                textStyle = TextStyle(color = colors.text, fontSize = 17.sp, lineHeight = 24.sp), cursorBrush = SolidColor(colors.tint))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (chinese) "试试输入 nihao" else "试试输入 nihongo", color = colors.secondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("清空", color = if (text.isEmpty()) colors.secondary.copy(alpha = 0.4f) else colors.text, fontSize = 15.sp,
                modifier = Modifier.clickable(enabled = text.isNotEmpty()) { text = "" }.padding(8.dp))
            if (setup.enabled && !setup.selected) Text("切换键盘", color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { context.getSystemService(InputMethodManager::class.java).showInputMethodPicker() }.padding(8.dp))
        }
    }
    SectionTitle("键位速查", colors)
    Group(colors) {
        val rows = if (chinese) listOf("空格" to "输入第一个候选", "回车" to "输入打出的字母，再按换行", "简 / 繁" to "切换简体与繁体", "中 / 英" to "切换中文与英文")
        else listOf("空格" to (if (prefs.liveConversion) "显示下一个候选" else "开始转换，再按切换候选"),
            "回车" to (if (prefs.liveConversion) "确认显示的文字，再按换行" else "确认输入，再按换行"),
            "あ / ア" to "切换平假名与片假名", "日 / 英" to "切换日语与英文")
        val tints = listOf(Color(0xFF007AFF), Color(0xFF30B0C7), Color(0xFF5856D6), Color(0xFFFF9500))
        rows.forEachIndexed { index, (key, action) ->
            if (index > 0) RowDivider(colors)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(72.dp).clip(RoundedCornerShape(8.dp)).background(tints[index].copy(alpha = 0.14f)).padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center) { Text(key, color = tints[index], fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.width(14.dp))
                Text(action, color = colors.text, fontSize = 15.sp)
            }
        }
    }
    Footnote("字母上滑输入符号，长按空格拖动移动光标，⌫ 上滑清空一行。" +
        if (!chinese) (if (prefs.liveConversion) "实时转换已打开，输入时直接显示转换结果。" else "在「设置 → 转换与联想」中打开实时转换，输入时就会直接显示转换结果。") else "", colors)
}

// 定制

@Composable
private fun CustomizePage(prefs: KeyboardPrefs, colors: AppColors) {
    SectionTitle("主题", colors)
    val themes = KeyboardTheme.entries
    for (row in themes.chunked(2)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (theme in row) {
                val on = prefs.theme == theme
                val p = palette(theme)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(colors.card)
                    .border(2.dp, if (on) colors.tint else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable { prefs.theme = theme }.padding(10.dp)) {
                    // A small keyboard in the theme's colours.
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.board).padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (keys in listOf(6, 5, 4)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            repeat(keys) { i ->
                                val utility = keys == 4 && (i == 0 || i == 3)
                                Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(3.dp))
                                    .background(if (keys == 4 && i == 3) p.accent else if (utility) p.utility else p.key))
                            }
                        }
                    }
                    Text(theme.title, color = colors.text, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(top = 8.dp, start = 2.dp))
                }
            }
        }
    }
    Footnote("主题也可在键盘左上角的快捷设置中切换。", colors)
}

// 设置

@Composable
private fun SettingsPage(prefs: KeyboardPrefs, setup: SetupState, colors: AppColors, open: (Page) -> Unit) {
    val context = LocalContext.current
    // The keyboard's status, as iOS's header card shows it.
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(colors.card).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        VimeLogo(colors.tint, 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(when { setup.enabled && setup.selected -> "键盘运行正常"; setup.enabled -> "已启用，尚未切换"; else -> "还没启用键盘" },
                color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(if (setup.enabled) "Vime 已在系统键盘列表中" else "在系统设置中启用 Vime", color = colors.secondary, fontSize = 13.sp)
        }
        if (!setup.enabled) Text("打开设置", color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) })
    }
    SectionTitle("更多设置", colors)
    val language = if (prefs.language == 0) "中文" else "日语"
    val layout = if (prefs.language == 0) (if (prefs.layout == 0) "全拼" else "九键") else (if (prefs.kanaLayout) "假名九宫格" else "罗马字")
    val tiles = listOf(
        Triple(Page.InputMethods, "$language · $layout", "中" to Color(0xFF007AFF)),
        Triple(Page.Conversion, if (prefs.phraseSuggestions) "下一词联想 开" else "下一词联想 关", "联" to Color(0xFF5856D6)),
        Triple(Page.Feel, (if (prefs.keySound) "声音开" else "声音关") + " · 振动 " + hapticDescription(prefs.haptic), "触" to Color(0xFFFF9500)),
        Triple(Page.Clipboard, if (prefs.clipboardHistory) "历史记录已开启" else "历史记录已关闭", "贴" to Color(0xFF34C759)),
    )
    for (row in tiles.chunked(2)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((page, detail, glyph) in row) Tile(page.title, detail, glyph.first, glyph.second, colors, Modifier.weight(1f)) { open(page) }
        }
    }
    Group(colors) {
        LinkRow("学习与隐私", colors) { open(Page.Privacy) }
        RowDivider(colors)
        LinkRow("启用指南", colors) { open(Page.Guide) }
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) { LinkRow("关于 Vime", colors, value = BuildConfig.VERSION_NAME) { open(Page.About) } }
}

@Composable
private fun InputMethodsPage(prefs: KeyboardPrefs, colors: AppColors) {
    SectionTitle("输入语言", colors)
    Group(colors) {
        SegmentRow("键盘打开时的语言", colors, listOf("中文", "日语"), prefs.language, "键盘上的语言键上滑也能切换") { prefs.language = it }
    }
    SectionTitle("中文", colors)
    Group(colors) {
        SegmentRow("布局", colors, listOf("全拼", "九键"), prefs.layout) { prefs.layout = it }
        RowDivider(colors)
        ToggleRow("繁体中文", colors, prefs.traditionalChinese, "候选默认显示繁体字") { prefs.traditionalChinese = it }
    }
    SectionTitle("日语", colors)
    Group(colors) {
        SegmentRow("布局", colors, listOf("罗马字", "假名九宫格"), if (prefs.kanaLayout) 1 else 0) { prefs.kanaLayout = it == 1 }
    }
    Footnote("修改后重新打开键盘即可读取更新。", colors)
}

@Composable
private fun ConversionPage(prefs: KeyboardPrefs, colors: AppColors) {
    SectionTitle("所有语言", colors)
    Group(colors) {
        ToggleRow("下一词联想", colors, prefs.phraseSuggestions, "确认文字后建议接下来的词") { prefs.phraseSuggestions = it }
    }
    SectionTitle("日语", colors)
    Group(colors) {
        ToggleRow("智能排序", colors, prefs.japaneseRanking, "用本地模型调整候选顺序") { prefs.japaneseRanking = it }
        RowDivider(colors)
        ToggleRow("实时转换", colors, prefs.liveConversion, "边打假名边显示转换结果，回车确认") { prefs.liveConversion = it }
        RowDivider(colors)
        ToggleRow("退格撤销转换", colors, prefs.undoConversion, "刚转换完按退格回到读音") { prefs.undoConversion = it }
        RowDivider(colors)
        ToggleRow("用拼音查词", colors, prefs.pinyinLookup, "输入普通话拼音也能找到日语词") { prefs.pinyinLookup = it }
        RowDivider(colors)
        SegmentRow("空格宽度", colors, listOf("半角", "全角"), if (prefs.fullWidthSpace) 1 else 0, "Shift + 空格输入另一种") { prefs.fullWidthSpace = it == 1 }
        RowDivider(colors)
        val marks = listOf("、。", "，．", "、．", "，。")
        SegmentRow("句读点", colors, marks, marks.indexOf(prefs.japanesePunctuation).coerceAtLeast(0), "键盘输入的逗号和句号") { prefs.japanesePunctuation = marks[it] }
        RowDivider(colors)
        ToggleRow("上滑输入全角符号", colors, prefs.japaneseFullWidthSymbols, "！？（）：；") { prefs.japaneseFullWidthSymbols = it }
    }
    SectionTitle("中文", colors)
    Group(colors) {
        ToggleRow("智能排序", colors, prefs.chineseLanguageModel, "用本地模型调整候选顺序") { prefs.chineseLanguageModel = it }
        RowDivider(colors)
        ToggleRow("平翘舌 z/zh、c/ch、s/sh", colors, prefs.fuzzyRetroflex) { prefs.fuzzyRetroflex = it }
        RowDivider(colors)
        ToggleRow("前后鼻音 an/ang、en/eng、in/ing", colors, prefs.fuzzyNasal) { prefs.fuzzyNasal = it }
        RowDivider(colors)
        ToggleRow("声母 n/l、f/h、r/l", colors, prefs.fuzzyInitials) { prefs.fuzzyInitials = it }
        RowDivider(colors)
        ToggleRow("纠错时显示正确拼音", colors, prefs.spellingHints, "在纠错候选上方标出改正后的拼音") { prefs.spellingHints = it }
        RowDivider(colors)
        ToggleRow("u 拆字", colors, prefs.radicalLookup, "先打 u，再打各部件的拼音查字，如 uwuniao 得到“鹜”") { prefs.radicalLookup = it }
        RowDivider(colors)
        ToggleRow("上滑输入中文标点", colors, prefs.chinesePunctuation, "！？（）：；") { prefs.chinesePunctuation = it }
    }
    Footnote("模糊音：读音相近也能打出想要的字，例如 zi 也能打出“知”。修改后重新打开键盘即可读取更新。", colors)
}

/** HapticIntensity: 关闭, 中 · 60%, 强 · 100%, or a bare percentage. */
fun hapticDescription(value: Float): String {
    val percent = (value * 100).roundToInt()
    return when {
        percent == 0 -> "关闭"
        abs(value - 0.6f) < 1e-4f -> "中 · $percent%"
        abs(value - 1f) < 1e-4f -> "强 · $percent%"
        else -> "$percent%"
    }
}

@Composable
private fun FeelPage(prefs: KeyboardPrefs, colors: AppColors) {
    SectionTitle("按键反馈", colors)
    Group(colors) {
        ToggleRow("按键声音", colors, prefs.keySound) { prefs.keySound = it }
        RowDivider(colors)
        SliderRow("振动强度", colors, prefs.haptic, hapticDescription(prefs.haptic)) { value ->
            prefs.haptic = listOf(0f, 0.6f, 1f).minBy { abs(it - value) }.takeIf { abs(it - value) <= 0.04f } ?: value
        }
    }
    Footnote("靠近关闭、中、强时松手会吸附，档位之间可连续调节；振动效果以实际设备为准。", colors)
    SectionTitle("布局", colors)
    Group(colors) {
        SegmentRow("数字布局", colors, listOf("九宫格", "全键盘"), if (prefs.nineKeyNumbers) 0 else 1) { prefs.nineKeyNumbers = it == 0 }
        RowDivider(colors)
        ToggleRow("按键预览", colors, prefs.previews, "按下字母时在上方放大显示") { prefs.previews = it }
    }
    Footnote("声音、振动和数字布局也可在键盘左上角快速调整，修改后重新打开键盘即可读取更新。", colors)
}

@Composable
private fun ClipboardPage(prefs: KeyboardPrefs, colors: AppColors) {
    val context = LocalContext.current
    SectionTitle("剪贴板", colors)
    Group(colors) {
        ToggleRow("剪贴板历史", colors, prefs.clipboardHistory, "记录复制过的文字，可在键盘里再次输入") { on ->
            prefs.clipboardHistory = on
            // Turning it off deletes every record, pinned ones too, as on iOS.
            if (!on) ClipboardStore(context).use { it.clearAll() }
        }
    }
    Footnote("键盘显示时会读取你复制的文本，可能包含敏感信息。最近 24 小时的记录和你固定的条目仅保存在本机，不上传；密码管理器标记为敏感的内容不会记录。关闭功能会删除全部记录。", colors)
}

@Composable
private fun PrivacyPage(colors: AppColors, open: (Page) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(colors.card).padding(16.dp)) {
        Text("输入数据留在本机", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text("转换、纠错、排序和联想在设备上完成，不上传输入或剪贴板内容。Vime 不申请网络权限。", color = colors.secondary, fontSize = 14.sp,
            lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        InfoBlock("输入与学习", colors, "确认的词语、读音和使用情况用于本地学习，帮助调整候选。关闭智能排序或下一词联想会保留已有学习数据。")
        RowDivider(colors)
        InfoBlock("剪贴板", colors, "剪贴板历史默认关闭；开启后仅保留最近 24 小时的记录和你固定的条目。")
        RowDivider(colors)
        InfoBlock("按键校准", colors, "只保存每个键的点按偏移统计，不保存打过的文字或单次点按。")
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) { LinkRow("开源许可", colors) { open(Page.Licenses) } }
}

@Composable
private fun GuidePage(setup: SetupState, colors: AppColors) {
    val context = LocalContext.current
    SectionTitle("启用键盘", colors)
    Group(colors) {
        SettingRow("1. 在系统设置中启用 Vime", colors, if (setup.enabled) "已启用" else "进入“屏幕键盘”列表，打开 Vime",
            onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }) {
            Text(if (setup.enabled) "✓" else "去设置", color = if (setup.enabled) Color(0xFF34C759) else colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        RowDivider(colors)
        SettingRow("2. 切换到 Vime", colors, if (setup.selected) "当前键盘是 Vime" else "也可以在打字时点导航栏的键盘按钮切换",
            onClick = { context.getSystemService(InputMethodManager::class.java).showInputMethodPicker() }) {
            Text(if (setup.selected) "✓" else "切换", color = if (setup.selected) Color(0xFF34C759) else colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        InfoBlock("系统提示", colors, "启用时系统会提示输入法可能收集你输入的文字。Vime 没有网络权限，输入内容只在本机处理。")
        RowDivider(colors)
        InfoBlock("系统限制", colors, "密码输入框和部分 App 会使用系统自带的键盘。修改 App 设置后，重新打开键盘即可读取更新。")
    }
}

@Composable
private fun AboutPage(colors: AppColors, open: (Page) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        VimeLogo(colors.tint, 64.dp)
        Text("Vime", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        Text("版本 ${BuildConfig.VERSION_NAME}（安卓测试版）", color = colors.secondary, fontSize = 14.sp)
    }
    Group(colors) {
        LinkRow("源代码", colors, value = "GitHub") {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Voltline/Vime-Android")))
        }
        RowDivider(colors)
        LinkRow("开源许可", colors) { open(Page.Licenses) }
    }
    Footnote("Vime 以 GPLv3 许可开源。", colors)
}

@Composable
private fun LicensesPage(colors: AppColors) {
    val context = LocalContext.current
    val entries = remember {
        runCatching {
            val array = JSONArray(context.assets.open("licenses/LicenseManifest.json").bufferedReader().readText())
            List(array.length()) { array.getJSONObject(it) }
        }.getOrDefault(emptyList())
    }
    var expanded by remember { mutableStateOf<String?>(null) }
    for ((category, items) in entries.groupBy { it.optString("category") }) {
        SectionTitle(category, colors)
        Group(colors) {
            items.forEachIndexed { index, item ->
                if (index > 0) RowDivider(colors)
                val id = item.optString("id")
                SettingRow(item.optString("name"), colors, "${item.optString("use")} · ${item.optString("license")}",
                    onClick = { expanded = if (expanded == id) null else id }) {
                    Icon(if (expanded == id) KeyIcon.ChevronDown else KeyIcon.ChevronRight, colors.secondary.copy(alpha = 0.5f), 14.dp)
                }
                if (expanded == id) {
                    val notice = remember(id) {
                        runCatching { context.assets.open("licenses/${item.optString("noticeFile")}.txt").bufferedReader().readText() }.getOrDefault("")
                    }
                    Text(item.optString("copyright") + "\n" + item.optString("source") + "\n\n" + notice, color = colors.secondary,
                        fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp))
                }
            }
        }
    }
    Footnote("安卓版另使用 AndroidX、Jetpack Compose（Apache 2.0）和 Swift 运行库（Apache 2.0）。", colors)
}
