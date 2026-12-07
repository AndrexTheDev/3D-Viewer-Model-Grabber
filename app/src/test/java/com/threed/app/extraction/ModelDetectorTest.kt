package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `GLB-Magic-Erkennung`() {
        val glb = byteArrayOf(0x67, 0x6C, 0x54, 0x46, 2, 0, 0, 0, 0, 0, 0, 0)
        assertTrue(ModelDetector.isGlb(glb))
        assertFalse(ModelDetector.isGlb("{\"asset\":{}}".toByteArray()))
        assertFalse(ModelDetector.isGlb(ByteArray(4)))
    }
}
