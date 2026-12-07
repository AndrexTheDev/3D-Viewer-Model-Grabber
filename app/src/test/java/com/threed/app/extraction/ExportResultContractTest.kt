package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests für das Verhalten, das auf dem Gerät über Erfolg oder Fehlermeldung
 * entscheidet, ohne Android-Abhängigkeiten zu brauchen.
 */
class ExportResultContractTest {

    // --- WebGL-Export meldet "payload-sent" -------------------------------

    /**
     * Der WebGL-Export schickt die Geometrie über die Brücke und gibt
     * "payload-sent" zurück. Wird das nicht als Erfolg gewertet, meldet die
     * App „Keine exportierbare Szene gefunden", obwohl das Modell gespeichert
     * wurde. Der Vertrag ist: "exporting" und "payload-sent" = gestartet.
     */
    private fun isStarted(result: String): Boolean =
        result.startsWith("exporting") || result == "payload-sent"

    @Test
    fun `Szene-Export gilt als gestartet`() {
        assertTrue(isStarted("exporting"))
        assertTrue(isStarted("exporting-three"))
    }

    @Test
    fun `WebGL-Export gilt als gestartet`() {
        assertTrue(isStarted("payload-sent"))
    }

    @Test
    fun `Fehlerstaende gelten nicht als gestartet`() {
        assertFalse(isStarted("no-buffers"))
        assertFalse(isStarted("no-geometry"))
        assertFalse(isStarted("no-bridge"))
        assertFalse(isStarted("too-large"))
        assertFalse(isStarted("unavailable"))
        assertFalse(isStarted("error: boom"))
        assertFalse(isStarted(""))
    }

    // --- Kompressionsentscheidung ----------------------------------------

    @Test
    fun `unkomprimiertes Modell braucht keine Dekodierung`() {
        val result = CompressedModelReader.analyze(emptyList(), emptyList())
        assertFalse(result.needsDecoding)
    }

    @Test
    fun `Draco wird als zu entpacken erkannt`() {
        val result = CompressedModelReader.analyze(
            extensionsUsed = listOf("KHR_draco_mesh_compression"),
            extensionsRequired = listOf("KHR_draco_mesh_compression")
        )
        assertTrue(result.needsDecoding)
        assertEquals(CompressedModelReader.Compression.DRACO, result.compression)
    }

    @Test
    fun `meshopt und KTX2 werden erkannt`() {
        assertTrue(
            CompressedModelReader.analyze(
                listOf("EXT_meshopt_compression"), listOf("EXT_meshopt_compression")
            ).needsDecoding
        )
        assertTrue(
            CompressedModelReader.analyze(
                listOf("KHR_texture_basisu"), listOf("KHR_texture_basisu")
            ).needsDecoding
        )
    }

    @Test
    fun `gemischte Kompression wird erkannt`() {
        val result = CompressedModelReader.analyze(
            extensionsUsed = listOf("KHR_draco_mesh_compression", "KHR_texture_basisu"),
            extensionsRequired = listOf("KHR_draco_mesh_compression", "KHR_texture_basisu")
        )
        assertTrue(result.needsDecoding)
    }

    /**
     * Viele Viewer schreiben die Erweiterung nur nach `extensionsUsed`
     * (die Datei ist also lesbar, aber dekodierbar). Auch dann muss
     * entpackt werden, damit die Datei überall lädt.
     */
    @Test
    fun `nur extensionsUsed genuegt fuer die Entscheidung`() {
        val result = CompressedModelReader.analyze(
            extensionsUsed = listOf("KHR_draco_mesh_compression"),
            extensionsRequired = emptyList()
        )
        assertTrue(result.needsDecoding)
    }

    // --- Dateinamen für exportierte Modelle ------------------------------

    @Test
    fun `entpacktes Modell bekommt eigenen Namen`() {
        assertEquals("modell-decode.glb", CompressedModelReader.decodedFileName("modell.glb"))
        assertEquals("modell-decode.glb", CompressedModelReader.decodedFileName("modell"))
    }
}
