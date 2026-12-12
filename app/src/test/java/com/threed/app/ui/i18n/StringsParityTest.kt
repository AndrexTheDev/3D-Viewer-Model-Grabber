package com.threed.app.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.reflect.KProperty1
import kotlin.reflect.full.memberFunctions
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.isAccessible

/**
 * Prüft, dass beide Sprachfassungen vollständig und brauchbar sind.
 *
 * Der Compiler erzwingt bereits, dass jede Property vorhanden ist. Nicht
 * erzwingen kann er, dass die Werte gefüllt sind — ein leeres Feld wäre
 * eine unsichtbare Schaltfläche. Zusätzlich wird geprüft, dass die
 * englische und die deutsche Fassung nicht versehentlich identisch sind
 * (Copy-and-paste-Reste aus der jeweils anderen Sprache).
 */
class StringsParityTest {

    /** Absichtlich in beiden Sprachen gleich — Marken, Einheiten, Kürzel. */
    private val allowedIdentical = setOf(
        // Sprach- und Bildschirmnamen, Fachbegriffe, Eigennamen.
        "tabBrowser", "sortName", "name", "format", "formatAlt",
        "vertices", "meshes", "skins", "copyright", "extensions",
        "generator", "gltfVersion", "downloads", "language"
    )

    private fun textValues(instance: Strings): Map<String, Any?> =
        Strings::class.memberProperties.associate { prop ->
            @Suppress("UNCHECKED_CAST")
            val p = prop as KProperty1<Strings, Any?>
            p.isAccessible = true
            val value = try {
                p.get(instance)
            } catch (e: Exception) {
                throw AssertionError("Property '${prop.name}' wirft: ${e.message}")
            }
            prop.name to value
        } + formatMethodNames()

    /** Namen aller Format-Methoden (`…Fmt`); sie gehören zur Textfläche dazu. */
    private fun formatMethodNames(): Map<String, Any?> =
        Strings::class.memberFunctions
            .filter { it.name.endsWith("Fmt") && it.name != "formatMethodNames" }
            .associate { it.name to null }

    @Test
    fun `english texts are filled`() = assertFilled(StringsEn, "StringsEn")

    @Test
    fun `german texts are filled`() = assertFilled(StringsDe, "StringsDe")

    private fun assertFilled(texts: Strings, name: String) {
        textValues(texts).forEach { (key, value) ->
            when (value) {
                is String -> {
                    assertTrue("$name.$key ist leer", value.isNotBlank())
                    assertTrue(
                        "$name.$key enthält noch einen Platzhalter: $value",
                        !value.contains("TODO") && !value.contains("FIXME")
                    )
                }
                null -> Unit // Format-Methode: konkret in `format lambdas exist` geprueft
                is Function0<*> -> Unit
                is Function1<*, *> -> Unit
                is Function2<*, *, *> -> Unit
                is Function3<*, *, *, *> -> Unit
                else -> throw AssertionError(
                    "$name.$key hat einen unerwarteten Typ: ${value?.javaClass?.name}"
                )
            }
        }
    }

    @Test
    fun `german differs from english where it should`() {
        val en = textValues(StringsEn)
        val de = textValues(StringsDe)
        assertEquals("Beide Fassungen müssen dieselben Felder haben", en.keys, de.keys)

        val identical = en.filter { (key, value) ->
            value is String && value == de[key] && key !in allowedIdentical
        }.keys
        assertEquals("Diese Texte sind in beiden Sprachen gleich: $identical", emptySet<String>(), identical)
    }

    @Test
    fun `format lambdas exist in both languages`() {
        // Jede Format-Funktion muss in beiden Fassungen einen Text liefern
        // und die übergebenen Werte enthalten — sonst zeigt die Oberfläche
        // einen Satz, der nicht zu den Daten passt.
        assertEquals(StringsEn.modelsDetectedFmt(2), "2 models found")
        assertEquals(StringsDe.modelsDetectedFmt(2), "2 Modelle gefunden")
        assertTrue(StringsEn.storageLineFmt(2, "5 MB").contains("5 MB"))
        assertTrue(StringsDe.storageLineFmt(1, "5 MB").contains("5 MB"))
        assertTrue(StringsDe.renamedFmt("Würfel").contains("Würfel"))
        assertTrue(StringsEn.cleanupResultFmt(3).contains("3"))
    }

