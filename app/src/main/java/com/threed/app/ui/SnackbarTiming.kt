package com.threed.app.ui

import androidx.compose.material3.SnackbarDuration

/**
 * Wie lange eine Meldung stehen bleibt (Kapitel 107).
 *
 * Der Befund: Compose zeigt Snackbars standardmaessig `Short` — vier
 * Sekunden. Seit Kapitel 106 steht in der Hinweis-Snackbar die zusammengefasste
 * Runde des `no-geometry`-Wegs: gemessen 937 Zeichen fuer vier Meldungen.
 *
 * Bei einem vorsichtigen Lesetempo von 15 Zeichen je Sekunde (die Zahl ist
 * absichtlich niedrig — Meldungen werden gelesen, waehrend das Auge zwischen
 * Text und Modell wechselt) braucht allein die ERSTE Meldung (209 Zeichen)
 * vierzehn Sekunden. Die Standarddauer zeigt davon die ersten 60 Zeichen.
 *
 * Die Dauer folgt darum der Laenge. Drei Stufen reichen: mehr Abstufungen
 * waeren eine Genauigkeit, die niemand merkt.
 */
object SnackbarTiming {

    /** Lesetempo in Zeichen je Sekunde — bewusst niedrig angesetzt. */
    const val CHARS_PER_SECOND = 15

    /** Unter dieser Laenge reicht `Short` (4 s bei 15 Zeichen/s = 60). */
    private const val SHORT_LIMIT = 60

    /**
     * Grenze fuer `Long` (10 s). Darueber bleibt die Meldung stehen, bis der
     * Nutzer sie wegtippt — sonst verschwindet eine Erklaerung, die laenger
     * ist als die Zeit, die sie zum Lesen braucht.
     */
    private const val LONG_LIMIT = 150

    fun durationFor(textLength: Int): SnackbarDuration = when {
        textLength <= SHORT_LIMIT -> SnackbarDuration.Short
        textLength <= LONG_LIMIT -> SnackbarDuration.Long
        // Indefinite: bleibt stehen, `withDismissAction` gibt den Knopf dazu.
        else -> SnackbarDuration.Indefinite
    }

    /**
     * Rechnet die noetige Lesezeit aus — fuer die Dokumentation und den Test.
     *
     * Nicht die Anzeige-Dauer: Compose kennt nur die drei Werte oben. Diese
     * Zahl beantwortet die Frage, ob eine Stufe ausreicht.
     */
    fun secondsNeeded(textLength: Int): Int =
        (textLength + CHARS_PER_SECOND - 1) / CHARS_PER_SECOND
}
