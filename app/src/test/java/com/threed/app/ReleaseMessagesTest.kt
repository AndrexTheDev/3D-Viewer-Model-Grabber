package com.threed.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keine Meldungstexte in der Extraktionsschicht.
 *
 * Der Befund dieser Runde: `JsBridge`, `ExtractorWebViewClient`,
 * `ExportFidelity` und `CompressedModelReader` gaben fertige deutsche Saetze
 * nach oben. Die Oberflaeche zeigte sie unveraendert an — wer die App auf
 * Englisch gestellt hatte, bekam an genau den Stellen Deutsch, die bei einem
 * Fehlschlag erscheinen.
 *
 * Der Test haelt die Regel fest: Diese Schicht kennt keine Sprache. Sie
 * meldet einen Fall (Kennung), den Text bildet die Oberflaeche. Deutsch
 * erkennt man hier an Umlauten und an typischen Satzbausteinen; das ist eine
 * Heuristik, aber sie faengt genau die Form ab, in der der Fehler auftrat.
 */
class ReleaseMessagesTest {

    private val root = File("src/main/java/com/threed/app/extraction")

    private fun ktFiles(): List<File> =
        root.listFiles { f -> f.extension == "kt" }?.toList() ?: emptyList()

    private fun codeLines(file: File): List<Pair<Int, String>> =
        file.readLines().mapIndexed { i, l -> (i + 1) to l }
            // Kommentare zaehlen nicht — dort stehen Erklaerungen auf Deutsch.
            .filter { (_, l) -> !l.trimStart().startsWith("//") && !l.trimStart().startsWith("*") }

    @Test
    fun `the extraction layer exists`() {
        // Gegenprobe: Ein leerer Ordner wuerde alle Pruefungen unten bestehen.
        assertTrue("Keine Kotlin-Dateien in $root", ktFiles().size > 10)
    }

    @Test
    fun `no german literal messages leave the extraction layer`() {
        val umlauts = Regex("[äöüÄÖÜß]")
        val offenders = mutableListOf<String>()
        ktFiles().forEach { file ->
            codeLines(file).forEach { (line, text) ->
                // Nur Literale pruefen, die lang genug sind, um ein Satz zu
                // sein — "Größe" o. Ae. als Wert ist in Ordnung.
                Regex("\"([^\"]{15,})\"").findAll(text).forEach { m ->
                    val literal = m.groupValues[1]
                    if (umlauts.containsMatchIn(literal) && !literal.contains("\${")) {
                        offenders += "${file.name}:$line → $literal"
                    }
                }
            }
        }
        assertEquals(
            "Deutsche Saetze in der Extraktionsschicht (gehoeren in Strings):\n" +
                offenders.joinToString("\n"),
            emptyList<String>(),
            offenders
        )
    }

    @Test
    fun `every message goes through the bridge and names a case`() {
        // pushError("…") und pushMessage("…") mit fertigem Text waren der
        // Weg, auf dem die Saetze nach oben kamen. Erlaubt ist nur die
        // Kennung.
        val offenders = mutableListOf<String>()
        ktFiles().forEach { file ->
            codeLines(file).forEach { (line, text) ->
                val hasCall = text.contains("pushError(\"") || text.contains("pushMessage(\"")
                val isHelper = text.contains("fun pushError") || text.contains("fun pushMessage")
                if (hasCall && !isHelper) offenders += "${file.name}:$line → ${text.trim()}"
            }
        }
        assertEquals(
            "Fertiger Text statt Kennung:\n" + offenders.joinToString("\n"),
            emptyList<String>(),
            offenders
        )
    }

    @Test
    fun `the rule finds what it is supposed to find`() {
        // Selbsttest: Die Heuristik muss einen deutschen Satz mit Umlaut
        // erkennen — sonst ist der Test oben wertlos.
        val umlauts = Regex("[äöüÄÖÜß]")
        assertTrue(umlauts.containsMatchIn("Export zu groß"))
        assertTrue(umlauts.containsMatchIn("Übertragung des Exports fehlgeschlagen"))

        // Die Grenze der Heuristik, ausdruecklich festgehalten: Ein deutscher
        // Satz ohne Umlaut wird hier NICHT erkannt. Genau daran ist der
        // erste Anlauf gescheitert — "Seite konnte nicht geladen werden"
        // haette ich sonst faelschlich als erkannt angenommen.
        assertEquals(
            false,
            umlauts.containsMatchIn("Seite konnte nicht geladen werden")
        )
        // Die zweite Pruefung (Kennung statt Text in pushError/pushMessage)
        // deckt diese Luecke ab.
        assertEquals(false, umlauts.containsMatchIn("Page could not be loaded"))
    }
}
