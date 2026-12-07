package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Herkunfts-URL fuer selbst erzeugte Modelle.
 *
 * Der Fehler, der das noetig machte: Szene-Exporte bekamen
 * `scene-export://<engine>` — fuer jede Seite derselbe Wert. Die Bibliothek
 * erkennt Dubletten an der Quell-URL, also wurde der zweite Export als
 * Dublette verworfen und die Datei geloescht.
 */
class SourceUrlTest {

    private fun scene(engine: String, page: String, seq: Long) =
        SourceUrl.build(SourceUrl.SCENE_EXPORT, engine, page, seq)

    @Test
    fun `different pages give different urls`() {
        // Der eigentliche Fehler: Beides war "scene-export://three".
        val a = scene("three", "https://a.example", 1)
        val b = scene("three", "https://b.example", 1)
        assertNotEquals("Gleiche URL trotz anderer Seite", a, b)
    }

    @Test
    fun `same page different exports give different urls`() {
        val first = scene("three", "https://a.example", 1)
        val second = scene("three", "https://a.example", 2)
        assertNotEquals("Gleiche URL trotz zweitem Export", first, second)
    }

    @Test
    fun `url is readable`() {
        val url = scene("three", "https://a.example", 7)
        assertTrue("Schema fehlt: $url", url.startsWith("scene-export://three"))
        assertTrue("Seite fehlt: $url", url.contains("a.example"))
        assertTrue("Nummer fehlt: $url", url.endsWith("#7"))
    }

    @Test
    fun `webgl source is distinguishable from scene export`() {
        val webgl = SourceUrl.build(SourceUrl.WEBGL_BUFFER, "webgl", "https://a.example", 1)
        val sceneUrl = scene("three", "https://a.example", 1)
        assertNotEquals(webgl, sceneUrl)
        assertTrue(webgl.startsWith("webgl-buffer://"))
    }

    @Test
    fun `blank engine becomes placeholder`() {
        val url = scene("", "https://a.example", 1)
        assertTrue("Leerer Engine-Name: $url", url.startsWith("scene-export://unbekannt"))
    }

    @Test
    fun `blank page becomes placeholder`() {
        val url = scene("three", "", 1)
        assertTrue("Leere Seite: $url", url.contains("#unbekannt#"))
    }

    @Test
    fun `hash in page does not break the url`() {
        val url = scene("three", "https://a.example/p#anker", 1)
        assertEquals(
            "Raute in der Seite zerlegt die URL: $url",
            3,
            url.split('#').size
        )
    }

    @Test
    fun `synthetic sources are recognised`() {
        assertTrue(SourceUrl.isSynthetic(scene("three", "p", 1)))
        assertTrue(SourceUrl.isSynthetic(SourceUrl.build(SourceUrl.WEBGL_BUFFER, "w", "p", 1)))
    }

    @Test
    fun `network urls are not synthetic`() {
        assertFalse(SourceUrl.isSynthetic("https://a.example/m.glb"))
        assertFalse(SourceUrl.isSynthetic("http://a.example/m.glb"))
    }

    @Test
    fun `decoded source is recognised`() {
        val url = SourceUrl.build(SourceUrl.DECODED, "draco", "p", 1)
        assertTrue(SourceUrl.isSynthetic(url))
    }

    @Test
    fun `sequence zero is still valid`() {
        val url = scene("three", "https://a.example", 0)
        assertTrue(url.endsWith("#0"))
    }
}
