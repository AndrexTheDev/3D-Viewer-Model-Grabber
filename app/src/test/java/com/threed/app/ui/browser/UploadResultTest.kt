package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Kapitel 152: Die Mehrfachauswahl kam nie bei der Seite an.
 *
 * Geprueft wird `UploadResult` — die Entscheidung, aus welcher Quelle die
 * Auswahl des Datei-Dialogs gelesen wird. Reine Daten, kein Geraet.
 *
 * Der Befund: Der Aufruf war
 * `FileChooserParams.parseResult(resultCode, data)`. Chromiums
 * Implementierung liest nur `intent.getData()`; eine Mehrfachauswahl legt
 * das System in `ClipData` ab und laesst `getData()` null. `parseResult`
 * liefert dann null — und null heisst fuer die Seite „abgebrochen".
 */
class UploadResultTest {

    @Test
    fun `eine Einzelauswahl ueber data wird erkannt`() {
        val s = UploadResult.chosen(hasData = true, dataCount = 1, clipCount = 0)
        assertEquals(1, s.countOrZero)
    }

    @Test
    fun `eine Mehrfachauswahl aus ClipData wird vollstaendig gezaehlt`() {
        // Das ist der Fall, der vorher verloren ging: getData() ist null,
        // die URIs stehen nur in ClipData.
        val s = UploadResult.chosen(hasData = false, dataCount = 0, clipCount = 3)
        assertEquals(UploadResult.Selection.Many(3), s)
        assertEquals(3, s.countOrZero)
    }

    @Test
    fun `ClipData schlaegt data wenn beide gefuellt sind`() {
        // Manche Anbieter fuellen beides. Dann ist ClipData die
        // vollstaendigere Antwort — data enthaelt nur die erste Datei.
        val s = UploadResult.chosen(hasData = true, dataCount = 1, clipCount = 2)
        assertEquals(2, s.countOrZero)
    }

    @Test
    fun `ein Abbruch bleibt ein Abbruch`() {
        // Gegenprobe: Wuerde hier eine Auswahl gemeldet, bekaeme die Seite
        // erfundene Dateien. null ist die richtige Antwort.
        val s = UploadResult.chosen(hasData = false, dataCount = 0, clipCount = 0)
        assertEquals(UploadResult.Selection.None, s)
        assertEquals(0, s.countOrZero)
    }

    @Test
    fun `das alte parseResult-Verhalten waere hier rot`() {
        // Der Nachbau der alten Regel: nur data zaehlt.
        fun alt(hasData: Boolean) = if (hasData) 1 else 0
        val mehrfach = UploadResult.chosen(hasData = false, dataCount = 0, clipCount = 3)

        // Alt: 0 Eintraege, also „abgebrochen". Neu: 3.
        assertEquals("alt muss 0 liefern", 0, alt(hasData = false))
        assertEquals("neu muss 3 liefern", 3, mehrfach.countOrZero)
        assertNotEquals(alt(hasData = false), mehrfach.countOrZero)
    }

    @Test
    fun `die Aufrufstelle benutzt parseResult nicht mehr`() {
        // Waechter gegen den Rueckfall auf die Bequemlichkeitsfunktion:
        // Sie sieht richtig aus, ist aber fuer Mehrfachauswahl falsch.
        val datei = listOf(
            java.io.File("src/main/java/com/threed/app/ui/browser/BrowserScreen.kt"),
            java.io.File("app/src/main/java/com/threed/app/ui/browser/BrowserScreen.kt")
        ).first { it.isFile }
        val text = datei.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") }
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertEquals(
            "FileChooserParams.parseResult darf nicht mehr aufgerufen werden — " +
                "es liest ClipData nicht",
            0,
            Regex("FileChooserParams\\s*\\n?\\s*\\.parseResult").findAll(text).count()
        )
        assertEquals(
            "Die Aufrufstelle muss ClipData auswerten",
            1,
            Regex("clipData\\?\\.itemCount").findAll(text).count()
        )
    }
}
