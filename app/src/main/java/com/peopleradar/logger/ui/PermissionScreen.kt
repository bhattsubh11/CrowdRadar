package com.peopleradar.logger.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private fun requiredPermissions(): List<String> = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_SCAN)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
}

/** Android 12+ wants coarse asked together with fine. Notifications are nice to have. */
private fun requestedPermissions(): List<String> = requiredPermissions() + buildList {
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}

fun hasRequiredPermissions(context: Context): Boolean = requiredPermissions().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

@Composable
fun PermissionScreen(onResult: () -> Unit) {
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refused = !hasRequiredPermissions(context)
        onResult()
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Before you start", style = MaterialTheme.typography.headlineSmall)
        Text("Radar Logger counts nearby Bluetooth signals to help calibrate crowd estimates. It needs:")
        Rationale(
            "Nearby devices (Bluetooth scan)",
            "To hear Bluetooth advertisements around you. It never connects or pairs. " +
                "Device addresses are scrambled in memory and never saved.",
        )
        Rationale(
            "Precise location",
            "Android requires it for Bluetooth scanning, and each row records where you stood. " +
                "The file stays on this phone until you share it.",
        )
        Rationale("Notifications", "To show \"Radar Logger is scanning\" while it runs.")
        Button(onClick = { launcher.launch(requestedPermissions().toTypedArray()) }, Modifier.fillMaxWidth()) {
            Text("Continue")
        }
        if (refused) {
            Text("A needed permission was refused. Allow it in the app's settings.", color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { openAppSettings(context) }, Modifier.fillMaxWidth()) {
                Text("Open app settings")
            }
        }
    }
}

@Composable
private fun Rationale(title: String, body: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}
