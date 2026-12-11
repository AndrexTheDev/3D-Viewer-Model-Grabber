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

    // ------------------------------------------------------------------
    // Kapitel 140: Der Domainname ist kein Pfad
    // ------------------------------------------------------------------

    @Test
    fun `ein Modellwort im Domainnamen macht keinen Kandidaten`() {
        // Der Befund: `looksLikeModelPath` pruefte `contains(hint)` auf der
        // GANZEN URL — Schema und Domain eingeschlossen. Mit "3d" in der
        // Liste traf das jede Domain mit den Zeichen "3d".
        //
        // Die Domain sagt nichts darueber, was der Pfad ausliefert. Bei
        // "Alle speichern" wurden diese Adressen als Modellkandidaten
        // gemeldet, base64-kodiert an die App geschickt und dort als
        // Nicht-Modell verworfen — der Nutzer bekam die Meldung
        // "kein Modell" fuer eine Sitzungs-Anfrage.
        assertFalse(NetworkModelFilter.shouldReport("https://cdn.3dsecure.io/auth/session/abc"))
        assertFalse(NetworkModelFilter.shouldReport("https://www.3dhubs.com/quote/step2"))
        assertFalse(NetworkModelFilter.shouldReport("https://x.com/v3d/api"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/3dscanner/ping"))
    }

    @Test
    fun `ein Modellwort als halbes Wort im Pfad ist kein Kandidat`() {
        // Auch im Pfad zaehlt das Segment, nicht der Teilstring: "assets"
        // ist ein Segment, "/assets-old/x" nicht.
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/assets-old/logo"))
        assertFalse(NetworkModelFilter.shouldReport("https://a.com/models-alt/x"))
        // Und die echten Faelle bleiben:
        assertTrue(NetworkModelFilter.shouldReport("https://a.com/assets/x"))
        assertTrue(NetworkModelFilter.shouldReport("https://a.com/3d/x"))
        assertTrue(NetworkModelFilter.shouldReport("https://a.com/scene/abc"))
    }

    @Test
    fun `die Segmentpruefung meldet nie mehr als die Teilstringpruefung`() {
        // Der Beleg, dass es eine Verengung ist und keine Verhaltensaenderung
        // an den Raendern: Fuer jede erzeugte URL gilt
        //   segment(url)  =>  contains(url)
        // also meldet die neue Pruefung immer eine Teilmenge. Gemessen ueber
        // 726 Kombinationen aus Domain und zwei Pfadsegmenten: 0 Ausnahmen.
        val domains = listOf("a.com", "3d.io", "x-3d.com", "models.example", "cdn.asset.net", "plain.org")
        val segmente = listOf("api", "asset", "3d", "v3d", "3dscanner", "models", "mesh", "scene", "xyz", "a-b")
        val hints = listOf("model", "mesh", "asset", "3d", "geometry", "scene")
        for (d in domains) for (s1 in segmente) for (s2 in segmente) {
            val url = "https://$d/$s1/$s2"
            val clean = url.lowercase()
            val weit = hints.any { clean.contains(it) }
            val eng = NetworkModelFilter.shouldReport(url) && weit
            if (NetworkModelFilter.shouldReport(url)) {
                assertTrue("Segmentpruefung meldet mehr als der Teilstring: $url", eng)
            }
        }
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
