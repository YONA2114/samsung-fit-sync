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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.ui.theme.GoogleFitGreen
import com.healthbridge.sync.ui.theme.WarningAmber

@Composable
fun SetupScreen(
    state: MainUiState,
    onRequestPermissions: () -> Unit,
    onRequestHistoryPermission: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenHealthConnectStore: () -> Unit,
    onOpenSamsungHealth: () -> Unit,
    onOpenGoogleFit: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Connect Samsung Health & Google Fit", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Google Fit's legacy REST API is closed to new apps, so Android's official Health Connect is the reliable, zero-cloud bridge between both apps.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            SetupStepCard(
                stepNumber = 1,
                title = "Health Connect ready",
                isDone = state.hcStatus == HealthConnectStatus.AVAILABLE,
                description = "Built into Android 14+. On Android 9–13, install the Health Connect app from Google Play.",
                primaryLabel = if (state.hcStatus == HealthConnectStatus.AVAILABLE) "Open Settings" else "Install / Update",
                onPrimary = {
                    if (state.hcStatus == HealthConnectStatus.AVAILABLE) onOpenHealthConnectSettings() else onOpenHealthConnectStore()
                }
            )
        }

        item {
            SetupStepCard(
                stepNumber = 2,
                title = "Enable sync in Samsung Health",
                isDone = state.snapshot?.samsungActiveLast7Days == true,
                description = "Open Samsung Health → Menu (⋮) → Settings → Health Connect → tap Continue and Allow all metrics (Steps, Sleep, Heart Rate, Exercise).",
                primaryLabel = if (state.samsungInstalled) "Open Samsung Health" else "Get Samsung Health",
                onPrimary = onOpenSamsungHealth
            )
        }

        item {
            SetupStepCard(
                stepNumber = 3,
                title = "Enable sync in Google Fit",
                isDone = state.snapshot?.googleFitActiveLast7Days == true,
                description = "Open Google Fit → Profile → Settings → turn on \"Sync Fit with Health Connect\". Tip: Turn off \"Track your activities\" in Fit if Samsung Health is already counting your steps to avoid double counting.",
                primaryLabel = if (state.googleFitInstalled) "Open Google Fit" else "Get Google Fit",
                onPrimary = onOpenGoogleFit
            )
        }

        item {
            SetupStepCard(
                stepNumber = 4,
                title = "Grant HealthBridge permissions",
                isDone = state.allCorePermissionsGranted,
                description = "Allows HealthBridge to compare data from both apps, flag overlaps, and write imported Samsung Health history back into Health Connect.",
                primaryLabel = if (state.allCorePermissionsGranted) "Review in Settings" else "Grant Access",
                onPrimary = {
                    if (state.allCorePermissionsGranted) onOpenHealthConnectSettings() else onRequestPermissions()
                },
                secondaryLabel = if (state.historyFeatureAvailable && !state.hasHistoryPermission) {
                    "Allow >30d History"
                } else null,
                onSecondary = onRequestHistoryPermission
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("What syncs automatically vs. limits", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    MatrixRow("Steps, Distance, Calories", "Live via Health Connect + ZIP import")
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    MatrixRow("Heart Rate, Sleep Stages", "Live via Health Connect + ZIP import")
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    MatrixRow("Workouts, Weight, SpO2, Water", "Live via Health Connect + ZIP import")
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    MatrixRow("Past history (>30 days old)", "Use the Import tab with Samsung export .zip")
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    MatrixRow("Samsung Energy / Sleep Scores", "Proprietary to Samsung Health (never shared to HC)")
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Privacy: All processing stays 100% on your phone. HealthBridge has no servers, no ads, no analytics, and no internet permission.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupStepCard(
    stepNumber: Int,
    title: String,
    isDone: Boolean,
    description: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isDone) GoogleFitGreen.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "STEP $stepNumber",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isDone) GoogleFitGreen else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
                if (isDone) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Done",
                        tint = GoogleFitGreen,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text("Pending", style = MaterialTheme.typography.labelMedium, color = WarningAmber)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPrimary) {
                    Text(primaryLabel)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                if (secondaryLabel != null && onSecondary != null) {
                    OutlinedButton(onClick = onSecondary) {
                        Text(secondaryLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixRow(metric: String, status: String) {
    Column {
        Text(metric, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
