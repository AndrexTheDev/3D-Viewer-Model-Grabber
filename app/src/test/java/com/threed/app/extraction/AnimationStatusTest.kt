package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Zustand, der die Frage beantwortet: „Laeuft das Modell?"
 *
 * Die drei Zahlen nebeneinander taten das nicht. Besonders die Zeile
 * „Skins: ja" bei 0 Animationen las sich wie „animiert", war aber eine
 * starre Pose.
 */
class AnimationStatusTest {

    private fun info(
        animations: Int = 0,
        channels: Int = 0,
        skins: Int = 0,
        morph: Boolean = false
    ) = AnimationInfo.Result(
        animationCount = animations,
        channelCount = channels,
        skinCount = skins,
        hasMorphTargets = morph
    )

    private fun kind(animations: Int = 0, channels: Int = 0, skins: Int = 0, morph: Boolean = false) =
        AnimationStatus.of(info(animations, channels, skins, morph)).kind

    @Test
    fun `nothing at all is static`() {
        assertEquals(AnimationStatus.Kind.STATIC, kind())
    }

    @Test
    fun `rig with animation runs`() {
        assertEquals(
            AnimationStatus.Kind.ANIMATED_RIG,
            kind(animations = 3, channels = 12, skins = 1)
        )
    }

    @Test
    fun `rig without animation is a frozen pose`() {
        // Der gefaehrliche Fall: sieht wie ein Fehler aus, ist keiner.
        assertEquals(
            AnimationStatus.Kind.RIGGED_POSE_ONLY,
            kind(animations = 0, skins = 1)
        )
    }

    @Test
    fun `animation without skin is an object animation`() {
        assertEquals(
            AnimationStatus.Kind.ANIMATED_OBJECT,
            kind(animations = 1, channels = 2)
        )
    }

    @Test
    fun `blendshapes without animation are still useful`() {
        assertEquals(AnimationStatus.Kind.BLENDSHAPES_ONLY, kind(morph = true))
    }

    @Test
    fun `blendshapes with animation run`() {
        assertEquals(
            AnimationStatus.Kind.ANIMATED_OBJECT,
            kind(animations = 1, channels = 4, morph = true)
        )
    }

    @Test
    fun `animation entry without channels does not count as animated`() {
        // Der Kern: Eintrag vorhanden, aber wirkungslos.
        assertEquals(
            AnimationStatus.Kind.RIGGED_POSE_ONLY,
            kind(animations = 2, channels = 0, skins = 1)
        )
    }

    @Test
    fun `rig without animation needs an explanation`() {
        // Ohne Satz dazu denkt der Nutzer, der Export sei kaputt.
        val status = AnimationStatus.of(info(skins = 1))
        assertTrue(AnimationStatus.needsExplanation(status))
        assertFalse(AnimationStatus.canPlay(status))
    }

    @Test
    fun `blendshapes without animation need an explanation`() {
        val status = AnimationStatus.of(info(morph = true))
        assertTrue(AnimationStatus.needsExplanation(status))
    }

    @Test
    fun `running rig needs no explanation and can play`() {
        val status = AnimationStatus.of(info(animations = 2, channels = 6, skins = 1))
        assertFalse(AnimationStatus.needsExplanation(status))
        assertTrue(AnimationStatus.canPlay(status))
        assertTrue(status.isAnimated)
    }

    @Test
    fun `static model needs no explanation`() {
        val status = AnimationStatus.of(info())
        assertFalse("Statisch ist kein Sonderfall", AnimationStatus.needsExplanation(status))
        assertFalse(AnimationStatus.canPlay(status))
    }

    @Test
    fun `status keeps the numbers`() {
        val status = AnimationStatus.of(info(animations = 4, channels = 9, skins = 2, morph = true))
        assertEquals(4, status.animationCount)
        assertEquals(2, status.skinCount)
        assertTrue(status.hasMorphTargets)
    }

    @Test
    fun `warnings are passed through`() {
        val withWarnings = AnimationInfo.Result(
            animationCount = 1,
            channelCount = 1,
            warnings = listOf("Animierter Knoten hat eine feste Matrix statt TRS")
        )
        val status = AnimationStatus.of(withWarnings)
        assertEquals(1, status.warnings.size)
    }
}
