package com.threed.app.extraction

/**
 * Kapitel 141: Wann gilt eine HTML-Injektion noch fuer die aktuelle Seite?
 *
 * Der Befund: `hooksInjectedForCurrentPage` in `ExtractorWebViewClient` wurde
 * gesetzt, sobald `shouldInterceptRequest` die Hooks in eine HTML-Antwort
 * einsetzte — und **nie zurueckgesetzt**. Der Name sagt „for current page",
 * das Verhalten war „irgendwann einmal injiziert".
 *
 * Was das anrichtet, haengt an einer zweiten Stelle: `onPageFinished` reicht
 * die Hooks per `evaluateJavascript` nach, wenn sie nicht schon in der Seite
 * steckten. Genau das ist der Fall bei POST-Formularen, Weiterleitungen,
 * Fehlercodes und komprimierten Antworten — also **nach jedem Login** und auf
 * vielen Seiten ohne Injektion.
 *
 * Gemessen im Modell: Seite 1 injiziert, danach drei Seiten ohne Injektion
 * (POST, Weiterleitung, Modellseite) — alle drei meldeten „keine Injektion",
 * weil das Flag von Seite 1 stehen blieb. Dort fehlten die Hooks komplett,
 * und „Extrahieren" fand nichts.
 *
 * Die Lebensdauer ist eine eigene Entscheidung, keine Eigenschaft eines
 * WebView-Callbacks. Darum steht sie hier und ist ohne Geraet pruefbar —
 * wie [HookPlacement] fuer den Nachbarfall (Kapitel 118).
 */
class HookLifetime {

    @Volatile
    private var injected = false

    /** true, wenn die Hooks fuer die aktuelle Seite schon in der Seite stecken. */
    val isInjected: Boolean get() = injected

    /**
     * Die Hooks wurden in diese Seite eingesetzt.
     *
     * Ein `false`-Argument ist kein Fehler: [HookPlacement] kann eine Seite
     * unveraendert zurueckgeben (Kapitel 118). Dann gilt die Injektion
     * ausdruecklich **nicht** fuer diese Seite, und der Nachreich-Fallback
     * muss greifen.
     */
    fun markInjected(placed: Boolean) {
        injected = placed
    }

    /**
     * Eine neue Seite beginnt. Die Lage der vorigen Seite gilt nicht mehr.
     *
     * Der Befund war genau das Fehlen dieses Aufrufs an `onPageStarted`.
     */
    fun newPage() {
        injected = false
    }

    /**
     * Braucht diese Seite die Hooks per `evaluateJavascript` nachgereicht?
     *
     * @param jsHooksEnabled ob die JS-Strategie in den Einstellungen an ist
     */
    fun needsLateInjection(jsHooksEnabled: Boolean): Boolean =
        jsHooksEnabled && !injected
}
