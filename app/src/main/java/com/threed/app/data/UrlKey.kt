package com.threed.app.data

/**
 * Vergleichsschlüssel für Modell-URLs.
 *
 * Warum das eine eigene Klasse ist: Die Erkennung im Browser und die
 * Bibliothek müssen dieselbe Datei als dieselbe erkennen — sonst entstehen
 * Dubletten. Beide Seiten hatten ihre eigene Regel, und beide waren
 * unterschiedlich: Die Brücke warf `#` **und** `?` weg, das Repository nur
 * `#`. Ein Modell mit Cache-Buster (`?v=2`) wurde deshalb beim zweiten
 * Aufruf als neu angesehen, und der Nutzer hatte zwei Einträge, die
 * dieselbe Datei zeigten. Der Fehler ist jetzt nicht mehr möglich, weil es
 * nur noch eine Regel gibt.
 *
 * Die Regel selbst:
 * - **Fragment (`#`) weg** — gehört nie zum Abruf, nur zur Navigation.
 * - **Query (`?`) weg** — Cache-Buster und Tracking-Parameter ändern die
 *   Datei nicht. Das ist eine Entscheidung mit einer Kehrseite: Zwei
 *   Abrufe derselben Adresse mit unterschiedlichen Parametern *können*
 *   verschiedene Modelle liefern (z. B. `?lod=high`). Für diese App ist das
 *   der seltenere Fall — und ein doppelter Eintrag für dieselbe Datei ist
 *   der sichtbarere Fehler.
 * - **Kleinschreibung** — Schema und Host sind immer
 *   case-insensitiv; Pfade sind es formal nicht, in der Praxis bei
 *   Modell-Hostern aber schon. Kleinschreibung vermeidet Dubletten durch
 *   unterschiedliche Schreibweise in zwei Links.
 * - **Kein abschließender `/`** — dieselbe Datei, zwei Schreibweisen.
 */
object UrlKey {

    /** Schlüssel, der dieselbe Datei trotz Cache-Buster erkennt. */
    fun of(url: String): String {
        val withoutFragment = url.substringBefore('#')
        val withoutQuery = withoutFragment.substringBefore('?')
        return withoutQuery.trim().trimEnd('/').lowercase()
    }

    /** Bequemer Vergleich. */
    fun same(a: String, b: String): Boolean = of(a) == of(b)
}
