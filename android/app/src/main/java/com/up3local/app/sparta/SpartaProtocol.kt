package com.up3local.app.sparta

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneOffset

internal fun little(size: Int): ByteBuffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
private fun ByteArray.reader(expected: Int = size): ByteBuffer {
    require(size == expected)
    return ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
}
private fun ByteBuffer.u8() = get().toInt() and 255
private fun ByteBuffer.u16() = short.toInt() and 65535
private fun ByteBuffer.u32() = int.toLong() and 0xffffffffL

data class ProtocolVersion(val protocolId: Int, val major: Int, val minor: Int, val extraHex: String) {
    val matchesSparta429 get() = protocolId == 8047 && major == 0 && minor >= 32
}

fun decodeProtocolVersion(data: ByteArray) = with(data.reader()) {
    require(data.size >= 6)
    ProtocolVersion(u16(), u16(), u16(), bytesToHex(data.copyOfRange(6, data.size)))
}

data class BatteryReading(val dByte: Int, val eByte: Int, val voltageMv: Int)
fun decodeBatteryReading(data: ByteArray) = with(data.reader(4)) { BatteryReading(u8(), u8(), u16()) }

data class EpochEntry(val fieldD: Long, val fieldE: Long, val fieldF: Long)
data class EpochResponse(val count: Int, val entries: List<EpochEntry>)
fun decodeEpochResponse(data: ByteArray) = with(data.reader()) {
    require(data.size >= 2)
    val count = u16()
    require(remaining() == count * 12)
    EpochResponse(count, List(count) { EpochEntry(u32(), u32(), u32()) })
}

data class TickRecord(val timeSinceEpoch: Int, val epoch: Int, val durationSec: Int, val rawTickData: Long) {
    val decoded get() = decodeTickData(rawTickData)
}

data class ReplayResponse(val recordCount: Long, val headerFieldE: Long, val records: List<TickRecord>)

fun decodeReplayResponse(data: ByteArray): ReplayResponse {
    if (data.isEmpty()) return ReplayResponse(0, 0, emptyList())
    require(data.size >= 8) { "ReplayResponse too short: ${data.size}" }
    val header = data.reader()
    val end = 8 + (data.size - 8) / 13 * 13
    return ReplayResponse(header.u32(), header.u32(), decodeTickRecords(data.copyOfRange(8, end)))
}

fun decodeTickRecords(data: ByteArray) = with(data.reader()) {
    require(data.size % 13 == 0)
    List(data.size / 13) { TickRecord(u16(), u16(), u8(), long) }
}

fun decodeTickRecord(data: ByteArray) = decodeTickRecords(data).single()

sealed class TickData(val dataType: Int)
data class ActivityData(
    val a: Int, val b: Int, val c: Int, val d: Int, val e: Int,
    val sleepStage0: Int, val sleepStage1: Int, val h: Int,
) : TickData(0) {
    val activityAvg get() = (d + e) / 2.0
}
data class UserEvent(val eventType: Int) : TickData(1)
data class GsrTempSignals(
    val a: Int, val b: Int, val c: Int, val d: Int, val e: Int, val f: Int, val g: Int,
) : TickData(2)
class UnknownTick(type: Int) : TickData(type)

fun decodeTickData(raw: Long): TickData {
    fun bits(high: Int, low: Int) = (raw ushr low).toInt() and ((1 shl (high - low + 1)) - 1)
    return when (val type = bits(6, 2)) {
        0 -> ActivityData(
            bits(15, 7), bits(25, 16), bits(31, 26), bits(36, 32), bits(41, 37),
            bits(44, 42), bits(47, 45), bits(55, 48),
        )
        1 -> UserEvent(bits(10, 8))
        2 -> GsrTempSignals(
            bits(19, 7), bits(27, 20), bits(35, 28), bits(43, 36),
            bits(51, 44), bits(55, 52), bits(59, 56),
        )
        else -> UnknownTick(type)
    }
}

data class HeartRateResponse(val statusByte: Int, val valid: Boolean, val bpm: Int, val timestamp: Long)
fun decodeHeartRateResponse(data: ByteArray) = with(data.reader(6)) {
    val status = u8()
    HeartRateResponse(status, status == 1, u8(), u32())
}

data class HeartRateNotification(val d: Int, val e: Int, val f: Int, val m: Int, val timestamp: Long)
fun decodeHeartRateNotification(data: ByteArray) = with(data.reader(8)) {
    HeartRateNotification(u8(), u8(), u8(), u8(), u32())
}

data class ControlDateTime(
    val hour: Int, val min: Int, val sec: Int, val month: Int, val day: Int,
    val pad: Int, val year: Int, val tzOffsetSec: Int,
) {
    val isUnset get() = this == UNSET

    fun encode(): ByteArray {
        require(listOf(hour, min, sec, month, day, pad).all { it in 0..255 })
        require(year in -32768..32767)
        return little(12).put(hour.toByte()).put(min.toByte()).put(sec.toByte())
            .put(month.toByte()).put(day.toByte()).put(pad.toByte())
            .putShort(year.toShort()).putInt(tzOffsetSec).array()
    }

    companion object {
        val UNSET = ControlDateTime(0, 0, 0, 0, 0, 0, 0, 0)
        fun utc(instant: Instant = Instant.now()) = with(instant.atOffset(ZoneOffset.UTC)) {
            ControlDateTime(hour, minute, second, monthValue, dayOfMonth, 0, year, 0)
        }
        fun decode(data: ByteArray) = with(data.reader(12)) {
            ControlDateTime(u8(), u8(), u8(), u8(), u8(), u8(), short.toInt(), int)
        }
    }
}

enum class AlertType(val code: Int) {
    CELEBRATION(0), MINI_CELEBRATION(1), NUDGE(2), NOTIFICATION(3), LONG_BUZZ(4), SHORT_BUZZ(5)
}
