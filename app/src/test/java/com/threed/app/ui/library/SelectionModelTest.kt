package com.threed.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mehrfachauswahl in der Bibliothek (reine Logik).
 *
 * Die Regeln klingen banal, sind aber die Stellen, an denen eine Auswahl
 * im Alltag kaputtgeht: gelöschte Modelle bleiben markiert, „alle
 * auswählen" schaltet nicht zurück, und nach einem Löschvorgang steht die
 * Auswahl noch auf Elementen, die es nicht mehr gibt.
 */
class SelectionModelTest {

    private fun state() = SelectionModel()

    @Test
    fun `starts empty and inactive`() {
        val s = state()
        assertFalse(s.active)
        assertEquals(0, s.count)
        assertTrue(s.ids.isEmpty())
    }

    @Test
    fun `toggle adds and removes`() {
        val s = state()
        s.toggle(7)
        assertTrue(s.contains(7))
        assertTrue(s.active)
        s.toggle(7)
        assertFalse(s.contains(7))
        assertFalse(s.active)
    }

    @Test
    fun `toggle keeps other entries`() {
        val s = state()
        s.toggle(1)
        s.toggle(2)
        s.toggle(1)
        assertEquals(setOf(2L), s.ids)
    }

    @Test
    fun `select replaces the previous selection`() {
        val s = state()
        s.select(listOf(1, 2, 3))
        s.select(listOf(9))
        assertEquals(setOf(9L), s.ids)
    }

    @Test
    fun `select ignores duplicates`() {
        val s = state()
        s.select(listOf(1, 1, 2, 2))
        assertEquals(2, s.count)
    }

    @Test
    fun `toggleAll selects everything visible`() {
        val s = state()
        s.toggleAll(listOf(1, 2, 3))
        assertEquals(setOf(1L, 2L, 3L), s.ids)
    }

    @Test
    fun `toggleAll clears when everything is already selected`() {
        val s = state()
        s.toggleAll(listOf(1, 2))
        s.toggleAll(listOf(1, 2))
        assertFalse(s.active)
    }

    @Test
    fun `toggleAll selects the rest when only some are selected`() {
        val s = state()
        s.toggle(1)
        s.toggleAll(listOf(1, 2, 3))
        assertEquals(setOf(1L, 2L, 3L), s.ids)
    }

    @Test
    fun `toggleAll on an empty list does nothing`() {
        val s = state()
        s.toggle(5)
        s.toggleAll(emptyList())
        assertEquals(setOf(5L), s.ids)
    }

    @Test
    fun `remove drops a single id`() {
        val s = state()
        s.select(listOf(1, 2))
        s.remove(1)
        assertEquals(setOf(2L), s.ids)
    }

    @Test
    fun `remove of an unknown id is harmless`() {
        val s = state()
        s.select(listOf(1))
        s.remove(99)
        assertEquals(setOf(1L), s.ids)
    }

    @Test
    fun `retain drops ids that no longer exist`() {
        val s = state()
        s.select(listOf(1, 2, 3))
        s.retain(listOf(2, 3, 4))
        assertEquals(setOf(2L, 3L), s.ids)
    }

    @Test
    fun `retain with nothing left ends the selection mode`() {
        val s = state()
        s.select(listOf(1, 2))
        s.retain(emptyList())
        assertFalse("Auswahlmodus muss enden", s.active)
    }

    @Test
    fun `clear empties everything`() {
        val s = state()
        s.select(listOf(1, 2, 3))
        s.clear()
        assertTrue(s.ids.isEmpty())
    }

    @Test
    fun `ids is a stable copy`() {
        // Ein „alle auswählen" darf nicht dadurch kaputtgehen, dass der
        // Aufrufer seine Liste danach ändert.
        val s = state()
        val source = mutableListOf(1L, 2L)
        s.select(source)
        source.add(3L)
        assertEquals(setOf(1L, 2L), s.ids)
    }
}
