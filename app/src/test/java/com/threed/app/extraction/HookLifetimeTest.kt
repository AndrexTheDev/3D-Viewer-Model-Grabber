package com.threed.app.extraction

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 141: Die Injektion gilt fuer die aktuelle Seite — nicht fuer immer.
 *
 * Der Befund: `hooksInjectedForCurrentPage` wurde gesetzt, sobald
 * `shouldInterceptRequest` die Hooks in eine HTML-Antwort einsetzte, und nie
 * zurueckgesetzt. Nach der ersten injizierten Seite bekam keine folgende
 * Seite ohne Injektion mehr den Nachreich-Fallback in `onPageFinished` —
 * dort fehlten die Hooks komplett, und "Extrahieren" fand nichts.
 */
class HookLifetimeTest {

    @Test
    fun `eine frisch geladene Seite hat keine Injektion`() {
        val lage = HookLifetime()
        assertFalse(lage.isInjected)
        assertTrue("Ohne Injektion muss nachgereicht werden", lage.needsLateInjection(true))
    }

    @Test
    fun `nach der Injektion ist kein Nachreichen noetig`() {
        val lage = HookLifetime()
        lage.markInjected(true)
        assertTrue(lage.isInjected)
        assertFalse(lage.needsLateInjection(true))
    }

    @Test
    fun `eine neue Seite verwirft die Injektion der vorigen`() {
        // Genau dieser Aufruf fehlte. Ohne ihn blieb die Lage von Seite 1
        // fuer alle folgenden Seiten stehen.
        val lage = HookLifetime()
        lage.markInjected(true)
        lage.newPage()
        assertFalse(lage.isInjected)
        assertTrue(
            "Die neue Seite braucht den Fallback, auch wenn die vorige injiziert war",
            lage.needsLateInjection(true)
        )
    }

    @Test
    fun `der Ablauf aus dem Befund`() {
        // Seite 1: GET, injiziert. Seiten 2-4: POST, Weiterleitung und eine
        // Modellseite — alle ohne Injektion.
        val lage = HookLifetime()

        lage.newPage()
        lage.markInjected(true)
        assertFalse("Seite 1 ist versorgt", lage.needsLateInjection(true))

        for (seite in 2..4) {
            lage.newPage()
            // keine Injektion in dieser Antwort (POST/Redirect/Fehlercode)
            assertTrue(
                "Seite $seite muss nachgereicht werden",
                lage.needsLateInjection(true)
            )
        }
    }

    @Test
    fun `eine nicht platzierte Injektion gilt nicht`() {
        // HookPlacement kann eine Seite unveraendert zurueckgeben (Kapitel
        // 118). Dann stecken die Hooks NICHT in der Seite, und der Fallback
        // muss greifen — auch ohne Seitenwechsel.
        val lage = HookLifetime()
        lage.markInjected(false)
        assertFalse(lage.isInjected)
        assertTrue(lage.needsLateInjection(true))
    }

    @Test
    fun `abgeschaltete JS-Hooks werden nie nachgereicht`() {
        // Gegenprobe: Das Nachreichen haengt an der Einstellung, nicht nur an
        // der Lage. Sonst liefe hooks.js auf jeder Seite, auch wenn der
        // Nutzer die JS-Strategie abgeschaltet hat.
        val lage = HookLifetime()
        assertFalse(lage.needsLateInjection(false))
        lage.markInjected(true)
        lage.newPage()
        assertFalse(lage.needsLateInjection(false))
    }
}
