package com.threed.app.ui.detail

/**
 * Was der Detailbildschirm anzeigt: noch nichts, das Modell — oder „gibt es nicht".
 *
 * Der Befund: `ModelDetailScreen` hatte für den Ladezustand genau eine
 * Variable `model: ExtractedModelEntity?`. `null` bedeutete dort **zwei**
 * verschiedene Dinge:
 *
 * * es wird noch geladen, und
 * * der Eintrag existiert nicht (mehr).
 *
 * Der Bildschirm zeigte in beiden Fällen „Modell wird geladen …" — und zwar
 * für immer, wenn das Modell gelöscht war.
 *
 * Erreichbar ist das ohne jeden Trick: Die Bibliothek lädt ihre liste
 * beobachtend nach, der Detailbildschirm liest einmal per `getModel`. Löscht
 * eine andere Stelle (oder derselbe Nutzer über einen zweiten Weg) den
 * Eintrag, während der Detailbildschirm per Zurück-Pfeil noch offen ist,
 * landet man auf einer Seite, die dauerhaft lädt. Ein Ladezustand ohne Ende
 * ist keine Anzeige, sondern ein Versprechen, das nie eingelöst wird.
 *
 * Diese Stelle trennt die drei Fälle — ohne Compose, damit sie prüfbar ist.
 */
sealed class DetailState {

    /** Die Abfrage läuft noch. */
    object Loading : DetailState()

    /**
     * Der Eintrag existiert nicht (mehr). Kein Warten, sondern eine Auskunft
     * mit dem Weg zurück.
     */
    object Missing : DetailState()

    /** Der Eintrag ist da. */
    data class Loaded(val model: com.threed.app.data.db.ExtractedModelEntity) : DetailState()

    companion object {

        /**
         * Ordnet das Ergebnis einer abgeschlossenen Abfrage ein.
         *
         * @param loaded `null`, wenn die Datenbank keinen Eintrag zu dieser ID
         *   hat — das ist ein Ergebnis, kein Zwischenzustand.
         */
        fun of(loaded: com.threed.app.data.db.ExtractedModelEntity?): DetailState =
            if (loaded == null) Missing else Loaded(loaded)
    }
}
