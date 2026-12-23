package com.example.data.editor

import android.net.Uri
import com.example.data.picker.XfbinFilePicker
import com.example.domain.model.SaveResult
import com.example.domain.model.XfbinDocument

/**
 * Coordinates safe save flow:
 * 1. Validate structure and byte-level invariants.
 * 2. Abort immediately if validation fails.
 * 3. Create automatic backup of the untouched original file.
 * 4. Write the edited buffer via Android SAF.
 */
class SaveManager(
    private val filePicker: XfbinFilePicker,
    private val validationManager: ValidationManager,
    private val backupManager: BackupManager,
) {
    fun save(
        document: XfbinDocument,
        destinationUri: Uri,
    ): SaveResult {
        val report = validationManager.validate(document)
        if (!report.isValid) {
            val errorSummary = report.errors.joinToString("\n• ", prefix = "• ")
            return SaveResult(
                success = false,
                message = "Validasi gagal. Penyimpanan dibatalkan:\n$errorSummary",
                validationReport = report,
            )
        }

        val backup = try {
            backupManager.createBackup(
                fileName = document.fileName,
                originalBytes = document.originalBytes,
                editCount = document.editHistory.size,
            )
        } catch (e: Exception) {
            return SaveResult(
                success = false,
                message = "Gagal membuat backup otomatis sebelum menyimpan: ${e.message}",
                validationReport = report,
            )
        }

        return try {
            filePicker.writeBytes(destinationUri, document.workingBytes)
            val savedName = filePicker.resolveDisplayName(destinationUri)
            SaveResult(
                success = true,
                message = "File berhasil disimpan ($savedName) • Backup otomatis tersimpan.",
                validationReport = report,
                backupRecord = backup,
                savedFileName = savedName,
            )
        } catch (e: Exception) {
            SaveResult(
                success = false,
                message = "Gagal menulis file tujuan: ${e.message}",
                validationReport = report,
                backupRecord = backup,
            )
        }
    }
}
