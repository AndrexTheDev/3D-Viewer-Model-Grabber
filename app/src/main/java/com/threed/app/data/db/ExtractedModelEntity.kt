package com.threed.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Ein extrahiertes 3D-Modell.
 * Die GLB-Datei selbst liegt im [com.threed.app.data.ModelFileStore],
 * hier stehen Metadaten + Statistiken (aus dem GlbParser).
 */
@Entity(tableName = "extracted_models")
data class ExtractedModelEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Anzeigename (aus URL-Dateiname oder Seitentitel abgeleitet) */
    val name: String,

    /** Quell-URL, von der das Modell stammt */
    val sourceUrl: String,

    /** Seite, auf der es gefunden wurde */
    val sourcePage: String,

    /** Format: glb, gltf, obj, fbx, usdz, stl, ply, … */
    val format: String,

    /** Wie es extrahiert wurde: scene-export, fetch, xhr, blob-url, network, dom-scan */
    val extractionSource: String,

    /** Dateigröße in Bytes */
    val sizeBytes: Long,

    /** Pfad der GLB-Datei im internen Speicher */
    val filePath: String,

    /** Pfad des Thumbnails (PNG), nullable */
    val thumbnailPath: String? = null,

    // --- Statistiken aus dem GLB (GlbParser) ---
    val vertexCount: Long? = null,
    val triangleCount: Long? = null,
    val meshCount: Int? = null,
    val nodeCount: Int? = null,
    val materialCount: Int? = null,
    val textureCount: Int? = null,
    val animationCount: Int? = null,
    val hasSkins: Boolean = false,
    val hasMorphTargets: Boolean = false,

    /** Erkannte Kompression: draco / meshopt / ktx2 / none */
    val compression: String = "none",

    /** asset.generator aus dem GLB-JSON */
    val generator: String? = null,

    /** asset.copyright aus dem GLB-JSON */
    val copyright: String? = null,

    /** Anzahl eingebetteter Bilder */
    val imageCount: Int? = null,

    /** Anzahl Kameras */
    val cameraCount: Int? = null,

    /** Punctual Lights vorhanden */
    val hasLights: Boolean = false,

    /** glTF-Generatorversion (asset.version) */
    val gltfVersion: String? = null,

    /** Verwendete glTF-Extensions (kommagetrennt) */
    val extensionsUsed: String? = null,

    /** Zeitpunkt der Extraktion */
    val extractedAt: Long = System.currentTimeMillis(),

    /** Favorit */
    val isFavorite: Boolean = false
)
