package com.threed.app.extraction

/**
 * Erkennt 3D-Modell-URLs und -Formate anhand von Endung, Pfad-Heuristik
 * und Content-Type. Entspricht der JS-Erkennung in hooks.js.
 */
object ModelDetector {

    private val MODEL_EXTENSIONS = listOf(
        "glb", "gltf", "bin", "obj", "mtl", "fbx", "usdz", "usd",
        "stl", "ply", "dae", "3mf", "splat", "spz", "zip"
    )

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
        if (bytes.size < 12) return false
        return bytes[0] == 0x67.toByte() && // 'g'
            bytes[1] == 0x6C.toByte() && // 'l'
            bytes[2] == 0x54.toByte() && // 'T'
            bytes[3] == 0x46.toByte() // 'F'
    }
}
