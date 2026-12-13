package com.threed.app.ui.browser

/**
 * Kapitel 152: Die Mehrfachauswahl kam nie bei der Seite an.
 *
 * Kapitel 120 hat den Datei-Upload ueberhaupt erst moeglich gemacht —
 * `onShowFileChooser` gab es vorher nicht, die WebView verwirft solche
 * Anfragen von sich aus. Der Dialog oeffnet sich seitdem. Nur: mehrere
 * Dateien auswaehlen geht nicht.
 *
 * ### Der Mechanismus
 *
 * Der Aufruf war:
 *
 * ```kotlin
 * val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
 * callback.onReceiveValue(uris)
 * ```
 *
 * `parseResult` ist eine Bequemlichkeit des Frameworks und liest genau eine
 * Quelle. Chromiums Implementierung (`AwContentsClient.parseFileChooserResult`)
 * ist woertlich:
 *
 * ```java
 * Uri result = intent == null || resultCode != Activity.RESULT_OK ? null : intent.getData();
 * Uri[] uris = null;
 * if (result != null) { uris = new Uri[1]; uris[0] = result; }
 * return uris;
 * ```
 *
 * Kein Blick auf `intent.getClipData()`.
 *
 * Und wo landet eine Mehrfachauswahl? In `ClipData`. Das System legt die
 * gewaehlten URIs dort ab und laesst `getData()` **null** — bei mehr als
 * einer Datei immer, bei manchen Dateianbietern auch schon bei einer.
 *
 * Folge: `parseResult` gibt `null` zurueck. `callback.onReceiveValue(null)`
 * bedeutet laut API-Doku „abgebrochen". Die Seite sieht einen abgebrochenen
 * Dialog, obwohl der Nutzer Dateien ausgewaehlt und bestaetigt hat.
 *
 * Fuer diese App ist das der unangenehmste Fall: Ein `.gltf` wird oft
 * zusammen mit seinen Texturen hochgeladen. Der Nutzer waehlt beide, das
 * Fenster schliesst sich, und auf der Seite passiert nichts — genau der
 * Zustand, den Kapitel 120 behoben hat, nur eine Ebene tiefer.
 *
 * ### Was hier nicht behauptet wird
 *
 * Warum Kapitel 120 das nicht bemerkt hat: `UploadPicker.plan` liefert fuer
 * eine Mehrfachanfrage `OpenMultiple`, und der Test dazu ist gruen. Nur liest
 * die Aufrufstelle das Ergebnis gar nicht — sie reicht `createIntent()`
 * weiter, das den Mehrfach-Flag selbst setzt, und wertet `plan` nur auf
 * `RejectDirectory` aus. Die Entscheidung war also richtig und folgenlos.
 */
object UploadResult {

    /**
     * Liest die Auswahl des Datei-Dialogs — aus beiden Quellen.
     *
     * Reihenfolge mit Absicht: Erst `ClipData` (Mehrfachauswahl), dann
     * `data` (Einzelauswahl). `ClipData` kann auch bei einer Auswahl gefuellt
     * sein; dann ist sie die vollstaendigere Antwort.
     *
     * `cancelled` muss der Aufrufer entscheiden — hier kommt nur an, ob es
     * eine Auswahl gibt und wie viele Eintraege sie hat.
     */
    fun chosen(hasData: Boolean, dataCount: Int, clipCount: Int): Selection = when {
        // ClipData ist die Quelle fuer Mehrfachauswahl. Sie steht vorn, weil
        // sie auch bei einer Auswahl gefuellt sein kann und dann vollstaendig
        // ist — `data` waere in dem Fall null.
        clipCount > 0 -> Selection.Many(clipCount)
        hasData -> Selection.Many(1)
        else -> Selection.None
    }

    /** Was der Dialog zurueckgegeben hat. */
    sealed class Selection {
        /** Der Nutzer hat abgebrochen — die Seite muss `null` bekommen. */
        object None : Selection()

        /**
         * Eine Auswahl mit [count] Eintraegen.
         *
         * `Many` statt `One`/`Many`: Fuer die Seite ist es derselbe Rueckruf,
         * nur die Laenge unterscheidet sich. Zwei Typen waeren eine
         * Unterscheidung ohne Bedeutung.
         */
        data class Many(val count: Int) : Selection()

        /** Anzahl der Eintraege, oder 0 wenn abgebrochen wurde. */
        val countOrZero: Int
            get() = when (this) {
                None -> 0
                is Many -> count
            }
    }
}
