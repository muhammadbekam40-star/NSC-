package com.example

import com.example.data.binary.BinaryWriter
import com.example.data.editor.MovesetEditor
import com.example.data.editor.ValidationManager
import com.example.data.parser.CharacterDetector
import com.example.data.parser.MovesetDetector
import com.example.data.parser.XfbinParser
import com.example.domain.model.MovesetCategory
import com.example.domain.model.ParseMode
import com.example.domain.model.ParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class XfbinEngineTest {

    private val parser = XfbinParser()
    private val editor = MovesetEditor()
    private val validator = ValidationManager()

    @Test
    fun `parses valid NUCC container and detects characters and movesets`() {
        val bytes = buildSyntheticNuccXfbin()
        val result = parser.parse("2nrt_prmmot.xfbin", bytes)

        assertTrue(result is ParseResult.Success)
        val doc = (result as ParseResult.Success).document
        assertEquals(ParseMode.NUCC_STRICT, doc.parseMode)
        assertEquals("NUCC", doc.header.magic)
        assertTrue(doc.nodes.isNotEmpty())

        val hasNaruto = doc.characters.any { it.internalId == "2nrt" && it.displayName.contains("Naruto") }
        val hasSasuke = doc.characters.any { it.internalId == "2ssk" && it.displayName.contains("Sasuke") }
        assertTrue("Expected Naruto character detected", hasNaruto)
        assertTrue("Expected Sasuke character detected", hasSasuke)

        val categories = doc.movesets.map { it.category }.toSet()
        assertTrue(MovesetCategory.COMBO_1 in categories)
        assertTrue(MovesetCategory.NINJUTSU_1 in categories)
        assertTrue(MovesetCategory.ULTIMATE_JUTSU in categories)
        assertTrue(MovesetCategory.AWAKENING in categories)
        assertTrue(MovesetCategory.LEADER_SWITCH in categories)
        assertTrue(MovesetCategory.UNKNOWN in categories)
    }

    @Test
    fun `invalid header returns failure with read only option and never crashes`() {
        val badBytes = "NOTXFBIN1234567890abcdef".toByteArray(StandardCharsets.US_ASCII)
        val failure = parser.parse("corrupt.xfbin", badBytes)

        assertTrue(failure is ParseResult.Failure)
        assertTrue((failure as ParseResult.Failure).canOpenReadOnly)

        val readOnlyResult = parser.parse("corrupt.xfbin", badBytes, forceReadOnly = true)
        assertTrue(readOnlyResult is ParseResult.Success)
        val doc = (readOnlyResult as ParseResult.Success).document
        assertTrue(doc.isReadOnly)
        assertEquals(ParseMode.READ_ONLY_FALLBACK, doc.parseMode)
    }

    @Test
    fun `replace and restore preserve exact file size and untouched bytes`() {
        val bytes = buildSyntheticNuccXfbin()
        val doc = (parser.parse("2nrt_prmmot.xfbin", bytes) as ParseResult.Success).document
        val originalSha = BinaryWriter.sha256(doc.originalBytes)

        val source = doc.movesets.first { it.characterId == "2ssk" && it.category == MovesetCategory.NINJUTSU_1 }
        val target = doc.movesets.first { it.characterId == "2nrt" && it.category == MovesetCategory.NINJUTSU_1 }

        val replaceResult = editor.replace(doc, source, target, "2ssk • Ninjutsu 1")
        assertTrue(replaceResult.message, replaceResult.success)

        val editedDoc = replaceResult.updatedDocument!!
        assertEquals(doc.originalBytes.size, editedDoc.workingBytes.size)
        assertNotEquals(originalSha, BinaryWriter.sha256(editedDoc.workingBytes))

        val validReport = validator.validate(editedDoc)
        assertTrue("Expected validation to pass: ${validReport.errors}", validReport.isValid)

        val restoredDoc = editor.restoreAll(editedDoc)
        assertEquals(originalSha, BinaryWriter.sha256(restoredDoc.workingBytes))
        assertFalse(restoredDoc.hasUnsavedChanges)
    }

    @Test
    fun `validation fails when non target bytes are mutated`() {
        val bytes = buildSyntheticNuccXfbin()
        val doc = (parser.parse("2nrt_prmmot.xfbin", bytes) as ParseResult.Success).document
        val tampered = doc.workingBytes.copyOf()
        tampered[4] = (tampered[4].toInt() xor 0xFF).toByte()

        val report = validator.validate(doc.copy(workingBytes = tampered))
        assertFalse(report.isValid)
        assertTrue(report.errors.isNotEmpty())
    }

    @Test
    fun `detector handles known and unknown identifiers cleanly`() {
        assertEquals("Naruto Uzumaki", CharacterDetector.resolveDisplayName("2nrt").first)
        assertFalse(CharacterDetector.resolveDisplayName("9xyz").second)
        assertEquals("9xyz", CharacterDetector.resolveDisplayName("9xyz").first)
        assertEquals(MovesetCategory.AIR_COMBO, MovesetDetector.classify("2nrt_air_cmb"))
        assertEquals(MovesetCategory.THROW, MovesetDetector.classify("2nrt_throw_01"))
        assertEquals(MovesetCategory.UNKNOWN, MovesetDetector.classify("mystery_param_block"))
    }

    private fun buildSyntheticNuccXfbin(): ByteArray {
        val chunkTypes = "nuccChunkBinary\u0000".toByteArray(StandardCharsets.US_ASCII)
        val filePaths = "data/spc/2nrtprmmot.xfbin\u0000".toByteArray(StandardCharsets.US_ASCII)
        val chunkNames = "2nrt_prmmot\u0000".toByteArray(StandardCharsets.US_ASCII)

        val payload = ByteArrayOutputStream().apply {
            write(paddedSlot("2nrt_cmb1_act", 20))
            write(paddedSlot("2nrt_nin1_ref", 20))
            write(paddedSlot("2ssk_nin1_ref", 20))
            write(paddedSlot("2nrt_ougi_act", 20))
            write(paddedSlot("2nrt_awk_prm", 20))
            write(paddedSlot("2nrt_l_chg_act", 20))
            write(paddedSlot("custom_unk_blk", 20))
            write(byteArrayOf(0x00, 0x00, 0x01, 0x20)) // dummy trailing unknown binary
        }.toByteArray()

        val tableHeaderSize = 32
        val chunkTableSize = tableHeaderSize + chunkTypes.size + filePaths.size + chunkNames.size

        return ByteArrayOutputStream().apply {
            // NUCC Header (16 bytes)
            write("NUCC".toByteArray(StandardCharsets.US_ASCII))
            writeBE32(0x00000079)
            writeBE32(0x00000000)
            writeBE32(0x00000000)

            // Index Table Header (32 bytes)
            writeBE32(chunkTableSize)
            writeBE32(1)
            writeBE32(chunkTypes.size)
            writeBE32(1)
            writeBE32(filePaths.size)
            writeBE32(1)
            writeBE32(chunkNames.size)
            writeBE32(1)

            // String Tables
            write(chunkTypes)
            write(filePaths)
            write(chunkNames)

            // Chunk Record Header (12 bytes)
            writeBE32(payload.size)
            writeBE32(0) // mapIdx
            writeBE16(0x0079)
            writeBE16(0x0000)
            write(payload)
        }.toByteArray()
    }

    private fun paddedSlot(text: String, totalBytes: Int): ByteArray {
        val raw = text.toByteArray(StandardCharsets.US_ASCII)
        val out = ByteArray(totalBytes)
        System.arraycopy(raw, 0, out, 0, minOf(raw.size, totalBytes - 1))
        return out
    }

    private fun ByteArrayOutputStream.writeBE32(v: Int) {
        write((v ushr 24) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 8) and 0xFF)
        write(v and 0xFF)
    }

    private fun ByteArrayOutputStream.writeBE16(v: Int) {
        write((v ushr 8) and 0xFF)
        write(v and 0xFF)
    }
}
