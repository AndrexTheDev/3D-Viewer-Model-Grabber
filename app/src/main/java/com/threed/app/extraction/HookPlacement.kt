package com.threed.app.extraction

/**
 * Kapitel 118: Wo die Hook-Skripte in eine Seite gesetzt werden.
 *
 * Warum das eine eigene Datei ist: Die Entscheidung selbst ist reine
 * Zeichenkettenarbeit, der Aufrufer dagegen steckt in einem
 * WebView-Callback und ist ohne Gerät nicht ausführbar. Der Fehler, den
 * dieses Kapitel behebt, passierte genau in der Zeichenkettenarbeit — er
 * war also ohne Gerät prüfbar und blieb trotzdem jahrelang unentdeckt.
 *
 * Der Befund: Geprüft wurde `contains("<head>", ignoreCase = true)`,
 * ersetzt aber mit `replaceFirst("<head>", …)` **ohne** diese Angabe.
 * `String.replaceFirst` ist literal und beachtet Gross-/Kleinschreibung:
 *
 *   "<HEAD>"  →  Prüfung: Treffer.  Ersetzen: kein Treffer.
 *
 * Die Seite wurde unverändert zurückgegeben, und der Aufrufer merkte es
 * nicht — er setzte „Hooks sind drin" auf wahr. Der späte Fallback in
 * `onPageFinished` unterblieb damit, und für den WebGL-Recorder wäre er
 * ohnehin wertlos: Er lässt sich nur einmal installieren
 * (`__THREED_GL_RECORDER_INSTALLED__`) und verspätet gestartet zeichnet er
 * nichts mehr auf.
 */
object HookPlacement {

    /** Wo die Hooks gelandet sind. */
    enum class Where {
        /** Direkt nach `<head>` — vor allen Seitenskripten. */
        HEAD,

        /** Direkt nach `<html>` — ebenfalls früh genug. */
        HTML,

        /** Ohne `<head>`/`<html>` vor die Seite gesetzt. */
        FRONT
    }

    class Result(val html: String, val where: Where) {
        /**
         * Laufen die Hooks vor den Skripten der Seite?
         *
         * Heute immer wahr. Der Wert steht trotzdem hier, weil ein stiller
         * `true`-Wert die Ursache des Befunds war: Der Aufrufer soll fragen
         * können, statt es anzunehmen.
         */
        val placedEarly: Boolean get() = true
    }

    /**
     * Setzt [scriptTag] in [html] ein.
     *
     * Gesucht wird **ohne** Rücksicht auf Gross-/Kleinschreibung, ersetzt
     * wird über `indexOf`/`substring` statt über `replaceFirst`: Dessen
     * Ersetzungs-String deutet `$` und `\` als Gruppenzugriff. Der
     * Hook-Skripttext enthält beides (reguläre Ausdrücke für URLs), und
     * `$&` in einer Ersetzung fügt den gefundenen Text erneut ein — ein
     * Fehler, der sich erst bei bestimmten Skriptinhalten zeigt.
     */
    fun place(html: String, scriptTag: String): Result {
        // Auch hier ueber den Tag-Namen statt ueber ein festes Suchwort:
        // Geschrieben wird meist die enge Form, aber ein Leerzeichen vor der
        // schliessenden Klammer ist gueltiges HTML. Ein Suchwort mit der
        // Klammer darin findet diese Form nicht.
        insertAfterTagName(html, "head", "\n$scriptTag")?.let {
            return Result(it, Where.HEAD)
        }
        // Beim `<html>`-Tag darf NICHT das ganze Wort ersetzt werden: Es
        // traegt Attribute. Wer `<html` durch `<html>` ersetzt, macht aus
        // `<html lang="de">` die Zeichenfolge `<html> lang="de"` — das
        // Attribut steht danach im Dokumenttext und die Spracheinstellung
        // der Seite ist weg. Eingefuegt wird deshalb NACH dem Tag-Namen,
        // die Attribute bleiben, wo sie sind.
        insertAfterTagName(html, "html", "\n$scriptTag")?.let {
            return Result(it, Where.HTML)
        }
        // Fragmentseite: kein <html>, kein <head>. Die WebView baut das
        // Dokument selbst auf, die Hooks laufen ab dem ersten Zeichen mit.
        return Result(scriptTag + html, Where.FRONT)
    }

    /**
     * Fuegt [einsetzen] direkt nach dem Tag-Namen ein, ohne Attribute
     * anzufassen.
     *
     * Gesucht wird `<html`, gefolgt von einem Zeichen, das den Namen beendet
     * (Leerzeichen, `>` oder Zeilenende). `<htmlfoo>` ist kein `<html>`-Tag
     * und wird deshalb uebersprungen.
     */
    private fun insertAfterTagName(html: String, name: String, einsetzen: String): String? {
        val suche = "<$name"
        var from = 0
        while (true) {
            val i = html.indexOf(suche, from, ignoreCase = true)
            if (i < 0) return null
            val nach = i + suche.length
            val grenze = html.getOrNull(nach)
            if (grenze == null || grenze == '>' || grenze.isWhitespace()) {
                return html.substring(0, nach) + einsetzen + html.substring(nach)
            }
            from = nach
        }
    }
}
