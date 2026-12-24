package com.up3local.app.ui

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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.up3local.app.data.ExportRow
import com.up3local.app.data.ProtocolEvent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val tabs = listOf("概览", "设备", "记录", "日志")
private val categories = listOf("电量", "Epoch", "Tick", "心率")
private val pill = RoundedCornerShape(50)
private val gap = Arrangement.spacedBy(12.dp)
private val inset = PaddingValues(16.dp)
private const val hint = "三灯循环时请长按手环表面，直到长振动完成配对"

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
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, title ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { TabIcon(i) },
                        label = { Text(title) },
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
            Text(tabs[tab], Modifier.padding(start = 20.dp, top = 12.dp),
                style = MaterialTheme.typography.headlineLarge)
            state.errorMessage?.let { error ->
                Panel(MaterialTheme.colorScheme.errorContainer, Modifier.padding(inset)) {
                    Text(error)
                    TextButton(onClick = viewModel::clearError) { Text("关闭") }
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
            else -> repeat(3) {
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
                        Text("UP3", style = MaterialTheme.typography.displayMedium)
                        if (s.isBusy || s.isScanning) LoadingIndicator()
                    }
                    Surface(shape = pill, color = colors.primary) {
                        Text(when {
                            !connected -> "未连接"
                            s.isSecured -> "已连接 · 已加密"
                            else -> "已连接 · 未加密"
                        }, Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge)
                    }
                    Text("FW  ${s.deviceInfo?.firmware ?: "--"}    SW  ${s.deviceInfo?.software ?: "--"}")
                    val version = s.protocolVersion?.run { "$protocolId/$major/$minor" }
                    Text("Sparta  ${version ?: "--"}")
                    Text(s.statusMessage, style = MaterialTheme.typography.titleMedium)
                    if (s.isBusy && s.statusMessage in listOf("正在同步数据", "正在连接并同步", "正在同步时间")) {
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (s.pairingHintVisible) item { Panel(colors.tertiaryContainer) { Text(hint) } }
        item {
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = gap) {
                Metric("电量电压", s.latestBattery?.voltageMv, "mV", "eByte  ${s.latestBattery?.eByte ?: "--"}")
                Metric("活动与 Tick", s.storedTicks.size.takeIf { it > 0 }, "条", "本地活动记录")
            }
        }
        item {
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = gap) {
                Metric("心率", bpm, "次/分", if (bpm == null) "未佩戴/待测量" else "最近一次测量")
                Metric("Epoch 记录", s.storedEpochs.size.takeIf { it > 0 }, "条", "本地时间段")
            }
        }
        item {
            Actions("连接同步", "同步时间", connect, vm::syncClockNow, !s.isBusy, ready)
            Actions("短振测试", "测心率", { vm.sendBuzz() }, vm::measureHeartRate, ready, ready)
            if (connected) OutlinedButton(vm::disconnect, Modifier.fillMaxWidth(), shape = pill) {
                Text("断开")
            }
        }
    }
}

