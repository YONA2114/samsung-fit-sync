package com.healthbridge.sync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.healthbridge.sync.ui.theme.HealthBridgeTheme

/**
 * Required by Android Health Connect so users can inspect why the app requests health permissions.
 */
class PermissionsRationaleActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HealthBridgeTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(title = { Text("Privacy & Permissions") })
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "How HealthBridge uses your health data",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            "HealthBridge helps you keep Samsung Health and Google Fit aligned through Android's on-device Health Connect store. Everything runs strictly locally on your phone.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text("Read permissions", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Used solely to show side-by-side totals per app (Samsung Health vs. Google Fit), flag overlapping step counts, check when each app last synced, export CSV/JSON reports you save yourself, and avoid overwriting days you already have when importing.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text("Write permissions", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Used only when you explicitly choose a Samsung Health export (.zip or .csv) and confirm importing it into Health Connect so Google Fit can read your historical steps, heart rate, sleep, workouts, weight, SpO2, and hydration.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text("No cloud, no tracking", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "HealthBridge does not request internet permission, contains no analytics or advertising SDKs, and never transmits your health records off your device.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { finish() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}
