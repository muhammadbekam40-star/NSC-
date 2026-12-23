package com.example.data.binary

import com.example.domain.model.Endianness
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Bounds-checked binary writer for lossless fixed-slot patching.
 * Never resizes the backing buffer to guarantee untouched offsets remain stable.
 */
class BinaryWriter(
    private val data: ByteArray,
    val endianness: Endianness = Endianness.BIG,
) {
    fun writeUInt32(offset: Int, value: Long, order: Endianness = endianness) {
        checkBounds(offset, 4)
        val v = value and 0xFFFFFFFFL
        if (order == Endianness.BIG) {
            data[offset] = ((v ushr 24) and 0xFF).toByte()
            data[offset + 1] = ((v ushr 16) and 0xFF).toByte()
            data[offset + 2] = ((v ushr 8) and 0xFF).toByte()
            data[offset + 3] = (v and 0xFF).toByte()
        } else {
            data[offset] = (v and 0xFF).toByte()
            data[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            data[offset + 2] = ((v ushr 16) and 0xFF).toByte()
            data[offset + 3] = ((v ushr 24) and 0xFF).toByte()
        }
    }

    fun writeBytes(offset: Int, bytes: ByteArray) {
        checkBounds(offset, bytes.size)
        System.arraycopy(bytes, 0, data, offset, bytes.size)
    }

    /**
     * Writes an ASCII string inside a fixed-capacity slot and pads remaining bytes with 0x00.
     * Leaves the trailing null terminator byte untouched if present outside [slotCapacity].
     * Returns false if the new string exceeds [slotCapacity].
     */
    fun writeFixedCString(offset: Int, slotCapacity: Int, newValue: String): Boolean {
        val encoded = newValue.toByteArray(StandardCharsets.US_ASCII)
        if (encoded.size > slotCapacity) return false
        checkBounds(offset, slotCapacity)
        System.arraycopy(encoded, 0, data, offset, encoded.size)
        for (i in encoded.size until slotCapacity) {
            data[offset + i] = 0
        }
        return true
    }

    fun toByteArray(): ByteArray = data.copyOf()

    private fun checkBounds(offset: Int, length: Int) {
        if (offset < 0 || length < 0 || offset.toLong() + length.toLong() > data.size.toLong()) {
            throw IndexOutOfBoundsException(
                "Penulisan biner di luar batas: offset=0x${offset.toString(16)}, length=$length, fileSize=${data.size}"
            )
        }
    }

    companion object {
        fun sha256(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val hex = StringBuilder(digest.size * 2)
            for (b in digest) {
                val v = b.toInt() and 0xFF
                hex.append(HEX_CHARS[v ushr 4])
                hex.append(HEX_CHARS[v and 0x0F])
            }
            return hex.toString()
        }

        private val HEX_CHARS = "0123456789abcdef".toCharArray()
    }
}
