package com.example.domain.model

import android.net.Uri

enum class Endianness {
    BIG,
    LITTLE,
}

enum class ParseMode {
    NUCC_STRICT,
    NUCC_TOLERANT,
    READ_ONLY_FALLBACK,
}

enum class PatchMode {
    FIXED_CSTRING,
    UINT32_POINTER,
    STRING_AND_POINTER,
    NONE,
}

enum class MovesetCategory(
    val displayLabel: String,
    val shortBadge: String,
    val sortOrder: Int,
) {
    COMBO_1("Combo 1", "CMB1", 1),
    COMBO_2("Combo 2", "CMB2", 2),
    COMBO_3("Combo 3", "CMB3", 3),
    AIR_COMBO("Air Combo", "AIR", 4),
    THROW("Throw", "THW", 5),
    NINJUTSU_1("Ninjutsu 1", "NIN1", 6),
    NINJUTSU_2("Ninjutsu 2", "NIN2", 7),
    ULTIMATE_JUTSU("Ultimate Jutsu", "ULT", 8),
    AWAKENING("Awakening", "AWK", 9),
    LEADER_SWITCH("Leader Switch", "SWC", 10),
    UNKNOWN("Unknown Moveset", "UNK", 99),
}

data class XfbinHeader(
    val magic: String,
    val version: Int,
    val flags: Int,
    val headerSize: Int,
    val fileSize: Long,
    val chunkTableOffset: Long,
    val chunkTypeCount: Int,
    val filePathCount: Int,
    val chunkNameCount: Int,
    val chunkMapCount: Int,
    val endianness: Endianness,
    val isValidNuccMagic: Boolean,
)

data class XfbinNode(
    val index: Int,
    val name: String,
    val chunkType: String,
    val filePath: String,
    val headerOffset: Int,
    val payloadOffset: Int,
    val payloadSize: Int,
    val chunkMapIndex: Int,
    val version: Int,
    val isRecognized: Boolean,
    val isMovesetContainer: Boolean,
    val detectedCharacterId: String?,
)

data class XfbinReference(
    val id: String,
    val value: String,
    val offset: Int,
    val length: Int,
    val pointerValue: Long?,
    val pointerOffset: Int?,
    val nodeIndex: Int,
)

data class CharacterInfo(
    val internalId: String,
    val displayName: String,
    val isKnownName: Boolean,
    val nodeCount: Int,
    val movesetCount: Int,
    val sourcePaths: List<String>,
)

data class MovesetEntry(
    val id: String,
    val category: MovesetCategory,
    val displayName: String,
    val internalName: String,
    val characterId: String,
    val characterName: String,
    val nodeIndex: Int,
    val nodeName: String,
    val offset: Int,
    val length: Int,
    val pointerValue: Long?,
    val pointerOffset: Int?,
    val reference: String?,
    val referenceOffset: Int?,
    val referenceLength: Int?,
    val functionName: String?,
    val functionOffset: Int?,
    val functionLength: Int?,
    val isEditable: Boolean,
    val editRestrictionReason: String?,
    val originalValueHex: String,
    val currentValueHex: String,
    val isModified: Boolean = false,
    val replacedFromSummary: String? = null,
    val endianness: Endianness = Endianness.BIG,
    val patchMode: PatchMode = PatchMode.NONE,
)

data class EditOperation(
    val id: String,
    val timestampMs: Long,
    val targetEntryId: String,
    val targetSummary: String,
    val sourceSummary: String,
    val targetOffset: Int,
    val originalBytes: ByteArray,
    val newBytes: ByteArray,
    val pointerOffset: Int? = null,
    val originalPointerBytes: ByteArray? = null,
    val newPointerBytes: ByteArray? = null,
    val originalReference: String? = null,
    val newReference: String? = null,
    val originalPointerValue: Long? = null,
    val newPointerValue: Long? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EditOperation) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

data class ValidationCheck(
    val name: String,
    val passed: Boolean,
    val detail: String,
    val isWarningOnly: Boolean = false,
)

data class ValidationReport(
    val isValid: Boolean,
    val checks: List<ValidationCheck>,
    val errors: List<String>,
    val warnings: List<String>,
    val originalSha256: String,
    val currentSha256: String,
    val modifiedByteCount: Int,
)

data class BackupRecord(
    val id: String,
    val fileName: String,
    val backupPath: String,
    val createdAtMs: Long,
    val fileSizeBytes: Long,
    val sha256Short: String,
    val editCount: Int,
)

data class XfbinDocument(
    val uri: Uri?,
    val fileName: String,
    val parseMode: ParseMode,
    val header: XfbinHeader,
    val nodes: List<XfbinNode>,
    val references: List<XfbinReference>,
    val characters: List<CharacterInfo>,
    val movesets: List<MovesetEntry>,
    val originalBytes: ByteArray,
    val workingBytes: ByteArray,
    val originalSha256: String,
    val unrecognizedByteRegions: Int,
    val parseDurationMs: Long,
    val diagnostics: List<String>,
    val isReadOnly: Boolean,
    val editHistory: List<EditOperation> = emptyList(),
) {
    val modifiedCount: Int
        get() = movesets.count { it.isModified }

    val hasUnsavedChanges: Boolean
        get() = editHistory.isNotEmpty()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is XfbinDocument) return false
        return uri == other.uri &&
            fileName == other.fileName &&
            originalSha256 == other.originalSha256 &&
            parseMode == other.parseMode &&
            isReadOnly == other.isReadOnly &&
            editHistory.size == other.editHistory.size &&
            movesets == other.movesets
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + originalSha256.hashCode()
        result = 31 * result + editHistory.size
        result = 31 * result + movesets.hashCode()
        return result
    }
}

sealed interface ParseResult {
    data class Success(val document: XfbinDocument) : ParseResult

    data class Failure(
        val fileName: String,
        val uri: Uri?,
        val rawBytes: ByteArray?,
        val reason: String,
        val technicalDetail: String,
        val canOpenReadOnly: Boolean,
    ) : ParseResult
}

data class ReplaceResult(
    val success: Boolean,
    val updatedDocument: XfbinDocument? = null,
    val message: String,
)

data class SaveResult(
    val success: Boolean,
    val message: String,
    val validationReport: ValidationReport? = null,
    val backupRecord: BackupRecord? = null,
    val savedFileName: String? = null,
)
