package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests fuer die Buchfuehrung der JS-Bruecke.
 *
 * Der Fehler, den diese Tests festhalten: `destroy()` setzte das Merkmal
 * "Bruecke haengt dran" nicht zurueck. Nach einer Drehung — Activity neu,
 * Sitzung dieselbe — bekam die frische WebView deshalb nie eine Bruecke.
 */
class BridgeGateTest {

    @Test
    fun `erster Aufbau haengt die Bruecke an`() {
        val gate = BridgeGate()
        var calls = 0
        assertTrue(gate.attach { calls++ })
        assertEquals(1, calls)
        assertTrue(gate.isAttached)
    }

    @Test
    fun `zweiter Aufruf auf derselben WebView haengt nicht doppelt an`() {
        // Ein zweiter addJavascriptInterface-Aufruf auf derselben Ansicht
        // liesse jede Meldung doppelt ankommen.
        val gate = BridgeGate()
        var calls = 0
        gate.attach { calls++ }
        assertFalse(gate.attach { calls++ })
        assertEquals(1, calls)
    }

    @Test
    fun `nach forget haengt der naechste Aufbau wieder an`() {
        // Der Dreh-Ablauf: WebView weg, neue WebView, Bruecke muss mit.
        val gate = BridgeGate()
        var calls = 0
        gate.attach { calls++ }
        gate.forget()                       // destroy() beim Activity-Ende
        assertFalse("Nach forget darf das Merkmal nicht mehr stehen", gate.isAttached)
        assertTrue(gate.attach { calls++ }) // obtain() + attachBridgeOnce
        assertEquals(2, calls)
    }

    @Test
    fun `zwei Drehungen hintereinander haengen jedes Mal an`() {
        // Gegenprobe gegen einen nur halb reparierten Ablauf: Wer forget()
        // nur beim ersten Mal aufruft, faellt hier durch.
        val gate = BridgeGate()
        var calls = 0
        repeat(2) {
            gate.attach { calls++ }
            gate.forget()
        }
        assertEquals(2, calls)
    }

    @Test
    fun `forget ohne vorheriges attach ist harmlos`() {
        // Release ohne je aufgebaute WebView — darf nicht werfen und nicht
        // "angehaengt" behaupten.
        val gate = BridgeGate()
        gate.forget()
        assertFalse(gate.isAttached)
    }

    @Test
    fun `ein fehlgeschlagenes Anhaengen gilt nicht als angehaengt`() {
        // Wichtig fuer den Zustand: Wenn addJavascriptInterface wirft, darf
        // das Merkmal nicht auf "dran" stehen — sonst bliebe die Seite fuer
        // immer stumm, ohne dass es je erneut versucht wird.
        val gate = BridgeGate()
        var threw = false
        try {
            gate.attach { threw = true; throw IllegalStateException("kaputt") }
        } catch (_: IllegalStateException) {
            // erwartet
        }
        assertTrue("Aktion wurde nicht ausgefuehrt", threw)
        assertFalse("Nach einem Fehler darf die Bruecke nicht als haengend gelten", gate.isAttached)
    }
}
