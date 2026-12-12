package com.threed.app.ui.detail

import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.extraction.AnimationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Die Aussage, die in der Detailansicht steht.
 *
 * Vorher: drei Zeilen — „Animationen 3", „Skins ja", „Morph Targets ja".
 * Die taeuschenste Kombination ist „0 Animationen / Skins ja": Sie liest
 * sich wie „geriggt" (also animiert), bedeutet aber eine starre Pose.
 */
class AnimationSummaryTest {

    private fun model(
        animations: Int? = null,
        kind: AnimationStatus.Kind = AnimationStatus.Kind.STATIC,
        skins: Boolean = false,
        joints: Int = 0,
        morph: Boolean = false,
        morphCount: Int = 0,
        paths: String? = null,
        duration: Double = 0.0,
        channels: Int = 0
    ) = ExtractedModelEntity(
        id = 1,
        name = "x",
        sourceUrl = "u",
        sourcePage = "p",
        format = "glb",
        extractionSource = "scene-export",
        sizeBytes = 1,
        filePath = "/f",
        animationCount = animations,
        hasSkins = skins,
        hasMorphTargets = morph,
        animationKind = kind.name,
        jointCount = joints,
        morphTargetCount = morphCount,
        animationPaths = paths,
        animationDurationSeconds = duration,
        animationChannelCount = channels
    )

    private val labels = object : AnimationSummary.Labels {
        override fun animations(count: Int) =
            if (count == 1) "1 Animation" else "$count Animationen"
        override val rigging = "Rigging"
        override val riggedPoseOnly = "Geriggt, aber nicht animiert (starre Pose)"
        override val blendshapesOnly = "Blendshapes ohne Animation"
        override val static = "Statisch"
        override val poseOnly = "geriggt ohne Animation"
        override fun poseOnlyWithJoints(joints: Int) = "geriggt ($joints Gelenke), keine Animation"
        override fun blendshapesCount(count: Int) = "$count Blendshapes"
        override val pathTranslation = "Position"
        override val pathRotation = "Rotation"
        override val pathScale = "Größe"
        override val pathWeights = "Gewichte"
        override val warnFixedMatrix = "feste Matrix auf animiertem Knoten"
        override val warnEmptyChannels = "Eine Animation ohne Kanäle"
        override fun warnEmptyChannelsCount(count: Int) = "$count Animationen ohne Kanäle"
        override val warnSkinNoJoints = "Skin ohne Gelenke"
        override val warnSkinMissingJoint = "Skin verweist auf fehlendes Gelenk"
        override val warnSkinNoBindPose = "Skin ohne Bind-Pose"
        override val warnMissingTargetNode = "Kanal ohne Zielknoten"
        override fun warnMissingTargetNodeCount(count: Int) = "$count Kanaele ohne Ziel"
    }

    @Test
    fun `static model is not interesting`() {
        assertFalse(AnimationSummary.isInteresting(model()))
    }

    @Test
    fun `animated rig is interesting`() {
        assertTrue(
            AnimationSummary.isInteresting(
                model(animations = 3, kind = AnimationStatus.Kind.ANIMATED_RIG, skins = true)
            )
        )
    }

    @Test
    fun `animated rig headline names both`() {
        val text = AnimationSummary.headline(
            model(animations = 3, kind = AnimationStatus.Kind.ANIMATED_RIG, skins = true),
            labels
        )
        assertTrue("Animation fehlt: $text", text.contains("3 Animationen"))
        assertTrue("Rigging fehlt: $text", text.contains("Rigging"))
    }

    @Test
    fun `single animation is singular`() {
        val text = AnimationSummary.headline(
            model(animations = 1, kind = AnimationStatus.Kind.ANIMATED_RIG, skins = true),
            labels
        )
        assertTrue("Singular falsch: $text", text.contains("1 Animation"))
    }

