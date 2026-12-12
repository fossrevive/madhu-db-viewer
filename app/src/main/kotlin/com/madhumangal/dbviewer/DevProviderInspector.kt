/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package com.madhumangal.dbviewer

import android.content.Context
import android.database.Cursor
import android.net.Uri
import dev.madhu.contract.DbInspectorContract
import dev.madhu.contract.EcosystemPackages

data class DevProviderInspectionResult(
    val authority: String,
    val path: String,
    val rows: List<Map<String, Any?>>,
    val redactedColumns: Int,
    val sourceFailedRedactionCheck: Boolean,
    val error: String? = null,
)

/**
 * Queries dev-flavor read-only DbInspectorContract ContentProviders
 * (<applicationId>.madhu.db.inspector) and re-applies mandatory Tink redaction.
 */
object DevProviderInspector {

    val DEFAULT_TARGET_APP_IDS = listOf(
        "${EcosystemPackages.MADHUMANGAL}.dev",
        EcosystemPackages.MADHUMANGAL_BETA,
        "${EcosystemPackages.MADHU_ASSISTANT}.dev",
        "${EcosystemPackages.LEGACY_MADHUMANGAL}.dev",
        EcosystemPackages.LEGACY_MADHUMANGAL_BETA,
        "${EcosystemPackages.LEGACY_MADHU_ASSISTANT}.dev",
    )

    fun buildTargetUri(targetApplicationId: String, path: String): Uri =
        Uri.parse(DbInspectorContract.buildUri(targetApplicationId, path))

    fun queryEndpoint(
        context: Context,
        targetApplicationId: String,
        path: String,
    ): DevProviderInspectionResult {
        require(DbInspectorContract.DEV_FLAVOR_ONLY && DbInspectorContract.READ_ONLY) {
            "DbInspectorContract must remain dev-flavor-only and read-only"
        }
        val authority = DbInspectorContract.buildAuthority(targetApplicationId)
        val uri = buildTargetUri(targetApplicationId, path)
        val rawRows = mutableListOf<Map<String, Any?>>()

        val queryError = runCatching {
            val cursor: Cursor? = context.contentResolver.query(uri, null, null, null, null)
            if (cursor == null) {
                return DevProviderInspectionResult(
                    authority = authority,
                    path = path,
                    rows = emptyList(),
                    redactedColumns = 0,
                    sourceFailedRedactionCheck = false,
                    error = "Provider not installed or unavailable ($authority)",
                )
            }
            cursor.use { c ->
                while (c.moveToNext()) {
                    val row = LinkedHashMap<String, Any?>(c.columnCount)
                    for (idx in 0 until c.columnCount) {
                        row[c.getColumnName(idx)] = c.getString(idx)
                    }
                    rawRows.add(row)
                }
            }
            null
        }.exceptionOrNull()?.message

        if (queryError != null) {
            return DevProviderInspectionResult(
                authority = authority,
                path = path,
                rows = emptyList(),
                redactedColumns = 0,
                sourceFailedRedactionCheck = false,
                error = queryError,
            )
        }

        val audit = TinkRedactor.auditAndRedactRows(rawRows)
        return DevProviderInspectionResult(
            authority = authority,
            path = path,
            rows = audit.rows,
            redactedColumns = audit.redactedColumnCount,
            sourceFailedRedactionCheck = audit.unredactedSourceLeakDetected,
        )
    }
}
