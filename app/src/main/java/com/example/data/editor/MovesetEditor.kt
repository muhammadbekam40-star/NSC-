package com.example.data.editor

import com.example.data.binary.BinaryReader
import com.example.data.binary.BinaryWriter
import com.example.domain.model.EditOperation
import com.example.domain.model.MovesetEntry
import com.example.domain.model.PatchMode
import com.example.domain.model.ReplaceResult
import com.example.domain.model.XfbinDocument
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Performs safe, reversible, fixed-slot moveset reference replacements
 * without shifting offsets or altering bytes outside the edited slots.
 */
class MovesetEditor {

    fun replace(
        document: XfbinDocument,
        sourceEntry: MovesetEntry,
        targetEntry: MovesetEntry,
        sourceLabel: String,
    ): ReplaceResult {
        if (document.isReadOnly) {
            return ReplaceResult(
                success = false,
                message = "File sedang dalam mode Read-Only. Perubahan tidak diizinkan.",
            )
        }
        if (!targetEntry.isEditable) {
            return ReplaceResult(
                success = false,
                message = targetEntry.editRestrictionReason
                    ?: "Moveset tujuan tidak memiliki slot aman untuk diedit.",
            )
        }

        val working = document.workingBytes.copyOf()
        val writer = BinaryWriter(working, targetEntry.endianness)
        val reader = BinaryReader(working, targetEntry.endianness)

        val targetRefOffset = targetEntry.referenceOffset ?: targetEntry.offset
        val targetRefCap = targetEntry.referenceLength ?: targetEntry.length
        val newRefValue = sourceEntry.reference ?: sourceEntry.internalName

        val originalSlotBytes: ByteArray
        val newSlotBytes: ByteArray
        var patchedPtrOffset: Int? = null
        var originalPtrBytes: ByteArray? = null
        var newPtrBytes: ByteArray? = null
        var updatedRefText = targetEntry.reference
        var updatedPtrVal = targetEntry.pointerValue

        try {
            when (targetEntry.patchMode) {
                PatchMode.FIXED_CSTRING, PatchMode.STRING_AND_POINTER -> {
                    val encoded = newRefValue.toByteArray(StandardCharsets.US_ASCII)
                    if (encoded.size > targetRefCap) {
                        return ReplaceResult(
                            success = false,
                            message = "Referensi sumber \"$newRefValue\" (${encoded.size} byte) melebihi kapasitas slot tujuan \"$targetRefCap\" byte. Replace dibatalkan agar struktur file tetap aman.",
                        )
                    }
                    originalSlotBytes = reader.readBytes(targetRefOffset, targetRefCap)
                    val ok = writer.writeFixedCString(targetRefOffset, targetRefCap, newRefValue)
                    if (!ok) {
                        return ReplaceResult(
                            success = false,
                            message = "Gagal menulis referensi baru ke slot biner.",
                        )
                    }
                    newSlotBytes = reader.readBytes(targetRefOffset, targetRefCap)
                    updatedRefText = newRefValue

                    if (targetEntry.patchMode == PatchMode.STRING_AND_POINTER &&
                        targetEntry.pointerOffset != null &&
                        sourceEntry.pointerValue != null
                    ) {
                        patchedPtrOffset = targetEntry.pointerOffset
                        originalPtrBytes = reader.readBytes(patchedPtrOffset, 4)
                        writer.writeUInt32(patchedPtrOffset, sourceEntry.pointerValue, targetEntry.endianness)
                        newPtrBytes = reader.readBytes(patchedPtrOffset, 4)
                        updatedPtrVal = sourceEntry.pointerValue
                    }
                }

                PatchMode.UINT32_POINTER -> {
                    val ptrOff = targetEntry.pointerOffset
                        ?: return ReplaceResult(false, message = "Offset pointer tujuan tidak tersedia.")
                    val newPtr = sourceEntry.pointerValue
                        ?: return ReplaceResult(false, message = "Moveset sumber tidak memiliki nilai pointer 32-bit.")
                    originalSlotBytes = reader.readBytes(ptrOff, 4)
                    writer.writeUInt32(ptrOff, newPtr, targetEntry.endianness)
                    newSlotBytes = reader.readBytes(ptrOff, 4)
                    patchedPtrOffset = ptrOff
                    originalPtrBytes = originalSlotBytes
                    newPtrBytes = newSlotBytes
                    updatedPtrVal = newPtr
                }

                PatchMode.NONE -> {
                    return ReplaceResult(
                        success = false,
                        message = "Slot tujuan tidak mendukung mode patch otomatis.",
                    )
                }
            }
        } catch (e: Exception) {
            return ReplaceResult(
                success = false,
                message = "Gagal memodifikasi buffer biner: ${e.message}",
            )
        }

        val updatedBytes = writer.toByteArray()
        val updatedHex = BinaryReader(updatedBytes, targetEntry.endianness)
            .toHexPreview(targetRefOffset, targetRefCap.coerceAtLeast(targetEntry.length))

        val op = EditOperation(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            targetEntryId = targetEntry.id,
            targetSummary = "${targetEntry.characterId} • ${targetEntry.displayName}",
            sourceSummary = sourceLabel,
            targetOffset = if (targetEntry.patchMode == PatchMode.UINT32_POINTER) {
                patchedPtrOffset ?: targetRefOffset
            } else {
                targetRefOffset
            },
            originalBytes = originalSlotBytes,
            newBytes = newSlotBytes,
            pointerOffset = if (targetEntry.patchMode == PatchMode.STRING_AND_POINTER) patchedPtrOffset else null,
            originalPointerBytes = if (targetEntry.patchMode == PatchMode.STRING_AND_POINTER) originalPtrBytes else null,
            newPointerBytes = if (targetEntry.patchMode == PatchMode.STRING_AND_POINTER) newPtrBytes else null,
            originalReference = targetEntry.reference,
            newReference = updatedRefText,
            originalPointerValue = targetEntry.pointerValue,
            newPointerValue = updatedPtrVal,
        )

        val updatedMovesets = document.movesets.map { entry ->
            if (entry.id == targetEntry.id) {
                entry.copy(
                    reference = updatedRefText,
                    pointerValue = updatedPtrVal,
                    currentValueHex = updatedHex,
                    isModified = true,
                    replacedFromSummary = sourceLabel,
                )
            } else {
                entry
            }
        }

        val updatedDoc = document.copy(
            workingBytes = updatedBytes,
            movesets = updatedMovesets,
            editHistory = document.editHistory + op,
        )

        return ReplaceResult(
            success = true,
            updatedDocument = updatedDoc,
            message = "Moveset diganti: ${targetEntry.displayName} ← $sourceLabel",
        )
    }

