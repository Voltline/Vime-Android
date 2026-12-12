package com.voltline.vime.ime

import android.os.Build
import android.os.Handler
import android.os.Looper
import com.voltline.vime.engine.NativeEngine
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Only copied, bounded selection text reaches the worker. ICU transliterators are thread-confined. */
internal object SelectionReading {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @androidx.annotation.RequiresApi(29)
    private object Chinese {
        val simplified by lazy { android.icu.text.Transliterator.getInstance("Traditional-Simplified") }
        val latin by lazy { android.icu.text.Transliterator.getInstance("Han-Latin") }
    }

    fun request(text: String, japanese: Boolean, deliver: (String) -> Unit): Future<*> = worker.submit {
        val args = JSONObject().put("text", text)
        runCatching {
            if (japanese) {
                args.put("kana", NativeEngine.call("kanaReading", 0, text))
            } else {
                val phrase = NativeEngine.call("hanReading", 0, text).split('\n', limit = 2)
                if (phrase.size == 2) {
                    args.put("simplified", phrase[0])
                    args.put("pinyin", phrase[1])
                } else if (Build.VERSION.SDK_INT >= 29) {
                    val simplified = Chinese.simplified.transliterate(text)
                    args.put("simplified", simplified)
                    args.put("pinyin", Chinese.latin.transliterate(simplified))
                }
            }
        }
        main.post { deliver(args.toString()) }
    }
}
