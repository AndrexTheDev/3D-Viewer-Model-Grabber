package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dateiname beim Export.
 *
 * Die beiden Fälle, die vorher kaputt waren:
 * - ein Punkt im Namen galt als Endung → Datei ohne Endung im Download
 * - Kürzen auf 80 Zeichen schnitt die Endung ab → gleiche Folge
 */
class ExportFileNameTest {

    @Test
    fun `adds extension when name has none`() {
        assertEquals("Sportwagen.glb", ExportFileName.build("Sportwagen", "glb"))
        assertEquals("Szene.usdz", ExportFileName.build("Szene", "usdz"))
    }

    @Test
    fun `keeps existing model extension`() {
        assertEquals("sportwagen.glb", ExportFileName.build("sportwagen.glb", "glb"))
        assertEquals("szene.OBJ", ExportFileName.build("szene.OBJ", "obj"))
    }

    @Test
    fun `version number is not an extension`() {
        // Der eigentliche Fehler: '.' im Namen ist keine Endung.
        assertEquals("Modell 2.0.glb", ExportFileName.build("Modell 2.0", "glb"))
        assertEquals("BMW M3 v1.5.glb", ExportFileName.build("BMW M3 v1.5", "glb"))
        assertEquals("szene.v2.glb", ExportFileName.build("szene.v2", "glb"))
    }

    @Test
    fun `unknown extension gets replaced by real one`() {
        // ".html" ist keine Modell-Endung — die echte kommt dazu.
        val name = ExportFileName.build("fehlerseite.html", "glb")
        assertTrue("Endung fehlt: $name", name.endsWith(".glb"))
    }

    @Test
    fun `sibling extension is not a model extension`() {
        // .bin und .mtl sind Begleitdateien. Wurden sie als Modell-Endung
        // gezaehlt, galt "Szene 1.mtl" als fertig benannt.
        val mtl = ExportFileName.build("Szene 1.mtl", "glb")
        assertTrue("Keine echte Endung ergaenzt: $mtl", mtl.endsWith(".mtl.glb"))
        val bin = ExportFileName.build("buffer.bin", "glb")
        assertTrue("Keine echte Endung ergaenzt: $bin", bin.endsWith(".bin.glb"))
    }

    @Test
    fun `blank format falls back to glb`() {
        assertEquals("Modell.glb", ExportFileName.build("Modell", ""))
        assertEquals("Modell.glb", ExportFileName.build("Modell", "   "))
    }

    @Test
    fun `illegal characters are replaced`() {
        val name = ExportFileName.build("a/b\\c:d*e?f\"g<h>i|j", "glb")
        assertFalse("Nicht ersetzt: $name", name.contains('/'))
        assertFalse(name.contains('\\'))
        assertFalse(name.contains(':'))
        assertFalse(name.contains('*'))
        assertFalse(name.contains('?'))
        assertTrue(name.endsWith(".glb"))
    }

    @Test
    fun `control characters are removed`() {
        val name = ExportFileName.build("Mo\u0000dell\u001F", "glb")
        assertEquals("Modell.glb", name)
    }

    @Test
    fun `leading dot does not make a hidden file`() {
        // Unter Android sind führende Punkte versteckte Dateien — der
        // Nutzer findet den Export dann nicht im Download-Ordner.
        val name = ExportFileName.build(".geheim", "glb")
        assertFalse("Versteckte Datei: $name", name.startsWith("."))
        assertTrue(name.endsWith(".glb"))
    }

    @Test
    fun `long name is shortened but keeps extension`() {
        val long = "a".repeat(120)
        val name = ExportFileName.build(long, "glb")
        assertTrue("Zu lang: ${name.length}", name.length <= 80)
        assertTrue("Endung verloren: $name", name.endsWith(".glb"))
    }

    @Test
    fun `long name with existing extension keeps that extension`() {
        val long = "b".repeat(100) + ".obj"
        val name = ExportFileName.build(long, "glb")
        assertTrue("Zu lang: ${name.length}", name.length <= 80)
        assertTrue("Endung verloren: $name", name.endsWith(".obj"))
    }

    @Test
    fun `empty name becomes placeholder`() {
        assertEquals("modell.glb", ExportFileName.build("", "glb"))
        assertEquals("modell.glb", ExportFileName.build("   ", "glb"))
        assertEquals("modell.glb", ExportFileName.build("...", "glb"))
    }

    @Test
    fun `name at the length limit is untouched`() {
        val exact = "c".repeat(76) // + ".glb" = 80
        val name = ExportFileName.build(exact, "glb")
        assertEquals("$exact.glb", name)
    }

    @Test
    fun `format is normalized to lower case`() {
        assertEquals("Modell.fbx", ExportFileName.build("Modell", "FBX"))
    }
}
