package com.example.data.repository

import android.net.Uri
import com.example.data.editor.BackupManager
import com.example.data.editor.MovesetEditor
import com.example.data.editor.SaveManager
import com.example.data.editor.ValidationManager
import com.example.data.parser.XfbinParser
import com.example.data.picker.XfbinFilePicker
import com.example.domain.model.BackupRecord
import com.example.domain.model.MovesetEntry
import com.example.domain.model.ParseResult
import com.example.domain.model.ReplaceResult
import com.example.domain.model.SaveResult
import com.example.domain.model.ValidationReport
import com.example.domain.model.XfbinDocument
import com.example.domain.repository.XfbinRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Concrete offline repository executing all binary reading, parsing, editing,
 * validation, backup, and writing strictly on background dispatchers.
 */
class XfbinRepositoryImpl(
    private val filePicker: XfbinFilePicker,
    private val parser: XfbinParser,
    private val editor: MovesetEditor,
    private val validationManager: ValidationManager,
    private val backupManager: BackupManager,
    private val saveManager: SaveManager,
) : XfbinRepository {

    override suspend fun loadAndParse(
        uri: Uri,
        forceReadOnly: Boolean,
        onProgress: (Float, String) -> Unit,
    ): ParseResult = withContext(Dispatchers.IO) {
        val fileName = runCatching { filePicker.resolveDisplayName(uri) }.getOrDefault("file.xfbin")
        onProgress(0.05f, "Membaca \"$fileName\"…")
        val bytes = try {
            filePicker.readBytes(uri)
        } catch (e: Exception) {
            return@withContext ParseResult.Failure(
                fileName = fileName,
                uri = uri,
                rawBytes = null,
                reason = "Tidak dapat membaca file yang dipilih.",
                technicalDetail = e.message ?: e::class.java.simpleName,
                canOpenReadOnly = false,
            )
        }

        if (!fileName.lowercase().endsWith(".xfbin") && !forceReadOnly) {
            return@withContext ParseResult.Failure(
                fileName = fileName,
                uri = uri,
                rawBytes = bytes,
                reason = "Ekstensi file bukan \".xfbin\".",
                technicalDetail = "File \"$fileName\" dipilih, namun aplikasi hanya mendukung format .xfbin. Anda tetap bisa membukanya dalam mode Read-Only jika yakin isinya adalah NUCC.",
                canOpenReadOnly = true,
            )
        }

        withContext(Dispatchers.Default) {
            parser.parse(
                fileName = fileName,
                rawBytes = bytes,
                uri = uri,
                forceReadOnly = forceReadOnly,
                onProgress = onProgress,
            )
        }
    }

    override suspend fun parseRawBytes(
        fileName: String,
        bytes: ByteArray,
        uri: Uri?,
        forceReadOnly: Boolean,
        onProgress: (Float, String) -> Unit,
    ): ParseResult = withContext(Dispatchers.Default) {
        parser.parse(
            fileName = fileName,
            rawBytes = bytes,
            uri = uri,
            forceReadOnly = forceReadOnly,
            onProgress = onProgress,
        )
    }

    override suspend fun replaceMoveset(
        document: XfbinDocument,
        sourceEntry: MovesetEntry,
        targetEntry: MovesetEntry,
        sourceLabel: String,
    ): ReplaceResult = withContext(Dispatchers.Default) {
        editor.replace(
            document = document,
            sourceEntry = sourceEntry,
            targetEntry = targetEntry,
            sourceLabel = sourceLabel,
        )
    }

    override suspend fun restoreEntry(document: XfbinDocument, entryId: String): XfbinDocument =
        withContext(Dispatchers.Default) {
            editor.restoreEntry(document, entryId)
        }

    override suspend fun restoreAll(document: XfbinDocument): XfbinDocument =
        withContext(Dispatchers.Default) {
            editor.restoreAll(document)
        }

    override suspend fun validateDocument(document: XfbinDocument): ValidationReport =
        withContext(Dispatchers.Default) {
            validationManager.validate(document)
        }

    override suspend fun saveDocument(
        document: XfbinDocument,
        destinationUri: Uri,
    ): SaveResult = withContext(Dispatchers.IO) {
        saveManager.save(document, destinationUri)
    }

    override suspend fun listBackups(): List<BackupRecord> = withContext(Dispatchers.IO) {
        backupManager.listBackups()
    }

    override suspend fun restoreFromBackup(record: BackupRecord): ParseResult = withContext(Dispatchers.IO) {
        val bytes = backupManager.readBackupBytes(record)
            ?: return@withContext ParseResult.Failure(
                fileName = record.fileName,
                uri = null,
                rawBytes = null,
                reason = "File backup tidak ditemukan atau tidak dapat dibaca.",
                technicalDetail = record.backupPath,
                canOpenReadOnly = false,
            )
        withContext(Dispatchers.Default) {
            parser.parse(
                fileName = record.fileName,
                rawBytes = bytes,
                uri = null,
                forceReadOnly = false,
            )
        }
    }
}
