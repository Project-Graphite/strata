package com.projectgraphite.strata.core

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Database(context: Context) : SQLiteOpenHelper(context, "strata.db", null, 1), Storage {
    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE resource (path TEXT PRIMARY KEY, topics TEXT NOT NULL, body TEXT NOT NULL, etag TEXT, fetched_at INTEGER NOT NULL, stale INTEGER NOT NULL) WITHOUT ROWID")
        db.execSQL("CREATE TABLE operation (id INTEGER PRIMARY KEY AUTOINCREMENT, method TEXT NOT NULL, path TEXT NOT NULL, body TEXT, key TEXT NOT NULL, local_id TEXT, label TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE topic (name TEXT PRIMARY KEY, version INTEGER NOT NULL) WITHOUT ROWID")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun body(path: String): StoredBody? =
        rows("SELECT body, etag, fetched_at, stale FROM resource WHERE path = ?", path) { StoredBody(it.getString(0), it.getString(1), it.getLong(2), it.getInt(3) == 1) }.firstOrNull()

    override fun saveBody(path: String, topics: Set<String>, stored: StoredBody) {
        writableDatabase.insertWithOnConflict(
            "resource",
            null,
            ContentValues().apply {
                put("path", path)
                put("topics", topics.joinToString(",", ",", ","))
                put("body", stored.body)
                put("etag", stored.etag)
                put("fetched_at", stored.fetchedAt)
                put("stale", stored.stale)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun confirmBody(path: String, fetchedAt: Long) = run("UPDATE resource SET fetched_at = ?, stale = 0 WHERE path = ?", fetchedAt, path)

    override fun markStale(topic: String, itemId: String?) = transaction {
        rows("SELECT path FROM resource WHERE stale = 0 AND topics LIKE ?", "%,$topic,%") { it.getString(0) }
            .filter { concerns(it, itemId) }
            .forEach { run("UPDATE resource SET stale = 1 WHERE path = ?", it) }
    }

    override fun markAllStale() = run("UPDATE resource SET stale = 1")

    override fun forget(path: String) = run("DELETE FROM resource WHERE path = ?", path)

    override fun operations(): List<Operation> = rows("SELECT id, method, path, body, key, local_id, label, attempts FROM operation ORDER BY id") {
        Operation(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6), it.getInt(7))
    }

    override fun addOperation(method: String, path: String, body: String?, key: String, localId: String?, label: String): Long =
        writableDatabase.insertOrThrow(
            "operation",
            null,
            ContentValues().apply {
                put("method", method)
                put("path", path)
                put("body", body)
                put("key", key)
                put("local_id", localId)
                put("label", label)
            },
        )

    override fun removeOperation(id: Long) = run("DELETE FROM operation WHERE id = ?", id)

    override fun countAttempt(id: Long) = run("UPDATE operation SET attempts = attempts + 1 WHERE id = ?", id)

    override fun replaceId(localId: String, realId: String) =
        run("UPDATE operation SET path = replace(path, ?, ?), body = replace(body, ?, ?)", localId, realId, localId, realId)

    override fun topics(): Map<String, Long> = rows("SELECT name, version FROM topic") { it.getString(0) to it.getLong(1) }.toMap()

    override fun saveTopics(versions: Map<String, Long>) = transaction {
        versions.forEach { (name, version) -> run("INSERT OR REPLACE INTO topic (name, version) VALUES (?, ?)", name, version) }
    }

    override fun dropUnusedSince(moment: Long) = run("DELETE FROM resource WHERE fetched_at < ?", moment)

    override fun clear() = transaction { listOf("resource", "operation", "topic").forEach { run("DELETE FROM $it") } }

    private fun run(sql: String, vararg values: Any) = writableDatabase.execSQL(sql, values)

    private fun <T> rows(sql: String, vararg values: String, read: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, values).use { cursor -> buildList { while (cursor.moveToNext()) add(read(cursor)) } }

    private fun transaction(work: () -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            work()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
