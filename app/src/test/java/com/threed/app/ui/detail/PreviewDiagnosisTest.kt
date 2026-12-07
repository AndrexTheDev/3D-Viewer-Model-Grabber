package com.threed.app.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Der Grund, warum eine Vorschau scheitert.
 *
 * Vorher gab es genau einen Satz fuer alle Faelle. Damit konnte der Nutzer
 * nicht unterscheiden, ob das Format nicht unterstuetzt wird (dann hilft
 * Exportieren) oder die Datei defekt ist (dann hilft nichts).
 */
class PreviewDiagnosisTest {

    private fun cause(format: String, size: Long = 100, glb: Boolean = false) =
        PreviewDiagnosis.of(format, size, glb).cause

    @Test
    fun `obj is not previewable`() {
        assertEquals(
            PreviewDiagnosis.Cause.UNSUPPORTED_FORMAT,
            cause("obj")
        )
    }

    @Test
    fun `fbx and usdz are not previewable`() {
        assertEquals(PreviewDiagnosis.Cause.UNSUPPORTED_FORMAT, cause("fbx"))
        assertEquals(PreviewDiagnosis.Cause.UNSUPPORTED_FORMAT, cause("usdz"))
    }

    @Test
    fun `gltf with external references is named as such`() {
        // Der Fall aus der Extraktion: JSON gespeichert, Geschwisterdateien
        // fehlen. Die Bytes sind kein GLB.
        assertEquals(
            PreviewDiagnosis.Cause.EXTERNAL_REFERENCES,
            cause("gltf", glb = false)
        )
    }

    @Test
    fun `gltf that is really a glb is not blamed on references`() {
        assertEquals(PreviewDiagnosis.Cause.UNKNOWN, cause("gltf", glb = true))
    }

    @Test
    fun `glb is unknown rather than unsupported`() {
        // GLB kann die Vorschau. Wenn es trotzdem scheitert, ist die Datei
        // defekt — das ist eine andere Aussage.
        assertEquals(PreviewDiagnosis.Cause.UNKNOWN, cause("glb"))
    }

    @Test
    fun `empty file wins over format`() {
        assertEquals(PreviewDiagnosis.Cause.EMPTY_FILE, cause("glb", size = 0))
        assertEquals(PreviewDiagnosis.Cause.EMPTY_FILE, cause("obj", size = 0))
    }

    @Test
    fun `format is reported lowercase for the message`() {
        assertEquals("obj", PreviewDiagnosis.of("OBJ", 10, false).format)
        assertEquals("unbekannt", PreviewDiagnosis.of("", 10, false).format)
    }

    @Test
    fun `previewable set matches what filament can load`() {
        assertEquals(setOf("glb", "gltf"), PreviewDiagnosis.PREVIEWABLE)
    }
}