@Composable
private fun RowScope.Metric(label: String, value: Int?, unit: String, detail: String) {
    Panel(modifier = Modifier.weight(1f).fillMaxHeight()) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text(value?.toString() ?: "--", style = MaterialTheme.typography.displaySmall,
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
                Text(if (s.isScanning) "正在扫描…" else "扫描 UP3")
            }
            Text(s.statusMessage, Modifier.padding(top = 8.dp))
        }
        item {
            Panel(colors.tertiaryContainer) {
                Text("配对提示", style = MaterialTheme.typography.titleMedium)
                Text(if (s.pairingHintVisible) hint else "若手环已绑定旧手机，解绑后看到三灯循环时请长按直到长振动")
            }
        }
        items(s.discoveredDevices) { d ->
            val sparta = d.isSparta || d.name.contains("UP3", ignoreCase = true)
            Panel(if (sparta) colors.primaryContainer else colors.surfaceContainerLow) {
                Text(d.name.ifBlank { "未命名设备" }, style = MaterialTheme.typography.titleLarge)
                Text("${d.address}  ·  ${d.rssi} dBm")
                if (sparta) Text("Sparta · 151c1000 / UP3")
                if (sparta) {
                    Button({
                        select(d.address)
                        vm.connectAndSync(d.address)
                    }, Modifier.fillMaxWidth(), enabled = !s.isBusy, shape = pill) { Text("连接") }
                    FilledTonalButton({
                        select(d.address)
                        vm.pairNewBand(d.address)
                    }, Modifier.fillMaxWidth(), enabled = !s.isBusy, shape = pill) {
                        Text("配对新密钥 (0x03)")
                    }
                    if (s.connectedAddress == null) {
                        TextButton({ select(d.address) }, enabled = !s.isBusy && d.address != address) {
                            Text(if (address == d.address) "已选作密钥管理对象" else "选择此设备管理密钥")
                        }
                    }
                }
            }
        }
        item {
            Panel {
                Text("本地密钥管理", style = MaterialTheme.typography.titleLarge)
                Text(address ?: "请先扫描并选择手环")
                Text("最近读取的密钥指纹  ${s.keyFingerprint ?: "--"}")
                OutlinedTextField(
                    value = hex, onValueChange = { hex = it.trim() },
                    modifier = Modifier.fillMaxWidth(), enabled = canEdit,
                    label = { Text("32 位十六进制密钥") },
                    singleLine = true, isError = hex.isNotEmpty() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                )
                Actions("导入密钥", "清除密钥", {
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
                Text("危险操作：解绑设备", style = MaterialTheme.typography.titleLarge)
                Text("151c0002 = 0x01", fontFamily = FontFamily.Monospace)
                Text("解绑会清除本地密钥。需要重新配对才能再次同步。")
                Button({ step = 1 }, enabled = s.connectedAddress != null && !s.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error), shape = pill) {
                    Text("解绑设备")
                }
            }
        }
    }
    val target = s.connectedAddress
    if (step > 0 && target != null) {
        AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text(if (step == 1) "解绑这只手环？" else "确认解绑并清除密钥？") },
            text = {
                Text(if (step == 1) "请核对当前连接的设备地址：$target"
                    else "将向 $target 发送解绑指令。成功后连接会断开，本地密钥将被删除。")
            },
            dismissButton = { TextButton({ step = 0 }) { Text("取消") } },
            confirmButton = {
                TextButton({
                    if (step == 1) step = 2
                    else {
                        step = 0
                        vm.unpairBand(target, confirm = true)
                    }
                }, enabled = !s.isBusy) {
                    Text(if (step == 1) "继续" else "确认解绑", color = colors.error)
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
        Actions("导出 JSON", "导出 CSV", json, csv)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            categories.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = category == i, onClick = { category = i },
                    shape = SegmentedButtonDefaults.itemShape(i, categories.size),
                    icon = {},
                ) { Text(label) }
            }
        }
        key(category) {
            LazyColumn(verticalArrangement = gap) {
                if (rows.isEmpty()) item { Text("暂无本地数据，连接手环同步后显示") }
                items(rows.asReversed()) { row ->
                    Panel {
                        Text(timestamp(row), style = MaterialTheme.typography.labelLarge)
                        Text(summary(category, row), style = MaterialTheme.typography.titleMedium)
                        Text(row["address"]?.toString() ?: "--", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

private fun timestamp(row: ExportRow): String {
    val millis = (row["recorded_at"] as? Number)?.toLong() ?: return "--"
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateFormat)
}

private fun summary(category: Int, row: ExportRow): String {
    fun field(name: String) = row[name]?.toString() ?: "--"
    return when (category) {
        0 -> "${field("voltage_mv")} mV  ·  eByte ${field("e_byte")}"
        1 -> "D ${field("field_d")}  ·  E ${field("field_e")}  ·  F ${field("field_f")}"
        2 -> "Epoch ${field("epoch")}  ·  ${field("duration_sec")} 秒  ·  类型 ${field("data_type")}\n${field("summary_json")}"
        else -> if (row["valid"] == true || (row["valid"] as? Number)?.toInt() == 1)
            "${field("bpm")} 次/分" else "--  未佩戴/待测量"
    }
}

// Only known event names and numeric timestamps may reach the screen or clipboard.
private fun logLine(row: ExportRow): String {
    val event = ProtocolEvent.entries.firstOrNull { it.name == row["message"] }
    return "${timestamp(row)}  ${event?.name ?: "[已隐藏]"}"
}

@Suppress("DEPRECATION")
@Composable
private fun Logs(rows: List<ExportRow>, clear: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.padding(inset), gap) {
        Actions("复制日志", "清空", {
            clipboard.setText(AnnotatedString(rows.asReversed().joinToString("\n", transform = ::logLine)))
        }, clear, rows.isNotEmpty(), rows.isNotEmpty())
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rows.isEmpty()) item { Text("暂无协议日志") }
            items(rows.asReversed()) { row ->
                Panel {
                    Text(logLine(row), fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
