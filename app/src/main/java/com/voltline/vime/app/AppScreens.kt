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
import androidx.compose.runtime.DisposableEffect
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
import com.voltline.vime.ime.HapticPreset
import com.voltline.vime.ime.KeyFeedback
import com.voltline.vime.ime.KeySoundScheme
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.ime.KeyboardTheme
import com.voltline.vime.engine.ChineseLayout
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.engine.shuangpinSchemes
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
    Skins("皮肤编辑器"), Fonts("自定义字体"), UserDict("用户词典"), LearnedWords("学习记录"),
    KeyLayout("按键上滑自定义"), NumberSymbols("数字左栏符号"), AppLanguage("界面语言"),
    Backup("备份与恢复"), Privacy("学习与隐私"), PrivacyPolicy("隐私政策"), Guide("启用指南"), About("关于 Vime"), Licenses("开源许可"),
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
fun VimeApp(prefs: KeyboardPrefs, setup: SetupState, dark: Boolean, initialPage: String? = null) {
    val colors = AppColors.of(dark)
    val locale = AppLocale.fromCode(prefs.appLanguage)
    ProvideAppStrings(locale) {
        if (!prefs.hasCompletedOnboarding && (!setup.enabled || !setup.selected)) {
            FirstLaunchFlow(setup, colors) { prefs.hasCompletedOnboarding = true }
            return@ProvideAppStrings
        }
        var tab by rememberSaveable { mutableStateOf(Tab.Typing) }
        val pages = remember {
            mutableStateListOf<Page>().apply {
                initialPage?.let { name -> Page.entries.firstOrNull { it.name == name }?.let { add(it) } }
            }
        }
        BackHandler(enabled = pages.isNotEmpty()) { pages.removeAt(pages.lastIndex) }
        Box(Modifier.fillMaxSize()) {
            VimeSkyBackdrop(dark)
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    val page = pages.lastOrNull()
                    if (page != null) PageScaffold(tr(page.title), colors, backLabel = tr("返回"), onBack = { pages.removeAt(pages.lastIndex) }) {
                        when (page) {
                            Page.InputMethods -> InputMethodsPage(prefs, colors)
                            Page.Conversion -> ConversionPage(prefs, colors)
                            Page.Feel -> FeelPage(prefs, colors)
                            Page.Clipboard -> ClipboardPage(prefs, colors)
                            Page.Skins -> SkinsPage(prefs, colors)
                            Page.Fonts -> FontsPage(prefs, colors)
                            Page.UserDict -> UserDictionaryPage(colors)
                            Page.LearnedWords -> LearnedWordsPage(colors)
                            Page.KeyLayout -> KeyLayoutPage(prefs, colors)
                            Page.NumberSymbols -> NumberSymbolsPage(prefs, colors)
                            Page.AppLanguage -> AppLanguagePage(prefs, colors)
                            Page.Backup -> BackupPage(prefs, colors)
                            Page.Privacy -> PrivacyPage(colors) { pages += it }
                            Page.PrivacyPolicy -> PrivacyPolicyPage(colors)
                            Page.Guide -> GuidePage(setup, colors) { prefs.hasCompletedOnboarding = false }
                            Page.About -> AboutPage(colors) { pages += it }
                            Page.Licenses -> LicensesPage(colors)
                        }
                    } else when (tab) {
                        Tab.Typing -> TabScaffold(tr("试打"), colors) { TypingPage(prefs, setup, colors) { pages += Page.Guide } }
                        Tab.Customize -> TabScaffold(tr("定制"), colors) { CustomizePage(prefs, colors) { pages += it } }
                        Tab.Settings -> TabScaffold(tr("设置"), colors) { SettingsPage(prefs, setup, colors) { pages += it } }
                    }
                }
                if (pages.isEmpty()) TabBar(tab, colors) { tab = it }
            }
        }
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
private fun PageScaffold(title: String, colors: AppColors, backLabel: String = "返回", onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Row(Modifier.align(Alignment.CenterStart).clickable(onClick = onBack).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(KeyIcon.ChevronLeft, colors.tint, 20.dp)
                Text(backLabel, color = colors.tint, fontSize = 17.sp)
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
                    Text(tr(tab.title), color = if (on) colors.tint else colors.secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
                Text(tr(if (!setup.enabled) "还没启用 Vime" else "还没切换到 Vime"), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(tr(if (!setup.enabled) "在系统设置中启用 Vime 后再来试打" else "点输入框后，在导航栏的键盘按钮里选择 Vime"),
                    color = colors.secondary, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Text(tr("去启用"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(colors.card).padding(16.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) {
            if (text.isEmpty()) Text(tr("输入一段文字"), color = colors.secondary.copy(alpha = 0.6f), fontSize = 17.sp)
            BasicTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                textStyle = TextStyle(color = colors.text, fontSize = 17.sp, lineHeight = 24.sp), cursorBrush = SolidColor(colors.tint))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(if (chinese) "试试输入 nihao" else "试试输入 nihongo"), color = colors.secondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(tr("清空"), color = if (text.isEmpty()) colors.secondary.copy(alpha = 0.4f) else colors.text, fontSize = 15.sp,
                modifier = Modifier.clickable(enabled = text.isNotEmpty()) { text = "" }.padding(8.dp))
            if (setup.enabled && !setup.selected) Text(tr("切换键盘"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { context.getSystemService(InputMethodManager::class.java).showInputMethodPicker() }.padding(8.dp))
        }
    }
    PracticeCard(chinese, text, colors) { text = "" }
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
                    contentAlignment = Alignment.Center) { Text(tr(key), color = tints[index], fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.width(14.dp))
                Text(tr(action), color = colors.text, fontSize = 15.sp)
            }
        }
    }
    Footnote(tr("字母上滑输入符号，长按空格拖动移动光标，⌫ 上滑清空一行。") +
        if (!chinese) tr(if (prefs.liveConversion) "实时转换已打开，输入时直接显示转换结果。" else "在「设置 → 转换与联想」中打开实时转换，输入时就会直接显示转换结果。") else "", colors)
}

// 定制

@Composable
private fun CustomizePage(prefs: KeyboardPrefs, colors: AppColors, open: (Page) -> Unit) {
    SectionTitle("内置主题", colors)
    val themes = KeyboardTheme.entries
    for (row in themes.chunked(2)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (theme in row) {
                val on = prefs.customSkinId.isEmpty() && prefs.theme == theme
                val p = palette(theme)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(colors.card)
                    .border(2.dp, if (on) colors.tint else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable { prefs.customSkinId = ""; prefs.theme = theme }.padding(10.dp)) {
                    MiniKeyboardPreview(p)
                    Text(tr(theme.title), color = colors.text, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(top = 8.dp, start = 2.dp))
                }
            }
        }
    }
    SectionTitle("进阶定制", colors)
    Group(colors) {
        LinkRow("皮肤编辑器与 .vimeskin", colors, value = if (prefs.customSkinId.isNotEmpty()) "已启用" else null) { open(Page.Skins) }
        RowDivider(colors)
        LinkRow("自定义字体", colors, value = prefs.customFontFile.ifEmpty { "系统默认" }) { open(Page.Fonts) }
        RowDivider(colors)
        LinkRow("按键上滑符号", colors, value = if (prefs.customSwipeSymbols.isEmpty()) tr("默认") else trFmt("%d 项", prefs.customSwipeSymbols.size)) { open(Page.KeyLayout) }
        RowDivider(colors)
        LinkRow("数字左栏符号", colors, value = trFmt("%d 个", prefs.numberRailSymbols.size)) { open(Page.NumberSymbols) }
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
            Text(tr(when { setup.enabled && setup.selected -> "键盘运行正常"; setup.enabled -> "已启用，尚未切换"; else -> "还没启用键盘" }),
                color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(tr(if (setup.enabled) "Vime 已在系统键盘列表中" else "在系统设置中启用 Vime"), color = colors.secondary, fontSize = 13.sp)
        }
        if (!setup.enabled) Text(tr("打开设置"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) })
    }
    SectionTitle("更多设置", colors)
    // The layout of each language on (KeyboardSettingsSummary.inputMethodsDetail).
    val locale = LocalAppLocale.current
    val layouts = prefs.enabledLanguages.joinToString(" · ") {
        translate(when (it) {
            InputLanguage.Japanese -> if (prefs.kanaLayout) "假名九宫格" else "罗马字"
            InputLanguage.Chinese -> ChineseLayout.of(prefs.layout).title
            InputLanguage.Korean -> if (prefs.koreanTenKey) "天地人" else "两套式"
        }, locale)
    }
    val tiles = listOf(
        Triple(Page.InputMethods, layouts, "中" to Color(0xFF007AFF)),
        Triple(Page.Conversion, if (prefs.phraseSuggestions) tr("下一词联想 开") else tr("下一词联想 关"), "联" to Color(0xFF5856D6)),
        Triple(Page.Feel, (if (prefs.keySound) tr("声音开") else tr("声音关")) + " · " + tr("振动") + " " + hapticDescription(prefs.haptic, locale), "触" to Color(0xFFFF9500)),
        Triple(Page.Clipboard, if (prefs.clipboardHistory) tr("历史记录已开启") else tr("历史记录已关闭"), "贴" to Color(0xFF34C759)),
    )
    for (row in tiles.chunked(2)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((page, detail, glyph) in row) Tile(page.title, detail, glyph.first, glyph.second, colors, Modifier.weight(1f)) { open(page) }
        }
    }
    SectionTitle("词库与工具", colors)
    Group(colors) {
        LinkRow("用户词典", colors) { open(Page.UserDict) }
        RowDivider(colors)
        LinkRow("学习记录", colors) { open(Page.LearnedWords) }
        RowDivider(colors)
        LinkRow("备份与恢复", colors) { open(Page.Backup) }
        RowDivider(colors)
        LinkRow("界面语言", colors, value = AppLocale.fromCode(prefs.appLanguage).label) { open(Page.AppLanguage) }
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        LinkRow("学习与隐私", colors) { open(Page.Privacy) }
        RowDivider(colors)
        LinkRow("启用指南", colors) { open(Page.Guide) }
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) { LinkRow("关于 Vime", colors, value = BuildConfig.VERSION_NAME) { open(Page.About) } }
}

