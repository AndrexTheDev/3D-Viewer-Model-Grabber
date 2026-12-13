package com.threed.app.ui.i18n

import com.threed.app.extraction.ExportFidelity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Befund (Kapitel 161): `ExportFidelity.check` sammelt seit Kapitel 146
 * **alle** Verluste eines Exports — bis zu acht gleichzeitig. Die Bruecke
 * schickte dafuer je Verlust eine eigene Meldung, die Oberflaeche zeigt aber
 * immer nur die **letzte** (`errors.lastOrNull()`).
 *
 * Und die letzte ist die unwichtigste: `all` ist nach Schwere sortiert, der
 * schwerste Fall steht vorn. Bei einem Export, der weder Animationen noch
 * Rigging noch Materialien mitnimmt, meldete die App fünf Eintraege, und der
 * Nutzer las am Ende "ohne Animation: Metadaten fehlen" — waehrend Animation
 * und Rigging weg waren.
 *
 * Jetzt reist die ganze Reihe in EINER Meldung, getrennt durch
 * [BridgeMessages.LOST_SEPARATOR]; [BridgeMessages.lostTextOf] macht daraus
 * einen Satz in der Reihenfolge, in der die Verluste kommen.
 */
class LostLossTextTest {

    private val alleKennungen = listOf(
        "ANIMATIONS_AND_RIGGING",
        "ANIMATIONS_AND_MATERIALS",
        "ANIMATIONS_ONLY",
        "RIGGING_ONLY",
        "MATERIALS_ONLY",
        "TEXTURES_ONLY",
        "MORPHS_ONLY",
        "LIGHTS_ONLY",
        "CAMERAS_ONLY",
        "METADATA_ONLY"
    )

    @Test
    fun `eine einzelne Kennung bleibt wie bisher`() {
        // Gegenprobe zur Umstellung: Der haeufige Fall (ein Verlust) darf sich
        // nicht veraendern, weder im Wortlaut noch in der Form.
        assertEquals(
            StringsDe().bridgeSavedWithoutAnimationFmt(
                StringsDe().bridgeLostMaterialsOnly
            ),
            BridgeMessages.text(
                BridgeMessages.Kind.SAVED_WITHOUT_ANIMATION,
                "MATERIALS_ONLY",
                StringsDe()
            )
        )
    }

    @Test
    fun `mehrere Kennungen kommen alle im Text an`() {
        val wert = listOf("ANIMATIONS_AND_RIGGING", "MATERIALS_ONLY", "LIGHTS_ONLY")
            .joinToString(BridgeMessages.LOST_SEPARATOR)
        val text = BridgeMessages.text(
            BridgeMessages.Kind.SAVED_WITHOUT_ANIMATION, wert, StringsDe()
        )
        val t = StringsDe()
        assertTrue("Animationen fehlen im Text: $text", text.contains(t.bridgeLostAnimationAndRigging))
        assertTrue("Materialien fehlen im Text: $text", text.contains(t.bridgeLostMaterialsOnly))
        assertTrue("Lichter fehlen im Text: $text", text.contains(t.bridgeLostLightsOnly))
    }

    @Test
    fun `der schwerste Verlust steht vorn`() {
        // Die Reihenfolge ist die Aussage: Wer nur den Anfang liest, soll den
        // groessten Schaden sehen.
        val wert = listOf("ANIMATIONS_AND_RIGGING", "METADATA_ONLY")
            .joinToString(BridgeMessages.LOST_SEPARATOR)
        val text = BridgeMessages.text(
            BridgeMessages.Kind.SAVED_WITHOUT_ANIMATION, wert, StringsDe()
        )
        val t = StringsDe()
        assertTrue(
            "Der schwerste Verlust gehoert an den Anfang: $text",
            text.indexOf(t.bridgeLostAnimationAndRigging) <
                text.indexOf(t.bridgeLostMetadataOnly)
        )
    }

    @Test
    fun `keine Kennung geht verloren und keine bleibt roh stehen`() {
        // Die eigentliche Zusage: Was in der Liste steht, steht auch im Satz —
        // und keine Kennung erscheint als Rohtext (das waere ein fehlender
        // Zweig in lostText).
        val t = StringsDe()
        val wert = alleKennungen.joinToString(BridgeMessages.LOST_SEPARATOR)
        val text = BridgeMessages.lostTextOf(wert, t)
        alleKennungen.forEach { kennung ->
            val uebersetzt = BridgeMessages.lostText(kennung, t)
            assertTrue(
                "$kennung fehlt im Satz: $text",
                text.contains(uebersetzt)
            )
            assertFalse(
                "$kennung steht unuebersetzt im Satz: $text",
                text.contains(kennung) && uebersetzt != kennung
            )
        }
    }

