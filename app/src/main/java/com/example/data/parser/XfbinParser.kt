package com.example.data.parser

import android.net.Uri
import com.example.data.binary.BinaryReader
import com.example.data.binary.BinaryWriter
import com.example.domain.model.CharacterInfo
import com.example.domain.model.Endianness
import com.example.domain.model.MovesetCategory
import com.example.domain.model.MovesetEntry
import com.example.domain.model.ParseMode
import com.example.domain.model.ParseResult
import com.example.domain.model.PatchMode
import com.example.domain.model.XfbinDocument
import com.example.domain.model.XfbinHeader
import com.example.domain.model.XfbinNode
import com.example.domain.model.XfbinReference

/**
 * Modular, lossless XFBIN (CyberConnect2 NUCC container) parser.
 *
 * Design principles:
 * - Always keeps the exact original byte array untouched.
 * - Parses NUCC header, string tables (chunk types, file paths, chunk names), and chunk records.
 * - Gracefully handles newer Storm Connections layout variations via tolerant scanning.
 * - Preserves all unrecognized chunks and binary regions so saving never drops data.
 * - Exposes clear diagnostics when a file is corrupt or invalid and allows Read-Only inspection.
 */
class XfbinParser(
    private val characterDetector: CharacterDetector = CharacterDetector,
    private val movesetDetector: MovesetDetector = MovesetDetector,
) {
    fun parse(
        fileName: String,
        rawBytes: ByteArray,
        uri: Uri? = null,
        forceReadOnly: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ParseResult {
        val startMs = System.currentTimeMillis()
        val diagnostics = mutableListOf<String>()

        if (rawBytes.isEmpty()) {
            return ParseResult.Failure(
                fileName = fileName,
                uri = uri,
                rawBytes = rawBytes,
                reason = "File kosong (0 byte).",
                technicalDetail = "Ukuran file tidak mencukupi untuk header XFBIN/NUCC.",
                canOpenReadOnly = false,
            )
        }

        if (rawBytes.size < 16) {
            return ParseResult.Failure(
                fileName = fileName,
                uri = uri,
                rawBytes = rawBytes,
                reason = "Header file terlalu pendek untuk format XFBIN.",
                technicalDetail = "Dibutuhkan minimal 16 byte, ditemukan ${rawBytes.size} byte.",
                canOpenReadOnly = forceReadOnly || rawBytes.isNotEmpty(),
            )
        }

        onProgress(0.10f, "Membaca header XFBIN…")
        val reader = BinaryReader(rawBytes, Endianness.BIG)
        val magic = reader.readAsciiFixed(0, 4)
        val isNuccMagic = magic == NUCC_MAGIC

        if (!isNuccMagic && !forceReadOnly) {
            return ParseResult.Failure(
                fileName = fileName,
                uri = uri,
                rawBytes = rawBytes,
                reason = "Signature magic file tidak valid (diharapkan \"NUCC\").",
                technicalDetail = "Byte awal: \"${magic.filter { it.code in 32..126 }}\" (${reader.toHexPreview(0, 8)}). File ini mungkin bukan .xfbin, terkompresi, atau rusak.",
                canOpenReadOnly = true,
            )
        }

        val sha256 = BinaryWriter.sha256(rawBytes)
        var parseMode = if (isNuccMagic) ParseMode.NUCC_STRICT else ParseMode.READ_ONLY_FALLBACK
        if (forceReadOnly) {
            parseMode = ParseMode.READ_ONLY_FALLBACK
            diagnostics.add("Dibuka dalam mode Read-Only atas pilihan pengguna.")
        }

        // Parse header fields
        val headerVersion = reader.readInt32(4)
        val headerFlags = reader.readInt32(8)
        val chunkTableStart = if (reader.canRead(12, 4) && reader.readInt32(12) == 0) 16 else 12

        val parsedTable = if (isNuccMagic) {
            onProgress(0.25f, "Membaca tabel chunk & string NUCC…")
            tryParseNuccIndexTable(reader, chunkTableStart, diagnostics)
        } else {
            diagnostics.add("Header bukan NUCC standar — menggunakan pemindaian Read-Only.")
            null
        }

        if (isNuccMagic && parsedTable == null && !forceReadOnly) {
            parseMode = ParseMode.NUCC_TOLERANT
            diagnostics.add("Variasi tabel NUCC tidak standar terdeteksi. Mode pemindaian toleran diaktifkan agar data tetap aman.")
        }

        val header = XfbinHeader(
            magic = if (isNuccMagic) NUCC_MAGIC else reader.toHexPreview(0, 4),
            version = headerVersion,
            flags = headerFlags,
            headerSize = chunkTableStart,
            fileSize = rawBytes.size.toLong(),
            chunkTableOffset = chunkTableStart.toLong(),
            chunkTypeCount = parsedTable?.chunkTypes?.size ?: 0,
            filePathCount = parsedTable?.filePaths?.size ?: 0,
            chunkNameCount = parsedTable?.chunkNames?.size ?: 0,
            chunkMapCount = parsedTable?.chunkMapCount ?: 0,
            endianness = Endianness.BIG,
            isValidNuccMagic = isNuccMagic,
        )

        // Extract nodes (chunks)
        onProgress(0.45f, "Memetakan node & offset…")
        val nodes: List<XfbinNode> = if (parsedTable != null && parsedTable.nodes.isNotEmpty()) {
            parsedTable.nodes
        } else {
            buildFallbackNodes(reader, fileName, chunkTableStart, diagnostics)
        }

        // Scan references, pointers, functions, and moveset entries inside nodes
        onProgress(0.70f, "Mendeteksi karakter & moveset…")
        val scanResult = scanMovesetsAndReferences(
            reader = reader,
            fileName = fileName,
            nodes = nodes,
            isReadOnly = forceReadOnly || parseMode == ParseMode.READ_ONLY_FALLBACK,
            diagnostics = diagnostics,
        )

        // Aggregate detected characters
        onProgress(0.90f, "Menyusun informasi karakter…")
        val characters = buildCharacterSummaries(fileName, nodes, scanResult.movesets)
        val unrecognizedRegions = nodes.count { !it.isRecognized }
        val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        if (scanResult.movesets.isEmpty()) {
            diagnostics.add("Tidak ada token moveset standar yang dikenali secara otomatis; seluruh node tetap dipertahankan utuh.")
        }

        onProgress(1.0f, "Selesai (${durationMs} ms)")

        val document = XfbinDocument(
            uri = uri,
            fileName = fileName,
            parseMode = parseMode,
            header = header,
            nodes = nodes,
            references = scanResult.references,
            characters = characters,
            movesets = scanResult.movesets,
            originalBytes = rawBytes.copyOf(),
            workingBytes = rawBytes.copyOf(),
            originalSha256 = sha256,
            unrecognizedByteRegions = unrecognizedRegions,
            parseDurationMs = durationMs,
            diagnostics = diagnostics,
            isReadOnly = forceReadOnly || parseMode == ParseMode.READ_ONLY_FALLBACK,
        )
        return ParseResult.Success(document)
    }

    private data class NuccTableResult(
        val chunkTypes: List<String>,
        val filePaths: List<String>,
        val chunkNames: List<String>,
        val chunkMapCount: Int,
        val nodes: List<XfbinNode>,
    )

    /**
     * Parses the CyberConnect2 NUCC chunk index table and subsequent chunk records.
     * Standard layout after header:
     *   uint32 chunkTableSize
     *   uint32 chunkTypeCount, chunkTypeTableSize
     *   uint32 filePathCount, filePathTableSize
     *   uint32 chunkNameCount, chunkNameTableSize
     *   uint32 chunkMapCount, chunkMapSize, ...
     * Falls back cleanly to null if lengths exceed bounds or look corrupted.
     */
    private fun tryParseNuccIndexTable(
        reader: BinaryReader,
        tableStart: Int,
        diagnostics: MutableList<String>,
    ): NuccTableResult? {
        return try {
            if (!reader.canRead(tableStart, 28)) return null
            val chunkTableSize = reader.readInt32(tableStart)
            if (chunkTableSize <= 0 || chunkTableSize > reader.size) return null

            val chunkTypeCount = reader.readInt32(tableStart + 4)
            val chunkTypeSize = reader.readInt32(tableStart + 8)
            val filePathCount = reader.readInt32(tableStart + 12)
            val filePathSize = reader.readInt32(tableStart + 16)
            val chunkNameCount = reader.readInt32(tableStart + 20)
            val chunkNameSize = reader.readInt32(tableStart + 24)

            if (chunkTypeCount !in 0..4096 || filePathCount !in 0..16384 || chunkNameCount !in 0..32768) {
                return null
            }

            // Detect 32-byte vs 44-byte index header block by probing string section start
            val headerBlockSize = if (reader.canRead(tableStart + 44, 4) &&
                reader.readAsciiFixed(tableStart + 44, 4).startsWith("nucc")
            ) {
                44
            } else if (reader.canRead(tableStart + 28, 4) &&
                reader.readAsciiFixed(tableStart + 28, 4).startsWith("nucc")
            ) {
                28
            } else {
                // Probe forward up to 64 bytes for first "nuccChunk" string
                var found = -1
                for (delta in 28..64 step 4) {
                    if (reader.canRead(tableStart + delta, 4) &&
                        reader.readAsciiFixed(tableStart + delta, 4).startsWith("nucc")
                    ) {
                        found = delta
                        break
                    }
                }
                if (found < 0) return null
                found
            }

            val chunkMapCount = if (headerBlockSize >= 32 && reader.canRead(tableStart + 28, 4)) {
                reader.readInt32(tableStart + 28).coerceIn(0, 65536)
            } else {
                0
            }

            var cursor = tableStart + headerBlockSize
            val chunkTypes = readStringTable(reader, cursor, chunkTypeSize, chunkTypeCount)
            cursor += chunkTypeSize.coerceAtLeast(0)

            val filePaths = readStringTable(reader, cursor, filePathSize, filePathCount)
            cursor += filePathSize.coerceAtLeast(0)

            val chunkNames = readStringTable(reader, cursor, chunkNameSize, chunkNameCount)
            cursor += chunkNameSize.coerceAtLeast(0)

            // Move past alignment / chunkMap metadata to start of chunk records
            val chunkRecordsStart = (tableStart + chunkTableSize).coerceAtMost(reader.size)
            val nodes = mutableListOf<XfbinNode>()

            var recordCursor = chunkRecordsStart
            var idx = 0
            while (reader.canRead(recordCursor, 12) && idx < MAX_NODES) {
                val payloadSize = reader.readInt32(recordCursor)
                val mapIdx = reader.readInt32(recordCursor + 4)
                val version = reader.readUInt16(recordCursor + 8)
                val payloadOffset = recordCursor + 12

                if (payloadSize < 0 || payloadOffset.toLong() + payloadSize.toLong() > reader.size.toLong()) {
                    diagnostics.add("Record chunk #$idx melewati batas file di 0x${recordCursor.toString(16)}; sisa data dipertahankan apa adanya.")
                    break
                }

                val name = chunkNames.getOrNull(mapIdx)
                    ?: chunkNames.getOrNull(idx)
                    ?: "chunk_${idx.toString().padStart(3, '0')}"
                val type = chunkTypes.getOrNull(mapIdx % chunkTypes.size.coerceAtLeast(1))
                    ?: "nuccChunkUnknown"
                val path = filePaths.getOrNull(mapIdx)
                    ?: filePaths.firstOrNull()
                    ?: ""

                val recognized = type.startsWith("nuccChunk") && !type.contains("Unknown")
                val charId = characterDetector.extractCharacterId(name)
                    ?: characterDetector.extractCharacterId(path)
                val isMoveset = isMovesetNodeName(name, path, type)

                nodes.add(
                    XfbinNode(
                        index = idx,
                        name = name,
                        chunkType = type,
                        filePath = path,
                        headerOffset = recordCursor,
                        payloadOffset = payloadOffset,
                        payloadSize = payloadSize,
                        chunkMapIndex = mapIdx,
                        version = version,
                        isRecognized = recognized,
                        isMovesetContainer = isMoveset,
                        detectedCharacterId = charId,
                    )
                )

                recordCursor = payloadOffset + payloadSize
                idx++
            }

            if (nodes.isEmpty() && chunkRecordsStart < reader.size) {
                // Single preserved payload node for unrecognized record layout
                nodes.add(
                    XfbinNode(
                        index = 0,
                        name = chunkNames.firstOrNull() ?: "nucc_payload",
                        chunkType = chunkTypes.firstOrNull() ?: "nuccChunkBinary",
                        filePath = filePaths.firstOrNull() ?: "",
                        headerOffset = chunkRecordsStart,
                        payloadOffset = chunkRecordsStart,
                        payloadSize = reader.size - chunkRecordsStart,
                        chunkMapIndex = 0,
                        version = 0,
                        isRecognized = chunkTypes.isNotEmpty(),
                        isMovesetContainer = true,
                        detectedCharacterId = chunkNames.firstNotNullOfOrNull { characterDetector.extractCharacterId(it) }
                            ?: filePaths.firstNotNullOfOrNull { characterDetector.extractCharacterId(it) },
                    )
                )
            }

            NuccTableResult(
                chunkTypes = chunkTypes,
                filePaths = filePaths,
                chunkNames = chunkNames,
                chunkMapCount = chunkMapCount,
                nodes = nodes,
            )
        } catch (e: Exception) {
            diagnostics.add("Gagal membaca index table NUCC: ${e.message}")
            null
        }
    }

    private fun readStringTable(
        reader: BinaryReader,
        startOffset: Int,
        byteSize: Int,
        maxCount: Int,
    ): List<String> {
        if (byteSize <= 0 || maxCount <= 0 || !reader.canRead(startOffset, byteSize)) {
            return emptyList()
        }
        val list = mutableListOf<String>()
        val end = startOffset + byteSize
        var cursor = startOffset
        while (cursor < end && list.size < maxCount) {
            val (str, next) = reader.readCString(cursor, maxLength = (end - cursor).coerceAtMost(512))
            if (str.isNotEmpty()) {
                list.add(str)
            }
            if (next <= cursor) break
            cursor = next
        }
        return list
    }

    private fun buildFallbackNodes(
        reader: BinaryReader,
        fileName: String,
        startOffset: Int,
        diagnostics: MutableList<String>,
    ): List<XfbinNode> {
        val safeStart = startOffset.coerceIn(0, reader.size)
        val bodySize = (reader.size - safeStart).coerceAtLeast(0)
        val charId = characterDetector.extractCharacterId(fileName)
        diagnostics.add("Struktur chunk dikemas sebagai 1 node biner utuh untuk menjaga integritas file.")
        return listOf(
            XfbinNode(
                index = 0,
                name = fileName.substringBeforeLast('.'),
                chunkType = "rawPayload",
                filePath = fileName,
                headerOffset = safeStart,
                payloadOffset = safeStart,
                payloadSize = bodySize,
                chunkMapIndex = 0,
                version = 0,
                isRecognized = false,
                isMovesetContainer = true,
                detectedCharacterId = charId,
            )
        )
    }

    private data class ScanResult(
        val references: List<XfbinReference>,
        val movesets: List<MovesetEntry>,
    )

    private fun scanMovesetsAndReferences(
        reader: BinaryReader,
        fileName: String,
        nodes: List<XfbinNode>,
        isReadOnly: Boolean,
        diagnostics: MutableList<String>,
    ): ScanResult {
        val references = mutableListOf<XfbinReference>()
        val movesets = mutableListOf<MovesetEntry>()
        val fallbackCharId = characterDetector.extractCharacterId(fileName)
            ?: fileName.substringBeforeLast('.').take(16).ifBlank { "unknown_char" }

        for (node in nodes) {
            if (node.payloadSize <= 0 || !reader.canRead(node.payloadOffset, node.payloadSize)) continue
            if (movesets.size >= MAX_MOVESETS) {
                diagnostics.add("Batas tampilan $MAX_MOVESETS entri tercapai untuk menjaga performa UI.")
                break
            }

            // Skip known non-moveset textures/audio chunks during deep moveset extraction
            if (node.chunkType.contains("Texture", ignoreCase = true) ||
                node.chunkType.contains("Material", ignoreCase = true)
            ) {
                continue
            }

            val foundStrings = reader.findAsciiStrings(
                startOffset = node.payloadOffset,
                endOffset = node.payloadOffset + node.payloadSize,
                minLength = 3,
                maxLength = 96,
            )

            val nodeCharId = node.detectedCharacterId
                ?: foundStrings.firstNotNullOfOrNull { characterDetector.extractCharacterId(it.value) }
                ?: fallbackCharId

            val (charDisplayName, _) = characterDetector.resolveDisplayName(nodeCharId)

            var i = 0
            while (i < foundStrings.size && movesets.size < MAX_MOVESETS) {
                val token = foundStrings[i]
                val nextToken = foundStrings.getOrNull(i + 1)

                val category = movesetDetector.classify(token.value)
                val looksRelevant = category != MovesetCategory.UNKNOWN ||
                    movesetDetector.looksLikeMovesetToken(token.value) ||
                    node.isMovesetContainer

                // Always track meaningful strings as references
                val ptrInfo = probeNearbyPointer(reader, token.offset, token.slotCapacity, node)
                val refId = "ref_${node.index}_${token.offset.toString(16)}"

                if (looksRelevant && !token.value.startsWith("nuccChunk")) {
                    references.add(
                        XfbinReference(
                            id = refId,
                            value = token.value,
                            offset = token.offset,
                            length = token.textLength,
                            pointerValue = ptrInfo?.first,
                            pointerOffset = ptrInfo?.second,
                            nodeIndex = node.index,
                        )
                    )

                    // Check if adjacent token acts as the reference/function pair
                    // (do not swallow a token that is itself a distinct moveset category)
                    val nextCategory = nextToken?.let { movesetDetector.classify(it.value) }
                    val hasPairedReference = nextToken != null &&
                        nextCategory == MovesetCategory.UNKNOWN &&
                        nextToken.offset > token.offset &&
                        (nextToken.offset - (token.offset + token.textLength)) <= 24 &&
                        isLikelyReferenceValue(nextToken.value)

                    val refStr = if (hasPairedReference) nextToken!!.value else token.value
                    val refOff = if (hasPairedReference) nextToken!!.offset else token.offset
                    val refCap = if (hasPairedReference) nextToken!!.slotCapacity else token.slotCapacity

                    val tokenCharId = characterDetector.extractCharacterId(token.value)
                        ?: characterDetector.extractCharacterId(refStr)
                        ?: nodeCharId
                    val (resolvedCharName, _) = characterDetector.resolveDisplayName(tokenCharId)

                    val patchMode = when {
                        !isReadOnly && refCap >= 3 && ptrInfo != null -> PatchMode.STRING_AND_POINTER
                        !isReadOnly && refCap >= 3 -> PatchMode.FIXED_CSTRING
                        !isReadOnly && ptrInfo != null -> PatchMode.UINT32_POINTER
                        else -> PatchMode.NONE
                    }

                    val isEditable = !isReadOnly && patchMode != PatchMode.NONE
                    val restrictionReason = when {
                        isReadOnly -> "File dibuka dalam mode Read-Only."
                        patchMode == PatchMode.NONE -> "Slot terlalu pendek atau tidak memiliki pointer/reference aman."
                        else -> null
                    }

                    val hex = reader.toHexPreview(refOff, refCap.coerceAtLeast(token.textLength))
                    val isFunctionLike = token.value.contains("fnc", ignoreCase = true) ||
                        token.value.contains("func", ignoreCase = true) ||
                        token.value.contains("act", ignoreCase = true) ||
                        token.value.contains("mot", ignoreCase = true) ||
                        token.value.contains("prm", ignoreCase = true)

                    val entryId = "mv_${node.index}_${token.offset.toString(16)}"
                    movesets.add(
                        MovesetEntry(
                            id = entryId,
                            category = category,
                            displayName = movesetDetector.buildDisplayName(category, token.value),
                            internalName = token.value,
                            characterId = tokenCharId,
                            characterName = resolvedCharName,
                            nodeIndex = node.index,
                            nodeName = node.name,
                            offset = token.offset,
                            length = token.textLength,
                            pointerValue = ptrInfo?.first,
                            pointerOffset = ptrInfo?.second,
                            reference = refStr,
                            referenceOffset = refOff,
                            referenceLength = refCap,
                            functionName = if (isFunctionLike || hasPairedReference) token.value else null,
                            functionOffset = if (isFunctionLike || hasPairedReference) token.offset else null,
                            functionLength = if (isFunctionLike || hasPairedReference) token.slotCapacity else null,
                            isEditable = isEditable,
                            editRestrictionReason = restrictionReason,
                            originalValueHex = hex,
                            currentValueHex = hex,
                            endianness = reader.endianness,
                            patchMode = patchMode,
                        )
                    )

                    if (hasPairedReference) {
                        i++ // consume paired token
                    }
                }
                i++
            }

            // Ensure non-empty node metadata even when no ASCII moveset strings exist
            if (movesets.none { it.nodeIndex == node.index } && node.isMovesetContainer) {
                val hex = reader.toHexPreview(node.payloadOffset, node.payloadSize)
                movesets.add(
                    MovesetEntry(
                        id = "node_${node.index}_${node.payloadOffset.toString(16)}",
                        category = MovesetCategory.UNKNOWN,
                        displayName = "Unknown Moveset",
                        internalName = node.name,
                        characterId = nodeCharId,
                        characterName = charDisplayName,
                        nodeIndex = node.index,
                        nodeName = node.name,
                        offset = node.payloadOffset,
                        length = node.payloadSize,
                        pointerValue = null,
                        pointerOffset = null,
                        reference = null,
                        referenceOffset = null,
                        referenceLength = null,
                        functionName = null,
                        functionOffset = null,
                        functionLength = null,
                        isEditable = false,
                        editRestrictionReason = "Node biner belum memiliki signature referensi moveset yang dikenali. Data tetap dipertahankan utuh.",
                        originalValueHex = hex,
                        currentValueHex = hex,
                        endianness = reader.endianness,
                        patchMode = PatchMode.NONE,
                    )
                )
            }
        }

        // Keep recognized movesets sorted neatly first, followed by Unknown Moveset entries
        val sortedMovesets = movesets.sortedWith(
            compareBy<MovesetEntry> { it.category.sortOrder }
                .thenBy { it.characterId }
                .thenBy { it.offset }
        )
        return ScanResult(references = references, movesets = sortedMovesets)
    }

    /**
     * Checks the aligned 4-byte slot immediately after a token or its null padding
     * to see if a valid uint32 pointer / reference ID sits there.
     */
    private fun probeNearbyPointer(
        reader: BinaryReader,
        tokenOffset: Int,
        slotCapacity: Int,
        node: XfbinNode,
    ): Pair<Long, Int>? {
        val nodeEnd = node.payloadOffset + node.payloadSize
        // Look at 4-byte aligned offset after the token null terminator
        val afterToken = tokenOffset + slotCapacity + 1
        val aligned = (afterToken + 3) and 3.inv()
        if (aligned in (node.payloadOffset)..(nodeEnd - 4) && reader.canRead(aligned, 4)) {
            val value = reader.readUInt32(aligned)
            // Treat plausible non-zero IDs / offsets (not ASCII text) as pointers
            if (value in 1L..0x0FFFFFFFL) {
                return value to aligned
            }
        }
        return null
    }

    private fun isLikelyReferenceValue(value: String): Boolean {
        val lower = value.lowercase()
        return lower.startsWith("ref_") || lower.contains("_ref") || lower.contains("/")
    }

    private fun isMovesetNodeName(name: String, path: String, type: String): Boolean {
        val combined = "$name $path $type".lowercase()
        if (combined.contains("texture") || combined.contains("sound") || combined.contains("stage")) {
            return false
        }
        return combined.contains("prm") ||
            combined.contains("mot") ||
            combined.contains("skl") ||
            combined.contains("act") ||
            combined.contains("cmb") ||
            combined.contains("awk") ||
            combined.contains("oug") ||
            combined.contains("moveset") ||
            combined.contains("binary") ||
            combined.contains("param")
    }

    private fun buildCharacterSummaries(
        fileName: String,
        nodes: List<XfbinNode>,
        movesets: List<MovesetEntry>,
    ): List<CharacterInfo> {
        val groupedMovesets = movesets.groupBy { it.characterId }
        val ids = linkedSetOf<String>()
        nodes.mapNotNullTo(ids) { it.detectedCharacterId }
        ids.addAll(groupedMovesets.keys)

        if (ids.isEmpty()) {
            val fallback = fileName.substringBeforeLast('.').ifBlank { "unknown_char" }
            ids.add(fallback)
        }

        return ids.map { id ->
            val (displayName, isKnown) = characterDetector.resolveDisplayName(id)
            val charNodes = nodes.filter {
                it.detectedCharacterId.equals(id, ignoreCase = true) ||
                    it.name.contains(id, ignoreCase = true)
            }
            val charMovesets = groupedMovesets[id].orEmpty()
            CharacterInfo(
                internalId = id,
                displayName = displayName,
                isKnownName = isKnown,
                nodeCount = charNodes.size.coerceAtLeast(if (charMovesets.isNotEmpty()) 1 else 0),
                movesetCount = charMovesets.size,
                sourcePaths = charNodes.mapNotNull { it.filePath.takeIf(String::isNotBlank) }.distinct().take(4),
            )
        }.sortedWith(compareByDescending<CharacterInfo> { it.movesetCount }.thenBy { it.displayName })
    }

    companion object {
        const val NUCC_MAGIC = "NUCC"
        private const val MAX_NODES = 1024
        private const val MAX_MOVESETS = 1500
    }
}
