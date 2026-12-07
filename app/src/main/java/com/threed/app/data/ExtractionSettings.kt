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
        val maxModelSizeMb: Int = 0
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
        maxModelSizeMb = prefs.getInt(KEY_MAXSIZE, 0)
    )

    fun setSceneExport(enabled: Boolean) = update { it.copy(sceneExport = enabled) }
    fun setNetworkIntercept(enabled: Boolean) = update { it.copy(networkIntercept = enabled) }
    fun setJsHook(enabled: Boolean) = update { it.copy(jsHook = enabled) }
    fun setDomScan(enabled: Boolean) = update { it.copy(domScan = enabled) }
    fun setWebGlBuffers(enabled: Boolean) = update { it.copy(webGlBuffers = enabled) }
    fun setDecodeCompressed(enabled: Boolean) = update { it.copy(decodeCompressed = enabled) }
    fun setTimeoutSeconds(seconds: Int) = update { it.copy(downloadTimeoutSeconds = seconds) }
    fun setMaxModelSizeMb(mb: Int) = update { it.copy(maxModelSizeMb = mb) }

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
        }
    }

    private companion object {
        const val KEY_SCENE = "strat_scene_export"
        const val KEY_NETWORK = "strat_network"
        const val KEY_JS = "strat_js_hook"
        const val KEY_DOM = "strat_dom_scan"
        const val KEY_WEBGL = "strat_webgl"
        const val KEY_DECODE = "decode_compressed"
        const val KEY_TIMEOUT = "download_timeout"
        const val KEY_MAXSIZE = "max_model_size_mb"
    }
}
