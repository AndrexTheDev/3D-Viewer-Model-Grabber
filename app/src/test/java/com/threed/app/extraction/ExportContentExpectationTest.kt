package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Inhaltsangaben der Seite (`setExportContent`) muessen die Erwartung
 * erreichen, bevor der Export geprueft wird.
 *
 * Der Weg: Die Seite meldet Animation und Rigging beim Start des Exports
 * (`setExportExpectation`) und Material, Texturen und Morph-Targets erst,
 * wenn sie die Szene durchlaufen hat (`setExportContent`). Zwei Meldungen,
 * dieselbe `jobId`.
 *
 * Der Fehler, den das verhindert: Eine Erwartung, die beim ersten Aufruf
 * „nichts zu erwarten" lautet, wird gar nicht angelegt. Wer dann Materialien
 * nachreicht, schreibt ins Leere — und der Verlust bleibt unbemerkt.
 */
class ExportContentExpectationTest {

    private val now = 1_000_000L

    @Test
    fun `materials are added to an existing expectation`() {
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = false, now = now)
        assertTrue(
            store.augment("job1", hadMaterials = true, hadTextures = true, hadMorphTargets = false)
        )
        val expected = store.take("job1")
        assertNotNull(expected)
        assertEquals(true, expected!!.hadMaterials)
        assertEquals(true, expected.hadTextures)
        assertEquals(false, expected.hadMorphTargets)
    }

    @Test
    fun `augment without expectation changes nothing`() {
        // Wichtig: KEINE Erwartung anlegen. Sonst muesste jeder Export ohne
        // Animation durch die Pruefung — und bei einem Modell ohne
        // Animationen waere "0 Materialien" kein Befund.
        val store = ExportExpectations()
        assertFalse(
            store.augment("neu", hadMaterials = true, hadTextures = true, hadMorphTargets = true)
        )
        assertEquals(0, store.size())
        assertNull(store.take("neu"))
    }

    @Test
    fun `augment keeps the expiry`() {
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = true, now = now)
        store.augment("job1", hadMaterials = true, hadTextures = false, hadMorphTargets = false)
        // Innerhalb der Frist: noch da
        assertEquals(0, store.prune(now + 1000))
        // Nach der Frist: weg
        assertEquals(1, store.prune(now + ExportExpectations.TTL_MS + 1))
    }

    @Test
    fun `only content is still nothing to check`() {
        // Eine Szene ganz ohne Animation und Rigging, aber mit Material:
        // Die Pruefung bleibt leer. Das ist Absicht — ob ein Material
        // verloren ging, erkennt die Oberflaeche an der Datei selbst
        // (PreviewDiagnosis), nicht an einer Erwartung mit 0 Animationen.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = false, hadSkins = false, now = now)
        assertEquals(0, store.size())
    }

    @Test
    fun `lost textures are detected end to end`() {
        // Der ganze Weg: Erwartung anlegen, ergaenzen, Export pruefen.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = false, now = now)
        store.augment("job1", hadMaterials = true, hadTextures = true, hadMorphTargets = false)

        val expected = store.take("job1")
        val outcome = ExportFidelity.check(
            expected = expected,
            actual = ExportFidelity.Actual(
                animationCount = 2,
                skinCount = 0,
                materialCount = 3,
                textureCount = 0,
                hasMorphTargets = false
            )
        )
        assertTrue("Texturverlust muss auffallen", outcome is ExportFidelity.Outcome.Lost)
        assertEquals(
            ExportFidelity.Outcome.Lost.What.TEXTURES_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `everything kept is not a finding`() {
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = true, now = now)
        store.augment("job1", hadMaterials = true, hadTextures = true, hadMorphTargets = true)

        val outcome = ExportFidelity.check(
            expected = store.take("job1"),
            actual = ExportFidelity.Actual(
                animationCount = 2,
                skinCount = 1,
                materialCount = 4,
                textureCount = 6,
                hasMorphTargets = true
            )
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `content and scene reports do not overwrite each other`() {
        // Der Befund: augment() und augmentScene() lasen den Eintrag,
        // kopierten ihn und schrieben das ganze Expected-Objekt zurueck.
        // Beide Meldungen kommen als zwei dicht aufeinander folgende
        // Brueckenaufrufe; der zweite schrieb auf dem Stand von vor dem
        // ersten und loeschte dessen Felder — die Treuepruefung hatte fuer
        // Material, Texturen und Morphs dann nichts mehr zu vergleichen.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = false, now = now)
        store.augment("job1", hadMaterials = true, hadTextures = true, hadMorphTargets = false)
        store.augmentScene("job1", hadLights = true, hadCameras = true, hadMetadata = false)

        val expected = store.take("job1")
        assertNotNull(expected)
        // Beide Meldungen muessen vollstaendig ankommen.
        // (Vergleich ueber == , weil die Felder absichtlich Boolean? sind:
        // null heisst "die Seite hat es nicht gemeldet".)
        assertTrue("Materialangabe verloren", expected!!.hadMaterials == true)
        assertTrue("Texturangabe verloren", expected.hadTextures == true)
        assertTrue("Morph-Angabe verloren", expected.hadMorphTargets == false)
        assertTrue("Lichtangabe verloren", expected.hadLights == true)
        assertTrue("Kameraangabe verloren", expected.hadCameras == true)
        assertTrue("Metadaten-Angabe verloren", expected.hadMetadata == false)
        assertTrue(expected.hadAnimations)
    }

    @Test
    fun `pruning does not drop a fresh expectation`() {
        val store = ExportExpectations()
        store.register("alt", hadAnimations = true, hadSkins = false, now = now)
        store.register("neu", hadAnimations = true, hadSkins = false, now = now)
        // "neu" wird spaeter erneuert - der Ablaufzeitpunkt wandert mit.
        store.register("neu", hadAnimations = false, hadSkins = true, now = now + ExportExpectations.TTL_MS)
        val removed = store.prune(now + ExportExpectations.TTL_MS + 1)
        assertEquals(1, removed)
        assertNull(store.take("alt"))
        assertNotNull(store.take("neu"))
    }

    @Test
    fun `the expectation is consumed once`() {
        // Ein Export wird einmal geprueft. Bliebe die Erwartung stehen,
        // wuerde ein zweiter Export gegen die alte Szene geprueft.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = false, now = now)
        assertNotNull(store.take("job1"))
        assertNull(store.take("job1"))
    }
}
