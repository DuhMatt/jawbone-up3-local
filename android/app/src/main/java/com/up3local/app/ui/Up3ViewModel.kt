package com.up3local.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.up3local.app.data.*
import com.up3local.app.sparta.*
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Up3UiState(
    val isScanning: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String = "等待连接手环",
    val errorMessage: String? = null,
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val connectedAddress: String? = null,
    val deviceInfo: DeviceInfo? = null,
    val protocolVersion: ProtocolVersion? = null,
    val isSecured: Boolean = false,
    val hasSavedKey: Boolean = false,
    val keyFingerprint: String? = null,
    val latestBattery: BatteryReading? = null,
    val latestHeartRate: HeartRateResponse? = null,
    val epochs: List<EpochEntry> = emptyList(),
    val ticks: List<TickRecord> = emptyList(),
    val storedBattery: List<ExportRow> = emptyList(),
    val storedEpochs: List<ExportRow> = emptyList(),
    val storedTicks: List<ExportRow> = emptyList(),
    val storedHeartRates: List<ExportRow> = emptyList(),
    val logs: List<ExportRow> = emptyList(),
    val pairingHintVisible: Boolean = false,
)

class Up3ViewModel(application: Application) : AndroidViewModel(application) {
    private val client = SpartaBleClient(application)
    private val vault = KeyVault(application)
    private val db = Up3DatabaseHelper(application)
    private val state = MutableStateFlow(Up3UiState())
    val uiState: StateFlow<Up3UiState> = state.asStateFlow()

    private val operations = Mutex()
    private val storage = Mutex()
    private var scanJob: Job? = null
    private var batteryJob: Job? = null
    private var activeJob: Job? = null

