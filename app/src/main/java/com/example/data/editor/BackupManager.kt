package com.example.data.editor

import android.content.Context
import com.example.data.binary.BinaryWriter
import com.example.domain.model.BackupRecord
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Manages automatic lossless backups inside app-private storage (zero permissions required).
 * Stores the untouched original .xfbin bytes before saving edited copies.
 */
class BackupManager(private val context: Context) {

    private val backupDir: File
        get() = File(context.filesDir, BACKUP_FOLDER_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun createBackup(
        fileName: String,
        originalBytes: ByteArray,
        editCount: Int,
    ): BackupRecord {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val backupFile = File(backupDir, "${stamp}_${safeName}.bak")
        val metaFile = File(backupDir, "${stamp}_${safeName}.meta.json")

        backupFile.writeBytes(originalBytes)
        val shaShort = BinaryWriter.sha256(originalBytes).take(12)

        val meta = JSONObject().apply {
            put("id", id)
            put("fileName", fileName)
            put("backupPath", backupFile.absolutePath)
            put("createdAtMs", now)
            put("fileSizeBytes", originalBytes.size.toLong())
            put("sha256Short", shaShort)
            put("editCount", editCount)
        }
        metaFile.writeText(meta.toString())

        pruneOldBackups()

        return BackupRecord(
            id = id,
            fileName = fileName,
            backupPath = backupFile.absolutePath,
            createdAtMs = now,
            fileSizeBytes = originalBytes.size.toLong(),
            sha256Short = shaShort,
            editCount = editCount,
        )
    }

    fun listBackups(): List<BackupRecord> {
        val files = backupDir.listFiles { file -> file.name.endsWith(".meta.json") }.orEmpty()
        return files.mapNotNull { metaFile ->
            runCatching {
                val json = JSONObject(metaFile.readText())
                val path = json.getString("backupPath")
                if (!File(path).exists()) return@runCatching null
                BackupRecord(
                    id = json.getString("id"),
                    fileName = json.getString("fileName"),
                    backupPath = path,
                    createdAtMs = json.getLong("createdAtMs"),
                    fileSizeBytes = json.getLong("fileSizeBytes"),
                    sha256Short = json.getString("sha256Short"),
                    editCount = json.optInt("editCount", 0),
                )
            }.getOrNull()
        }.sortedByDescending { it.createdAtMs }
    }

    fun readBackupBytes(record: BackupRecord): ByteArray? {
        val file = File(record.backupPath)
        return if (file.exists() && file.canRead()) file.readBytes() else null
    }

    private fun pruneOldBackups() {
        val metaFiles = backupDir.listFiles { file -> file.name.endsWith(".meta.json") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        if (metaFiles.size <= MAX_BACKUPS) return
        metaFiles.drop(MAX_BACKUPS).forEach { meta ->
            runCatching {
                val path = JSONObject(meta.readText()).optString("backupPath")
                if (path.isNotBlank()) File(path).delete()
            }
            meta.delete()
        }
    }

    companion object {
        private const val BACKUP_FOLDER_NAME = "shiden_backups"
        private const val MAX_BACKUPS = 15
    }
}
