package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Tests fuer die Grenzpruefung beim Streamen.
 *
 * Der Fehler, den diese Tests festhalten: Einstellbares Groessenlimit greift
 * mitten in der Uebertragung, der Abbruch kam aber als
 * `IllegalStateException` an — also als "die Ursache ist unklar", obwohl die
 * App das Limit selbst kannte.
 */
class StreamCopyTest {

    private fun bytes(count: Int): ByteArrayInputStream =
        ByteArrayInputStream(ByteArray(count) { 7 })

    @Test
    fun `kopiert vollstaendig ohne Limit`() {
        val out = ByteArrayOutputStream()
        val total = StreamCopy.copy(bytes(200_000), out)
        assertEquals(200_000L, total)
        assertEquals(200_000, out.size())
    }

    @Test
    fun `Limit in Groesse der Datei ist noch erlaubt`() {
        // Grenzfall: genau maxBytes muss durchgehen. Ein `>=` an dieser
        // Stelle wuerde jede Datei ablehnen, die exakt dem Limit entspricht.
        val out = ByteArrayOutputStream()
        val total = StreamCopy.copy(bytes(1000), out, maxBytes = 1000)
        assertEquals(1000L, total)
    }

    @Test
    fun `ein Byte ueber dem Limit bricht ab und nennt das Limit`() {
        val out = ByteArrayOutputStream()
        try {
            StreamCopy.copy(bytes(1001), out, maxBytes = 1000)
            fail("Abbruch erwartet")
        } catch (e: SizeLimitExceeded) {
            assertEquals(1000L, e.maxBytes)
            assertEquals(0L, e.maxMegabytes) // 1000 Bytes = 0 volle MB
        }
    }

    @Test
    fun `Limit schlaegt mitten im Puffer zu, nicht erst am Ende`() {
        // Wichtig fuer den Speicher: Der Abbruch muss waehrend des Kopierens
        // passieren, nicht nachdem alles geschrieben wurde. Sonst waere das
        // Limit wirkungslos fuer den Geraetespeicher.
        val out = ByteArrayOutputStream()
        try {
            StreamCopy.copy(bytes(5_000_000), out, maxBytes = 100_000, bufferSize = 64 * 1024)
            fail("Abbruch erwartet")
        } catch (_: SizeLimitExceeded) {
            // 64 KiB + 64 KiB = 131072 > 100000 -> nach dem zweiten Puffer.
            assertTrue(
                "Es wurden nur ${out.size()} Bytes geschrieben",
                out.size() < 5_000_000
            )
        }
    }

    @Test
    fun `maxBytes null bedeutet unbegrenzt`() {
        val out = ByteArrayOutputStream()
        StreamCopy.copy(bytes(300_000), out, maxBytes = 0)
        assertEquals(300_000, out.size())
    }

    @Test
    fun `negatives Limit gilt ebenfalls als unbegrenzt`() {
        // Ein versehentlich negativer Wert darf nicht jede Uebertragung sofort
        // abbrechen — sonst laesst sich gar nichts mehr speichern.
        val out = ByteArrayOutputStream()
        StreamCopy.copy(bytes(5000), out, maxBytes = -1)
        assertEquals(5000, out.size())
    }

    @Test
    fun `Megabytes im Text sind die, die in den Einstellungen stehen`() {
        // 200 MB: derselbe Wert, den die Oberflaeche anzeigt.
        val e = SizeLimitExceeded(200L * 1024 * 1024)
        assertEquals(200L, e.maxMegabytes)
        assertTrue(e.message.orEmpty().contains("200"))
    }
}
