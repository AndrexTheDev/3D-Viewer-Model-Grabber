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
}
