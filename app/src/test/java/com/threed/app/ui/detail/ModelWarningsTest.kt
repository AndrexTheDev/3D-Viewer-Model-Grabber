package com.threed.app.ui.detail

import com.threed.app.data.db.ExtractedModelEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Auffaelligkeiten eines Modells in der Detailansicht.
 *
 * Sie wurden berechnet (`AnimationInfo`), durchgereicht (`AnimationStatus`)
 * und dann nie gelesen. Wer ein Modell mit einem Skin ohne Gelenke vor sich
 * hatte, sah "3 Animationen" und suchte den Fehler bei der App — obwohl er
 * in der Quelldatei liegt.
 */
class ModelWarningsTest {

    private fun model(warnings: String?) = ExtractedModelEntity(
        name = "Test",
        sourceUrl = "https://a.test/m.glb",
        sourcePage = "https://a.test",
        format = "glb",
        extractionSource = "network",
        sizeBytes = 10,
        filePath = "/tmp/m.glb",
        animationWarnings = warnings
    )

    private val labels = object : AnimationSummary.Labels {
        override fun animations(count: Int) = "$count Animationen"
        override val rigging = "Rigging"
        override val riggedPoseOnly = "starre Pose"
        override val blendshapesOnly = "Blendshapes"
        override val static = "Statisch"
        override val poseOnly = "nur Pose"
        override fun poseOnlyWithJoints(joints: Int) = "$joints Gelenke"
        override fun blendshapesCount(count: Int) = "$count Blendshapes"
        override val pathTranslation = "Position"
        override val pathRotation = "Rotation"
        override val pathScale = "Groesse"
        override val pathWeights = "Gewichte"
        override val warnFixedMatrix = "feste Matrix"
        override val warnEmptyChannels = "eine Animation ohne Kanaele"
        override fun warnEmptyChannelsCount(count: Int) = "$count ohne Kanaele"
        override val warnSkinNoJoints = "Skin ohne Gelenke"
        override val warnSkinMissingJoint = "fehlendes Gelenk"
        override val warnSkinNoBindPose = "keine Bind-Pose"
    }

    @Test
    fun `no warnings means no section`() {
        assertEquals(emptyList<String>(), AnimationSummary.warnings(model(null), labels))
        assertEquals(emptyList<String>(), AnimationSummary.warnings(model(""), labels))
    }

    @Test
    fun `known keys become readable text`() {
        val result = AnimationSummary.warnings(
            model("warn:skin-no-joints;warn:skin-no-bindpose"),
            labels
        )
        assertEquals(listOf("Skin ohne Gelenke", "keine Bind-Pose"), result)
    }

    @Test
    fun `empty channel warnings carry their count`() {
        val one = AnimationSummary.warnings(model("1|warn:empty-channels"), labels)
        assertEquals(listOf("eine Animation ohne Kanaele"), one)

        val three = AnimationSummary.warnings(model("3|warn:empty-channels"), labels)
        assertEquals(listOf("3 ohne Kanaele"), three)
    }

    @Test
    fun `unknown keys are shown instead of swallowed`() {
        // Eine spaetere Version der Auswertung koennte eine neue Kennung
        // liefern. Sie zu verschweigen waere schlimmer als sie roh zu zeigen.
        val result = AnimationSummary.warnings(model("warn:etwas-neues"), labels)
        assertEquals(listOf("warn:etwas-neues"), result)
    }

    @Test
    fun `broken storage does not break the screen`() {
        // Die Kennungen liegen als Text in der Datenbank. Ein Wert, der nicht
        // dem erwarteten Muster folgt, darf die Detailansicht nicht kippen.
        assertEquals(emptyList<String>(), AnimationSummary.warnings(model(";;;"), labels))
        val result = AnimationSummary.warnings(model("kein-muster"), labels)
        assertEquals(listOf("kein-muster"), result)
    }

    @Test
    fun `all keys from the analyzer are covered`() {
        // Gegenprobe gegen die Quelle: Jede Kennung, die AnimationInfo
        // erzeugen kann, muss hier einen Text bekommen.
        val keys = listOf(
            com.threed.app.extraction.AnimationInfoKeys.FIXED_MATRIX,
            com.threed.app.extraction.AnimationInfoKeys.SKIN_NO_JOINTS,
            com.threed.app.extraction.AnimationInfoKeys.SKIN_MISSING_JOINT,
            com.threed.app.extraction.AnimationInfoKeys.SKIN_NO_BIND_POSE
        )
        keys.forEach { key ->
            val text = AnimationSummary.warnings(model(key), labels)
            assertEquals("$key wurde nicht uebersetzt", 1, text.size)
            assertTrue("$key ergab keinen Text", text.first().isNotBlank())
            assertTrue("$key blieb roh", !text.first().startsWith("warn:"))
        }
    }
}
