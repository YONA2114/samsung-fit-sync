package com.healthbridge.sync.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.model.MetricCategory
import com.healthbridge.sync.ui.theme.GoogleFitGreen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ImportScreen(
    state: MainUiState,
    onPickFile: () -> Unit,
    onToggleCategory: (MetricCategory) -> Unit,
    onToggleSkipOverlap: (Boolean) -> Unit,
    onStartImport: () -> Unit,
    onClearImport: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val dateFmt = DateTimeFormatter.ofPattern("MMM d, yyyy").withZone(ZoneId.systemDefault())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Import old Samsung Health data", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Only needed once for history from before you connected. New daily data already syncs automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Step 1: Samsung Health → Settings → Download personal data\n" +
                            "Step 2: Tap below and pick the saved .zip file (no need to unzip)\n" +
                            "Step 3: Review & tap Import",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onPickFile,
                            enabled = !state.isParsingFile && !state.isImporting
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Choose .zip / .csv")
                        }
                        if (state.parsedExport != null && !state.isImporting) {
                            OutlinedButton(onClick = onClearImport) { Text("Clear") }
                        }
                    }
                    if (state.isParsingFile) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        Text("Reading file...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        val parsed = state.parsedExport
        if (parsed != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Ready to import", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        val rangeText = parsed.dateRangeEpochMs()?.let { (s, e) ->
                            "${dateFmt.format(Instant.ofEpochMilli(s))} – ${dateFmt.format(Instant.ofEpochMilli(e))}"
                        } ?: "No valid dates"
                        Text(
                            "${parsed.sourceLabel} • ${parsed.totalRecords} items • $rangeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(6.dp))

                        MetricCategory.entries.forEach { category ->
                            val count = parsed.countFor(category)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = category in state.enabledCategories && count > 0,
                                    enabled = count > 0 && !state.isImporting,
                                    onCheckedChange = { onToggleCategory(category) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        category.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                    )
                                    Text(
                                        category.description,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Avoid double-counting", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    "Skip days that already have steps in Health Connect.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = state.settings.skipExistingOverlap,
                                onCheckedChange = onToggleSkipOverlap,
                                enabled = !state.isImporting
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        if (state.isImporting) {
                            LinearProgressIndicator(
                                progress = { state.importProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(state.importStatusText, style = MaterialTheme.typography.bodySmall)
                        } else if (state.hcStatus != HealthConnectStatus.AVAILABLE || !state.allCorePermissionsGranted) {
                            Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                                Text("Allow Health Connect Access First")
                            }
                        } else {
                            val selectedTotal = state.enabledCategories.sumOf { parsed.countFor(it) }
                            Button(
                                onClick = onStartImport,
                                enabled = selectedTotal > 0,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Import $selectedTotal Item(s)")
                            }
                        }
                    }
                }
            }
        }

        val result = state.importResult
        if (result != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = GoogleFitGreen.copy(alpha = 0.1f)),
                    border = BorderStroke(1.dp, GoogleFitGreen.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GoogleFitGreen)
                            Spacer(Modifier.width(8.dp))
                            Text("All done!", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Added: ${result.insertedCount} item(s)", style = MaterialTheme.typography.bodyMedium)
                        Text("Skipped (already synced): ${result.skippedExistingCount} day(s)", style = MaterialTheme.typography.bodyMedium)
                        if (result.failedBatches > 0) {
                            Text("Issues: ${result.failedBatches} batch(es)", style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Safe to run again anytime — duplicate items won't be created. Open Google Fit or Strava to see your imported history.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
