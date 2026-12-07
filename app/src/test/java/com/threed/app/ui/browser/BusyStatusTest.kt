package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zustandsregeln fuer die Anzeige laufender Vorgaenge.
 *
 * Der Anlass: Die Rueckmeldung beim Entpacken lief ueber eine Snackbar, die
 * nach vier Sekunden verschwindet — der Vorgang dauert bis zu drei Minuten.
 */
class BusyStatusTest {

    private fun state(elapsed: Long) = BusyStatus.State(
        kind = BusyStatus.Kind.UNPACKING,
        label = "Modell wird gespeichert",
        elapsedMs = elapsed
    )

    @Test
    fun `fresh state is not slow`() {
        assertFalse(state(0).isSlow)
    }

    @Test
    fun `short wait is not slow`() {
        assertFalse(state(5_000).isSlow)
    }

    @Test
    fun `just below the threshold is not slow`() {
        assertFalse(state(BusyStatus.DEFAULT_SLOW_AFTER_MS - 1).isSlow)
    }

    @Test
    fun `at the threshold it is slow`() {
        assertTrue(state(BusyStatus.DEFAULT_SLOW_AFTER_MS).isSlow)
    }

    @Test
    fun `well past the threshold is slow`() {
        assertTrue(state(120_000).isSlow)
    }

    @Test
    fun `threshold is long enough to not nag`() {
        // Unter 10 Sekunden waere der Hinweis Unruhe statt Hilfe.
        assertTrue(BusyStatus.DEFAULT_SLOW_AFTER_MS >= 10_000)
    }

    @Test
    fun `unpacking can be cancelled`() {
        // Bis zu drei Minuten warten auf ein Ergebnis, das man vielleicht
        // nicht braucht — hier muss Abbrechen moeglich sein.
        assertTrue(BusyStatus.canCancel(BusyStatus.Kind.UNPACKING))
    }

    @Test
    fun `scene export can be cancelled`() {
        assertTrue(BusyStatus.canCancel(BusyStatus.Kind.SCENE_EXPORT))
    }

    @Test
    fun `saving cannot be cancelled`() {
        // Dauert Sekunden; ein Abbruch hinterliesse eine halbe Datei.
        assertFalse(BusyStatus.canCancel(BusyStatus.Kind.SAVING))
    }

    @Test
    fun `seconds are shown whole`() {
        assertEquals("0 s", secondsOf(0))
        assertEquals("1 s", secondsOf(1_400))
        assertEquals("12 s", secondsOf(12_000))
        assertEquals("59 s", secondsOf(59_999))
    }

    @Test
    fun `elapsed time keeps increasing the display`() {
        // Simuliert den Sekundentakt: gleiche Anzeigeform, anderer Wert.
        val first = secondsOf(3_000)
        val later = secondsOf(63_000)
        assertTrue("Anzeige muss sich aendern: $first vs $later", first != later)
    }

    @Test
    fun `default state carries the slow threshold`() {
        assertEquals(BusyStatus.DEFAULT_SLOW_AFTER_MS, state(0).slowAfterMs)
    }
}
