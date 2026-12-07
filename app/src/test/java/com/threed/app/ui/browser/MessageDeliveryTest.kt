package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Zustellung von Rueckmeldungen an die Snackbar.
 *
 * Der Fehler, der das noetig machte: Bei zwei gleichen Fehlern hintereinander
 * (etwa "Entpacken fehlgeschlagen" bei zwei Modellen) blieb der Text gleich,
 * der `LaunchedEffect` lief nicht, und die zweite Meldung erschien nie.
 * Gefaehrlich wird das, wenn eine ganze Serie scheitert: man sieht einen
 * Fehler und glaubt, es sei einer.
 */
class MessageDeliveryTest {

    @Test
    fun `empty list shows nothing`() {
        assertNull(MessageDelivery().next(emptyList(), 0))
    }

    @Test
    fun `first message is shown`() {
        val d = MessageDelivery()
        assertEquals("gespeichert", d.next(listOf("gespeichert"), 1))
    }

    @Test
    fun `same state shows nothing again`() {
        val d = MessageDelivery()
        d.next(listOf("gespeichert"), 1)
        // Recomposition mit gleichem Stand darf nichts erneut anzeigen.
        assertNull(d.next(listOf("gespeichert"), 1))
    }

    @Test
    fun `new text is shown`() {
        val d = MessageDelivery()
        d.next(listOf("gespeichert"), 1)
        assertEquals("Fehler", d.next(listOf("gespeichert", "Fehler"), 2))
    }

    @Test
    fun `repeated text with higher count is shown again`() {
        // Der eigentliche Fehler: gleicher Text, aber ein neues Ereignis.
        val d = MessageDelivery()
        d.next(listOf("Entpacken fehlgeschlagen"), 1)
        assertEquals(
            "Entpacken fehlgeschlagen",
            d.next(listOf("Entpacken fehlgeschlagen"), 2)
        )
    }

    @Test
    fun `three identical errors are shown three times`() {
        val d = MessageDelivery()
        val shown = (1..3).map { d.next(listOf("Fehler"), it) }
        assertEquals(listOf("Fehler", "Fehler", "Fehler"), shown)
    }

    @Test
    fun `list trimmed to last five still detects new events`() {
        // Die Bruecke kuerzt auf die letzten fuenf. Ein sechster gleicher
        // Text muss trotzdem als neu erkannt werden — der Zaehler traegt
        // die Information, nicht die Liste.
        val d = MessageDelivery()
        d.next(List(5) { "Fehler" }, 5)
        assertEquals("Fehler", d.next(List(5) { "Fehler" }, 6))
    }

    @Test
    fun `reset allows the same message again`() {
        val d = MessageDelivery()
        d.next(listOf("gespeichert"), 1)
        d.reset()
        assertEquals("gespeichert", d.next(listOf("gespeichert"), 1))
    }

    @Test
    fun `different text at same count is shown`() {
        val d = MessageDelivery()
        d.next(listOf("a"), 1)
        assertEquals("b", d.next(listOf("b"), 1))
    }
}
