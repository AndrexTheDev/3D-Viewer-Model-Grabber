package com.threed.app.extraction

/**
 * Erkennt Anmelde- und Zustimmungsseiten, die in eingebetteten WebViews
 * grundsätzlich nicht funktionieren.
 *
 * Google blockiert seine OAuth- und Login-Endpunkte in WebViews per
 * Richtlinie (HTTP 403 `disallowed_useragent`, seit 30.09.2021 für alle
 * eingebetteten WebViews). Andere Anbieter (z. B. Apple, Microsoft)
 * verhalten sich teilweise genauso oder brechen in WebViews ab
 * (fehlende Passkey-/WebAuthn-Unterstützung).
 *
 * ThreeD öffnet solche Seiten deshalb in Chrome Custom Tabs — einem
 * echten Browser mit sichtbarer Adressleiste. Das erfüllt die Richtlinie
 * und ist für den Nutzer sicherer, weil er die Domain prüfen kann.
 */
object LoginDomains {

    /** Domains, die für OAuth/Login zwingend einen echten Browser brauchen. */
    private val FORCED_BROWSER_DOMAINS = listOf(
        "accounts.google.com",
        "accounts.youtube.com",
        "myaccount.google.com",
        "oauth2.googleapis.com",
        "appleid.apple.com",
        "login.microsoftonline.com",
        "login.live.com",
        "login.microsoft.com"
    )

    /** Weitere Login-Pfade, die in WebViews oft scheitern. */
    private val FORCED_BROWSER_PATHS = listOf(
        "oauth2/auth",
        "o/oauth2",
        "signin/oauth",
        "accounts/login",
        "/session/new",
        "/users/sign_in"
    )

    /**
     * Domains, auf denen ein OAuth-Endpunkt-Pfad ebenfalls blockiert ist.
     * Auf fremden Seiten würde derselbe Pfad dagegen normal funktionieren —
     * deshalb wird der Pfad nur zusammen mit diesen Domains ausgewertet.
     */
    private val OAUTH_HOST_DOMAINS = listOf(
        "google.com", "googleusercontent.com", "youtube.com",
        "microsoftonline.com", "live.com", "microsoft.com",
        "apple.com", "github.com", "gitlab.com", "discord.com",
        "facebook.com", "meta.com", "twitter.com", "x.com",
        "steampowered.com", "sketchfab.com", "adobe.com"
    )

    /**
     * True, wenn die URL in einem echten Browser geöffnet werden muss.
     *
     * Zwei Wege:
     *  1. Die Domain blockiert eingebettete Browser grundsätzlich
     *     (Google, Apple, Microsoft …).
     *  2. Es ist ein bekannter OAuth-Endpunkt auf einer Login-Domain.
     */
    fun requiresRealBrowser(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val clean = url.lowercase()
        if (!clean.startsWith("http")) return false

        val host = extractHost(clean)
        if (FORCED_BROWSER_DOMAINS.any { host == it || host.endsWith(".$it") }) {
            return true
        }
        // Google-Login erscheint auch unter anderen Subdomains
        if (host.endsWith("google.com") && (clean.contains("oauth") || clean.contains("/signin"))) {
            return true
        }
        // OAuth-Pfad NUR auf Login-Domains — nicht auf beliebigen Seiten
        val onOAuthHost = OAUTH_HOST_DOMAINS.any { host == it || host.endsWith(".$it") }
        if (onOAuthHost && FORCED_BROWSER_PATHS.any { clean.contains(it) }) {
            return true
        }
        return false
    }

    /** True, wenn die URL nach einem Login-/Zustimmungsvorgang aussieht. */
    fun looksLikeLoginFlow(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val clean = url.lowercase()
        return FORCED_BROWSER_PATHS.any { clean.contains(it) } ||
            clean.contains("consent") ||
            clean.contains("checkin") ||
            clean.contains("challenge")
    }

    private fun extractHost(url: String): String {
        return try {
            val withoutScheme = url.substringAfter("://", url)
            withoutScheme.substringBefore('/').substringBefore(':')
        } catch (_: Exception) {
            ""
        }
    }
}
