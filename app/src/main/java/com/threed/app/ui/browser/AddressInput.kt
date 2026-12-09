package com.threed.app.ui.browser

/**
 * Wandelt eine Eingabe aus der Adressleiste in eine ladebare URL.
 *
 * Das war vorher eine private Funktion mitten im Screen und damit
 * ungetestet. Sie entscheidet bei jeder Eingabe, ob eine Seite geladen
 * oder eine Suche gestartet wird — Fehler hier sind sofort sichtbar
 * („sketchfab.com" landet bei einer Suchmaschine, ein Suchbegriff wird
 * als Domain geladen und scheitert).
 *
 * Regeln:
 *  - Vollständige URLs (mit Schema) bleiben unverändert.
 *  - `localhost:3000` und `127.0.0.1:8080` gelten als Adresse, nicht als Suche —
 *    auch wenn ein Doppelpunkt wie ein Schema aussieht.
 *  - Eingaben mit Leerzeichen sind Suchbegriffe.
 *  - Eingaben mit einem Punkt in der *Domain* sind Adressen; ein Punkt
 *    mitten im Satz („modell laden. bitte") ist eine Suche.
 *  - Alles andere ist ein Suchbegriff.
 */
object AddressInput {

    /** Suchmaschine ohne Tracking-Parameter. */
    const val SEARCH_TEMPLATE = "https://duckduckgo.com/?q="

    /** Bekannte Endungen, die auf einen Hostname hindeuten. */
    private val COMMON_TLDS = setOf(
        "com", "org", "net", "io", "dev", "app", "de", "at", "ch", "eu", "co",
        "uk", "fr", "es", "it", "nl", "pl", "se", "no", "fi", "dk", "cz", "jp",
        "cn", "ru", "br", "in", "au", "ca", "us", "me", "xyz", "info", "edu",
        "gov", "cloud", "page", "site", "online", "store", "art", "studio"
    )

    /**
     * Baut die zu ladende URL.
     * @param input Roheingabe aus dem Adressfeld
     * @return ladbare URL oder null, wenn die Eingabe leer ist
     */
    fun resolve(input: String, searchTemplate: String = SEARCH_TEMPLATE): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        // Schon vollständig
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }

        // Andere Schemata unverändert weiterreichen (about:, file:, data:)
        val scheme = trimmed.substringBefore(':', "")
        if (scheme.isNotEmpty() && scheme.length in 2..10 &&
            scheme.all { it.isLetter() } &&
            !trimmed.startsWith("localhost", ignoreCase = true) &&
            !trimmed.first().isDigit()
        ) {
            // "sketchfab.com:443" wäre hier fälschlich ein Schema — deshalb
            // zählt nur, wenn danach kein reiner Zahlen-Port folgt.
            val afterColon = trimmed.substringAfter(':')
            val looksLikePort = afterColon.substringBefore('/').toIntOrNull() != null
            if (!looksLikePort) return trimmed
        }

        if (trimmed.contains(' ')) return search(trimmed, searchTemplate)

        // Host mit Port: localhost:3000, 192.168.0.1:8080
        if (isHostWithPort(trimmed)) return "https://$trimmed"

        // Punkt im Hostnamen? Dann Adresse.
        val host = trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
        if (host.contains('.')) {
            val tld = host.substringAfterLast('.').lowercase()
            if (tld in COMMON_TLDS || tld.length == 2) return "https://$trimmed"
            // Unbekannte Endung, aber sieht wie eine Domain aus (kein Satz)
            if (host.substringBefore('.').isNotEmpty() && host.length <= 100) {
                return "https://$trimmed"
            }
        }

        return search(trimmed, searchTemplate)
    }

    /** True für `host:port` mit gültigem Port. */
    fun isHostWithPort(input: String): Boolean {
        if (!input.contains(':')) return false
        val hostPart = input.substringBefore(':')
        val portPart = input.substringAfter(':').substringBefore('/')
        if (hostPart.isEmpty() || portPart.isEmpty()) return false
        if (portPart.toIntOrNull() == null) return false
        if (portPart.toInt() !in 1..65535) return false
        return hostPart.equals("localhost", ignoreCase = true) ||
            hostPart.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")) ||
            hostPart.contains('.')
    }

    /**
     * Baut eine Such-URL.
     *
     * Der Befund (Kapitel 125): Hier stand `template + query`. Das ist nur
     * richtig, solange die Vorlage auf `?q=` endet — und genau so sah der
     * Test aus. Die Einstellungen liefern aber eine Vorlage **mit**
     * Platzhalter: [com.threed.app.data.ExtractionSettings.DEFAULT_SEARCH]
     * ist `https://duckduckgo.com/?q={q}`.
     *
     * Daraus wurde `…?q={q}sketchfab`: Die Suche ging mit dem Text `{q}`
     * davor an die Suchmaschine. Jede Suche ueber die Adressleiste war
     * damit verfaelscht — nicht kaputt genug fuer eine Fehlerseite, deshalb
     * fiel es nie auf.
     *
     * Deshalb: Platzhalter ersetzen, wenn einer da ist — sonst anhaengen
     * (die alte Form bleibt gueltig, weil eine Vorlage ohne `{q}` nicht
     * weiss, wohin sonst).
     *
     * `String.replace(String, String)` ersetzt alle Vorkommen — eine Vorlage
     * darf `{q}` also mehrfach enthalten (etwa in Pfad und Query). Die
     * Regex-Variante mit `replaceFirst` waere hier falsch.
     */
    fun search(query: String, template: String = SEARCH_TEMPLATE): String {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        return if (template.contains(PLACEHOLDER)) {
            template.replace(PLACEHOLDER, encoded)
        } else {
            template + encoded
        }
    }

    /** Platzhalter der Suchvorlage (siehe `ExtractionSettings`). */
    const val PLACEHOLDER = "{q}"
}
