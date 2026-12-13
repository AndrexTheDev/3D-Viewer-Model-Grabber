package com.threed.app.ui.i18n

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Befund (Kapitel 162): Die Rueckmeldung nach einem Export mit Verlusten
 * lautete
 *
 *     Datei gespeichert, aber ohne Animation: Materialien fehlen im Export
 *
 * Der Rahmen behauptete damit etwas, das der Inhalt nicht deckt:
 *
 *   - **"ohne Animation"** ist falsch, wenn nur Metadaten oder Kameras
 *     fehlen. Der Nutzer sucht den Fehler an der falschen Stelle.
 *   - **"aber"** wiegt den Verlust gegen das Speichern auf. Fehlen nur
 *     Metadaten, ist der Export ansonsten vollstaendig.
 *   - Fehlen Animationen wirklich, stand der Begriff **zweimal** im Satz:
 *     "ohne Animation: Animationen und Rigging fehlen im Export".
 *
 * Der Rahmen sagt jetzt nur noch, was er weiss: Die Datei ist gespeichert,
 * und es fehlt etwas. WAS fehlt, steht im [reason] — er ist bereits ein
 * vollstaendiger Satz aus [BridgeMessages.lostText].
 */
class SavedWithoutAnimationTextTest {

    /** Alle Kennungen, die [BridgeMessages.lostText] uebersetzen kann. */
    private val alleKennungen = listOf(
        "ANIMATIONS_AND_RIGGING",
        "ANIMATIONS_ONLY",
        "RIGGING_ONLY",
        "MATERIALS_ONLY",
        "TEXTURES_ONLY",
        "MORPHS_ONLY",
        "LIGHTS_ONLY",
        "CAMERAS_ONLY",
        "METADATA_ONLY",
        "ANIMATIONS_AND_MATERIALS"
    )

    /** Was der Nutzer am Ende liest — ueber denselben Weg wie die App. */
    private fun meldung(kennungen: List<String>, t: Strings): String =
        BridgeMessages.text(
            BridgeMessages.Kind.SAVED_WITHOUT_ANIMATION,
            kennungen.joinToString(BridgeMessages.LOST_SEPARATOR),
            t
        )

    @Test
    fun `der Rahmen behauptet keinen Animationsverlust`() {
        // Der Kern: Bei fehlenden Metadaten stand "ohne Animation" im Satz,
        // obwohl Animationen erhalten waren.
        val text = meldung(listOf("METADATA_ONLY"), StringsDe)
        assertFalse(
            "Der Satz behauptet einen Animationsverlust, obwohl nur " +
                "Metadaten fehlen: $text",
            text.contains("ohne Animation")
        )
        assertFalse(
            "Dasselbe in Englisch: $text",
            meldung(listOf("METADATA_ONLY"), StringsEn).contains("without animation")
        )
    }

    @Test
    fun `der Rahmen wiederholt den Begriff aus dem Grund nicht`() {
        // Wenn Animationen wirklich fehlen, war der Satz zuvor doppelt:
        // "ohne Animation: Animationen und Rigging fehlen im Export".
        //
        // Gemessen wird der Rahmen allein (Meldung ohne den Grund) — nicht
        // die Zahl der Treffer im ganzen Satz. Letztere ist bei zwei
        // Vorkommen ("Animation" im Rahmen, "Animationen" im Grund) noch
        // nicht auffaellig, obwohl genau das der Fehler war.
        val grund = BridgeMessages.lostText("ANIMATIONS_AND_RIGGING", StringsDe)
        val text = meldung(listOf("ANIMATIONS_AND_RIGGING"), StringsDe)
        val rahmen = text.replace(grund, "")

        assertFalse(
            "Der Rahmen greift den Grund vorweg: '$rahmen'",
            Regex("(?i)animation").containsMatchIn(rahmen)
        )
    }

    @Test
    fun `jede der zehn Verlustarten steht im Satz`() {
        // Der Rahmen darf den Inhalt nicht verdraengen: Was fehlt, muss
        // dastehen — fuer jede Art einzeln.
        listOf(StringsDe, StringsEn).forEach { t ->
            alleKennungen.forEach { kennung ->
                val text = meldung(listOf(kennung), t)
                val grund = BridgeMessages.lostText(kennung, t)
                assertTrue(
                    "$kennung fehlt im Satz (${t::class.simpleName}): $text",
                    text.contains(grund)
                )
            }
        }
    }

    @Test
    fun `der Satz sagt weiterhin, dass gespeichert wurde`() {
        // Die zweite Haelfte der Aussage darf nicht verloren gehen: Wer nur
        // die Verluste liest, muss wissen, dass die Datei da ist.
        assertTrue(
            "Ohne diese Aussage sucht der Nutzer die Datei, statt sie zu oeffnen",
            meldung(listOf("METADATA_ONLY"), StringsDe).contains("gespeichert")
        )
        assertTrue(
            meldung(listOf("METADATA_ONLY"), StringsEn).contains("saved")
        )
    }

    @Test
    fun `der Rahmen stellt den Grund nicht als Widerspruch dar`() {
        // "aber" stellt Speichern und Verlust gegeneinander. Fehlen nur
        // Metadaten, ist der Export ansonsten vollstaendig — das ist kein
        // Widerspruch, sondern eine Zusatzangabe.
        listOf("METADATA_ONLY", "CAMERAS_ONLY", "LIGHTS_ONLY").forEach { kennung ->
            val text = meldung(listOf(kennung), StringsDe)
            assertFalse(
                "Der Rahmen wiegt den Verlust gegen das Speichern auf: $text",
                text.contains("aber")
            )
        }
    }

    @Test
    fun `beide Sprachen sagen dasselbe`() {
        // Zwei Sprachdateien, eine Aussage: Beide nennen das Speichern und
        // den Grund, keiner behauptet einen Animationsverlust.
        val de = meldung(listOf("TEXTURES_ONLY"), StringsDe)
        val en = meldung(listOf("TEXTURES_ONLY"), StringsEn)
        assertTrue("DE nennt den Grund nicht: $de", de.contains(StringsDe.bridgeLostTexturesOnly))
        assertTrue("EN nennt den Grund nicht: $en", en.contains(StringsEn.bridgeLostTexturesOnly))
        assertFalse("DE behauptet Animation: $de", de.contains("ohne Animation"))
        assertFalse("EN behauptet Animation: $en", en.contains("without animation"))
    }

    @Test
    fun `mehrere Verluste bleiben vollstaendig lesbar`() {
        // Kapitel 161 fasst mehrere Verluste in einer Meldung zusammen. Der
        // neue Rahmen muss das tragen, ohne den ersten Grund zu verschlucken.
        val text = meldung(
            listOf("ANIMATIONS_AND_RIGGING", "MATERIALS_ONLY", "LIGHTS_ONLY"),
            StringsDe
        )
        assertTrue(text.contains(StringsDe.bridgeLostAnimationAndRigging))
        assertTrue(text.contains(StringsDe.bridgeLostMaterialsOnly))
        assertTrue(text.contains(StringsDe.bridgeLostLightsOnly))
        // Und der Rahmen steht genau einmal davor, nicht vor jedem Grund.
        assertTrue(
            "Der Rahmen wird je Grund wiederholt: $text",
            Regex("Datei gespeichert").findAll(text).count() == 1
        )
    }
}
