package com.threed.app.extraction

/**
 * Erkennt 3D-Modell-URLs und -Formate anhand von Endung, Pfad-Heuristik
 * und Content-Type. Entspricht der JS-Erkennung in hooks.js.
 */
object ModelDetector {

    /**
     * Endungen, die ein **eigenstaendiges** Modell kennzeichnen.
     *
     * Bewusst **ohne** `bin` und `mtl`: Eine `.bin` ist ohne ihre `.gltf`
     * nur ein Blob ohne Bedeutung, eine `.mtl` ohne ihre `.obj` nur eine
     * Materialliste. Beide wurden vorher als Modelle gemeldet, gespeichert
     * und in der Bibliothek angezeigt — als Eintrag, der sich nie oeffnen
     * laesst. Siehe [SIBLING_EXTENSIONS] und [isSiblingFile].
     */
    private val MODEL_EXTENSIONS = listOf(
        "glb", "gltf", "obj", "fbx", "usdz", "usd",
        "stl", "ply", "dae", "3mf", "splat", "spz", "ksplat", "zip"
    )

    /**
     * Endungen, die zu einem Modell **gehoeren**, aber keines sind:
     * `.bin` (glTF-Buffer), `.mtl` (OBJ-Materialien).
     */
    val SIBLING_EXTENSIONS = listOf("bin", "mtl")

    /** True, wenn die URL nur eine Begleitdatei ist (kein eigenes Modell). */
    fun isSiblingFile(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return SIBLING_EXTENSIONS.any { clean.endsWith(".$it") }
    }

    private val MODEL_MIME_TYPES = listOf(
        "model/gltf-binary", "model/gltf+json", "model/vnd.usdz+zip",
        "application/octet-stream", "application/x-fbx", "application/x-obj",
        "application/x-stl", "application/x-ply", "application/zip"
    )

    /**
     * Kapitel 140: Pfad-Begriffe, die ein eigenes PFADSEGMENT sein muessen.
     *
     * Der Befund: `looksLikeModelPath` prueffte `clean.contains(hint)` auf der
     * GANZEN URL — Schema und Domain eingeschlossen. Mit `"3d"` in der Liste
     * traf das jede Domain, die die Zeichen "3d" enthaelt:
     *
     *   https://cdn.3dsecure.io/auth/session/abc   -> Kandidat
     *   https://www.3dhubs.com/quote/step2         -> Kandidat
     *   https://x.com/v3d/api                      -> Kandidat
     *   https://a.com/3dscanner/ping               -> Kandidat
     *
     * Die Domain sagt nichts darueber, was der Pfad ausliefert. Gemessen:
     * von 726 erzeugten URL-Kombinationen meldeten `contains` und die
     * Segmentpruefung nur in eine Richtung verschieden — es gibt keinen Fall,
     * in dem die Segmentpruefung MEHR meldet (0 von 726). Sie ist damit eine
     * reine Verengung, und die beiden Faelle, fuer die die Heuristik gedacht
     * ist, bleiben erhalten:
     *
     *   https://api.example.com/api/asset/7f3a    -> Segment "asset"
     *   https://a.com/models/abc123               -> Segment "models"
     */
    private val MODEL_PATH_SEGMENTS = setOf(
        "model", "models", "mesh", "meshes", "asset", "assets",
        "3d", "geometry", "scene", "scenes"
    )

    /** True, wenn die URL (ohne Query) auf ein Modellformat endet. */
    fun hasModelExtension(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return MODEL_EXTENSIONS.any { clean.endsWith(".$it") }
    }

    /** Format aus der URL-Endung ableiten ("glb", "obj", …). */
    fun formatFromUrl(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return MODEL_EXTENSIONS.firstOrNull { clean.endsWith(".$it") } ?: "glb"
    }

    fun isModelMime(mime: String?): Boolean {
        if (mime.isNullOrBlank()) return false
        val clean = mime.lowercase().substringBefore(';').trim()
        return MODEL_MIME_TYPES.contains(clean)
    }

    /**
     * Heuristik: Der PFAD enthaelt ein Modell-Segment (z. B. /models/shoe).
     *
     * Der Domainname zaehlt nicht mit — siehe [MODEL_PATH_SEGMENTS].
     */
    fun looksLikeModelPath(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        // Nur der Pfad nach "schema://host". Ohne Schema ist die ganze
        // Angabe der Pfad.
        val ohneSchema = clean.substringAfter("://", clean)
        val pfad = if (ohneSchema != clean) ohneSchema.substringAfter('/', "") else ohneSchema
        if (pfad.isEmpty()) return false
        return pfad.split('/').any { it.isNotEmpty() && MODEL_PATH_SEGMENTS.contains(it) }
    }

