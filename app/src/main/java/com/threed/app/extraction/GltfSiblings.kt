package com.threed.app.extraction

/**
 * Loest die relativen Verweise einer glTF-JSON gegen ihre eigene URL auf.
 *
 * Der Fall: `scene.gltf` verweist auf `chair.bin` und `textures/base.png`.
 * Diese Namen sind relativ zur **URL der JSON**, nicht relativ zur Startseite
 * und nicht relativ zum Verzeichnis der App. Wer sie gegen die falsche Basis
 * aufloest, laedt stillschweigend eine 404-Seite als Buffer herunter — und
 * baut daraus ein GLB, das aussieht wie ein Modell, aber keines ist.
 *
 * Nach RFC 3986 gilt:
 *  - `textures/base.png` → ersetze den letzten Pfadabschnitt der Basis
 *  - `../x.bin` → eine Ebene hoeher (auch mehrfach, nie ueber den Host hinaus)
 *  - `/x.bin` → absolut auf demselben Host
 *  - `https://…` → bereits absolut, unveraendert
 *
 * Die Abfrage (`?v=2`) der Basis wird **nicht** uebernommen: Sie gehoert zur
 * JSON, nicht zu den Dateien daneben.
 */
object GltfSiblings {

    /**
     * Loest [uri] gegen [baseUrl] auf.
     *
     * @return absolute URL, oder null wenn [uri] nicht aufloesbar ist
     *         (z. B. `..` ueber den Host hinaus oder eine Basis ohne Schema).
     */
    fun resolve(baseUrl: String, uri: String): String? {
        val trimmed = uri.trim()
        if (trimmed.isEmpty()) return null
        // Bereits absolut (auch protokollrelativ, das braucht die Basis).
        val lower = trimmed.lowercase()
        if (lower.startsWith("//")) {
            val scheme = schemeOf(baseUrl) ?: return null
            return "$scheme:$trimmed"
        }
        if (SCHEME.matches(trimmed)) return trimmed

        // Nur echte Netz-Adressen als Basis: Eine synthetische Quelle wie
        // `scene-export://…` hat keine Geschwisterdateien im Netz.
        val origin = originOf(baseUrl) ?: return null
        if (lower.startsWith("/")) return origin + trimmed

        val path = pathOf(baseUrl)
        val segments = path.split('/').filter { it.isNotEmpty() }.toMutableList()
        // Letzter Abschnitt ist der Dateiname und faellt weg.
        if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)

        for (part in trimmed.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> {
                    // Nie ueber den Wurzelpunkt hinaus.
                    if (segments.isEmpty()) return null
                    segments.removeAt(segments.lastIndex)
                }
                else -> segments += part
            }
        }
        return origin + "/" + segments.joinToString("/")
    }

    /** Alle Geschwisterdateien einer glTF als absolute URLs. */
    fun urlsFor(baseUrl: String, needed: List<String>): List<Pair<String, String>> =
        needed.mapNotNull { relative ->
            resolve(baseUrl, relative)?.let { relative to it }
        }

    private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")

    private fun schemeOf(url: String): String? =
        SCHEME.find(url)?.value?.substringBefore("://")

    /** `https://host` inklusive abweichendem Port. */
    private fun originOf(url: String): String? {
        val match = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://([^/?#]*)").find(url) ?: return null
        val scheme = match.groupValues[1].lowercase()
        val host = match.groupValues[2]
        if (scheme != "http" && scheme != "https") return null
        if (host.isEmpty()) return null
        return "$scheme://$host"
    }

    /** Pfad der Basis ohne Abfrage und Fragment, immer mit fuehrendem `/`. */
    private fun pathOf(url: String): String {
        val withoutScheme = url.substringAfter("://", url)
        val hostEnd = withoutScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val rawPath = if (hostEnd < 0) {
            "/"
        } else {
            withoutScheme.substring(hostEnd)
        }.substringBefore('?').substringBefore('#')
        return if (rawPath.startsWith("/")) rawPath else "/$rawPath"
    }
}