/** iOS's KeyboardInputMethodsView: the languages on, each one's layout, and
 *  the language the keyboard opens in. One language always stays on. */
@Composable
private fun InputMethodsPage(prefs: KeyboardPrefs, colors: AppColors) {
    val enabled = prefs.enabledLanguages
    fun isOn(language: InputLanguage) = language in enabled
    fun canToggle(language: InputLanguage) = !isOn(language) || enabled.size > 1
    fun toggle(language: InputLanguage) {
        if (!canToggle(language)) return
        val on = isOn(language)
        when (language) {
            InputLanguage.Japanese -> prefs.japaneseInputEnabled = !on
            // Turning one off with only Japanese left keeps Japanese on.
            InputLanguage.Chinese -> { if (on && !prefs.koreanInputEnabled) prefs.japaneseInputEnabled = true; prefs.chineseInputEnabled = !on }
            InputLanguage.Korean -> { if (on && !prefs.chineseInputEnabled) prefs.japaneseInputEnabled = true; prefs.koreanInputEnabled = !on }
        }
    }
    val locale = LocalAppLocale.current
    val layoutsOf = mapOf(
        InputLanguage.Japanese to listOf("罗马字", "假名九宫格"),
        InputLanguage.Chinese to ChineseLayout.entries.map { it.title },
        InputLanguage.Korean to listOf("两套式", "天地人"),
    )
    SectionTitle("语言", colors)
    Group(colors) {
        listOf(InputLanguage.Japanese, InputLanguage.Chinese, InputLanguage.Korean).forEachIndexed { index, language ->
            if (index > 0) RowDivider(colors)
            ChoiceRow(tr(language.title), layoutsOf.getValue(language).joinToString(" · ") { translate(it, locale) }, isOn(language), colors,
                glyph = language.glyph, enabled = canToggle(language)) { toggle(language) }
        }
    }
    Footnote("至少保留一种语言；切换后，下次打开键盘时生效", colors)
    if (isOn(InputLanguage.Japanese)) {
        SectionTitle("日语键盘", colors)
        Group(colors) {
            ChoiceRow(tr("罗马字"), tr("用字母拼写假名"), !prefs.kanaLayout, colors) { prefs.kanaLayout = false }
            RowDivider(colors)
            ChoiceRow(tr("假名九宫格"), tr("点按输入あ段，上下左右滑动输入其他段"), prefs.kanaLayout, colors) { prefs.kanaLayout = true }
        }
    }
    if (isOn(InputLanguage.Chinese)) {
        SectionTitle("中文键盘", colors)
        Group(colors) {
            ChineseLayout.entries.forEachIndexed { index, layout ->
                if (index > 0) RowDivider(colors)
                ChoiceRow(tr(layout.title), tr(layout.detail), prefs.layout == layout.code, colors) { prefs.layout = layout.code }
            }
        }
        if (prefs.layout == ChineseLayout.Shuangpin.code) {
            SectionTitle("双拼方案", colors)
            Group(colors) {
                shuangpinSchemes.forEachIndexed { index, (raw, title) ->
                    if (index > 0) RowDivider(colors)
                    ChoiceRow(tr(title), null, prefs.shuangpinScheme == raw, colors) { prefs.shuangpinScheme = raw }
                }
            }
            Footnote("键面标出各键的韵母", colors)
        }
    }
    if (isOn(InputLanguage.Korean)) {
        SectionTitle("韩语键盘", colors)
        Group(colors) {
            ChoiceRow(tr("两套式"), tr("辅音在左、元音在右的全键盘"), !prefs.koreanTenKey, colors) { prefs.koreanTenKey = false }
            RowDivider(colors)
            ChoiceRow(tr("天地人"), tr("用ㅣ、ㆍ、ㅡ三笔拼出元音的十键键盘，连按辅音键切换"), prefs.koreanTenKey, colors) { prefs.koreanTenKey = true }
        }
    }
    if (enabled.size >= 2) {
        SectionTitle("输入语言", colors)
        Group(colors) {
            SegmentRow("键盘打开时的语言", colors, enabled.map { it.title }, enabled.indexOf(prefs.openingLanguage).coerceAtLeast(0)) {
                prefs.language = enabled[it].code
            }
        }
        Footnote(if (enabled.size == 3) "打开键盘时使用的语言；在键盘上，向上斜滑语言键可在已启用的语言间切换"
            else "打开键盘时使用的语言；在键盘上，向上滑动语言键即可在已启用的语言之间切换", colors)
    }
}

