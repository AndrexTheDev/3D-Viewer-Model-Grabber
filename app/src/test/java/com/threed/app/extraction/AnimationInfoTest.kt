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
        // Kapitel 145: Der Kanal zaehlt nicht — aber er verschwindet nicht
        // mehr stumm. Bis hierher pruefte dieser Test nur den Zaehler, und
        // genau deshalb blieb der fehlende Hinweis unbemerkt.
        assertTrue(
            "Ein Kanal ins Leere muss gemeldet werden: ${r.warnings}",
            r.warnings.any { it.contains(AnimationInfoKeys.MISSING_TARGET_NODE) }
        )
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

    // ------------------------------------------------------------------
    // Kapitel 145: ein Kanal ins Leere wurde still verworfen
    // ------------------------------------------------------------------

    @Test
    fun `die Anzahl der Kanaele ins Leere reist mit`() {
        // Der Aufbau ist derselbe wie bei EMPTY_CHANNELS: "<n>|<kennung>",
        // damit die Oberflaeche die Grammatik ihrer Sprache selbst bildet.
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "animations": [{
                "channels": [
                  {"target": {"node": 5, "path": "translation"}, "sampler": 0},
                  {"target": {"node": 6, "path": "rotation"},    "sampler": 0},
                  {"target": {"node": 7, "path": "scale"},       "sampler": 0}
                ],
                "samplers": [{}]
              }]
            }
            """
        )
        val eintrag = r.warnings.firstOrNull {
            it.endsWith(AnimationInfoKeys.MISSING_TARGET_NODE)
        }
        assertTrue("Warnung fehlt: ${r.warnings}", eintrag != null)
        assertEquals("3", eintrag!!.substringBefore('|'))
    }

    @Test
    fun `ein Kanal mit gueltigem Ziel erzeugt keine Warnung`() {
        // Die Gegenprobe: Der Fix darf den Normalfall nicht anschwaerzen.
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "animations": [{
                "channels": [{"target": {"node": 0, "path": "translation"}, "sampler": 0}],
                "samplers": [{}]
              }]
            }
            """
        )
        assertEquals(1, r.channelCount)
        assertFalse(
            "Ein gueltiger Kanal darf nicht gemeldet werden: ${r.warnings}",
            r.warnings.any { it.contains(AnimationInfoKeys.MISSING_TARGET_NODE) }
        )
    }

    @Test
    fun `jeder der fuenf Faelle aus der Klassen-Doku hat eine Warnung`() {
        // Die Klassen-Doku listet fuenf Faelle als "formal vorhanden und
        // praktisch unbrauchbar". Vier hatten eine Kennung, der fuenfte
        // nicht. Dieser Test haelt die Liste gegen die Kennungen.
        val faelle = mapOf(
            "leere Animation" to listOf(AnimationInfoKeys.EMPTY_CHANNELS),
            "Kanal ins Leere" to listOf(AnimationInfoKeys.MISSING_TARGET_NODE),
            "Knoten mit matrix" to listOf(AnimationInfoKeys.FIXED_MATRIX),
            "Skin ohne Gelenke" to listOf(AnimationInfoKeys.SKIN_NO_JOINTS),
            "Skin mit fehlendem Gelenk" to listOf(AnimationInfoKeys.SKIN_MISSING_JOINT),
            "Skin ohne Bind-Pose" to listOf(AnimationInfoKeys.SKIN_NO_BIND_POSE)
        )
        assertEquals("sechs Kennungen erwartet", 6, AnimationInfoKeys.let {
            listOf(
                it.EMPTY_CHANNELS, it.MISSING_TARGET_NODE, it.FIXED_MATRIX,
                it.SKIN_NO_JOINTS, it.SKIN_MISSING_JOINT, it.SKIN_NO_BIND_POSE
            ).distinct().size
        })
        for ((fall, kennungen) in faelle) {
            for (k in kennungen) {
                assertTrue("Kennung fuer '$fall' fehlt: $k", k.startsWith("warn:"))
            }
        }
    }

    @Test
    fun `Kanal ins Leere und leere Animation werden getrennt gemeldet`() {
        // Beide koennen in derselben Datei stehen — und beide muessen
        // erscheinen, nicht nur die erste.
        val r = analyze(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{}],
              "animations": [
                {"channels": [], "samplers": []},
                {"channels": [{"target": {"node": 9, "path": "rotation"}, "sampler": 0}],
                 "samplers": [{}]}
              ]
            }
            """
        )
        assertEquals(2, r.animationCount)
        assertTrue(
            "leere Animation fehlt: ${r.warnings}",
            r.warnings.any { it.contains(AnimationInfoKeys.EMPTY_CHANNELS) }
        )
        assertTrue(
            "Kanal ins Leere fehlt: ${r.warnings}",
            r.warnings.any { it.contains(AnimationInfoKeys.MISSING_TARGET_NODE) }
        )
    }

    @Test
    fun `kein stiller Ausstieg mehr im Kanal-Rumpf`() {
        // Der Beleg ohne den neuen Namen: In der Kanal-Schleife darf ein
        // unbrauchbarer Kanal nicht mehr ohne Meldung aussteigen. Geprueft
        // wird der Quelltext, weil der Unterschied zwischen "zaehlt nicht"
        // und "zaehlt nicht und meldet nichts" nur dort sichtbar ist.
        val quelle = java.io.File(
            "src/main/java/com/threed/app/extraction/AnimationInfo.kt"
        )
        assertTrue("Quelle nicht gefunden: ${quelle.absolutePath}", quelle.isFile)
        val text = quelle.readText()

        // Der Zweig, der einen nicht existierenden Zielknoten behandelt.
        //
        // Der Ausschnitt endet am `return@forEach` — nicht nach einer
        // festen Zeichenzahl. Ein fester Abstand war in Kapitel 142 schon
        // einmal falsch: Der Kommentar hier ist laenger als das Fenster,
        // und der Test las nur den Kommentar.
        val start = text.indexOf("nodeIndex >= nodeCount")
        assertTrue("Zielknoten-Pruefung nicht gefunden", start >= 0)
        // Der Block wird ueber die Klammerbilanz geschnitten, nicht ueber
        // eine Textsuche: Der Kommentar im Zweig nennt `return@forEach`
        // selbst, und eine Suche nach diesem Wort endet mitten im Kommentar.
        val klammerAuf = text.indexOf('{', start)
        assertTrue("Blockanfang nicht gefunden", klammerAuf > start)
        var tiefe = 0
        var ende = klammerAuf
        while (ende < text.length) {
            when (text[ende]) {
                '{' -> tiefe++
                '}' -> {
                    tiefe--
                    if (tiefe == 0) break
                }
            }
            ende++
        }
        assertTrue("Block nicht geschlossen", tiefe == 0)
        val zweig = text.substring(klammerAuf, ende)

        // Vorher stand hier nur ein Kommentar. Jetzt muss der Zweig zaehlen,
        // damit die Warnung entstehen kann.
        assertTrue(
            "Der Zweig muss den Kanal zaehlen, steht aber: " +
                zweig.replace("\n", " ").takeLast(160),
            zweig.contains("missingTargetNode++")
        )

        // Und der Zaehler muss auch ausgewertet werden — die Kennung darf
        // nicht nur definiert sein.
        assertTrue(
            "Der Zaehler wird nirgends zu einer Warnung",
            // Ohne `$`: In einem Kotlin-String waere "$missingTargetNode"
            // eine Interpolation auf einen Namen, den es hier nicht gibt.
            // Genau daran ist der erste Anlauf gescheitert.
            text.contains("\$missingTargetNode\$SEP\$WARN_MISSING_TARGET_NODE")
        )
    }
}
