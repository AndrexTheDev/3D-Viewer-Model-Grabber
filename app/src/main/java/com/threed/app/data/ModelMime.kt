package com.threed.app.data

/**
 * MIME-Typ je Modellformat.
 *
 * Eigene, context-freie Datei, damit die Zuordnung testbar ist: Android
 * waehlt die Ziel-App beim Oeffnen anhand des Typs. Ein falscher oder
 * fehlender Typ heisst fuer den Nutzer "keine App gefunden".
 */
object ModelMime {
    const val GLB = "model/gltf-binary"

    fun forFormat(format: String): String = when (format.lowercase()) {
        "glb" -> GLB
        "gltf" -> "model/gltf+json"
        "usdz" -> "model/vnd.usdz+zip"
        "obj" -> "model/obj"
        "stl" -> "model/stl"
        "ply" -> "model/ply"
        "fbx" -> "application/octet-stream"
        "dae" -> "model/vnd.collada+xml"
        "3mf" -> "model/3mf"
        // Gaussian-Splats: kein offizieller Typ bekannt. Ohne Typ bietet
        // Android keine Ziel-App an, deshalb der neutrale Binaertyp.
        "splat" -> "application/octet-stream"
        "spz" -> "application/octet-stream"
        "bin" -> "application/octet-stream"
        "mtl" -> "text/plain"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
}
