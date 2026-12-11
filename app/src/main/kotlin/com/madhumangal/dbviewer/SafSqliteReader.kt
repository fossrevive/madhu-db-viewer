/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package com.madhumangal.dbviewer

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File

data class TableSummary(
    val name: String,
    val rowCount: Long,
    val columns: List<String>,
    val sampleRows: List<Map<String, Any?>>,
    val redactedFields: Int,
)

data class RoomSchemaInfo(
    val identityHash: String?,
    val tableDdls: List<Pair<String, String>>,
)

data class EmbeddingColumnStat(
    val tableName: String,
    val columnName: String,
    val nonNullCount: Long,
    val totalBlobBytes: Long,
)

data class SafDbSnapshot(
    val displayName: String,
    val tables: List<TableSummary>,
    val roomSchema: RoomSchemaInfo,
    val embeddingStats: List<EmbeddingColumnStat>,
    val totalRedactedFields: Int,
)

/**
 * Read-only SAF SQLite & Room database inspector. Copies the user-selected SAF URI
 * into an app-private temp file, inspects tables/schema/embeddings with mandatory
 * Tink redaction, and deletes the temp copy deterministically.
 */
object SafSqliteReader {

    private const val MAX_SAMPLE_ROWS = 25

    fun inspectSafUri(context: Context, uri: Uri, displayName: String = "selected.db"): SafDbSnapshot {
        val tempFile = File.createTempFile("saf_inspect_", ".db", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Unable to open SAF document stream")

            return inspectDatabaseFile(tempFile, displayName)
        } finally {
            tempFile.delete()
        }
    }

    fun inspectDatabaseFile(dbFile: File, displayName: String = dbFile.name): SafDbSnapshot {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return db.use {
            val tableNames = readTableNames(it)
            val summaries = tableNames.map { table -> readTableSummary(it, table) }
            val schema = readRoomSchema(it)
            val embeddings = readEmbeddingStats(it, summaries)
            SafDbSnapshot(
                displayName = displayName,
                tables = summaries,
                roomSchema = schema,
                embeddingStats = embeddings,
                totalRedactedFields = summaries.sumOf { s -> s.redactedFields },
            )
        }
    }

    private fun readTableNames(db: SQLiteDatabase): List<String> {
        val names = mutableListOf<String>()
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                names.add(cursor.getString(0))
            }
        }
        return names
    }

    private fun readTableSummary(db: SQLiteDatabase, tableName: String): TableSummary {
        val quoted = quoteIdent(tableName)
        val count = db.rawQuery("SELECT COUNT(*) FROM $quoted", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
        val columns = mutableListOf<String>()
        db.rawQuery("PRAGMA table_info($quoted)", null).use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext() && nameIdx >= 0) {
                columns.add(c.getString(nameIdx))
            }
        }
        val rawRows = mutableListOf<Map<String, Any?>>()
        db.rawQuery("SELECT * FROM $quoted LIMIT $MAX_SAMPLE_ROWS", null).use { c ->
            while (c.moveToNext()) {
                rawRows.add(readCursorRow(c))
            }
        }
        val audited = TinkRedactor.auditAndRedactRows(rawRows)
        return TableSummary(
            name = tableName,
            rowCount = count,
            columns = columns,
            sampleRows = audited.rows,
            redactedFields = audited.redactedColumnCount,
        )
    }

    private fun readRoomSchema(db: SQLiteDatabase): RoomSchemaInfo {
        val ddls = mutableListOf<Pair<String, String>>()
        db.rawQuery(
            "SELECT name, sql FROM sqlite_master WHERE type='table' AND sql IS NOT NULL ORDER BY name",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                ddls.add(c.getString(0) to c.getString(1))
            }
        }
        val identityHash = runCatching {
            db.rawQuery("SELECT identity_hash FROM room_master_table WHERE id = 42 LIMIT 1", null).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return RoomSchemaInfo(identityHash = identityHash, tableDdls = ddls)
    }

    private fun readEmbeddingStats(
        db: SQLiteDatabase,
        tables: List<TableSummary>,
    ): List<EmbeddingColumnStat> {
        val stats = mutableListOf<EmbeddingColumnStat>()
        for (table in tables) {
            val embCols = table.columns.filter { TinkRedactor.isEmbeddingColumn(it) }
            for (col in embCols) {
                val qTable = quoteIdent(table.name)
                val qCol = quoteIdent(col)
                db.rawQuery(
                    "SELECT COUNT($qCol), COALESCE(SUM(LENGTH($qCol)), 0) FROM $qTable WHERE $qCol IS NOT NULL",
                    null,
                ).use { c ->
                    if (c.moveToFirst()) {
                        stats.add(
                            EmbeddingColumnStat(
                                tableName = table.name,
                                columnName = col,
                                nonNullCount = c.getLong(0),
                                totalBlobBytes = c.getLong(1),
                            )
                        )
                    }
                }
            }
        }
        return stats
    }

    private fun readCursorRow(cursor: Cursor): Map<String, Any?> {
        val row = LinkedHashMap<String, Any?>(cursor.columnCount)
        for (idx in 0 until cursor.columnCount) {
            val col = cursor.getColumnName(idx)
            val value: Any? = when (cursor.getType(idx)) {
                Cursor.FIELD_TYPE_NULL -> null
                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(idx)
                Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(idx)
                Cursor.FIELD_TYPE_BLOB -> "<BLOB ${cursor.getBlob(idx)?.size ?: 0} bytes>"
                else -> cursor.getString(idx)
            }
            row[col] = value
        }
        return row
    }

    private fun quoteIdent(identifier: String): String =
        "\"${identifier.replace("\"", "\"\"")}\""
}
