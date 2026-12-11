package com.voltline.vime.engine

import android.content.Context
import org.json.JSONObject
import java.io.File

enum class InputLanguage(val code: Int) { Chinese(0), Japanese(1) }
enum class KeyboardLayout(val code: Int) { Qwerty(0), NineKey(1) }

/** What the engine composes after a key: text still being typed, its
 *  candidates, and text to insert into the field now. */
data class EngineState(val composing: String, val candidates: List<String>, val commit: String) {
    companion object {
        val empty = EngineState("", emptyList(), "")

        fun parse(json: String): EngineState {
            val obj = JSONObject(json)
            val list = obj.optJSONArray("candidates")
            val candidates = if (list == null) emptyList() else List(list.length()) { list.getString(it) }
            return EngineState(obj.optString("composing"), candidates, obj.optString("commit"))
        }
    }
}

/** Copies the engines' data from the APK's assets to internal storage, once
 *  per data version; native code reads plain files. */
object EngineData {
    private val parts = listOf("RimeData", "AzooKeyDictionary")

    fun install(context: Context): File {
        val dir = File(context.filesDir, "engine")
        val version = context.assets.open("engine/VERSION").bufferedReader().use { it.readText().trim() }
        val marker = File(dir, "VERSION")
        if (marker.exists() && marker.readText().trim() == version) return dir
        dir.mkdirs()
        for (part in parts) {
            File(dir, part).deleteRecursively()
            copy(context, "engine/$part", File(dir, part))
        }
        marker.writeText(version)
        return dir
    }

    private fun copy(context: Context, path: String, target: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(path).use { input -> target.outputStream().use { input.copyTo(it) } }
        } else {
            target.mkdirs()
            for (child in children) copy(context, "$path/$child", File(target, child))
        }
    }
}