/** A row of a choice list: an optional glyph, the title and a line under
 *  it, and a check mark when chosen (KeyboardInputMethodsView.row). */
@Composable
private fun ChoiceRow(title: String, detail: String?, selected: Boolean, colors: AppColors, glyph: String? = null,
                      enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (detail != null) 10.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            Text(glyph, color = colors.tint, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(28.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) colors.text else colors.secondary, fontSize = 17.sp)
            if (detail != null) Text(detail, color = colors.secondary, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        if (selected) Icon(KeyIcon.Check, colors.tint, 16.dp)
    }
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
    SectionTitle("英文", colors)
    Group(colors) {
        ToggleRow("句首自动大写", colors, prefs.englishAutoCapitalize, "在行首或句末标点后自动大写首字母") { prefs.englishAutoCapitalize = it }
        RowDivider(colors)
        ToggleRow("双空格输入句号", colors, prefs.englishDoubleSpacePeriod, "快速连按两次空格自动转为句号加空格") { prefs.englishDoubleSpacePeriod = it }
        RowDivider(colors)
        ToggleRow("滑行输入", colors, prefs.glideTyping, "划过字母输入单词，字母键横划不再移动光标") { prefs.glideTyping = it }
    }
    Footnote("模糊音：读音相近也能打出想要的字，例如 zi 也能打出“知”。修改后重新打开键盘即可读取更新。", colors)
}

