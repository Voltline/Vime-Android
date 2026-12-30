package com.voltline.vime

import com.voltline.vime.app.readSettingsSummary
import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.text.InputType
import android.util.Base64
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import com.voltline.vime.engine.*
import com.voltline.vime.ime.*
import com.voltline.vime.keyboard.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Exercise the shipped JNI library and a real Editable. Never use the user's IME or clipboard. */
class ParityInstrumentation : Instrumentation() {
    private class Editor(context: Context) : InputMethodService() {
        init { attachBaseContext(context) }
        val view = EditText(context)
        val info = EditorInfo()
        val connection = requireNotNull(view.onCreateInputConnection(info))
        override fun getCurrentInputConnection(): InputConnection = connection
        override fun getCurrentInputEditorInfo(): EditorInfo = info
        override fun sendDownUpKeyEvents(keyEventCode: Int) {
            view.onKeyDown(keyEventCode, KeyEvent(KeyEvent.ACTION_DOWN, keyEventCode))
            view.onKeyUp(keyEventCode, KeyEvent(KeyEvent.ACTION_UP, keyEventCode))
        }
    }

    private lateinit var editor: Editor
    private lateinit var c: KeyboardController
    private val output = StringBuilder()
    private var failures = 0
    private val text get() = editor.view.text.toString()

