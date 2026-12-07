package com.threed.app.data

import android.webkit.CookieManager
import com.threed.app.data.db.ExtractedModelDao
import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.extraction.GlbParser
import com.threed.app.extraction.ModelDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Single Source of Truth für extrahierte Modelle.
 * Kümmert sich um: Speichern, Nachladen per URL (mit WebView-Cookies),
 * Metadaten-Parsing (GlbParser) und DB-Einträge.
 */
class ModelRepository(
    private val dao: ExtractedModelDao,
    private val fileStore: ModelFileStore
) {

    fun observeModels(): Flow<List<ExtractedModelEntity>> = dao.observeAll()

    suspend fun getModel(id: Long): ExtractedModelEntity? = dao.getById(id)

    /**
     * Speichert bereits vorhandene Modell-Bytes (aus JS-Hook / Szene-Export).
     */
    suspend fun saveFromBytes(
        bytes: ByteArray,
        sourceUrl: String,
        sourcePage: String,
        format: String,
        extractionSource: String,
        name: String? = null
    ): ExtractedModelEntity = withContext(Dispatchers.IO) {
        val file = fileStore.saveModel(bytes, format)
        insertRecord(file, sourceUrl, sourcePage, format, extractionSource, name)
    }

    /**
     * Lädt ein Modell per URL nach (Strategie B/D).
     * Sendet die Cookies der WebView mit, damit signierte/authentifizierte
     * URLs funktionieren.
     */
    suspend fun downloadFromUrl(
        url: String,
        sourcePage: String,
        extractionSource: String
    ): ExtractedModelEntity = withContext(Dispatchers.IO) {
        val cookieHeader = CookieManager.getInstance().getCookie(url) ?: ""
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
            )
            setRequestProperty("Referer", sourcePage)
            if (cookieHeader.isNotEmpty()) setRequestProperty("Cookie", cookieHeader)
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download fehlgeschlagen: HTTP $code")
            }
            val format = ModelDetector.formatFromUrl(url)
            val file = connection.inputStream.use { stream ->
                fileStore.saveModelStream(stream, format)
            }
            insertRecord(file, url, sourcePage, format, extractionSource, null)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun insertRecord(
        file: File,
        sourceUrl: String,
        sourcePage: String,
        format: String,
        extractionSource: String,
        name: String?
    ): ExtractedModelEntity {
        // Metadaten aus dem GLB parsen (nur bei GLB sinnvoll)
        val stats = if (format == "glb") GlbParser.parse(file) else GlbParser.Stats()

        val entity = ExtractedModelEntity(
            name = name ?: ModelDetector.nameFromUrl(sourceUrl),
            sourceUrl = sourceUrl,
            sourcePage = sourcePage,
            format = format,
            extractionSource = extractionSource,
            sizeBytes = file.length(),
            filePath = file.absolutePath,
            vertexCount = stats.vertexCount,
            triangleCount = stats.triangleCount,
            meshCount = stats.meshCount,
            nodeCount = stats.nodeCount,
            materialCount = stats.materialCount,
            textureCount = stats.textureCount,
            animationCount = stats.animationCount,
            hasSkins = stats.hasSkins,
            hasMorphTargets = stats.hasMorphTargets,
            imageCount = stats.imageCount,
            cameraCount = if (stats.hasCameras) 1 else 0,
            hasLights = stats.hasLights,
            gltfVersion = stats.generatorVersion,
            compression = stats.compression,
            generator = stats.generator,
            copyright = stats.copyright,
            extensionsUsed = stats.extensionsUsed?.joinToString(",")
        )
        val id = dao.insert(entity)
        lastSavedModelId = id
        return entity.copy(id = id)
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    /**
     * Setzt das Vorschaubild für ein Modell (Screenshot des Viewers
     * zum Zeitpunkt der Extraktion).
     */
    suspend fun setThumbnail(id: Long, pngBytes: ByteArray): File =
        withContext(Dispatchers.IO) {
            val file = fileStore.saveThumbnail(pngBytes)
            dao.setThumbnail(id, file.absolutePath)
            file
        }

    /** ID des zuletzt gespeicherten Modells (für Thumbnail-Zuordnung). */
    @Volatile
    var lastSavedModelId: Long? = null
        private set

    suspend fun delete(model: ExtractedModelEntity) {
        fileStore.delete(model.filePath)
        model.thumbnailPath?.let { fileStore.delete(it) }
        dao.delete(model)
    }

    suspend fun export(model: ExtractedModelEntity): android.net.Uri? =
        withContext(Dispatchers.IO) {
            fileStore.exportToDownloads(File(model.filePath), "${model.name}.glb")
        }

    suspend fun totalSizeBytes(): Long = dao.totalSizeBytes()
    suspend fun count(): Int = dao.count()
}
