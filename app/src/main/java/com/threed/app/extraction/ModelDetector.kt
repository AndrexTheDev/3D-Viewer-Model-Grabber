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
        "stl", "ply", "dae", "3mf", "splat", "spz", "zip"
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

    private val MODEL_PATH_HINTS = listOf("model", "mesh", "asset", "3d", "geometry", "scene")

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

    /** Heuristik: Pfad enthält Modell-Begriffe (z. B. /models/shoe). */
    fun looksLikeModelPath(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return MODEL_PATH_HINTS.any { clean.contains(it) }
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
     * Format ausschließlich über Magic Bytes. Gibt null zurück, wenn
     * die Bytes zu keinem bekannten Format passen.
     */
    fun sniffFormat(bytes: ByteArray): String? {
        if (bytes.size < 4) return null
        if (isGlb(bytes)) return "glb"
        // glTF (JSON) beginnt mit "{" und enthält "asset"
        if (bytes[0] == '{'.code.toByte()) return "gltf"
        // USDZ ist ein ZIP ohne Kompression der ersten Datei
        if (hasMagic(bytes, "PK\u0003\u0004")) {
            // GLB in ZIP? Nein — ZIP kann USDZ, 3MF oder ein Archiv sein.
            return "zip"
        }
        if (hasMagic(bytes, "Kaydara FBX Binary")) return "fbx"
        // STL im ASCII-Format
        if (hasMagic(bytes, "solid ")) return "stl"
        if (hasMagic(bytes, "ply")) return "ply"
        return null
    }
}