    fun restoreEntry(document: XfbinDocument, entryId: String): XfbinDocument {
        val target = document.movesets.find { it.id == entryId } ?: return document
        val opsForEntry = document.editHistory.filter { it.targetEntryId == entryId }
        if (opsForEntry.isEmpty()) return document

        val working = document.workingBytes.copyOf()
        val writer = BinaryWriter(working, target.endianness)

        // Restore byte slices directly from immutable originalBytes snapshot
        for (op in opsForEntry.asReversed()) {
            val origSlice = document.originalBytes.copyOfRange(op.targetOffset, op.targetOffset + op.originalBytes.size)
            writer.writeBytes(op.targetOffset, origSlice)
            if (op.pointerOffset != null && op.originalPointerBytes != null) {
                val origPtr = document.originalBytes.copyOfRange(
                    op.pointerOffset,
                    op.pointerOffset + op.originalPointerBytes.size,
                )
                writer.writeBytes(op.pointerOffset, origPtr)
            }
        }

        val firstOp = opsForEntry.first()
        val restoredBytes = writer.toByteArray()
        val updatedMovesets = document.movesets.map { entry ->
            if (entry.id == entryId) {
                entry.copy(
                    reference = firstOp.originalReference ?: entry.reference,
                    pointerValue = firstOp.originalPointerValue ?: entry.pointerValue,
                    currentValueHex = entry.originalValueHex,
                    isModified = false,
                    replacedFromSummary = null,
                )
            } else {
                entry
            }
        }

        return document.copy(
            workingBytes = restoredBytes,
            movesets = updatedMovesets,
            editHistory = document.editHistory.filterNot { it.targetEntryId == entryId },
        )
    }

    fun restoreAll(document: XfbinDocument): XfbinDocument {
        if (document.editHistory.isEmpty()) return document
        val firstOpsByEntry = document.editHistory.groupBy { it.targetEntryId }.mapValues { it.value.first() }
        val updatedMovesets = document.movesets.map { entry ->
            val firstOp = firstOpsByEntry[entry.id]
            if (firstOp != null) {
                entry.copy(
                    reference = firstOp.originalReference ?: entry.reference,
                    pointerValue = firstOp.originalPointerValue ?: entry.pointerValue,
                    currentValueHex = entry.originalValueHex,
                    isModified = false,
                    replacedFromSummary = null,
                )
            } else {
                entry
            }
        }
        return document.copy(
            workingBytes = document.originalBytes.copyOf(),
            movesets = updatedMovesets,
            editHistory = emptyList(),
        )
    }
}