    @Test
    fun `rigged pose is not claimed as animated`() {
        // Der Kern der Sache: keine Zahl, sondern die Einschraenkung.
        val text = AnimationSummary.headline(
            model(animations = 0, kind = AnimationStatus.Kind.RIGGED_POSE_ONLY, skins = true),
            labels
        )
        assertTrue("Falsche Zusage: $text", text.contains("starre Pose"))
        assertFalse(text.contains("Animationen"))
    }

    @Test
    fun `rigged pose gets an explanation with joint count`() {
        val sentence = AnimationSummary.explanation(
            model(kind = AnimationStatus.Kind.RIGGED_POSE_ONLY, skins = true, joints = 24),
            labels
        )
        assertTrue("Gelenkzahl fehlt: $sentence", sentence!!.contains("24"))
    }

    @Test
    fun `blendshapes only gets an explanation`() {
        val sentence = AnimationSummary.explanation(
            model(kind = AnimationStatus.Kind.BLENDSHAPES_ONLY, morph = true, morphCount = 8),
            labels
        )
        assertTrue("Blendshape-Zahl fehlt: $sentence", sentence!!.contains("8"))
    }

    @Test
    fun `running model needs no explanation`() {
        assertNull(
            AnimationSummary.explanation(
                model(animations = 2, kind = AnimationStatus.Kind.ANIMATED_RIG, skins = true),
                labels
            )
        )
    }

    @Test
    fun `static model needs no explanation`() {
        assertNull(AnimationSummary.explanation(model(), labels))
    }

    @Test
    fun `unknown kind falls back to static`() {
        // Alte Datensaetze aus der Zeit vor diesen Feldern.
        val old = model().copy(animationKind = "GIBT_ES_NICHT")
        assertEquals(AnimationStatus.Kind.STATIC, AnimationSummary.kindOf(old))
    }

    @Test
    fun `duration is formatted with locale`() {
        val m = model(duration = 2.45)
        assertEquals("2.5 s", AnimationSummary.durationText(m, Locale.US))
        assertEquals("2,5 s", AnimationSummary.durationText(m, Locale.GERMANY))
    }

    @Test
    fun `unknown duration gives no text`() {
        assertNull(AnimationSummary.durationText(model(duration = 0.0), Locale.US))
    }

    @Test
    fun `paths are translated`() {
        val text = AnimationSummary.pathText(
            model(paths = "translation,rotation"), labels
        )
        assertEquals("Position, Rotation", text)
    }

    @Test
    fun `weights path is explained`() {
        // Im glTF heisst der Pfad "weights" — ohne Uebersetzung klingt das
        // nach nichts.
        assertEquals("Gewichte", AnimationSummary.pathText(model(paths = "weights"), labels))
    }

    @Test
    fun `unknown path is shown as is`() {
        assertEquals("custom", AnimationSummary.pathText(model(paths = "custom"), labels))
    }

    @Test
    fun `running rig can play`() {
        assertTrue(
            AnimationSummary.canPlay(
                model(animations = 3, kind = AnimationStatus.Kind.ANIMATED_RIG, skins = true)
            )
        )
    }

    @Test
    fun `rigged pose cannot play`() {
        // Ein Abspielknopf ohne Bewegung waere eine Luege.
        assertFalse(
            AnimationSummary.canPlay(
                model(animations = 0, kind = AnimationStatus.Kind.RIGGED_POSE_ONLY, skins = true)
            )
        )
    }

    @Test
    fun `blendshapes without animation cannot play`() {
        assertFalse(
            AnimationSummary.canPlay(
                model(animations = 0, kind = AnimationStatus.Kind.BLENDSHAPES_ONLY, morph = true)
            )
        )
    }

    @Test
    fun `object animation can play`() {
        assertTrue(
            AnimationSummary.canPlay(
                model(animations = 1, kind = AnimationStatus.Kind.ANIMATED_OBJECT)
            )
        )
    }

    @Test
    fun `static model cannot play`() {
        assertFalse(AnimationSummary.canPlay(model()))
    }

    @Test
    fun `no paths gives no text`() {
        assertNull(AnimationSummary.pathText(model(paths = null), labels))
        assertNull(AnimationSummary.pathText(model(paths = ""), labels))
    }
}
