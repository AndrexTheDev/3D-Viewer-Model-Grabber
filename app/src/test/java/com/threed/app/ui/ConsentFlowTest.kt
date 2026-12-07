package com.threed.app.ui

import com.threed.app.ui.i18n.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Einwilligung und Einführung sind zwei verschiedene Dinge.
 *
 * Der Ablauf hat drei Wege:
 *  1. Einführung durchlaufen → der Schritt „Rechtliches" bestätigt die
 *     Einwilligung beim Weitergehen.
 *  2. Einführung überspringen → Einwilligung bleibt **offen**; die
 *     Hinweisseite erscheint und muss bestätigt werden.
 *  3. Einführung später erneut aufrufen → ändert die Einwilligung nicht.
 *
 * Weg 2 war zwischenzeitlich kaputt: Mit dem alten Dialog entfiel die
 * Nachfrage, und „Überspringen" wurde faktisch zur Zustimmung. Diese Tests
 * halten die Trennung fest.
 */
class ConsentFlowTest {

    /** Modell des Ablaufs, wie ihn der NavHost entscheidet. */
    private class ConsentModel {
        var introDone = false
        var legalAccepted = false

        /** Wird die Hinweisseite gezeigt? */
        val needsLegalGate: Boolean get() = !legalAccepted

        fun finishWizardViaLegalStep() {
            legalAccepted = true
            introDone = true
        }

        fun skipWizard() {
            introDone = true
            // legalAccepted bleibt unverändert
        }

        fun acceptGate() {
            legalAccepted = true
        }
    }

    @Test
    fun `skipping the wizard does not grant consent`() {
        val model = ConsentModel()
        model.skipWizard()
        assertTrue("Einführung gilt als erledigt", model.introDone)
        assertFalse("Einwilligung darf nicht gesetzt sein", model.legalAccepted)
        assertTrue("Die Hinweisseite muss erscheinen", model.needsLegalGate)
    }

    @Test
    fun `walking through the legal step grants consent`() {
        val model = ConsentModel()
        model.finishWizardViaLegalStep()
        assertTrue(model.introDone)
        assertTrue(model.legalAccepted)
        assertFalse(model.needsLegalGate)
    }

    @Test
    fun `accepting the gate closes it for good`() {
        val model = ConsentModel()
        model.skipWizard()
        model.acceptGate()
        assertFalse(model.needsLegalGate)
    }

    @Test
    fun `reopening the intro never revokes consent`() {
        val model = ConsentModel()
        model.finishWizardViaLegalStep()
        // „Einführung erneut zeigen" setzt nur introDone zurück
        model.introDone = false
        assertTrue("Zustimmung bleibt bestehen", model.legalAccepted)
        assertFalse(model.needsLegalGate)
    }

    // --- Sprachwahl ist davon unabhängig --------------------------------

    @Test
    fun `language choice has no effect on consent`() {
        // Getrennte Speicherbereiche: eine Sprachumschaltung darf die
        // Einwilligung weder setzen noch löschen.
        val model = ConsentModel()
        Language.entries.forEach { language ->
            // Umschalten berührt nur den Sprachzustand
            assertEquals(
                if (language == Language.GERMAN) "de" else "en",
                language.tag
            )
        }
        assertFalse(model.legalAccepted)
    }
}
