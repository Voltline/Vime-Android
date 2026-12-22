package com.voltline.vime.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.voltline.vime.engine.NativeEngine
import org.json.JSONArray

/** Debug builds only: runs engine calls sent from adb and logs each result
 *  under the tag VimeProbe, so engine changes can be checked before the
 *  keyboard has keys for them. Open the keyboard first, so the engine runs.
 *
 *  adb shell am broadcast -a com.voltline.vime.debug.ENGINE -p com.voltline.vime \
 *      --es calls '[["setMode",0,"2"],["type",0,"vs"],["call",0,"englishWord","dont"]]'
 *
 *  Each call is [name, number, text]: setMode (number = language, text =
 *  layout), type, backspace, space, enter, confirm, select, chooseSyllable,
 *  or call (text = the command, a fourth item its text argument). */
class EngineProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val calls = runCatching { JSONArray(intent.getStringExtra("calls") ?: "[]") }.getOrElse { JSONArray() }
        for (i in 0 until calls.length()) {
            val call = calls.getJSONArray(i)
            val name = call.getString(0)
            val number = call.optInt(1)
            val text = call.optString(2)
            val result = runCatching {
                when (name) {
                    "setMode" -> NativeEngine.setMode(number, text.toIntOrNull() ?: 0)
                    "type" -> NativeEngine.type(text)
                    "backspace" -> NativeEngine.backspace()
                    "space" -> NativeEngine.space()
                    "enter" -> NativeEngine.enter()
                    "confirm" -> NativeEngine.confirm()
                    "select" -> NativeEngine.select(number, "")
                    "chooseSyllable" -> NativeEngine.chooseSyllable(text)
                    "call" -> NativeEngine.call(text, number, call.optString(3))
                    else -> "unknown call"
                }
            }.getOrElse { "failed: $it" }
            Log.i("VimeProbe", "$name ${call.toString().take(80)} -> $result")
        }
    }
}
