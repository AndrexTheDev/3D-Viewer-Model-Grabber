package com.threed.app.ui.help

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Auszeichnung der Hilfetexte.
 *
 * Die Texte enthalten `**fett**`. Geprüft wird vor allem die
 * Fehlertoleranz: ein einzelnes `**` (Tippfehler) darf niemals dazu
 * führen, dass Text verschwindet.
 */
class HelpTextTest {

    private fun plain(raw: String): String = raw.replace("**", "")

    private fun boldRanges(raw: String): List<Pair<Int, Int>> {
        val ranges = mutableListOf<Pair<Int, Int>>()
        var index = 0
        while (index < raw.length) {
            val start = raw.indexOf("**", index)
            if (start < 0) break
            val end = raw.indexOf("**", start + 2)
            if (end < 0) break
            ranges += (start + 2) to end
            index = end + 2
        }
        return ranges
    }

    @Test
    fun `plain text without markup stays unchanged`() {
        val text = formatHelpText("Nur einfacher Text.")
        assertEquals("Nur einfacher Text.", text.text)
        assertTrue(text.spanStyles.isEmpty())
    }

    @Test
    fun `bold section is marked and markers are removed`() {
        val text = formatHelpText("Start **wichtig** Ende")
        assertEquals("Start wichtig Ende", text.text)
        assertEquals(1, text.spanStyles.size)
        assertEquals(FontWeight.SemiBold, text.spanStyles.first().item.fontWeight)
        assertEquals(6, text.spanStyles.first().start)
        assertEquals(13, text.spanStyles.first().end)
    }

    @Test
    fun `unpaired marker keeps the text visible`() {
        // Der eigentliche Punkt: kein stiller Textverlust.
        val raw = "Anfang **offen und dann nichts mehr"
        val text = formatHelpText(raw)
        assertTrue("Text wurde gekürzt: ${text.text}", text.text.contains("offen und dann nichts mehr"))
        assertTrue(text.spanStyles.isEmpty())
    }

    @Test
    fun `text after unpaired marker is kept`() {
        val raw = "A **B"
        assertEquals("A **B", formatHelpText(raw).text)
    }

    @Test
    fun `multiple bold sections`() {
        val text = formatHelpText("**eins** Mitte **zwei**")
        assertEquals("eins Mitte zwei", text.text)
        assertEquals(2, text.spanStyles.size)
    }

    @Test
    fun `empty text is safe`() {
        assertEquals("", formatHelpText("").text)
    }

    @Test
    fun `helper mirrors production rules`() {
        // Sichert die Testhilfen gegen die Produktionslogik ab.
        val raw = "a **b** c"
        assertEquals(plain(raw), formatHelpText(raw).text)
        assertEquals(1, boldRanges(raw).size)
    }
}
