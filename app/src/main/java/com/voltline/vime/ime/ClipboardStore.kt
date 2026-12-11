package com.voltline.vime.ime

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** One copied text. Pinned entries stay at the top and are never trimmed. */
data class ClipboardEntry(val id: Long, val text: String, val time: Long, val pinned: Boolean)

/** Clipboard history in Android's SQLite, kept on the device only. */
class ClipboardStore(context: Context) : SQLiteOpenHelper(context, "clipboard.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL UNIQUE, time INTEGER NOT NULL, pinned INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    /** Records a copy; copying the same text again moves it to the top. */
    fun add(text: String) {
        val value = text.trim().takeIf { it.isNotEmpty() && it.length <= MAX_LENGTH } ?: return
        val db = writableDatabase
        val row = ContentValues().apply { put("text", value); put("time", System.currentTimeMillis()) }
        if (db.update("entries", row, "text = ?", arrayOf(value)) == 0) db.insert("entries", null, row)
        db.execSQL("DELETE FROM entries WHERE pinned = 0 AND id NOT IN (SELECT id FROM entries WHERE pinned = 0 ORDER BY time DESC LIMIT $LIMIT)")
    }

    fun entries(): List<ClipboardEntry> = readableDatabase.rawQuery(
        "SELECT id, text, time, pinned FROM entries ORDER BY pinned DESC, time DESC", null,
    ).use { cursor ->
        buildList { while (cursor.moveToNext()) add(ClipboardEntry(cursor.getLong(0), cursor.getString(1), cursor.getLong(2), cursor.getInt(3) != 0)) }
    }

    fun setPinned(id: Long, pinned: Boolean) {
        writableDatabase.update("entries", ContentValues().apply { put("pinned", if (pinned) 1 else 0) }, "id = ?", arrayOf(id.toString()))
    }

    fun delete(id: Long) { writableDatabase.delete("entries", "id = ?", arrayOf(id.toString())) }

    /** Clears everything except pinned entries. */
    fun clear() { writableDatabase.delete("entries", "pinned = 0", null) }

    companion object {
        const val LIMIT = 100
        const val MAX_LENGTH = 5000
    }
}
