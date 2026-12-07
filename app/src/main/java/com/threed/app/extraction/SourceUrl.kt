package com.threed.app.extraction

/**
 * Herkunfts-URL fuer Modelle, die nicht aus dem Netz stammen.
 *
 * Der Fehler, der das noetig machte: Szene-Exporte bekamen
 * `scene-export://<engine>` als Quell-URL — der Engine-Name ist aber
 * `three` oder `babylon` und damit fuer **jede** Seite gleich. Die
 * Bibliothek erkennt Dubletten ueber die Quell-URL
 * (`dao.getByUrl(sourceUrl)`). Folge: Wer auf Seite A eine Szene
 * exportierte und spaeter auf Seite B, bekam beim zweiten Mal die Meldung
 * „schon in der Bibliothek" — und die Datei von Seite B wurde verworfen
 * (insertRecord loescht sie als Dublette).
 *
 * Dasselbe Muster bei `webgl-buffer://<seite>`: gleiche Seite, mehrere
 * Exporte → nur der erste blieb.
 *
 * Deshalb: Die Quell-URL muss den Export eindeutig identifizieren. Sie wird
 * aus Schema, Seite und einem Zaehler gebaut — lesbar, damit man in der
 * Datenbank noch erkennt, woher ein Modell kommt.
 */
object SourceUrl {

    const val SCENE_EXPORT = "scene-export"
    const val WEBGL_BUFFER = "webgl-buffer"
    const val DECODED = "decoded"

    /**
     * Baut `schema://<engine>#<seite>#<nummer>`.
     *
     * `#<nummer>` macht den Export eindeutig; `#<seite>` bleibt lesbar.
     * Die Raute ist unproblematisch: Die Bibliothek normalisiert zwar
     * Fragmente weg, aber nur fuer http(s)-Adressen — hier wird die URL
     * genau so gespeichert und verglichen.
     */
    fun build(kind: String, engine: String, pageUrl: String, sequence: Long): String {
        val safeEngine = engine.ifBlank { "unbekannt" }.replace('#', '_')
        val safePage = pageUrl.ifBlank { "unbekannt" }.replace('#', '_')
        return "$kind://$safeEngine#$safePage#$sequence"
    }

    /** Kennzeichnet eine Herkunft aus der App selbst (kein Netz-Download). */
    fun isSynthetic(url: String): Boolean =
        listOf(SCENE_EXPORT, WEBGL_BUFFER, DECODED).any { url.startsWith("$it://") }
}
