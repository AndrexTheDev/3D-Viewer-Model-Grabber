package com.threed.app.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistente Extraktions-Einstellungen (SharedPreferences).
 *
 * Steuert, welche Strategien die Extraktions-Engine verwendet.
 * Die Werte sind sofort im laufenden Betrieb wirksam, weil die Engine
 * bei jeder Anfrage [current] liest.
 */
class ExtractionSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("threed_settings", Context.MODE_PRIVATE)

    data class Values(
        /** Strategie A: Szene über Three.js/Babylon exportieren */
        val sceneExport: Boolean = true,
        /** Strategie B: Netzwerk-Interception (shouldInterceptRequest) */
        val networkIntercept: Boolean = true,
        /** Strategie C: JS-Hooking (fetch/XHR/blob) */
        val jsHook: Boolean = true,
        /** Strategie D: DOM-Scanning */
        val domScan: Boolean = true,
        /** Strategie E: WebGL-Puffer aufzeichnen */
        val webGlBuffers: Boolean = true,
        /** Komprimierte Modelle (Draco/meshopt/KTX2) beim Speichern entpacken */
        val decodeCompressed: Boolean = true,
        /** Download-Timeout in Sekunden */
        val downloadTimeoutSeconds: Int = 120,
        /** Maximale Modellgröße in MB (0 = unbegrenzt) */
        val maxModelSizeMb: Int = 0,
        /**
         * Adresse, die beim Start und über „Startseite" geladen wird.
         * Leer = die eingebaute Beispielseite.
         */
        val startUrl: String = "",
        /** Suchmaschine für Eingaben ohne Domain; {q} wird ersetzt. */
        val searchTemplate: String = DEFAULT_SEARCH
    )

    private val _values = MutableStateFlow(load())
    val values: StateFlow<Values> = _values.asStateFlow()

    /** Aktueller Stand — direkt aus dem StateFlow, ohne Collect. */
    val current: Values get() = _values.value

    private fun load(): Values = Values(
        sceneExport = prefs.getBoolean(KEY_SCENE, true),
        networkIntercept = prefs.getBoolean(KEY_NETWORK, true),
        jsHook = prefs.getBoolean(KEY_JS, true),
        domScan = prefs.getBoolean(KEY_DOM, true),
        webGlBuffers = prefs.getBoolean(KEY_WEBGL, true),
        decodeCompressed = prefs.getBoolean(KEY_DECODE, true),
        downloadTimeoutSeconds = prefs.getInt(KEY_TIMEOUT, 120),
        maxModelSizeMb = prefs.getInt(KEY_MAXSIZE, 0),
        startUrl = prefs.getString(KEY_START_URL, "").orEmpty(),
        searchTemplate = prefs.getString(KEY_SEARCH, DEFAULT_SEARCH).orEmpty()
            .ifBlank { DEFAULT_SEARCH }
    )

    fun setSceneExport(enabled: Boolean) = update { it.copy(sceneExport = enabled) }
    fun setNetworkIntercept(enabled: Boolean) = update { it.copy(networkIntercept = enabled) }
    fun setJsHook(enabled: Boolean) = update { it.copy(jsHook = enabled) }
    fun setDomScan(enabled: Boolean) = update { it.copy(domScan = enabled) }
    fun setWebGlBuffers(enabled: Boolean) = update { it.copy(webGlBuffers = enabled) }
    fun setDecodeCompressed(enabled: Boolean) = update { it.copy(decodeCompressed = enabled) }
    fun setTimeoutSeconds(seconds: Int) = update { it.copy(downloadTimeoutSeconds = seconds) }
    fun setMaxModelSizeMb(mb: Int) = update { it.copy(maxModelSizeMb = mb) }

    /**
     * Startseite setzen. Leer bedeutet „eingebaute Beispielseite".
     *
     * Eine Adresse ohne Schema wird ergänzt, damit „sketchfab.com" nicht als
     * relativer Pfad geladen wird (die Seite bliebe leer).
     */
    fun setStartUrl(url: String) = update { it.copy(startUrl = normalizeStartUrl(url)) }

    /** Suchmaschine setzen; ohne Platzhalter wird „{q}" ergänzt. */
    fun setSearchTemplate(template: String) =
        update { it.copy(searchTemplate = normalizeSearchTemplate(template)) }

    private fun update(transform: (Values) -> Values) {
        val newValues = transform(_values.value)
        _values.value = newValues
        prefs.edit {
            putBoolean(KEY_SCENE, newValues.sceneExport)
            putBoolean(KEY_NETWORK, newValues.networkIntercept)
            putBoolean(KEY_JS, newValues.jsHook)
            putBoolean(KEY_DOM, newValues.domScan)
            putBoolean(KEY_WEBGL, newValues.webGlBuffers)
            putBoolean(KEY_DECODE, newValues.decodeCompressed)
            putInt(KEY_TIMEOUT, newValues.downloadTimeoutSeconds)
            putInt(KEY_MAXSIZE, newValues.maxModelSizeMb)
            putString(KEY_START_URL, newValues.startUrl)
            putString(KEY_SEARCH, newValues.searchTemplate)
        }
    }

    companion object {
        private const val KEY_SCENE = "strat_scene_export"
        private const val KEY_NETWORK = "strat_network"
        private const val KEY_JS = "strat_js_hook"
        private const val KEY_DOM = "strat_dom_scan"
        private const val KEY_WEBGL = "strat_webgl"
        private const val KEY_DECODE = "decode_compressed"
        private const val KEY_TIMEOUT = "download_timeout"
        private const val KEY_MAXSIZE = "max_model_size_mb"
        private const val KEY_START_URL = "start_url"
        private const val KEY_SEARCH = "search_template"

        /** DuckDuckGo: keine Suchhistorie-Verknüpfung mit einem Konto. */
        const val DEFAULT_SEARCH = "https://duckduckgo.com/?q={q}"

        /** Ergänzt fehlendes Schema und prüft grob, ob es eine URL ist. */
        fun normalizeStartUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
            // Kein Leerzeichen und mindestens ein Punkt → Domain
            if (!trimmed.contains(' ') && trimmed.contains('.')) return "https://$trimmed"
            return trimmed
        }

        /**
         * Stellt sicher, dass die Suchvorlage brauchbar ist.
         *
         * Regeln, jede aus einem konkreten Fehlerfall:
         *
         * 1. **Jedes Schema bleibt stehen.** Frueher wurde „https://" an
         *    alles angehaengt, was nicht mit „http" beginnt — aus
         *    `file:///…` wurde damit `https://file:///…`, eine unbrauchbare
         *    Adresse.
         * 2. **Ohne Schema wird https ergaenzt**, aber nur bei einer
         *    Domain-artigen Eingabe.
         * 3. **Der Platzhalter wird nicht verdoppelt.** Enthaelt die
         *    Vorlage schon `?q=` oder `&q=` ohne `{q}`, wird dieser Parameter
         *    ergaenzt statt ein zweiter angehaengt.
         * 4. **Der Pfad-Trenner kommt nur, wenn wirklich kein Pfad da ist.**
         */
        fun normalizeSearchTemplate(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return DEFAULT_SEARCH

            // 1/2: Schema erkennen — nur ergaenzen, wenn keines da ist.
            val hasScheme = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://""").containsMatchIn(trimmed)
            var normalized = if (hasScheme) trimmed else "https://$trimmed"

            // 3: Pfad-Trenner ergaenzen, wenn direkt nach dem Host die Query
            // kommt. Bei "https://search.example?q=…" fehlt der "/".
            val afterScheme = normalized.substringAfter("://")
            if (!afterScheme.contains('/')) {
                val host = afterScheme.substringBefore('?')
                val query = afterScheme.removePrefix(host)
                normalized = normalized.substringBefore("://") + "://" + host + "/" + query
            }

            // 4: Platzhalter sichern, ohne einen vorhandenen zu verdoppeln.
            if (normalized.contains("{q}")) return normalized

            val queryStart = normalized.indexOf('?')
            if (queryStart >= 0) {
                // Schon eine Query: nur ergaenzen, wenn kein q-Parameter da ist.
                val query = normalized.substring(queryStart + 1)
                val hasQParam = query.split('&').any {
                    val name = it.substringBefore('=').trim()
                    name == "q" || name == "query"
                }
                return if (hasQParam) "$normalized{q}" else "$normalized&q={q}"
            }
            return if (normalized.endsWith("/")) {
                "${normalized}?q={q}"
            } else {
                "${normalized}/?q={q}"
            }
        }
    }
}
