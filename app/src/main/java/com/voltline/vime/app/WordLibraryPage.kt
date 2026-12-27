package com.voltline.vime.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.ime.KeyboardPrefs
import java.io.File
import java.util.UUID

private val Destructive = Color(0xFFFF3B30)

/** The engine's ChineseLearnedWords.maximumCellDictionaryBytes and JapaneseUserDictionaryInterchange.maximumBytes. */
private const val CHINESE_IMPORT_LIMIT = 32 * 1024 * 1024
private const val JAPANESE_IMPORT_LIMIT = 4 * 1024 * 1024

/** Vime's own JSON goes back to 我添加的. Everything else goes to 导入的, which holds far more words. */
internal fun isVimeDictionary(data: ByteArray): Boolean {
    val bom = data.size >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte()
    for (index in (if (bom) 3 else 0) until data.size) {
        if (data[index].toInt() in listOf(0x20, 0x09, 0x0A, 0x0D)) continue
        return data[index] == '{'.code.toByte()
    }
    return false
}

/** A language's page shows while it is on or still holds words, in iOS's order. */
internal fun libraryPages(enabled: Collection<InputLanguage>, holding: Collection<InputLanguage>): List<InputLanguage> =
    listOf(InputLanguage.Japanese, InputLanguage.Chinese, InputLanguage.Korean).filter { it in enabled || it in holding }
        .ifEmpty { listOf(InputLanguage.Japanese) }

internal fun hiragana(text: String) = buildString {
    for (char in text) append(if (char in 'ァ'..'ヶ') char - 0x60 else char)
}

private val InputLanguage.key get() = when (this) {
    InputLanguage.Chinese -> "zh"
    InputLanguage.Japanese -> "ja"
    InputLanguage.Korean -> "ko"
}

/** What 词库 and its lists show. The words the user added are read and saved on
 *  the main thread, as the engine asks; the learned and imported ones on LearningStore's. */
internal class WordLibrary(private val context: Context, private val showingLearned: Boolean) {
    var ready by mutableStateOf(false); private set
    var chinese by mutableStateOf(emptyList<ChineseDictEntry>()); private set
    var japanese by mutableStateOf(emptyList<JapaneseDictEntry>()); private set
    /** Missing until read. */
    private val stored = mutableStateMapOf<InputLanguage, List<LearnedWord>>()
    /** The page in view, fixed once everything is read or the user picks one. */
    var language by mutableStateOf<InputLanguage?>(null)
    var working by mutableStateOf<String?>(null); private set
    var editing by mutableStateOf<EditingDictEntry?>(null)
    var error by mutableStateOf<String?>(null)
    var summary by mutableStateOf<String?>(null)
    /** Cleared here, and done once the keyboard opens. */
    var resetPending by mutableStateOf(emptySet<InputLanguage>()); private set

    fun words(language: InputLanguage, learned: Boolean) = stored[language]?.filter { it.learned == learned }
    fun added(language: InputLanguage) = when (language) {
        InputLanguage.Chinese -> chinese.size
        InputLanguage.Japanese -> japanese.size
        InputLanguage.Korean -> 0
    }

    fun pages(enabled: List<InputLanguage>) = libraryPages(enabled,
        InputLanguage.entries.filter { added(it) > 0 || !stored[it].isNullOrEmpty() || it == language })

    fun load(enabled: List<InputLanguage>) = EngineUserDictionaries.ensureStarted(context) { failure ->
        if (failure != null) {
            error = failure
            return@ensureStarted
        }
        ready = true
        reloadAdded()
        resetPending = emptySet()
        var left = InputLanguage.entries.size
        for (each in InputLanguage.entries) LearningStore.run(context, each.key, "list") { result ->
            // An unreadable store leaves the last known list, or a dash.
            if (result != null) stored[each] = result.rows
            if (--left == 0 && language == null) {
                val pages = pages(enabled)
                language = pages.firstOrNull {
                    if (showingLearned) !words(it, true).isNullOrEmpty() else added(it) > 0 || !words(it, false).isNullOrEmpty()
                } ?: pages.first()
            }
        }
    }

