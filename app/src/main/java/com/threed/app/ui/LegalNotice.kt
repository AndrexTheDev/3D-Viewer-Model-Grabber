package com.threed.app.ui

import android.content.Context

/**
 * Einwilligung zum Verantwortungshinweis.
 *
 * Der Text selbst wird heute im Schritt „Rechtliches" der Einführung
 * angezeigt (siehe SetupWizard). Hier bleibt nur der gemerkte Zustand —
 * bewusst getrennt vom „Einführung erledigt"-Flag: Wer die Einführung
 * überspringt, hat den Hinweis damit **nicht** angenommen.
 *
 * ThreeD ist ein Werkzeug: Es speichert, was eine von dir geöffnete Seite
 * ohnehin an dein Gerät ausliefert. Die rechtliche Verantwortung für die
 * Nutzung — Nutzungsrechte, Lizenzbedingungen, Urheberrecht, AGB der
 * besuchten Seiten, Anmeldung mit eigenen Zugangsdaten — liegt
 * ausdrücklich bei dir.
 *
 * Der Hinweis wird in den SharedPreferences quittiert und erscheint
 * danach nicht wieder (jederzeit über die Einstellungen erneut abrufbar).
 */
object LegalNotice {

    private const val PREFS = "threed_settings"
    private const val KEY_ACCEPTED = "legal_notice_accepted"

    fun hasAccepted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACCEPTED, false)

    fun accept(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACCEPTED, true)
            .apply()
    }
}
