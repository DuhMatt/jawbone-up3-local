package com.up3local.app.sparta

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.experimental.xor

fun hexToBytes(hex: String): ByteArray {
    require(hex.length % 2 == 0 && hex.all { it in "0123456789abcdefABCDEF" })
    return hex.hexToByteArray()
}

fun bytesToHex(bytes: ByteArray) = bytes.toHexString(HexFormat.UpperCase)

private fun aes(key: ByteArray, mode: Int): Cipher {
    require(key.size == 16)
    return Cipher.getInstance("AES/ECB/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"))
    }
}

fun aesEcbEncryptBlock(key: ByteArray, block: ByteArray): ByteArray {
    require(block.size == 16)
    return aes(key, Cipher.ENCRYPT_MODE).doFinal(block)
}

fun aesEcbDecryptBlock(key: ByteArray, block: ByteArray): ByteArray {
    require(block.size == 16)
    return aes(key, Cipher.DECRYPT_MODE).doFinal(block)
}

fun buildAuthenticatePayload(key: ByteArray, phoneRand8: ByteArray): ByteArray {
    require(phoneRand8.size == 8)
    return aesEcbEncryptBlock(key, phoneRand8.copyOf(16))
}

fun buildChallengePayload(key: ByteArray, authRes16: ByteArray): ByteArray {
    val plain = aesEcbDecryptBlock(key, authRes16)
    return ByteArray(16) { if (it < 8) authRes16[it] else authRes16[it] xor plain[it] }
}

// One instance per direction. Packet sequence bytes never consume keystream.
class SecuredStream(seed: ByteArray, key: ByteArray) {
    private val cipher = aes(key, Cipher.ENCRYPT_MODE)
    private var state = seed.copyOf().also { require(it.size == 16) }
    private var offset = 0

    fun xor(data: ByteArray) = ByteArray(data.size) { index ->
        if (offset == 0) state = cipher.doFinal(state)
        val result = data[index] xor state[offset]
        offset = (offset + 1) % 16
        result
    }
}
