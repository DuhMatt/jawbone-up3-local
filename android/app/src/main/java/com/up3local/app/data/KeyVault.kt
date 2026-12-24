package com.up3local.app.data

import android.content.Context
import com.up3local.app.sparta.bytesToHex
import com.up3local.app.sparta.hexToBytes
import java.security.MessageDigest

class KeyVault(context: Context) {
    private val prefs = context.getSharedPreferences("up3_key_vault", Context.MODE_PRIVATE)

    fun saveKey(address: String, key: ByteArray) {
        require(key.size == 16 && address.isNotBlank())
        check(prefs.edit().putString(address.uppercase(), bytesToHex(key)).commit())
    }

    fun loadKey(address: String): ByteArray? =
        prefs.getString(address.uppercase(), null)?.let { hex ->
            check(hex.length == 32)
            hexToBytes(hex)
        }

    fun hasKey(address: String) = prefs.contains(address.uppercase())

    fun clearKey(address: String) {
        check(prefs.edit().remove(address.uppercase()).commit())
    }

    fun importHexKey(address: String, hex: String) {
        val clean = hex.filterNot { it.isWhitespace() || it == ':' }
        require(clean.length == 32)
        saveKey(address, hexToBytes(clean))
    }

    fun maskedFingerprint(address: String): String? = loadKey(address)?.let {
        val hash = bytesToHex(MessageDigest.getInstance("SHA-256").digest(it)).lowercase()
        "SHA256: ${hash.take(4)}\u2026${hash.takeLast(4)}"
    }
}
