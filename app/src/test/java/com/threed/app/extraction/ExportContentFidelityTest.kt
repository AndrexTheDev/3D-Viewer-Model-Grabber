package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Treuepruefung verglich nur Animationen und Rigging.
 *
 * Der Befund: Ein Export, der Materialien oder Texturen verliert, galt als
 * „alles erhalten". Das passiert real — der Three.js-Exporter kennt keine
 * eigenen Shader (`ShaderMaterial`), und manche Materialeigenschaften
 * lassen sich nicht nach glTF uebersetzen. Folge: Das Modell kam grau und
 * farblos in der Bibliothek an, ohne einen Hinweis, dass etwas fehlt.
 *
 * Dazu kam ein zweiter Fall: Morph-Targets (Blendshapes). Ein Gesicht mit
 * 52 Blendshapes ohne diese Daten ist ein starrer Kopf; die Detailansicht
 * meldete vorher „keine Blendshapes", obwohl die Seite sie hatte.
 */
class ExportContentFidelityTest {

    @Test
    fun `lost materials are reported`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadMaterials = true),
            ExportFidelity.Actual(materialCount = 0)
        )
        assertTrue(outcome is ExportFidelity.Outcome.Lost)
        assertEquals(
            ExportFidelity.Outcome.Lost.What.MATERIALS_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `kept materials are not a finding`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadMaterials = true),
            ExportFidelity.Actual(materialCount = 3)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `lost textures are reported`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadTextures = true),
            ExportFidelity.Actual(materialCount = 1, textureCount = 0)
        )
        assertEquals(
            ExportFidelity.Outcome.Lost.What.TEXTURES_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `lost morph targets are reported`() {
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadMorphTargets = true),
            ExportFidelity.Actual(materialCount = 1, hasMorphTargets = false)
        )
        assertEquals(
            ExportFidelity.Outcome.Lost.What.MORPHS_ONLY,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `unknown content is not treated as lost`() {
        // Wichtig: `null` heisst "die Seite hat es nicht gemeldet", nicht
        // "war nicht da". Wer hier einen Verlust meldet, warnt bei jedem
        // Export ohne Selbstauskunft — und dann glaubt niemand mehr daran.
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadMaterials = null, hadTextures = null),
            ExportFidelity.Actual(materialCount = 0, textureCount = 0)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `animations and materials together are one message`() {
        // Zwei getrennte Meldungen fuer denselben Export waeren fuer den
        // Nutzer zwei Fehler statt einem.
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true, hadMaterials = true),
            ExportFidelity.Actual(animationCount = 0, materialCount = 0)
        )
        assertEquals(
            ExportFidelity.Outcome.Lost.What.ANIMATIONS_AND_MATERIALS,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `animation loss still wins over material loss`() {
        // Animation + Rigging ist der groessere Verlust (starre Pose statt
        // bewegtes Modell) und behaelt die eigene Meldung.
        val outcome = ExportFidelity.check(
            ExportFidelity.Expected(hadAnimations = true, hadSkins = true, hadMaterials = true),
            ExportFidelity.Actual(animationCount = 0, skinCount = 0, materialCount = 0)
        )
        assertEquals(
            ExportFidelity.Outcome.Lost.What.ANIMATIONS_AND_RIGGING,
            (outcome as ExportFidelity.Outcome.Lost).what
        )
    }

    @Test
    fun `every lost case has a text in both languages`() {
        // Die Kennung reist als String zur Oberflaeche. Fehlt ein Fall in
        // `lostText`, zeigt die App die rohe Kennung ("TEXTURES_ONLY") —
        // genau der Fehler, den die Sprachpruefung verhindern soll.
        val de = com.threed.app.ui.i18n.StringsDe
        val en = com.threed.app.ui.i18n.StringsEn
        ExportFidelity.Outcome.Lost.What.entries.forEach { what ->
            val textDe = com.threed.app.ui.i18n.BridgeMessages.lostText(what.name, de)
            val textEn = com.threed.app.ui.i18n.BridgeMessages.lostText(what.name, en)
            assertTrue("DE-Text fehlt fuer ${what.name}: $textDe", textDe != what.name)
            assertTrue("EN-Text fehlt fuer ${what.name}: $textEn", textEn != what.name)
            assertTrue("DE und EN sind gleich fuer ${what.name}", textDe != textEn)
        }
    }

    // ------------------------------------------------------------------
    // Kapitel 146: ein Verlust wurde gemeldet, die anderen verworfen
    // ------------------------------------------------------------------

    @Test
    fun `mehrere Verluste werden alle gemeldet, nicht nur der erste`() {
        // Der Befund: check() waehlte per when-Kette EINEN Fall. Eine Seite
        // mit Materialien, Texturen, Lichtern, Kameras und Metadaten, deren
        // Export nichts davon schreibt, meldete "MATERIALS_ONLY" — vier
        // Verluste blieben unerwaehnt. Und ein Nachtrag kam nicht:
        // ExportExpectations.take() entfernt den Eintrag beim ersten Zugriff.
        val outcome = ExportFidelity.check(
            expected = ExportFidelity.Expected(
                hadMaterials = true,
                hadTextures = true,
                hadLights = true,
                hadCameras = true,
                hadMetadata = true
            ),
            actual = ExportFidelity.Actual()
        )
        assertTrue("Verlust erwartet", outcome is ExportFidelity.Outcome.Lost)
        val lost = outcome as ExportFidelity.Outcome.Lost

        assertEquals("erster Fall unveraendert", ExportFidelity.Outcome.Lost.What.MATERIALS_ONLY, lost.what)
        assertEquals(
            listOf(
                ExportFidelity.Outcome.Lost.What.MATERIALS_ONLY,
                ExportFidelity.Outcome.Lost.What.TEXTURES_ONLY,
                ExportFidelity.Outcome.Lost.What.LIGHTS_ONLY,
                ExportFidelity.Outcome.Lost.What.CAMERAS_ONLY,
                ExportFidelity.Outcome.Lost.What.METADATA_ONLY
            ),
            lost.all
        )
    }

    @Test
    fun `ein einzelner Verlust steht allein in der Liste`() {
        // Die Gegenprobe: Der Normalfall darf nicht ploetzlich mehrere
        // Eintraege haben.
        val outcome = ExportFidelity.check(
            expected = ExportFidelity.Expected(hadTextures = true),
            actual = ExportFidelity.Actual(materialCount = 3)
        ) as ExportFidelity.Outcome.Lost
        assertEquals(listOf(ExportFidelity.Outcome.Lost.What.TEXTURES_ONLY), outcome.all)
    }

    @Test
    fun `nichts verloren heisst leere Liste`() {
        val outcome = ExportFidelity.check(
            expected = ExportFidelity.Expected(hadMaterials = true, hadTextures = true),
            actual = ExportFidelity.Actual(materialCount = 2, textureCount = 4, hasLights = true)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    @Test
    fun `der erste Eintrag bleibt der schwerwiegendste`() {
        // Animationen sind der teuerste Verlust und bleiben vorn, auch wenn
        // gleichzeitig Materialien fehlen.
        val outcome = ExportFidelity.check(
            expected = ExportFidelity.Expected(
                hadAnimations = true, hadMaterials = true, hadLights = true
            ),
            actual = ExportFidelity.Actual()
        ) as ExportFidelity.Outcome.Lost
        assertEquals(ExportFidelity.Outcome.Lost.What.ANIMATIONS_AND_MATERIALS, outcome.what)
        assertTrue(
            "Materialien muessen ausserdem in der Liste stehen: ${outcome.all}",
            outcome.all.contains(ExportFidelity.Outcome.Lost.What.MATERIALS_ONLY)
        )
        assertTrue(
            "Lichter auch: ${outcome.all}",
            outcome.all.contains(ExportFidelity.Outcome.Lost.What.LIGHTS_ONLY)
        )
    }

    @Test
    fun `keine Verlustart faellt aus der Meldung`() {
        // Der Waechter gegen die naechste Verlustart: Wer eine neue What
        // hinzufuegt, ohne sie in die Liste aufzunehmen, faellt hier auf.
        val liste = ExportFidelity.Outcome.Lost.What.entries
        for (art in liste) {
            // Jede Art muss ueber irgendeine Erwartung erreichbar sein.
            val erreichbar = tryReach(art)
            assertTrue("Verlustart $art ist ueber keine Erwartung erreichbar", erreichbar)
        }
    }

    /** Prueft, ob eine Verlustart durch irgendeine Kombination entsteht. */
    private fun tryReach(target: ExportFidelity.Outcome.Lost.What): Boolean {
        val kandidaten = listOf(
            ExportFidelity.Expected(hadAnimations = true),
            ExportFidelity.Expected(hadSkins = true),
            ExportFidelity.Expected(hadAnimations = true, hadSkins = true),
            ExportFidelity.Expected(hadAnimations = true, hadMaterials = true),
            ExportFidelity.Expected(hadMaterials = true),
            ExportFidelity.Expected(hadTextures = true),
            ExportFidelity.Expected(hadMorphTargets = true),
            ExportFidelity.Expected(hadLights = true),
            ExportFidelity.Expected(hadCameras = true),
            ExportFidelity.Expected(hadMetadata = true)
        )
        return kandidaten.any { k ->
            val o = ExportFidelity.check(k, ExportFidelity.Actual())
            o is ExportFidelity.Outcome.Lost && o.all.contains(target)
        }
    }

    @Test
    fun `die Bruecke meldet jeden Verlust einzeln`() {
        // Der Beleg ohne den neuen Namen: In reportFidelity darf nicht mehr
        // nur `outcome.what` stehen — sonst geht die Liste verloren, die
        // check() jetzt liefert.
        val quelle = java.io.File(
            "src/main/java/com/threed/app/extraction/JsBridge.kt"
        )
        assertTrue("Quelle nicht gefunden: ${quelle.absolutePath}", quelle.isFile)
        val text = quelle.readText()

        val start = text.indexOf("private fun reportFidelity")
        assertTrue("reportFidelity nicht gefunden", start >= 0)
        // Block ueber die Klammerbilanz — nicht ueber eine feste Zeichenzahl.
        val klammerAuf = text.indexOf('{', start)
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
        val rumpf = text.substring(klammerAuf, ende)

        assertTrue(
            "reportFidelity muss die vollstaendige Liste melden, steht aber: " +
                rumpf.replace("\n", " ").takeLast(200),
            rumpf.contains("outcome.all")
        )
        // Nur Code zaehlen, nicht Kommentare: Der neue Kommentar zitiert den
        // alten Ausdruck absichtlich, um den Befund zu erklaeren.
        val code = rumpf.lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            "Der alte Einzelpfad darf nicht mehr im Code stehen",
            !code.contains("outcome.what.name")
        )
    }
}
