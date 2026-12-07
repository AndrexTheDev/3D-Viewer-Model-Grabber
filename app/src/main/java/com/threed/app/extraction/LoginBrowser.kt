package com.threed.app.extraction

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Öffnet Login-Seiten in einem echten Browser (Chrome Custom Tabs).
 *
 * Warum nicht im eigenen WebView?
 *  - Google blockiert OAuth in eingebetteten WebViews (403 disallowed_useragent).
 *  - Der Nutzer kann die Adresse in einem echten Browser prüfen.
 *  - Passkeys/WebAuthn funktionieren dort zuverlässig.
 *
 * Nach dem Login kehrt der Nutzer über den Zurück-Knopf zur App zurück;
 * die Cookies sind bereits im System-Cookie-Store und werden vom WebView
 * übernommen (siehe [WebViewSetup.configure] und den Rückkehrer-Hinweis
 * in der UI).
 *
 * Alles freie Software: androidx.browser ist Apache 2.0, Custom Tabs sind
 * ein offener Standard.
 */
object LoginBrowser {

    /**
     * Öffnet [url] in Custom Tabs; fällt auf einen normalen Browser-Intent
     * und zuletzt auf eine Meldung zurück.
     *
     * @return true, wenn ein externer Browser gestartet werden konnte
     */
    fun open(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        val uri = Uri.parse(url)

        return try {
            val intent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(false)
                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build()
            intent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.launchUrl(context, uri)
            true
        } catch (_: ActivityNotFoundException) {
            openWithAnyBrowser(context, uri)
        } catch (_: Exception) {
            openWithAnyBrowser(context, uri)
        }
    }

    private fun openWithAnyBrowser(context: Context, uri: Uri): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