/** HapticIntensity: 关闭, 中 · 60%, 强 · 100%, or a bare percentage. */
fun hapticDescription(value: Float, locale: AppLocale = AppLocale.ZhHans): String {
    val percent = (value * 100).roundToInt()
    return when {
        percent == 0 -> translate("关闭", locale)
        abs(value - 0.6f) < 1e-4f -> "${translate("中", locale)} · $percent%"
        abs(value - 1f) < 1e-4f -> "${translate("强", locale)} · $percent%"
        else -> "$percent%"
    }
}

@Composable
private fun FeelPage(prefs: KeyboardPrefs, colors: AppColors) {
    val context = LocalContext.current
    val sampler = remember(context) { KeyFeedback(context) }
    DisposableEffect(sampler) { onDispose { sampler.release() } }
    SectionTitle("按键反馈", colors)
    Group(colors) {
        ToggleRow("按键声音", colors, prefs.keySound) { prefs.keySound = it }
        RowDivider(colors)
        ChoiceChipRow(
            title = "声音方案",
            values = KeySoundScheme.entries,
            selected = prefs.keySoundScheme,
            label = { it.title },
            enabled = prefs.keySound,
            colors = colors,
        ) { scheme ->
            prefs.keySoundScheme = scheme
            sampler.playSoundSample(scheme)
        }
        RowDivider(colors)
        SliderRow("振动强度", colors, prefs.haptic, hapticDescription(prefs.haptic, LocalAppLocale.current)) { value ->
            prefs.haptic = listOf(0f, 0.6f, 1f).minBy { abs(it - value) }.takeIf { abs(it - value) <= 0.04f } ?: value
        }
        RowDivider(colors)
        ChoiceChipRow(
            title = "振动风格",
            values = HapticPreset.entries,
            selected = prefs.hapticPreset,
            label = { it.title },
            enabled = prefs.haptic > 0f,
            colors = colors,
        ) { preset ->
            prefs.hapticPreset = preset
            sampler.playHapticSample(preset, prefs.haptic)
        }
    }
    Footnote("点按声音方案或振动风格可试听、试振，振动强度对每种风格都有效；靠近关闭、中、强时松手会吸附，档位之间可连续调节；静音时不播放按键声，振动效果以实际设备为准。", colors)
    SectionTitle("布局", colors)
    Group(colors) {
        SegmentRow("数字布局", colors, listOf("九宫格", "全键盘"), if (prefs.nineKeyNumbers) 0 else 1) { prefs.nineKeyNumbers = it == 0 }
        RowDivider(colors)
        SegmentRow("单手模式", colors, listOf("关闭", "靠左", "靠右"), prefs.oneHanded, "竖屏时将按键区收窄至一侧") { prefs.oneHanded = it }
        RowDivider(colors)
        val heightNorm = ((prefs.keyboardHeightScale - 0.85f) / 0.35f).coerceIn(0f, 1f)
        SliderRow("键盘高度", colors, heightNorm, "${(prefs.keyboardHeightScale * 100).roundToInt()}%") { raw ->
            val v = 0.85f + raw * 0.35f
            prefs.keyboardHeightScale = if (abs(v - 1.0f) <= 0.025f) 1.0f else v
        }
        RowDivider(colors)
        ToggleRow("按键预览", colors, prefs.previews, "按下字母时在上方放大显示") { prefs.previews = it }
        if (prefs.previews) {
            RowDivider(colors)
            val dwellNorm = (prefs.previewDwellMs / 500f).coerceIn(0f, 1f)
            SliderRow("预览停留时间", colors, dwellNorm, "${prefs.previewDwellMs} ms") { raw ->
                prefs.previewDwellMs = ((raw * 500f) / 10f).roundToInt() * 10
            }
        }
    }
    Footnote("声音、振动、单手模式、键盘高度和数字布局也可在键盘左上角快速调整，修改后重新打开键盘即可读取更新。", colors)
}