    @Test
    fun `beide Sprachen uebersetzen jede Kennung`() {
        // Ein fehlender Zweig in lostText gibt die Kennung zurueck (else -> what).
        // Genau das soll auffallen: Auf beiden Sprachen muss ein Satz entstehen.
        listOf(StringsDe(), StringsEn()).forEach { t ->
            alleKennungen.forEach { kennung ->
                val uebersetzt = BridgeMessages.lostText(kennung, t)
                assertFalse(
                    "$kennung ist in ${t::class.simpleName} nicht uebersetzt",
                    uebersetzt == kennung
                )
                assertTrue("$kennung ist leer in ${t::class.simpleName}", uebersetzt.isNotBlank())
            }
        }
    }

    @Test
    fun `acht Verluste ergeben eine Meldung, nicht acht`() {
        // Der Kern des Befunds: Die Oberflaeche zeigt genau eine Fehlermeldung.
        // Vorher kamen acht — sieben davon waren unsichtbar, und die eine
        // sichtbare war die unwichtigste.
        val acht = listOf(
            "ANIMATIONS_AND_RIGGING", "MATERIALS_ONLY", "TEXTURES_ONLY",
            "MORPHS_ONLY", "LIGHTS_ONLY", "CAMERAS_ONLY", "METADATA_ONLY"
        )
        val wert = acht.joinToString(BridgeMessages.LOST_SEPARATOR)
        val text = BridgeMessages.lostTextOf(wert, StringsEn())
        acht.forEach { kennung ->
            assertTrue(
                "$kennung fehlt, obwohl die Oberflaeche nur diese eine Meldung zeigt",
                text.contains(BridgeMessages.lostText(kennung, StringsEn()))
            )
        }
    }

    @Test
    fun `leere und doppelte Trenner erzeugen keine leeren Saetze`() {
        // Ein Wert wie "A||B" oder "A|" darf keinen leeren Eintrag erzeugen —
        // sonst stuende ", ," im Text.
        val t = StringsDe()
        assertEquals(
            BridgeMessages.lostText("MATERIALS_ONLY", t),
            BridgeMessages.lostTextOf("|MATERIALS_ONLY||", t)
        )
    }

    @Test
    fun `die Bruecke meldet einen Verlust je Vorgang, nicht je Verlust`() {
        // Quelltextwaechter: In reportFidelity darf kein pushError in einer
        // Schleife ueber outcome.all stehen. Genau das war der Fehler — fuenf
        // Eintraege fuer einen Vorgang, von denen einer ankommt.
        val quelle = listOf(
            java.io.File("src/main/java/com/threed/app/extraction/JsBridge.kt"),
            java.io.File("app/src/main/java/com/threed/app/extraction/JsBridge.kt")
        ).firstOrNull { it.exists() } ?: error("JsBridge.kt nicht gefunden")
        val text = quelle.readText()
        val start = text.indexOf("private fun reportFidelity")
        assertTrue("reportFidelity nicht gefunden", start >= 0)
        val klammer = text.indexOf(0x7B.toChar(), start)
        var tiefe = 0
        var ende = klammer
        while (ende < text.length) {
            when (text[ende]) {
                0x7B.toChar() -> tiefe++
                0x7D.toChar() -> {
                    tiefe--
                    if (tiefe == 0) break
                }
            }
            ende++
        }
        val rumpf = text.substring(klammer, ende)
        val code = rumpf.lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertFalse(
            "Kein pushError je Verlust mehr — die Oberflaeche zeigt nur einen: $code",
            Regex("""outcome\.all\.forEach""").containsMatchIn(code)
        )
        assertTrue(
            "Die ganze Reihe muss in EINER Meldung reisen",
            code.contains("outcome.all.joinToString")
        )
    }

    @Test
    fun `ExportFidelity liefert weiterhin alle Verluste sortiert`() {
        // Gegenprobe zum Fix: Die Sammlung selbst bleibt vollstaendig. Waere
        // sie es nicht, wuerde die Zusammenfassung nur weniger Verluste
        // schoen zusammenfassen.
        val erwartet = ExportFidelity.Expected(
            hadAnimations = true,
            hadSkins = true,
            hadMaterials = true,
            hadTextures = true,
            hadMorphTargets = true,
            hadLights = true,
            hadCameras = true,
            hadMetadata = true
        )
        val tatsaechlich = ExportFidelity.Actual(
            animationCount = 0,
            skinCount = 0,
            materialCount = 0,
            textureCount = 0,
            hasMorphTargets = false,
            hasLights = false,
            hasCameras = false,
            hasExtras = false
        )
        val ergebnis = ExportFidelity.check(erwartet, tatsaechlich)
        assertTrue("Es muss ein Verlust sein: $ergebnis", ergebnis is ExportFidelity.Outcome.Lost)
        val alle = (ergebnis as ExportFidelity.Outcome.Lost).all
        assertEquals("Der schwerste Fall steht vorn",
            ExportFidelity.Outcome.Lost.What.ANIMATIONS_AND_RIGGING, alle.first())
        assertTrue("Es sind mehrere Verluste: $alle", alle.size > 1)
    }
}
