package com.threed.app.extraction

import java.net.HttpURLConnection
import java.net.URL

/**
 * Laedt Geschwisterdateien einer `.gltf` nach.
 *
 * Warum eine eigene Stelle: Die Bytes kommen aus dem Netz, aber der
 * Repacker soll ohne Android und ohne Netz testbar bleiben. Deshalb bekommt
 * [GltfRepacker.repack] nur eine Funktion `(name) -> ByteArray?`; diese
 * Klasse baut sie.
 *
 * Die Verbindung uebernimmt Cookies und Referer der WebView — viele
 * CDNs liefern Modelle nur mit gueltiger Herkunft aus, und ohne sie kaeme
 * statt des Buffers eine Fehlerseite an.
 */
object GltfSiblingLoader {

    /** Obergrenze je Datei. Ein 200-MB-Buffer kann nicht sinnvoll gemeint sein. */
    const val MAX_FILE_BYTES = GltfRepacker.MAX_BUFFER_BYTES

    /**
     * Baut die Lesefunktion fuer [GltfRepacker.repack].
     *
     * @param gltfUrl absolute URL der `.gltf` — Basis fuer relative Verweise
     * @param cookie liefert das Cookie fuer eine URL (WebView)
     * @param referer Wert fuer den `Referer`-Header
     */
    fun reader(
        gltfUrl: String,
        cookie: (String) -> String = { "" },
        referer: String = gltfUrl
    ): (String) -> ByteArray? {
        // Ein Verweis kann mehrfach auftauchen (Buffer und Textur teilen sich
        // manchmal eine Datei) — dann nur einmal laden.
        val cache = HashMap<String, ByteArray?>()
        val pairs = LinkedHashMap<String, String>()
        return { relative ->
            val absolute = pairs.getOrPut(relative) {
                GltfSiblings.resolve(gltfUrl, relative) ?: ""
            }
            if (absolute.isEmpty()) {
                null
            } else {
                cache.getOrPut(absolute) { fetch(absolute, cookie, referer) }
            }
        }
    }

    /**
     * Laedt eine Datei vollstaendig in den Speicher.
     *
     * @return Inhalt oder null bei Fehler, Fehlerseite oder Ueberschreitung
     */
    fun fetch(url: String, cookie: (String) -> String, referer: String): ByteArray? = try {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            if (referer.isNotEmpty()) setRequestProperty("Referer", referer)
            val value = cookie(url)
            if (value.isNotEmpty()) setRequestProperty("Cookie", value)
        }
        try {
            if (connection.responseCode !in 200..299) {
                null
            } else {
                val declared = connection.contentLengthLong
                if (declared > MAX_FILE_BYTES) {
                    null
                } else {
                    connection.inputStream.use { stream ->
                        val bytes = stream.readBytes()
                        // Auch ohne Content-Length begrenzen: erst lesen, dann
                        // pruefen waere schon zu spaet fuer den Speicher.
                        bytes.takeIf { it.size.toLong() <= MAX_FILE_BYTES }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    } catch (_: Exception) {
        null
    }

    /** Erkennt eine HTML-Fehlerseite, die als Buffer angekommen ist. */
    fun looksLikeHtml(bytes: ByteArray): Boolean =
        ModelVerdict.looksLikeHtml(bytes.copyOf(minOf(bytes.size, 256)))

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0 Mobile Safari/537.36"
}
