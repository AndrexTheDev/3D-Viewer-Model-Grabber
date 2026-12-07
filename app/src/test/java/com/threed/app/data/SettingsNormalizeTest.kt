package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Normalisierung der Startseite und der Suchmaschine.
 *
 * Beide Werte kommen aus einem Textfeld und müssen trotzdem zu einer
 * ladbaren URL werden. Ein relativer Pfad (`sketchfab.com` ohne Schema)
 * würde im WebView als `file:///…` scheitern, und die Seite bliebe
 * kommentarlos leer — der Nutzer denkt, die App sei kaputt.
 */
class SettingsNormalizeTest {

    @Test
    fun `start url keeps a complete address`() {
        assertEquals(
            "https://sketchfab.com/3d-models",
            ExtractionSettings.normalizeStartUrl("https://sketchfab.com/3d-models")
        )
        assertEquals("http://localhost:3000", ExtractionSettings.normalizeStartUrl("http://localhost:3000"))
    }

    @Test
    fun `start url gets https when the scheme is missing`() {
        assertEquals("https://sketchfab.com", ExtractionSettings.normalizeStartUrl("sketchfab.com"))
        assertEquals("https://a.com/x?y=1", ExtractionSettings.normalizeStartUrl("  a.com/x?y=1 "))
    }

    @Test
    fun `empty start url means built-in example`() {
        assertEquals("", ExtractionSettings.normalizeStartUrl(""))
        assertEquals("", ExtractionSettings.normalizeStartUrl("   "))
    }

    @Test
    fun `text that is not a url is left alone`() {
        // Kein Punkt, kein Schema: das ist kein sinnvolles Ziel — die
        // Oberfläche zeigt später die Startseite. Nichts erfinden.
        assertEquals("sketchfab", ExtractionSettings.normalizeStartUrl("sketchfab"))
    }

    // --- Suchmaschine ---------------------------------------------------

    @Test
    fun `search template keeps the placeholder`() {
        assertEquals(
            "https://search.example/?q={q}",
            ExtractionSettings.normalizeSearchTemplate("https://search.example/?q={q}")
        )
    }

    @Test
    fun `search template without placeholder gets one appended`() {
        assertEquals(
            "https://search.example/?q={q}",
            ExtractionSettings.normalizeSearchTemplate("search.example")
        )
        assertEquals(
            "https://search.example/?a=1&q={q}",
            ExtractionSettings.normalizeSearchTemplate("https://search.example/?a=1")
        )
    }

    @Test
    fun `empty search template falls back to the default`() {
        assertEquals(ExtractionSettings.DEFAULT_SEARCH, ExtractionSettings.normalizeSearchTemplate(""))
        assertEquals(ExtractionSettings.DEFAULT_SEARCH, ExtractionSettings.normalizeSearchTemplate("  "))
    }

    @Test
    fun `default search has no account tracking`() {
        // DuckDuckGo: Suche ohne Konto-Verknüpfung. Kein Google, kein Bing.
        assertTrue(ExtractionSettings.DEFAULT_SEARCH.startsWith("https://duckduckgo.com/"))
        assertTrue(ExtractionSettings.DEFAULT_SEARCH.contains("{q}"))
    }
}
