package com.example.data.binary

import com.example.domain.model.Endianness
import java.nio.charset.StandardCharsets

/**
 * Bounds-checked binary reader supporting Big-Endian and Little-Endian reads
 * without mutating the backing byte array.
 */
class BinaryReader(
    private val data: ByteArray,
    val endianness: Endianness = Endianness.BIG,
) {
    val size: Int get() = data.size

    fun canRead(offset: Int, length: Int): Boolean {
        if (offset < 0 || length < 0) return false
        return offset.toLong() + length.toLong() <= data.size.toLong()
    }

    fun readUInt8(offset: Int): Int {
        checkBounds(offset, 1)
        return data[offset].toInt() and 0xFF
    }

    fun readUInt16(offset: Int, order: Endianness = endianness): Int {
        checkBounds(offset, 2)
        val b0 = data[offset].toInt() and 0xFF
        val b1 = data[offset + 1].toInt() and 0xFF
        return if (order == Endianness.BIG) {
            (b0 shl 8) or b1
        } else {
            (b1 shl 8) or b0
        }
    }

    fun readInt32(offset: Int, order: Endianness = endianness): Int {
        checkBounds(offset, 4)
        val b0 = data[offset].toInt() and 0xFF
        val b1 = data[offset + 1].toInt() and 0xFF
        val b2 = data[offset + 2].toInt() and 0xFF
        val b3 = data[offset + 3].toInt() and 0xFF
        return if (order == Endianness.BIG) {
            (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        } else {
            (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        }
    }

    fun readUInt32(offset: Int, order: Endianness = endianness): Long {
        return readInt32(offset, order).toLong() and 0xFFFFFFFFL
    }

    fun readBytes(offset: Int, length: Int): ByteArray {
        checkBounds(offset, length)
        return data.copyOfRange(offset, offset + length)
    }

    fun readAsciiFixed(offset: Int, length: Int): String {
        checkBounds(offset, length)
        return String(data, offset, length, StandardCharsets.US_ASCII)
    }

    /**
     * Reads a null-terminated ASCII/UTF-8 string starting at [offset].
     * Returns pair of (stringValue, nextOffsetAfterNullOrLimit).
     */
    fun readCString(offset: Int, maxLength: Int = 512): Pair<String, Int> {
        if (offset < 0 || offset >= data.size) return "" to offset
        val limit = minOf(data.size, offset + maxLength)
        var end = offset
        while (end < limit && data[end] != 0.toByte()) {
            end++
        }
        val str = String(data, offset, end - offset, StandardCharsets.UTF_8)
        val next = if (end < data.size && data[end] == 0.toByte()) end + 1 else end
        return str to next
    }

    /**
     * Measures the writable zero-padded capacity of a fixed C-string slot starting at [offset].
     * Counts the string bytes plus any immediately trailing null bytes that are safe to reuse.
     */
    fun measurePaddedSlotCapacity(offset: Int, maxEnd: Int): Int {
        if (offset < 0 || offset >= data.size) return 0
        val safeEnd = minOf(data.size, maxEnd)
        var cursor = offset
        // Advance through printable characters
        while (cursor < safeEnd && data[cursor] != 0.toByte()) {
            cursor++
        }
        if (cursor >= safeEnd) return 0 // No null terminator found inside range
        // Keep at least 1 trailing null byte reserved for termination
        var nulls = 0
        while (cursor + nulls < safeEnd && data[cursor + nulls] == 0.toByte()) {
            nulls++
        }
        val stringLen = cursor - offset
        return if (nulls >= 1) stringLen + (nulls - 1) else stringLen
    }

    fun toHexPreview(offset: Int, length: Int, maxBytes: Int = 24): String {
        if (offset < 0 || offset >= data.size || length <= 0) return ""
        val count = minOf(length, maxBytes, data.size - offset)
        val sb = StringBuilder(count * 3)
        for (i in 0 until count) {
            if (i > 0) sb.append(' ')
            val value = data[offset + i].toInt() and 0xFF
            sb.append(HEX_CHARS[value ushr 4])
            sb.append(HEX_CHARS[value and 0x0F])
        }
        if (length > maxBytes) sb.append(" …")
        return sb.toString()
    }

    fun findAsciiStrings(
        startOffset: Int = 0,
        endOffset: Int = data.size,
        minLength: Int = 3,
        maxLength: Int = 96,
    ): List<FoundString> {
        val safeStart = startOffset.coerceAtLeast(0)
        val safeEnd = endOffset.coerceAtMost(data.size)
        val results = mutableListOf<FoundString>()
        var i = safeStart
        while (i < safeEnd) {
            if (isPrintableTokenByte(data[i].toInt() and 0xFF)) {
                val start = i
                while (i < safeEnd && isPrintableTokenByte(data[i].toInt() and 0xFF) && (i - start) <= maxLength) {
                    i++
                }
                val len = i - start
                val isNullTerminated = i < safeEnd && data[i] == 0.toByte()
                val prevIsNullOrStart = start == safeStart || data[start - 1] == 0.toByte() ||
                    !isPrintableTokenByte(data[start - 1].toInt() and 0xFF)
                if (len in minLength..maxLength && isNullTerminated && prevIsNullOrStart) {
                    val value = String(data, start, len, StandardCharsets.US_ASCII)
                    if (value.any { it.isLetter() }) {
                        // Determine safe padded slot capacity within section
                        var trailingNulls = 0
                        while (i + trailingNulls < safeEnd && data[i + trailingNulls] == 0.toByte() && trailingNulls < 64) {
                            trailingNulls++
                        }
                        // Cap padded slot to 4-byte aligned block or existing trailing nulls (preserving terminator)
                        val slotLength = if (trailingNulls >= 2) {
                            len + trailingNulls - 1
                        } else {
                            len
                        }
                        results.add(
                            FoundString(
                                value = value,
                                offset = start,
                                textLength = len,
                                slotCapacity = slotLength,
                                nullCountAfter = trailingNulls,
                            )
                        )
                    }
                }
            }
            i++
        }
        return results
    }

    data class FoundString(
        val value: String,
        val offset: Int,
        val textLength: Int,
        val slotCapacity: Int,
        val nullCountAfter: Int,
    )

    private fun isPrintableTokenByte(b: Int): Boolean {
        return b in 0x30..0x39 || // 0-9
            b in 0x41..0x5A || // A-Z
            b in 0x61..0x7A || // a-z
            b == '_'.code ||
            b == '-'.code ||
            b == '.'.code ||
            b == '/'.code
    }

    private fun checkBounds(offset: Int, length: Int) {
        if (!canRead(offset, length)) {
            throw IndexOutOfBoundsException(
                "Offset biner di luar batas: offset=0x${offset.toString(16)}, length=$length, fileSize=${data.size}"
            )
        }
    }

    companion object {
        private val HEX_CHARS = "0123456789ABCDEF".toCharArray()
    }
}
