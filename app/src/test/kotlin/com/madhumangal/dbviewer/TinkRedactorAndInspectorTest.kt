/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package com.madhumangal.dbviewer

import dev.madhu.contract.DbInspectorContract
import dev.madhu.contract.EcosystemPackages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TinkRedactorAndInspectorTest {

    @Test
    fun `redacts all Tink and secret columns before display`() {
        val raw = listOf(
            mapOf(
                "id" to 1L,
                "speaker_name" to "Alice",
                "tink_keyset_json" to "raw-secret-key",
                "master_key_alias" to "mk-1",
                "vault_token" to "tok-123",
                "hmac_digest" to "deadbeef",
            )
        )
        val audit = TinkRedactor.auditAndRedactRows(raw)
        assertEquals(4, audit.redactedColumnCount)
        assertTrue(audit.unredactedSourceLeakDetected)
        val clean = audit.rows.single()
        assertEquals("Alice", clean["speaker_name"])
        assertEquals(DbInspectorContract.REDACTED_VALUE, clean["tink_keyset_json"])
        assertEquals(DbInspectorContract.REDACTED_VALUE, clean["master_key_alias"])
        assertEquals(DbInspectorContract.REDACTED_VALUE, clean["vault_token"])
        assertEquals(DbInspectorContract.REDACTED_VALUE, clean["hmac_digest"])
    }

    @Test
    fun `already redacted rows pass leak audit cleanly`() {
        val preRedacted = listOf(
            mapOf(
                "tink_keyset" to DbInspectorContract.REDACTED_VALUE,
                "note_text" to "hello",
            )
        )
        val audit = TinkRedactor.auditAndRedactRows(preRedacted)
        assertEquals(1, audit.redactedColumnCount)
        assertFalse(audit.unredactedSourceLeakDetected)
    }

    @Test
    fun `detects embedding columns and dev inspector authority format`() {
        assertTrue(TinkRedactor.isEmbeddingColumn("speaker_embedding"))
        assertTrue(TinkRedactor.isEmbeddingColumn("centroid_vector"))
        assertFalse(TinkRedactor.isEmbeddingColumn("created_at"))
        assertEquals(
            "content://io.github.fossrevive.madhumangal.dev.madhu.db.inspector/embedding_stats",
            DbInspectorContract.buildUri("${EcosystemPackages.MADHUMANGAL}.dev", DbInspectorContract.PATH_EMBEDDING_STATS),
        )
    }
}
