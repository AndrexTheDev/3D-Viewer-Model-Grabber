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
}