    private fun reloadAdded() {
        EngineUserDictionaries.listChinese().onSuccess { chinese = it }.onFailure(::fail)
        EngineUserDictionaries.listJapanese().onSuccess { japanese = it }.onFailure(::fail)
    }

    private fun fail(problem: Throwable) { error = problem.message ?: "词典操作失败" }

    fun add(language: InputLanguage) {
        val id = UUID.randomUUID().toString().uppercase()
        editing = if (language == InputLanguage.Chinese) EditingDictEntry.Chinese(ChineseDictEntry(id, "", ""), isNew = true)
            else EditingDictEntry.Japanese(JapaneseDictEntry(id, "", ""), isNew = true)
    }

    /** Changes what is stored, not what is on screen: an import may have added words since. */
    fun changeChinese(change: (MutableList<ChineseDictEntry>) -> Unit) = EngineUserDictionaries.listChinese().mapCatching { current ->
        EngineUserDictionaries.saveChinese(current.toMutableList().also(change)).getOrThrow()
        EngineUserDictionaries.listChinese().getOrThrow()
    }.onSuccess { chinese = it }

    fun changeJapanese(change: (MutableList<JapaneseDictEntry>) -> Unit) = EngineUserDictionaries.listJapanese().mapCatching { current ->
        EngineUserDictionaries.saveJapanese(current.toMutableList().also(change)).getOrThrow()
        EngineUserDictionaries.listJapanese().getOrThrow()
    }.onSuccess { japanese = it }

    fun remove(entry: ChineseDictEntry) { changeChinese { all -> all.removeAll { it.id == entry.id } }.onFailure(::fail) }
    fun remove(entry: JapaneseDictEntry) { changeJapanese { all -> all.removeAll { it.id == entry.id } }.onFailure(::fail) }

    fun forget(language: InputLanguage, word: LearnedWord) = store(language, "forget", "正在删除", word = word)

    fun clear(language: InputLanguage, imported: Boolean) = store(language,
        when { imported -> "clearImported"; language == InputLanguage.Chinese -> "clearLearned"; else -> "clear" }, "正在清空") {
        // Korean clears at once.
        if (!imported && language != InputLanguage.Korean) resetPending += language
    }

    private fun store(language: InputLanguage, op: String, title: String, word: LearnedWord? = null, uri: Uri? = null,
                      data: ByteArray? = null, failure: String = "学习记录操作失败", then: (LearningResult) -> Unit = {}) {
        if (working != null) return
        working = title
        LearningStore.run(context, language.key, op, word, uri, data) { result ->
            working = null
            if (result == null) error = failure else {
                stored[language] = result.rows
                then(result)
            }
        }
    }

    fun import(language: InputLanguage, uri: Uri, locale: AppLocale) {
        if (working != null) return
        val chinese = language == InputLanguage.Chinese
        val failure = if (chinese) "没有导入任何词。请选择细胞词库（.scel）、Rime 词典文本或 Vime JSON，文件不超过 32 MB。" else "词典操作失败"
        working = "正在导入"
        LearningStore.read(context, uri, if (chinese) CHINESE_IMPORT_LIMIT else JAPANESE_IMPORT_LIMIT) { data ->
            working = null
            if (data == null) error = failure
            else if (chinese && !isVimeDictionary(data)) store(language, "import", "正在导入", data = data, failure = failure) {
                summary = importSummary(it, locale)
            } else {
                val file = File(context.cacheDir, "vime_dict_import.tmp")
                runCatching { file.writeBytes(data) }
                    .mapCatching { EngineUserDictionaries.importFile(language.key, file.absolutePath).getOrThrow() }
                    .onSuccess {
                        summary = if (it.skipped == 0) translateFmt("已添加 %d 条。", locale, it.added)
                            else translateFmt("已添加 %1\$d 条，跳过 %2\$d 条无法使用的词条。", locale, it.added, it.skipped)
                    }.onFailure(::fail)
                file.delete()
                reloadAdded()
            }
        }
    }

