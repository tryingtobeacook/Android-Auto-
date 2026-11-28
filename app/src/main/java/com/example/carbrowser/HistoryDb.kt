package com.example.carbrowser

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class HistoryEntry(val id: Long, val url: String, val title: String, val visitedAt: Long)

class HistoryDb(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "url TEXT NOT NULL, title TEXT, visited_at INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    /** Adds a visit. If the newest entry has the same URL, just refreshes its title/time. */
    @Synchronized
    fun add(url: String, title: String?) {
        if (!url.startsWith("http")) return
        val db = writableDatabase
        var lastId = -1L
        var lastUrl: String? = null
        db.rawQuery("SELECT id, url FROM history ORDER BY id DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) {
                lastId = c.getLong(0)
                lastUrl = c.getString(1)
            }
        }
        val values = ContentValues().apply {
            put("url", url)
            put("title", title ?: "")
            put("visited_at", System.currentTimeMillis())
        }
        if (lastUrl == url) db.update("history", values, "id = ?", arrayOf(lastId.toString()))
        else db.insert("history", null, values)
    }

    @Synchronized
    fun recent(limit: Int = 300): List<HistoryEntry> {
        val out = ArrayList<HistoryEntry>()
        readableDatabase.rawQuery(
            "SELECT id, url, title, visited_at FROM history ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(HistoryEntry(c.getLong(0), c.getString(1), c.getString(2) ?: "", c.getLong(3)))
            }
        }
        return out
    }

    @Synchronized
    fun clear() {
        writableDatabase.delete("history", null, null)
    }
}
