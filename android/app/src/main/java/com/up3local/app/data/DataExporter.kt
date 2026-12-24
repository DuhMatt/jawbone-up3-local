package com.up3local.app.data

typealias ExportRow = Map<String, Any?>

object DataExporter {
    private fun quote(text: String) = buildString {
        append('"')
        for (c in text) when {
            c == '"' || c == '\\' -> append('\\').append(c)
            c < ' ' || c.isSurrogate() -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> append(c)
        }
        append('"')
    }

    private fun json(value: Any?) = when (value) {
        null, is Boolean, is Long, is Int, is Short, is Byte -> value.toString()
        is Double -> value.also { require(it.isFinite()) }.toString()
        is Float -> value.also { require(it.isFinite()) }.toString()
        is String -> quote(value)
        else -> error("Unsupported export value")
    }

    fun exportJson(rows: List<ExportRow>) = rows.joinToString(",", "[", "]") { row ->
        row.entries.joinToString(",", "{", "}") { quote(it.key) + ":" + json(it.value) }
    }

    private fun csv(value: Any?): String {
        val text = value?.toString().orEmpty()
        return if (text.any { it in ",\"\r\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text
    }

    fun exportCsv(rows: List<ExportRow>): String {
        val columns = rows.flatMap { it.keys }.distinct()
        if (columns.isEmpty()) return ""
        return buildString {
            append(columns.joinToString(",") { csv(it) }).append("\r\n")
            for (row in rows) append(columns.joinToString(",") { csv(row[it]) }).append("\r\n")
        }
    }

    fun exportJson(
        battery: List<ExportRow>, epochs: List<ExportRow>,
        ticks: List<ExportRow>, heartRates: List<ExportRow>,
    ): String = linkedMapOf(
        "battery" to battery, "epochs" to epochs, "ticks" to ticks, "heartRates" to heartRates,
    ).entries.joinToString(",", "{", "}") { quote(it.key) + ":" + exportJson(it.value) }

    fun exportCsv(
        battery: List<ExportRow>, epochs: List<ExportRow>,
        ticks: List<ExportRow>, heartRates: List<ExportRow>,
    ): String {
        val rows = buildList<ExportRow> {
            fun group(type: String, records: List<ExportRow>) {
                for (row in records) add(mapOf("record_type" to type) + (row - "record_type"))
            }
            group("battery", battery)
            group("epoch", epochs)
            group("tick", ticks)
            group("heart_rate", heartRates)
        }
        return if (rows.isEmpty()) "record_type\r\n" else exportCsv(rows)
    }
}
