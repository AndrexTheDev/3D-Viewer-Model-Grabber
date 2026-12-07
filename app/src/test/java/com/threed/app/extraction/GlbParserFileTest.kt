package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parser ueber den Dateipfad statt ueber ein ByteArray.
 *
 * Der Unterschied ist nicht kosmetisch: Vorher las `parse(file)` die
 * komplette Datei ein, um an den JSON-Chunk zu kommen. Bei einer 96-MB-GLB
 * (Obergrenze des Downloads) sind das 96 MB Heap fuer einen Chunk, der
 * typischerweise wenige Kilobyte gross ist — der Weg in einen
 * OutOfMemoryError direkt nach dem erfolgreichen Download.
 */
class GlbParserFileTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun glbBytes(jsonText: String, binSize: Int): ByteArray {
        val jsonBytes = jsonText.toByteArray(Charsets.UTF_8)
        val jsonPadded = ((jsonBytes.size + 3) / 4) * 4
        val total = 12 + 8 + jsonPadded + 8 + binSize
        val buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0x46546C67)
        buffer.putInt(2)
        buffer.putInt(total)
        buffer.putInt(jsonPadded)
        buffer.putInt(0x4E4F534A)
        buffer.put(jsonBytes)
        repeat(jsonPadded - jsonBytes.size) { buffer.put(' '.code.toByte()) }
        buffer.putInt(binSize)
        buffer.putInt(0x004E4942)
        repeat(binSize) { buffer.put(0) }
        return buffer.array()
    }

    private var counter = 0

    /** Jeder Aufruf eine eigene Datei — newFile lehnt doppelte Namen ab. */
    private fun write(bytes: ByteArray): File =
        temp.newFile("m${counter++}.glb").also { it.writeBytes(bytes) }

    @Test
    fun `parses metadata from file`() {
        val json = """{"asset":{"version":"2.0","generator":"Test"},"meshes":[{},{}],"nodes":[{}]}"""
        val stats = GlbParser.parse(write(glbBytes(json, binSize = 64)))
        assertEquals(2, stats.meshCount)
        assertEquals(1, stats.nodeCount)
        assertEquals("Test", stats.generator)
    }

    @Test
    fun `large binary chunk does not change the result`() {
        // 4 MB BIN-Chunk: der JSON-Teil bleibt winzig. Das Ergebnis muss
        // gleich sein — und darf nicht davon abhaengen, alles gelesen zu haben.
        val json = """{"asset":{"version":"2.0"},"meshes":[{}]}"""
        val small = GlbParser.parse(write(glbBytes(json, binSize = 8)))
        val large = GlbParser.parse(write(glbBytes(json, binSize = 4 * 1024 * 1024)))
        assertEquals(small.meshCount, large.meshCount)
        assertEquals(small.generator, large.generator)
    }

    @Test
    fun `truncated file yields empty stats`() {
        val bytes = glbBytes("""{"asset":{"version":"2.0"},"meshes":[{}]}""", 64)
        val truncated = write(bytes.copyOf(bytes.size / 3))
        val stats = GlbParser.parse(truncated)
        // Kein Absturz, keine erfundenen Zahlen aus halb gelesenem Muell.
        assertTrue("Unerwartete Werte: $stats", stats.meshCount == null)
    }

    @Test
    fun `file shorter than a header yields empty stats`() {
        val stats = GlbParser.parse(write(byteArrayOf(1, 2, 3)))
        assertTrue(stats.isEmpty)
    }

    @Test
    fun `wrong magic yields empty stats`() {
        val bytes = glbBytes("""{"meshes":[{}]}""", 8)
        bytes[0] = 'X'.code.toByte()
        assertTrue(GlbParser.parse(write(bytes)).isEmpty)
    }

    @Test
    fun `version 1 is rejected`() {
        val bytes = glbBytes("""{"meshes":[{}]}""", 8)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 1)
        assertTrue(GlbParser.parse(write(bytes)).isEmpty)
    }

    @Test
    fun `missing file yields empty stats`() {
        assertTrue(GlbParser.parse(File(temp.root, "fehlt.glb")).isEmpty)
    }
}