    fun export(language: InputLanguage, kind: WordExport, uri: Uri) {
        val format = kind.format ?: return store(language, "export", "正在导出", uri = uri)
        val file = File(context.cacheDir, "vime_dict_export.tmp")
        EngineUserDictionaries.exportFile(language.key, file.absolutePath, format).mapCatching {
            requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { out -> file.inputStream().use { it.copyTo(out) } }
        }.onFailure(::fail)
        file.delete()
    }
}

internal fun importSummary(result: LearningResult, locale: AppLocale): String = when {
    result.name.isEmpty() && result.skipped == 0 -> translateFmt("已导入 %d 个词，下次打开键盘时生效。", locale, result.added)
    result.name.isEmpty() -> translateFmt("已导入 %1\$d 个词，跳过 %2\$d 行无法使用的内容。下次打开键盘时生效。", locale, result.added, result.skipped)
    result.skipped == 0 -> translateFmt("已从“%1\$s”导入 %2\$d 个词，下次打开键盘时生效。", locale, result.name, result.added)
    else -> translateFmt("已从“%1\$s”导入 %2\$d 个词，跳过 %3\$d 个无法使用的词。下次打开键盘时生效。", locale, result.name, result.added, result.skipped)
}

/** [format] is the engine's name for a file of added words; null exports the stored ones. */
internal enum class WordExport(val language: InputLanguage, val title: String, val format: String?, val file: String) {
    ChineseJson(InputLanguage.Chinese, "我添加的（Vime JSON）", "json", "VimeChineseDictionary.json"),
    ChineseText(InputLanguage.Chinese, "我添加的（文本）", "text", "VimeChineseDictionary.txt"),
    ChineseStored(InputLanguage.Chinese, "导入的和学到的（Rime 文本）", null, "VimeLearnedWords.txt"),
    JapaneseJson(InputLanguage.Japanese, "我添加的（Vime JSON）", "json", "VimeUserDictionary.json"),
    JapaneseText(InputLanguage.Japanese, "我添加的（Google 日本語入力 文本）", "mozc", "VimeUserDictionary.txt"),
    JapaneseStored(InputLanguage.Japanese, "学到的（文本）", null, "VimeJapaneseLearnedWords.txt"),
    KoreanStored(InputLanguage.Korean, "学到的（文本）", null, "VimeKoreanLearnedWords.txt"),
}

/** 词库: every word Vime keeps for the user, one page per language (KeyboardWordLibraryView).
 *  Add and import, the lists with their counts, export and clear; the lists sit one level down. */
