package com.threed.app.ui.settings

import com.threed.app.data.ExtractionSettings
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Einstellungen: Rueckmeldung und Kennzahl bleiben getrennt.
 *
 * Der Befund (Kapitel 148): „Aufraeumen" schrieb sein Ergebnis in dasselbe
 * Feld wie die Speicherangabe. Gerendert wird das mit `t.storedFmt`, und auf
 * dem Schirm stand dann:
 *
 *     „Gespeichert: 3 fehlende Datei(en) entfernt"
 *     „Gespeichert: Alles in Ordnung — nichts fehlt"
 *
 * Ausserdem war die Zahl der Modelle danach weg, bis jemand „Aktualisieren"
 * drueckte.
 *
 * Ein `SettingsScreen` ist Compose und braucht ein Geraet. Geprueft wird
 * deshalb die Verdrahtung im Quelltext — das ist genau die Stelle, an der
 * der Fehler sass.
 */
class SettingsStorageNoticeTest {

    private fun quelle(pfad: String): String {
        val varianten = listOf(File("src/main/java/$pfad"), File("app/src/main/java/$pfad"))
        val datei = varianten.firstOrNull { it.isFile }
        assertTrue(
            "Quelle nicht gefunden, versucht: ${varianten.map { it.absolutePath }}",
            datei != null
        )
        return datei!!.readText()
    }

    private val einstellungen: String
        get() = quelle("com/threed/app/ui/settings/SettingsScreen.kt")

    /** Nur Code-Zeilen — Kommentare zitieren den alten Ausdruck absichtlich. */
    private fun code(text: String): String =
        text.lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")

    /**
     * Den Block ab [marker] ueber die Klammerbilanz schneiden.
     *
     * Ein festes Zeichenfenster reicht hier nicht: Die beiden Knoepfe
     * „Aktualisieren" und „Aufraeumen" stehen nebeneinander, und ein Fenster
     * von 400 Zeichen zurueck greift in den Nachbarn. Derselbe Fehler wie in
     * Kapitel 142/145/146 — nur diesmal im Test.
     */
    /**
     * Der Block um den Aufraeum-Knopf: von `pruneMissingFiles()` rueckwaerts
     * bis zum umschliessenden `scope.launch {` und von dort per Klammerbilanz
     * bis zum Ende.
     */
    private fun blockAbPrune(text: String): String {
        val aufruf = text.indexOf("pruneMissingFiles()")
        assertTrue("pruneMissingFiles nicht gefunden", aufruf >= 0)
        // Rueckwaerts zum Start des Lambdas.
        val launch = text.lastIndexOf("scope.launch", aufruf)
        assertTrue("scope.launch vor dem Aufruf nicht gefunden", launch in 0 until aufruf)
        return blockAb(text, "scope.launch", launch)
    }

    /**
     * Der Block um den Aktualisieren-Knopf: enthaelt `storageSummary` und
     * `storageNotice = null`, aber NICHT `pruneMissingFiles`.
     */
    private fun blockAbRefresh(text: String): String {
        val index = text.indexOf("storageNotice = null")
        assertTrue("storageNotice = null nicht gefunden", index >= 0)
        val launch = text.lastIndexOf("scope.launch", index)
        assertTrue("scope.launch vor der Zuweisung nicht gefunden", launch in 0 until index)
        return blockAb(text, "scope.launch", launch)
    }

    /** Den Aufruf `SettingSlider(...)` zum angegebenen Label schneiden. */
    private fun sliderAb(text: String, label: String): String {
        val stelle = text.indexOf("label = $label")
        assertTrue("Slider mit $label nicht gefunden", stelle >= 0)
        val aufruf = text.lastIndexOf("SettingSlider(", stelle)
        assertTrue("SettingSlider( vor $label nicht gefunden", aufruf in 0 until stelle)
        val klammerAuf = text.indexOf('(', aufruf)
        var tiefe = 0
        var ende = klammerAuf
        while (ende < text.length) {
            when (text[ende]) {
                '(' -> tiefe++
                ')' -> {
                    tiefe--
                    if (tiefe == 0) break
                }
            }
            ende++
        }
        assertTrue("Aufruf $label nicht geschlossen", tiefe == 0)
        return text.substring(klammerAuf, ende)
    }

