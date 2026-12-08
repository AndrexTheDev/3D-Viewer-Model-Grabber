package com.threed.app.extraction

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zustandsaenderungen muessen atomar sein.
 *
 * Der Befund: An vier Stellen in [JsBridge] stand
 *   _zaehler.value = _zaehler.value + 1
 * Alle vier laufen in `Dispatchers.IO`, und bis zu MAX_PARALLEL_JOBS
 * Exporte duerfen gleichzeitig laufen. Das ist ein Lesen, Addieren und
 * Schreiben in zwei Schritten — enden zwei Exporte im selben Moment,
 * geht ein Inkrement verloren.
 *
 * Was daran haengt: `BrowserScreen` zeigt bei jeder Erhoehung von
 * `savedCount` die Meldung „gespeichert" und schiesst das Vorschaubild.
 * Ein verlorenes Inkrement heisst also: Das Modell liegt in der
 * Bibliothek, aber niemand sagt es, und es bekommt kein Bild.
 *
 * Kotlin bietet `MutableStateFlow.update`, das intern vergleicht und
 * setzt, bis es greift. Dieser Test haelt fest, dass es benutzt wird —
 * ein Kompilierfehler entsteht bei der alten Fassung naemlich nicht.
 */
class StateUpdateAtomicityTest {

    private fun bridgeSource(): String {
        val candidates = listOf(
            java.io.File("src/main/java/com/threed/app/extraction/JsBridge.kt"),
            java.io.File("app/src/main/java/com/threed/app/extraction/JsBridge.kt")
        )
        return (candidates.firstOrNull { it.exists() } ?: error("JsBridge.kt nicht gefunden"))
            .readText()
    }

    /** Entfernt Kommentare — die Begruendung zitiert den alten Code. */
    private fun codeOnly(source: String): String =
        source.lines()
            .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")

    @Test
    fun `no state flow is updated with a read-modify-write`() {
        val code = codeOnly(bridgeSource())
        // Muster: _x.value = _x.value + … / _x.value = (_x.value + …) …
        val pattern = Regex("""(_\w+)\.value\s*=\s*\(?\s*\1\.value""")
        val hit = pattern.find(code)
        assertFalse(
            "Nicht-atomares Update gefunden: ${hit?.value} — " +
                "bei parallelen Exporten geht ein Inkrement verloren. " +
                "Erwartet: _x.update { it + … }",
            hit != null
        )
    }

    @Test
    fun `saved count uses update`() {
        val code = codeOnly(bridgeSource())
        assertTrue(
            "countSaved muss _savedCount.update benutzen",
            Regex("""_savedCount\.update\s*\{""").containsMatchIn(code)
        )
    }

    @Test
    fun `messages and errors use update`() {
        val code = codeOnly(bridgeSource())
        assertTrue(
            "_messages muss per update geschrieben werden",
            Regex("""_messages\.update\s*\{""").containsMatchIn(code)
        )
        assertTrue(
            "_errors muss per update geschrieben werden",
            Regex("""_errors\.update\s*\{""").containsMatchIn(code)
        )
        assertTrue(
            "_messageCount muss per update geschrieben werden",
            Regex("""_messageCount\.update\s*\{""").containsMatchIn(code)
        )
        assertTrue(
            "_errorCount muss per update geschrieben werden",
            Regex("""_errorCount\.update\s*\{""").containsMatchIn(code)
        )
    }

    @Test
    fun `the duplicate check happens inside the update`() {
        // Der Befund war hier feiner als ein blosses read-modify-write:
        // Die Dublettenpruefung stand VOR dem Schreiben, auf einem
        // Schnappschuss. Zwei gleichzeitige Aufrufe lasen denselben Stand,
        // der zweite ueberschrieb den ersten — das zuerst erkannte Modell
        // verschwand wieder aus dem Panel.
        //
        // Es genuegt also nicht, dass `update` irgendwo steht: Die Pruefung
        // muss in der Lambda liegen. Steht sie davor, ist sie wieder nur
        // eine Momentaufnahme.
        val code = codeOnly(bridgeSource())
        val block = code.substringAfter("fun onDetectedModel", "")
            .substringBefore("\n    }")
        assertTrue(
            "onDetectedModel muss _detected.update benutzen",
            Regex("""_detected\.update\s*\{""").containsMatchIn(block)
        )
        assertTrue(
            "Die Dublettenpruefung muss INNERHALB der update-Lambda stehen — " +
                "davor ist sie nur ein Schnappschuss",
            Regex("""_detected\.update\s*\{[^}]*normalizedKey""", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(block)
        )
        assertFalse(
            "Kein Lesen von _detected.value mehr in onDetectedModel",
            Regex("""_detected\.value""").containsMatchIn(block)
        )
    }

    @Test
    fun `saved urls use update`() {
        val code = codeOnly(bridgeSource())
        assertTrue(
            "markSaved muss _savedUrls.update benutzen — sonst ueberschreibt " +
                "ein paralleler Download die URL des anderen",
            Regex("""_savedUrls\.update\s*\{""").containsMatchIn(code)
        )
    }
}
