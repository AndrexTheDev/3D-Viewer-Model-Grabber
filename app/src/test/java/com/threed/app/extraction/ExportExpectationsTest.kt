package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Erwartungen (was die Seite hatte) muessen die passende jobId ueberleben —
 * und duerfen nicht ewig liegen bleiben.
 */
class ExportExpectationsTest {

    private val now = 1_000_000L

    @Test
    fun `registered expectation is returned and removed`() {
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = true, now = now)

        val taken = store.take("job1")
        assertEquals(ExportFidelity.Expected(true, true), taken)
        // Ein Export wird nur einmal geprueft.
        assertNull(store.take("job1"))
    }

    @Test
    fun `animation without skin is kept`() {
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = false, now = now)
        assertEquals(ExportFidelity.Expected(true, false), store.take("job1"))
    }

    @Test
    fun `skin without animation is kept`() {
        // Der Fall "starre Pose": Das Rigging muss erhalten bleiben, auch
        // wenn nichts laeuft.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = false, hadSkins = true, now = now)
        assertEquals(ExportFidelity.Expected(false, true), store.take("job1"))
    }

    @Test
    fun `nothing expected means no entry`() {
        val store = ExportExpectations()
        store.register("job1", hadAnimations = false, hadSkins = false, now = now)
        assertEquals(0, store.size())
        assertNull(store.take("job1"))
    }

    @Test
    fun `empty job id is ignored`() {
        val store = ExportExpectations()
        store.register("", hadAnimations = true, hadSkins = true, now = now)
        assertEquals(0, store.size())
    }

    @Test
    fun `second registration overwrites the first`() {
        // Bei einem erneuten Export derselben Seite zaehlt die neue Angabe.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = false, now = now)
        store.register("job1", hadAnimations = false, hadSkins = true, now = now)
        assertEquals(ExportFidelity.Expected(false, true), store.take("job1"))
    }

    @Test
    fun `expired entries are pruned`() {
        val store = ExportExpectations()
        store.register("a", hadAnimations = true, hadSkins = true, now = now)
        store.register("b", hadAnimations = true, hadSkins = true, now = now)

        // Vor der Frist bleibt alles stehen.
        assertEquals(0, store.prune(now + 1))
        assertEquals(2, store.size())

        // Genau bei der Frist gilt: abgelaufen.
        assertEquals(2, store.prune(now + ExportExpectations.TTL_MS))
        assertEquals(0, store.size())
    }

    @Test
    fun `pruning removes only really old entries`() {
        val store = ExportExpectations()
        store.register("old", hadAnimations = true, hadSkins = true, now = now - ExportExpectations.TTL_MS - 1)
        store.register("fresh", hadAnimations = true, hadSkins = false, now = now)

        assertEquals(1, store.prune(now))
        assertEquals(1, store.size())
        assertEquals(ExportFidelity.Expected(true, false), store.take("fresh"))
    }

    @Test
    fun `expired entry is not returned`() {
        // Wichtig fuer die Aussage: Nach Ablauf darf die Pruefung nicht so
        // tun, als haette sie etwas zu vergleichen.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = true, now = now)
        store.prune(now + ExportExpectations.TTL_MS + 1)
        assertNull(store.take("job1"))
    }

    @Test
    fun `prune on empty store is harmless`() {
        val store = ExportExpectations()
        assertEquals(0, store.prune(now))
    }

    @Test
    fun `taken expectation feeds the fidelity check`() {
        // Der Zweck der ganzen Klasse: Der Vergleich muss danach anschlagen.
        val store = ExportExpectations()
        store.register("job1", hadAnimations = true, hadSkins = true, now = now)
        val outcome = ExportFidelity.check(
            expected = store.take("job1"),
            actual = ExportFidelity.Actual(animationCount = 0, skinCount = 0)
        )
        assertTrue("Verlust nicht erkannt: $outcome", outcome is ExportFidelity.Outcome.Lost)
    }
}
