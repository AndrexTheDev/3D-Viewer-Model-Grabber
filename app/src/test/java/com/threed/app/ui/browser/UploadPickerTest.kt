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
class UploadPickerTest {

    @Test
    fun `eine einzelne Datei bekommt den einfachen Dialog`() {
        val plan = UploadPicker.plan(UploadPicker.Request(allowMultiple = false, allowDirectory = false))
        assertEquals(UploadPicker.Plan.OpenSingle, plan)
    }

    @Test
    fun `mehrere Dateien bekommen den Mehrfach-Dialog`() {
        // Der häufige Fall bei 3D: eine `.gltf` **und** ihre Texturen. Mit
        // einem Einzel-Dialog wählt der Nutzer eine Datei, und die Seite
        // meldet einen fehlenden Buffer.
        val plan = UploadPicker.plan(UploadPicker.Request(allowMultiple = true, allowDirectory = false))
        assertEquals(UploadPicker.Plan.OpenMultiple, plan)
    }

    @Test
    fun `ein Verzeichniswunsch wird abgesagt statt falsch beantwortet`() {
        // Android kann ein Verzeichnis liefern (ACTION_OPEN_DOCUMENT_TREE),
        // aber `FileChooserParams.parseResult` erwartet Datei-URIs. Ein
        // Verzeichnis als Datei zurückzugeben wäre ein Fehler, der erst auf
        // der Seite auffällt.
        val plan = UploadPicker.plan(UploadPicker.Request(allowMultiple = false, allowDirectory = true))
        assertEquals(UploadPicker.Plan.RejectDirectory, plan)
    }

    @Test
    fun `Verzeichnis schlaegt Mehrfach`() {
        // Beide gesetzt: Der Verzeichniswunsch ist der strengere Fall. Wer
        // hier einen Mehrfach-Dialog zeigt, gibt der Seite Dateien, wo sie ein
        // Verzeichnis erwartet.
        val plan = UploadPicker.plan(UploadPicker.Request(allowMultiple = true, allowDirectory = true))
        assertEquals(UploadPicker.Plan.RejectDirectory, plan)
    }

    @Test
    fun `Einzel und Mehrfach sind nicht derselbe Dialog`() {
        // Gegenprobe: Wären beide Pläne gleich, wäre die Unterscheidung
        // wirkungslos — und der Test oben über den Mehrfach-Fall wertlos.
        assertNotEquals(
            UploadPicker.plan(UploadPicker.Request(false, false)),
            UploadPicker.plan(UploadPicker.Request(true, false))
        )
    }
}
