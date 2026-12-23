package com.example.data.picker

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.IOException

/**
 * Zero-permission Storage Access Framework (SAF) helper for reading and writing .xfbin files.
 * Never modifies the original source file during reading.
 */
class XfbinFilePicker(private val context: Context) {

    fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "character.xfbin" } ?: "character.xfbin"
    }

    fun readBytes(uri: Uri): ByteArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Tidak dapat membuka aliran data untuk file yang dipilih.")
        return input.use { stream ->
            val bytes = stream.readBytes()
            if (bytes.size > MAX_FILE_SIZE_BYTES) {
                throw IOException("Ukuran file melebihi batas aman editor (${bytes.size / (1024 * 1024)} MB).")
            }
            bytes
        }
    }

    fun writeBytes(uri: Uri, bytes: ByteArray) {
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Tidak dapat membuka lokasi tujuan untuk menulis file.")
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
    }

    companion object {
        // 128 MB cap prevents OOM crashes on mobile devices
        private const val MAX_FILE_SIZE_BYTES = 128 * 1024 * 1024
    }
}
