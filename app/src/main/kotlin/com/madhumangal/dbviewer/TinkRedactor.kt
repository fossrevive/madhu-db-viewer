/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package com.madhumangal.dbviewer

import dev.madhu.contract.DbInspectorContract

data class RedactedRowAudit(
    val rows: List<Map<String, Any?>>,
    val redactedColumnCount: Int,
    val unredactedSourceLeakDetected: Boolean,
)

/**
 * Enforces DbInspectorContract Tink/Vault secret column redaction on both
 * SAF SQLite snapshots and dev-flavor ContentProvider cursors.
 */
object TinkRedactor {

    fun redactRow(rawRow: Map<String, Any?>): Map<String, Any?> =
        DbInspectorContract.redactRow(rawRow)

    fun auditAndRedactRows(rawRows: List<Map<String, Any?>>): RedactedRowAudit {
        var redactedCount = 0
        var sourceLeak = false
        val safeRows = rawRows.map { row ->
            val clean = LinkedHashMap<String, Any?>(row.size)
            for ((col, value) in row) {
                if (DbInspectorContract.isSecretColumn(col) && value != null) {
                    redactedCount++
                    if (value != DbInspectorContract.REDACTED_VALUE) {
                        sourceLeak = true
                    }
                    clean[col] = DbInspectorContract.REDACTED_VALUE
                } else {
                    clean[col] = value
                }
            }
            clean
        }
        return RedactedRowAudit(
            rows = safeRows,
            redactedColumnCount = redactedCount,
            unredactedSourceLeakDetected = sourceLeak,
        )
    }

    fun isEmbeddingColumn(columnName: String): Boolean {
        val lower = columnName.lowercase()
        return lower.contains("embedding") || lower.contains("vector") || lower.contains("centroid")
    }
}
