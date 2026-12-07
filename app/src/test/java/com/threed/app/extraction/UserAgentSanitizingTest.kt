package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests für die Bereinigung des User-Agent.
 *
 * Ziel ist NICHT, einen Browser vorzutäuschen, sondern nur die Marker zu
 * entfernen, die eine App als eingebettete WebView kennzeichnen:
 * `; wv` und `Version/4.0`. Die gemeldete Chrome-Version muss die
 * tatsächlich installierte bleiben — sonst entstehen genau die
 * „veraltete Version"-Fehler, die der Nutzer nicht haben will.
 */
class UserAgentSanitizingTest {

    /** Typischer Android-14-WebView-User-Agent. */
    private val androidWv =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
            "Chrome/126.0.6478.122 Mobile Safari/537.36"

    @Test
    fun `wv-Token wird entfernt`() {
        val result = WebViewSetup.sanitizeUserAgent(androidWv)
        assertFalse("wv-Token darf nicht bleiben: $result", result.contains("; wv"))
        assertFalse("wv-Token darf nicht bleiben: $result", result.contains(";wv"))
    }

    @Test
    fun `Version 4_0 wird entfernt`() {
        val result = WebViewSetup.sanitizeUserAgent(androidWv)
        assertFalse("Version/4.0 darf nicht bleiben: $result", result.contains("Version/4.0"))
    }

    @Test
    fun `echte Chrome-Version bleibt unveraendert`() {
        val result = WebViewSetup.sanitizeUserAgent(androidWv)
        assertTrue(
            "Chrome-Version wurde verändert: $result",
            result.contains("Chrome/126.0.6478.122")
        )
    }

    @Test
    fun `Geraeteangaben bleiben erhalten`() {
        val result = WebViewSetup.sanitizeUserAgent(androidWv)
        assertTrue(result.contains("Pixel 8 Build/UQ1A"))
        assertTrue(result.contains("Android 14"))
        assertTrue(result.contains("Mobile Safari/537.36"))
    }

    @Test
    fun `Klammerstruktur bleibt gueltig`() {
        val result = WebViewSetup.sanitizeUserAgent(androidWv)
        // Zwei Gruppen: Gerät "(Linux; …)" und "(KHTML, like Gecko)".
        // Beide müssen vollständig und paarig erhalten bleiben.
        assertEquals("Klammern nicht paarig: $result", 2, result.count { it == '(' })
        assertEquals("Klammern nicht paarig: $result", 2, result.count { it == ')' })
        // Kein Leerzeichen direkt vor einer schließenden Klammer
        assertFalse("Leerzeichen vor Klammer: $result", result.contains(" )"))
    }

    @Test
    fun `keine doppelten Leerzeichen`() {
        val result = WebViewSetup.sanitizeUserAgent(androidWv)
        assertFalse("Doppelte Leerzeichen: $result", result.contains("  "))
    }

    @Test
    fun `bereinigter Agent wird nicht mehr als WebView erkannt`() {
        val result = WebViewSetup.sanitizeUserAgent(androidWv)
        assertFalse(WebViewSetup.looksLikeWebView(result))
        // Der Ausgangswert muss als WebView erkannt werden — sonst testet
        // die Prüfung nichts.
        assertTrue(WebViewSetup.looksLikeWebView(androidWv))
    }

    @Test
    fun `wv an anderer Position wird ebenfalls entfernt`() {
        val ua = "Mozilla/5.0 (Linux; Android 13; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/120.0 Mobile Safari/537.36"
        val result = WebViewSetup.sanitizeUserAgent(ua)
        assertFalse(result.contains("wv"))
        assertTrue(result.contains("Chrome/120.0"))
        assertTrue(result.contains("Android 13"))
    }

    @Test
    fun `normaler Browser-Agent bleibt unangetastet`() {
        val chrome = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.6478.122 Mobile Safari/537.36"
        assertEquals(chrome, WebViewSetup.sanitizeUserAgent(chrome))
    }

    @Test
    fun `leerer Agent bleibt leer`() {
        assertEquals("", WebViewSetup.sanitizeUserAgent(""))
    }

    @Test
    fun `Bereinigung ist idempotent`() {
        val once = WebViewSetup.sanitizeUserAgent(androidWv)
        val twice = WebViewSetup.sanitizeUserAgent(once)
        assertEquals(once, twice)
    }
}
