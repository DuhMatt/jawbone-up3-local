package com.up3local.app.sparta

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.ParcelUuid
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID

data class DiscoveredDevice(val name: String, val address: String, val rssi: Int, val isSparta: Boolean)
data class DeviceInfo(
    val model: String?, val serialMasked: String?, val firmware: String?,
    val software: String?, val manufacturer: String?,
)
data class SessionState(
    val address: String, val deviceInfo: DeviceInfo, val version: ProtocolVersion,
    val keyExchanged: Boolean, val secured: Boolean = true,
)
data class SyncSnapshot(
    val version: ProtocolVersion, val battery: BatteryReading?, val epochs: EpochResponse,
    val ticks: List<TickRecord>, val heartRate: HeartRateResponse?,
)

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
class SpartaBleClient(context: Context) {
    private val app = context.applicationContext
    private val adapter get() = checkNotNull(app.getSystemService(BluetoothManager::class.java)?.adapter)
    private val mutex = Mutex()
    private val random = SecureRandom()
    private val events = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val battery = MutableStateFlow<BatteryReading?>(null)
    val logs: SharedFlow<String> = events.asSharedFlow()
    val latestBattery: StateFlow<BatteryReading?> = battery.asStateFlow()
    private var link: Link? = null
    val isConnected: Boolean get() = link?.let { it.connected && it.txStream != null } == true

