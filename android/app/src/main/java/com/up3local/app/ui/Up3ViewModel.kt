package com.up3local.app.ui

import android.app.Application
import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.up3local.app.R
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
    val language: AppLanguage = AppLanguage.SYSTEM,
    val showSyncProgress: Boolean = false,
    val statusMessage: String = "",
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
    private val languageStore = LanguageStore(application)
    private val initialLanguage = languageStore.load()
    private val state = MutableStateFlow(
        Up3UiState(
            language = initialLanguage,
            statusMessage = application.withAppLanguage(initialLanguage).getString(R.string.waiting_for_band),
        )
    )
    val uiState: StateFlow<Up3UiState> = state.asStateFlow()

    private val operations = Mutex()
    private val storage = Mutex()
    private var scanJob: Job? = null
    private var batteryJob: Job? = null
    private var activeJob: Job? = null

    private fun localizedContext(): Context = getApplication<Application>().withAppLanguage(state.value.language)

    private fun str(@StringRes id: Int, vararg args: Any): String = localizedContext().getString(id, *args)

    fun setLanguage(language: AppLanguage) {
        languageStore.save(language)
        val waiting = getApplication<Application>().withAppLanguage(language).getString(R.string.waiting_for_band)
        state.update {
            if (!it.isBusy && it.errorMessage == null && it.connectedAddress == null) {
                it.copy(language = language, statusMessage = waiting)
            } else {
                it.copy(language = language)
            }
        }
    }

    init {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                safely(R.string.loading_records) { reload() }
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

    private suspend fun safely(@StringRes action: Int, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            val message = when (e) {
                is SecurityException -> str(R.string.bluetooth_access_required)
                is UiFailure -> e.reason
                else -> {
                    val detail = e.message?.takeUnless { it.isBlank() }
                        ?.replace(Regex("[0-9a-fA-F]{32,}"), str(R.string.redacted))?.take(60)
                    str(R.string.action_failed, str(action), e.javaClass.simpleName,
                        detail?.let { str(R.string.error_detail, it) }.orEmpty())
                }
            }
            state.update { it.copy(statusMessage = message, errorMessage = message) }
            runCatching { reload { insertLog(ProtocolEvent.FAILED) } }
        }
    }

    private class UiFailure(val reason: String) : Exception()

    private fun perform(
        @StringRes action: Int,
        @StringRes success: Int,
        showSyncProgress: Boolean = false,
        block: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            operations.withLock {
                activeJob = coroutineContext.job
                try {
                    scanJob?.cancelAndJoin()
                    state.update { it.copy(isBusy = true, showSyncProgress = showSyncProgress,
                        statusMessage = str(action), errorMessage = null) }
                    safely(action) {
                        block()
                        state.update { if (it.errorMessage == null) it.copy(statusMessage = str(success)) else it }
                    }
                } finally {
                    activeJob = null
                    state.update { it.copy(isBusy = false, showSyncProgress = false, pairingHintVisible = false) }
                }
            }
        }
    }

    fun startScan() {
        if (scanJob?.isActive == true || activeJob != null) return
        scanJob = viewModelScope.launch {
            state.update {
                it.copy(isScanning = true, discoveredDevices = emptyList(),
                    statusMessage = str(R.string.scanning_for_bands), errorMessage = null)
            }
            try {
                safely(R.string.scan_action) {
                    client.scan().collect { devices ->
                        state.update { it.copy(discoveredDevices = devices) }
                    }
                    reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
                    state.update { it.copy(statusMessage = str(R.string.scan_complete, it.discoveredDevices.size)) }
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
        perform(R.string.connecting_and_syncing, R.string.sync_complete, showSyncProgress = true) { connect(address.uppercase(), false) }

    fun pairNewBand(address: String) =
        perform(R.string.pairing, R.string.pairing_complete) { connect(address.uppercase(), true) }

    private suspend fun connect(address: String, pair: Boolean) {
        val key = withContext(Dispatchers.IO) { vault.loadKey(address) }
        if (!pair && key == null) {
            updateKey(address)
            throw UiFailure(str(R.string.key_missing))
        }
        if (pair && key != null) {
            updateKey(address)
            throw UiFailure(str(R.string.key_already_saved))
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
            state.update { it.copy(pairingHintVisible = true, statusMessage = str(R.string.pairing_status)) }
        }
        val session = try {
            client.connectAndHandshake(address, existingKey = key, allowKeyExchange = pair) { generated ->
                vault.saveKey(address, generated)
                state.update { it.copy(pairingHintVisible = false, statusMessage = str(R.string.verifying_band)) }
            }
        } finally {
            // Enrollment can succeed even if the subsequent challenge fails.
            if (pair) updateKey(address)
        }
        state.update {
            it.copy(connectedAddress = session.address, deviceInfo = session.deviceInfo,
                protocolVersion = session.version, isSecured = session.secured, statusMessage = str(R.string.syncing_data))
        }
        batteryJob = viewModelScope.launch {
            client.latestBattery.filterNotNull().collect { reading ->
                state.update { it.copy(latestBattery = reading) }
                safely(R.string.saving_battery) { reload { insertBattery(address, reading) } }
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
        perform(R.string.disconnecting, R.string.disconnected) {
            try {
                client.disconnect()
            } finally {
                resetSession()
            }
            reload { insertLog(ProtocolEvent.DISCONNECTED) }
        }
    }

    private fun connected() = state.value.connectedAddress ?: throw UiFailure(str(R.string.connect_first))

    private suspend fun <T> request(block: suspend SpartaBleClient.() -> T): T {
        connected()
        return try {
            client.block()
        } catch (e: Exception) {
            if (!client.isConnected) resetSession(keepReadings = true)
            throw e
        }
    }

    fun refreshTelemetry() = perform(R.string.syncing_data, R.string.sync_complete, showSyncProgress = true) { telemetry(connected()) }

    private suspend fun telemetry(address: String) {
        safely(R.string.reading_epochs) {
            val entries = request { queryEpochs() }.entries
            state.update { it.copy(epochs = entries) }
            reload { entries.forEach { insertEpoch(address, it) } }
        }
        if (!client.isConnected) return
        safely(R.string.reading_ticks) {
            val records = request { replayRecords(0L, Instant.now().epochSecond) }
            state.update { it.copy(ticks = records) }
            reload { records.forEach { insertTick(address, it) } }
        }
        if (client.isConnected) safely(R.string.reading_heart_rate) { readHeartRate(address) }
    }

    private suspend fun readHeartRate(address: String) {
        val reading = request { queryHeartRate() }
        state.update { it.copy(latestHeartRate = reading) }
        reload {
            insertHeartRate(address, reading)
            insertLog(ProtocolEvent.REQUEST_COMPLETE)
        }
    }

    fun measureHeartRate() = perform(R.string.reading_heart_rate, R.string.heart_rate_complete) { readHeartRate(connected()) }

    fun syncClockNow() = perform(R.string.syncing_clock, R.string.clock_synced, showSyncProgress = true) {
        val now = Instant.now()
        val offset = ZoneId.systemDefault().rules.getOffset(now).totalSeconds
        request { syncDateTime(ControlDateTime.utc(now).copy(tzOffsetSec = offset)) }
        reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
    }

    fun sendBuzz(longBuzz: Boolean = false) = perform(R.string.sending_vibration, R.string.vibration_sent) {
        request { sendAlert(if (longBuzz) AlertType.LONG_BUZZ else AlertType.SHORT_BUZZ) }
        reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
    }

    fun importKeyHex(address: String, hex: String) = perform(R.string.importing_key, R.string.key_saved) {
        withContext(Dispatchers.IO) { vault.importHexKey(address, hex) }
        updateKey(address.uppercase())
        reload { insertLog(ProtocolEvent.KEY_SAVED) }
    }

    fun clearSavedKey(address: String) = perform(R.string.clearing_key, R.string.key_cleared) {
        withContext(Dispatchers.IO) { vault.clearKey(address) }
        updateKey(address.uppercase())
        reload { insertLog(ProtocolEvent.REQUEST_COMPLETE) }
    }

    fun unpairBand(address: String, confirm: Boolean) = perform(R.string.unpairing_band, R.string.band_unpaired) {
        if (!confirm) throw UiFailure(str(R.string.unpair_confirmation_required))
        if (!connected().equals(address, ignoreCase = true)) throw UiFailure(str(R.string.band_mismatch))
        request { unpairBand(confirm) }
        resetSession()
        withContext(Dispatchers.IO) { vault.clearKey(address) }
        updateKey(address.uppercase())
        reload { insertLog(ProtocolEvent.DISCONNECTED) }
    }

    fun clearLogs() {
        viewModelScope.launch {
            safely(R.string.clearing_logs) {
                reload { clear(Table.PROTOCOL_LOGS) }
                state.update { it.copy(statusMessage = str(R.string.logs_cleared)) }
            }
        }
    }

    fun clearError() {
        viewModelScope.launch { state.update { it.copy(errorMessage = null) } }
    }

    fun appendLog(msg: String) {
        viewModelScope.launch {
            val event = ProtocolEvent.entries.firstOrNull { it.name == msg } ?: return@launch
            safely(R.string.saving_logs) { reload { insertLog(event) } }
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
