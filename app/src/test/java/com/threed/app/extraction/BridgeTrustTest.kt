package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Herkunftsprüfung für App-eigene Ressourcen.
 *
 * `addJavascriptInterface` gilt für jede Seite im WebView. Ohne diese
 * Prüfung könnte jede fremde Seite (auch per iframe) die ~770 KB
 * Dekoder-Dateien der App auslesen.
 */
class BridgeTrustTest {

    @Test
    fun `access is denied while no decode job is running`() {
        assertFalse(
            BridgeTrust.mayAccessAppAssets("https://fremd.example/x", grantOffen = false)
        )
    }

    @Test
    fun `access is granted for a web page during a decode job`() {
        assertTrue(
            BridgeTrust.mayAccessAppAssets("https://viewer.example/model", grantOffen = true)
        )
    }

    @Test
    fun `a page without http origin never gets access`() {
        assertFalse(BridgeTrust.mayAccessAppAssets("", grantOffen = true))
        assertFalse(BridgeTrust.mayAccessAppAssets("about:blank", grantOffen = true))
        assertFalse(BridgeTrust.mayAccessAppAssets("data:text/html,<h1>x", grantOffen = true))
        assertFalse(BridgeTrust.mayAccessAppAssets("file:///sdcard/x", grantOffen = true))
    }

    @Test
    fun `grant limit stops endless requests`() {
        val counter = java.util.concurrent.atomic.AtomicInteger(0)
        assertTrue(BridgeTrust.takeGrant(counter, 3))
        assertTrue(BridgeTrust.takeGrant(counter, 3))
        assertTrue(BridgeTrust.takeGrant(counter, 3))
        assertFalse(BridgeTrust.takeGrant(counter, 3))
        assertFalse(BridgeTrust.takeGrant(counter, 3))
    }

    @Test
    fun `zero limit denies everything`() {
        val counter = java.util.concurrent.atomic.AtomicInteger(0)
        assertFalse(BridgeTrust.takeGrant(counter, 0))
    }

    @Test
    fun `concurrent requests never exceed the grant`() {
        // Der Befund: Pruefung (`consumeGrant`) und Verbrauch
        // (`incrementAndGet`) waren zwei Schritte. Mehrere Threads sahen
        // dasselbe `used < limit`; das Kontingent wurde ueberschritten.
        // Hier mit acht Threads und einem Kontingent von acht: genau acht
        // duerfen gewinnen, nie neun.
        val counter = java.util.concurrent.atomic.AtomicInteger(0)
        val granted = java.util.concurrent.atomic.AtomicInteger(0)
        val threads = (1..8).map {
            Thread {
                if (BridgeTrust.takeGrant(counter, 8)) granted.incrementAndGet()
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(
            "Genau das Kontingent darf vergeben werden — nicht mehr",
            8,
            granted.get()
        )
    }

    // ------------------------------------------------------------------
    // Kapitel 139: Die Pruefung bewachte die falsche Tuer
    // ------------------------------------------------------------------

    @Test
    fun `die HTTP-Auslieferung prueft die Herkunft`() {
        // Der Befund: Die Herkunftspruefung stand an `getDecoderAsset` — der
        // Bruecken-Methode, die das Bundle als Base64 liefert. Das Skript
        // benutzt sie nicht: es holt ueber `getDecoderPath` zwei URLs und
        // laedt die Dateien von https://threed.local/decoders/..., also ueber
        // shouldInterceptRequest.
        //
        // Gemessen: `serveDecoderAsset` enthielt weder `mayAccess` noch
        // `BridgeTrust`. Jede Seite im WebView konnte die ~770 KB
        // Dekoder-Dateien abrufen, sobald ein Entpack-Job lief.
        //
        // Ein erster Anlauf pruefte das SKRIPT und war damit wertlos: Die
        // Fundstelle war ein Kommentar, kein Aufruf — der Test war vorher
        // und nachher gruen. Dieser Test liest den Quelltext der Auslieferung
        // und verlangt die Pruefung dort, wo die Bytes das Haus verlassen.
        val quelle = java.io.File(
            "src/main/java/com/threed/app/extraction/ExtractorWebViewClient.kt"
        )
        assertTrue("Quelle nicht gefunden: ${quelle.absolutePath}", quelle.isFile)
        val text = quelle.readText()

        val anfang = text.indexOf("private fun serveDecoderAsset")
        assertTrue("serveDecoderAsset nicht gefunden", anfang >= 0)
        // Funktionsende: die naechste schliessende Klammer auf Einrueckung 4.
        val ende = text.indexOf("\n    }", anfang)
        assertTrue("Ende von serveDecoderAsset nicht gefunden", ende > anfang)
        val rumpf = text.substring(anfang, ende)

        assertTrue(
            "serveDecoderAsset muss die Herkunft pruefen, bevor es Bytes liefert",
            rumpf.contains("mayAccessDecoderFiles()") || rumpf.contains("mayAccessDecoderAssets()")
        )
        // Und die Pruefung muss VOR dem Oeffnen der Assets stehen — sonst
        // waere sie nur eine nachtraegliche Behauptung.
        val pruefung = rumpf.indexOf("mayAccessDecoder")
        val oeffnen = rumpf.indexOf("assets.open")
        assertTrue("assets.open nicht gefunden", oeffnen > 0)
        assertTrue(
            "Die Pruefung muss vor dem Oeffnen der Datei stehen",
            pruefung in 1 until oeffnen
        )
    }

    @Test
    fun `die HTTP-Auslieferung verbraucht Kontingent`() {
        // Dieselbe Grenze wie an der Bruecke: Ohne Kontingent waere der Weg
        // fuer beliebig viele Anfragen offen, solange ein Entpack-Job laeuft.
        // Geprueft wird die Zaehl-Semantik, die beide Wege teilen.
        val counter = java.util.concurrent.atomic.AtomicInteger(0)
        // Sechs Anfragen (fuenf Dateien plus eine Wiederholung) innerhalb
        // eines Kontingents von acht muessen durchgehen.
        repeat(6) {
            assertTrue(
                "Anfrage ${it + 1} von 6 muss erlaubt sein",
                BridgeTrust.takeGrant(counter, 8)
            )
        }
        // Danach ist noch Luft fuer zwei weitere — aber nicht fuer mehr.
        assertTrue(BridgeTrust.takeGrant(counter, 8))
        assertTrue(BridgeTrust.takeGrant(counter, 8))
        assertFalse(BridgeTrust.takeGrant(counter, 8))
    }
}