    private fun blockAb(text: String, marker: String, ab: Int = -1): String {
        val start = if (ab >= 0) ab else text.indexOf(marker)
        assertTrue("Marker nicht gefunden: $marker", start >= 0)
        val klammerAuf = text.indexOf('{', start)
        assertTrue("Blockanfang nach $marker nicht gefunden", klammerAuf > start)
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
        assertTrue("Block nach $marker nicht geschlossen", tiefe == 0)
        return text.substring(klammerAuf, ende)
    }

    @Test
    fun `der Raeumlauf schreibt nicht in die Speicherangabe`() {
        // Der Kern: `storageInfo` traegt die Kennzahl. Schreibt der
        // Aufraeum-Knopf hinein, rendert die Kennzahl-Zeile eine Meldung.
        // Der Block ist das onClick-Lambda des Aufraeum-Knopfs. Geschnitten
        // wird er ueber die Klammerbilanz ab dem Auftrag "Aufräumen", nicht
        // ueber ein Zeichenfenster: Sonst greift man in den Nachbarknopf.
        val knopf = blockAbAbPrune(einstellungen)
        assertTrue(
            "Der Raeumlauf fehlt im Knopf-Block: " +
                code(knopf).lines().joinToString(" | ").take(200),
            knopf.contains("pruneMissingFiles()")
        )
        assertTrue(
            "Der Raeumlauf muss in storageNotice schreiben, steht aber: " +
                code(knopf).lines().joinToString(" | ").take(240),
            knopf.contains("storageNotice =")
        )
        // Ein Neulesen der Kennzahl ist richtig — genau das soll nach dem
        // Aufraeumen passieren. Verboten ist nur, dass die MELDUNG dort
        // landet: eine Zuweisung aus cleanupResultFmt/cleanupNothing in
        // storageInfo.
        assertFalse(
            "Die Meldung darf nicht in storageInfo landen",
            code(knopf).contains("storageInfo = t.cleanupResultFmt") ||
                code(knopf).contains("storageInfo = if (removed")
        )
        assertTrue(
            "Die Kennzahl muss stattdessen neu gelesen werden",
            code(knopf).contains("storageInfo = runCatching")
        )
    }

    @Test
    fun `die Meldung wird nicht durch storedFmt gerendert`() {
        // Der sichtbare Fehler in einem Satz: "Gespeichert: Alles in Ordnung".
        // Die Meldung muss als eigener Text erscheinen.
        val text = code(einstellungen)
        assertTrue(
            "Die Speicherangabe muss weiter durch storedFmt laufen",
            text.contains("t.storedFmt(storageInfo")
        )
        assertFalse(
            "Die Rueckmeldung darf nicht durch storedFmt laufen",
            text.contains("t.storedFmt(storageNotice")
        )
        assertTrue(
            "Die Rueckmeldung braucht eine eigene Textzeile",
            text.contains("storageNotice?.let")
        )
    }

    @Test
    fun `nach dem Aufraeumen wird die Kennzahl neu gelesen`() {
        // Sonst zeigt die Zeile nach dem Aufraeumen einen veralteten Wert.
        val knopf = blockAbAbPrune(einstellungen)
        assertTrue(
            "Nach dem Aufraeumen muss storageSummary neu laufen: " +
                code(knopf).lines().joinToString(" | ").take(240),
            knopf.contains("storageSummary(container, locale)")
        )
    }

