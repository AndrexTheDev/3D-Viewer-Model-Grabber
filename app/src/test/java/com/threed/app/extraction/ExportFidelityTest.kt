package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Treuepruefung nach dem Szene-Export.
 *
 * Der Fall, der das noetig machte: Die Seite hatte Animationen, der
 * three.js-Export schrieb keine (`animations` wurde nicht uebergeben), und
 * die App speicherte die starre Pose ohne Hinweis. Vorher zeigte die
 * Detailansicht dann „0 Animationen" — ein Widerspruch, den niemand
 * erklaeren konnte.
 */
class ExportFidelityTest {

    @Test
    fun `unknown expectation is not a finding`() {
        val outcome = ExportFidelity.check(null, ExportFidelity.Actual(0, 0))
        assertEquals(ExportFidelity.Outcome.NothingToCheck, outcome)
    }

    @Test
    fun `static scene stays static`() {
        val outcome = ExportFidelity.check(ExportFidelity.Expected(), ExportFidelity.Actual(0, 0))
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `animations are kept`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true, hadSkins = true),
            ExportFidelity.Actual(animationCount = 3, skinCount = 1)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `lost animations are reported`() {
        // Der eigentliche Fehler.
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true, hadSkins = true),
            ExportFidelity.Actual(animationCount = 0, skinCount = 1)
        )
        assertTrue(outcome is ExportFidelity.Outcome.Lost)
        // Die Auswertung liefert eine Kennung; der Satz entsteht in der
        // Oberflaeche (BridgeMessages.lostText), in der gewaehlten Sprache.
        assertEquals(
            ExportFidelity.Outcome.Lost.What.ANIMATIONS_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `lost skinning is reported`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true, hadSkins = true),
            ExportFidelity.Actual(animationCount = 2, skinCount = 0)
        )
        assertEquals(
            ExportFidelity.Outcome.Lost.What.RIGGING_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `losing both is reported as one message`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true, hadSkins = true),
            ExportFidelity.Actual(animationCount = 0, skinCount = 0)
        )
        // Beides betroffen, aber nur *eine* Meldung — sonst muesste der
        // Nutzer zwei Zeilen lesen, die dasselbe sagen.
        assertEquals(
            ExportFidelity.Outcome.Lost.What.ANIMATIONS_AND_RIGGING,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `more animations than expected is fine`() {
        // Morph-Kanaele koennen als zusaetzliche Animation dazukommen —
        // das ist kein Verlust.
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true),
            ExportFidelity.Actual(animationCount = 7, skinCount = 0)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `skinned scene without animations is fine`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = false, hadSkins = true),
            ExportFidelity.Actual(animationCount = 0, skinCount = 2)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `three and babylon keep animations`() {
        assertTrue(ExportFidelity.engineKeepsAnimations("threejs"))
        assertTrue(ExportFidelity.engineKeepsAnimations("three"))
        assertTrue(ExportFidelity.engineKeepsAnimations("babylonjs"))
        assertTrue(ExportFidelity.engineKeepsAnimations("Babylon.JS".lowercase()))
    }

    @Test
    fun `unknown engine does not promise animation support`() {
        assertEquals(false, ExportFidelity.engineKeepsAnimations("unbekannt"))
    }
}
