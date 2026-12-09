package com.threed.app.ui.browser

/**
 * Kapitel 120: Datei-Uploads der Seite, die nie stattfanden.
 *
 * Viele 3D-Dienste lassen Modelle **hochladen** — Sketchfab, Spline,
 * glTF-Viewer im „Open file"-Modus. Alle tun das über ein
 * `<input type="file">` oder eine JavaScript-API, und alle landen bei
 * `WebChromeClient.onShowFileChooser`.
 *
 * Diese App überschreibt den Callback nicht. Die Doku ist dazu eindeutig:
 *
 * > The default behavior is that WebView will **cancel all file requests**.
 *
 * Der Nutzer tippt auf „Modell hochladen", und es passiert **nichts**. Kein
 * Dialog, keine Meldung, kein Fehler im Log — der Knopf ist einfach tot. Das
 * ist der unangenehmste Fehlertyp: Aus Sicht der App ist alles in Ordnung.
 *
 * Für diese App wiegt das schwer. Sie lebt davon, dass der Nutzer auf fremden
 * Seiten unterwegs ist; eine Seite, die ihn ohne Rückmeldung aussperrt, sieht
 * wie ein Fehler der App aus. Und genau die Seiten mit 3D-Editor sind die
 * Seiten, die Uploads anbieten.
 *
 * Was hier nicht passiert: Die Datei wird **nicht** selbst gelesen. Ein
 * Datei-Auswahldialog wird geöffnet, der Nutzer wählt, und die URI geht zurück
 * an die Seite. Die WebView hat laut Doku Zugriff auf alle Dateien, die die App
 * auch hat — es ist Sache der Seite, was sie damit tut.
 *
 * Eine eigene, Compose-freie Klasse, damit die Entscheidung prüfbar ist: Ob
 * ein Dialog nötig ist, hängt an den Angaben der Seite (mehrere Dateien,
 * Verzeichnis) und nicht an Android-Typen.
 */
object UploadPicker {

    /**
     * Was die Seite angefragt hat.
     *
     * Bewusst nur die Angaben, die die Entscheidung beeinflussen. Die
     * `acceptTypes` der Seite werden **nicht** gefiltert: Ein 3D-Dienst fragt
     * oft den Sammeltyp fuer Modelle an, und Android kennt ihn nicht — ein Filter nach
     * einem unbekannten Typ zeigt einen leeren Dateidialog, und der Nutzer
     * sieht sein Modell nicht, obwohl es da ist.
     */
    data class Request(
        /** Die Seite möchte mehrere Dateien (z. B. `.gltf` und Texturen). */
        val allowMultiple: Boolean,
        /** Die Seite möchte ein ganzes Verzeichnis. */
        val allowDirectory: Boolean
    )

    /** Was der Aufrufer tun soll. */
    sealed class Plan {
        /** Einen Datei-Dialog öffnen, der mehrere Dateien zulässt. */
        object OpenMultiple : Plan()

        /** Einen Datei-Dialog für genau eine Datei öffnen. */
        object OpenSingle : Plan()

        /**
         * Die Seite will ein Verzeichnis.
         *
         * Android kann das (ab API 21 mit `ACTION_OPEN_DOCUMENT_TREE`), aber
         * nicht mit demselben Rückgabewert: `FileChooserParams.parseResult`
         * erwartet Datei-URIs, kein Verzeichnis. Ein Verzeichnis
         * zurückzugeben, das die Seite als Datei liest, wäre ein Fehler, der
         * erst auf der Seite auffällt.
         *
         * Deshalb: absagen **und melden**. Ein stilles Absagen wäre genau der
         * Zustand, den dieses Kapitel behebt.
         */
        object RejectDirectory : Plan()
    }

    fun plan(request: Request): Plan = when {
        request.allowDirectory -> Plan.RejectDirectory
        request.allowMultiple -> Plan.OpenMultiple
        else -> Plan.OpenSingle
    }
}
