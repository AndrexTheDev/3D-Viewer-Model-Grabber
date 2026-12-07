package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests für die User-Agent-Bereinigung.
 *
 * Hintergrund: WebViews senden "; wv" und "Version/4.0" im User-Agent.
 * Google blockiert damit Login-Versuche (403 disallowed_useragent), und
 * viele Seiten zeigen "Browser nicht unterstützt". Die Bereinigung muss
 * diese Marker entfernen, ohne eine falsche Chrome-Version zu erfinden.
 */
class WebViewSetupTest {

    private val android14Wv =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
            "Chrome/126.0.6478.122 Mobile Safari/537.36"

    @Test
    fun `wv-Marker wird entfernt`() {
        val clean = WebViewSetup.sanitizeUserAgent(android14Wv)
        assertFalse("darf kein '; wv' mehr enthalten: $clean", clean.contains("; wv"))
        assertFalse("darf kein 'wv)' mehr enthalten: $clean", clean.contains("wv)"))
    }

    @Test
    fun `Version 4_0 wird entfernt`() {
        val clean = WebViewSetup.sanitizeUserAgent(android14Wv)
        assertFalse("darf kein 'Version/4.0' mehr enthalten: $clean", clean.contains("Version/4.0"))
    }

    @Test
    fun `echte Chrome-Version bleibt erhalten`() {
        val clean = WebViewSetup.sanitizeUserAgent(android14Wv)
        assertTrue(
            "die tatsächliche Chrome-Version muss erhalten bleiben: $clean",
            clean.contains("Chrome/126.0.6478.122")
        )
    }

    @Test
    fun `Geraet und Android-Version bleiben erhalten`() {
        val clean = WebViewSetup.sanitizeUserAgent(android14Wv)
        assertTrue(clean.contains("Linux; Android 14"))
        assertTrue(clean.contains("Pixel 8"))
        assertTrue(clean.contains("Mobile Safari/537.36"))
    }

    @Test
    fun `Ergebnis sieht wie ein normaler Chrome-UA aus`() {
        val clean = WebViewSetup.sanitizeUserAgent(android14Wv)
        assertFalse(WebViewSetup.looksLikeWebView(clean))
        assertTrue(WebViewSetup.looksLikeWebView(android14Wv))
        // Reihenfolge und Aufbau bleiben intakt
        assertTrue(
            clean.indexOf("AppleWebKit") < clean.indexOf("Chrome/"),
            "AppleWebKit muss vor Chrome stehen: $clean"
        )
    }

    @Test
    fun `keine doppelten Leerzeichen`() {
        val clean = WebViewSetup.sanitizeUserAgent(android14Wv)
        assertFalse("doppelte Leerzeichen: $clean", clean.contains("  "))
        assertEquals(clean, clean.trim())
    }

    @Test
    fun `aeltere WebView-Variante mit wv direkt in der Klammer`() {
        val ua = "Mozilla/5.0 (Linux; Android 9; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/74.0.3729.157 Mobile Safari/537.36"
        val clean = WebViewSetup.sanitizeUserAgent(ua)
        assertFalse(clean.contains("; wv"))
        assertFalse(clean.contains("Version/4.0"))
        assertTrue(clean.contains("Chrome/74.0.3729.157"))
    }

    @Test
    fun `leerer User-Agent bleibt leer`() {
        assertEquals("", WebViewSetup.sanitizeUserAgent(""))
    }

    @Test
    fun `bereits bereinigter UA bleibt unveraendert`() {
        val plain = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.6478.122 Mobile Safari/537.36"
        assertEquals(plain, WebViewSetup.sanitizeUserAgent(plain))
    }
}
