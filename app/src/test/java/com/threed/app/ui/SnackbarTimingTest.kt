package com.threed.app.ui

import androidx.compose.material3.SnackbarDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Dauer einer Meldung muss zu ihrer Laenge passen.
 *
 * Der Befund (Kapitel 107): Compose zeigt Snackbars standardmaessig `Short` —
 * vier Sekunden. Seit Kapitel 106 steht in der Hinweis-Snackbar die
 * zusammengefasste Runde des `no-geometry`-Wegs. Gemessen an den vier Texten:
 *
 *   NO_SURFACES_FOUND          209 Zeichen
 *   SKIPPED_PRIMITIVES         239
 *   REPEATED_DRAWS             287
 *   SKIPPED_MESHES             202
 *   ------------------------------------
 *   zusammen                   937 Zeichen
 *
 * Bei 15 Zeichen je Sekunde braucht allein die erste Meldung vierzehn
 * Sekunden. Vier Sekunden zeigen davon die ersten 60 Zeichen — also den halben
 * ersten Satz. Kapitel 106 hat die Meldung gerettet und sie dabei unlesbar
 * gemacht.
 */
class SnackbarTimingTest {

    @Test
    fun `kurze Meldungen bleiben bei Short`() {
        // Gegenprobe: Der Normalfall (ein gespeichertes Modell, "keine Szene")
        // darf nicht laenger stehen als noetig.
        assertEquals(SnackbarDuration.Short, SnackbarTiming.durationFor(10))
        assertEquals(SnackbarDuration.Short, SnackbarTiming.durationFor(60))
    }

    @Test
    fun `mittlere Meldungen bekommen Long`() {
        assertEquals(SnackbarDuration.Long, SnackbarTiming.durationFor(61))
        assertEquals(SnackbarDuration.Long, SnackbarTiming.durationFor(150))
    }

    @Test
    fun `die zusammengefasste Runde bleibt stehen`() {
        // 937 Zeichen — der gemessene Fall. Alles unter Indefinite waere eine
        // Meldung, die verschwindet, bevor sie gelesen ist.
        assertEquals(
            SnackbarDuration.Indefinite,
            SnackbarTiming.durationFor(937)
        )
    }

    @Test
    fun `die Stufen decken die Lesezeit`() {
        // Die eigentliche Probe: Reicht die Dauer der Stufe fuer den Text?
        // Short = 4 s, Long = 10 s. Bei 15 Zeichen/s passen in
        //   Short:  60 Zeichen
        //   Long:  150 Zeichen
        assertEquals(4, SnackbarTiming.secondsNeeded(60))
        assertEquals(10, SnackbarTiming.secondsNeeded(150))
        // Und die Grenzen sind genau die, an denen die Stufe wechselt.
        assertEquals(SnackbarDuration.Short, SnackbarTiming.durationFor(60))
        assertEquals(SnackbarDuration.Long, SnackbarTiming.durationFor(61))
        // 937 Zeichen brauchen 63 Sekunden — mehr als jede feste Dauer.
        assertTrue(
            "die gemessene Runde passt in keine feste Dauer",
            SnackbarTiming.secondsNeeded(937) > 60
        )
    }

    @Test
    fun `leere Meldung stuerzt nicht ab`() {
        assertEquals(SnackbarDuration.Short, SnackbarTiming.durationFor(0))
        assertEquals(0, SnackbarTiming.secondsNeeded(0))
    }
}
