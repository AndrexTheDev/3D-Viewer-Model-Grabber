package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suchvorlage normalisieren.
 *
 * Zwei Fehler, die vorher passierten:
 * 1. `startsWith("http")` entschied ueber "hat ein Schema" — eine
 *    file://-Adresse wurde damit zu "https://file:///...".
 * 2. Ein vorhandener `?q=`-Parameter ohne `{q}` wurde verdoppelt:
 *    aus "?q=" wurde "?q=&q={q}".
 */
class SearchTemplateTest {

    private fun norm(raw: String) = ExtractionSettings.normalizeSearchTemplate(raw)

    @Test
    fun `non http scheme is kept`() {
        // Der eigentliche Fehler: "https://" wurde vorangestellt.
        val result = norm("file:///sdcard/suche?q={q}")
        assertFalse("Schema kaputt: $result", result.contains("https://file://"))
        assertTrue(result.startsWith("file:///"))
    }

    @Test
    fun `custom scheme is kept`() {
        val result = norm("myapp://search?q={q}")
        assertTrue("Schema verloren: $result", result.startsWith("myapp://"))
    }

    @Test
    fun `domain without scheme gets https`() {
        assertEquals("https://search.example/?q={q}", norm("search.example"))
    }

    @Test
    fun `existing placeholder is untouched`() {
        val url = "https://search.example/s?q={q}"
        assertEquals(url, norm(url))
    }

    @Test
    fun `existing q parameter is not duplicated`() {
        // Vorher: "https://search.example/?q=&q={q}"
        val result = norm("https://search.example/?q=")
        assertEquals("https://search.example/?q={q}", result)
    }

    @Test
    fun `query parameter is appended when absent`() {
        assertEquals(
            "https://search.example/?a=1&q={q}",
            norm("https://search.example/?a=1")
        )
    }

    @Test
    fun `path separator added only when missing`() {
        // Mit Pfad bleibt er, wie er ist.
        assertEquals(
            "https://search.example/s?q={q}",
            norm("https://search.example/s?q={q}")
        )
    }

    @Test
    fun `empty stays default`() {
        assertEquals(ExtractionSettings.DEFAULT_SEARCH, norm(""))
        assertEquals(ExtractionSettings.DEFAULT_SEARCH, norm("   "))
    }

    @Test
    fun `result always contains the placeholder`() {
        listOf(
            "search.example",
            "search.example/?q=",
            "https://search.example/?a=1",
            "file:///x?q={q}",
            "https://search.example/s"
        ).forEach { input ->
            assertTrue("Platzhalter fehlt bei '$input': ${norm(input)}", norm(input).contains("{q}"))
        }
    }

    @Test
    fun `result has no doubled scheme`() {
        listOf("search.example", "http://a.example", "file:///x").forEach { input ->
            val result = norm(input)
            val schemes = Regex("""[a-zA-Z][a-zA-Z0-9+.-]*://""").findAll(result).count()
            assertTrue("Mehrere Schemata in '$result'", schemes == 1)
        }
    }
}
