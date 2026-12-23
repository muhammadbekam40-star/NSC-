package com.example.data.editor

import com.example.data.binary.BinaryReader
import com.example.data.binary.BinaryWriter
import com.example.data.parser.XfbinParser
import com.example.domain.model.ValidationCheck
import com.example.domain.model.ValidationReport
import com.example.domain.model.XfbinDocument

/**
 * Validates structural and byte-level integrity before saving an edited XFBIN file.
 * Blocks saving whenever any critical invariant fails.
 */
class ValidationManager {

    fun validate(document: XfbinDocument): ValidationReport {
        val checks = mutableListOf<ValidationCheck>()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val orig = document.originalBytes
        val curr = document.workingBytes
        val currSha = BinaryWriter.sha256(curr)

        // 1. Read-Only safeguard
        if (document.isReadOnly) {
            val msg = "File berada dalam mode Read-Only dan tidak dapat disimpan."
            checks.add(ValidationCheck("Izin Penulisan", false, msg))
            errors.add(msg)
        } else {
            checks.add(ValidationCheck("Izin Penulisan", true, "Mode edit aktif"))
        }

        // 2. Exact file size preservation (no shifted offsets)
        val sameSize = orig.size == curr.size
        if (sameSize) {
            checks.add(ValidationCheck("Integritas Ukuran File", true, "${curr.size} byte (tetap presisi)"))
        } else {
            val msg = "Ukuran file berubah (${orig.size} -> ${curr.size} byte). Offset berisiko bergeser."
            checks.add(ValidationCheck("Integritas Ukuran File", false, msg))
            errors.add(msg)
        }

        // 3. NUCC magic header intact
        val reader = BinaryReader(curr)
        val headerIntact = if (document.header.isValidNuccMagic) {
            curr.size >= 4 && reader.readAsciiFixed(0, 4) == XfbinParser.NUCC_MAGIC
        } else {
            curr.size >= 4 && orig.copyOfRange(0, 4).contentEquals(curr.copyOfRange(0, 4))
        }
        if (headerIntact) {
            checks.add(ValidationCheck("Header Magic XFBIN", true, "Signature \"${document.header.magic}\" utuh"))
        } else {
            val msg = "Header magic XFBIN rusak atau berubah."
            checks.add(ValidationCheck("Header Magic XFBIN", false, msg))
            errors.add(msg)
        }

        // 4. Node bounds verification
        val invalidNodes = document.nodes.filter { node ->
            node.payloadSize < 0 ||
                node.payloadOffset < 0 ||
                node.payloadOffset.toLong() + node.payloadSize.toLong() > curr.size.toLong()
        }
        if (invalidNodes.isEmpty()) {
            checks.add(ValidationCheck("Batas Offset Node", true, "${document.nodes.size} node berada dalam batas file"))
        } else {
            val msg = "${invalidNodes.size} node memiliki offset di luar batas file."
            checks.add(ValidationCheck("Batas Offset Node", false, msg))
            errors.add(msg)
        }

        // 5. Untouched region preservation (only explicitly edited ranges may differ)
        val allowedRanges = buildList<IntRange> {
            document.editHistory.forEach { op ->
                add(op.targetOffset until (op.targetOffset + op.newBytes.size))
                if (op.pointerOffset != null && op.newPointerBytes != null) {
                    add(op.pointerOffset until (op.pointerOffset + op.newPointerBytes.size))
                }
            }
        }
        var unexpectedDiffs = 0
        var totalModifiedBytes = 0
        val minSize = minOf(orig.size, curr.size)
        for (idx in 0 until minSize) {
            if (orig[idx] != curr[idx]) {
                totalModifiedBytes++
                if (allowedRanges.none { idx in it }) {
                    unexpectedDiffs++
                }
            }
        }
        if (unexpectedDiffs == 0) {
            checks.add(
                ValidationCheck(
                    "Proteksi Data Non-Target",
                    true,
                    "Semua byte di luar bagian yang diedit identik 100%",
                )
            )
        } else {
            val msg = "Terdeteksi $unexpectedDiffs byte berubah di luar slot moveset yang dipilih."
            checks.add(ValidationCheck("Proteksi Data Non-Target", false, msg))
            errors.add(msg)
        }

        // 6. Null-terminator check for edited C-strings
        var terminatorOk = true
        for (op in document.editHistory) {
            val afterIdx = op.targetOffset + op.newBytes.size
            if (op.newReference != null && afterIdx < curr.size) {
                // Only warn if slot appears immediately adjacent to non-null ASCII continuation
                val origAfter = if (afterIdx < orig.size) orig[afterIdx] else 0
                if (curr[afterIdx] != origAfter) {
                    terminatorOk = false
                }
            }
        }
        if (terminatorOk) {
            checks.add(ValidationCheck("Null Terminator Slot", true, "Batas string aman"))
        } else {
            val msg = "Null terminator di ujung slot berubah; periksa kembali referensi."
            checks.add(ValidationCheck("Null Terminator Slot", false, msg))
            errors.add(msg)
        }

        // 7. Informational warning if saving with zero edits
        if (document.editHistory.isEmpty() && totalModifiedBytes == 0) {
            val msg = "Tidak ada perubahan yang diterapkan (salinan identik dengan asli)."
            checks.add(ValidationCheck("Status Perubahan", true, msg, isWarningOnly = true))
            warnings.add(msg)
        }

        return ValidationReport(
            isValid = errors.isEmpty(),
            checks = checks,
            errors = errors,
            warnings = warnings,
            originalSha256 = document.originalSha256,
            currentSha256 = currSha,
            modifiedByteCount = totalModifiedBytes,
        )
    }
}
