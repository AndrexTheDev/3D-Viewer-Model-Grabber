package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lichter und Kameras in der Treuepruefung.
 *
 * Der Befund: Der three.js-Exporter schreibt `KHR_lights_punctual` und
 * `cameras` — die Bestandsaufnahme der Seite erfasste aber nur Animationen,
 * Skins, Materialien, Texturen und Morphs. Ein Licht, das im Export fehlte,
 * blieb damit unbemerkt: Das Modell kam ohne Beleuchtung an, und niemand
 * sagte es. Derselbe Fall bei festen Kamerapositionen, die in manchen
 * Viewern Teil des Inhalts sind.
 */
class ExportSceneContentTest {

    @Test
    fun `lost lights are reported`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadLights = true),
            ExportFidelity.Actual(hasLights = false)
        )
        assertTrue(outcome is ExportFidelity.Outcome.Lost)
        assertEquals(
            ExportFidelity.Outcome.Lost.What.LIGHTS_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `kept lights are not a finding`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadLights = true),
            ExportFidelity.Actual(hasLights = true)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `lost cameras are reported`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadCameras = true),
            ExportFidelity.Actual(hasCameras = false)
        )
        assertEquals(
            ExportFidelity.Outcome.Lost.What.CAMERAS_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    /**
     * Gegenprobe zur Gegenrichtung: `null` heisst "die Seite wusste es
     * nicht". Daraus darf kein Verlust werden — sonst meldete jede Seite
     * ohne Selbstauskunft ein fehlendes Licht.
     */
    @Test
    fun `unknown is not a loss`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(),
            ExportFidelity.Actual(hasLights = false, hasCameras = false)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `animations take precedence over lights`() {
        // Beide fehlen: Die Meldung nennt den schwereren Verlust zuerst.
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true, hadLights = true),
            ExportFidelity.Actual(animationCount = 0, hasLights = false)
        )
        assertEquals(
            ExportFidelity.Outcome.Lost.What.ANIMATIONS_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `scene content is appended to an existing expectation`() {
        val store = ExportExpectations()
        val now = 1_000_000L
        store.register("job1", hadAnimations = true, hadSkins = false, now = now)
        assertEquals(1, store.size())
        assertTrue(store.augmentScene("job1", hadLights = true, hadCameras = true, hadMetadata = false))
        val expected = store.take("job1")
        assertEquals(true, expected?.hadLights)
        assertEquals(true, expected?.hadCameras)
        assertEquals(false, expected?.hadMetadata)
        // Die frueheren Angaben bleiben erhalten.
        assertEquals(true, expected?.hadAnimations)
    }

    @Test
    fun `scene content does not create an expectation`() {
        // Ohne vorhandene Erwartung darf keine entstehen: Sie waere leer
        // und schluege bei jedem Export ohne Animationen an.
        val store = ExportExpectations()
        assertFalse(store.augmentScene("unbekannt", hadLights = true, hadCameras = true, hadMetadata = true))
        assertEquals(0, store.size())
        assertNull(store.take("unbekannt"))
    }
}
