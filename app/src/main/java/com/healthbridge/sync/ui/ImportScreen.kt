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
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Import Samsung Health History", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "1. Open Samsung Health → Settings → Download personal data.\n" +
                            "2. Wait for the export folder / .zip to finish saving on your phone.\n" +
                            "3. Select the .zip archive (or any individual .csv file) below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            OutlinedButton(onClick = onClearImport) {
                                Text("Clear")
                            }
                        }
                    }
                    if (state.isParsingFile) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        Text("Scanning archive and validating rows...", style = MaterialTheme.typography.bodySmall)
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
                        Text("Preview: ${parsed.sourceLabel}", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        val rangeText = parsed.dateRangeEpochMs()?.let { (s, e) ->
                            "${dateFmt.format(Instant.ofEpochMilli(s))} – ${dateFmt.format(Instant.ofEpochMilli(e))}"
                        } ?: "No valid dates"
                        Text(
                            "${parsed.totalRecords} valid records • ${parsed.matchedFiles.size} CSV table(s) • $rangeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (parsed.skippedRows > 0) {
                            Text(
                                "${parsed.skippedRows} empty or out-of-range row(s) ignored safely.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        parsed.notes.forEach { note ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))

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
                                Text("Skip days already in Samsung / Fit", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    "Prevents double-counted steps on days where live sync already ran.",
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
                            Button(
                                onClick = onRequestPermissions,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Grant Write Permissions First")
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
                                Text("Import $selectedTotal Record(s) to Health Connect")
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
                    colors = CardDefaults.cardColors(containerColor = GoogleFitGreen.copy(alpha = 0.09f)),
                    border = BorderStroke(1.dp, GoogleFitGreen.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GoogleFitGreen)
                            Spacer(Modifier.width(8.dp))
                            Text("Import Summary", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Inserted / upserted: ${result.insertedCount} Health Connect record(s)", style = MaterialTheme.typography.bodyMedium)
                        Text("Skipped existing step days: ${result.skippedExistingCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("Failed batches: ${result.failedBatches}", style = MaterialTheme.typography.bodyMedium)
                        result.details.forEach { line ->
                            Spacer(Modifier.height(4.dp))
                            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Re-importing the same file safely updates existing entries using deterministic IDs instead of duplicating them. Open Google Fit and refresh to see newly written history.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
