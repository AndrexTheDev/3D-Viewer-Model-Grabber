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

    /**
     * Anzahl der Skins (Rigging-Objekte).
     *
     * Der Befund: Der Parser kannte `skinCount`, die Entity nur
     * `hasSkins`. Ein Modell mit vier unabhaengigen Skeletten war damit von
     * einem mit einem nicht zu unterscheiden — und `hasSkins` beantwortet
     * eine andere Frage als die Zahl.
     */
    val skinCount: Int? = null,

    /** Steht im GLB ein nicht-leerer `extras`-Block (Metadaten)? */
    val hasExtras: Boolean = false,

    /** Erkannte Kompression: draco / meshopt / ktx2 / none */
    val compression: String = "none",

    /** asset.generator aus dem GLB-JSON */
    val generator: String? = null,

    /** asset.copyright aus dem GLB-JSON */
    val copyright: String? = null,

    /** Anzahl eingebetteter Bilder */
    val imageCount: Int? = null,

    /** Anzahl der Primitive ueber alle Meshes. */
    val primitiveCount: Int? = null,

    /**
     * Punktwolken und Linien.
     *
     * Eigene Spalten, weil beides **kein** Dreiecksnetz ist: Eine
     * Punktwolke hat keine Flaechen, ein Linienmodell keine. Wer sie als
     * "Dreiecke" zaehlt, behauptet Geometrie, die es nicht gibt — und in
     * der Detailansicht stand dann eine Zahl, die zu keinem Betrachter
     * passt.
     */
    val pointCount: Long? = null,
    val lineCount: Long? = null,

    /** Anzahl Kameras */
    val cameraCount: Int? = null,

    /** Punctual Lights vorhanden */
    val hasLights: Boolean = false,

    /**
     * glTF-Version, die das Asset anspricht (`asset.version`).
     *
     * Der Kommentar hiess frueher "glTF-Generatorversion" und widersprach
     * sich selbst: `asset.version` ist laut Schema die glTF-Version, das
     * Werkzeug steht in `asset.generator` (siehe `generator`).
     */

    val gltfVersion: String? = null,


    /** Verwendete glTF-Extensions (kommagetrennt) */
    val extensionsUsed: String? = null,

    /**
     * **Erforderliche** glTF-Extensions (kommagetrennt).
     *
     * Der Unterschied ist nicht akademisch: `extensionsUsed` heisst "kann
     * vorkommen, ignoriere es notfalls", `extensionsRequired` heisst "ohne
     * mich ist das Modell nicht darstellbar". Die App kannte nur die erste
     * Liste — und damit war ein Modell, das ein Betrachter gar nicht
     * oeffnen kann, von einem unproblematischen nicht zu unterscheiden.
     * Die Information lag im GLB (`extensionsRequired`) und wurde
     * verworfen.
     */
    val extensionsRequired: String? = null,

    /** Zeitpunkt der Extraktion */
    val extractedAt: Long = System.currentTimeMillis(),

    /** Favorit */
    val isFavorite: Boolean = false,

    // --- Animation und Rigging ---
    // Bewusst gespeichert und nicht bei jeder Anzeige neu geparst: Der
    // Parser liest zwar nur den JSON-Chunk, aber bei einem 96-MB-Modell
    // ist selbst das fuer eine Listenansicht zu viel.

    /** Anzahl der Animationskanäle (nicht nur der Animationen). */
    val animationChannelCount: Int = 0,

    /** Längste Animationsdauer in Sekunden. */
    val animationDurationSeconds: Double = 0.0,

    /** Animierte Pfade, kommagetrennt: translation,rotation,scale,weights */
    val animationPaths: String? = null,

    /** Anzahl der Gelenke über alle Skins. */
    val jointCount: Int = 0,

    /** Anzahl der Morph-Targets. */
    val morphTargetCount: Int = 0,

    /**
     * Abgeleiteter Zustand: STATIC, RIGGED_POSE_ONLY, BLENDSHAPES_ONLY,
     * ANIMATED_RIG, ANIMATED_OBJECT (siehe AnimationStatus.Kind).
     */
    val animationKind: String = "STATIC",

    /**
     * Auffaelligkeiten aus der Animationsauswertung, als Kennungen
     * (siehe `AnimationInfoKeys`), mit ";" getrennt.
     *
     * Sie wurden bisher berechnet und dann verworfen: Wer ein Modell mit
     * einem Skin ohne Gelenke vor sich hatte, sah nur "3 Animationen".
     * Der Fehler liegt in der Quelle, nicht in der App — man kann ihn
     * nicht beheben, aber man kann ihn benennen, statt ihn zu verschweigen.
     */
    val animationWarnings: String? = null
) {
    /**
     * Die Auffaelligkeiten des Modells als Liste von Kennungen.
     *
     * Wird als Text gespeichert (";"-getrennt, siehe [animationWarnings]),
     * weil Room hier keine Liste kennt und eine eigene Tabelle fuer einen
     * Hinweistext zu viel waere. Kennungen statt Saetze: Die Auswertung weiss
     * nicht, in welcher Sprache die Oberflaeche steht.
     */
    fun parseWarnings(): List<String> =
        animationWarnings?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: emptyList()
}
