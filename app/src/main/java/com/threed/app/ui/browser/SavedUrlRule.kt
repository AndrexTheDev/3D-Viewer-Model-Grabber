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
     * Führt den Merksatz auf das zurück, was er beschreiben soll: die
     * Bibliothek selbst.
     *
     * Kapitel 154. Der Befund: `savedUrls` wurde 1:1 gepflegt — gesetzt beim
     * Speichern, geleert beim Seitenwechsel. Abgeleitet nie. Damit gibt es
     * zwei Wege, auf denen er von der Bibliothek abdriftet:
     *
     *  1. **Löschen.** `ModelRepository.delete` entfernt Datei, Vorschaubild
     *     und Zeile — `savedUrls` bleibt unberührt. Wer ein Modell löscht und
     *     auf dieselbe Seite zurückkehrt, sieht dort ein Häkchen für ein
     *     Modell, das nicht mehr existiert. Der Knopf ist weg, der Weg dorthin
     *     versperrt.
     *  2. **Seitenwechsel.** `onPageStarted` ruft `resetDetected()` und leert
     *     den Satz. Die Bibliothek behält ihre Einträge. Nach der Rückkehr im
     *     Verlauf oder einem erneuten Seitenaufruf sind alle Häkchen weg,
     *     obwohl nichts gelöscht wurde. Das ist derselbe Fehler wie Kapitel
     *     153, nur andersherum: nicht „Häkchen, wo keines hingehört", sondern
     *     „kein Häkchen, wo eines hingehört".
     *
     * Die Lösung ist nicht ein weiterer Pflegepunkt (`delete` meldet zurück,
     * `resetDetected` fragt nach), sondern die Ableitung: Der Satz wird aus
     * der Liste der vorhandenen Modelle gebildet. Was nicht in der Bibliothek
     * liegt, kann kein Häkchen haben; was dort liegt, bekommt eines.
     *
     * Kein Zuschlag aus der Bruecke. Der erste Versuch dieses Kapitels
     * vereinigte den abgeleiteten Satz mit `bridge.savedUrls` — in der
     * Annahme, die Bibliothek laufe der Anzeige nach. Die Gegenprobe zeigte
     * das Gegenteil: `markSaved` wird beim Loeschen nie zurueckgenommen,
     * also brachte die Vereinigung genau den Befund 1 zurueck, den sie
     * beheben sollte. Und der Zuschlag war unnoetig — das Schreiben in die
     * Datenbank passiert VOR `markSaved`, und `observeModels()` ist ein
     * Room-Flow, der die neue Zeile selbst emittiert.
     *
     * @param library alle Modelle, die gerade in der Bibliothek liegen
     */
    fun fromLibrary(
        library: List<com.threed.app.data.db.ExtractedModelEntity>
    ): Set<String> = library.mapNotNullTo(HashSet(library.size)) { model ->
        model.sourceUrl
            .takeIf { it.isNotBlank() }
            ?.let { UrlKey.of(it) }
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
