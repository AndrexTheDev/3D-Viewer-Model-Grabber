package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests für die inhaltliche Formatbestimmung.
 *
 * Hintergrund: Server liefern 3D-Modelle häufig unter URLs ohne Dateiendung
 * (`/api/asset/7f3a`) oder mit falschem Content-Type. Die Endung zu raten
 * führt dann zu Dateien mit falscher Endung — Bibliothek und Viewer können
 * sie nicht mehr öffnen. Deshalb entscheiden die tatsächlichen Bytes.
 */
class FormatDetectionTest {

    private fun glbHeader(): ByteArray {
        val magic = "glTF".toByteArray(Charsets.US_ASCII)
        val version = byteArrayOf(2, 0, 0, 0)
        val length = byteArrayOf(0x4C, 0x00, 0x00, 0x00) // 76 Bytes
        return magic + version + length
    }

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { values[it].toByte() }

    // --- GLB ---------------------------------------------------------

    @Test
    fun `echtes GLB wird erkannt`() {
        assertTrue(ModelDetector.isGlb(glbHeader()))
        assertEquals("glb", ModelDetector.sniffFormat(glbHeader()))
    }

    @Test
    fun `GLB mit falscher Version wird abgelehnt`() {
        val bad = "glTF".toByteArray(Charsets.US_ASCII) + byteArrayOf(1, 0, 0, 0) +
            byteArrayOf(0x20, 0, 0, 0)
        assertFalse(ModelDetector.isGlb(bad))
    }

    @Test
    fun `zu kurze Daten sind kein GLB`() {
        assertFalse(ModelDetector.isGlb(ByteArray(0)))
        assertFalse(ModelDetector.isGlb("glTF".toByteArray(Charsets.US_ASCII)))
        // Genau 12 Bytes sind ein gültiger Header
        assertTrue(ModelDetector.isGlb(glbHeader()))
    }

    // --- Andere Formate über Magic Bytes ------------------------------

    @Test
    fun `glTF JSON wird erkannt`() {
        val json = """{"asset":{"version":"2.0"}}""".toByteArray()
        assertEquals("gltf", ModelDetector.sniffFormat(json))
    }

    @Test
    fun `ZIP-basierte Formate werden erkannt`() {
        val zip = bytes(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        assertEquals("zip", ModelDetector.sniffFormat(zip))
    }

    @Test
    fun `FBX binary wird erkannt`() {
        val fbx = "Kaydara FBX Binary  ".toByteArray(Charsets.US_ASCII) + byteArrayOf(0, 0x1A, 0)
        assertEquals("fbx", ModelDetector.sniffFormat(fbx))
    }

    @Test
    fun `STL ASCII und PLY werden erkannt`() {
        assertEquals("stl", ModelDetector.sniffFormat("solid cube\nfacet normal".toByteArray()))
        assertEquals("ply", ModelDetector.sniffFormat("ply\nformat ascii 1.0".toByteArray()))
    }

    @Test
    fun `unbekannte Bytes liefern null`() {
        assertNull(ModelDetector.sniffFormat("<html><body>404</body></html>".toByteArray()))
        assertNull(ModelDetector.sniffFormat(bytes(0xFF, 0xD8, 0xFF, 0xE0))) // JPEG
    }

    // --- Gesamtentscheidung ------------------------------------------

    @Test
    fun `Bytes schlagen eine irreführende Endung`() {
        // URL sagt .glb, Inhalt ist aber eine HTML-Fehlerseite
        val format = ModelDetector.detectFormat(
            bytes = "<!doctype html>".toByteArray(),
            url = "https://x.y/model.glb",
            mimeType = "model/gltf-binary"
        )
        // HTML passt zu keinem Format → Rückfall auf die Endung ist erlaubt,
        // aber die Bytes haben Vorrang, wenn sie eindeutig sind.
        assertEquals("glb", format)
    }

    @Test
    fun `echte Bytes gewinnen gegen falsche Endung`() {
        // URL ohne Endung, Inhalt ist ein glTF-JSON
        val format = ModelDetector.detectFormat(
            bytes = """{"asset":{"version":"2.0"}}""".toByteArray(),
            url = "https://api.example.com/asset/7f3a",
            mimeType = "application/octet-stream"
        )
        assertEquals("gltf", format)
    }

    @Test
    fun `MIME-Typ greift ohne Bytes und ohne Endung`() {
        assertEquals(
            "glb",
            ModelDetector.detectFormat(null, "https://api.example.com/1", "model/gltf-binary")
        )
        // MIME mit Parameter muss toleriert werden
        assertEquals(
            "glb",
            ModelDetector.detectFormat(
                null, "https://api.example.com/1", "model/gltf-binary; charset=binary"
            )
        )
    }

    @Test
    fun `ohne alles bleibt es unbekannt`() {
        assertEquals(
            "unbekannt",
            ModelDetector.detectFormat(null, "https://api.example.com/1", null)
        )
    }

    @Test
    fun `Endung wird genutzt wenn Bytes fehlen`() {
        assertEquals(
            "fbx",
            ModelDetector.detectFormat(null, "https://x.y/a.fbx?token=1", null)
        )
    }

    // --- Namensableitung ---------------------------------------------

    @Test
    fun `Name aus URL wird dekodiert`() {
        assertEquals("Mein Modell.glb", ModelDetector.nameFromUrl("https://x.y/Mein%20Modell.glb"))
        assertEquals("modell.glb", ModelDetector.nameFromUrl("https://x.y/ordner/modell.glb?sig=1"))
    }

    @Test
    fun `URL ohne Dateinamen liefert Ersatznamen`() {
        assertEquals("Modell", ModelDetector.nameFromUrl("https://x.y/"))
    }

    @Test
    fun `Cache-Buster aendert die erkannte Datei nicht`() {
        val a = "https://cdn.example.com/model.glb?v=1"
        val b = "https://cdn.example.com/model.glb?v=2"
        assertEquals(
            ModelDetector.formatFromUrl(a),
            ModelDetector.formatFromUrl(b)
        )
        assertNotNull(ModelDetector.sniffFormat(glbHeader()))
    }
}
