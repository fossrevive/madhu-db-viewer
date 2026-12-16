/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package com.madhumangal.dbviewer

import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.madhu.contract.DbInspectorContract

internal class BackPressExitTracker(
    private val windowMs: Long = DEFAULT_EXIT_WINDOW_MS,
) {
    private var lastBackPressMs: Long = Long.MIN_VALUE

    fun onBackPressed(nowMs: Long): Boolean {
        val elapsed = nowMs - lastBackPressMs
        if (lastBackPressMs != Long.MIN_VALUE && elapsed in 0..windowMs) {
            lastBackPressMs = Long.MIN_VALUE
            return true
        }
        lastBackPressMs = nowMs
        return false
    }

    companion object {
        const val DEFAULT_EXIT_WINDOW_MS = 2_000L
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val ctx = LocalContext.current
            var themeMode by rememberSaveable { mutableStateOf(DbThemePrefs.load(ctx)) }
            val exitTracker = remember { BackPressExitTracker() }
            MadhuDbViewerTheme(mode = themeMode) {
                BackHandler {
                    if (exitTracker.onBackPressed(SystemClock.elapsedRealtime())) {
                        finish()
                    } else {
                        Toast.makeText(ctx, "Press back again to exit", Toast.LENGTH_SHORT).show()
                    }
                }
                DbViewerScreen(
                    themeMode = themeMode,
                    onSelectTheme = { mode ->
                        DbThemePrefs.save(ctx, mode)
                        themeMode = mode
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DbViewerScreen(
    themeMode: DbThemeMode,
    onSelectTheme: (DbThemeMode) -> Unit,
) {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf<SafDbSnapshot?>(null) }
    var devInspection by remember { mutableStateOf<DevProviderInspectionResult?>(null) }
    var selectedTargetPkg by rememberSaveable { mutableStateOf(DevProviderInspector.DEFAULT_TARGET_APP_IDS.first()) }

    val safLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { SafSqliteReader.inspectSafUri(context, uri) }
                .onSuccess { snapshot = it }
                .onFailure {
                    Toast.makeText(context, "Failed to open DB: ${it.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Madhu DB Viewer v${BuildConfig.VERSION_NAME}",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "SAF SQLite/Room viewer + Dev ContentProvider inspector • Mandatory Tink redaction",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DevProviderInspector.DEFAULT_TARGET_APP_IDS.take(3).forEach { targetId ->
                    FilterChip(
                        selected = selectedTargetPkg == targetId,
                        onClick = { selectedTargetPkg = targetId },
                        label = { Text(targetId.removePrefix("io.github.fossrevive.")) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { safLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f),
                ) { Text("Open .db (SAF)") }
                OutlinedButton(
                    onClick = {
                        devInspection = DevProviderInspector.queryEndpoint(
                            context = context,
                            targetApplicationId = selectedTargetPkg,
                            path = DbInspectorContract.PATH_TABLES,
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Inspect Target") }
            }

            snapshot?.let { snap ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tables (${snap.tables.size}) • Redacted: ${snap.totalRedactedFields}", fontWeight = FontWeight.Bold)
                        Text("Room Identity Hash: ${snap.roomSchema.identityHash ?: "N/A"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        snap.tables.forEach { t ->
                            Text("${t.name}: ${t.rowCount} rows (${t.columns.size} cols)", fontSize = 12.sp)
                        }
                        if (snap.embeddingStats.isNotEmpty()) {
                            Text("Embedding Stats:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            snap.embeddingStats.forEach { emb ->
                                Text("${emb.tableName}.${emb.columnName}: ${emb.nonNullCount} vectors (${emb.totalBlobBytes} bytes)", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            devInspection?.let { dev ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Dev Inspector (${dev.authority}/${dev.path})", fontWeight = FontWeight.Bold)
                        Text(
                            dev.error ?: "${dev.rows.size} rows • ${dev.redactedColumns} secret field(s) redacted",
                            fontSize = 12.sp,
                            color = if (dev.error == null) Color(0xFF10B981) else Color(0xFFF59E0B),
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appearance Theme", fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DbThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }
            }

            SuggestionsBoxSection()
        }
    }
}