/** iOS ChoiceChips: 3-column chip grid under a row title, dimmed when disabled. */
@Composable
private fun <T> ChoiceChipRow(
    title: String,
    values: List<T>,
    selected: T,
    label: (T) -> String,
    enabled: Boolean,
    colors: AppColors,
    onSelect: (T) -> Unit,
) {
    val contentAlpha = if (enabled) 1f else 0.4f
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr(title), color = colors.text.copy(alpha = contentAlpha), fontSize = 17.sp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in values.chunked(3)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in row) {
                        val on = item == selected
                        Box(
                            Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        on -> colors.tint.copy(alpha = contentAlpha)
                                        else -> colors.fill.copy(alpha = contentAlpha)
                                    }
                                )
                                .clickable(enabled = enabled) { onSelect(item) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                tr(label(item)),
                                color = if (on) Color.White.copy(alpha = contentAlpha) else colors.text.copy(alpha = contentAlpha),
                                fontSize = 14.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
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
    if (prefs.clipboardHistory) {
        ClipboardPinsSection(colors)
    }
}

@Composable
private fun PrivacyPage(colors: AppColors, open: (Page) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(colors.card).padding(16.dp)) {
        Text(tr("输入数据留在本机"), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(tr("转换、纠错、排序和联想在设备上完成，不上传输入或剪贴板内容。Vime 不申请网络权限。"), color = colors.secondary, fontSize = 14.sp,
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
    LearningDataSection(colors)
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        LinkRow("完整隐私政策", colors) { open(Page.PrivacyPolicy) }
        RowDivider(colors)
        LinkRow("开源许可", colors) { open(Page.Licenses) }
    }
}

@Composable
private fun GuidePage(setup: SetupState, colors: AppColors, onRestartOnboarding: () -> Unit = {}) {
    val context = LocalContext.current
    SectionTitle("启用键盘", colors)
    Group(colors) {
        SettingRow("1. 在系统设置中启用 Vime", colors, if (setup.enabled) "已启用" else "进入“屏幕键盘”列表，打开 Vime",
            onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }) {
            Text(if (setup.enabled) "✓" else tr("去设置"), color = if (setup.enabled) Color(0xFF34C759) else colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        RowDivider(colors)
        SettingRow("2. 切换到 Vime", colors, if (setup.selected) "当前键盘是 Vime" else "也可以在打字时点导航栏的键盘按钮切换",
            onClick = { context.getSystemService(InputMethodManager::class.java).showInputMethodPicker() }) {
            Text(if (setup.selected) "✓" else tr("切换"), color = if (setup.selected) Color(0xFF34C759) else colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        RowDivider(colors)
        SettingRow("重新观看首启 4 步引导", colors, onClick = onRestartOnboarding) {
            Text(tr("打开"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
        Text(trFmt("版本 %s（安卓测试版）", BuildConfig.VERSION_NAME), color = colors.secondary, fontSize = 14.sp)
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
