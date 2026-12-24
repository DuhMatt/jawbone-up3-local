package com.up3local.app.sparta

import java.util.UUID

object SpartaUuids {
    private fun standard(id: String) = UUID.fromString("0000$id-0000-1000-8000-00805f9b34fb")
    private fun sparta(id: String) = UUID.fromString("151c$id-4580-4111-9ca1-5056f3454fbc")

    val GAP = standard("1800")
    val DIS = standard("180a")
    val DIS_MODEL = standard("2a24")
    val DIS_SERIAL = standard("2a25")
    val DIS_FW = standard("2a26")
    val DIS_SW = standard("2a28")
    val DIS_MFG = standard("2a29")
    val CCCD = standard("2902")
    val CONTROL_SERVICE = sparta("0000")
    val CONTROL_DATETIME = sparta("0001")
    val CONTROL_REG = sparta("0002")
    val STREAM_SERVICE = sparta("1000")
    val STREAM_TX = sparta("1001")
    val STREAM_RX = sparta("1002")
    val OTA_SERVICE = sparta("3000") // Excluded from the write allowlist.
}