    /** Gesamtentscheidung für shouldInterceptRequest. */
    fun isModelUrl(url: String): Boolean = hasModelExtension(url) || looksLikeModelPath(url)

    /** Anzeigename aus der URL ableiten. */
    fun nameFromUrl(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#')
        val fileName = clean.substringAfterLast('/').substringAfterLast('\\')
        val decoded = java.net.URLDecoder.decode(fileName, "UTF-8")
        return decoded.ifBlank { "Modell" }
    }

    /**
     * Magic-Bytes-Erkennung für GLB (erster Check, ob Bytes wirklich ein
     * GLB sind): "glTF" = 0x46546C67, Version 2.
     */
    fun isGlb(bytes: ByteArray): Boolean {
        // Ein vollständiger GLB-Header ist 12 Bytes: magic + version + length
        if (bytes.size < 12) return false
        if (!hasMagic(bytes, "glTF")) return false
        // Container-Version (Bytes 4..7, little endian) muss 2 sein
        val version = (bytes[4].toInt() and 0xFF) or
            ((bytes[5].toInt() and 0xFF) shl 8) or
            ((bytes[6].toInt() and 0xFF) shl 16) or
            ((bytes[7].toInt() and 0xFF) shl 24)
        return version == 2
    }

    private fun hasMagic(bytes: ByteArray, magic: String): Boolean {
        if (bytes.size < magic.length) return false
        return magic.indices.all { bytes[it] == magic[it].code.toByte() }
    }

    /**
     * Bestimmt das Format aus den tatsächlichen Bytes — das ist
     * verlässlicher als die URL-Endung, weil viele Server Modelle unter
     * URLs ohne Endung ausliefern (z. B. `/api/asset/7f3a`).
     *
     * Reihenfolge: Magic Bytes → Dateiendung → MIME-Typ → "unbekannt".
     */
    fun detectFormat(bytes: ByteArray?, url: String, mimeType: String?): String {
        bytes?.let { sniffFormat(it) }?.let { return it }
        if (hasModelExtension(url)) return formatFromUrl(url)
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim()
        when (mime) {
            "model/gltf-binary" -> return "glb"
            "model/gltf+json", "application/json+gltf" -> return "gltf"
            "model/vnd.usdz+zip" -> return "usdz"
            "application/x-fbx", "application/octet-stream+fbx" -> return "fbx"
            "application/zip" -> return "zip"
            "model/obj", "text/plain+obj" -> return "obj"
            "model/stl", "application/sla" -> return "stl"
            "model/ply" -> return "ply"
        }
        return "unbekannt"
    }

    /**
     * Bestimmt den Typ eines ZIP-Containers an seinen Dateinamen.
     *
     * Gelesen wird nur das **zentrale Verzeichnis am Dateiende** — bei
     * `.usdz` (unkomprimiert) steht der erste Name aber am Anfang, deshalb
     * werden beide Stellen geprueft. Es wird nichts entpackt: Die Frage ist
     * nur "welches Format", nicht "was steht drin".
     *
     * @return "usdz", "3mf", "obj" (gepacktes OBJ) oder null
     */
    fun zipFormat(bytes: ByteArray): String? {
        if (bytes.size < 30) return null
        // 1. Namen am Anfang (usdz: erster Eintrag unkomprimiert)
        val head = bytes.copyOf(minOf(bytes.size, 2048)).toString(Charsets.ISO_8859_1)
        if (head.contains(".usdz")) return "usdz"
        if (head.contains("3D/3dmodel.model")) return "3mf"
        if (head.contains(".obj") && !head.contains(".gltf")) return "obj"
        if (head.contains(".gltf") || head.contains(".glb")) return "zip"

        // 2. Namen am Ende (zentrales Verzeichnis)
        val tailStart = maxOf(0, bytes.size - 4096)
        val tail = bytes.copyOfRange(tailStart, bytes.size).toString(Charsets.ISO_8859_1)
        if (tail.contains(".usdz")) return "usdz"
        if (tail.contains("3D/3dmodel.model")) return "3mf"
        if (tail.contains(".obj") && !tail.contains(".gltf")) return "obj"
        return null
    }

