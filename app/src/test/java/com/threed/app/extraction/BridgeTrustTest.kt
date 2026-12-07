package com.threed.app.extraction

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
        val limit = 3
        assertTrue(BridgeTrust.consumeGrant(0, limit))
        assertTrue(BridgeTrust.consumeGrant(1, limit))
        assertTrue(BridgeTrust.consumeGrant(2, limit))
        assertFalse(BridgeTrust.consumeGrant(3, limit))
        assertFalse(BridgeTrust.consumeGrant(99, limit))
    }

    @Test
    fun `zero limit denies everything`() {
        assertFalse(BridgeTrust.consumeGrant(0, 0))
    }
}
