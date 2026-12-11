package com.voltline.vime.ime

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import kotlin.reflect.KProperty

/** The keyboard's own themes, as on iOS (系统 follows the system's light or dark). */
enum class KeyboardTheme(val title: String) { System("系统"), Sakura("樱花"), Ocean("海蓝"), Midnight("深夜") }

/** Settings the quick settings panel changes. Compose reads them as state;
 *  setting one saves it. */
class KeyboardPrefs(context: Context) {
    private val store = context.getSharedPreferences("keyboard", Context.MODE_PRIVATE)

    var theme by Pref(KeyboardTheme.entries.getOrElse(store.getInt("theme", 0)) { KeyboardTheme.System }) { putInt("theme", it.ordinal) }
    var keySound by Pref(store.getBoolean("keySound", true)) { putBoolean("keySound", it) }
    /** 0 is off; iOS's default is 60%. */
    var haptic by Pref(store.getFloat("haptic", 0.6f)) { putFloat("haptic", it) }
    var liveConversion by Pref(store.getBoolean("liveConversion", false)) { putBoolean("liveConversion", it) }
    var kanaLayout by Pref(store.getBoolean("kanaLayout", false)) { putBoolean("kanaLayout", it) }

    private inner class Pref<T>(initial: T, private val save: SharedPreferences.Editor.(T) -> Unit) {
        private val state = mutableStateOf(initial)
        operator fun getValue(owner: Any?, property: KProperty<*>): T = state.value
        operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
            state.value = value
            store.edit().apply { save(value) }.apply()
        }
    }
}
