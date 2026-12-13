package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Befund (Kapitel 160): `resetDetected()` leerte Fundliste und Merksatz,
 * aber nicht Meldungs- und Fehlerlisten — obwohl die Oberflaeche beide als
 * GANZEN Satz liest (`localizedAll` verbindet mit " - ", die Fehlerzeile nimmt
 * `lastOrNull()`). Ein Fehler von der alten Seite erschien damit bei der
 * ersten Aktion auf der neuen, als waere sie gescheitert.
 *
 * Warum Quelltextpruefung und ein Nachbau statt einer echten [JsBridge]:
 * Die Klasse braucht Context und CoroutineScope; ohne Android-Framework laesst
 * sich hier keine Instanz bauen. Der Nachbau haelt die Regeln, der
 * Quelltextwaechter haelt fest, dass `resetDetected` sie auch benutzt.
 */
class MessageResetTest {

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

    /**
     * Die schliessende Klammer auf vier Einrueckungsebenen.
     *
     * Warum nicht als Literal: `kt-bilanz.py` zaehlt Klammern, die in
     * Zeichenketten stehen, mit (der Kopfkommentar des Werkzeugs behauptet
     * das Gegenteil — Kapitel 160). Ein Literal mit einer Klammer darin
     * macht die Bilanz der Datei also falsch, obwohl der Code stimmt.
     */
    private val SCHLUSS = "\n    " + 0x7D.toChar()

    /** Rumpf ab [marker] bis zur schliessenden Klammer auf 4 Ebenen. */
    private fun bodyOf(code: String, marker: String): String {
        val start = code.indexOf(marker)
        if (start < 0) return ""
        return code.substring(start).substringBefore(SCHLUSS)
    }

    /**
     * Der Zustand der Bruecke, so weit er hier zaehlt: zwei Listen und ihre
     * Zaehler. Nachgebaut, weil der echte Typ nicht instanziierbar ist.
     */
    private class BrueckenZustand {
        var messages: List<String> = emptyList()
        var errors: List<String> = emptyList()
        var messageCount = 0
        var errorCount = 0

        fun pushMessage(m: String) {
            messages = (messages + m).takeLast(5)
            messageCount += 1
        }

        fun pushError(e: String) {
            errors = (errors + e).takeLast(5)
            errorCount += 1
        }

        fun resetMessages() {
            messages = emptyList()
            errors = emptyList()
            messageCount = 0
            errorCount = 0
        }

        /** Der alte Stand: nur Fundliste und Merksatz. */
        fun resetDetectedAlt() {
            // _detected und _savedUrls — hier nicht modelliert
        }

        fun resetDetectedNeu() {
            resetDetectedAlt()
            resetMessages()
        }
    }

    @Test
    fun `ein Seitenwechsel laesst keine Meldung der alten Seite stehen`() {
        val zustand = BrueckenZustand()
        zustand.pushMessage("no-geometry:768:0:255:44")
        zustand.pushError("saved-without-animation:Materialien")
        assertEquals(1, zustand.messages.size)
        assertEquals(1, zustand.errors.size)

        zustand.resetDetectedNeu()

        assertTrue(
            "Meldungen der alten Seite duerfen nicht stehen bleiben: ${zustand.messages}",
            zustand.messages.isEmpty()
        )
        assertTrue(
            "Fehler der alten Seite duerfen nicht stehen bleiben: ${zustand.errors}",
            zustand.errors.isEmpty()
        )
    }

    @Test
    fun `die Zaehler gehen mit zurueck`() {
        val zustand = BrueckenZustand()
        repeat(3) { zustand.pushMessage("m$it") }
        repeat(2) { zustand.pushError("e$it") }
        assertEquals(3, zustand.messageCount)
        assertEquals(2, zustand.errorCount)

        zustand.resetDetectedNeu()

        // Sonst gilt auf der neuen Seite `count > savedBefore` fuer eine
        // Meldung, die es nicht mehr gibt — die Rueckmeldung bliebe aus.
        assertEquals("messageCount muss zurueckgehen", 0, zustand.messageCount)
        assertEquals("errorCount muss zurueckgehen", 0, zustand.errorCount)
    }

    @Test
    fun `ohne Zuruecksetzen ueberlebt die alte Meldung den Seitenwechsel`() {
        // Gegenprobe: Waere die Liste ohnehin leer, waere der Test oben
        // wertlos. Hier derselbe Ablauf mit dem ALTEN Reset.
        val zustand = BrueckenZustand()
        zustand.pushMessage("no-geometry:768:0:255:44")
        zustand.pushError("saved-without-animation:Materialien")

        zustand.resetDetectedAlt()

        assertFalse("Die alte Meldung steht noch da", zustand.messages.isEmpty())
        assertFalse("Der alte Fehler steht noch da", zustand.errors.isEmpty())
        // Und genau das war das Problem: Die naechste Rueckmeldung zeigt ihn mit.
        val sichtbar = (zustand.messages + "neue Meldung").joinToString(" - ")
        assertTrue(
            "Die Meldung der alten Seite erscheint in der Rueckmeldung der neuen: $sichtbar",
            sichtbar.contains("no-geometry")
        )
    }

    @Test
    fun `resetDetected ruft resetMessages auf`() {
        val code = codeOnly(source("extraction/JsBridge.kt"))
        val body = bodyOf(code, "fun resetDetected(")
        assertTrue(
            "resetDetected muss die Meldungen mit zuruecksetzen: $body",
            body.contains("resetMessages()")
        )
    }

    @Test
    fun `resetMessages leert beide Listen und beide Zaehler`() {
        val body = bodyOf(codeOnly(source("extraction/JsBridge.kt")), "private fun resetMessages(")
        assertTrue("_messages leeren", body.contains("_messages.update { emptyList() }"))
        assertTrue("_errors leeren", body.contains("_errors.update { emptyList() }"))
        assertTrue("_messageCount zuruecksetzen", body.contains("_messageCount.update { 0 }"))
        assertTrue("_errorCount zuruecksetzen", body.contains("_errorCount.update { 0 }"))
    }

    @Test
    fun `kein direktes Schreiben in die Meldungs-Flows`() {
        // Dieselbe Regel wie in StateUpdateAtomicityTest: `value =` waere ein
        // Lesen-Aendern-Schreiben und ginge bei parallelen Meldungen verloren.
        val code = codeOnly(source("extraction/JsBridge.kt"))
        val namen = listOf("_messages", "_errors", "_messageCount", "_errorCount")
        namen.forEach { name ->
            assertFalse(
                "$name darf nicht per value= gesetzt werden",
                Regex(Regex.escape(name) + "\\.value\\s*=").containsMatchIn(code)
            )
        }
    }
}
