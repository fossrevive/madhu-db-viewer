/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package com.madhumangal.dbviewer

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.madhu.contract.DbInspectorContract

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF07090E),
                    surface = Color(0xFF0F141C),
                    primary = Color(0xFFF59E0B),
                )
            ) {
                DbViewerScreen()
            }
        }
    }
}

@Composable
private fun DbViewerScreen() {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf<SafDbSnapshot?>(null) }
    var devInspection by remember { mutableStateOf<DevProviderInspectionResult?>(null) }

    val safLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { SafSqliteReader.inspectSafUri(context, uri) }
                .onSuccess { snapshot = it }
                .onFailure {
                    Toast.makeText(context, "Failed to open DB: ${it.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }

    Scaffold(containerColor = Color(0xFF07090E)) { padding ->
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
                color = Color(0xFFF8FAFC),
            )
            Text(
                "SAF SQLite/Room viewer + Dev ContentProvider inspector • Mandatory Tink redaction",
                fontSize = 12.sp,
                color = Color(0xFF94A3B8),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { safLauncher.launch(arrayOf("*/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Open .db (SAF)", color = Color(0xFF07090E), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        devInspection = DevProviderInspector.queryEndpoint(
                            context = context,
                            targetApplicationId = DevProviderInspector.DEFAULT_TARGET_APP_IDS.first(),
                            path = DbInspectorContract.PATH_TABLES,
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Dev Provider")
                }
            }

            snapshot?.let { snap ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0F141C),
                    border = BorderStroke(1.dp, Color(0xFF222F3E)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tables (${snap.tables.size}) • Redacted: ${snap.totalRedactedFields}", fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                        Text("Room Identity Hash: ${snap.roomSchema.identityHash ?: "N/A"}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                        snap.tables.forEach { t ->
                            Text("${t.name}: ${t.rowCount} rows (${t.columns.size} cols)", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                        }
                        if (snap.embeddingStats.isNotEmpty()) {
                            Text("Embedding Stats:", fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                            snap.embeddingStats.forEach { emb ->
                                Text("${emb.tableName}.${emb.columnName}: ${emb.nonNullCount} vectors (${emb.totalBlobBytes} bytes)", fontSize = 11.sp, color = Color(0xFFE2E8F0))
                            }
                        }
                    }
                }
            }

            devInspection?.let { dev ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0F141C),
                    border = BorderStroke(1.dp, Color(0xFF222F3E)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Dev Inspector (${dev.authority}/${dev.path})", fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                        Text(
                            dev.error ?: "${dev.rows.size} rows • ${dev.redactedColumns} secret field(s) redacted",
                            fontSize = 12.sp,
                            color = if (dev.error == null) Color(0xFF10B981) else Color(0xFFF59E0B),
                        )
                    }
                }
            }

            SuggestionsBoxSection()
        }
    }
}