    fun scan(timeoutMs: Long = 8000L): Flow<List<DiscoveredDevice>> = callbackFlow<List<DiscoveredDevice>> {
        val scanner = checkNotNull(adapter.bluetoothLeScanner) { "Bluetooth unavailable" }
        val devices = mutableMapOf<String, DiscoveredDevice>()
        val callback = object : ScanCallback() {
            override fun onScanFailed(errorCode: Int) {
                close(IOException("Scan failed ($errorCode)"))
            }

            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val address = result.device.address
                val old = devices[address]
                val name = result.scanRecord?.deviceName ?: result.device.name ?: old?.name.orEmpty()
                val sparta = old?.isSparta == true || name.contains("UP3", ignoreCase = true) ||
                    result.scanRecord?.serviceUuids?.contains(ParcelUuid(SpartaUuids.STREAM_SERVICE)) == true
                devices[address] = DiscoveredDevice(name, address, result.rssi, sparta)
                trySend(devices.values.sortedWith(
                    compareByDescending<DiscoveredDevice> { it.isSparta }.thenByDescending { it.rssi }
                ))
            }
        }
        scanner.startScan(callback)
        val timer = launch { delay(timeoutMs); channel.close() }
        awaitClose {
            timer.cancel()
            scanner.stopScan(callback)
        }
    }.conflate()

    private class Disconnected : IOException("Band disconnected")
    private class Pending(
        val op: Int, val counter: Int, val accepted: (ByteArray) -> Unit,
    ) {
        val parts = ByteArrayOutputStream()
        val result = CompletableDeferred<ByteArray>()
    }

    private inner class Link : BluetoothGattCallback() {
        lateinit var gatt: BluetoothGatt
        val completions = Channel<ByteArray>(Channel.UNLIMITED)
        @Volatile var connected = false
        var subscribed = false
        private var sequence = 0
        private var counter = 0xfa
        var txStream: SecuredStream? = null
        var rxStream: SecuredStream? = null
        private var buffer = byteArrayOf()
        private var header: ByteArray? = null
        private var pending: Pending? = null
        private var failure: Throwable? = null

        @Synchronized
        fun fail(cause: Throwable) {
            if (failure != null) return
            failure = cause
            completions.close(cause)
            pending?.result?.completeExceptionally(cause)
            pending = null
        }

        private fun complete(status: Int, value: ByteArray = byteArrayOf()) {
            if (status == BluetoothGatt.GATT_SUCCESS) completions.trySend(value)
            else fail(IOException("GATT operation failed ($status)"))
        }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connected = false
                fail(Disconnected())
                g.close()
            } else if (status != 0 || newState == BluetoothProfile.STATE_CONNECTED) {
                connected = status == 0
                complete(status)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = complete(status)
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) =
            complete(status)
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) =
            complete(status)
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) =
            complete(status, c.value?.copyOf() ?: byteArrayOf())
        override fun onCharacteristicRead(
            g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int,
        ) = complete(status, value.copyOf())

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            c.value?.let { receive(c, it) }
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray,
        ) = receive(c, value)

        private fun take(size: Int): ByteArray {
            val bytes = buffer.copyOf(size)
            buffer = buffer.copyOfRange(size, buffer.size)
            return rxStream?.xor(bytes) ?: bytes
        }

        @Synchronized
        private fun receive(c: BluetoothGattCharacteristic, packet: ByteArray) {
            if (failure != null || c.uuid != SpartaUuids.STREAM_RX || packet.isEmpty()) return
            try {
                buffer += packet.copyOfRange(1, packet.size)
                while (true) {
                    if (header == null && buffer.size < 4) return
                    val h = header ?: take(4).also { header = it }
                    val size = h[3].toInt() and 255
                    if (buffer.size < size) return
                    header = null
                    dispatch(h[0].toInt() and 255, h[1].toInt() and 255, h[2].toInt() and 255, take(size))
                }
            } catch (e: Exception) {
                fail(e)
            }
        }

        private fun dispatch(kind: Int, status: Int, id: Int, bytes: ByteArray) {
            if (kind == 0x84 && status == 0 && bytes.size == 4) {
                battery.value = decodeBatteryReading(bytes)
                return
            }
            val p = pending ?: return
            if (id != p.counter) return
            val direct = (p.op == 0x35 && kind == 0x32) || (p.op == 0xc4 && kind == 0xc4)
            if (!direct && kind !in 0xfc..0xfe) return
            if (status != 0) {
                p.result.completeExceptionally(IOException("Sparta request rejected ($status)"))
            } else {
                if (kind == 0xfd) p.parts.reset()
                p.parts.write(bytes)
                if (kind == 0xfd || kind == 0xfc) return
                val payload = p.parts.toByteArray()
                // Persist enrollment or switch RX before consuming any coalesced frame.
                p.accepted(payload)
                p.result.complete(payload)
            }
            pending = null
        }

        suspend fun operation(start: () -> Boolean): ByteArray {
            check(start()) { "GATT operation did not start" }
            return withTimeout(15_000L) { completions.receive() }
        }

        suspend fun read(id: UUID): String? {
            val c = gatt.getService(SpartaUuids.DIS)?.getCharacteristic(id) ?: return null
            return operation { gatt.readCharacteristic(c) }.decodeToString().trimEnd('\u0000')
        }

        suspend fun indications(enable: Boolean) {
            val rx = checkNotNull(gatt.getService(SpartaUuids.STREAM_SERVICE)
                ?.getCharacteristic(SpartaUuids.STREAM_RX))
            val descriptor = checkNotNull(rx.getDescriptor(SpartaUuids.CCCD))
            if (enable) check(gatt.setCharacteristicNotification(rx, true))
            val value = if (enable) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            check(descriptor.setValue(value))
            operation { gatt.writeDescriptor(descriptor) }
            if (!enable) gatt.setCharacteristicNotification(rx, false)
            subscribed = enable
        }

        suspend fun write(id: UUID, data: ByteArray) {
            val service = when (id) {
                SpartaUuids.STREAM_TX -> SpartaUuids.STREAM_SERVICE
                SpartaUuids.CONTROL_DATETIME, SpartaUuids.CONTROL_REG -> SpartaUuids.CONTROL_SERVICE
                else -> error("Write outside allowlist")
            }
            val c = checkNotNull(gatt.getService(service)?.getCharacteristic(id))
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            check(c.setValue(data))
            operation { gatt.writeCharacteristic(c) }
        }

        suspend fun request(
            op: Int, data: ByteArray = byteArrayOf(), timeout: Long = 10_000L,
            accepted: (ByteArray) -> Unit = {},
        ): ByteArray = withTimeout(timeout) {
            val p = Pending(op, counter, accepted)
            synchronized(this@Link) {
                failure?.let { throw it }
                check(pending == null)
                pending = p
            }
            val frame = byteArrayOf(op.toByte(), 0, counter.toByte(), data.size.toByte()) + data
            counter = (counter + 1) and 255
            for (i in frame.indices step 19) {
                if (p.result.isCompleted) break
                val chunk = frame.copyOfRange(i, minOf(i + 19, frame.size))
                val packet = byteArrayOf(sequence.toByte()) + (txStream?.xor(chunk) ?: chunk)
                sequence = (sequence + 1) and 255
                write(SpartaUuids.STREAM_TX, packet)
            }
            p.result.await()
        }
    }

    private fun nonce(size: Int) = ByteArray(size).also(random::nextBytes)

    suspend fun connectAndHandshake(
        address: String, existingKey: ByteArray?, allowKeyExchange: Boolean,
        keyExchangeTimeoutMs: Long = 40_000L, onKeyExchanged: (ByteArray) -> Unit,
    ): SessionState = mutex.withLock {
        require(existingKey == null || existingKey.size == 16)
        closeLink()
        battery.value = null
        val device = adapter.getRemoteDevice(address)
        suspend fun openLink(): Link {
            val session = Link()
            session.gatt = checkNotNull(device.connectGatt(app, false, session, BluetoothDevice.TRANSPORT_LE))
            link = session
            withTimeout(20_000L) { session.completions.receive() }
            if (!session.connected) throw Disconnected()
            return session
        }
        try {
            val session = try {
                openLink()
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                if (e !is IOException && e !is IllegalStateException) throw e
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                closeLink()
                delay(600L)
                openLink()
            }
            with(session) {
                events.tryEmit("CONNECTED")
                operation { gatt.discoverServices() }
                val info = DeviceInfo(
                    read(SpartaUuids.DIS_MODEL),
                    read(SpartaUuids.DIS_SERIAL)?.let { "****" + it.drop(4).takeLast(4) },
                    read(SpartaUuids.DIS_FW), read(SpartaUuids.DIS_SW), read(SpartaUuids.DIS_MFG),
                )
                indications(true)
                val version = decodeProtocolVersion(request(0))
                check(version.matchesSparta429) { "Unsupported Sparta version" }
                val key = existingKey?.copyOf() ?: run {
                    check(allowKeyExchange) { "Key exchange requires opt-in" }
                    val generated = nonce(16)
                    request(3, generated, keyExchangeTimeoutMs) {
                        onKeyExchanged(generated.copyOf())
                        events.tryEmit("KEY_SAVED")
                    }
                    generated
                }
                val auth = request(4, buildAuthenticatePayload(key, nonce(8)))
                val challenge = request(5, buildChallengePayload(key, auth))
                check(challenge.isNotEmpty() && challenge[0].toInt() != 0) { "Challenge failed" }
                val seed = nonce(16)
                request(6, seed) { rxStream = SecuredStream(it, key) }
                txStream = SecuredStream(seed, key)
                events.tryEmit("SECURED")
                SessionState(address, info, version, existingKey == null)
            }
        } catch (e: Throwable) {
            events.tryEmit("FAILED")
            closeLink()
            throw e
        }
    }

    private suspend fun <T> execute(block: suspend Link.() -> T): T = mutex.withLock {
        val current = checkNotNull(link) { "No active session" }
        try {
            check(current.connected && current.txStream != null) { "Session disconnected" }
            current.block().also { events.tryEmit("REQUEST_COMPLETE") }
        } catch (e: Throwable) {
            // A partial write or timeout leaves the stream position uncertain.
            if (e is IOException || e is IllegalStateException || e is SecurityException) closeLink()
            throw e
        }
    }

    suspend fun queryEpochs(): EpochResponse = execute {
        decodeEpochResponse(request(0x35, byteArrayOf(0, 0)))
    }

    suspend fun replayRecords(startSec: Long, endSec: Long, flag: Byte = 0): List<TickRecord> {
        require(startSec in 0L..0xffffffffL && endSec in startSec..0xffffffffL)
        val body = little(9).putInt(startSec.toInt()).putInt(endSec.toInt()).put(flag).array()
        return execute { decodeReplayResponse(request(0x34, body, 30_000L)).records }
    }

    suspend fun queryHeartRate(): HeartRateResponse = execute {
        decodeHeartRateResponse(request(0xc4, byteArrayOf(0)))
    }

    suspend fun sendAlert(type: AlertType) = execute {
        request(0x40, byteArrayOf(type.code.toByte()))
        Unit
    }

    suspend fun syncDateTime(dateTime: ControlDateTime) = execute {
        write(SpartaUuids.CONTROL_DATETIME, dateTime.encode())
    }

    suspend fun unpairBand(confirm: Boolean) {
        require(confirm) { "Unpair requires confirmation" }
        execute {
            try {
                write(SpartaUuids.CONTROL_REG, byteArrayOf(1))
            } catch (_: Disconnected) {
                // The band can reset before acknowledging the register write.
            }
            closeLink()
        }
    }

    private fun closeLink() {
        val current = link ?: return
        link = null
        current.fail(Disconnected())
        try {
            if (current.connected) current.gatt.disconnect()
        } finally {
            current.gatt.close()
            events.tryEmit("DISCONNECTED")
        }
    }

    suspend fun disconnect() = mutex.withLock {
        val current = link ?: return@withLock
        try {
            if (current.connected && current.subscribed) {
                withTimeoutOrNull(2000L) { current.indications(false) }
            }
        } catch (_: Disconnected) {
            // Already closed by the remote device.
        } finally {
            closeLink()
        }
    }
}
