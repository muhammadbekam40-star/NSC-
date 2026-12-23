package com.example.domain.repository

import android.net.Uri
import com.example.domain.model.BackupRecord
import com.example.domain.model.MovesetEntry
import com.example.domain.model.ParseResult
import com.example.domain.model.ReplaceResult
import com.example.domain.model.SaveResult
import com.example.domain.model.ValidationReport
import com.example.domain.model.XfbinDocument

interface XfbinRepository {
    suspend fun loadAndParse(
        uri: Uri,
        forceReadOnly: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ParseResult

    suspend fun parseRawBytes(
        fileName: String,
        bytes: ByteArray,
        uri: Uri? = null,
        forceReadOnly: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ParseResult

    suspend fun replaceMoveset(
        document: XfbinDocument,
        sourceEntry: MovesetEntry,
        targetEntry: MovesetEntry,
        sourceLabel: String,
    ): ReplaceResult

    suspend fun restoreEntry(document: XfbinDocument, entryId: String): XfbinDocument

    suspend fun restoreAll(document: XfbinDocument): XfbinDocument

    suspend fun validateDocument(document: XfbinDocument): ValidationReport

    suspend fun saveDocument(
        document: XfbinDocument,
        destinationUri: Uri,
    ): SaveResult

    suspend fun listBackups(): List<BackupRecord>

    suspend fun restoreFromBackup(record: BackupRecord): ParseResult
}
