package com.peopleradar.logger.ui

import android.bluetooth.BluetoothManager
import android.content.Context
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peopleradar.logger.core.RSSI_THRESHOLDS
import com.peopleradar.logger.core.batteryHintFor
import com.peopleradar.logger.service.LiveStatus
import com.peopleradar.logger.service.LoggerService
import com.peopleradar.logger.service.LoggerState
import com.peopleradar.logger.service.logDir
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private const val PREF_CATCH_ALL = "catch_all"
private val catchAllSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@Composable
fun LoggerScreen() {
    val context = LocalContext.current
    val live by LoggerState.live.collectAsStateWithLifecycle()
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var catchAll by remember {
        mutableStateOf(catchAllSupported && prefs.getBoolean(PREF_CATCH_ALL, true))
    }

    // Without the catch-all filter Android stops the scan when the screen goes off.
    val view = LocalView.current
    val keepScreenOn = live.logging && !catchAll
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Radar Logger", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Calibration tool. Counts are Bluetooth signals, not people.",
            style = MaterialTheme.typography.bodySmall,
        )
        Warnings()
        SessionControls(live, catchAll)
        TallyCard(live.logging)
        LiveCard(live)
        FilesCard(live)
        SetupCard(
            catchAll = catchAll,
            locked = live.logging,
            onCatchAll = {
                catchAll = it
                prefs.edit { putBoolean(PREF_CATCH_ALL, it) }
            },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Warnings() {
    val context = LocalContext.current
    var bluetoothOn by remember { mutableStateOf(true) }
    var locationOn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            bluetoothOn = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
            locationOn = LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))
            delay(2_000)
        }
    }
    if (!bluetoothOn) {
        Warning("Bluetooth is off, so nothing can be counted.") {
            openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS)
        }
    }
    if (!locationOn) {
        Warning("Location is off. Android will not return scan results.") {
            openSettings(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        }
    }
}

@Composable
private fun Warning(message: String, onFix: () -> Unit) {
    Section("Check this first") {
        Text(message, color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onFix) { Text("Open settings") }
    }
}

@Composable
private fun SessionControls(live: LiveStatus, catchAll: Boolean) {
    val context = LocalContext.current
    Button(
        onClick = { if (live.logging) LoggerService.stop(context) else LoggerService.start(context, catchAll) },
        modifier = Modifier.fillMaxWidth().height(64.dp),
    ) {
        Text(if (live.logging) "Stop logging" else "Start logging", style = MaterialTheme.typography.titleLarge)
    }
    live.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (live.logging && live.scanState.isNotEmpty() && live.scanState != "ok") {
        Text("Scan problem: ${live.scanState}", color = MaterialTheme.colorScheme.error)
    }
    if (live.logging && !catchAll) {
        Text("Keep the screen on: this scan mode stops when the screen goes off.")
    }
}

@Composable
private fun TallyCard(logging: Boolean) {
    val manual by LoggerState.manual.collectAsStateWithLifecycle()
    var note by rememberSaveable { mutableStateOf("") }
    Section("People count") {
        Text(
            manual.tally.toString(),
            style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Button(
            onClick = { LoggerState.manual.update { it.plusOne() } },
            modifier = Modifier.fillMaxWidth().height(120.dp),
        ) {
            Text("+1", style = MaterialTheme.typography.displayMedium)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { LoggerState.manual.update { it.reset() } },
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text("Reset tally") }
            Button(
                onClick = { LoggerState.manual.update { it.logCount(note) } },
                enabled = logging && manual.queuedCount == null,
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text("Log count") }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Note, e.g. temple queue, packed") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = { LoggerState.manual.update { it.logNote(note) } },
            enabled = logging && note.isNotBlank(),
        ) { Text("Log note only") }
        manual.queuedCount?.let { Text("Count $it goes into the next row.") }
    }
}

@Composable
private fun LiveCard(live: LiveStatus) {
    val stats = live.stats
    Section("Last 10 seconds") {
        Text("Unique devices by signal strength (dBm)", style = MaterialTheme.typography.bodySmall)
        val labels = listOf("All") + RSSI_THRESHOLDS.map { "> $it" }
        val values = if (stats == null) List(labels.size) { "–" } else {
            (listOf(stats.uniqueAll) + stats.uniqueAbove).map { it.toString() }
        }
        labels.zip(values).chunked(3).forEach { group ->
            Row(Modifier.fillMaxWidth()) {
                group.forEach { (label, value) -> Stat(label, value, Modifier.weight(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Stat(
                "Persistence",
                stats?.persistence?.let { "${(it * 100).roundToInt()}%" } ?: "–",
                Modifier.weight(1f),
            )
            Stat("GPS accuracy", live.gpsAccuracyM?.let { "${it.roundToInt()} m" } ?: "no fix", Modifier.weight(1f))
            Stat("Rows logged", live.rows.toString(), Modifier.weight(1f))
        }
        if (stats != null) Text("${stats.adCount} advertisements heard", style = MaterialTheme.typography.bodySmall)
        if (live.scanConfig.isNotEmpty()) {
            Text("Scan: ${live.scanConfig}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun FilesCard(live: LiveStatus) {
    val context = LocalContext.current
    var files by remember { mutableStateOf(emptyList<File>()) }
    LaunchedEffect(live.logging, live.fileName) {
        files = logDir(context).listFiles { file -> file.extension == "csv" }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }
    Section("Sessions") {
        if (files.isEmpty()) Text("No files yet.")
        files.forEach { file ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(file.name)
                    val recording = live.logging && file.name == live.fileName
                    Text(
                        if (recording) "recording" else String.format(Locale.US, "%.0f KB", file.length() / 1024.0),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedButton(onClick = { shareCsv(context, file) }) { Text("Share") }
            }
        }
    }
}

@Composable
private fun SetupCard(catchAll: Boolean, locked: Boolean, onCatchAll: (Boolean) -> Unit) {
    val context = LocalContext.current
    val hint = remember { batteryHintFor(Build.MANUFACTURER) }
    Section("Before a long session") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Scan with screen off")
                Text(
                    if (catchAllSupported) "Uses a catch-all filter. If off, the screen stays on."
                    else "Needs Android 13 or later. The screen stays on.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(checked = catchAll, onCheckedChange = onCatchAll, enabled = catchAllSupported && !locked)
        }
        Text("Stop ${hint.brand} from killing the logger:", style = MaterialTheme.typography.titleSmall)
        hint.steps.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(
            onClick = { openSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) },
        ) { Text("Battery optimisation settings") }
        OutlinedButton(onClick = { openAppSettings(context) }) { Text("App settings") }
    }
}