    private var migration: String? = null
    private var replay = false
    private var restart: Int? = null
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        migration = arguments?.getString("migration")
        restart = arguments?.getString("restart")?.toInt()
        replay = arguments?.getString("m4") == "true"
        start()
    }

    override fun onStart() {
        try {
            check(targetContext.packageName == "com.voltline.vime.parity")
            ui {
                editor = Editor(targetContext)
                c = KeyboardController(editor)
            }
            when {
                migration != null -> checkUpgrade()
                restart != null -> checkRestart(checkNotNull(restart))
                else -> runScenarios()
            }
        } catch (e: Throwable) {
            failures++
            output.appendLine(e.stackTraceToString())
        } finally {
            if (::c.isInitialized) ui { c.finishInput(); c.stop() }
        }
        output.appendLine(if (failures == 0) "PARITY PASSED" else "PARITY FAILURES $failures")
        finish(if (failures == 0) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", output.toString()) })
    }

    // Run seed on the previous APK, then verify after adb install -r without resetting stores.
    private fun checkUpgrade() {
        check(migration == "seed" || migration == "verify")
        val seed = migration == "seed"
        ui {
            if (seed) c.prefs.koreanInputEnabled = true
            check(c.prefs.koreanInputEnabled)
            c.start()
        }
        waitFor(90000) { c.ready }
        if (seed) {
            val payload = "你好\tni hao\t123\n".toByteArray()
            learning("import", "zh") { put("data", Base64.encodeToString(payload, Base64.NO_WRAP)) }
        }
        check(learning("list", "zh").getJSONArray("entries").toString().contains("你好"))
        ui {
            for (lang in listOf("zh", "ja")) {
                val request = JSONObject().put("lang", lang)
                val expected = if (lang == "zh") "早安" else "朝食"
                if (seed) {
                    val item = JSONObject().put("id", UUID.randomUUID().toString().uppercase())
                    if (lang == "zh") item.put("pinyin", "zao an").put("text", expected)
                    else item.put("reading", "ちょうしょく").put("surface", expected).put("kind", "word")
                    val data = JSONObject().put("version", 1).put("entries", JSONArray().put(item))
                    request.put("op", "save").put("archive", data.toString())
                    check(JSONObject(NativeEngine.call("dictionary", 0, request.toString())).getBoolean("ok"))
                }
                val result = NativeEngine.call("dictionary", 0, request.put("op", "list").toString())
                check(JSONObject(result).getJSONArray("entries").toString().contains(expected))
            }
        }
        output.appendLine("PASS migration $migration")
    }

    private fun runScenarios() {
        scenario("reset disables history and clears pinned entries") {
            ui {
                c.prefs.clipboardHistory = true
                c.clipboard.add("reset")
                check(c.clipboard.setPinned(c.clipboard.entries().first().id, true))
                c.prefs.resetToDefaults()
                check(!c.prefs.clipboardHistory && c.clipboard.entries().isEmpty())
            }
        }
        scenario("resources an interrupted copy left empty are copied again") {
            val dir = EngineData.install(targetContext)
            val schema = File(dir, "RimeData.bundle/vime_t9.schema.yaml")
            val size = schema.length()
            check(size > 0)
            // What an earlier version left: its marker, and files that never reached storage.
            schema.writeText("")
            File(dir, "VERSION").writeText(targetContext.assets.open("engine/VERSION").use { it.readBytes().decodeToString().trim() })
            EngineData.install(targetContext)
            check(schema.length() == size)
            val time = schema.lastModified()
            EngineData.install(targetContext)
            check(schema.lastModified() == time) { "copied again for nothing" }
        }
        ui {
            c.prefs.koreanInputEnabled = true
            c.start()
        }
        waitFor(90000) { c.ready }
        // Dictionary round trips at the end of a previous run register 日本.
        // An empty preference store alone does not remove that ranking signal.
        scenario("isolated ranking stores and dashboard counts") {
            learning("clear", "all")
            ui {
                for (lang in listOf("zh", "ja")) {
                    val empty = JSONObject().put("version", 1).put("entries", JSONArray())
                    val request = JSONObject().put("lang", lang).put("op", "save").put("archive", empty.toString())
                    check(JSONObject(NativeEngine.call("dictionary", 0, request.toString())).getBoolean("ok"))
                }
            }
            val summary = checkNotNull(readSettingsSummary())
            check(summary.optInt("dictionary", -1) == 0 && summary.optInt("learned", -1) == 0) { summary.toString() }
        }
        if (replay) measureInput() else checkParity()
    }

    private fun checkParity() {
        checkRanking()
        checkInput()
        scenario("host ABI preserves supplementary characters and embedded zero") {
            field(0)
            ui {
                val literal = "茶🍵\u0000点心"
                val result = JSONObject(NativeEngine.insertLiteral(literal))
                check(result.getJSONArray("edits").getJSONObject(0).getString("insert") == literal)
            }
        }
        scenario("host ABI edits before the Chinese preedit caret") {
            field(0)
            input("nihaoshijie")
            waitFor { !c.state.stale && c.state.preedit.contains("hao") }
            ui {
                val marked = c.state.preedit
                val offset = marked.indexOf("hao") + 3
                c.selectionChanged(offset, offset, 0, marked.length)
                check(c.state.caret == offset)
                c.backspace()
                c.type("i")
            }
            waitFor { !c.state.stale && c.state.candidates.any { it.text == "你还" } }
            ui {
                check(c.state.preedit.filterNot { it.isWhitespace() } == "nihaishijie")
                c.clearComposition()
                check(!c.composing)
            }
        }
        checkFeatures()
        checkStores()
    }

    // -e m4 true on a clean .parity install. Measure the real controller,
    // including JNI and editor work. The first non-stale observation is an
    // upper bound, since asynchronous updates are sampled from the UI queue.
    private fun measureInput() {
        val traces = listOf(
            Triple("short", 0, "nihao"),
            Triple("long55", 0, "womenjintianxiawuqukafeitingtantanzhegexiangmudejinzhan"),
            Triple("long60", 0, "zhegewentiwomenyijingtaolunlehenjiulekeshihaishimeiyoujieguo"),
            Triple("nine", 1, "64426744543"), Triple("flypy", 2, "nihcuijp"),
            Triple("romaji", 0, "kyouhaiitenkidesune"), Triple("kana", 0, "きょうはいいてんきですね")
        )
        fun stats(values: List<Long>): String {
            val sorted = values.sorted()
            return listOf(50, 95, 99, 100).joinToString(",") { sorted[(sorted.size * it - 1) / 100].toString() }
        }
        for (enabled in listOf(false, true)) {
            ui {
                c.prefs.shuangpinScheme = "flypy"
                c.prefs.japaneseRanking = enabled
                c.prefs.chineseLanguageModel = enabled
                c.prefs.phraseSuggestions = true
            }
            for ((name, layout, keys) in traces) {
                val ja = name == "romaji" || name == "kana"
                field(if (ja) 1 else 0, layout)
                if (enabled) {
                    val end = System.nanoTime() + 30_000_000_000L
                    while (!learning("summary", "all").getBoolean(if (ja) "ja" else "zh")) {
                        check(System.nanoTime() < end) { "model unavailable for $name" }
                        Thread.sleep(50)
                    }
                }
                for (pass in 0..1) for (delete in listOf(false, true)) {
                    val sync = mutableListOf<Long>()
                    val ready = mutableListOf<Long>()
                    var empty = 0
                    for (key in keys) {
                        var start = 0L
                        var observed = 0L
                        fun observe() {
                            if (!c.state.stale) {
                                observed = System.nanoTime()
                                if (c.state.candidates.isEmpty()) empty++
                            }
                        }
                        ui {
                            if (!delete || c.composing) {
                                start = System.nanoTime()
                                if (delete) c.backspace() else c.type(key.toString())
                                sync.add((System.nanoTime() - start) / 1000)
                                observe()
                            }
                        }
                        if (start == 0L) break
                        while (observed == 0L) {
                            check(System.nanoTime() - start < 5_000_000_000L) { "timeout in $name" }
                            Thread.sleep(1)
                            ui { observe() }
                        }
                        ready.add((observed - start) / 1000)
                        if (enabled) Thread.sleep(((start + 40_000_000 - System.nanoTime()) / 1_000_000).coerceAtLeast(0L))
                    }
                    ui { check(c.composing != delete) { "composition in $name" } }
                    check(sync.isNotEmpty())
                    if (pass == 1) output.appendLine("M4 $name model=$enabled delete=$delete n=${sync.size} empty=$empty sync_us=${stats(sync)} observed_us=${stats(ready)}")
                }
            }
        }
    }

    private fun ui(action: () -> Unit) {
        var failure: Throwable? = null
        runOnMainSync { try { action() } catch (e: Throwable) { failure = e } }
        failure?.let { throw it }
    }

    private fun waitFor(timeout: Long = 3500, condition: () -> Boolean) {
        val deadline = android.os.SystemClock.elapsedRealtime() + timeout
        do {
            var ready = false
            ui { ready = condition() }
            if (ready) return
            Thread.sleep(40)
        } while (android.os.SystemClock.elapsedRealtime() < deadline)
        var detail = ""
        ui { detail = "panel=${c.panel} stale=${c.state.stale} current=${c.state.syllable} items=${c.state.syllables.take(8)} grid=${c.expanded.take(6).map { it.text }}" }
        error("timeout $detail")
    }

    private fun scenario(name: String, test: () -> Unit) {
        try {
            test()
            output.appendLine("PASS $name")
        } catch (e: Throwable) {
            failures++
            ui { output.appendLine("FAIL $name $e ${e.stackTrace.firstOrNull()} text=$text ${c.state.language} ${c.state.candidates.take(6).map { it.text }}") }
        }
    }

    private fun field(lang: Int, layout: Int = 0, type: Int = InputType.TYPE_CLASS_TEXT, options: Int = 0) = ui {
        c.finishInput()
        editor.view.setText("")
        editor.info.inputType = type
        editor.info.imeOptions = options
        c.prefs.language = lang
        c.prefs.layout = layout
        c.startInput(false)
        if (c.state.english && type == InputType.TYPE_CLASS_TEXT) c.toggleEnglish()
    }

    private fun input(value: String) = ui { value.forEach { c.type(it.toString()) } }

    private fun choose(expected: String) {
        waitFor { !c.state.stale && c.state.candidates.any { it.text == expected } }
        ui { c.select(c.state.candidates.first { it.text == expected }.index) }
        // Rime can post the commit after select returns.
        waitFor { text == expected && !c.composing }
    }

    private fun checkRanking() {
        scenario("Chinese and Japanese ranking with models off and on") {
            for (enabled in listOf(false, true)) {
                ui {
                    c.prefs.liveConversion = true
                    c.prefs.japaneseRanking = enabled
                    c.prefs.chineseLanguageModel = enabled
                    c.prefs.phraseSuggestions = false
                }
                val examples = linkedMapOf("nihao" to "你好", "women" to "我们", "zhongguo" to "中国",
                    "xianren" to "现任", "jintiantianqi" to "今天天气", "toukyou" to "東京", "nihongo" to "日本語",
                    "arigatou" to "ありがとう", "kyou" to "今日", "watashi" to "私")
                examples.entries.forEachIndexed { index, (keys, expected) ->
                    field(if (index < 5) 0 else 1)
                    if (enabled && index == 0) {
                        // Compare model-on with the preloaded iOS model, not a cold fallback.
                        val deadline = android.os.SystemClock.elapsedRealtime() + 10000
                        while (!learning("summary", "all").getBoolean("zh")) {
                            check(android.os.SystemClock.elapsedRealtime() < deadline) { "Chinese model not ready" }
                            Thread.sleep(100)
                        }
                    }
                    input(keys)
                    waitFor { !c.state.stale && c.state.candidates.isNotEmpty() }
                    Thread.sleep(700)
                    ui {
                        val top = c.state.candidates.take(5).map { it.text }
                        output.appendLine("REF $enabled $keys " + top.joinToString("|"))
                        check(top.first() == expected) { "$keys $top" }
                        if (keys == "kyou") {
                            val today = java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.ROOT).format(java.util.Date())
                            check(today in top) { "$today missing from $top" }
                        }
                    }
                }
            }
        }
        ui {
            c.prefs.liveConversion = false
            c.prefs.japaneseRanking = true
            c.prefs.chineseLanguageModel = true
            c.prefs.phraseSuggestions = true
        }
    }

    private fun checkInput() {
        val chinese = listOf("nihao" to "你好", "64426" to "你好", "nihc" to "你好",
            "ㄋㄧˇㄏㄠˇ" to "你好", "onf" to "你", "of" to "你", "wqi" to "你", "neihou" to "你好")
        chinese.forEachIndexed { index, (keys, word) ->
            scenario("Chinese ${ChineseLayout.of(index)}") {
                field(0, index)
                input(keys)
                choose(word)
            }
        }
        scenario("dense nine-key lookup after backspace and retyping") {
            // The final keys exercise the four-lane system dictionary lookup.
            val keys = "94686649663694675429426"
            var modelEnabled = false
            ui {
                modelEnabled = c.prefs.chineseLanguageModel
                c.prefs.chineseLanguageModel = false
            }
            try {
                field(0, 1)
                input(keys)
                waitFor { !c.state.stale && c.state.candidates.isNotEmpty() }
                var preedit = ""
                var first = ""
                ui {
                    preedit = c.state.preedit
                    first = c.state.candidates.first().text
                    check(preedit.isNotEmpty())
                    c.backspace()
                }
                waitFor { !c.state.stale && c.state.preedit != preedit }
                input(keys.takeLast(1))
                waitFor { !c.state.stale && c.state.preedit == preedit &&
                    c.state.candidates.firstOrNull()?.text == first }
            } finally {
                ui {
                    c.clearComposition()
                    c.prefs.chineseLanguageModel = modelEnabled
                }
            }
        }
        for ((scheme, _) in shuangpinSchemes) scenario("shuangpin $scheme") {
            ui { c.prefs.shuangpinScheme = scheme }
            field(0, 2)
            input("ni")
            choose("你")
        }
        scenario("Japanese conversion and reopening") {
            field(1)
            input("nihon")
            choose("日本")
            ui { check(c.state.reconvert != null); c.reconvert(); check(c.composing) }
        }
        scenario("Japanese misreading offers the intended word") {
            field(1)
            input("fuinki")
            waitFor { !c.state.stale && c.state.candidates.any { it.text == "雰囲気" } }
            ui {
                val word = c.state.candidates.first { it.text == "雰囲気" }
                check(word.note == "正确读音 ふんいき") { "note=${word.note}" }
                // Never the lead or the first row: after min(5, count) engine candidates.
                check(word.index in 1..5) { "index=${word.index}" }
            }
            choose("雰囲気")
        }
        scenario("kana flick") {
            field(1)
            ui { c.kana(0, 1); check(c.composing && text == "い") }
        }
        scenario("Korean jamo assembly") {
            field(2)
            ui { "gks".forEach { c.letter(it.toString()) }; check(text == "한") }
        }
        for ((lang, word) in listOf(0 to "你好", 1 to "ニホン", 1 to "日本")) scenario("reconvert and restore $word") {
            field(lang)
            ui {
                editor.view.setText("[$word]")
                editor.view.setSelection(1, 1 + word.length)
                c.selectionChanged(1, 1 + word.length)
            }
            waitFor { c.selectedForConversion == word }
            ui {
                c.convertSelection()
                check(c.composing && c.originalSelection == word)
                c.restoreSelection()
                check(!c.composing && text == "[$word]")
            }
        }
        scenario("Japanese mixed readings") {
            val examples = mapOf(
                "今日は天気がいい" to "きょうはてんきがいい",
                "一人" to "ひとり",
                "大人" to "おとな",
                "東京都" to "とうきょうと",
                "生ビール" to "なまびーる",
                "上手" to "じょうず",
                "昨日" to "きのう",
                "新しい携帯電話" to "あたらしいけいたいでんわ",
                "取り扱い説明書" to "とりあつかいせつめいしょ",
                "よろしくお願いします" to "よろしくおねがいします",
                "雰囲気" to "ふんいき",
                "風邪を引いた" to "かぜをひいた",
                "七夕" to "たなばた",
                "人々" to "ひとびと",
                "北海道" to "ほっかいどう",
            )
            val wrong = examples.mapNotNull { (surface, expected) ->
                val reading = NativeEngine.call("kanaReading", 0, surface).substringAfterLast('\n')
                if (reading == expected.replace(" ", "")) null else "$surface=$reading"
            }
            check(wrong.isEmpty()) { wrong.joinToString() }
        }
        scenario("Chinese phrase readings") {
            val examples = mapOf(
                "银行" to "yin hang",
                "行走" to "xing zou",
                "重庆" to "chong qing",
                "重要" to "zhong yao",
                "长城" to "chang cheng",
                "长大" to "zhang da",
                "还是" to "hai shi",
                "觉得" to "jue de",
                "睡觉" to "shui jiao",
                "暖和" to "nuan huo",
                "参差" to "cen ci",
                "一模一样" to "yi mu yi yang",
                "西安" to "xi an",
                "女儿" to "nv er",
                "绿色" to "lv se",
                "我们明天去银行" to "wo men ming tian qu yin hang",
                "銀行" to "yin hang",
                "頭髮" to "tou fa",
                "覺得" to "jue de",
                "著急" to "zhao ji",
                "着急" to "zhao ji",
                "著名" to "zhu ming",
                "著作" to "zhu zuo",
            )
            val wrong = examples.mapNotNull { (surface, expected) ->
                val reading = NativeEngine.call("hanReading", 0, surface).substringAfterLast('\n')
                if (reading == expected.replace(" ", "")) null else "$surface=$reading"
            }
            check(wrong.isEmpty()) { wrong.joinToString() }
        }
        scenario("an English word beside pinyin takes the dictionary's case") {
            ui { c.prefs.chineseLanguageModel = true }
            field(0)
            // The model decides whether a mixed reading is shown, and a slow
            // emulator can miss its window: type at a normal pace, and again.
            waitFor(10000) { learning("summary", "all").getBoolean("zh") }
            for ((keys, expected) in listOf("wodeiphone" to "我的iPhone", "womenzaigithubshangtijiao" to "我们在GitHub上提交",
                "woxiangmaiPhone" to "我想买Phone")) {
                val shown = (1..3).any {
                    field(0)
                    keys.forEach { key -> input(key.toString()); Thread.sleep(120) }
                    runCatching { choose(expected) }.isSuccess
                }
                check(shown) { "$keys never offered $expected" }
            }
        }
        scenario("mixed pinyin leads with the word it spells, not a correction rule's") {
            ui { c.prefs.chineseLanguageModel = true }
            field(0)
            waitFor(10000) { learning("summary", "all").getBoolean("zh") }
            val wrong = listOf("sji" to "手机", "dfang" to "地方", "nme" to "那么", "xzai" to "现在").filterNot { (keys, expected) ->
                // A slow emulator can miss the ranking's window: up to three tries.
                (1..3).any {
                    field(0)
                    input("jintian")
                    choose("今天")
                    keys.forEach { key -> input(key.toString()); Thread.sleep(120) }
                    Thread.sleep(500)
                    waitFor { !c.state.stale }
                    var top = emptyList<String>()
                    ui { top = c.state.candidates.take(5).map { it.text } }
                    output.appendLine("MIXED $keys " + top.joinToString("|"))
                    top.firstOrNull() == expected
                }
            }
            check(wrong.isEmpty()) { "not first: $wrong" }
        }
        scenario("full pinyin glide, one word a gesture") {
            // QWERTY centres in dp, 36 x 48 keys: the path is drawn through them.
            val rows = listOf("qwertyuiop" to 0f, "asdfghjkl" to 0.5f, "zxcvbnm" to 1.5f)
            val centres = rows.flatMapIndexed { row, (letters, shift) ->
                letters.mapIndexed { i, ch -> ch to Pair(18f + 36f * (i + shift), 24f + 48f * row) }
            }.toMap()
            fun request(word: String): String {
                val keys = JSONObject().apply { centres.forEach { (ch, xy) -> put(ch.toString(), org.json.JSONArray().put(xy.first).put(xy.second)) } }
                val points = org.json.JSONArray()
                word.map { centres.getValue(it) }.zipWithNext().forEach { (a, b) ->
                    for (t in 0 until 8) points.put(org.json.JSONArray().put(a.first + (b.first - a.first) * t / 8f).put(a.second + (b.second - a.second) * t / 8f))
                }
                centres.getValue(word.last()).let { points.put(org.json.JSONArray().put(it.first).put(it.second)) }
                return JSONObject().put("keys", keys).put("size", org.json.JSONArray().put(36).put(48)).put("points", points).toString()
            }
            ui { c.prefs.glideTyping = true }
            try {
                field(0)
                waitFor(10000) { c.state.pinyinGlide && c.glideTypingActive }
                ui { c.glidePinyin(request("nihao")) }
                waitFor(10000) { !c.state.glidePending && c.composing && c.state.candidates.take(3).any { it.text == "你好" } }
                ui { c.glidePinyin(request("shijie")) }
                waitFor(10000) { !c.state.glidePending && c.state.candidates.take(3).any { it.text == "你好世界" } }
                var after = emptyList<String>()
                ui { after = c.state.candidates.take(5).map { it.text } }
                output.appendLine("GLIDE " + after.joinToString("|"))
                // ⌫ takes back the last gesture only.
                ui { c.backspace() }
                waitFor { !c.state.stale && c.state.candidates.take(3).any { it.text == "你好" } && c.state.candidates.none { it.text == "你好世界" } }
                // Nothing is committed: a chosen word would be learned and change later scenarios.
            } finally {
                ui { c.prefs.glideTyping = false }
                field(0)
            }
        }
        scenario("stale selection") {
            field(0)
            ui {
                editor.view.setText("你好世界")
                editor.view.setSelection(0, 2)
                c.selectionChanged(0, 2)
            }
            waitFor { c.selectedForConversion == "你好" }
            ui {
                editor.view.setSelection(2, 4)
                c.convertSelection()
                check(!c.composing && text == "你好世界")
            }
        }
        scenario("English contraction undo") {
            ui { c.prefs.englishContractions = true }
            field(1)
            ui { c.toggleEnglish() }
            input("dont")
            ui { c.space(); check(text.replace('’', '\'') == "don't "); c.backspace(); check(text == "dont") }
        }
        scenario("paired insertion and delete") {
            field(0)
            ui { c.literal("("); check(text == "()"); c.backspace(); check(text.isEmpty()) }
        }
        scenario("line deletion undo") {
            field(1)
            ui { c.literal("one\ntwo"); c.deleteLine(); check(text == "one\n"); c.undoLineDeletion(); check(text == "one\ntwo") }
        }
        scenario("line undo ignores a changed field at the same caret") {
            field(1)
            ui {
                c.literal("one\ntwo")
                c.deleteLine()
                check(text == "one\n")
                editor.view.setText("tea\n")
                editor.view.setSelection(4)
                c.undoLineDeletion()
                check(text == "tea\n")
            }
        }
        scenario("stepwise delete gives a line break back without sending") {
            field(1, type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, options = EditorInfo.IME_ACTION_SEND)
            var sent = 0
            ui {
                editor.view.setOnEditorActionListener { _, _, _ -> sent++; true }
                try {
                    c.literal("one\ntwo")
                    c.deleteStepsBegin()
                    c.deleteStep(-5)
                    check(text == "on") { "deleted to $text" }
                    c.deleteStep(5)
                    check(text == "one\ntwo") { "restored $text" }
                    check(sent == 0) { "the restored line break sent the message" }
                    // The listener does see a real send.
                    editor.connection.performEditorAction(EditorInfo.IME_ACTION_SEND)
                    check(sent == 1)
                } finally {
                    editor.view.setOnEditorActionListener(null)
                }
            }
        }
        scenario("sideways caret steps cross line ends both ways") {
            field(1)
            ui {
                c.literal("ab\ncd")
                editor.view.setSelection(2)
                c.moveCursor(1, 0)
                check(editor.view.selectionStart == 3) { "right from the line end reached ${editor.view.selectionStart}" }
                c.moveCursor(1, 0)
                check(editor.view.selectionStart == 4)
                c.moveCursor(-2, 0)
                check(editor.view.selectionStart == 2) { "left back reached ${editor.view.selectionStart}" }
            }
        }
        scenario("URL adaptation and restore") {
            field(0, type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
            ui { check(c.state.english && qwertyPlane(c).any { it.spec.label == "/" }) }
            field(0)
            ui { check(!c.state.english) }
        }
        scenario("tablet plans and Tab") {
            for (layout in listOf(0, 3)) {
                field(0, layout)
                ui {
                    for (full in listOf(false, true)) {
                        val keys = tabletPlane(c, full)
                        check(keys.all { it.x >= 0 && it.w > 0 && it.x + it.w <= 440 && it.y + it.h <= 224 })
                        check(keys.any { it.spec.icon == KeyIcon.Backspace })
                        check(keys.any { it.spec.label == "⇥" } == full)
                        if (full) keys.first { it.spec.label == "⇥" }.spec.onTap()
                        c.open(Panel.Numbers)
                        repeat(2) {
                            val numbers = tabletPlane(c, full)
                            check(numbers.any { it.spec.label == "符号" })
                            check(numbers.any { it.spec.label == "ABC" })
                            c.toggleNumberSymbols()
                        }
                        c.close()
                    }
                    check(text == "\t")
                }
            }
        }
        scenario("nine-key punctuation in all four directions and centre") {
            field(0, 1)
            ui {
                val key = nineKeyPlane(c).first().spec
                val marks = listOf("，", "。", "？", "！", "…")
                check(key.flicks == marks && !key.flickHints)
                marks.indices.forEach { key.onFlick!!(it) }
                check(text == marks.joinToString(""))
            }
            input("64")
            waitFor { c.composing && !c.state.stale }
            ui {
                val key = nineKeyPlane(c).first().spec
                check(key.label == "分词")
                key.onFlick!!(0)
                check(c.composing && !text.endsWith("，"))
            }
        }
        scenario("full pinyin syllable column and repeated picks") {
            field(0)
            input("xianren")
            val expected = listOf("xian", "xia", "xi")
            waitFor { !c.state.stale && c.state.syllables.take(3) == expected }
            ui { c.open(Panel.Candidates) }
            waitFor { !c.state.stale }
            ui { c.chooseSyllable("xi") }
            waitFor { !c.state.stale && c.state.syllable == "xi" && c.expanded.any { it.text == "西" } }
            ui {
                check(c.panel == Panel.Candidates && c.state.syllables.take(3) == expected)
                check(c.expanded.none { it.text == "先" })
                c.chooseSyllable("xia")
            }
            waitFor { !c.state.stale && c.state.syllable == "xia" && c.expanded.any { it.text == "下" } }
            ui { c.close(); c.backspace() }
            waitFor { !c.state.stale && c.composing }
        }
        scenario("pinyin correction zi to zhi and no column in shuangpin") {
            field(0)
            input("zifu")
            waitFor { !c.state.stale && "zhi" in c.state.correctedSyllables }
            ui { c.open(Panel.Candidates) }
            waitFor { !c.state.stale }
            ui { c.chooseSyllable("zhi") }
            waitFor { !c.state.stale && c.state.syllable == "zhi" && c.expanded.any { it.text == "支付" } }
            ui { c.close() }
            field(0, 2)
            input("ni")
            waitFor { !c.state.stale && c.composing }
            ui { check(c.state.syllables.isEmpty()) }
        }
        scenario("overlapping letter order and preview restoration") {
            ui {
                val overlay = KeyOverlay()
                val ids = (1L..3L).map { androidx.compose.ui.input.pointer.PointerId(it) }
                overlay.letters['g'] = LetterSlot(androidx.compose.ui.geometry.Rect.Zero, KeySpec(label = "G", preview = true) {})
                overlay.pressLetter(ids[0], 'g')
                overlay.pressLetter(ids[1], 'k')
                overlay.pressLetter(ids[2], 'g')
                check(overlay.heldLetters == "gkg")
                overlay.releaseLetter(ids[1])
                check(overlay.heldLetters == "gg" && overlay.text == "G")
                overlay.releaseLetter(ids[2])
                overlay.releaseLetter(ids[0])
                check(overlay.heldLetters.isEmpty())
            }
        }
        scenario("phone dial keys and restoration") {
            field(0, type = InputType.TYPE_CLASS_PHONE)
            ui {
                check(c.panel == Panel.Numbers && c.editorField.phone)
                val plane = numberPlane(c)
                for (symbol in listOf("+", "1", "*", "#")) plane.single { it.spec.label == symbol }.spec.onTap()
                check(text == "+1*#")
            }
            field(0)
            ui { check(!c.editorField.phone && c.panel == Panel.Keyboard) }
        }
        scenario("numeric field") {
            field(1, type = InputType.TYPE_CLASS_NUMBER)
            ui { check(c.panel == Panel.Numbers) }
        }
        scenario("private editor") {
            field(0, type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            ui {
                val recents = c.prefs.emojiRecents
                c.type("abc")
                c.insertEmoji("🍀")
                check(text == "abc🍀" && c.state.candidates.isEmpty() && recents == c.prefs.emojiRecents)
            }
        }
        scenario("clipboard pin, deduplicate, expiration") {
            ui {
                val db = c.clipboard
                db.clearAll()
                db.add("pinned")
                db.add("pinned")
                check(db.setPinned(db.entries().single().id, true))
                db.add("expired")
                db.writableDatabase.execSQL("UPDATE entries SET time=0")
                check(db.entries().single().text == "pinned")
                db.clearAll()
            }
        }
        scenario("settings round trip and bad input") {
            ui {
                val settings = c.prefs.exportBackupJson()
                c.prefs.appLanguage = "ko"
                check(!c.prefs.importBackupJson(JSONObject(settings).put("layout", 99).toString()))
                check(c.prefs.appLanguage == "ko")
                check(c.prefs.importBackupJson(settings) && c.prefs.appLanguage == "system")
            }
        }
        scenario("iOS backup with learning sections over 8 MB imports settings") {
            ui {
                val settings = c.prefs.exportBackupJson()
                // iOS adds these base64 sections; Android keeps its own learning and ignores them.
                val padded = JSONObject(settings).put("chineseLearnedWords", "A".repeat(9 shl 20))
                    .put("candidatePreferences", "e30=").put("koreanLearning", "e30=")
                c.prefs.appLanguage = "ko"
                check(c.prefs.importBackupJson(padded.toString()) && c.prefs.appLanguage == "system")
            }
        }
    }

    private fun personal(op: String) =
        JSONObject(NativeEngine.call("personalization", 0, JSONObject().put("op", op).toString()))

    // How many abbreviated rounds after some text looked for an interest. A slow
    // device can miss the model's window, so try a few times.
    private fun interestRounds(): Int {
        fun triggered() = personal("stats").getJSONObject("counts").optInt("semanticTriggered")
        val before = triggered()
        repeat(8) {
            field(0)
            input("xuexi")
            choose("学习")
            input("yy")
            waitFor { c.composing && !c.state.stale }
            Thread.sleep(400)
            field(0)
            Thread.sleep(300)
            if (triggered() > before) return triggered() - before
        }
        return 0
    }

    private fun learnInterests() {
        for ((letters, word) in listOf("yinyue" to "音乐", "dianying" to "电影", "zuqiu" to "足球", "lanqiu" to "篮球",
            "lvyou" to "旅游", "biancheng" to "编程", "kafei" to "咖啡", "youxi" to "游戏", "lishi" to "历史")) {
            field(0)
            input(letters)
            choose(word)
        }
        field(0)
    }

    private fun learnedWords(lang: String) = learning("list", lang).getJSONArray("entries").toString()

    // Run -e restart 1, 2, 3 and 4 in turn; every run is a new process.
    private fun checkRestart(step: Int) {
        ui { c.start() }
        waitFor(90000) { c.ready }
        when (step) {
            1 -> {
                learning("clear", "all")
                check(personal("clearInterest").getBoolean("ok"))
                ui {
                    c.prefs.personalSpelling = true
                    c.prefs.personalInterests = true
                    c.prefs.noteLearningCleared()
                }
                learnInterests()
                field(1)
                input("nihon")
                choose("日本")
                field(1)
                waitFor(10000) { learnedWords("ja").contains("日本") }
                // Queued for azooKey, which next runs after the restart.
                val entries = learning("list", "ja").getJSONArray("entries")
                for (i in 0 until entries.length()) entries.getJSONObject(i).let {
                    learning("forget", "ja") { put("text", it.getString("text")).put("reading", it.getString("reading")) }
                }
                Thread.sleep(500)
            }
            2 -> {
                check(interestRounds() > 0) { "the interest was lost with the process" }
                check(!learnedWords("ja").contains("日本"))
                field(1)
                input("nihon")
                waitFor { !c.state.stale && c.state.candidates.isNotEmpty() }
                field(0)
                Thread.sleep(500)
                check(learnedWords("zh").contains("学习"))
                learning("clear", "zh")
                Thread.sleep(500)
            }
            3 -> {
                check(learnedWords("zh") == "[]") { "the clear was lost with the process" }
                field(0)
                input("yinyue")
                choose("音乐")
                field(0)
                waitFor(10000) { learnedWords("zh").contains("音乐") }
                check(!learnedWords("zh").contains("学习"))
            }
            else -> {
                field(0)
                input("n")
                waitFor { !c.state.stale && c.state.candidates.isNotEmpty() }
                field(0)
                Thread.sleep(500)
                check(learnedWords("zh").contains("音乐")) { "the clear ran again" }
                ui { c.prefs.personalSpelling = false; c.prefs.personalInterests = false }
            }
        }
        output.appendLine("PASS restart $step")
    }

    private fun learning(op: String, lang: String, configure: JSONObject.() -> Unit = {}): JSONObject {
        val request = JSONObject().put("lang", lang).put("op", op).apply(configure)
        return JSONObject(NativeEngine.call("learned", 0, request.toString())).also { check(!it.has("error")) }
    }

    private fun checkFeatures() {
        scenario("English shift, caps lock, double space") {
            ui { c.prefs.englishDoubleSpacePeriod = true }
            field(1)
            ui {
                c.toggleEnglish()
                c.shift()
                c.letter("a")
                check(text == "A" && !c.shifted)
                c.shift(); c.shift()
                check(c.capsLocked)
                c.letter("b"); c.letter("c")
                c.space(); c.space()
                check(text == "ABC. ")
            }
        }
        scenario("English word and emoji resources") {
            ui {
                val result = JSONObject(NativeEngine.call("englishWord", 0, "hel"))
                check(result.getJSONArray("completions").length() > 0)
                check(JSONObject(NativeEngine.call("englishWord", 0, "cat")).getJSONArray("emoji").length() > 0)
            }
        }
        scenario("swipe overrides, address shortcuts and mandatory row") {
            ui {
                c.prefs.bottomRow = listOf("language", "symbol:※", "space")
                c.prefs.customSwipeSymbols = mapOf("x" to "", "z" to "@")
            }
            field(0)
            ui {
                check("x" !in c.swipes && c.swipes["z"] == "@")
                val keys = qwertyPlane(c)
                check(keys.none { it.spec.icon == KeyIcon.Emoji })
                keys.first { it.spec.label == "※" }.spec.onTap()
                check(text == "※")
            }
            field(0, type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
            ui {
                val keys = qwertyPlane(c)
                keys.first { it.spec.label == "@" }.spec.onTap()
                keys.first { it.spec.label == "." }.spec.onSwipeUp?.invoke()
                check(text == "@-")
                c.prefs.bottomRow = listOf("emoji", "punctuation", "space", "language")
                c.prefs.customSwipeSymbols = emptyMap()
            }
        }
        scenario("script preference groups") {
            field(0)
            ui { if (!c.state.traditional) c.togglePrimaryVariant() }
            field(0, 3)
            ui { if (c.state.traditional) c.togglePrimaryVariant() }
            field(0)
            ui { check(c.state.traditional); c.togglePrimaryVariant() }
            field(0, 3)
            ui { check(!c.state.traditional); c.togglePrimaryVariant() }
        }
        scenario("expanded candidate selection") {
            field(0)
            input("nihao")
            waitFor { !c.state.stale && c.state.candidates.any { it.text == "你好" } }
            ui { c.open(Panel.Candidates) }
            waitFor { c.expanded.any { it.text == "你好" } }
            ui { c.selectExpanded(c.expanded.first { it.text == "你好" }.index) }
            waitFor { text == "你好" && !c.composing && c.panel == Panel.Keyboard }
        }
        scenario("calculator and date/time") {
            ui {
                val sum = JSONObject(NativeEngine.call("calculation", 0, "12+3*4"))
                check(sum.getString("result") == "24" && sum.getString("equation") == "12+3*4=24")
            }
            field(0)
            input("rq")
            waitFor { c.state.candidates.any { it.text.contains("年") } }
            field(0)
            input("sj")
            waitFor { c.state.candidates.any { it.text.contains(":") } }
        }
        scenario("Japanese number selection") {
            ui { c.prefs.japaneseNumberForms = true }
            field(1)
            ui {
                c.open(Panel.Numbers)
                listOf("1", "2", "3").forEach(c::numberKey)
                check("百二十三" in c.state.numberForms)
                c.chooseNumberForm("百二十三")
                check(text == "百二十三")
            }
        }
        scenario("custom Japanese marks, prolonged key") {
            ui { c.prefs.japanesePunctuation = "，．" }
            field(1)
            ui {
                check(qwertyPlane(c).any { it.spec.label == "ー" })
                qwertyPlane(c).first { it.spec.label == "，" }.spec.onSwipeUp?.invoke()
                check(text == "．")
                c.prefs.japanesePunctuation = "、。"
            }
        }
        scenario("Korean shift and Cheonjiin") {
            field(2)
            ui {
                c.shift(); c.letter("r"); c.letter("k")
                check(text == "까")
            }
            field(2)
            ui {
                c.setKoreanTenKey(true)
                c.cheonjiin("ㄱ"); c.cheonjiin("ㅣ"); c.cheonjiin("ㆍ")
                check(text == "가")
                c.setKoreanTenKey(false)
            }
        }
        scenario("symbols, tones and recent emoji") {
            field(1)
            ui {
                c.open(Panel.Emoji)
                val catalogs = checkNotNull(c.catalogs)
                check(catalogs.symbols.isNotEmpty() && catalogs.kaomoji.isNotEmpty() && catalogs.emoji.size >= 8)
                // The tones come in no fixed order; recents leave out what the font cannot draw.
                val variants = catalogs.tones.entries.first {
                    it.value.size > 1 && com.voltline.vime.engine.GlyphSupport.canDisplayCluster(it.value.last())
                }
                c.prefs.chooseEmojiTone(variants.key, variants.value.last())
                c.insertEmoji(variants.value.last())
                c.open(Panel.EmojiSearch)
                check(c.emojiResults.first() == variants.value.last())
                c.emojiType("cat")
                check(c.emojiResults.isNotEmpty())
                c.open(Panel.EmojiSearch)
                c.emojiType("neko")
                check(c.emojiResults.any { it == "🐱" || it == "🐈" })
            }
        }
        scenario("glide and immediate word deletion") {
            field(1)
            ui {
                c.prefs.glideTyping = true
                c.toggleEnglish()
                val overlay = KeyOverlay()
                val density = editor.resources.displayMetrics.density
                for (p in qwertyPlane(c)) p.spec.letter?.let { letter ->
                    val rect = androidx.compose.ui.geometry.Rect(p.x * density, p.y * density,
                        (p.x + p.w) * density, (p.y + p.h) * density)
                    overlay.letters[letter] = LetterSlot(rect, p.spec)
                }
                val points = "hello".map { overlay.letters.getValue(it).rect.center }
                c.finishGlide(overlay, points)
                check(text.trim().lowercase() == "hello")
                c.backspace()
                check(text.isEmpty())
            }
        }
        scenario("candidate actions and single character selection") {
            field(0)
            input("nihao")
            waitFor { !c.state.stale && c.state.candidates.any { it.text == "你好" } }
            ui {
                val index = c.state.candidates.first { it.text == "你好" }.index
                c.promptForget(index, false, androidx.compose.ui.geometry.Rect.Zero)
                check(c.forgetPrompt?.characters == listOf("你", "好"))
                c.chooseCandidateCharacter(1)
            }
            waitFor { text == "好" }
        }
        scenario("Korean English suggestions enabled and disabled") {
            field(2)
            ui { c.prefs.koreanEnglish = true; c.setKoreanTenKey(false) }
            ui { "hello".forEach { c.letter(it.toString()) } }
            waitFor { c.state.candidates.any { it.text == "hello" } }
            ui { c.prefs.koreanEnglish = false }
            field(2)
            ui { "hello".forEach { c.letter(it.toString()) } }
            Thread.sleep(250)
            ui { check(c.state.candidates.none { it.text == "hello" }); c.prefs.koreanEnglish = true }
        }
        scenario("keyboard language fallback preserves choice") {
            field(1)
            ui {
                c.finishInput()
                c.prefs.japaneseInputEnabled = false
                c.startInput(false)
                check(c.language != InputLanguage.Japanese && c.prefs.language == 1)
                c.finishInput()
                c.prefs.japaneseInputEnabled = true
                c.startInput(false)
                check(c.language == InputLanguage.Japanese)
            }
        }
        scenario("caret and word commands") {
            field(1)
            ui {
                c.literal("first\nsecond word")
                c.editStep(EditStep.WordLeft)
                check(editor.view.selectionStart == 13)
                c.editStep(EditStep.LineStart)
                check(editor.view.selectionStart == 6)
                c.editStep(EditStep.LineEnd)
                check(editor.view.selectionStart == 17)
                c.moveCursor(-1, 0)
                check(editor.view.selectionStart == 16)
            }
        }
        scenario("Japanese live conversion, and backspace leaves a conversion alone") {
            ui { c.prefs.liveConversion = true }
            field(1)
            input("nihon")
            // Both 日本 and 2本 can lead にほん. Live conversion must display
            // the current lead. Backspace after choosing 日本 only deletes.
            waitFor { c.composing && !c.state.stale && text != "にほん" &&
                text == c.state.candidates.firstOrNull()?.text && c.state.candidates.any { it.text == "日本" } }
            choose("日本")
            ui { c.backspace() }
            waitFor { text == "日" }
            ui { check(!c.composing); c.prefs.liveConversion = false }
        }
        scenario("one font for keys and candidates, and an earlier pair") {
            ui {
                c.prefs.customFontFile = "system:serif"
                c.prefs.candidateFontFile = "system:mono"
                c.prefs.reload()
                check(CustomFontStore.loadFontFamily(targetContext, c.prefs.customFontFile) == androidx.compose.ui.text.font.FontFamily.Serif)
                check(CustomFontStore.loadFontFamily(targetContext, c.prefs.candidateFontFile) == androidx.compose.ui.text.font.FontFamily.Monospace)
                check(c.prefs.font == "system:serif")
                c.prefs.customFontFile = ""
                check(c.prefs.font == "system:mono")
                c.prefs.font = ""
                check(c.prefs.customFontFile.isEmpty() && c.prefs.candidateFontFile.isEmpty())
            }
        }
        scenario("options that are gone keep their fixed values") {
            val store = targetContext.getSharedPreferences("keyboard", android.content.Context.MODE_PRIVATE)
            val old = mapOf("vime.undoConversionOnBackspace" to true, "vime.correctionSpellingHints" to true,
                "vime.japaneseFullWidthSymbols" to false, "vime.chinesePunctuation" to false)
            ui {
                store.edit().apply { old.forEach { (key, value) -> putBoolean(key, value) } }.commit()
                try {
                    c.prefs.reload()
                    val flags = JSONObject(c.prefs.engineJSON()).getJSONObject("bool")
                    for ((key, value) in old) check(flags.getBoolean(key) == !value) { key }
                } finally {
                    store.edit().apply { old.keys.forEach { remove(it) } }.commit()
                }
            }
        }
        scenario("smart ranking and personalization are one switch each") {
            ui {
                val layout = c.prefs.layout
                c.prefs.japaneseRanking = false
                check(c.prefs.smartRanking)
                c.prefs.layout = 4 // 仓颉 has no model.
                check(!c.prefs.smartRanking)
                c.prefs.layout = layout
                c.prefs.smartRanking = false
                check(!c.prefs.japaneseRanking && !c.prefs.chineseLanguageModel)
                c.prefs.smartRanking = true
                check(c.prefs.japaneseRanking && c.prefs.chineseLanguageModel)
                c.prefs.personalCorrections = true
                check(c.prefs.personalization)
                c.prefs.personalization = false
                check(!c.prefs.personalSpelling && !c.prefs.personalCorrections && !c.prefs.personalInterests)
            }
        }
        scenario("resource release and reopen") {
            ui { c.trimMemory() }
            field(1)
            input("nihon")
            choose("日本")
        }
    }

    private fun importWords(text: String) =
        learning("import", "zh") { put("data", Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)) }

    private fun waitingWords() = targetContext.filesDir.walkTopDown().first { it.name == "RimePending" }.list()

    // Rime takes in what the app left when the keyboard opens, unless a key is already waiting.
    private fun openAndMerge() {
        field(0)
        waitFor(20000) { waitingWords().isNullOrEmpty() }
    }

    private fun checkStores() {
        field(0)
        scenario("learned data import, list, export, forget") {
            val payload = "你好\tni hao\t123\n".toByteArray()
            val reply = learning("import", "zh") { put("data", Base64.encodeToString(payload, Base64.NO_WRAP)) }
            check(reply.getInt("added") == 1)
            check(learning("list", "zh").getJSONArray("entries").toString().contains("你好"))
            val bytes = Base64.decode(learning("export", "zh").getString("data"), Base64.DEFAULT)
            check(bytes.decodeToString().contains("你好"))
            learning("forget", "zh") { put("text", "你好"); put("reading", "ni hao") }
            check(!learning("list", "zh").getJSONArray("entries").toString().contains("你好"))
        }
        scenario("imported words turn learned once chosen, and each kind clears alone") {
            fun words() = learning("list", "zh").getJSONArray("entries").let { all ->
                (0 until all.length()).associate { all.getJSONObject(it).run { getString("text") to getBoolean("learned") } }
            }
            field(0)
            // Neither is in the dictionary, so only the import offers them.
            check(importWords("晴窗雾\tqing chuang wu\t1\n霁月岚\tji yue lan\t1\n").run { getInt("added") == 2 && getString("name").isEmpty() })
            check(words().let { it["晴窗雾"] == false && it["霁月岚"] == false }) { words().toString() }
            val before = learning("summary", "all")
            openAndMerge()
            input("qingchuangwu")
            choose("晴窗雾")
            field(0)
            waitFor(10000) { words()["晴窗雾"] == true }
            val after = learning("summary", "all")
            check(after.getInt("imported") == before.getInt("imported") - 1 && after.getInt("learned") > before.getInt("learned"))
            // The learned one goes and the unchosen import stays, before and after the keyboard acts.
            learning("clearLearned", "zh")
            check(words() == mapOf("霁月岚" to false)) { words().toString() }
            openAndMerge()
            input("jiyuelan")
            waitFor { !c.state.stale && c.state.candidates.any { it.text == "霁月岚" } }
            field(0)
            check(words().let { it["霁月岚"] == false && "晴窗雾" !in it }) { words().toString() }
            learning("clearImported", "zh")
            check("霁月岚" !in words())
        }
        scenario("words left for the keyboard are merged after a key stopped it") {
            // Several files' worth, so the first keys come before the end.
            val common = "的一是不了人我在有他这中大来上国个到说们"
            val filler = buildString { for (a in common) for (b in common) for (d in common) append("$a$b$d\tni hao ma\t1\n") }
            fun shown() = !c.state.stale && c.state.candidates.any { it.text == "霁月岚" }
            fun typeAtOnce() {
                field(0)
                input("jiyuelan")
                waitFor { !c.state.stale && c.state.candidates.isNotEmpty() }
                check(!waitingWords().isNullOrEmpty()) { "nothing was stopped" }
            }
            importWords(filler + "霁月岚\tji yue lan\t1\n")
            typeAtOnce()
            openAndMerge()
            input("jiyuelan")
            waitFor { shown() }
            field(0)
            importWords(filler)
            learning("forget", "zh") { put("text", "霁月岚"); put("reading", "ji yue lan") }
            typeAtOnce()
            openAndMerge()
            input("jiyuelan")
            waitFor { !c.state.stale && c.state.candidates.isNotEmpty() }
            check(!shown()) { "a deleted word came back" }
            learning("clearImported", "zh")
            openAndMerge()
        }
        for (lang in listOf("zh", "ja")) scenario("$lang dictionary save and read") {
            val item = JSONObject().put("id", UUID.randomUUID().toString().uppercase())
            if (lang == "zh") item.put("pinyin", "ni hao").put("text", "你好")
            else item.put("reading", "にほん").put("surface", "日本").put("kind", "word")
            val data = JSONObject().put("version", 1).put("entries", JSONArray().put(item))
            ui {
                val request = JSONObject().put("lang", lang).put("op", "save").put("archive", data.toString())
                check(JSONObject(NativeEngine.call("dictionary", 0, request.toString())).getBoolean("ok"))
                val list = JSONObject(NativeEngine.call("dictionary", 0, request.put("op", "list").toString()))
                check(list.getJSONArray("entries").getJSONObject(0).getString("id") == item.getString("id"))
            }
        }
        scenario("settings reflects both user dictionaries") {
            check(learning("summary", "all").getInt("dictionary") == 2)
        }
        scenario("portable archive, invalid dictionary and clipboard opt-in") {
            ui {
                c.prefs.bottomRow = listOf("space", "language", "symbol:🙂")
                c.prefs.customSwipeSymbols = mapOf("q" to "", "z" to "※")
                c.prefs.clipboardHistory = true
                check(!c.prefs.roundedKeyboardTop)
                c.prefs.roundedKeyboardTop = true
                check(KeyboardPrefs(targetContext).roundedKeyboardTop)
                c.prefs.appLanguage = "ko"
                c.prefs.toolbarItems = listOf("dismiss", "emoji", "edit")
                c.prefs.personalCorrections = true
                c.prefs.brandGearBadge = true
            }
            val archive = PortableSettings.export(c.prefs)
            // The shared iOS decoder keeps both toolbar keys (KeyboardPreferences.backupKeys).
            val shared = JSONObject(NativeEngine.call("settingsArchive", 1, archive)).getJSONObject("settings")
            check(shared.getJSONArray("vime.toolbarItems").toString() == """["emoji","edit","dismiss"]""")
            check(shared.getBoolean("vime.brandGearBadge"))
            check(shared.getBoolean("vime.personalization.corrections") && !shared.optBoolean("vime.personalization.spelling"))
            val parsed = JSONObject(archive)
            check(parsed.has("japaneseDictionary") && parsed.has("chineseDictionary"))
            val plist = Base64.decode(parsed.getString("settings"), Base64.DEFAULT)
            check(plist.decodeToString().startsWith("bplist"))
            ui {
                c.prefs.resetToDefaults()
                check(!c.prefs.roundedKeyboardTop && !c.prefs.personalCorrections)
                check(!c.prefs.importBackupJson(parsed.put("chineseDictionary", "e30=").toString()))
                check(c.prefs.appLanguage == "system")
                check(c.prefs.importBackupJson(archive))
                check(c.prefs.appLanguage == "ko" && !c.prefs.clipboardHistory)
                check(c.prefs.roundedKeyboardTop)
                c.prefs.roundedKeyboardTop = false
                check(c.prefs.personalCorrections && !c.prefs.personalSpelling && !c.prefs.personalInterests)
                c.prefs.personalCorrections = false
                check(c.prefs.bottomRow.last() == "symbol:🙂")
                check(c.prefs.customSwipeSymbols == mapOf("q" to "", "z" to "※"))
                check(c.prefs.toolbarItems == listOf("emoji", "edit", "dismiss") && c.prefs.brandGearBadge)
                // Defaults travel as reset keys, so importing them clears a customized toolbar.
                c.prefs.toolbarItems = ToolbarItems.defaults
                c.prefs.brandGearBadge = false
            }
            val plain = PortableSettings.export(c.prefs)
            ui {
                c.prefs.toolbarItems = listOf("clipboard")
                c.prefs.brandGearBadge = true
                check(c.prefs.importBackupJson(plain))
                check(c.prefs.toolbarItems == ToolbarItems.defaults && !c.prefs.brandGearBadge)
            }
        }
        scenario("portable skin with background and per-key image") {
            val doc = JSONObject(PortableSkin.export(targetContext, CustomSkin.defaultTemplate()).decodeToString())
            val bitmap = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
            val buffer = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, buffer)
            doc.getJSONObject("images").put("a", Base64.encodeToString(buffer.toByteArray(), Base64.NO_WRAP))
            doc.put("backgroundImage", "a").getJSONObject("keyImages").put("letter.a", "a")
            val skin = PortableSkin.install(targetContext, doc.toString().toByteArray())
            try {
                val art = checkNotNull(PortableSkin.art(targetContext, skin.id))
                check(art.background?.width == 16 && art.images.getValue("letter.a").height == 16)
                val exported = JSONObject(PortableSkin.export(targetContext, skin).decodeToString())
                check(exported.getJSONObject("keyImages").getString("letter.a") == "a")
                val draft = PortableSkin.draft(targetContext, skin)
                val modified = draft.copy(author = "テスト", art = draft.art.copy(radius = 21.5f, shadow = .42f,
                    keyOpacity = .8f, caption = "corner", returnIcon = true, spaceCaption = false))
                val saved = PortableSkin.save(targetContext, modified)
                val reopened = PortableSkin.draft(targetContext, saved)
                check(reopened.author == "テスト" && reopened.art.radius == 21.5f && reopened.art.image("letter.a") != null)
                check(reopened.art.caption == "corner" && !reopened.art.spaceCaption && reopened.art.returnIcon)
                val removed = PortableSkin.replaceImage(targetContext, reopened, "letter.a", null)
                check(removed.art.images.isEmpty() && removed.art.background != null)
                val plain = PortableSkin.replaceImage(targetContext, removed, "background", null)
                check(plain.document.getJSONObject("images").length() == 0)
                doc.put("backgroundImage", "missing")
                check(runCatching { PortableSkin.install(targetContext, doc.toString().toByteArray()) }.isFailure)
            } finally {
                CustomSkinStore.delete(targetContext, skin.id)
                PortableSkin.remove(targetContext, skin.id)
            }
        }
        scenario("a damaged or unreadable skin list is never written over") {
            val list = java.io.File(targetContext.filesDir, "custom_skins.json")
            val aside = java.io.File(targetContext.filesDir, "custom_skins.json.damaged")
            val before = CustomSkinStore.load(targetContext)
            try {
                val first = CustomSkin.defaultTemplate().copy(id = "parity-1", name = "One")
                val second = first.copy(id = "parity-2", name = "Two")
                CustomSkinStore.save(targetContext, listOf(first))
                check(CustomSkinStore.upsert(targetContext, second) == listOf(first, second))
                check(CustomSkinStore.load(targetContext) == listOf(first, second))
                // Cut off, as when the app is killed while writing.
                val cut = list.readText().dropLast(40)
                list.writeText(cut)
                check(CustomSkinStore.load(targetContext).isEmpty() && aside.readText() == cut)
                check(CustomSkinStore.upsert(targetContext, second) == listOf(second) && aside.readText() == cut)
                val kept = list.readText()
                check(list.setReadable(false))
                check(CustomSkinStore.load(targetContext).isEmpty())
                check(runCatching { CustomSkinStore.upsert(targetContext, first) }.isFailure)
                check(list.setReadable(true) && list.readText() == kept)
            } finally {
                list.setReadable(true)
                aside.delete()
                CustomSkinStore.save(targetContext, before)
            }
        }
        // On this thread, not the main one, as the 个性化 page calls it.
        scenario("personalization totals, exposure and clearing interests") {
            fun counts() = personal("stats").getJSONObject("counts")
            // Swift writes the keys in any order.
            fun totals() = counts().let { all -> all.keys().asSequence().associateWith { all.getInt(it) } }
            // Not 你好: the dictionary scenarios save it, and a saved phrase is not counted.
            fun type(options: Int = 0, settle: () -> Unit = { input("n"); waitFor { c.composing } }) {
                field(0, options = options)
                input("xuexi")
                waitFor { !c.state.stale && c.state.candidates.any { it.text == "学习" } }
                ui { c.select(c.state.candidates.first { it.text == "学习" }.index, c.state.candidates.take(5).map { it.index }) }
                waitFor { text == "学习" && !c.composing }
                // The next key, another field or closing the keyboard settles the entry.
                settle()
                field(0)
            }
            check(personal("nothing").has("error"))
            ui { check(!c.prefs.personalSpelling && !c.prefs.personalCorrections && !c.prefs.personalInterests) }
            try {
                val start = counts()
                val off = totals()
                type()
                Thread.sleep(500)
                check(totals() == off) { "counted while off" }
                ui { c.prefs.personalSpelling = true; c.prefs.personalCorrections = true; c.prefs.personalInterests = true }
                type()
                waitFor { counts().optInt("kept") == start.optInt("kept") + 1 }
                counts().let { check(it.optInt("taps") == start.optInt("taps") + 1 && it.optInt("full") == start.optInt("full") + 1) { it.toString() } }
                fun kept() = counts().optInt("kept") - start.optInt("kept")
                type { field(0) }
                waitFor { kept() == 2 }
                type { ui { c.finishInput() }; waitFor { kept() == 3 } }
                type { field(0, options = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) }
                waitFor { kept() == 4 }
                val on = totals()
                type(options = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
                Thread.sleep(500)
                check(totals() == on) { "counted in a private field" }
                fun words() = learning("list", "zh").getJSONArray("entries").let { all -> (0 until all.length()).map { all.getJSONObject(it).run { keys().asSequence().associateWith { key -> get(key).toString() } } }.toSet() }
                val learned = words()
                check(personal("clearInterest").getBoolean("ok"))
                check(words() == learned && totals() == on)
            } finally {
                ui { c.prefs.personalSpelling = false; c.prefs.personalCorrections = false; c.prefs.personalInterests = false }
                field(0)
            }
        }
        scenario("interests form, clear and form again without a restart") {
            try {
                check(personal("clearInterest").getBoolean("ok"))
                // The memory pressure scenario pauses the model for a while; ask for it back.
                ui { c.prefs.personalInterests = true; c.prefs.noteLearningCleared(); c.prefs.requestModelRetry() }
                field(0)
                Thread.sleep(3000)
                check(interestRounds() == 0) { "nominated with no evidence" }
                learnInterests()
                check(interestRounds() > 0) { "no interest after nine words" }
                check(personal("clearInterest").getBoolean("ok"))
                ui { c.prefs.noteLearningCleared() }
                check(interestRounds() == 0) { "kept the cleared interest" }
                learnInterests()
                check(interestRounds() > 0) { "learned nothing after the clear" }
                // 词库 has the only clear in the app now, and interests go with the learned words.
                learning("clearLearned", "zh")
                ui { c.prefs.noteLearningCleared() }
                check(interestRounds() == 0) { "kept the interest after clearing learned words" }
            } finally {
                ui { c.prefs.personalInterests = false }
                field(0)
            }
        }
        scenario("learning reset") {
            learning("clear", "all")
            for (lang in listOf("zh", "ja", "ko")) check(learning("list", lang).getJSONArray("entries").length() == 0)
        }
        for ((code, lang) in listOf(0 to "zh", 1 to "ja")) scenario("private $lang selection does not persist") {
            field(code, options = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
            input(if (code == 0) "nihao" else "nihon")
            choose(if (code == 0) "你好" else "日本")
            field(code)
            Thread.sleep(750)
            check(learning("list", lang).getJSONArray("entries").length() == 0)
        }
        scenario("no personalized learning across editors") {
            field(2, options = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
            ui { "gksrmf".forEach { c.letter(it.toString()) }; c.space(); check(text.trim() == "한글") }
            field(0)
            Thread.sleep(500)
            check(learning("list", "ko").getJSONArray("entries").length() == 0)
        }
    }
}
