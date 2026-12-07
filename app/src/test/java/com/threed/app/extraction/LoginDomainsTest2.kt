package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Entscheidung „echter Browser oder WebView?" ist heikel in beide
 * Richtungen:
 *
 *  - Fehlt sie, scheitert der Google-Login (403 disallowed_useragent).
 *  - Greift sie zu oft, wird der Nutzer bei jedem Klick aus der App
 *    geworfen und verliert den Seitenzustand.
 */
class LoginDomainsTest2 {

    // --- Domains, die immer einen echten Browser brauchen ---------------

    @Test
    fun `Google-Konten brauchen einen echten Browser`() {
        assertTrue(LoginDomains.requiresRealBrowser("https://accounts.google.com/signin/v2"))
        assertTrue(LoginDomains.requiresRealBrowser("https://accounts.google.com/o/oauth2/auth?x=1"))
        assertTrue(LoginDomains.requiresRealBrowser("https://myaccount.google.com/"))
    }

    @Test
    fun `Apple und Microsoft brauchen einen echten Browser`() {
        assertTrue(LoginDomains.requiresRealBrowser("https://appleid.apple.com/auth/authorize"))
        assertTrue(LoginDomains.requiresRealBrowser("https://login.microsoftonline.com/common/oauth2"))
        assertTrue(LoginDomains.requiresRealBrowser("https://login.live.com/oauth20_authorize.srf"))
    }

    @Test
    fun `Subdomains werden erkannt`() {
        assertTrue(LoginDomains.requiresRealBrowser("https://ap.accounts.google.com/x"))
        assertTrue(LoginDomains.requiresRealBrowser("https://sub.login.microsoft.com/y"))
    }

    // --- OAuth-Pfade: nur auf Login-Domains ------------------------------

    @Test
    fun `OAuth-Pfad auf Login-Domain braucht einen echten Browser`() {
        assertTrue(
            LoginDomains.requiresRealBrowser("https://github.com/login/oauth/authorize?client_id=a")
        )
        assertTrue(
            LoginDomains.requiresRealBrowser("https://discord.com/oauth2/authorize?client_id=a")
        )
    }

    /**
     * Der entscheidende Fall: Eine beliebige 3D-Viewer-Seite mit einem
     * zufälligen Pfad, der wie OAuth aussieht, darf NICHT aus der App
     * geworfen werden.
     */
    @Test
    fun `OAuth-aehnlicher Pfad auf fremder Seite bleibt im WebView`() {
        assertFalse(
            LoginDomains.requiresRealBrowser("https://viewer.example.com/oauth2/auth/demo")
        )
        assertFalse(
            LoginDomains.requiresRealBrowser("https://museum.example.org/exhibit/session/new")
        )
        assertFalse(
            LoginDomains.requiresRealBrowser("https://shop.example.net/users/sign_in")
        )
    }

    // --- Normale Seiten -------------------------------------------------

    @Test
    fun `normale Seiten bleiben im WebView`() {
        assertFalse(LoginDomains.requiresRealBrowser("https://threejs.org/examples/webgl_loader_gltf.html"))
        assertFalse(LoginDomains.requiresRealBrowser("https://sketchfab.com/3d-models/abc"))
        assertFalse(LoginDomains.requiresRealBrowser("https://modelviewer.dev/editor/"))
    }

    @Test
    fun `leere und ungueltige Eingaben`() {
        assertFalse(LoginDomains.requiresRealBrowser(null))
        assertFalse(LoginDomains.requiresRealBrowser(""))
        assertFalse(LoginDomains.requiresRealBrowser("about:blank"))
        assertFalse(LoginDomains.requiresRealBrowser("file:///etc/passwd"))
    }

    /**
     * „google.com" darf nicht als Teilzeichenkette irgendwo treffen —
     * sonst würde z. B. evil-google.com einen Login-Flow vortäuschen.
     */
    @Test
    fun `aehnliche Domain wird nicht verwechselt`() {
        // "not-google.com" endet auf "google.com" — das darf NICHT als
        // Google-Login gelten, sonst ließe sich eine Login-Weiterleitung
        // auf eine fremde Seite vortäuschen.
        assertFalse(LoginDomains.requiresRealBrowser("https://not-google.com/signin"))
        // Umgekehrt: fremde Domain mit "google.com" als Teilzeichenkette
        assertFalse(LoginDomains.requiresRealBrowser("https://google.com.evil.example/signin"))
        assertFalse(LoginDomains.requiresRealBrowser("https://accounts.google.com.evil.example/"))
    }

    @Test
    fun `Domain-Grenze wird exakt geprueft`() {
        assertTrue(LoginDomains.isSameOrSubdomain("google.com", "google.com"))
        assertTrue(LoginDomains.isSameOrSubdomain("accounts.google.com", "google.com"))
        assertFalse(LoginDomains.isSameOrSubdomain("not-google.com", "google.com"))
        assertFalse(LoginDomains.isSameOrSubdomain("google.com.evil.example", "google.com"))
        assertFalse(LoginDomains.isSameOrSubdomain("", "google.com"))
    }

    // --- Login-Flow-Erkennung -------------------------------------------

    @Test
    fun `Login-Flow wird erkannt`() {
        assertTrue(LoginDomains.looksLikeLoginFlow("https://x.y/o/oauth2/v2/auth?q=1"))
        assertTrue(LoginDomains.looksLikeLoginFlow("https://x.y/users/sign_in"))
        assertTrue(LoginDomains.looksLikeLoginFlow("https://x.y/consent?user=1"))
    }

    @Test
    fun `normale Unterseite ist kein Login-Flow`() {
        assertFalse(LoginDomains.looksLikeLoginFlow("https://x.y/models/12345"))
        assertFalse(LoginDomains.looksLikeLoginFlow(null))
    }

    @Test
    fun `Host wird aus ungewoehnlichen URLs gelesen`() {
        // Port, Benutzerangaben und Großschreibung dürfen nicht stören
        assertTrue(LoginDomains.requiresRealBrowser("HTTPS://accounts.google.com:443/signin"))
        assertEquals(
            true,
            LoginDomains.requiresRealBrowser("https://Accounts.Google.Com/signin")
        )
    }
}
