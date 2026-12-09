package com.threed.app.ui.browser

/**
 * Merkt sich, ob die JS-Brücke an der aktuellen WebView hängt.
 *
 * Der Befund: Die Buchführung lag als ein einziges `var bridgeAttached` in
 * [BrowserSession]. `onRendererGone()` setzte es zurück, `destroy()` **nicht**.
 *
 * Das ist ein Fehler, der nur nach einer Drehung auftritt — und dort immer:
 *
 * 1. Die Activity wird gedreht. `BrowserSession` liegt im `AppContainer`,
 *    also in der `Application`, und überlebt die Activity.
 * 2. `onDestroy()` der alten Activity ruft `releaseForProcessEnd()`, das ist
 *    `destroy()`: WebView weg, `bridgeAttached` bleibt `true`.
 * 3. `obtain()` baut eine frische WebView.
 * 4. `attachBridgeOnce { … }` sieht `true` und tut **nichts**.
 *
 * Ergebnis: Eine Seite, auf der `window.ThreeDBridge` nicht existiert. Kein
 * erkennbares Modell, kein Melden, keine Speichern-Schaltfläche — bis die App
 * beendet wird. Nichts davon erscheint als Fehler; die Seite mit dem Haken
 * für die Brücke ist einfach stumm.
 *
 * Warum das nur schwer auffällt: Ein `addJavascriptInterface` auf derselben
 * Ansicht **zweimal** wäre der umgekehrte Fehler (jede Meldung doppelt), also
 * ist das Merken richtig — es muss nur an *jeder* Stelle zurückgesetzt
 * werden, an der die WebView verschwindet.
 *
 * Deshalb steht die Buchführung jetzt an einer Stelle mit genau zwei
 * Übergängen: [attach] und [forget].
 */
class BridgeGate {

    /** Hängt die Brücke an der aktuellen WebView? */
    var isAttached: Boolean = false
        private set

    /**
     * Hängt die Brücke an, falls das noch nicht geschah.
     *
     * @param action der eigentliche `addJavascriptInterface`-Aufruf
     * @return `true`, wenn er in diesem Aufruf ausgeführt wurde
     */
    fun attach(action: () -> Unit): Boolean {
        if (isAttached) return false
        action()
        isAttached = true
        return true
    }

    /**
     * Die WebView ist weg — die Brücke hängt an einer Ansicht, die es nicht
     * mehr gibt.
     *
     * Gilt für **beide** Wege, auf denen das passiert: einen abgestürzten
     * Renderer-Prozess und ein zerstörtes Fenster (Drehung, Activity-Ende).
     */
    fun forget() {
        isAttached = false
    }
}
