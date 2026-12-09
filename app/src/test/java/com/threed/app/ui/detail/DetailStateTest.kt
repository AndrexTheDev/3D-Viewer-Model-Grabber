package com.threed.app.ui.detail

import com.threed.app.data.db.ExtractedModelEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests fuer die Einordnung des Detail-Zustands.
 *
 * Der Fehler, den diese Tests festhalten: `null` bedeutete gleichzeitig
 * "laedt noch" und "gibt es nicht". Bei einem geloeschten Eintrag stand
 * deshalb fuer immer "Modell wird geladen ...".
 */
class DetailStateTest {

    private fun model(id: Long = 1L) = ExtractedModelEntity(
        id = id,
        name = "Wuerfel",
        sourceUrl = "https://example.org/cube.glb",
        sourcePage = "https://example.org",
        format = "glb",
        extractionSource = "network",
        sizeBytes = 1234,
        filePath = "/data/models/cube.glb"
    )

    @Test
    fun `ein vorhandener Eintrag ist geladen`() {
        val state = DetailState.of(model(7L))
        assertTrue(state is DetailState.Loaded)
        assertEquals(7L, (state as DetailState.Loaded).model.id)
    }

    @Test
    fun `kein Eintrag ist Missing, nicht Loading`() {
        // Der Kern: Eine abgeschlossene Abfrage ohne Ergebnis ist ein
        // Ergebnis. Sie darf nicht wie ein laufender Ladevorgang aussehen.
        assertEquals(DetailState.Missing, DetailState.of(null))
        assertNotEquals(DetailState.Loading as DetailState, DetailState.of(null))
    }

    @Test
    fun `Loading ist ein eigener Fall, nicht Missing`() {
        // Nur waehrend die Abfrage laeuft, wird Loading gezeigt.
        assertNotEquals(DetailState.Loading as DetailState, DetailState.Missing as DetailState)
    }

    @Test
    fun `Missing traegt kein Modell`() {
        // Gegenprobe fuer die Anzeige: Der Bildschirm darf im Missing-Fall
        // nicht versehentlich ein altes Modell weiterzeigen.
        val state: DetailState = DetailState.Missing
        assertTrue(state !is DetailState.Loaded)
    }
}
