package com.threed.app.ui.help

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Zustand der Einfuehrung: gespeichert, zurueckgesetzt, richtig verdrahtet.
 *
 * `IntroState` selbst braucht einen Android-`Context` und laesst sich hier
 * nicht ausfuehren. Geprueft wird deshalb, was ohne Context pruefbar ist:
 * die Verdrahtung zwischen den Schreibstellen und den Lesestellen.
 *
 * Der Befund (Kapitel 147): `IntroState.reset` stand mit dem Kommentar
 * "Fuer 'Einfuehrung erneut zeigen' in den Einstellungen" in der Datei und
 * wurde nirgends gerufen. Der Knopf in den Einstellungen setzte nur
 * `visible = true` — die Einfuehrung erschien fuer eine Sitzung und war nach
 * dem Neustart wieder weg. Der Text `introReset` ("Die Einfuehrung erscheint
 * beim naechsten Start") sagte das Gegenteil.
 */
class IntroStateContractTest {

    private fun quelle(pfad: String): String {
        // Der Test laeuft im Modulverzeichnis `app/`.
        val varianten = listOf(File("src/main/java/$pfad"), File("app/src/main/java/$pfad"))
        val datei = varianten.firstOrNull { it.isFile }
        assertTrue(
            "Quelle nicht gefunden, versucht: ${varianten.map { it.absolutePath }}",
            datei != null
        )
        return datei!!.readText()
    }

    @Test
    fun `open setzt den gespeicherten Zustand zurueck`() {
        // Der eigentliche Beleg: Wer die Einfuehrung erneut oeffnet, muss sie
        // beim naechsten Start wieder bekommen. Ohne das Zuruecksetzen ist der
        // Knopf ein Sitzungs-Effekt.
        val text = quelle("com/threed/app/ui/help/SetupWizard.kt")

        val start = text.indexOf("fun rememberIntroState")
        assertTrue("rememberIntroState nicht gefunden", start >= 0)

        // Block ueber die Klammerbilanz schneiden — nicht ueber eine feste
        // Zeichenzahl (siehe Kapitel 142, 145, 146).
        val klammerAuf = text.indexOf('{', start)
        var tiefe = 0
        var ende = klammerAuf
        while (ende < text.length) {
            when (text[ende]) {
                '{' -> tiefe++
                '}' -> {
                    tiefe--
                    if (tiefe == 0) break
                }
            }
            ende++
        }
        val rumpf = text.substring(klammerAuf, ende)

        // In open { ... } muss ein Zuruecksetzen stehen.
        val openStart = rumpf.indexOf("open =")
        assertTrue("open-Lambda nicht gefunden", openStart >= 0)
        val openBlock = rumpf.substring(openStart)

        assertTrue(
            "open muss IntroState.reset rufen, steht aber: " +
                openBlock.lines().filterNot { it.trimStart().startsWith("//") }
                    .joinToString(" | ").take(220),
            openBlock.contains("IntroState.reset(context)")
        )
    }

    @Test
    fun `reset wird im Produktionscode benutzt`() {
        // Der Befund in einem Satz: Die Funktion existierte, aber niemand rief
        // sie. Eine Suche nach der Schreibweise findet jetzt eine Aufrufstelle.
        val text = quelle("com/threed/app/ui/help/SetupWizard.kt")
        val aufrufe = text.lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .count { it.contains("IntroState.reset(") }

        assertTrue("IntroState.reset wird nirgends gerufen", aufrufe >= 1)
        // Sie darf genau einmal gerufen werden: in open. Ein zweiter Aufruf
        // irgendwo waere eine unerwartete Nebenwirkung.
        assertTrue("reset sollte genau einmal gerufen werden, gefunden: $aufrufe", aufrufe == 1)
    }

    @Test
    fun `die Einstellungen zeigen den Knopf und rufen den Zustand`() {
        // Die Kette, die der Nutzer sieht: Knopf -> show() -> open() ->
        // reset() -> beim naechsten Start wieder sichtbar.
        val einstellungen = quelle("com/threed/app/ui/settings/SettingsScreen.kt")
        assertTrue(
            "Der Knopf muss onShowIntro rufen",
            einstellungen.contains("onClick = onShowIntro")
        )

        val nav = quelle("com/threed/app/ui/ThreeDNavHost.kt")
        assertTrue(
            "onShowIntro muss an intro.show() haengen",
            nav.contains("onShowIntro = { intro.show() }")
        )
    }

    @Test
    fun `der Text verspricht nur, was der Code haelt`() {
        // introReset sagt "Die Einfuehrung erscheint beim naechsten Start".
        // Das stimmt nur, wenn open zuruecksetzt. Beide Texte muessen
        // existieren — sonst ist die Zusicherung einseitig.
        val de = quelle("com/threed/app/ui/i18n/StringsDe.kt")
        val en = quelle("com/threed/app/ui/i18n/StringsEn.kt")
        assertTrue("introReset fehlt in DE", de.contains("override val introReset"))
        assertTrue("introReset fehlt in EN", en.contains("override val introReset"))
    }

    @Test
    fun `Ueberspringen umgeht den Verantwortungshinweis nicht`() {
        // Die Zusicherung aus der Klassen-Doku: "Wer den Wizard ueberspringt,
        // muss den Hinweis weiterhin sehen". Getragen wird sie von
        // legalPending im NavHost, nicht vom Wizard selbst.
        val nav = quelle("com/threed/app/ui/ThreeDNavHost.kt")
        assertTrue(
            "legalPending muss aus LegalNotice.hasAccepted kommen",
            nav.contains("legalPending") &&
                nav.contains("LegalNotice.hasAccepted")
        )
        // Und der Wizard darf ihn nicht selbst setzen.
        val wizard = quelle("com/threed/app/ui/help/SetupWizard.kt")
        assertFalse(
            "Der Wizard darf den Hinweis nicht selbst annehmen",
            wizard.contains("LegalNotice.accept")
        )
    }
}
