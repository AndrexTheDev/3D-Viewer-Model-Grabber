package com.threed.app.ui.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 158: Die Hilfe-Suche fand nicht, was auf dem Bildschirm stand.
 *
 * `formatHelpText` entfernt die `**`-Marker beim Rendern — aus
 * `Start **wichtig** Ende` wird der angezeigte Text `Start wichtig Ende`.
 * Die Suche lief aber gegen den **rohen** Text:
 *
 * ```kotlin
 * topic.body.contains(needle, ignoreCase = true)
 * ```
 *
 * Wer „Tab Browser" eingab — genau das, was im Hilfetext steht — fand nichts,
 * weil im Rohtext `Tab **Browser**` steht. Für den Nutzer ist das nicht von
 * „dazu gibt es keinen Abschnitt" zu unterscheiden: Der Abschnitt war da, die
 * Suche sah nur Zeichen, die niemand sieht.
 */
class HelpSearchTest {

    @Test
    fun `einfacher Text bleibt unveraendert`() {
        assertEquals("Nur Text.", HelpSearch.visibleText("Nur Text."))
    }

    @Test
    fun `Fettmarker verschwinden wie beim Rendern`() {
        assertEquals(
            "Start wichtig Ende",
            HelpSearch.visibleText("Start **wichtig** Ende")
        )
    }

    @Test
    fun `mehrere Marker verschwinden alle`() {
        assertEquals(
            "eins Mitte zwei",
            HelpSearch.visibleText("**eins** Mitte **zwei**")
        )
    }

    @Test
    fun `ein einzelner Marker bleibt stehen`() {
        // `formatHelpText` laesst ihn stehen, damit kein Text verloren geht.
        // Die Suche soll nicht mehr verstecken als die Anzeige.
        assertEquals("A **B", HelpSearch.visibleText("A **B"))
    }

    @Test
    fun `der Text nach einem einzelnen Marker bleibt erhalten`() {
        val raw = "Anfang **offen und dann nichts mehr"
        assertTrue(
            "Text wurde gekuerzt: ${HelpSearch.visibleText(raw)}",
            HelpSearch.visibleText(raw).contains("offen und dann nichts mehr")
        )
    }

    @Test
    fun `die Suche findet einen Ausdruck ueber eine Fettmarkierung hinweg`() {
        // Das ist der Befund: Der Nutzer liest „Tab Browser", der Rohtext
        // enthaelt „Tab **Browser**".
        val raw = "1. Geh in den Tab **Browser** und tippe die Adresse ein."
        val sichtbar = HelpSearch.visibleText(raw)

        assertFalse(
            "Der Rohtext darf den Ausdruck nicht enthalten — sonst waere der Befund keiner",
            raw.contains("Tab Browser")
        )
        assertTrue(
            "Der sichtbare Text muss den Ausdruck enthalten",
            sichtbar.contains("Tab Browser")
        )
    }

    @Test
    fun `der Marker selbst ist kein Suchbegriff mehr`() {
        // Gegenprobe: Wuerde `visibleText` nichts entfernen, fände die Suche
        // nach '**' weiterhin Treffer — ein Zeichen, das niemand sieht.
        assertFalse(HelpSearch.visibleText("Start **wichtig** Ende").contains("**"))
    }

    @Test
    fun `visibleText stimmt mit dem gerenderten Text ueberein`() {
        // Die eigentliche Forderung: Suche und Anzeige sehen denselben Text.
        // Geprueft an denselben Faellen wie HelpTextTest.
        listOf(
            "Nur einfacher Text.",
            "Start **wichtig** Ende",
            "**eins** Mitte **zwei**",
            "A **B",
            "Anfang **offen und dann nichts mehr"
        ).forEach { raw ->
            assertEquals(
                "Anzeige und Suche sehen '$raw' verschieden",
                formatHelpText(raw).text,
                HelpSearch.visibleText(raw)
            )
        }
    }

    @Test
    fun `die Suche benutzt den sichtbaren Text`() {
        // Waechter gegen den Rueckfall auf `topic.body.contains(...)`.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/ui/help/HelpScreen.kt"),
            java.io.File("app/src/main/java/com/threed/app/ui/help/HelpScreen.kt")
        ).first { it.isFile }
        val text = datei.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertEquals(
            "Die Suche darf nicht mehr gegen den Rohtext laufen",
            0,
            Regex("topic\\.body\\.contains\\(").findAll(text).count()
        )
        assertEquals(
            "Die Suche muss den sichtbaren Text benutzen",
            1,
            Regex("HelpSearch\\.visibleText\\(").findAll(text).count()
        )
    }
}