@Composable
internal fun WordLibraryPage(library: WordLibrary, prefs: KeyboardPrefs, colors: AppColors, open: (Page) -> Unit) {
    val locale = LocalAppLocale.current
    val enabled = prefs.enabledLanguages
    // The keyboard keeps learning in other apps; coming back shows it.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, library) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) library.load(enabled) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val pages = library.pages(enabled)
    val language = library.language ?: pages.first()
    val idle = library.ready && library.working == null
    var exporting by remember(language) { mutableStateOf(false) }
    var clearing by remember(language) { mutableStateOf<Boolean?>(null) }
    var target by rememberSaveable { mutableStateOf(WordExport.ChineseJson) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) library.import(language, uri, locale)
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) library.export(target.language, target, uri)
    }
    val text = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) library.export(target.language, target, uri)
    }

    Footnote("你添加的、导入的和学到的词都在这里，只保存在本机。", colors)
    if (pages.size > 1) {
        Segmented(pages.map { it.title }, pages.indexOf(language), colors, Modifier.fillMaxWidth()) {
            if (library.working == null) library.language = pages[it]
        }
        Spacer(Modifier.height(12.dp))
    }
    val chinese = language == InputLanguage.Chinese
    if (language != InputLanguage.Korean) {
        Group(colors) {
            SettingRow("添加词条", colors, onClick = if (idle) ({ library.add(language) }) else null) {
                Text(tr("添加"), color = if (idle) colors.tint else colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            RowDivider(colors)
            SettingRow("导入词典", colors, onClick = if (idle) ({ pick.launch(arrayOf("*/*")) }) else null) {
                Text(tr("导入"), color = if (idle) colors.tint else colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Footnote(if (chinese) "支持细胞词库（.scel）、Rime 词典文本和 Vime JSON"
            else "可导入 Vime JSON、Google 日本語入力 / Microsoft IME / ATOK 导出的文本和 macOS 用户词典。", colors)
    }
    library.working?.let { Footnote("${tr(it)}…", colors) }

    val imported = library.words(language, learned = false)
    val learned = library.words(language, learned = true)
    val added = library.added(language)
    Group(colors) {
        if (language != InputLanguage.Korean) {
            LinkRow("我添加的", colors, value = if (library.ready) "$added" else "—") { open(Page.AddedWords) }
            RowDivider(colors)
        }
        if (chinese) {
            LinkRow("导入的", colors, value = imported?.size?.toString() ?: "—") { open(Page.ImportedWords) }
            RowDivider(colors)
        }
        LinkRow("学到的", colors, value = learned?.size?.toString() ?: "—") { open(Page.LearnedWords) }
    }
    if (chinese) Footnote("我添加的词排在候选第一位。导入的词选过一次后，会移到“学到的”，按使用习惯排序。", colors)
    if (language in library.resetPending) Footnote("学到的词会在下次打开键盘时清空。", colors)

    val exports = WordExport.entries.filter {
        it.language == language && if (it.format != null) added > 0 else !imported.isNullOrEmpty() || !learned.isNullOrEmpty()
    }
    if (exports.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Group(colors) {
            LinkRow("导出", colors) { exporting = !exporting }
            if (exporting) for (kind in exports) {
                RowDivider(colors)
                SettingRow(kind.title, colors, onClick = if (idle) ({
                    exporting = false
                    target = kind
                    (if (kind.format == "json") json else text).launch(kind.file)
                }) else null)
            }
        }
    }
    val clears = listOf(true, false).filter { if (it) !imported.isNullOrEmpty() else !learned.isNullOrEmpty() }
    if (clears.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Group(colors) {
            clears.forEachIndexed { index, each ->
                if (index > 0) RowDivider(colors)
                SettingRow(clearTitle(each), colors, onClick = if (idle) ({ clearing = each }) else null) {
                    Text(tr("清空"), color = if (idle) Destructive else colors.secondary, fontSize = 15.sp)
                }
            }
        }
    }
    clearing?.let { each ->
        val (title, message) = when {
            each -> "清空中文导入的词？" to "移除所有导入后还没选过的词，此操作无法撤销。你添加的词和学到的词会保留。"
            chinese -> "清空中文学到的词？" to "下次打开键盘时清空中文学到的词和候选偏好，包括导入后选过的词，此操作无法撤销。你添加的词、还没选过的导入词和其他语言会保留。"
            language == InputLanguage.Japanese -> "清空日语学到的词？" to "下次打开键盘时清空日语的转换学习和候选偏好，此操作无法撤销。你添加的词和其他语言不受影响。"
            else -> "清空韩语学到的词？" to "将清空本机保存的所有韩语常用词和下一词联想记录，此操作无法撤销。"
        }
        AlertDialog(onDismissRequest = { clearing = null }, containerColor = colors.card,
            title = { Text(tr(title), color = colors.text) },
            text = { Text(tr(message), color = colors.secondary) },
            dismissButton = { TextButton({ clearing = null }) { Text(tr("取消"), color = colors.tint) } },
            confirmButton = {
                TextButton({
                    clearing = null
                    library.clear(language, imported = each)
                }) { Text(tr(clearTitle(each)), color = Destructive) }
            })
    }
    LibraryDialogs(library, colors)
}

private fun clearTitle(imported: Boolean) = if (imported) "清空导入的词" else "清空学到的词"

/** 我添加的: tap to edit. */
@Composable
internal fun AddedWordsPage(library: WordLibrary, colors: AppColors) {
    val language = library.language ?: InputLanguage.Japanese
    var query by remember { mutableStateOf("") }
    SearchBox(query, if (language == InputLanguage.Chinese) "搜索词语或拼音" else "搜索词语或读音", colors) { query = it }
    Group(colors) {
        SettingRow("添加词条", colors, onClick = { library.add(language) }) {
            Text(tr("添加"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Spacer(Modifier.height(12.dp))
    if (language == InputLanguage.Chinese) {
        WordRows(library.chinese, query, colors, "添加词语和拼音后，打拼音时就会出现在候选里。", { it.text }, { it.pinyin },
            matches = { matchesPinyin(it.text, it.pinyin, query) },
            edit = { library.editing = EditingDictEntry.Chinese(it, isNew = false) }, delete = library::remove)
        Footnote("整段拼音与词条的完整拼音，或两个以上音节的首字母一致时，词条排在候选第一位，例如 weimai 或 wm。重新打开键盘或继续输入即可读取更新。最多保留 1,024 条。", colors)
    } else {
        val kinds = mapOf("shortcut" to tr("短语快捷输入"), "word" to tr("词语"))
        WordRows(library.japanese, query, colors, "添加词语和读音后，转换时就会出现在候选里。", { it.surface },
            { "${hiragana(it.reading)} · ${kinds[it.kind]}" },
            matches = { it.surface.contains(query.trim(), true) || hiragana(it.reading).contains(hiragana(query.trim())) },
            edit = { library.editing = EditingDictEntry.Japanese(it, isNew = false) }, delete = library::remove)
        Footnote("词语可参与分段转换和预测；短语仅在完整读音匹配时出现。读音支持假名或完整罗马字。重新打开键盘或继续输入即可读取更新。最多保留 1,024 条。", colors)
    }
    LibraryDialogs(library, colors)
}

/** 导入的 and 学到的. */
@Composable
internal fun StoredWordsPage(library: WordLibrary, learned: Boolean, colors: AppColors) {
    val locale = LocalAppLocale.current
    val language = library.language ?: InputLanguage.Japanese
    val words = library.words(language, learned)
    var query by remember { mutableStateOf("") }
    SearchBox(query, when (language) {
        InputLanguage.Chinese -> "搜索词语或拼音"
        InputLanguage.Japanese -> "搜索词语或读音"
        InputLanguage.Korean -> "搜索韩语词语"
    }, colors) { query = it }
    if (words == null) {
        Footnote("正在读取学习记录…", colors)
        return
    }
    WordRows(words, query, colors, when {
        !learned -> "从词典文件导入的词会出现在这里。"
        language == InputLanguage.Chinese -> "用全拼、双拼、注音或九宫格选过的词语会出现在这里；仓颉、速成和粤拼不在此列。"
        language == InputLanguage.Japanese -> "用日语输入选过的候选会出现在这里。"
        else -> "用韩语输入选过或提交的词语会出现在这里。"
    }, { it.text }, {
        val reading = if (language == InputLanguage.Japanese) hiragana(it.reading) else it.reading
        listOf(reading, if (learned) translateFmt("选过 %d 次", locale, it.count) else "").filter(String::isNotEmpty).joinToString(" · ")
    }, matches = {
        when (language) {
            InputLanguage.Chinese -> matchesPinyin(it.text, it.reading, query)
            InputLanguage.Japanese -> it.text.contains(query.trim(), true) || hiragana(it.reading).contains(hiragana(query.trim()))
            InputLanguage.Korean -> it.text.contains(query.trim(), true)
        }
    }, enabled = library.working == null, delete = { library.forget(language, it) })
    if (words.isNotEmpty()) Footnote(if (language == InputLanguage.Chinese) "删除和导入会在下次打开键盘时生效。"
        else "删除后键盘会在下次输入时同步更新。", colors)
    LibraryDialogs(library, colors)
}

/** "nihao" finds "ni hao", as on iOS. */
internal fun matchesPinyin(text: String, pinyin: String, query: String): Boolean {
    val letters = query.lowercase().filter { it in 'a'..'z' }
    return text.contains(query.trim(), true) || letters.isNotEmpty() && pinyin.replace(" ", "").contains(letters)
}

@Composable
private fun SearchBox(query: String, prompt: String, colors: AppColors, change: (String) -> Unit) {
    Spacer(Modifier.height(8.dp))
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(tr(prompt), color = colors.secondary, fontSize = 16.sp)
                BasicTextField(query, change, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = TextStyle(color = colors.text, fontSize = 16.sp), cursorBrush = SolidColor(colors.tint))
            }
            if (query.isNotEmpty()) Text(tr("清空"), Modifier.clickable { change("") }.padding(4.dp), color = colors.secondary, fontSize = 14.sp)
        }
    }
    Spacer(Modifier.height(12.dp))
}

private const val WORDS_PER_PAGE = 50

@Composable
private fun <T> WordRows(words: List<T>, query: String, colors: AppColors, emptyNote: String, title: (T) -> String, detail: (T) -> String,
                         matches: (T) -> Boolean, enabled: Boolean = true, edit: ((T) -> Unit)? = null, delete: (T) -> Unit) {
    val visible = remember(words, query) { if (query.isBlank()) words else words.filter(matches) }
    var chosen by remember(query) { mutableIntStateOf(0) }
    // Deleting the last word of the last page steps back one.
    val page = chosen.coerceAtMost((visible.size - 1).coerceAtLeast(0) / WORDS_PER_PAGE)
    Group(colors) {
        if (visible.isEmpty()) {
            if (words.isEmpty()) InfoBlock("还没有词语", colors, emptyNote) else InfoBlock("没有匹配的词语", colors)
        }
        if (page > 0) SettingRow("上一页", colors, onClick = { chosen = page - 1 })
        visible.drop(page * WORDS_PER_PAGE).take(WORDS_PER_PAGE).forEachIndexed { index, word ->
            if (index > 0 || page > 0) RowDivider(colors)
            WordRow(title(word), detail(word), colors, edit?.let { { it(word) } }) {
                Text(tr("删除"), Modifier.clickable(enabled = enabled) { delete(word) }.padding(8.dp), color = Destructive, fontSize = 14.sp)
            }
        }
        if (visible.size > (page + 1) * WORDS_PER_PAGE) {
            RowDivider(colors)
            SettingRow("下一页", colors, onClick = { chosen = page + 1 })
        }
    }
}

/** Not a SettingRow: that one translates its title, and a word is not interface text. */
@Composable
private fun WordRow(title: String, detail: String, colors: AppColors, onClick: (() -> Unit)?, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.text, fontSize = 17.sp)
            if (detail.isNotEmpty()) Text(detail, color = colors.secondary, fontSize = 13.sp)
        }
        trailing()
    }
}

@Composable
private fun LibraryDialogs(library: WordLibrary, colors: AppColors) {
    library.editing?.let { active ->
        DictEntryEditorDialog(active, colors, onDismiss = { library.editing = null },
            onSaveChinese = { entry ->
                val opened = (active as? EditingDictEntry.Chinese)?.takeUnless { it.isNew }?.entry
                library.changeChinese { all -> all.replaceEdited(opened, entry) { it.id } }
                    .onSuccess { library.editing = null }.exceptionOrNull()?.let { it.message ?: "词典操作失败" }
            },
            onSaveJapanese = { entry ->
                val opened = (active as? EditingDictEntry.Japanese)?.takeUnless { it.isNew }?.entry
                library.changeJapanese { all -> all.replaceEdited(opened, entry) { it.id } }
                    .onSuccess { library.editing = null }.exceptionOrNull()?.let { it.message ?: "词典操作失败" }
            })
    }
    library.error?.let { Notice("操作失败", tr(it), colors) { library.error = null } }
    library.summary?.let { Notice("导入完成", it, colors) { library.summary = null } }
}

@Composable
private fun Notice(title: String, message: String, colors: AppColors, close: () -> Unit) = AlertDialog(onDismissRequest = close,
    containerColor = colors.card, title = { Text(tr(title), color = colors.text) }, text = { Text(message, color = colors.secondary) },
    confirmButton = { TextButton(close) { Text(tr("好"), color = colors.tint) } })

/** An edited entry replaces the one it was opened from. If that one changed
 *  or went away in the meantime, the edit is refused rather than undoing it. */
internal fun <T> MutableList<T>.replaceEdited(opened: T?, edited: T, id: (T) -> String) {
    val index = indexOfFirst { id(it) == id(edited) }
    if (opened != null && (index < 0 || this[index] != opened)) error("词条已在其他地方更改，请重新打开词库后再试。")
    if (index >= 0) this[index] = edited else add(edited)
}
