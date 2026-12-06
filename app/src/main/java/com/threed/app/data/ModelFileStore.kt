package com.threed.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Speichert extrahierte Modelle im internen Speicher und exportiert
 * sie über MediaStore (Android 10+) in den Download-Ordner.
 * Keine Speicher-Berechtigung nötig.
 */
class ModelFileStore(context: Context) {

    private val appContext: Context = context.applicationContext
    private val modelsDir: File = File(appContext.filesDir, "models").apply { mkdirs() }
    private val thumbsDir: File = File(appContext.cacheDir, "thumbs").apply { mkdirs() }

    /** Schreibt Modell-Bytes in eine Datei und gibt den Pfad zurück. */
    fun saveModel(bytes: ByteArray, extension: String = "glb"): File {
        val file = File(modelsDir, "${System.currentTimeMillis()}_${bytes.size}.$extension")
        FileOutputStream(file).use { it.write(bytes) }
        return file
    }

    /** Schreibt Modell-Bytes aus einem InputStream (Streaming für große Dateien). */
    fun saveModelStream(input: java.io.InputStream, extension: String = "glb"): File {
        val file = File(modelsDir, "${System.currentTimeMillis()}_stream.$extension")
        FileOutputStream(file).use { out ->
            input.copyTo(out, bufferSize = 64 * 1024)
        }
        return file
    }

    fun saveThumbnail(bytes: ByteArray): File {
        val file = File(thumbsDir, "${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { it.write(bytes) }
        return file
    }

    fun delete(filePath: String) {
        File(filePath).delete()
    }

    /**
     * Exportiert die GLB in den öffentlichen Download-Ordner (MediaStore).
     * Gibt die content-URI zurück oder null bei Fehler.
     */
    fun exportToDownloads(source: File, displayName: String): Uri? {
        return try {
            val resolver = appContext.contentResolver
            val values = android.content.ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, "model/gltf-binary")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ThreeD")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            val uri = resolver.insert(collection, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Exception) {
            null
        }
    }

    /** Intent zum Öffnen der Datei in einer anderen App. */
    fun openIntent(file: File): Intent? {
        return try {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "model/gltf-binary")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: Exception) {
            null
        }
    }
}
