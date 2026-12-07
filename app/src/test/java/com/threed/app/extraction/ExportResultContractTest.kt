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

    /**
     * Vertrag der Export-Skripte mit der Bruecke.
     *
     * Beide Engines muessen (a) ihre Erwartung anmelden und (b) die jobId
     * zurueckgeben. Fehlt eines von beidem, laeuft die Treuepruefung ins
     * Leere — ein Verlust an Animation oder Rigging bliebe unbemerkt.
     */
    private fun asset(name: String): String {
        val candidates = listOf(
            java.io.File("src/main/assets/js/$name"),
            java.io.File("app/src/main/assets/js/$name")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: throw AssertionError("Skript nicht gefunden: $name (cwd=${java.io.File(".").absolutePath})")
        return file.readText()
    }

    @Test
    fun `three export registers its expectation`() {
        val js = asset("three_export.js")
        assertTrue("three: keine Erwartung gemeldet", js.contains("setExportExpectation"))
        assertTrue("three: jobId nicht weitergegeben", js.contains("onSceneExportedWithJob"))
    }

    @Test
    fun `babylon export registers its expectation`() {
        val js = asset("babylon_export.js")
        assertTrue("babylon: keine Erwartung gemeldet", js.contains("setExportExpectation"))
        assertTrue("babylon: jobId nicht weitergegeben", js.contains("onSceneExportedWithJob"))
    }

    /**
     * Der Engine-Adapter meldet Inhalt und Ergebnis wie die beiden anderen.
     *
     * Ohne `setExportContent` blieben Material- und Texturverluste
     * unbemerkt; ohne `beginSceneExport` liefe die Übertragung über den
     * Einzelweg und große Szenen sprengten den WebView-Speicher.
     */
    @Test
    fun `engine export follows the same bridge contract`() {
        val js = asset("engine_export.js")
        assertTrue("engine: keine Erwartung gemeldet", js.contains("setExportExpectation"))
        assertTrue("engine: Inhalt nicht gemeldet", js.contains("setExportContent"))
        assertTrue("engine: kein Chunk-Kanal", js.contains("beginSceneExport"))
        assertTrue("engine: kein Abschluss", js.contains("finishSceneExport"))
        assertTrue("engine: PlayCanvas-Pfad fehlt", js.contains("__THREED_exportPlayCanvasScene"))
    }

    @Test
    fun `both scene exporters report material and texture content`() {
        // Die Erweiterung der Treuepruefung greift nur, wenn die Seite die
        // Angaben wirklich schickt.
        listOf("three_export.js", "babylon_export.js").forEach { name ->
            val js = asset(name)
            assertTrue("$name: kein setExportContent", js.contains("setExportContent"))
        }
    }

    @Test
    fun `babylon counts only animation groups with targets`() {
        // Eine AnimationGroup ohne targetedAnimations bewegt nichts. Wer sie
        // mitzaehlt, erzeugt eine Erwartung, die der Export nie erfuellen
        // kann — und damit eine falsche Verlustmeldung.
        val js = asset("babylon_export.js")
        assertTrue(js.contains("targetedAnimations"))
        assertTrue(js.contains("skeleton"))
    }

    @Test
    fun `hooks marks companion files as no models`() {
        // .bin/.mtl sind Begleitdateien; als "Modell" gemeldet erzeugen sie
        // Bibliothekseintraege, die sich nie oeffnen lassen.
        val js = asset("hooks.js")
        assertTrue(js.contains("isSiblingFile"))
        // Der Befund: Der Bezeichner stand hier, die Liste fehlte — jeder
        // Aufruf warf einen ReferenceError, und die gesamte Erkennung war
        // funktionslos. Die Zuweisung muss im Skript stehen.
        assertTrue(
            "SIBLING_EXTENSIONS wird benutzt, aber nicht definiert",
            Regex("""(var|let|const)\s+SIBLING_EXTENSIONS\s*=""").containsMatchIn(js)
        )
    }

    @Test
    fun `hooks excludes non-model extensions like the network filter`() {
        // Ohne diese Regel galt im fetch-Hook jedes JavaScript-Bundle mit
        // Content-Type application/octet-stream als Modell.
        val js = asset("hooks.js")
        assertTrue(js.contains("NON_MODEL_EXTENSIONS"))
        assertTrue(
            "Die Liste muss zugewiesen sein, nicht nur benutzt",
            Regex("""(var|let|const)\s+NON_MODEL_EXTENSIONS\s*=""").containsMatchIn(js)
        )
    }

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
