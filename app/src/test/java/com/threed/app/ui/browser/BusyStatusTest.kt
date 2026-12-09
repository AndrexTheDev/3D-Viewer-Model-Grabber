package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zustandsregeln fuer die Anzeige laufender Vorgaenge.
 *
 * Der Anlass: Die Rueckmeldung beim Entpacken lief ueber eine Snackbar, die
 * nach vier Sekunden verschwindet — der Vorgang dauert bis zu drei Minuten.
 */
class BusyStatusTest {

    private fun state(elapsed: Long) = BusyStatus.State(
        kind = BusyStatus.Kind.UNPACKING,
        label = "Modell wird gespeichert",
        elapsedMs = elapsed
    )

    @Test
    fun `fresh state is not slow`() {
        assertFalse(state(0).isSlow)
    }

    @Test
    fun `short wait is not slow`() {
        assertFalse(state(5_000).isSlow)
    }

    @Test
    fun `just below the threshold is not slow`() {
        assertFalse(state(BusyStatus.DEFAULT_SLOW_AFTER_MS - 1).isSlow)
    }

    @Test
    fun `at the threshold it is slow`() {
        assertTrue(state(BusyStatus.DEFAULT_SLOW_AFTER_MS).isSlow)
    }

    @Test
    fun `well past the threshold is slow`() {
        assertTrue(state(120_000).isSlow)
    }

    @Test
    fun `threshold is long enough to not nag`() {
        // Unter 10 Sekunden waere der Hinweis Unruhe statt Hilfe.
        assertTrue(BusyStatus.DEFAULT_SLOW_AFTER_MS >= 10_000)
    }

    @Test
    fun `nothing claims to be cancellable without a way to cancel`() {
        // Kapitel 124: Hier stand "Entpacken und Export ja, Speichern nein" —
        // und keine Stelle fragte danach. `BusyBanner` hat keinen Knopf, der
        // Bildschirm keine Aktion. Die Antwort war getestet, dokumentiert und
        // tot. Eine Zusage ohne Weg ist schlimmer als keine.
        BusyStatus.Kind.values().forEach { kind ->
            assertFalse(
                "$kind behauptet, abbrechbar zu sein — es gibt aber keinen Weg",
                BusyStatus.canCancel(kind)
            )
        }
    }

    @Test
    fun `the pessimistic answer is the same for every kind`() {
        // Gegenprobe: Die Antwort darf nicht je Art schwanken, solange es
        // keinen Weg gibt. Sobald einer existiert, gehoert hier eine echte
        // Unterscheidung hin — dann aber mit Aufrufstelle.
        val answers = BusyStatus.Kind.values().map { BusyStatus.canCancel(it) }.toSet()
        assertEquals(setOf(false), answers)
    }

    @Test
    fun `unpacking gets a longer patience than saving`() {
        // Der Befund: Fuer jeden Vorgang galt die 20-Sekunden-Schwelle —
        // auch fuer das Entpacken mit 180-Sekunden-Zeitlimit. Nach 20 s stand
        // dort "dauert laenger als ueblich", bei einem voelligen
        // Normalablauf. Ein Hinweis, der immer kommt, informiert nicht.
        assertTrue(
            "Entpacken muss geduldiger sein als Speichern",
            BusyStatus.slowAfterMs(BusyStatus.Kind.UNPACKING) >
                BusyStatus.slowAfterMs(BusyStatus.Kind.SAVING)
        )
    }

    @Test
    fun `unpacking patience stays inside the decode time limit`() {
        // DECODE_TIMEOUT_MS ist 180 s. Die Schwelle muss darunter liegen —
        // sonst kaeme der Hinweis erst, wenn der Vorgang schon abgebrochen
        // wurde, und waere nie zu sehen.
        val decodeTimeoutMs = 180_000L
        assertTrue(
            "Schwelle liegt nicht vor dem Zeitlimit",
            BusyStatus.slowAfterMs(BusyStatus.Kind.UNPACKING) < decodeTimeoutMs
        )
    }

    @Test
    fun `saving keeps the short threshold`() {
        // Ein Download mit 120-Sekunden-Limit ist nach 20 Sekunden wirklich
        // langsam — hier bleibt die strenge Schwelle richtig.
        assertEquals(20_000L, BusyStatus.slowAfterMs(BusyStatus.Kind.SAVING))
    }

    @Test
    fun `a state built without a threshold uses the default, not the kind`() {
        // Der Konstruktor kennt die Art nicht und kann sie nicht ableiten.
        // Das ist Absicht: Wer die Art setzt, muss die Schwelle mitgeben —
        // sonst faellt er still auf 20 s zurueck. Der Test haelt fest, dass
        // der Standard eben der Standard ist und nicht heimlich je Art
        // verschieden.
        assertEquals(BusyStatus.DEFAULT_SLOW_AFTER_MS, state(0).slowAfterMs)
    }

    @Test
    fun `seconds are shown whole`() {
        assertEquals("0 s", secondsOf(0))
        assertEquals("1 s", secondsOf(1_400))
        assertEquals("12 s", secondsOf(12_000))
        assertEquals("59 s", secondsOf(59_999))
    }

    @Test
    fun `elapsed time keeps increasing the display`() {
        // Simuliert den Sekundentakt: gleiche Anzeigeform, anderer Wert.
        val first = secondsOf(3_000)
        val later = secondsOf(63_000)
        assertTrue("Anzeige muss sich aendern: $first vs $later", first != later)
    }

    @Test
    fun `default state carries the slow threshold`() {
        assertEquals(BusyStatus.DEFAULT_SLOW_AFTER_MS, state(0).slowAfterMs)
    }
}
