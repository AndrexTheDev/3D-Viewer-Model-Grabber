package com.threed.app

import com.threed.app.data.ExportFileName
import com.threed.app.data.ModelMime
import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.extraction.AnimationInfo
import com.threed.app.extraction.AnimationStatus
import com.threed.app.extraction.ExportFidelity
import com.threed.app.extraction.GlbParser
import com.threed.app.extraction.GltfReferences
import com.threed.app.extraction.ModelDetector
import com.threed.app.extraction.ModelVerdict
import com.threed.app.extraction.NetworkModelFilter
import com.threed.app.ui.browser.SaveFailure
import com.threed.app.ui.detail.AnimationSummary
import com.threed.app.ui.detail.PreviewDiagnosis
import com.threed.app.ui.i18n.StringsDe
import com.threed.app.ui.i18n.StringsEn
import com.threed.app.ui.library.LibraryQuery
import com.threed.app.ui.library.SortMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Endbenutzer-Abnahme: ganze Ablaeufe statt einzelner Funktionen.
 *
 * Warum das zusaetzlich zu den Unit-Tests noetig ist: Jeder Teil der App war
 * fuer sich geprueft — Erkennung, Parser, Zusammenfassung, Export. Was fehlte,
 * ist der Weg dazwischen. Genau dort lagen die Fehler der letzten Runden: Jede
 * Stelle tat das Richtige, aber die Kette ergab ein falsches Ergebnis
 * („3 Modelle erkannt", von denen zwei nicht zu oeffnen waren).
 *
 * Diese Klasse geht deshalb die Ablaeufe durch, die ein Nutzer wirklich macht:
 *
 *  1. Seite oeffnen, Modelle erkennen, speichern
 *  2. Bibliothek oeffnen, suchen, sortieren, exportieren
 *  3. Modell oeffnen, verstehen was es kann, abspielen
 *  4. Fehlerfall: Datei fehlt / Format passt nicht / Download scheitert
 *  5. Szene exportieren und pruefen, ob Animationen mitkamen
 *
 * Die Schritte sind dieselben Objekte wie im Betrieb, nur ohne Android:
 * Wo die App eine Datenbank oder ein WebView braucht, steht hier die
 * Auswertung, die sie fuettert.
 */
class AcceptanceTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // --- Hilfen ---------------------------------------------------------

    private fun glbHeader(): ByteArray =
        "glTF".toByteArray(Charsets.US_ASCII) + byteArrayOf(2, 0, 0, 0, 0x4C, 0, 0, 0)

    private fun model(
        id: Long = 1,
        name: String = "Sportwagen",
        format: String = "glb",
        size: Long = 2_000_000,
        compression: String = "none",
        at: Long = 1_000,
        favorite: Boolean = false,
        animations: Int = 0,
        kind: String = "STATIC",
        skins: Boolean = false,
        joints: Int = 0,
        morph: Boolean = false,
        morphCount: Int = 0,
        paths: String? = null,
        duration: Double = 0.0
    ) = ExtractedModelEntity(
        id = id,
        name = name,
        sourceUrl = "https://viewer.example/$name.glb",
        sourcePage = "https://viewer.example/seite",
        format = format,
        extractionSource = "network",
        sizeBytes = size,
        filePath = "/data/models/$id.$format",
        compression = compression,
        extractedAt = at,
        isFavorite = favorite,
        animationCount = animations,
        animationKind = kind,
        hasSkins = skins,
        jointCount = joints,
        hasMorphTargets = morph,
        morphTargetCount = morphCount,
        animationPaths = paths,
        animationDurationSeconds = duration
    )

    private fun scanGlb(
        jsonText: String,
        binSize: Int = 0,
        animationTimestamps: Pair<Float, Float>? = null,
        animationRotationW: Float? = null,
        inverseBindMatrixCount: Int = 0
    ): GlbParser.Stats {
        val bytes = com.threed.app.extraction.GlbBuilder.packGlb(
            json.parseToJsonElement(jsonText).jsonObject,
            ByteArray(binSize)
        )
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLength = buffer.getInt(12)
        val binStart = 20 + jsonLength + 8
        animationTimestamps?.let { (first, second) ->
            buffer.position(binStart)
            buffer.putFloat(first).putFloat(second)
        }
        animationRotationW?.let { w ->
            buffer.position(binStart + 20)
            buffer.putFloat(w)
            buffer.position(binStart + 36)
            buffer.putFloat(w)
        }
        repeat(inverseBindMatrixCount) { index ->
            buffer.position(binStart + 40 + index * 64)
            FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }
                .forEach { buffer.putFloat(it) }
        }
        return GlbParser.parse(bytes)
    }

    // =====================================================================
    // Ablauf 1: Seite oeffnen, Modelle erkennen, speichern
    // =====================================================================

    @Test
    fun `flow 1 - only real models reach the detected panel`() {
        // Eine model-viewer-Seite fragt typischerweise fuenf Dateien an.
        // Vorher standen alle fuenf als "erkannte Modelle" im Panel, und wer
        // "Alle speichern" drueckte, bekam drei Leichen in die Bibliothek.
        val requests = listOf(
            "https://cdn.example/m/chair.gltf",      // das Modell
            "https://cdn.example/m/chair.bin",       // Buffer
            "https://cdn.example/m/tex/base.png",    // Textur
            "https://cdn.example/model-viewer.js",   // Skript
            "https://cdn.example/m/chair.mtl"        // Materialliste
        )
        val reported = requests.filter { NetworkModelFilter.shouldReport(it) }

        assertEquals("Nur das Modell darf gemeldet werden: $reported", 1, reported.size)
        assertTrue(reported.single().endsWith(".gltf"))
    }

    @Test
    fun `flow 1 - a 404 page is not saved as a model`() {
        // Der haeufigste Grund fuer "Modell gespeichert, laesst sich nicht
        // oeffnen": Eine Fehlerseite mit 200 OK.
        val html = "<!DOCTYPE html><html><body>Not found</body></html>".toByteArray()
        val verdict = ModelVerdict.check(html, "https://cdn.example/m/chair.glb", "text/html")

        assertFalse(verdict.isAccepted)
        assertEquals(ModelVerdict.Reason.HTML, verdict.reason)
    }

    @Test
    fun `flow 1 - a real glb is accepted with its own format`() {
        val verdict = ModelVerdict.check(glbHeader(), "https://cdn.example/m/chair.glb", null)
        assertTrue(verdict.isAccepted)
        assertEquals("glb", verdict.format)
    }

    @Test
    fun `flow 1 - gltf with siblings is flagged before saving`() {
        // Der Kern der letzten Runde: Die JSON allein ist kein Modell.
        val refs = GltfReferences.scan(
            json.parseToJsonElement(
                """
                {
                  "asset": {"version": "2.0"},
                  "buffers": [{"uri": "chair.bin", "byteLength": 1024}],
                  "images": [{"uri": "tex/base.png"}]
                }
                """.trimIndent()
            ).jsonObject
        )
        assertFalse("Datei gilt als vollstaendig, ist sie aber nicht", refs.isSelfContained)
        assertEquals(listOf("chair.bin", "tex/base.png"), refs.neededFiles)
    }

    @Test
    fun `flow 1 - failure says why, not just that`() {
        // Der Nutzer drueckt "Alle speichern" und es klappt nicht. Die
        // Meldung muss ihm sagen, was er tun kann.
        val tooLarge = SaveFailure.classify(
            com.threed.app.data.ModelRepository.DownloadException(
                com.threed.app.data.ModelRepository.DownloadException.Reason.TOO_LARGE,
                "260 MB"
            )
        )
        assertEquals(SaveFailure.Cause.TOO_LARGE, tooLarge.cause)
        assertTrue(StringsDe.saveFailedTooLarge.contains("Limit"))

        val http = SaveFailure.classify(
            com.threed.app.data.ModelRepository.DownloadException(
                com.threed.app.data.ModelRepository.DownloadException.Reason.HTTP_STATUS,
                "HTTP 403"
            )
        )
        assertEquals(SaveFailure.Cause.HTTP_STATUS, http.cause)
        assertTrue("Anmeldung ist nicht erwaehnt", StringsDe.saveFailedHttp.contains("403"))
    }

    // =====================================================================
    // Ablauf 2: Bibliothek oeffnen, suchen, exportieren
    // =====================================================================

    @Test
    fun `flow 2 - library shows newest first and can be searched`() {
        val models = listOf(
            model(id = 1, name = "Stuhl", at = 100),
            model(id = 2, name = "Sportwagen", at = 300),
            model(id = 3, name = "Lampe", at = 200)
        )
        val newest = LibraryQuery.apply(models, "", false, SortMode.NEWEST)
        assertEquals(listOf(2L, 3L, 1L), newest.map { it.id })

        val found = LibraryQuery.apply(models, "wagen", false, SortMode.NEWEST)
        assertEquals(listOf(2L), found.map { it.id })
    }

    @Test
    fun `flow 2 - compressed models are findable by both languages`() {
        // Die Suche war einmal verkehrt herum; ein Nutzer, der nach einem
        // Begriff sucht, den die App selbst anzeigt, muss ihn finden.
        val models = listOf(
            model(id = 1, name = "Pack", compression = "draco"),
            model(id = 2, name = "Pur", compression = "none")
        )
        assertEquals(listOf(1L), LibraryQuery.apply(models, "komprimiert", false, SortMode.NEWEST).map { it.id })
        assertEquals(listOf(1L), LibraryQuery.apply(models, "compressed", false, SortMode.NEWEST).map { it.id })
        assertEquals(listOf(2L), LibraryQuery.apply(models, "unkomprimiert", false, SortMode.NEWEST).map { it.id })
    }

    @Test
    fun `flow 2 - export keeps a usable file name and type`() {
        // Was der Nutzer im Download-Ordner sieht, muss sich oeffnen lassen.
        val name = ExportFileName.build("Modell 2.0", "glb")
        assertEquals("Modell 2.0.glb", name)
        assertTrue(name.endsWith(".glb"))
        assertEquals("model/gltf-binary", ModelMime.forFormat("glb"))

        // Ein OBJ darf nicht als GLB deklariert werden — sonst findet Android
        // keine Ziel-App, obwohl ein OBJ-Betrachter installiert ist.
        assertEquals("model/obj", ModelMime.forFormat("obj"))
    }

    @Test
    fun `flow 2 - a gltf export does not lose its companion hint`() {
        // Eine als "gltf" gespeicherte Datei ist nur dann vollstaendig, wenn
        // die App sie umgepackt hat. Der Exportname darf die Endung nicht
        // verschlucken.
        val name = ExportFileName.build("Szene", "gltf")
        assertTrue("Endung fehlt: $name", name.endsWith(".gltf"))
        assertEquals("model/gltf+json", ModelMime.forFormat("gltf"))
    }

    // =====================================================================
    // Ablauf 3: Modell oeffnen, verstehen, abspielen
    // =====================================================================

    @Test
    fun `flow 3 - an animated rigged model is described as running`() {
        // Das ist der Fall, den der Nutzer erwartet: "3 Animationen" und ein
        // Abspielknopf, der wirklich etwas bewegt.
        val m = model(animations = 3, kind = "ANIMATED_RIG", skins = true, joints = 24,
            paths = "rotation,translation", duration = 2.5)
        val labels = Labels()
        val summary = AnimationSummary
        assertEquals(AnimationStatus.Kind.ANIMATED_RIG, summary.kindOf(m))
        assertTrue("Kein Abspielknopf bei Animationen", summary.canPlay(m))
        assertTrue(summary.headline(m, labels).contains("3"))
        assertTrue(summary.headline(m, labels).contains(labels.rigging))
        assertNull("Falsche Erklaerung fuer laufendes Modell", summary.explanation(m, labels))
        assertNotNull(summary.durationText(m, java.util.Locale.GERMAN))
        assertTrue(summary.pathText(m, labels)!!.contains(labels.pathRotation))
    }

    @Test
    fun `flow 3 - a rigged model without animation is explained, not played`() {
        // Der zweite wichtige Fall: "Skins: ja" liest sich wie "animiert",
        // ist aber eine starre Pose. Ohne Erklaerung haelt der Nutzer den
        // Export fuer kaputt.
        val m = model(animations = 0, kind = "RIGGED_POSE_ONLY", skins = true, joints = 24)
        val labels = Labels()
        assertFalse("Abspielknopf ohne Bewegung", AnimationSummary.canPlay(m))
        val explanation = AnimationSummary.explanation(m, labels)
        assertNotNull("Starre Pose wird nicht erklaert", explanation)
        assertTrue("Gelenkzahl fehlt: $explanation", explanation!!.contains("24"))
    }

    @Test
    fun `flow 3 - blendshapes without animation are explained too`() {
        val m = model(animations = 0, kind = "BLENDSHAPES_ONLY", morph = true, morphCount = 12)
        val labels = Labels()
        assertFalse(AnimationSummary.canPlay(m))
        val explanation = AnimationSummary.explanation(m, labels)
        assertNotNull(explanation)
        assertTrue(explanation!!.contains("12"))
    }

    @Test
    fun `flow 3 - a static model claims nothing`() {
        val m = model()
        assertFalse(AnimationSummary.canPlay(m))
        assertFalse("Statisches Modell gilt als interessant", AnimationSummary.isInteresting(m))
        assertNull(AnimationSummary.explanation(m, Labels()))
        assertNull(AnimationSummary.durationText(m, java.util.Locale.GERMAN))
    }

    @Test
    fun `flow 3 - the parser feeds the same status the screen shows`() {
        // Der Weg ist: GLB -> GlbParser -> Datenbankfelder -> AnimationSummary.
        // Wenn diese Kette bricht, zeigt die Detailansicht etwas anderes als
        // der Parser gefunden hat.
        val stats = scanGlb(
            """
            {
              "asset": {"version": "2.0"},
              "nodes": [{"name": "Huelle", "children": [1]}, {"name": "Rad"}],
              "buffers": [{"byteLength": 168}],
              "bufferViews": [
                {"buffer": 0, "byteOffset": 0, "byteLength": 8},
                {"buffer": 0, "byteOffset": 8, "byteLength": 32},
                {"buffer": 0, "byteOffset": 40, "byteLength": 128}
              ],
              "accessors": [
                {"bufferView": 0, "componentType": 5126, "count": 2,
                 "type": "SCALAR", "min": [0.0], "max": [1.5]},
                {"bufferView": 1, "componentType": 5126, "count": 2, "type": "VEC4"},
                {"bufferView": 2, "componentType": 5126, "count": 2, "type": "MAT4"}
              ],
              "skins": [{"joints": [0, 1], "inverseBindMatrices": 2}],
              "animations": [{
                "channels": [{"target": {"node": 1, "path": "rotation"}, "sampler": 0}],
                "samplers": [{"input": 0, "output": 1}]
              }]
            }
            """.trimIndent(),
            binSize = 168,
            animationTimestamps = 0f to 1.5f,
            animationRotationW = 1f,
            inverseBindMatrixCount = 2
        )
        assertEquals(AnimationStatus.Kind.ANIMATED_RIG, stats.animationStatus.kind)
        assertEquals(2, stats.animation.jointCount)

        val m = model(
            animations = stats.animationCount ?: 0,
            kind = stats.animationStatus.kind.name,
            skins = stats.hasSkins,
            joints = stats.animation.jointCount,
            paths = stats.animation.paths.joinToString(","),
            duration = stats.animation.durationSeconds
        )
        assertTrue("Parser fand Animation, Ansicht spielt nicht", AnimationSummary.canPlay(m))
        assertEquals(AnimationStatus.Kind.ANIMATED_RIG, AnimationSummary.kindOf(m))
    }

    // =====================================================================
    // Ablauf 4: Fehlerfaelle, die der Nutzer erlebt
    // =====================================================================

    @Test
    fun `flow 4 - preview names the real reason`() {
        // "Vorschau nicht moeglich" half niemandem: Bei einem OBJ hilft
        // Exportieren, bei einer kaputten GLB nicht.
        assertEquals(
            PreviewDiagnosis.Cause.UNSUPPORTED_FORMAT,
            PreviewDiagnosis.of("obj", 1000, false).cause
        )
        assertEquals(
            PreviewDiagnosis.Cause.EXTERNAL_REFERENCES,
            PreviewDiagnosis.of("gltf", 1000, false).cause
        )
        assertEquals(
            PreviewDiagnosis.Cause.EMPTY_FILE,
            PreviewDiagnosis.of("glb", 0, false).cause
        )
    }

    @Test
    fun `flow 4 - a deleted file is not reported as a broken format`() {
        // Wenn Android den Speicher geleert hat, ist die Datei weg — das ist
        // etwas anderes als ein Formatproblem, und die App sagt es auch.
        val diagnosis = PreviewDiagnosis.of("glb", 0, isGlbHeader = false)
        assertEquals(PreviewDiagnosis.Cause.EMPTY_FILE, diagnosis.cause)
        assertFalse(StringsDe.previewEmptyFile.contains("Format"))
    }

    @Test
    fun `flow 4 - detection never claims a sibling file is a model`() {
        // Die Gegenprobe zum Erkannt-Panel: Auch die Format-Erkennung selbst
        // darf eine .bin nicht als Modell bezeichnen.
        assertFalse(ModelDetector.hasModelExtension("https://a/m/chair.bin"))
        assertTrue(ModelDetector.isSiblingFile("https://a/m/chair.bin"))
        assertTrue(ModelDetector.hasModelExtension("https://a/m/chair.gltf"))
    }

    // =====================================================================
    // Ablauf 5: Szene exportieren und pruefen
    // =====================================================================

    @Test
    fun `flow 5 - an export that lost animations is reported`() {
        // Die Pruefung, die in der letzten Runde fuer Babylon fehlte.
        val lost = ExportFidelity.check(
            expected = ExportFidelity.Expected(hadAnimations = true, hadSkins = true),
            actual = ExportFidelity.Actual(animationCount = 0, skinCount = 1)
        )
        assertTrue(lost is ExportFidelity.Outcome.Lost)
        assertEquals(
            ExportFidelity.Outcome.Lost.What.ANIMATIONS_ONLY,
            (lost as ExportFidelity.Outcome.Lost).what
        )

        val kept = ExportFidelity.check(
            expected = ExportFidelity.Expected(hadAnimations = true, hadSkins = true),
            actual = ExportFidelity.Actual(animationCount = 4, skinCount = 2)
        )
        assertEquals(ExportFidelity.Outcome.Kept, kept)
    }

    @Test
    fun `flow 5 - nothing to expect is not a finding`() {
        // Eine statische Szene darf keine Verlustmeldung erzeugen — sonst
        // warnt die App bei jedem Wuerfel.
        assertEquals(
            ExportFidelity.Outcome.NothingToCheck,
            ExportFidelity.check(null, ExportFidelity.Actual(0, 0))
        )
    }

    @Test
    fun `flow 5 - rigged pose survives an export without animation`() {
        // Ein geriggtes Modell ohne Animation ist vollstaendig exportiert,
        // auch wenn animationCount 0 ist. Wer hier "Verlust" meldet, warnt
        // faelschlich.
        val outcome = ExportFidelity.check(
            expected = ExportFidelity.Expected(hadAnimations = false, hadSkins = true),
            actual = ExportFidelity.Actual(animationCount = 0, skinCount = 1)
        )
        assertEquals(ExportFidelity.Outcome.Kept, outcome)
    }

    // =====================================================================
    // Querschnitt: beide Sprachen, gleiche Ablaeufe
    // =====================================================================

    @Test
    fun `every user-facing flow reads in both languages`() {
        // Die App ist umschaltbar. Ein Ablauf, der nur auf Deutsch
        // funktioniert, ist ein halber Ablauf.
        val de = StringsDe
        val en = StringsEn

        val rigged = model(animations = 0, kind = "RIGGED_POSE_ONLY", skins = true, joints = 5)
        val deText = AnimationSummary.explanation(rigged, Labels(de))!!
        val enText = AnimationSummary.explanation(rigged, Labels(en))!!
        assertTrue("Deutsch nennt die Gelenke nicht: $deText", deText.contains("5"))
        assertTrue("Englisch nennt die Gelenke nicht: $enText", enText.contains("5"))

        assertTrue(de.saveFailedTooLarge.isNotBlank())
        assertTrue(en.saveFailedTooLarge.isNotBlank())
        assertTrue(de.saveFailedTooLarge != en.saveFailedTooLarge)
    }

    @Test
    fun `summary labels are independent of the language object`() {
        // AnimationSummary nimmt seine Texte als Parameter — damit ist die
        // Logik testbar, ohne die Sprachressourcen zu laden.
        val labels = Labels()
        val m = model(animations = 2, kind = "ANIMATED_RIG", skins = true)
        assertTrue(AnimationSummary.headline(m, labels).contains("2"))
        assertEquals("Rigging", labels.rigging)
    }

    @Test
    fun `empty library is not an error`() {
        // Der erste Start: keine Modelle. Das ist kein Fehlerfall, sondern
        // der Normalzustand.
        assertEquals(emptyList<ExtractedModelEntity>(), LibraryQuery.apply(emptyList(), "", false, SortMode.NEWEST))
        assertEquals(0L, LibraryQuery.totalSize(emptyList()))
    }

    /** Testfassung der Texte, die [AnimationSummary] braucht. */
    private class Labels(
        private val t: com.threed.app.ui.i18n.Strings = StringsDe
    ) : AnimationSummary.Labels {
        override fun animations(count: Int) = t.animationCountFmt(count)
        override val rigging = t.animationRigging
        override val riggedPoseOnly = t.animationRiggedPoseOnly
        override val blendshapesOnly = t.animationBlendshapesOnly
        override val static = t.animationStatic
        override val poseOnly = t.animationPoseOnly
        override fun poseOnlyWithJoints(joints: Int) = t.animationPoseOnlyJointsFmt(joints)
        override fun blendshapesCount(count: Int) = t.animationBlendshapesCountFmt(count)
        override val pathTranslation = t.animationPathTranslation
        override val pathRotation = t.animationPathRotation
        override val pathScale = t.animationPathScale
        override val pathWeights = t.animationPathWeights
        override val warnFixedMatrix = t.warnFixedMatrix
        override val warnEmptyChannels = t.warnEmptyChannels
        override fun warnEmptyChannelsCount(count: Int) = t.warnEmptyChannelsCount(count)
        override val warnSkinNoJoints = t.warnSkinNoJoints
        override val warnSkinMissingJoint = t.warnSkinMissingJoint
        override val warnSkinNoBindPose = t.warnSkinNoBindPose
        override val warnMissingTargetNode = t.warnMissingTargetNode
        override fun warnMissingTargetNodeCount(count: Int) =
            t.warnMissingTargetNodeCount(count)
    }
}
