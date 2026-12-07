package com.threed.app.extraction

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginDomainsTest {

    @Test
    fun `Google-Login muss im echten Browser geoeffnet werden`() {
        assertTrue(LoginDomains.requiresRealBrowser("https://accounts.google.com/signin"))
        assertTrue(LoginDomains.requiresRealBrowser("https://accounts.google.com/o/oauth2/v2/auth?x=1"))
        assertTrue(LoginDomains.requiresRealBrowser("https://myaccount.google.com/"))
    }

    @Test
    fun `Google-Subdomains werden erkannt`() {
        assertTrue(LoginDomains.requiresRealBrowser("https://oauth2.googleapis.com/token"))
        assertTrue(LoginDomains.requiresRealBrowser("https://accounts.youtube.com/"))
    }

    @Test
    fun `andere Login-Anbieter werden erkannt`() {
        assertTrue(LoginDomains.requiresRealBrowser("https://appleid.apple.com/auth/authorize"))
        assertTrue(LoginDomains.requiresRealBrowser("https://login.microsoftonline.com/common/oauth2"))
        assertTrue(LoginDomains.requiresRealBrowser("https://login.live.com/oauth20_authorize"))
    }

    @Test
    fun `normale Seiten laufen weiter im WebView`() {
        assertFalse(LoginDomains.requiresRealBrowser("https://threejs.org/examples/webgl_loader_gltf.html"))
        assertFalse(LoginDomains.requiresRealBrowser("https://sketchfab.com/3d-models/xyz"))
        assertFalse(LoginDomains.requiresRealBrowser("https://cdn.example.com/model.glb"))
    }

    @Test
    fun `keine falschen Treffer durch Teilstrings`() {
        // "notgoogle.com" darf nicht als Google gelten
        assertFalse(LoginDomains.requiresRealBrowser("https://notgoogle.com/login"))
        // "accounts.google.com.evil.tld" darf nicht gelten
        assertFalse(LoginDomains.requiresRealBrowser("https://accounts.google.com.evil.tld/x"))
    }

    @Test
    fun `lokale und leere URLs werden abgelehnt`() {
        assertFalse(LoginDomains.requiresRealBrowser(null))
        assertFalse(LoginDomains.requiresRealBrowser(""))
        assertFalse(LoginDomains.requiresRealBrowser("about:blank"))
        assertFalse(LoginDomains.requiresRealBrowser("file:///android_asset/x.html"))
    }

    @Test
    fun `Login-Flows werden erkannt`() {
        assertTrue(LoginDomains.looksLikeLoginFlow("https://example.com/oauth2/auth?client=1"))
        assertTrue(LoginDomains.looksLikeLoginFlow("https://example.com/users/sign_in"))
        assertTrue(LoginDomains.looksLikeLoginFlow("https://example.com/consent?x=1"))
        assertFalse(LoginDomains.looksLikeLoginFlow("https://example.com/gallery"))
    }
}