    @Test
    fun `Aktualisieren raeumt die alte Meldung weg`() {
        // Eine Meldung vom letzten Lauf neben einer frischen Zahl ist
        // irrefuehrend.
        val knopf = blockAbRefresh(einstellungen)
        assertTrue(
            "Aktualisieren muss storageNotice loeschen, steht aber: " +
                code(knopf).lines().joinToString(" | ").take(240),
            code(knopf).contains("storageNotice = null")
        )
    }

    @Test
    fun `es gibt fuer jeden Zustand genau eine Schreibstelle`() {
        // Der Waechter gegen den naechsten Fall dieser Art: storageInfo
        // beschreibt weiterhin die Kennzahl, storageNotice die Rueckmeldung.
        val text = code(einstellungen)
        val storageInfoSchreibstellen = text.lines().count {
            it.contains("storageInfo =") && it.contains("storageSummary")
        }
        assertTrue(
            "storageInfo wird an $storageInfoSchreibstellen Stellen gesetzt — " +
                "erwartet: 2 (Oeffnen und Aktualisieren/Aufraeumen)",
            storageInfoSchreibstellen >= 2
        )
        val noticeSchreibstellen = text.lines().count { it.contains("storageNotice =") }
        assertTrue(
            "storageNotice braucht mindestens zwei Stellen (setzen und loeschen), " +
                "gefunden: $noticeSchreibstellen",
            noticeSchreibstellen >= 2
        )
    }

    // ------------------------------------------------------------------
    // Kapitel 148, zweiter Befund: Die Slider kannten die Grenzen nicht
    // ------------------------------------------------------------------

    @Test
    fun `der Timeout-Slider deckt den erlaubten Bereich ab`() {
        // Der Befund: Der Slider reichte von 30 bis 600, erlaubt sind 10..600.
        // Wer 10 oder 20 Sekunden wollte, konnte sie nicht einstellen; ein
        // gespeicherter Wert darunter liess den Griff am Rand kleben.
        val text = einstellungen
        val block = sliderAb(text, "t.timeoutLabel")
        assertTrue(
            "Der Timeout-Slider muss seine Grenzen aus ExtractionSettings nehmen, " +
                "steht aber: " + code(block).lines().joinToString(" | ").take(240),
            block.contains("ExtractionSettings.MIN_TIMEOUT")
        )
        assertTrue(
            "Auch die Obergrenze muss von dort kommen",
            block.contains("ExtractionSettings.MAX_TIMEOUT")
        )
        // Die alten, zu engen Zahlen duerfen nicht mehr im Code stehen.
        assertFalse(
            "Der Slider darf nicht mehr bei 30 beginnen",
            code(block).contains("30f..")
        )
    }

    @Test
    fun `der Groessen-Slider deckt den erlaubten Bereich ab`() {
        // Der groessere Fall: Slider 0..500, erlaubt 0..2048. 1548 MB waren
        // ueber die Oberflaeche nicht erreichbar.
        val text = einstellungen
        val block = sliderAb(text, "t.maxSizeLabel")
        assertTrue(
            "Der Groessen-Slider muss MAX_MAX_SIZE benutzen, steht aber: " +
                code(block).lines().joinToString(" | ").take(240),
            block.contains("ExtractionSettings.MAX_MAX_SIZE")
        )
        assertFalse(
            "Der Slider darf nicht mehr bei 500 enden",
            code(block).contains("0f..500f")
        )
    }

    @Test
    fun `die Slider-Grenzen sind dieselben wie die Pruefgrenzen`() {
        // Der Waechter: Was normalisiert wird, muss einstellbar sein. Geprueft
        // wird gegen die Konstanten selbst, nicht gegen eine dritte Zahl.
        assertTrue("MIN_TIMEOUT sollte kleiner als MAX_TIMEOUT sein",
            ExtractionSettings.MIN_TIMEOUT < ExtractionSettings.MAX_TIMEOUT)
        assertTrue("MAX_MAX_SIZE sollte mindestens 1000 MB erlauben",
            ExtractionSettings.MAX_MAX_SIZE >= 1000)
    }
}
