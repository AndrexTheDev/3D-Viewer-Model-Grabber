package com.threed.app.extraction

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 119: Nur ein Export zur Zeit.
 *
 * Der behobene Fehler ist nicht „doppelte Arbeit", sondern eine falsche
 * Meldung: Der WebGL-Recorder räumt seine Aufzeichnung nach dem ersten Export
 * auf. Die zweite, parallel gestartete Kette findet `no-buffers` vor und meldet
 * am Ende „Keine exportierbare Szene gefunden" — während das Modell gerade
 * erfolgreich gespeichert wurde.
 */
class ExportGateTest {

    @Test
    fun `der erste Export startet`() {
        val gate = ExportGate()
        assertEquals(ExportGate.Outcome.STARTED, gate.begin())
        assertTrue(gate.isRunning)
    }

    @Test
    fun `der zweite Export wird abgelehnt`() {
        // Der Kern: Ein zweiter Klick darf keine zweite Stufenkette starten.
        val gate = ExportGate()
        gate.begin()
        assertEquals(ExportGate.Outcome.ALREADY_RUNNING, gate.begin())
    }

    @Test
    fun `nach dem Ende geht es wieder`() {
        // Die Sperre darf den Knopf nicht dauerhaft lahmlegen. Das waere der
        // schlimmere Fehler als der, den sie behebt.
        val gate = ExportGate()
        gate.begin()
        gate.end()

        assertFalse(gate.isRunning)
        assertEquals(ExportGate.Outcome.STARTED, gate.begin())
    }

    @Test
    fun `zweimaliges Beenden schadet nicht`() {
        // Ein Fehlerpfad ruft end() moeglicherweise doppelt (Abbruch und
        // Rueckruf). Das darf die Sperre nicht in einen falschen Zustand
        // bringen.
        val gate = ExportGate()
        gate.begin()
        gate.end()
        gate.end()

        assertFalse(gate.isRunning)
    }

    @Test
    fun `von vielen Threads startet genau einer`() {
        // Die Bruecke darf aus mehreren Frames gleichzeitig kommen. Ohne
        // Synchronisation lesen zwei Threads denselben Stand (false), halten
        // ihn beide fuer frei und starten beide.
        //
        // Gezaehlt wird, wie viele Threads STARTED bekommen haben — genau
        // einer darf es sein. Der erste Versuch dieses Tests zaehlte nur
        // Durchlaeufe und behauptete am Ende `assertTrue(true)`; das haette
        // auch bei komplett fehlender Synchronisation bestanden.
        val threads = 8
        repeat(200) {
            val gate = ExportGate()
            val startBarrier = CountDownLatch(1)
            val fertig = CountDownLatch(threads)
            val gestartet = AtomicInteger(0)
            val pool = Executors.newFixedThreadPool(threads)
            repeat(threads) {
                pool.submit {
                    startBarrier.await(2, TimeUnit.SECONDS)
                    if (gate.begin() == ExportGate.Outcome.STARTED) {
                        gestartet.incrementAndGet()
                    }
                    fertig.countDown()
                }
            }
            startBarrier.countDown()
            assertTrue("Threads haengen", fertig.await(5, TimeUnit.SECONDS))
            pool.shutdown()
            assertEquals("mehr als ein Export gestartet", 1, gestartet.get())
        }
    }

    @Test
    fun `ein abgelehnter Aufruf laesst die Sperre stehen`() {
        // Wichtig: Der abgelehnte zweite Aufruf darf die Sperre nicht
        // aufheben — sonst wuerde sein end() den laufenden Export
        // freigeben.
        val gate = ExportGate()
        gate.begin()
        gate.begin() // abgelehnt
        assertTrue(gate.isRunning)
    }
}
