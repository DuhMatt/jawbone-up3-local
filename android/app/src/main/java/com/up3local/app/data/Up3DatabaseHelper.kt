package com.up3local.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.up3local.app.sparta.*

enum class Table(val columns: String) {
    BATTERY_READINGS("d_byte INTEGER, e_byte INTEGER, voltage_mv INTEGER"),
    EPOCHS("field_d INTEGER, field_e INTEGER, field_f INTEGER"),
    TICK_RECORDS("epoch INTEGER, time_since_epoch INTEGER, duration_sec INTEGER, data_type INTEGER, raw_hex TEXT, summary_json TEXT"),
    HEART_RATE_READINGS("status_byte INTEGER, valid INTEGER, bpm INTEGER, device_timestamp INTEGER"),
    PROTOCOL_LOGS("message TEXT");

    val sqlName get() = name.lowercase()
}

// Only fixed labels can reach protocol_logs.
enum class ProtocolEvent { CONNECTED, KEY_SAVED, SECURED, REQUEST_COMPLETE, DISCONNECTED, FAILED }

class Up3DatabaseHelper(context: Context) : SQLiteOpenHelper(context, "up3_local.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        for (table in Table.entries) db.execSQL(
            "CREATE TABLE ${table.sqlName} (id INTEGER PRIMARY KEY, recorded_at INTEGER NOT NULL, " +
                (if (table == Table.PROTOCOL_LOGS) "" else "address TEXT NOT NULL, ") +
                "${table.columns})"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Missing database migration $oldVersion to $newVersion")
    }

    private fun insert(table: Table, address: String, fill: ContentValues.() -> Unit): Long {
        val values = ContentValues().apply {
            if (table != Table.PROTOCOL_LOGS) put("address", address.uppercase())
            put("recorded_at", System.currentTimeMillis())
            fill()
        }
        return writableDatabase.insertOrThrow(table.sqlName, null, values)
    }

    fun insertBattery(address: String, value: BatteryReading) = insert(Table.BATTERY_READINGS, address) {
        put("d_byte", value.dByte)
        put("e_byte", value.eByte)
        put("voltage_mv", value.voltageMv)
    }

    fun insertEpoch(address: String, value: EpochEntry) = insert(Table.EPOCHS, address) {
        put("field_d", value.fieldD)
        put("field_e", value.fieldE)
        put("field_f", value.fieldF)
    }

    fun insertTick(address: String, value: TickRecord) = insert(Table.TICK_RECORDS, address) {
        put("time_since_epoch", value.timeSinceEpoch)
        put("epoch", value.epoch)
        put("duration_sec", value.durationSec)
        val data = value.decoded
        put("data_type", data.dataType)
        val raw = little(13).putShort(value.timeSinceEpoch.toShort()).putShort(value.epoch.toShort())
            .put(value.durationSec.toByte()).putLong(value.rawTickData).array()
        put("raw_hex", bytesToHex(raw))
        val summary = when (data) {
            is ActivityData -> mapOf("a" to data.a, "b" to data.b, "c" to data.c, "d" to data.d,
                "e" to data.e, "sleepStage0" to data.sleepStage0, "sleepStage1" to data.sleepStage1, "h" to data.h)
            is UserEvent -> mapOf("eventType" to data.eventType)
            is GsrTempSignals -> mapOf("a" to data.a, "b" to data.b, "c" to data.c, "d" to data.d,
                "e" to data.e, "f" to data.f, "g" to data.g)
            is UnknownTick -> mapOf("dataType" to data.dataType)
        }
        put("summary_json", org.json.JSONObject(summary).toString())
    }

    fun insertHeartRate(address: String, value: HeartRateResponse) = insert(Table.HEART_RATE_READINGS, address) {
        put("status_byte", value.statusByte)
        put("valid", value.valid)
        put("bpm", value.bpm)
        put("device_timestamp", value.timestamp)
    }

    fun insertLog(event: ProtocolEvent) = insert(Table.PROTOCOL_LOGS, "") {
        put("message", event.name)
    }

    private fun selection(table: Table, address: String?): String? {
        require(address == null || table != Table.PROTOCOL_LOGS) { "Logs are global" }
        return address?.let { "address=?" }
    }

    private fun args(table: Table, address: String?) =
        address?.takeIf { table != Table.PROTOCOL_LOGS }?.let { arrayOf(it.uppercase()) }

    fun count(table: Table, address: String? = null) = android.database.DatabaseUtils.queryNumEntries(
        readableDatabase, table.sqlName, selection(table, address), args(table, address),
    )

    fun list(table: Table, address: String? = null) = query(table, address)

    fun query(table: Table, address: String? = null): List<ExportRow> = readableDatabase.query(
        table.sqlName, null, selection(table, address), args(table, address),
        null, null, "id ASC",
    ).use { cursor ->
        val names = cursor.columnNames
        buildList {
            while (cursor.moveToNext()) add(buildMap {
                names.forEachIndexed { i, name ->
                    put(name, when (cursor.getType(i)) {
                        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                        Cursor.FIELD_TYPE_NULL -> null
                        else -> cursor.getString(i)
                    })
                }
            })
        }
    }

    fun clear(table: Table, address: String? = null) = writableDatabase.delete(
        table.sqlName, selection(table, address), args(table, address),
    )
}