    init {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                safely("读取本地记录") { reload() }
                awaitCancellation()
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    operations.withLock {
                        runCatching { client.disconnect() }
                        storage.withLock { db.close() }
                    }
                }
            }
        }
    }

    // Publish one consistent snapshot per committed batch, including log writes.
    private suspend fun reload(write: (Up3DatabaseHelper.() -> Unit)? = null) =
        withContext(Dispatchers.IO) {
            storage.withLock {
                if (write != null) {
                    val sql = db.writableDatabase
                    sql.beginTransaction()
                    try {
                        write.invoke(db)
                        sql.setTransactionSuccessful()
                    } finally {
                        sql.endTransaction()
                    }
                }
                val battery = db.list(Table.BATTERY_READINGS)
                val epochs = db.list(Table.EPOCHS)
                val ticks = db.list(Table.TICK_RECORDS)
                val rates = db.list(Table.HEART_RATE_READINGS)
                val logs = db.list(Table.PROTOCOL_LOGS)
                state.update {
                    it.copy(storedBattery = battery, storedEpochs = epochs, storedTicks = ticks,
                        storedHeartRates = rates, logs = logs)
                }
            }
        }

    private suspend fun safely(action: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            val message = when (e) {
                is SecurityException -> "请授予蓝牙权限后重试"
                is UiFailure -> e.reason
                else -> {
                    val detail = e.message?.takeUnless { it.isBlank() }
                        ?.replace(Regex("[0-9a-fA-F]{32,}"), "[已隐藏]")?.take(60)
                    "${action}失败：${e.javaClass.simpleName}" + (detail?.let { " ($it)" } ?: "")
                }
            }
            state.update { it.copy(statusMessage = message, errorMessage = message) }
            runCatching { reload { insertLog(ProtocolEvent.FAILED) } }
        }
    }

    private class UiFailure(val reason: String) : Exception()

    private fun perform(action: String, success: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            operations.withLock {
                activeJob = coroutineContext.job
                try {
                    scanJob?.cancelAndJoin()
                    state.update { it.copy(isBusy = true, statusMessage = "正在$action", errorMessage = null) }
                    safely(action) {
                        block()
                        state.update { if (it.errorMessage == null) it.copy(statusMessage = success) else it }
                    }
                } finally {
                    activeJob = null
                    state.update { it.copy(isBusy = false, pairingHintVisible = false) }
                }
            }
        }
    }

    fun startScan() {
        if (scanJob?.isActive == true || activeJob != null) return
        scanJob = viewModelScope.launch {
            state.update {
                it.copy(isScanning = true, discoveredDevices = emptyList(),
                    statusMessage = "正在扫描附近的手环", errorMessage = null)
            }
            try {
                safely("扫描") {
                    client.scan().collect { devices ->
                        state.update { it.copy(discoveredDevices = devices) }
                    }
                    reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
                    state.update { it.copy(statusMessage = "扫描完成，发现 ${it.discoveredDevices.size} 台设备") }
                }
            } finally {
                state.update { it.copy(isScanning = false) }
            }
        }
    }

    private fun resetSession(keepReadings: Boolean = false) {
        batteryJob?.cancel()
        batteryJob = null
        state.update {
            it.copy(connectedAddress = null, deviceInfo = null, protocolVersion = null,
                isSecured = false, latestBattery = if (keepReadings) it.latestBattery else null,
                latestHeartRate = null, epochs = if (keepReadings) it.epochs else emptyList(),
                ticks = if (keepReadings) it.ticks else emptyList(), pairingHintVisible = false)
        }
    }

    private suspend fun updateKey(address: String) = withContext(Dispatchers.IO) {
        val fingerprint = vault.maskedFingerprint(address)
        state.update {
            if (it.connectedAddress != null && it.connectedAddress != address) it
            else it.copy(hasSavedKey = fingerprint != null, keyFingerprint = fingerprint)
        }
    }

    fun connectAndSync(address: String) =
        perform("连接并同步", "同步完成") { connect(address.uppercase(), false) }

    fun pairNewBand(address: String) =
        perform("配对", "配对并同步完成") { connect(address.uppercase(), true) }

    private suspend fun connect(address: String, pair: Boolean) {
        val key = withContext(Dispatchers.IO) { vault.loadKey(address) }
        if (!pair && key == null) {
            updateKey(address)
            throw UiFailure("未找到密钥，请先导入密钥或配对新手环")
        }
        if (pair && key != null) {
            updateKey(address)
            throw UiFailure("已有保存的密钥，请使用连接并同步")
        }
        if (state.value.connectedAddress != null) {
            try {
                client.disconnect()
            } finally {
                resetSession()
            }
        }
        updateKey(address)
        if (pair) {
            state.update { it.copy(pairingHintVisible = true, statusMessage = "三灯循环时请长按手环直到长振动") }
        }
        val session = try {
            client.connectAndHandshake(address, existingKey = key, allowKeyExchange = pair) { generated ->
                vault.saveKey(address, generated)
                state.update { it.copy(pairingHintVisible = false, statusMessage = "正在验证手环") }
            }
        } finally {
            // Enrollment can succeed even if the subsequent challenge fails.
            if (pair) updateKey(address)
        }
        state.update {
            it.copy(connectedAddress = session.address, deviceInfo = session.deviceInfo,
                protocolVersion = session.version, isSecured = session.secured, statusMessage = "正在同步数据")
        }
        batteryJob = viewModelScope.launch {
            client.latestBattery.filterNotNull().collect { reading ->
                state.update { it.copy(latestBattery = reading) }
                safely("保存电量") { reload { insertBattery(address, reading) } }
            }
        }
        reload {
            insertLog(ProtocolEvent.CONNECTED)
            if (session.keyExchanged) insertLog(ProtocolEvent.KEY_SAVED)
            insertLog(ProtocolEvent.SECURED)
        }
        telemetry(address)
    }

    fun disconnect() {
        activeJob?.cancel()
        perform("断开连接", "已断开连接") {
            try {
                client.disconnect()
            } finally {
                resetSession()
            }
            reload { insertLog(ProtocolEvent.DISCONNECTED) }
        }
    }

    private fun connected() = state.value.connectedAddress ?: throw UiFailure("请先连接手环")

    private suspend fun <T> request(block: suspend SpartaBleClient.() -> T): T {
        connected()
        return try {
            client.block()
        } catch (e: Exception) {
            if (!client.isConnected) resetSession(keepReadings = true)
            throw e
        }
    }

    fun refreshTelemetry() = perform("同步数据", "同步完成") { telemetry(connected()) }

    private suspend fun telemetry(address: String) {
        safely("读取 Epoch") {
            val entries = request { queryEpochs() }.entries
            state.update { it.copy(epochs = entries) }
            reload { entries.forEach { insertEpoch(address, it) } }
        }
        if (!client.isConnected) return
        safely("读取 Tick") {
            val records = request { replayRecords(0L, Instant.now().epochSecond) }
            state.update { it.copy(ticks = records) }
            reload { records.forEach { insertTick(address, it) } }
        }
        if (client.isConnected) safely("读取心率") { readHeartRate(address) }
    }

    private suspend fun readHeartRate(address: String) {
        val reading = request { queryHeartRate() }
        state.update { it.copy(latestHeartRate = reading) }
        reload {
            insertHeartRate(address, reading)
            insertLog(ProtocolEvent.REQUEST_COMPLETE)
        }
    }

    fun measureHeartRate() = perform("读取心率", "心率查询完成") { readHeartRate(connected()) }

    fun syncClockNow() = perform("同步时间", "时间已同步") {
        val now = Instant.now()
        val offset = ZoneId.systemDefault().rules.getOffset(now).totalSeconds
        request { syncDateTime(ControlDateTime.utc(now).copy(tzOffsetSec = offset)) }
        reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
    }

    fun sendBuzz(longBuzz: Boolean = false) = perform("发送振动指令", "振动指令已发送") {
        request { sendAlert(if (longBuzz) AlertType.LONG_BUZZ else AlertType.SHORT_BUZZ) }
        reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
    }

    fun importKeyHex(address: String, hex: String) = perform("导入密钥", "密钥已保存") {
        withContext(Dispatchers.IO) { vault.importHexKey(address, hex) }
        updateKey(address.uppercase())
        reload { insertLog(ProtocolEvent.KEY_SAVED) }
    }

    fun clearSavedKey(address: String) = perform("清除本地密钥", "本地密钥已清除") {
        withContext(Dispatchers.IO) { vault.clearKey(address) }
        updateKey(address.uppercase())
        reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
    }

    fun unpairBand(address: String, confirm: Boolean) = perform("解除配对", "已解除配对") {
        if (!confirm) throw UiFailure("请先确认解除配对")
        if (!connected().equals(address, ignoreCase = true)) throw UiFailure("当前连接的手环与所选手环不符")
        request { unpairBand(confirm) }
        resetSession()
        withContext(Dispatchers.IO) { vault.clearKey(address) }
        updateKey(address.uppercase())
        reload { insertLog(ProtocolEvent.DISCONNECTED) }
    }

    fun clearLogs() {
        viewModelScope.launch {
            safely("清空日志") {
                reload { clear(Table.PROTOCOL_LOGS) }
                state.update { it.copy(statusMessage = "日志已清空") }
            }
        }
    }

    fun clearError() {
        viewModelScope.launch { state.update { it.copy(errorMessage = null) } }
    }

    fun appendLog(msg: String) {
        viewModelScope.launch {
            val event = ProtocolEvent.entries.firstOrNull { it.name == msg } ?: return@launch
            safely("保存日志") { reload { insertLog(event) } }
        }
    }

    // Synchronous exports use the last committed snapshot without disk access.
    fun buildJsonExport(): String = with(uiState.value) {
        DataExporter.exportJson(storedBattery, storedEpochs, storedTicks, storedHeartRates)
    }

    fun buildCsvExport(): String = with(uiState.value) {
        DataExporter.exportCsv(storedBattery, storedEpochs, storedTicks, storedHeartRates)
    }
}
