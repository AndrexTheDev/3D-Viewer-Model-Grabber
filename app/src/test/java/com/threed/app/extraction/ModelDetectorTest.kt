package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelDetectorTest {

    @Test
    fun `erkennt glb-URLs mit und ohne Query`() {
        assertTrue(ModelDetector.hasModelExtension("https://cdn.example.com/a/model.glb"))
        assertTrue(ModelDetector.hasModelExtension("https://cdn.example.com/model.GLB?v=3&x=1"))
        assertTrue(ModelDetector.hasModelExtension("https://x.y/m.gltf#frag"))
    }

    @Test
    fun `lehnt normale URLs ab`() {
        assertFalse(ModelDetector.hasModelExtension("https://example.com/index.html"))
        assertFalse(ModelDetector.hasModelExtension("https://example.com/app.js?file=m.glb"))
    }

    @Test
    fun `Format aus URL`() {
        assertEquals("glb", ModelDetector.formatFromUrl("https://a/b.glb?sig=1"))
        assertEquals("fbx", ModelDetector.formatFromUrl("https://a/b.FBX"))
        assertEquals("glb", ModelDetector.formatFromUrl("https://a/bunny")) // Fallback
    }

    @Test
    fun `MIME-Erkennung`() {
        assertTrue(ModelDetector.isModelMime("model/gltf-binary"))
        assertTrue(ModelDetector.isModelMime("model/gltf+json; charset=utf-8"))
        assertFalse(ModelDetector.isModelMime("text/html"))
        assertFalse(ModelDetector.isModelMime(null))
        assertFalse(ModelDetector.isModelMime(""))
    }

    @Test
    fun `Pfad-Heuristik`() {
        assertTrue(ModelDetector.looksLikeModelPath("https://cdn/assets/3d/abc"))
        assertTrue(ModelDetector.looksLikeModelPath("https://cdn/scene/xyz"))
        assertFalse(ModelDetector.looksLikeModelPath("https://cdn/css/main.css"))
        assertTrue(ModelDetector.isModelUrl("https://cdn/assets/3d/abc"))
        assertTrue(ModelDetector.isModelUrl("https://cdn/a.glb"))
        assertFalse(ModelDetector.isModelUrl("https://cdn/a.png"))
    }

    @Test
    fun `Name aus URL dekodiert`() {
        assertEquals("modell.glb", ModelDetector.nameFromUrl("https://a/b/modell.glb?x=1"))
        assertEquals("Mein Modell.glb", ModelDetector.nameFromUrl("https://a/b/Mein%20Modell.glb"))
        assertEquals("Modell", ModelDetector.nameFromUrl("https://a/b/"))
    }

    @Test
    fun `Begleitdateien sind keine eigenstaendigen Modelle`() {
        // .bin ohne .gltf und .mtl ohne .obj sind nutzlos. Sie als Modell zu
        // erkennen hiess: Eintrag in der Bibliothek, der sich nie oeffnen
        // laesst — und beim Speichern ein Format "bin", das kein Viewer kennt.
        assertTrue(ModelDetector.isSiblingFile("https://a/b/chair.bin"))
        assertTrue(ModelDetector.isSiblingFile("https://a/b/chair.MTL?x=1"))
        assertFalse(ModelDetector.hasModelExtension("https://a/b/chair.bin"))
        assertFalse(ModelDetector.hasModelExtension("https://a/b/chair.mtl"))

        // Die Modelle selbst bleiben selbstverstaendlich erkannt.
        assertTrue(ModelDetector.hasModelExtension("https://a/b/chair.gltf"))
        assertTrue(ModelDetector.hasModelExtension("https://a/b/chair.obj"))
        assertFalse(ModelDetector.isSiblingFile("https://a/b/chair.gltf"))
    }

    @Test
    fun `GLB-Magic-Erkennung`() {
        val glb = byteArrayOf(0x67, 0x6C, 0x54, 0x46, 2, 0, 0, 0, 0, 0, 0, 0)
        assertTrue(ModelDetector.isGlb(glb))
        assertFalse(ModelDetector.isGlb("{\"asset\":{}}".toByteArray()))
        assertFalse(ModelDetector.isGlb(ByteArray(4)))
    }
    @Test
    fun `erkennt SPZ an der gzip-Signatur mit NGSP`() {
        // Der Befund: SPZ stand in MODEL_EXTENSIONS, hatte aber keine
        // Signaturpruefung. Eine .spz ohne Endung — bei CDNs mit
        // /download?id=... der Normalfall — fiel durch alle Zweige und wurde
        // verworfen. Splat-Viewer liefern ihre Daten genau so aus.
        val payload = byteArrayOf(
            'N'.code.toByte(), 'G'.code.toByte(), 'S'.code.toByte(), 'P'.code.toByte(),
            0, 0, 0, 0, 0, 0, 0, 0
        )
        val gz = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(gz).use { it.write(payload) }
        assertEquals("spz", ModelDetector.sniffFormat(gz.toByteArray()))
    }

    @Test
    fun `gewöhnliches gzip ist kein SPZ`() {
        // Gegenprobe: Nur "ist ein gzip" waere zu grob — jede komprimierte
        // Datei saehe dann wie ein Splat-Modell aus.
        val gz = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(gz).use { it.write("{\"config\":1}".toByteArray()) }
        assertNull(ModelDetector.sniffFormat(gz.toByteArray()))
    }

    @Test
    fun `kaputter gzip-Kopf wird nicht als SPZ gemeldet`() {
        // Gegenprobe: Die Pruefung darf bei einem Fehler im Entpacken nicht
        // werfen — sie laeuft fuer jede Antwort im Netzwerkverkehr.
        val kaputt = byteArrayOf(0x1F, 0x8B.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        assertNull(ModelDetector.sniffFormat(kaputt))
    }
    @Test
    fun `Splat-Formate kommen ueber die Endung an`() {
        // Der Befund: .ksplat fehlte in MODEL_EXTENSIONS - das Format des
        // verbreitetsten three.js-Splat-Viewers (mkkellogg). Es hat keinen
        // ASCII-Kopf, also kann nur die Endung entscheiden.
        for (endung in listOf("splat", "spz", "ksplat")) {
            assertEquals(
                endung,
                ModelDetector.formatFromUrl("https://cdn.example.com/szene.$endung")
            )
        }
    }

    @Test
    fun `Splat-Format wird als Modell erkannt`() {
        assertTrue(ModelDetector.hasModelExtension("https://cdn.example.com/szene.ksplat"))
        assertTrue(ModelDetector.hasModelExtension("https://cdn.example.com/szene.spz?v=2"))
    }
}