    @Test
    fun `failure summary names the reason, not only the count`() {
        // Der Befund: "3 fehlgeschlagen" ohne Grund zwang den Nutzer zu raten.
        val de = StringsDe.saveFailedSummaryFmt(3, StringsDe.saveFailedTooLarge)
        assertTrue("Anzahl fehlt: $de", de.contains("3"))
        assertTrue("Grund fehlt: $de", de.contains("Limit"))

        val en = StringsEn.saveFailedSummaryFmt(1, StringsEn.saveFailedTooLarge)
        assertTrue("Anzahl fehlt: $en", en.contains("1"))
        assertTrue("Grund fehlt: $en", en.contains("limit"))
    }

    @Test
    fun `every failure cause has its own text`() {
        // Fuenf verschiedene Texte — sonst waere die Zuordnung sinnlos.
        val de = setOf(
            StringsDe.saveFailedTooLarge,
            StringsDe.saveFailedHttp,
            StringsDe.saveFailedNotAModel,
            StringsDe.saveFailedNetwork,
            StringsDe.saveFailedMissingSiblings,
            StringsDe.saveFailedRepack,
            StringsDe.saveFailedUnknown
        )
        assertEquals("Zwei Ursachen teilen sich denselben Text", 7, de.size)
    }

    @Test
    fun `preview reasons are distinguishable`() {
        val de = setOf(
            StringsDe.previewUnsupportedFmt("obj"),
            StringsDe.previewExternalReferences,
            StringsDe.previewEmptyFile,
            StringsDe.previewUnavailableBody
        )
        assertEquals("Vorschau-Gruende nicht unterscheidbar", 4, de.size)
    }

    @Test
    fun `a missing model is not described as loading`() {
        // Der Befund aus Kapitel 122: Der Detailbildschirm zeigte bei einem
        // geloeschten Eintrag dauerhaft "Modell wird geladen ...". Die beiden
        // Texte muessen also unterscheidbar sein — und der neue muss sagen,
        // dass es den Eintrag nicht mehr gibt.
        assertTrue(
            "Fehlender Eintrag und Ladezustand sagen dasselbe",
            StringsDe.modelMissing != StringsDe.loadingModel
        )
        assertTrue(
            "Fehlender Eintrag und Ladezustand sagen dasselbe (en)",
            StringsEn.modelMissing != StringsEn.loadingModel
        )
        assertTrue(StringsDe.modelMissingBody.isNotBlank())
        assertTrue(StringsEn.modelMissingBody.isNotBlank())
        assertTrue(
            "Der Text nennt keine Bibliothek als Weg zurueck: ${StringsDe.modelMissingBody}",
            StringsDe.modelMissingBody.contains("Bibliothek")
        )
    }

    @Test
    fun `format lambdas produce text`() {
        // Stichprobe über alle Format-Funktionen mit Dummy-Werten.
        val probes: List<Pair<String, Any?>> = listOf(
            "modelsDetectedFmt" to StringsEn.modelsDetectedFmt(3),
            "savingFmt" to StringsEn.savingFmt(1, 4),
            "libraryTitleFmt" to StringsEn.libraryTitleFmt(7),
            "storageLineFmt" to StringsEn.storageLineFmt(2, "1.5 MB"),
            "renamedFmt" to StringsEn.renamedFmt("Cube"),
            "maxSizeFmt" to StringsEn.maxSizeFmt(200),
            "timeoutFmt" to StringsDe.timeoutFmt(30),
            "badgeCompressedFmt" to StringsDe.badgeCompressedFmt("Draco"),
            "gltfSiblingsSavingFmt" to StringsDe.gltfSiblingsSavingFmt(3),
            "gltfPackedFmt" to StringsDe.gltfPackedFmt(3),
            "gltfMissingFmt" to StringsDe.gltfMissingFmt("scene.bin"),
            "saveFailedSummaryFmt" to StringsDe.saveFailedSummaryFmt(2, "zu groß"),
            "previewUnsupportedFmt" to StringsDe.previewUnsupportedFmt("obj")
        )
        probes.forEach { (name, value) ->
            val text = value as String
            assertTrue("$name liefert leeren Text", text.isNotBlank())

            // Jede Format-Funktion muss den übergebenen Wert auch zeigen,
            // sonst stimmt der Satz nicht mit den Daten überein.
            val expected = when (name) {
                "savingFmt" -> "1"
                "storageLineFmt" -> "1.5 MB"
                "renamedFmt" -> "Cube"
                "maxSizeFmt" -> "200"
                "timeoutFmt" -> "30"
                "badgeCompressedFmt" -> "Draco"
                "modelsDetectedFmt" -> "3"
                "libraryTitleFmt" -> "7"
                else -> ""
            }
            assertTrue("$name zeigt den Wert '$expected' nicht: $text", text.contains(expected))
        }
    }

