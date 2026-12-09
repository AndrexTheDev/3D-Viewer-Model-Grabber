package com.threed.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mehrfachauswahl in der Bibliothek.
 *
 * Der Befund (Kapitel 110): `SelectionModel` ist reine Logik, hat sechs
 * Methoden mit dokumentierten Regeln — und keinen einzigen Test. Die
 * Compose-Huelle darueber war ebenso ungeprueft.
 *
 * Die Regeln klingen harmlos, sind es aber nicht: "alle auswaehlen" muss beim
 * zweiten Tipp zuruecknehmen, eine geloeschte ID darf nicht markiert bleiben,
 * und eine leere Trefferliste darf die bestehende Auswahl nicht loeschen.
 * Jede dieser drei Zeilen ist ein Einzeiler — und jede davon ist schon in
 * anderen Programmen falsch gewesen.
 */
class SelectionModelTest {

    private fun model(vararg ids: Long) = SelectionModel().apply { select(ids.toList()) }

    @Test
    fun `ohne Auswahl ist der Modus aus`() {
        val m = SelectionModel()
        assertFalse(m.active)
        assertEquals(0, m.count)
        assertTrue(m.ids.isEmpty())
    }

    @Test
    fun `ein Modell einschalten und wieder ausschalten`() {
        val m = SelectionModel()
        m.toggle(7)
        assertTrue(m.active)
        assertEquals(setOf(7L), m.ids)
        m.toggle(7)
        assertFalse("zweiter Tipp muss abschalten", m.active)
    }

    @Test
    fun `mehrere Modelle unabhaengig umschalten`() {
        val m = SelectionModel()
        m.toggle(1); m.toggle(2); m.toggle(3)
        assertEquals(setOf(1L, 2L, 3L), m.ids)
        m.toggle(2)
        assertEquals("nur die eine ID darf verschwinden", setOf(1L, 3L), m.ids)
    }

    @Test
    fun `select ersetzt die bisherige Auswahl`() {
        val m = model(1, 2)
        m.select(listOf(9))
        assertEquals(setOf(9L), m.ids)
    }

    @Test
    fun `auswahl ist immer eine Kopie, nie die hereingegebene Sammlung`() {
        // Der Grund steht im Klassenkommentar: Compose bemerkt eine Aenderung
        // nur an einer Neuzuweisung. Wuerde die hereingegebene Liste
        // weitergereicht, koennte ein Aufrufer sie spaeter veraendern und die
        // Auswahl mitziehen — ohne dass jemand es merkt.
        val quelle = mutableListOf(1L, 2L)
        val m = SelectionModel()
        m.select(quelle)
        quelle.add(3L)
        assertEquals("Auswahl darf sich nicht mitveraendern", setOf(1L, 2L), m.ids)
    }

    @Test
    fun `alle auswaehlen, zweiter Tipp hebt auf`() {
        val m = model(1)
        m.toggleAll(listOf(1, 2, 3))
        assertEquals(setOf(1L, 2L, 3L), m.ids)
        m.toggleAll(listOf(1, 2, 3))
        assertFalse("zweiter Tipp muss die Auswahl leeren", m.active)
    }

    @Test
    fun `alle auswaehlen bei leerer Trefferliste laesst die Auswahl stehen`() {
        // Ohne die Pruefung `if (target.isEmpty()) return` wuerde ein Tipp auf
        // "Alle auswaehlen" bei einer Suche ohne Treffer die bestehende
        // Auswahl loeschen — und der Nutzer saehe seine Auswahl verschwinden,
        // waehrend die Liste leer ist.
        val m = model(4, 5)
        m.toggleAll(emptyList())
        assertEquals(setOf(4L, 5L), m.ids)
    }

    @Test
    fun `alle auswaehlen waehlt nur die sichtbaren`() {
        // Die Suche filtert die Liste; "alle" heisst "alle sichtbaren".
        // Ein vorher markiertes, jetzt unsichtbares Modell faellt heraus.
        val m = model(1, 2, 3)
        m.toggleAll(listOf(2, 3, 4))
        assertEquals(setOf(2L, 3L, 4L), m.ids)
    }

    @Test
    fun `remove entfernt genau eine ID`() {
        val m = model(1, 2, 3)
        m.remove(2)
        assertEquals(setOf(1L, 3L), m.ids)
    }

    @Test
    fun `remove einer nicht gewaehlten ID aendert nichts`() {
        val m = model(1)
        m.remove(99)
        assertEquals(setOf(1L), m.ids)
    }

    @Test
    fun `retain wirft geloeschte IDs aus der Auswahl`() {
        val m = model(1, 2, 3)
        m.retain(listOf(2, 3))
        assertEquals(setOf(2L, 3L), m.ids)
    }

    @Test
    fun `retain bei leerer Bibliothek leert die Auswahl`() {
        // Nach "alle loeschen" ist nichts mehr da; eine Auswahl auf geloeschte
        // IDs waere unsichtbar, aber wirksam (Loeschen-Knopf ohne Ziel).
        val m = model(1, 2)
        m.retain(emptyList())
        assertFalse(m.active)
    }

    @Test
    fun `clear beendet den Modus`() {
        val m = model(1, 2)
        m.clear()
        assertFalse(m.active)
        assertTrue(m.ids.isEmpty())
    }

    @Test
    fun `contains fragt genau eine ID`() {
        val m = model(5)
        assertTrue(m.contains(5))
        assertFalse(m.contains(6))
    }
}
