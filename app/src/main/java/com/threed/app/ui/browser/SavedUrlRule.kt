package com.threed.app.ui.browser

import com.threed.app.data.UrlKey

/**
 * Kapitel 153: Ein Häkchen, das log, und eines, das fehlte.
 *
 * Die Modellliste zeigt pro erkanntem Modell ein Häkchen, wenn es schon in
 * der Bibliothek liegt. Die Information steht in `bridge.savedUrls` — einem
 * Satz normalisierter URLs.
 *
 * Wer den Satz füllt, war die Frage. `grep -rn "markSaved("` liefert genau
 * **eine** Aufrufstelle: die Schleife hinter „Alle speichern". Nicht
 * `saveDetectedModel` — der Weg, den der einzelne Download-Knopf nimmt.
 *
 * Zwei Folgen:
 *
 *  1. **Das Häkchen fehlte.** Wer ein Modell einzeln speichert, sieht danach
 *     weiter den Download-Knopf. Ein zweiter Klick lädt entweder erneut herunter
 *     (verschwendet Datenvolumen) oder läuft in den `existsForUrl`-Zweig und
 *     meldet „schon in der Bibliothek". Der Nutzer erfährt erst beim Klick,
 *     was die App längst weiß.
 *
 *  2. **Das Häkchen log.** `markSaved` stand in der Sammel-Schleife
 *     **ausserhalb** des `catch`: Auch ein fehlgeschlagener Download wurde als
 *     gespeichert markiert. Schlimmer als ein falsches Häkchen ist, was daraus
 *     folgt — die Liste ist dann die einzige Quelle, die sagt „schon da". Ein
 *     Modell, das nie ankam, lässt sich über diesen Weg nicht mehr speichern;
 *     der Knopf ist zu einem Häkchen geworden.
 *
 * Deshalb steht die Regel hier als eigene, prüfbare Funktion: Wann ist ein
 * Modell „gespeichert"? Und die Aufrufstelle setzt das Häkchen aus dem
 * Ergebnis, nicht aus dem Versuch.
 */
object SavedUrlRule {

    /** Was aus einem Speicherversuch geworden ist. */
    sealed class Outcome {
        /** Neu in der Bibliothek — Häkchen setzen. */
        object Saved : Outcome()

        /**
         * Lag schon in der Bibliothek — Häkchen setzen.
         *
         * Der Unterschied zu [Saved] ist nur die Meldung an den Nutzer. Für
         * das Häkchen zählt beides: Das Modell ist da.
         */
        object AlreadyThere : Outcome()

        /**
         * Fehlgeschlagen — **kein** Häkchen.
         *
         * Der Knopf muss bleiben, sonst ist der einzige Weg zu diesem Modell
         * versperrt.
         */
        data class Failed(val reason: String) : Outcome()
    }

    /**
     * Soll nach diesem Versuch ein Häkchen stehen?
     *
     * Die Frage ist nicht „wurde etwas heruntergeladen", sondern „liegt das
     * Modell jetzt in der Bibliothek". Ein Fehlschlag ändert daran nichts —
     * auch dann nicht, wenn er erst nach dem Schreiben auftrat.
     */
    fun saved(outcome: Outcome): Boolean = when (outcome) {
        is Outcome.Saved -> true
        is Outcome.AlreadyThere -> true
        is Outcome.Failed -> false
    }

    /**
     * Der Schlüssel, unter dem eine URL im Satz steht.
     *
     * `savedUrls` enthält normalisierte Schlüssel, die Liste fragt mit
     * `model.normalizedKey`. Beides muss `UrlKey.of` benutzen — sonst findet
     * die Suche nichts, und das Häkchen fehlt aus einem zweiten Grund.
     */
    fun key(url: String): String = UrlKey.of(url)
}
