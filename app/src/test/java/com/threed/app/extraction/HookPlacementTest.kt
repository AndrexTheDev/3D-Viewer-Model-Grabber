package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 118: Die Hooks müssen *vor* den Seitenskripten laufen.
 *
 * Der behobene Fehler war nicht „Skript fehlt", sondern „Skript fehlt, und
 * niemand sagt es": Bei `<HEAD>` fand die Prüfung einen Treffer, das Ersetzen
 * über `replaceFirst` (literal, schreibungsabhängig) aber keinen. Die Seite
 * kam unverändert zurück, und der Aufrufer setzte trotzdem „Hooks sind drin".
 *
 * Der WebGL-Recorder ist davon am härtesten betroffen: Er lässt sich nur
 * einmal installieren und zeichnet verspätet gestartet nichts mehr auf. Der
 * späte Fallback in `onPageFinished` ist für ihn also wertlos.
 */
class HookPlacementTest {

    private val tag = "<script>/* hooks */</script>"

    @Test
    fun `gross geschriebenes HEAD bekommt die Hooks`() {
        // Der Kern des Befunds: HTML verlangt keine Schreibweise für
        // Elementnamen. Vorher blieb diese Seite ohne Hooks.
        val html = "<HEAD><title>x</title></HEAD>"
        val result = HookPlacement.place(html, tag)

        assertTrue("Hooks fehlen: ${result.html}", result.html.contains(tag))
        assertEquals(HookPlacement.Where.HEAD, result.where)
    }

    @Test
    fun `gemischte Schreibweise bekommt die Hooks`() {
        val html = "<Head><meta charset=\"utf-8\"></Head>"
        val result = HookPlacement.place(html, tag)

        assertTrue("Hooks fehlen: ${result.html}", result.html.contains(tag))
        assertEquals(HookPlacement.Where.HEAD, result.where)
    }

    @Test
    fun `gross geschriebenes HTML ohne head bekommt die Hooks`() {
        val html = "<!DOCTYPE html><HTML lang=\"de\"><body>x</body></HTML>"
        val result = HookPlacement.place(html, tag)

        assertTrue("Hooks fehlen: ${result.html}", result.html.contains(tag))
        assertEquals(HookPlacement.Where.HTML, result.where)
    }

    @Test
    fun `die Hooks landen vor den Skripten der Seite`() {
        // Der eigentliche Zweck: Ein Recorder, der erst nach den
        // Zeichenaufrufen der Seite startet, sieht nichts mehr.
        val html = "<head><script>starteSzene()</script></head>"
        val result = HookPlacement.place(html, tag)

        val hookAt = result.html.indexOf(tag)
        val seiteAt = result.html.indexOf("starteSzene()")
        assertTrue(
            "Hooks stehen hinter dem Seitenskript ($hookAt > $seiteAt)",
            hookAt >= 0 && hookAt < seiteAt
        )
    }

    @Test
    fun `Attribute am html-Tag bleiben stehen`() {
        // Beim Selbstbau dieser Aenderung aufgefallen: Wer "<html" durch
        // "<html>" ersetzt, macht aus
        //     <html lang="de">
        // die Folge
        //     <html> lang="de"
        // Das Attribut steht danach als Text im Dokument, und die
        // Spracheinstellung der Seite ist weg. Eingefuegt wird deshalb nach
        // dem Tag-NAMEN, nicht anstelle des Wortes.
        val html = "<html lang=\"de\"><body>x</body></html>"
        val result = HookPlacement.place(html, tag)

        assertEquals(HookPlacement.Where.HTML, result.where)
        // Die Hooks stehen zwischen Tag-Name und Attribut — das ist die
        // Stelle, an der ein Skript laeuft, bevor der Rest des Dokuments
        // gelesen wird. Entscheidend ist, dass das Attribut UEBERHAUPT noch
        // dasteht: Der Fehler waere `<html> lang="de"`, also Attribut als
        // Text im Dokument.
        assertTrue(
            "Attribut verloren: ${result.html.substring(0, 60)}",
            result.html.contains("lang=\"de\">")
        )
        // Die zweite Haelfte — und die einzige, die den Fehler sicher
        // erkennt: Der kaputte Zustand schliesst das Tag VORZEITIG. Aus
        //     <html lang="de">   wird   <html> ... lang="de">
        // Nach `<html` steht dann sofort `>`. Im richtigen Zustand steht dort
        // das eingefuegte Skript (oder ein Leerzeichen), aber nie `>`.
        val nachTagName = result.html.substring(5, minOf(result.html.length, 8))
        assertFalse(
            "html-Tag wurde vorzeitig geschlossen: ${result.html.substring(0, 60)}",
            nachTagName.startsWith(">")
        )
        assertTrue("Hooks fehlen", result.html.contains(tag))
    }

    @Test
    fun `ein Tag-Aehnlicher Name wird nicht verwechselt`() {
        // "<htmlfoo>" ist kein <html>-Tag. Wer nur auf "<html" prueft,
        // setzt die Hooks in die Mitte eines fremden Namens.
        val result = HookPlacement.place("<htmlfoo>x</htmlfoo>", tag)

        assertEquals(HookPlacement.Where.FRONT, result.where)
        assertTrue("urspruenglicher Inhalt veraendert", result.html.endsWith("<htmlfoo>x</htmlfoo>"))
    }

    @Test
    fun `ein head mit Leerzeichen vor der Klammer wird erkannt`() {
        // Gueltiges HTML, das ein Suchwort "<head>" nicht findet.
        val result = HookPlacement.place("<head ><title>x</title></head>", tag)

        assertEquals(HookPlacement.Where.HEAD, result.where)
        assertTrue("Hooks fehlen", result.html.contains(tag))
    }

    @Test
    fun `eine Fragmentseite bekommt die Hooks davor`() {
        val result = HookPlacement.place("<p>nur ein Absatz</p>", tag)

        assertEquals(HookPlacement.Where.FRONT, result.where)
        assertTrue("Hooks fehlen", result.html.startsWith(tag))
        assertTrue("Seite verloren", result.html.endsWith("<p>nur ein Absatz</p>"))
    }

    @Test
    fun `der Hook-Text bleibt unveraendert im Ergebnis`() {
        // Wichtig wegen replaceFirst: Dessen Ersetzungs-String deutet `$`
        // und `\` als Gruppenzugriff. Der Hook-Code enthaelt beides
        // (regulaere Ausdruecke fuer URLs) — `$&` in einer Ersetzung fuegt
        // den Fund erneut ein. Deshalb wird ueber indexOf/substring ersetzt.
        val heikel = "<script>var r=/^https?:\\/\\/.+\\$&/; if (!m) {}</script>"
        val result = HookPlacement.place("<html><body>x</body></html>", heikel)

        assertTrue(
            "Hook-Text wurde veraendert: ${result.html.substring(0, 80)}",
            result.html.contains(heikel)
        )
    }

    @Test
    fun `jedes Ergebnis meldet sich als frueh platziert`() {
        // Die Meldung „Hooks sind drin" darf nicht auf einer Annahme
        // beruhen. Wenn das eines Tages nicht mehr stimmt, soll dieser Test
        // brechen und nicht der Nutzer.
        listOf("<head></head>", "<html></html>", "<p>x</p>").forEach { html ->
            assertTrue(
                "placedEarly falsch fuer $html",
                HookPlacement.place(html, tag).placedEarly
            )
        }
    }
}
