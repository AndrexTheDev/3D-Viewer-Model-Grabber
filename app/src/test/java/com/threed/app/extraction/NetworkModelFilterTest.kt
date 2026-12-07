package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Netzwerkfilter und Inhaltsprüfung.
 *
 * Diese beiden Stellen entscheiden, ob etwas in der Bibliothek landet.
 * Fehler hier sind für den Nutzer unmittelbar sichtbar: entweder als
 * fehlendes Modell oder — schlimmer — als JavaScript-Datei namens
 * „model-viewer".
 */
class NetworkModelFilterTest {

    // --- Dateiname / Endung -------------------------------------------

    @Test
    fun `fileName ignores query and fragment`() {
        assertEquals("shoe.glb", NetworkModelFilter.fileName("https://a.com/x/shoe.glb?v=2#frag"))
        assertEquals("shoe.glb", NetworkModelFilter.fileName("https://a.com/x/shoe.glb"))
        assertEquals("", NetworkModelFilter.fileName("https://a.com/"))
    }

    @Test
    fun `fileName handles windows separators`() {
        assertEquals("a.obj", NetworkModelFilter.fileName("https://a.com\\dir\\a.obj"))
    }

    @Test
    fun `extension is lower case and empty without dot`() {
        assertEquals("glb", NetworkModelFilter.extension("https://a.com/A.GLB"))
        assertEquals("", NetworkModelFilter.extension("https://a.com/asset/7f3a"))
        assertEquals("", NetworkModelFilter.extension("https://a.com/bild."))
    }

    @Test
    fun `only web urls are considered`() {
        assertTrue(NetworkModelFilter.isWebUrl("https://a.com/x.glb"))
        assertTrue(NetworkModelFilter.isWebUrl("http://a.com/x.glb"))
        assertFalse(NetworkModelFilter.isWebUrl("blob:https://a.com/1234"))
        assertFalse(NetworkModelFilter.isWebUrl("data:model/gltf-binary;base64,AAAA"))
        assertFalse(NetworkModelFilter.isWebUrl("file:///sdcard/x.glb"))
        assertFalse(NetworkModelFilter.isWebUrl("scene-export://threejs"))
    }

    // --- Was gemeldet wird --------------------------------------------

    @Test
    fun `sibling files are not reported as models`() {
        // Der Netzwerkverkehr zeigt bei einer glTF-Seite drei Dateien. Ohne
        // diese Regel standen .bin und .mtl als "Modelle" im Erkannt-Panel,
        // liessen sich speichern und waren danach unoeffnbar.
        assertFalse(NetworkModelFilter.shouldReport("https://cdn.example.com/m/chair.bin"))
        assertFalse(NetworkModelFilter.shouldReport("https://cdn.example.com/m/chair.mtl"))
        assertTrue(NetworkModelFilter.shouldReport("https://cdn.example.com/m/chair.gltf"))
        assertTrue(NetworkModelFilter.shouldReport("https://cdn.example.com/m/chair.obj"))
    }

    @Test
    fun `model extension is always reported`() {
        listOf("glb", "gltf", "obj", "fbx", "usdz", "stl", "ply", "dae").forEach { ext ->
            assertTrue(
                "$ext sollte gemeldet werden",
                NetworkModelFilter.shouldReport("https://cdn.example.com/things/model.$ext")
            )
        }
    }

    @Test
    fun `scripts and styles are never reported even under a model path`() {
        // Das war der eigentliche Fehler: /model/… und /assets/… reichten.
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/model-viewer/model-viewer.js"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/3d/three.min.js"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/assets/app.css"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/assets/scene.wasm"))
    }

    @Test
    fun `images and fonts under an asset path are not models`() {
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/assets/logo.png"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/model/texture.jpg"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/scene/font.woff2"))
    }

    @Test
    fun `videos and audio are not models`() {
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/3d/demo.mp4"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/scene/track.mp3"))
    }

    @Test
    fun `extensionless api path with model hint is a candidate`() {
        // Sketchfab & Co. liefern ohne Endung: /api/asset/7f3a
        assertTrue(NetworkModelFilter.shouldReport("https://api.example.com/api/asset/7f3a"))
        assertTrue(NetworkModelFilter.shouldReport("https://a.com/models/abc123"))
    }

    @Test
    fun `extensionless path without any hint is ignored`() {
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/about"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/api/user/profile"))
    }

    @Test
    fun `analytics endpoints are not reported`() {
        assertFalse(NetworkModelFilter.shouldReport("https://www.google-analytics.com/collect"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/g/collect?tid=x"))
    }
}
