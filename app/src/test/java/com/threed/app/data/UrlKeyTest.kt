package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Schlüssel entscheidet, ob zwei Aufrufe dieselbe Datei meinen. Ist er
 * zu eng, entstehen Dubletten; ist er zu weit, verschwinden echte Modelle.
 * Beide Fehler waren schon im Code — die Brücke war zu weit, das Repository
 * zu eng.
 */
class UrlKeyTest {

    @Test
    fun `fragment is ignored`() {
        assertEquals(
            UrlKey.of("https://a.test/m.glb"),
            UrlKey.of("https://a.test/m.glb#page=2")
        )
    }

    @Test
    fun `cache buster is ignored`() {
        assertEquals(
            UrlKey.of("https://a.test/m.glb"),
            UrlKey.of("https://a.test/m.glb?v=2")
        )
        assertEquals(
            UrlKey.of("https://a.test/m.glb"),
            UrlKey.of("https://a.test/m.glb?t=1699999999&v=2#x")
        )
    }

    @Test
    fun `case and trailing slash are ignored`() {
        assertEquals(
            UrlKey.of("https://cdn.test/Model.GLB"),
            UrlKey.of("https://cdn.test/model.glb/")
        )
    }

    @Test
    fun `different files stay different`() {
        // Die Gegenprobe. Wird der Schlüssel zu grob, findet die App das
        // zweite Modell nicht mehr, weil es "schon da" ist.
        assertNotEquals(
            UrlKey.of("https://a.test/one.glb"),
            UrlKey.of("https://a.test/two.glb")
        )
        assertNotEquals(
            UrlKey.of("https://a.test/m.glb"),
            UrlKey.of("https://b.test/m.glb")
        )
        assertNotEquals(
            UrlKey.of("https://a.test/m.glb"),
            UrlKey.of("https://a.test/m.gltf")
        )
    }

    @Test
    fun `blob and data urls keep their identity`() {
        // blob:-URLs haben oft kein Schema mit Host; sie dürfen nicht alle
        // auf denselben Schlüssel fallen, sonst gilt jedes weitere Blob als
        // Dublette des ersten.
        assertNotEquals(
            UrlKey.of("blob:https://a.test/1"),
            UrlKey.of("blob:https://a.test/2")
        )
    }

    @Test
    fun `same reports equality without exposing the key`() {
        assertTrue(UrlKey.same("https://a.test/m.glb?v=1", "https://a.test/m.glb"))
        assertFalse(UrlKey.same("https://a.test/m.glb", "https://a.test/n.glb"))
    }

    @Test
    fun `empty and odd input does not throw`() {
        assertEquals("", UrlKey.of(""))
        assertEquals("", UrlKey.of("   "))
        assertEquals("https://a.test/m.glb", UrlKey.of("  https://a.test/m.glb  "))
    }

    @Test
    fun `bridge and library agree on the same model`() {
        // Das war der Fehler: Zwei Stellen, zwei Regeln. Die Brücke sah
        // "m.glb?v=2" als "m.glb", das Repository nicht — also galt das
        // zweite Speichern als neu. Der Test haelt beide zusammen.
        val fromPage = "https://cdn.test/models/robot.glb?v=3&t=1"
        val inLibrary = "https://cdn.test/models/robot.glb"

        assertEquals(UrlKey.of(fromPage), UrlKey.of(inLibrary))
        assertEquals(com.threed.app.extraction.DetectedModel(fromPage, "glb", "network").normalizedKey,
            inLibrary.lowercase())
    }
}
