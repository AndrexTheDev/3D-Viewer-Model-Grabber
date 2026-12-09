package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 116: Ladefehler in Faellen statt in Fachjargon.
 *
 * Android-Typen sind im Unit-Test nicht instanziierbar; geprueft wird deshalb
 * die Zuordnung — das ist genau die Stelle, an der ein Fehler entstehen kann.
 */
class LoadFailureTest {

    @Test
    fun `jeder bekannte Fehlercode landet in seinem Fall`() {
        // Ein vertauschter Name faellt beim Kompilieren auf, eine fehlende
        // Zeile nicht — deshalb jeder Fall einzeln.
        assertEquals(
            "ERROR_HOST_LOOKUP",
            LoadFailure.HOST_NOT_FOUND,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_HOST_LOOKUP)
        )
        assertEquals(
            "ERROR_CONNECT",
            LoadFailure.CONNECTION,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_CONNECT)
        )
        assertEquals(
            "ERROR_IO",
            LoadFailure.CONNECTION,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_IO)
        )
        assertEquals(
            "ERROR_TIMEOUT",
            LoadFailure.TIMEOUT,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_TIMEOUT)
        )
        assertEquals(
            "ERROR_BAD_URL",
            LoadFailure.BAD_URL,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_BAD_URL)
        )
        assertEquals(
            "ERROR_UNSUPPORTED_SCHEME",
            LoadFailure.UNSUPPORTED_SCHEME,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_UNSUPPORTED_SCHEME)
        )
        assertEquals(
            "ERROR_REDIRECT_LOOP",
            LoadFailure.REDIRECT_LOOP,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_REDIRECT_LOOP)
        )
        assertEquals(
            "ERROR_AUTHENTICATION",
            LoadFailure.AUTHENTICATION,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_AUTHENTICATION)
        )
        assertEquals(
            "ERROR_PROXY_AUTHENTICATION",
            LoadFailure.AUTHENTICATION,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_PROXY_AUTHENTICATION)
        )
        assertEquals(
            "ERROR_TOO_MANY_REQUESTS",
            LoadFailure.TOO_MANY_REQUESTS,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_TOO_MANY_REQUESTS)
        )
    }

    @Test
    fun `unbekannte Codes bleiben UNKNOWN statt geraten`() {
        // ERROR_UNKNOWN heisst bei der WebView "alles andere". Einen Fall zu
        // erfinden hiesse, dem Nutzer einen falschen Rat zu geben.
        assertEquals(
            LoadFailure.UNKNOWN,
            LoadFailure.fromErrorCode(android.webkit.WebViewClient.ERROR_UNKNOWN)
        )
        assertEquals(LoadFailure.UNKNOWN, LoadFailure.fromErrorCode(-99))
        assertEquals(LoadFailure.UNKNOWN, LoadFailure.fromErrorCode(0))
    }

    @Test
    fun `ohne Netz wird aus Namensfehler ein Verbindungsfehler`() {
        // Im Flugmodus meldet die WebView ERROR_HOST_LOOKUP — genau wie bei
        // einem Tippfehler in der Adresse. Der Rat "prüfe die Schreibweise"
        // waere dann irrefuehrend.
        assertEquals(
            LoadFailure.OFFLINE,
            LoadFailure.refine(LoadFailure.HOST_NOT_FOUND, hasNetwork = false)
        )
        assertEquals(
            LoadFailure.OFFLINE,
            LoadFailure.refine(LoadFailure.CONNECTION, hasNetwork = false)
        )
    }

    @Test
    fun `mit Netz bleibt der Fall unveraendert`() {
        // Gegenprobe: Ohne diese Regel wuerde jeder Namensfehler zu "kein
        // Internet" — und der Nutzer suchte den Fehler beim WLAN.
        assertEquals(
            LoadFailure.HOST_NOT_FOUND,
            LoadFailure.refine(LoadFailure.HOST_NOT_FOUND, hasNetwork = true)
        )
        assertEquals(
            LoadFailure.TIMEOUT,
            LoadFailure.refine(LoadFailure.TIMEOUT, hasNetwork = false)
        )
    }

    @Test
    fun `jeder Fall hat einen eigenen Text in beiden Sprachen`() {
        // Ein Fall ohne Text waere ein leerer Hinweis. Zwei Faelle mit
        // demselben Text waeren ein Fall zu viel.
        val de = listOf(
            com.threed.app.ui.i18n.StringsDe.loadFailureOffline(),
            com.threed.app.ui.i18n.StringsDe.loadFailureHostNotFound(),
            com.threed.app.ui.i18n.StringsDe.loadFailureConnection(),
            com.threed.app.ui.i18n.StringsDe.loadFailureTimeout(),
            com.threed.app.ui.i18n.StringsDe.loadFailureBadUrl(),
            com.threed.app.ui.i18n.StringsDe.loadFailureUnsupportedScheme(),
            com.threed.app.ui.i18n.StringsDe.loadFailureRedirectLoop(),
            com.threed.app.ui.i18n.StringsDe.loadFailureAuthentication(),
            com.threed.app.ui.i18n.StringsDe.loadFailureTooManyRequests()
        )
        assertEquals("9 Faelle, 9 Texte", 9, de.size)
        assertEquals("zwei Faelle mit demselben Text", de.size, de.toSet().size)
        assertTrue("leerer Text dabei", de.none { it.isBlank() })
        val en = listOf(
            com.threed.app.ui.i18n.StringsEn.loadFailureOffline(),
            com.threed.app.ui.i18n.StringsEn.loadFailureHostNotFound(),
            com.threed.app.ui.i18n.StringsEn.loadFailureConnection(),
            com.threed.app.ui.i18n.StringsEn.loadFailureTimeout(),
            com.threed.app.ui.i18n.StringsEn.loadFailureBadUrl(),
            com.threed.app.ui.i18n.StringsEn.loadFailureUnsupportedScheme(),
            com.threed.app.ui.i18n.StringsEn.loadFailureRedirectLoop(),
            com.threed.app.ui.i18n.StringsEn.loadFailureAuthentication(),
            com.threed.app.ui.i18n.StringsEn.loadFailureTooManyRequests()
        )
        assertEquals("zwei Sprachen, ein Text", de.size, en.toSet().size)
        // Jeder Fall muss sich in den Sprachen unterscheiden — sonst fehlt
        // eine Uebersetzung.
        de.indices.forEach { i ->
            assertNotEquals("Fall $i ist in beiden Sprachen gleich", de[i], en[i])
        }
    }

    @Test
    fun `kein Text enthaelt Fachjargon oder Fehlercodes`() {
        // Der ganze Punkt des Kapitels: "net::ERR_NAME_NOT_RESOLVED" darf
        // nicht mehr beim Nutzer landen.
        val alle = listOf(
            com.threed.app.ui.i18n.StringsDe.loadFailureOffline(),
            com.threed.app.ui.i18n.StringsDe.loadFailureHostNotFound(),
            com.threed.app.ui.i18n.StringsDe.loadFailureConnection(),
            com.threed.app.ui.i18n.StringsDe.loadFailureTimeout(),
            com.threed.app.ui.i18n.StringsDe.loadFailureBadUrl(),
            com.threed.app.ui.i18n.StringsDe.loadFailureUnsupportedScheme(),
            com.threed.app.ui.i18n.StringsDe.loadFailureRedirectLoop(),
            com.threed.app.ui.i18n.StringsDe.loadFailureAuthentication(),
            com.threed.app.ui.i18n.StringsDe.loadFailureTooManyRequests(),
            com.threed.app.ui.i18n.StringsEn.loadFailureOffline(),
            com.threed.app.ui.i18n.StringsEn.loadFailureConnection(),
            com.threed.app.ui.i18n.StringsEn.loadFailureTimeout()
        )
        alle.forEach { text ->
            assertTrue("ERR_ im Text: $text", !text.contains("ERR_"))
            assertTrue("net:: im Text: $text", !text.contains("net::"))
            assertTrue("ERROR_ im Text: $text", !text.contains("ERROR_"))
            assertTrue("leerer Text", text.isNotBlank())
        }
    }

    @Test
    fun `ein bekannter Fall versteckt das rohe Detail`() {
        // Sonst stuende der Jargon trotzdem in der Meldung, nur eingerahmt.
        val text = com.threed.app.ui.i18n.BridgeMessages.text(
            com.threed.app.ui.i18n.BridgeMessages.Kind.LOAD_FAILURE,
            "OFFLINE|net::ERR_INTERNET_DISCONNECTED",
            com.threed.app.ui.i18n.StringsDe
        )
        assertTrue("Jargon durchgereicht: $text", !text.contains("ERR_"))
        assertTrue("kein Rat: $text", text.contains("Internet"))
    }

    @Test
    fun `bei UNKNOWN bleibt das Detail sichtbar`() {
        // Umgekehrt: Wenn die App den Fall nicht kennt, ist das Detail die
        // einzige Information, die der Nutzer hat. Sie zu unterdruecken waere
        // schlimmer als Jargon.
        val text = com.threed.app.ui.i18n.BridgeMessages.text(
            com.threed.app.ui.i18n.BridgeMessages.Kind.LOAD_FAILURE,
            "UNKNOWN|irgendein seltener Fehler",
            com.threed.app.ui.i18n.StringsDe
        )
        assertTrue("Detail fehlt: $text", text.contains("irgendein seltener Fehler"))
        assertNotEquals("leer", "", text)
    }
}