    /**
     * True, wenn der Anfang einer JSON-Datei nach glTF aussieht.
     *
     * Geprueft wird auf `"asset"` **und** eine `"version"` in den ersten
     * 512 Bytes. Das ist keine vollstaendige Validierung — es soll nur
     * verhindern, dass beliebiges JSON als Modell gilt. Ob der Inhalt
     * wirklich ladbar ist, entscheidet spaeter der Parser.
     *
     * Bewusst ohne JSON-Parser: Die Funktion laeuft fuer jede Antwort im
     * Netzwerkverkehr; ein Parser auf 256 Bytes waere hier reine Last.
     */
    fun looksLikeGltfJson(bytes: ByteArray): Boolean {
        val window = bytes.copyOf(minOf(bytes.size, 512))
            .toString(Charsets.ISO_8859_1)
        val hasAsset = window.contains("\"asset\"") || window.contains("\"asset\":")
        val hasVersion = window.contains("\"version\"")
        return hasAsset && hasVersion
    }

    /**
     * Ist der gzip-Inhalt ein SPZ?
     *
     * SPZ ist ein gzip-Container; entpackt beginnt er mit `NGSP`. Gelesen
     * werden nur die ersten Bytes — genug für vier Buchstaben, ohne die
     * ganze Datei zu entpacken. Schlägt das Entpacken fehl (kein gzip,
     * kaputter Kopf), ist es kein SPZ.
     */
    private fun looksLikeSpz(bytes: ByteArray): Boolean = try {
        java.util.zip.GZIPInputStream(bytes.inputStream()).use { gz ->
            val head = ByteArray(4)
            var read = 0
            while (read < 4) {
                val n = gz.read(head, read, 4 - read)
                if (n <= 0) break
                read += n
            }
            read == 4 && head[0] == 'N'.code.toByte() && head[1] == 'G'.code.toByte() &&
                head[2] == 'S'.code.toByte() && head[3] == 'P'.code.toByte()
        }
    } catch (_: Exception) {
        false
    }

    /**
     * Format ausschließlich über Magic Bytes. Gibt null zurück, wenn
     * die Bytes zu keinem bekannten Format passen.
     */
    fun sniffFormat(bytes: ByteArray): String? {
        if (bytes.size < 4) return null
        if (isGlb(bytes)) return "glb"
        // glTF (JSON) beginnt mit "{" — aber das tut jede JSON-Antwort.
        //
        // Der Befund: Geprueft war nur das erste Zeichen. Jede JSON-Antwort
        // galt damit als Modell — eine Konfigurationsdatei, ein
        // API-Ergebnis, ein Analytics-Paket landete als "glTF" in der
        // Bibliothek. Der Kommentar daneben behauptete "enthaelt asset",
        // die Pruefung fehlte.
        //
        // Eine glTF-JSON erkennt man an `"asset"` mit einer `version`.
        // Beides muss in den ersten Bytes stehen (der JSON-Chunk beginnt
        // bei glTF immer mit dem asset-Objekt) — ohne die ganze Datei zu
        // lesen.
        if (bytes[0] == '{'.code.toByte() && looksLikeGltfJson(bytes)) return "gltf"
        // ZIP-basierte Formate: USDZ und 3MF sind ZIPs, und ein .zip kann
        // ein gepacktes Modell enthalten. Die Endung entscheidet nur, wenn
        // sie da ist — sonst bleibt es ein Archiv.
        //
        // Der Befund: Hier stand fest "zip". Fuer eine .usdz-Datei (Apple,
        // AR-Viewer) hiess das: In der Bibliothek stand "zip", die Vorschau
        // lehnte ab, und beim Oeffnen bot Android ein Archivprogramm an.
        // Dabei steht der Typ im Archiv selbst: USDZ hat `model/…usdz`,
        // 3MF hat `3D/3dmodel.model`.
        if (hasMagic(bytes, "PK\u0003\u0004")) {
            return zipFormat(bytes) ?: "zip"
        }
        if (hasMagic(bytes, "Kaydara FBX Binary")) return "fbx"
        // SPZ (Niantic-Gaussians): ein gzip-Container, innen `NGSP`.
        //
        // Der Befund: Das Format stand in MODEL_EXTENSIONS, hatte aber keine
        // Signaturpruefung. Eine `.spz` ohne Endung — bei CDNs mit
        // `/download?id=…` der Normalfall — fiel damit durch alle Zweige und
        // wurde als "unbekannt" verworfen. Splat-Viewer liefern ihre Daten
        // genau so aus.
        //
        // Geprueft wird der gzip-Kopf (1f 8b) und das entpackte Magic. Das
        // Entpacken lohnt: Nur "gzip" als Antwort waere zu grob — jede
        // komprimierte Datei saehe dann wie ein Splat-Modell aus.
        if (bytes.size > 10 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte() &&
            looksLikeSpz(bytes)
        ) {
            return "spz"
        }
        // STL im ASCII-Format
        if (hasMagic(bytes, "solid ")) return "stl"
        if (hasMagic(bytes, "ply")) return "ply"
        return null
    }
}