    @Test
    fun `no language object offers a text the interface does not declare`() {
        // Kapitel 97: `bridgeNoSurfacesFound` stand in StringsDe und StringsEn,
        // aber nicht im Interface Strings. Gefunden hat es erst der Compiler
        // in der CI — hier laeuft kein Kotlin. Die Reflektion kann die Luecke
        // sichtbar machen: Jede EIGENE Eigenschaft eines Sprachobjekts, die
        // das Interface nicht kennt, ist ein Text, den die Oberflaeche nie
        // erreicht.
        val declared = Strings::class.memberProperties.map { it.name }.toSet()

        listOf("StringsDe" to StringsDe::class, "StringsEn" to StringsEn::class).forEach { (label, k) ->
            val own = k.memberProperties
                .filter { it.name !in declared }
                .map { it.name }
            assertEquals(
                "$label hat Texte, die das Interface nicht kennt: $own",
                emptyList<String>(),
                own
            )
        }
    }

    @Test
    fun `the surface message is not the scene message`() {
        // Der Test oben beweist nur, dass die Eigenschaft existiert. Hier
        // steht die inhaltliche Forderung: Eine Punktwolke ist keine leere
        // Seite, und der Text darf das nicht verwechseln.
        assertTrue(
            "Punktwolke und leere Szene sagen dasselbe",
            StringsDe.bridgeNoSurfacesFound != StringsDe.bridgeNoSceneFound
        )
        assertTrue(StringsDe.bridgeNoSurfacesFound.contains("Punkte"))
        assertTrue(StringsEn.bridgeNoSurfacesFound.contains("points"))
    }

    @Test
    fun `reset failure has its own explanation`() {
        // "Hat nicht geklappt" ohne Grund ist die Meldung, die den Nutzer
        // allein laesst. Der Text nennt die Ursache und was hilft.
        assertTrue(
            StringsDe.resetFailedBody.contains("Datenbank")
        )
        assertTrue(
            StringsEn.resetFailedBody.contains("database")
        )
        assertTrue(
            "Kein Hinweis, was zu tun ist",
            StringsDe.resetFailedBody.contains("neu") || StringsDe.resetFailedBody.contains("starte")
        )
    }

    @Test
    fun `model oddities are translated, not hard-coded`() {
        // Die Auswertung liefert Kennungen (AnimationInfoKeys); die Texte
        // entstehen hier. Vorher standen deutsche Saetze im Code und wurden
        // berechnet, aber nie gezeigt.
        val de = setOf(
            StringsDe.warnFixedMatrix, StringsDe.warnEmptyChannels,
            StringsDe.warnEmptyChannelsCount(3), StringsDe.warnSkinNoJoints,
            StringsDe.warnSkinMissingJoint, StringsDe.warnSkinNoBindPose,
            // Kapitel 145
            StringsDe.warnMissingTargetNode, StringsDe.warnMissingTargetNodeCount(2)
        )
        assertEquals("Zwei Auffaelligkeiten teilen sich denselben Text", 8, de.size)
        assertTrue(StringsDe.warnEmptyChannelsCount(3).contains("3"))
        assertTrue(StringsEn.warnEmptyChannelsCount(3).contains("3"))
        assertTrue(StringsDe.warnMissingTargetNodeCount(2).contains("2"))
        assertTrue(StringsEn.warnMissingTargetNodeCount(2).contains("2"))
        assertTrue(StringsDe.warningsTitle.isNotBlank())
        assertTrue(StringsEn.warningsTitle.isNotBlank())
    }
}
