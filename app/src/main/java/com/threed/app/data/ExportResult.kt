package com.threed.app.data

/**
 * Ergebnis eines Exports in den Download-Ordner.
 *
 * Warum das nicht mehr `Uri?` ist: `null` bedeutete bisher alles
 * gleichzeitig — Datei fehlt, kein Platz, Android hat das Schreiben
 * abgelehnt, oder (auf Android 8/9) die Berechtigung fehlte. Die App
 * antwortete darauf mit einem Satz, der den Nutzer raten liess, und auf
 * API 26–28 war der Export sogar dauerhaft unmoeglich, ohne dass es
 * irgendwo stand: Die Berechtigung wurde nie angefragt.
 *
 * Der Unterschied zwischen „schon wieder versuchen" und „das kann so nicht
 * gehen" ist das Einzige, was der Nutzer wissen muss.
 */
sealed interface ExportResult {

    /**
     * Datei liegt in Download/ThreeD und ist fuer andere Apps sichtbar.
     *
     * Der URI bleibt ein String: Kein Aufrufer liest ihn (die Oberflaeche
     * meldet nur Erfolg), und ein `android.net.Uri` waere in den
     * JVM-Tests nicht darstellbar — die Fallunterscheidung soll aber genau
     * dort geprueft werden koennen.
     */
    data class Done(val uri: String) : ExportResult

    /**
     * Die Quelldatei der Bibliothek existiert nicht oder ist leer.
     * Ein erneuter Versuch hilft nur, wenn die Datei wiederkommt.
     */
    data object SourceMissing : ExportResult

    /**
     * Android hat das Schreiben abgelehnt, ohne dass der Speicher voll ist
     * (z. B. weil eine andere App den Namen belegt haelt oder der
     * MediaStore-Eintrag nicht freigegeben werden konnte).
     */
    data class Rejected(val detail: String) : ExportResult

    /**
     * Auf Android 8/9 fehlt die Berechtigung fuer den oeffentlichen
     * Download-Ordner. Ab Android 10 ist das nicht noetig (MediaStore).
     */
    data object PermissionNeeded : ExportResult

    /** Der Platz reicht nicht — Android meldet ENOSPC. */
    data object NoSpace : ExportResult

    /**
     * Einordnung einer Ausnahme in die Faelle, die der Nutzer unterscheiden
     * kann. Rein, damit testbar bleibt, was auf dem Geraet nur schwer
     * auszuloesen ist.
     */
    companion object {

        /** Textbausteine der Systemmeldungen, an denen sich das erkennen laesst. */
        internal fun classify(message: String?): ExportResult {
            val text = message.orEmpty().lowercase()
            return when {
                text.contains("enospc") || text.contains("no space") ||
                    text.contains("disk full") -> NoSpace
                text.contains("eacces") || text.contains("eperm") ||
                    text.contains("permission denied") -> PermissionNeeded
                else -> Rejected(message.orEmpty().ifBlank { "unbekannt" })
            }
        }
    }
}
