package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Kapitel 120: Datei-Uploads der Seite.
 *
 * Ohne `onShowFileChooser` verwirft die WebView jede Dateianfrage — die Doku
 * sagt es wörtlich: „The default behavior is that WebView will cancel all file
 * requests." Der Nutzer tippt auf „Modell hochladen", und es passiert nichts.
 *
 * Geprüft wird die Entscheidung: Welcher Dialog, und was passiert bei einem
 * Verzeichniswunsch.
 */
class FileChooserTest {

    @Test
    fun `eine einzelne Datei bekommt den einfachen Dialog`() {
        val plan = FileChooser.plan(FileChooser.Request(allowMultiple = false, allowDirectory = false))
        assertEquals(FileChooser.Plan.OpenSingle, plan)
    }

    @Test
    fun `mehrere Dateien bekommen den Mehrfach-Dialog`() {
        // Der häufige Fall bei 3D: eine `.gltf` **und** ihre Texturen. Mit
        // einem Einzel-Dialog wählt der Nutzer eine Datei, und die Seite
        // meldet einen fehlenden Buffer.
        val plan = FileChooser.plan(FileChooser.Request(allowMultiple = true, allowDirectory = false))
        assertEquals(FileChooser.Plan.OpenMultiple, plan)
    }

    @Test
    fun `ein Verzeichniswunsch wird abgesagt statt falsch beantwortet`() {
        // Android kann ein Verzeichnis liefern (ACTION_OPEN_DOCUMENT_TREE),
        // aber `FileChooserParams.parseResult` erwartet Datei-URIs. Ein
        // Verzeichnis als Datei zurückzugeben wäre ein Fehler, der erst auf
        // der Seite auffällt.
        val plan = FileChooser.plan(FileChooser.Request(allowMultiple = false, allowDirectory = true))
        assertEquals(FileChooser.Plan.RejectDirectory, plan)
    }

    @Test
    fun `Verzeichnis schlaegt Mehrfach`() {
        // Beide gesetzt: Der Verzeichniswunsch ist der strengere Fall. Wer
        // hier einen Mehrfach-Dialog zeigt, gibt der Seite Dateien, wo sie ein
        // Verzeichnis erwartet.
        val plan = FileChooser.plan(FileChooser.Request(allowMultiple = true, allowDirectory = true))
        assertEquals(FileChooser.Plan.RejectDirectory, plan)
    }

    @Test
    fun `Einzel und Mehrfach sind nicht derselbe Dialog`() {
        // Gegenprobe: Wären beide Pläne gleich, wäre die Unterscheidung
        // wirkungslos — und der Test oben über den Mehrfach-Fall wertlos.
        assertNotEquals(
            FileChooser.plan(FileChooser.Request(false, false)),
            FileChooser.plan(FileChooser.Request(true, false))
        )
    }
}
