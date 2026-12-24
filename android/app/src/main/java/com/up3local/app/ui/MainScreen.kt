package com.up3local.app.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.up3local.app.R
import com.up3local.app.data.AppLanguage
import com.up3local.app.data.withAppLanguage
import com.up3local.app.data.ExportRow
import com.up3local.app.data.ProtocolEvent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val LocalLocalizedContext = compositionLocalOf<Context> { error("No localized context") }

@Composable
private fun t(@StringRes id: Int, vararg args: Any): String =
    LocalLocalizedContext.current.getString(id, *args)

private val tabs = listOf(
    R.string.tab_overview, R.string.tab_devices, R.string.tab_records, R.string.tab_logs, R.string.tab_settings,
)
private val categories = listOf(
    R.string.category_battery, R.string.category_epoch, R.string.category_tick, R.string.category_heart_rate,
)
private val pill = RoundedCornerShape(50)
private val gap = Arrangement.spacedBy(12.dp)
private val inset = PaddingValues(16.dp)

@Composable
fun MainScreen(
    viewModel: Up3ViewModel,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onScan: () -> Unit = viewModel::startScan,
) {
    val state by viewModel.uiState.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val address = state.connectedAddress ?: selected
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, state.language) { baseContext.withAppLanguage(state.language) }
    CompositionLocalProvider(LocalLocalizedContext provides localizedContext) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    tabs.forEachIndexed { i, title ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { TabIcon(i) },
                            label = { Text(t(title)) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                Text(t(tabs[tab]), Modifier.padding(start = 20.dp, top = 12.dp),
                    style = MaterialTheme.typography.headlineLarge)
                state.errorMessage?.let { error ->
                    Panel(MaterialTheme.colorScheme.errorContainer, Modifier.padding(inset)) {
                        Text(error)
                        TextButton(onClick = viewModel::clearError) { Text(t(R.string.dismiss)) }
                    }
                }
                key(tab) {
                    when (tab) {
                        0 -> Overview(state, viewModel) {
                            when {
                                state.connectedAddress != null -> viewModel.refreshTelemetry()
                                address != null -> viewModel.connectAndSync(address)
                                else -> {
                                    tab = 1
                                    if (state.discoveredDevices.isEmpty()) onScan()
                                }
                            }
                        }
                        1 -> Devices(state, viewModel, address, onScan) { selected = it }
                        2 -> Records(state, onExportJson, onExportCsv)
                        3 -> Logs(state.logs, viewModel::clearLogs)
                        4 -> Settings(state, viewModel::setLanguage)
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(index: Int) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        when (index) {
            0 -> repeat(4) {
                drawRoundRect(ink, Offset((2 + it % 2 * 11) * u, (2 + it / 2 * 11) * u),
                    Size(9 * u, 9 * u), CornerRadius(3 * u))
            }
            1 -> {
                drawRoundRect(ink, Offset(6 * u, 2 * u), Size(12 * u, 20 * u),
                    CornerRadius(6 * u), style = Stroke(2 * u))
                drawCircle(ink, 2 * u)
            }
            2 -> listOf(13, 5, 9, 3).forEachIndexed { i, y ->
                val x = (4 + i * 5) * u
                drawLine(ink, Offset(x, 20 * u), Offset(x, y * u), 3 * u, StrokeCap.Round)
            }
            4 -> repeat(3) {
                val y = (5 + it * 7) * u
                val x = (if (it == 1) 16 else 8) * u
                drawLine(ink, Offset(3 * u, y), Offset(21 * u, y), 2 * u, StrokeCap.Round)
                drawCircle(ink, 3 * u, Offset(x, y))
            }
            3 -> repeat(3) {
                val y = (6 + it * 6) * u
                drawCircle(ink, 1.5f * u, Offset(4 * u, y))
                drawLine(ink, Offset(9 * u, y), Offset(21 * u, y), 2 * u, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Panel(
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Actions(
    first: String, second: String, onFirst: () -> Unit, onSecond: () -> Unit,
    firstEnabled: Boolean = true, secondEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
        Button(onFirst, Modifier.weight(1f), enabled = firstEnabled, shape = pill) { Text(first) }
        FilledTonalButton(onSecond, Modifier.weight(1f), enabled = secondEnabled, shape = pill) {
            Text(second)
        }
    }
}

@Composable
private fun Overview(s: Up3UiState, vm: Up3ViewModel, connect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val connected = s.connectedAddress != null
    val ready = connected && !s.isBusy
    val bpm = s.latestHeartRate?.takeIf { it.valid }?.bpm
    LazyColumn(contentPadding = inset, verticalArrangement = gap) {
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(containerColor = colors.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(22.dp), gap) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(t(R.string.band_name), style = MaterialTheme.typography.displayMedium)
                        if (s.isBusy || s.isScanning) LoadingIndicator()
                    }
                    Surface(shape = pill, color = colors.primary) {
                        Text(when {
                            !connected -> t(R.string.disconnected)
                            s.isSecured -> t(R.string.connected_encrypted)
                            else -> t(R.string.connected_unencrypted)
                        }, Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge)
                    }
                    val missing = t(R.string.unavailable)
                    Text(t(R.string.firmware_software, s.deviceInfo?.firmware ?: missing,
                        s.deviceInfo?.software ?: missing))
                    val version = s.protocolVersion?.run { t(R.string.protocol_version, protocolId, major, minor) }
                    Text(t(R.string.sparta_version, version ?: missing))
                    Text(s.statusMessage, style = MaterialTheme.typography.titleMedium)
                    if (s.isBusy && s.showSyncProgress) {
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (s.pairingHintVisible) item { Panel(colors.tertiaryContainer) { Text(t(R.string.pairing_hint)) } }
        item {
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = gap) {
                Metric(t(R.string.battery_voltage), s.latestBattery?.voltageMv, t(R.string.unit_mv), t(R.string.battery_level, s.latestBattery?.eByte ?: t(R.string.unavailable)))
                Metric(t(R.string.activity_ticks), s.storedTicks.size.takeIf { it > 0 }, t(R.string.unit_records), t(R.string.saved_activity))
            }
        }
        item {
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = gap) {
                Metric(t(R.string.heart_rate), bpm, t(R.string.unit_bpm), if (bpm == null) t(R.string.heart_rate_pending) else t(R.string.latest_reading))
                Metric(t(R.string.epochs), s.storedEpochs.size.takeIf { it > 0 }, t(R.string.unit_records), t(R.string.saved_intervals))
            }
        }
        item {
            Actions(t(R.string.connect_and_sync), t(R.string.sync_clock), connect, vm::syncClockNow, !s.isBusy, ready)
            Actions(t(R.string.test_vibration), t(R.string.check_heart_rate), { vm.sendBuzz() }, vm::measureHeartRate, ready, ready)
            if (connected) OutlinedButton(vm::disconnect, Modifier.fillMaxWidth(), shape = pill) {
                Text(t(R.string.disconnect))
            }
        }
    }
}

@Composable
private fun RowScope.Metric(label: String, value: Int?, unit: String, detail: String) {
    Panel(modifier = Modifier.weight(1f).fillMaxHeight()) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text(value?.toString() ?: t(R.string.unavailable), style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary)
        Text(unit, style = MaterialTheme.typography.labelLarge)
        Text(detail, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Devices(
    s: Up3UiState, vm: Up3ViewModel, address: String?, scan: () -> Unit, select: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var hex by remember(address) { mutableStateOf("") }
    var step by remember(s.connectedAddress) { mutableIntStateOf(0) }
    val canEdit = !s.isBusy && address != null
    val valid = hex.length == 32 && hex.all { it in "0123456789abcdefABCDEF" }
    LazyColumn(contentPadding = inset, verticalArrangement = gap) {
        item {
            Button(scan, Modifier.fillMaxWidth(), enabled = !s.isBusy && !s.isScanning, shape = pill) {
                if (s.isScanning) LoadingIndicator(modifier = Modifier.size(24.dp))
                Text(if (s.isScanning) t(R.string.scanning) else t(R.string.scan_for_up3))
            }
            Text(s.statusMessage, Modifier.padding(top = 8.dp))
        }
        item {
            Panel(colors.tertiaryContainer) {
                Text(t(R.string.pairing_tip), style = MaterialTheme.typography.titleMedium)
                Text(if (s.pairingHintVisible) t(R.string.pairing_hint) else t(R.string.pairing_instructions))
            }
        }
        items(s.discoveredDevices) { d ->
            val sparta = d.isSparta || d.name.contains("UP3", ignoreCase = true)
            Panel(if (sparta) colors.primaryContainer else colors.surfaceContainerLow) {
                Text(d.name.ifBlank { t(R.string.unnamed_device) }, style = MaterialTheme.typography.titleLarge)
                Text(t(R.string.device_signal, d.address, d.rssi))
                if (sparta) Text(t(R.string.sparta_device))
                if (sparta) {
                    Button({
                        select(d.address)
                        vm.connectAndSync(d.address)
                    }, Modifier.fillMaxWidth(), enabled = !s.isBusy, shape = pill) { Text(t(R.string.connect)) }
                    FilledTonalButton({
                        select(d.address)
                        vm.pairNewBand(d.address)
                    }, Modifier.fillMaxWidth(), enabled = !s.isBusy, shape = pill) {
                        Text(t(R.string.pair_new_key))
                    }
                    if (s.connectedAddress == null) {
                        TextButton({ select(d.address) }, enabled = !s.isBusy && d.address != address) {
                            Text(if (address == d.address) t(R.string.key_device_selected) else t(R.string.manage_device_keys))
                        }
                    }
                }
            }
        }
        item {
            Panel {
                Text(t(R.string.local_keys), style = MaterialTheme.typography.titleLarge)
                Text(address ?: t(R.string.select_band_first))
                Text(t(R.string.key_fingerprint, s.keyFingerprint ?: t(R.string.unavailable)))
                OutlinedTextField(
                    value = hex, onValueChange = { hex = it.trim() },
                    modifier = Modifier.fillMaxWidth(), enabled = canEdit,
                    label = { Text(t(R.string.key_input_label)) },
                    singleLine = true, isError = hex.isNotEmpty() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                )
                Actions(t(R.string.import_key), t(R.string.clear_key), {
                    address?.let { vm.importKeyHex(it, hex) }
                    hex = ""
                }, {
                    address?.let { vm.clearSavedKey(it) }
                    hex = ""
                }, canEdit && valid, canEdit)
            }
        }
        item {
            Panel(colors.errorContainer) {
                Text(t(R.string.unpair_warning_title), style = MaterialTheme.typography.titleLarge)
                Text(t(R.string.unpair_command), fontFamily = FontFamily.Monospace)
                Text(t(R.string.unpair_warning))
                Button({ step = 1 }, enabled = s.connectedAddress != null && !s.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error), shape = pill) {
                    Text(t(R.string.unpair_band))
                }
            }
        }
    }
    val target = s.connectedAddress
    if (step > 0 && target != null) {
        AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text(if (step == 1) t(R.string.unpair_title) else t(R.string.unpair_delete_title)) },
            text = {
                Text(t(if (step == 1) R.string.unpair_check_address else R.string.unpair_confirmation, target))
            },
            dismissButton = { TextButton({ step = 0 }) { Text(t(R.string.cancel)) } },
            confirmButton = {
                TextButton({
                    if (step == 1) step = 2
                    else {
                        step = 0
                        vm.unpairBand(target, confirm = true)
                    }
                }, enabled = !s.isBusy) {
                    Text(if (step == 1) t(R.string.continue_action) else t(R.string.confirm_unpairing), color = colors.error)
                }
            },
        )
    }
}

@Composable
private fun Records(s: Up3UiState, json: () -> Unit, csv: () -> Unit) {
    var category by rememberSaveable { mutableIntStateOf(0) }
    val rows = when (category) {
        0 -> s.storedBattery
        1 -> s.storedEpochs
        2 -> s.storedTicks
        else -> s.storedHeartRates
    }
    Column(Modifier.padding(inset), gap) {
        Actions(t(R.string.export_json), t(R.string.export_csv), json, csv)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            categories.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = category == i, onClick = { category = i },
                    shape = SegmentedButtonDefaults.itemShape(i, categories.size),
                    icon = {},
                ) { Text(t(label)) }
            }
        }
        key(category) {
            LazyColumn(verticalArrangement = gap) {
                if (rows.isEmpty()) item { Text(t(R.string.records_empty)) }
                items(rows.asReversed()) { row ->
                    Panel {
                        Text(timestamp(LocalLocalizedContext.current, row), style = MaterialTheme.typography.labelLarge)
                        Text(summary(category, row), style = MaterialTheme.typography.titleMedium)
                        Text(row["address"]?.toString() ?: t(R.string.unavailable), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

private fun timestamp(context: Context, row: ExportRow): String {
    val millis = (row["recorded_at"] as? Number)?.toLong() ?: return context.getString(R.string.unavailable)
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateFormat)
}

@Composable
private fun summary(category: Int, row: ExportRow): String {
    val missing = t(R.string.unavailable)
    fun field(name: String) = row[name]?.toString() ?: missing
    return when (category) {
        0 -> t(R.string.record_battery, field("voltage_mv"), field("e_byte"))
        1 -> t(R.string.record_epoch, field("field_d"), field("field_e"), field("field_f"))
        2 -> t(R.string.record_tick, field("epoch"), field("duration_sec"), field("data_type"), field("summary_json"))
        else -> if (row["valid"] == true || (row["valid"] as? Number)?.toInt() == 1)
            t(R.string.record_heart_rate, field("bpm")) else t(R.string.record_heart_rate_pending)
    }
}

// Only known event names and numeric timestamps may reach the screen or clipboard.
private fun logLine(context: Context, row: ExportRow): String {
    val event = ProtocolEvent.entries.firstOrNull { it.name == row["message"] }
    return context.getString(R.string.log_line, timestamp(context, row), event?.name ?: context.getString(R.string.redacted))
}

@Suppress("DEPRECATION")
@Composable
private fun Logs(rows: List<ExportRow>, clear: () -> Unit) {
    val context = LocalLocalizedContext.current
    val clipboard = LocalClipboardManager.current
    Column(Modifier.padding(inset), gap) {
        Actions(t(R.string.copy_logs), t(R.string.clear_logs), {
            clipboard.setText(AnnotatedString(rows.asReversed().joinToString("\n") { logLine(context, it) }))
        }, clear, rows.isNotEmpty(), rows.isNotEmpty())
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rows.isEmpty()) item { Text(t(R.string.logs_empty)) }
            items(rows.asReversed()) { row ->
                Panel {
                    Text(logLine(context, row), fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Settings(s: Up3UiState, onSelectLanguage: (AppLanguage) -> Unit) {
    LazyColumn(contentPadding = inset, verticalArrangement = gap) {
        item {
            Panel {
                Text(t(R.string.settings_language), style = MaterialTheme.typography.titleLarge)
                Text(t(R.string.language_description))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AppLanguage.entries.forEachIndexed { index, language ->
                        val label = when (language) {
                            AppLanguage.SYSTEM -> R.string.language_system
                            AppLanguage.EN -> R.string.language_english
                            AppLanguage.ZH -> R.string.language_chinese
                        }
                        SegmentedButton(
                            selected = s.language == language,
                            onClick = { onSelectLanguage(language) },
                            shape = SegmentedButtonDefaults.itemShape(index, AppLanguage.entries.size),
                            icon = {},
                        ) { Text(t(label)) }
                    }
                }
            }
        }
        item {
            Panel {
                Text(t(R.string.settings_about), style = MaterialTheme.typography.titleLarge)
                Text(t(R.string.about_version), style = MaterialTheme.typography.titleMedium)
                Text(t(R.string.about_privacy))
            }
        }
    }
}
