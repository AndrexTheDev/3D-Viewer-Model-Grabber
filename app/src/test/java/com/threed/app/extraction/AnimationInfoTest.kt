package com.threed.app.extraction

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Auswertung der Animationsdaten.
 *
 * Der Punkt: `animations.length` sagt, dass Daten da sind — nicht, ob sie
 * etwas tun. Nach glTF 2.0 sind Animationen ohne Kanäle, mit toten Zielen
 * oder auf Knoten mit fester Matrix formal vorhanden und praktisch wirkungslos.
 */
class AnimationInfoTest {

    private fun analyze(json: String) =
        AnimationInfo.analyze(Json.parseToJsonElement(json).jsonObject)

    @Test
    fun `empty gltf has no animation`() {
        val r = analyze("""{"asset":{"version":"2.0"}}""")
        assertTrue(r.isEmpty)
        assertEquals(0, r.animationCount)
        assertFalse(r.hasUsableAnimation)
    }

    @Test
    fun `simple node animation is usable`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{"name": "Tuer"}],
              "accessors": [{"count": 2, "max": [2.5], "type": "SCALAR"}],
              "animations": [{
                "channels": [{"target": {"node": 0, "path": "rotation"}, "sampler": 0}],
                "samplers": [{"input": 0, "output": 0, "interpolation": "LINEAR"}]
              }]
            }
            """
        )
        assertEquals(1, r.animationCount)
        assertEquals(1, r.channelCount)
        assertTrue(r.hasUsableAnimation)
        assertEquals(setOf("rotation"), r.paths)
        assertEquals(2.5, r.durationSeconds, 0.001)
    }

    @Test
    fun `animation without channels is not usable`() {
        // Formal vorhanden, praktisch wirkungslos.
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "animations": [{"channels": [], "samplers": []}]
            }
            """
        )
        assertEquals(1, r.animationCount)
        assertEquals(0, r.channelCount)
        assertFalse("Leere Animation darf nicht als lauffähig gelten", r.hasUsableAnimation)
        assertTrue(r.warnings.any { it.contains(AnimationInfoKeys.EMPTY_CHANNELS) })
    }

    @Test
    fun `channel to missing node does not count`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "animations": [{
                "channels": [{"target": {"node": 99, "path": "translation"}, "sampler": 0}],
                "samplers": [{}]
              }]
            }
            """
        )
        assertEquals(0, r.channelCount)
        assertFalse(r.hasUsableAnimation)
    }

    @Test
    fun `channel with invalid path does not count`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "animations": [{
                "channels": [{"target": {"node": 0, "path": "position"}, "sampler": 0}],
                "samplers": [{}]
              }]
            }
            """
        )
        assertEquals(0, r.channelCount)
    }

    @Test
    fun `animated node with matrix is reported`() {
        // glTF 2.0 verbietet es ausdrücklich: animierte Knoten dürfen nur
        // TRS haben. Solche Dateien animieren oft gar nicht.
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{"matrix": [1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1]}],
              "accessors": [{"count": 2, "max": [1.0]}],
              "animations": [{
                "channels": [{"target": {"node": 0, "path": "translation"}, "sampler": 0}],
                "samplers": [{"input": 0}]
              }]
            }
            """
        )
        assertTrue(
            "Matrix auf animiertem Knoten nicht gemeldet: ${r.warnings}",
            r.warnings.any { it.contains(AnimationInfoKeys.FIXED_MATRIX) }
        )
    }

    @Test
    fun `weights path is recognised`() {
        // Morph-Animation: der Pfad heißt "weights", nicht "morph".
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "accessors": [{"count": 3, "max": [4.0]}],
              "animations": [{
                "channels": [{"target": {"node": 0, "path": "weights"}, "sampler": 0}],
                "samplers": [{"input": 0}]
              }]
            }
            """
        )
        assertEquals(setOf("weights"), r.paths)
        assertTrue(r.hasUsableAnimation)
    }

    @Test
    fun `skin without joints is reported`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "skins": [{"joints": []}]
            }
            """
        )
        assertEquals(1, r.skinCount)
        assertTrue(r.warnings.any { it.contains(AnimationInfoKeys.SKIN_NO_JOINTS) })
    }

    @Test
    fun `skin with joint index out of range is reported`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "skins": [{"joints": [0, 7], "inverseBindMatrices": 0}]
            }
            """
        )
        assertTrue(
            "Ungültiges Gelenk nicht gemeldet: ${r.warnings}",
            r.warnings.any { it.contains(AnimationInfoKeys.SKIN_MISSING_JOINT) }
        )
    }

    @Test
    fun `skin without inverse bind matrices is mentioned`() {
        // Erlaubt (dann Identitätsmatrizen), aber typisch für Exporte, die
        // die Bind-Pose nicht geschrieben haben.
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}, {}],
              "skins": [{"joints": [0, 1]}]
            }
            """
        )
        assertTrue(r.warnings.any { it.contains(AnimationInfoKeys.SKIN_NO_BIND_POSE) })
    }

    @Test
    fun `skin with inverse bind matrices has no warning`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}, {}],
              "skins": [{"joints": [0, 1], "inverseBindMatrices": 3}]
            }
            """
        )
        assertEquals(2, r.jointCount)
        assertFalse("Falsche Warnung: ${r.warnings}", r.warnings.any { it.contains(AnimationInfoKeys.SKIN_NO_BIND_POSE) })
    }

    @Test
    fun `morph targets are counted per primitive`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "meshes": [{
                "primitives": [
                  {"targets": [{"POSITION": 1}, {"POSITION": 2}]},
                  {"targets": [{"POSITION": 3}]}
                ]
              }]
            }
            """
        )
        assertTrue(r.hasMorphTargets)
        assertEquals(3, r.morphTargetCount)
    }

    @Test
    fun `multiple animations accumulate channels`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}, {}],
              "accessors": [{"count": 2, "max": [1.0]}, {"count": 2, "max": [8.0]}],
              "animations": [
                {
                  "channels": [{"target": {"node": 0, "path": "rotation"}, "sampler": 0}],
                  "samplers": [{"input": 0}]
                },
                {
                  "channels": [
                    {"target": {"node": 1, "path": "translation"}, "sampler": 0},
                    {"target": {"node": 1, "path": "scale"}, "sampler": 1}
                  ],
                  "samplers": [{"input": 0}, {"input": 1}]
                }
              ]
            }
            """
        )
        assertEquals(2, r.animationCount)
        assertEquals(3, r.channelCount)
        assertEquals(setOf("rotation", "translation", "scale"), r.paths)
        // Die längste Dauer zählt.
        assertEquals(8.0, r.durationSeconds, 0.001)
    }

    @Test
    fun `warnings are not repeated`() {
        // 50 Gelenke, alle ungültig → ein Satz, nicht fünfzig.
        val joints = (100..149).joinToString(",")
        val r = analyze(
            """
            {"asset":{"version":"2.0"},"nodes":[{}],"skins":[{"joints":[$joints]}]}
            """
        )
        val warnings = r.warnings
        assertEquals("Warnungen doppelt: $warnings", warnings.distinct().size, warnings.size)
    }

    @Test
    fun `duration without max is zero`() {
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "accessors": [{"count": 4}],
              "animations": [{
                "channels": [{"target": {"node": 0, "path": "rotation"}, "sampler": 0}],
                "samplers": [{"input": 0}]
              }]
            }
            """
        )
        assertEquals(0.0, r.durationSeconds, 0.0001)
        // Trotzdem lauffähig — die Dauer fehlt, die Animation nicht.
        assertTrue(r.hasUsableAnimation)
    }

    @Test
    fun `broken json structure does not throw`() {
        val r = analyze("""{"asset":{"version":"2.0"},"animations":"kaputt","nodes":{}}""")
        assertEquals(0, r.animationCount)
        assertTrue(r.isEmpty)
    }
}
