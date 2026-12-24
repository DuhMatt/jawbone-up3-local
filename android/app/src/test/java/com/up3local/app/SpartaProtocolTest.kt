package com.up3local.app

import com.up3local.app.data.DataExporter
import com.up3local.app.sparta.*
import java.io.File
import kotlin.experimental.xor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class SpartaProtocolTest {
    @Test fun replayResponseDecodesHeaderAndRecords() {
        assertEquals(ReplayResponse(0, 0, emptyList()), decodeReplayResponse(byteArrayOf()))
        val header = little(8).putInt(0).putInt(-1).array()
        assertEquals(ReplayResponse(0, 0xffffffffL, emptyList()), decodeReplayResponse(header))

        val payload = little(34).putInt(2).putInt(513)
            .putShort(51).putShort(10).put(3).putLong(123L)
            .putShort(55).putShort(20).put(4).putLong(456L).array()
        val expected = ReplayResponse(2, 513, listOf(
            TickRecord(51, 10, 3, 123L), TickRecord(55, 20, 4, 456L)
        ))
        assertEquals(expected, decodeReplayResponse(payload))
    }

    @Test fun deviceSeedChain() {
        val log = generateSequence(File(".").canonicalFile) { it.parentFile }
            .map { File(it, "references/up2_hacking/vibrate_logs.txt") }
            .firstOrNull { it.isFile }
        assumeTrue("UP2 capture unavailable", log != null)
        val pattern = Regex("""Authentication Request\s*:\s*Key\s*=\s*([0-9a-fA-F]{32})\b""")
        val key = log!!.useLines { lines ->
            lines.firstNotNullOf { pattern.find(it)?.groupValues?.get(1) }
        }
        val stream = SecuredStream(hexToBytes("2B7EC5A1814AEAB86B67FB8462A29C82"), hexToBytes(key))
        val blocks = listOf(
            "A3B59962D1BF0858A40B37AC7E83304A",
            "833EC8E613F92B258AF70D9B80618A36",
            "E8C205460E9D686C708D29CD09D3E295",
            "5CD440A63D82B47CE334FB68FA0589BD",
        )
        // Split across block boundaries to check that packet offsets persist.
        val actual = stream.xor(ByteArray(13)) + stream.xor(ByteArray(34)) + stream.xor(ByteArray(17))
        assertEquals(blocks.joinToString(""), bytesToHex(actual))
    }

    @Test fun capturedPacketXor() {
        val packet = hexToBytes("0B42D56B")
        val mask = hexToBytes("3942D565")
        assertEquals("3200000E", bytesToHex(ByteArray(4) { packet[it] xor mask[it] }))
    }

    @Test fun authenticationAndChallengeRoundTrip() {
        val key = ByteArray(16) { it.toByte() }
        val phone = hexToBytes("1020304050607080")
        val auth = buildAuthenticatePayload(key, phone)
        assertArrayEquals(phone + ByteArray(8), aesEcbDecryptBlock(key, auth))

        val device = hexToBytes("FFEEDDCCBBAA9988")
        val response = aesEcbEncryptBlock(key, phone + device)
        val challenge = buildChallengePayload(key, response)
        assertArrayEquals(ByteArray(8) + device, ByteArray(16) { challenge[it] xor response[it] })
    }

    @Test fun up3ProtocolVersion() {
        val version = decodeProtocolVersion(hexToBytes("6f1f00002906010100"))
        assertEquals(ProtocolVersion(8047, 0, 1577, "010100"), version)
        assertTrue(version.matchesSparta429)
    }

    @Test fun capturedBatteryReadings() {
        assertEquals(BatteryReading(0, 8, 3691), decodeBatteryReading(hexToBytes("00086b0e")))
        assertEquals(BatteryReading(1, 58, 4300), decodeBatteryReading(hexToBytes("013acc10")))
    }

    @Test fun up2Epoch() {
        val response = decodeEpochResponse(hexToBytes("0100590000000bbba35500000000"))
        assertEquals(EpochResponse(1, listOf(EpochEntry(89, 1436793611, 0))), response)
    }

    @Test fun tickRecordsAndPackedFields() {
        val header = hexToBytes("341259003C")
        val activity = header + hexToBytes("8000020C04C5AB00")
        val event = header + hexToBytes("0405000000000000")
        val signals = header + hexToBytes("8821436587A9CB0D")
        val tick = decodeTickRecord(activity)
        assertEquals(TickRecord(0x1234, 89, 60, 0x00ABC5040C020080L), tick)
        val decoded = decodeTickRecords(activity + event + signals).map { it.decoded }
        assertEquals(listOf(0, 1, 2), decoded.map { it.dataType })
        assertEquals(ActivityData(1, 2, 3, 4, 8, 1, 6, 171), decoded[0])
        assertEquals(UserEvent(5), decoded[1])
        assertEquals(GsrTempSignals(0x643, 0x54, 0x76, 0x98, 0xBA, 12, 13), decoded[2])
    }

    @Test fun controlDateTimeRoundTrip() {
        val time = ControlDateTime(23, 59, 58, 12, 24, 0, 2026, -18000)
        val bytes = hexToBytes("173B3A0C1800EA07B0B9FFFF")
        assertArrayEquals(bytes, time.encode())
        assertEquals(time, ControlDateTime.decode(bytes))
        val unset = ControlDateTime.decode(ByteArray(12))
        assertTrue(unset.isUnset)
        assertArrayEquals(ByteArray(12), unset.encode())
    }

    @Test fun jsonFormatting() {
        val rows = listOf(mapOf("text" to "a,\"b\"\n", "ok" to true, "value" to null))
        assertEquals(
            """[{"text":"a,\"b\"\u000a","ok":true,"value":null}]""",
            DataExporter.exportJson(rows),
        )
        assertEquals(
            """{"battery":[{"mv":4300}],"epochs":[],"ticks":[],"heartRates":[]}""",
            DataExporter.exportJson(listOf(mapOf("mv" to 4300)), emptyList(), emptyList(), emptyList()),
        )
    }

    @Test fun csvFormatting() {
        val battery = listOf(mapOf("mv" to 4300, "note" to "a,\"b\"\n"))
        val rates = listOf(mapOf("bpm" to 72, "note" to null))
        assertEquals(
            "record_type,mv,note,bpm\r\nbattery,4300,\"a,\"\"b\"\"\n\",\r\nheart_rate,,,72\r\n",
            DataExporter.exportCsv(battery, emptyList(), emptyList(), rates),
        )
    }
}
