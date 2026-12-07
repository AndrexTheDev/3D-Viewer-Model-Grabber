package com.threed.app.extraction

/**
 * Groessengrenze fuer HTML, das fuer die Hook-Injektion im Speicher
 * gehalten wird.
 *
 * Warum es diese Grenze gibt: Der Injektionspfad liest die komplette Seite
 * ein, wandelt sie in einen String und schreibt sie wieder heraus — also
 * dreimal dieselbe Menge im Speicher. Ohne Grenze reichen schon Seiten mit
 * eingebetteten Daten-URIs (Base64-Bilder, Schriften), um den Heap zu
 * sprengen. Eine Seite, die nicht durchgelassen wird, laedt die WebView
 * selbst: ohne Hooks, aber ohne Absturz.
 *
 * Eigene Datei, damit die Entscheidung testbar ist — die Pruefung selbst
 * liegt in einem WebView-Callback und ist ohne Geraet nicht ausfuehrbar.
 */
object HtmlLimit {

    /** 8 MB deckt auch grosse Einzelseiten; darueber ist es meist eine Daten-URI-Sammlung. */
    const val MAX_BYTES: Long = 8L * 1024 * 1024

    /**
     * Reicht die angekuendigte Groesse?
     *
     * [declared] ist `Content-Length`; -1 bedeutet unbekannt (chunked
     * transfer) und wird nicht vorab abgelehnt — darum kuemmert sich
     * [overflows] beim Lesen.
     */
    fun exceedsDeclared(declared: Long): Boolean = declared > MAX_BYTES

    /** Ist beim Lesen die Grenze ueberschritten? */
    fun overflows(bytesRead: Long): Boolean = bytesRead > MAX_BYTES
}
