package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlinx.serialization.json.Json

/**
 * Die Dauer einer Animation.
 *
 * Zwei Befunde in einer Funktion:
 *
 *  1. `accessorDuration` gab `max` zurueck — den **Endzeitpunkt** der
 *     Keyframes, nicht die Dauer. Eine Animation von t=5 s bis t=8 s ist
 *     3 s lang, nicht 8 s.
 *  2. Der Wert wurde ungeprueft uebernommen. `max` ist ein Feld aus der
 *     Datei; stand dort 1e9, zeigte die Detailansicht „277778 Stunden".
 */
class AnimationDurationTest {

    private fun analyze(json: String): AnimationInfo.Result =
        AnimationInfo.analyze(Json.parseToJsonElement(json) as kotlinx.serialization.json.JsonObject)

    /** glTF mit einer Animation: Input-Accessor [0] mit min/max. */
    private fun withBounds(min: String, max: String): String = """
        {
          "asset": {"version": "2.0"},
          "nodes": [{"name": "a"}, {"name": "b"}],
          "accessors": [
            {"componentType": 5126, "count": 3, "type": "SCALAR", "min": [$min], "max": [$max]},
            {"componentType": 5126, "count": 3, "type": "VEC3"}
          ],
          "animations": [{
            "samplers": [{"input": 0, "output": 1}],
            "channels": [{"sampler": 0, "target": {"node": 0, "path": "translation"}}]
          }]
        }
    """.trimIndent()

    @Test
    fun `duration is the span, not the end point`() {
        // 5 s bis 8 s = 3 s
        val result = analyze(withBounds("5.0", "8.0"))
        assertEquals(3.0, result.durationSeconds, 0.0001)
    }

    @Test
    fun `duration starting at zero is the maximum`() {
        val result = analyze(withBounds("0.0", "2.5"))
        assertEquals(2.5, result.durationSeconds, 0.0001)
    }

    @Test
    fun `an absurd value is not a measurement`() {
        // Vorher: 1e9 Sekunden wurden uebernommen und angezeigt.
        val result = analyze(withBounds("0.0", "1e9"))
        assertEquals(0.0, result.durationSeconds, 0.0001)
    }

    @Test
    fun `a negative span is not a measurement`() {
        // max vor min: kein Messwert, sondern ein Datenfehler.
        val result = analyze(withBounds("10.0", "5.0"))
        assertEquals(0.0, result.durationSeconds, 0.0001)
    }

    @Test
    fun `missing bounds leave the duration unknown`() {
        val json = """
            {
              "asset": {"version": "2.0"},
              "nodes": [{"name": "a"}],
              "accessors": [{"componentType": 5126, "count": 3, "type": "SCALAR"}],
              "animations": [{
                "samplers": [{"input": 0, "output": 0}],
                "channels": [{"sampler": 0, "target": {"node": 0, "path": "scale"}}]
              }]
            }
        """.trimIndent()
        val result = analyze(json)
        assertEquals(0.0, result.durationSeconds, 0.0001)
        // Aber der Kanal selbst wird gezaehlt — fehlende Dauer heisst nicht
        // fehlende Animation.
        assertEquals(1, result.channelCount)
    }

    @Test
    fun `a long but plausible animation is kept`() {
        // 45 Minuten: ungewoehnlich, aber moeglich (zeitgesteuerte Szene).
        val result = analyze(withBounds("0.0", "2700"))
        assertEquals(2700.0, result.durationSeconds, 0.0001)
    }
}
