package com.threed.app.extraction

import com.threed.app.ui.i18n.BridgeMessages
import com.threed.app.ui.i18n.StringsDe
import com.threed.app.ui.i18n.StringsEn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Reihenfolge der Meldungen ist Teil der Aussage.
 *
 * Der Befund (Kapitel 106): Die Oberflaeche zeigte `messages.lastOrNull()`,
 * also die LETZTE Meldung einer Runde. Seit Kapitel 101 schickt der
 * `no-geometry`-Weg bis zu fuenf Meldungen hintereinander, und die wichtigste
 * steht zuerst:
 *
 *   1. "Keine Oberflaechen gefunden"      <- die Hauptaussage
 *   2. "768 Punkte fehlen"                <- die Ursache
 *   3. "255 Bauteile doppelt gezeichnet"  <- Nebenbefund
 *   4. "44 Bauteile fehlen"               <- Nebenbefund
 *
 * Der Nutzer sah Nummer 4. Bei einem reinen Punktwolken-Modell stand am Ende
 * sogar "255 Bauteile doppelt gezeichnet" — das klingt nach einem anderen
 * Problem als "dieses Modell hat keine Flaechen".
 *
 * Warum Quelltextpruefung statt Aufruf: [JsBridge] braucht einen Context und
 * einen CoroutineScope; ohne Android-Framework laesst sich hier keine echte
 * Instanz bauen. Geprueft wird darum, DASS die Oberflaeche alle Meldungen
 * nimmt und in welcher Reihenfolge.
 */
class MessageOrderTest {

    private fun source(rel: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/com/threed/app/$rel"),
            java.io.File("app/src/main/java/com/threed/app/$rel")
        )
        return (candidates.firstOrNull { it.exists() } ?: error("nicht gefunden: $rel"))
            .readText()
    }

    private fun codeOnly(source: String): String =
        source.lines()
            .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")

    @Test
    fun `die Oberflaeche zeigt nicht nur die letzte Meldung`() {
        val screen = codeOnly(source("ui/browser/BrowserScreen.kt"))
        // Der alte Ausdruck: messages.lastOrNull()?.let { ... }
        assertFalse(
            "Die Oberflaeche zeigt weiter nur die letzte Meldung — " +
                "die Hauptaussage der no-geometry-Runde geht verloren.",
            Regex("""messages\.lastOrNull\(\)""").containsMatchIn(screen)
        )
        assertTrue(
            "Die Oberflaeche nutzt nicht localizedAll",
            screen.contains("localizedAll")
        )
    }

    @Test
    fun `localizedAll haengt die Meldungen in der gespeicherten Reihenfolge aneinander`() {
        val bridge = codeOnly(source("extraction/JsBridge.kt"))
        // joinToString ueber _messages in Listenreihenfolge — kein reversed,
        // kein sorted, kein last.
        val funBody = Regex(
            """fun localizedAll\([^)]*\)[^=]*=\s*([^\n]+)"""
        ).find(bridge)?.groupValues?.get(1)
        assertTrue("localizedAll nicht gefunden", funBody != null)
        val body = funBody!!.trim()
        assertTrue("localizedAll nutzt nicht _messages.value: $body",
            body.contains("_messages.value"))
        assertTrue("localizedAll kehrt die Reihenfolge um: $body",
            !body.contains("reversed"))
        assertTrue("localizedAll nimmt nur das letzte Element: $body",
            !body.contains("lastOrNull") && !body.contains("last("))
    }

    @Test
    fun `eine Punktwolke meldet zuerst die fehlenden Flaechen`() {
        // Die Aussage haengt an der Reihenfolge im Client: NO_SURFACES_FOUND
        // wird VOR den Zahlen geschickt. Sonst stuende die Erklaerung hinter
        // den Nebenbefunden.
        val client = codeOnly(source("extraction/ExtractorWebViewClient.kt"))
        val flaechen = client.indexOf("Kind.NO_SURFACES_FOUND")
        val punkte = client.indexOf("Kind.WEBGL_SKIPPED_PRIMITIVES")
        assertTrue("NO_SURFACES_FOUND fehlt", flaechen >= 0)
        assertTrue("WEBGL_SKIPPED_PRIMITIVES fehlt", punkte >= 0)
        assertTrue(
            "Die Hauptaussage steht hinter den Zahlen — der Nutzer liest " +
                "zuerst einen Nebenbefund.",
            flaechen < punkte
        )
    }

    @Test
    fun `beide Meldungen sind uebersetzt und die erste nennt das Fehlen`() {
        // Die Hauptaussage muss auch in der Zusammenfassung erkennbar sein.
        val de = BridgeMessages.localize(
            BridgeMessages.encode(BridgeMessages.Kind.NO_SURFACES_FOUND), StringsDe)
        val en = BridgeMessages.localize(
            BridgeMessages.encode(BridgeMessages.Kind.NO_SURFACES_FOUND), StringsEn)
        assertEquals("Deutsch nennt die Flaechen nicht", true, de.contains("Oberfl"))
        assertEquals("Englisch nennt die Flaechen nicht", true, en.contains("surface"))
    }
}
