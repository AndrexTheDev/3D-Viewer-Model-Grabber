package com.threed.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Speichert extrahierte Modelle im internen Speicher und exportiert
 * sie über MediaStore (Android 10+) in den Download-Ordner.
 * Keine Speicher-Berechtigung nötig.
 */
class ModelFileStore(context: Context) {

    companion object {
        const val GLB_MIME = "model/gltf-binary"
    }

    private val appContext: Context = context.applicationContext
    private val modelsDir: File = File(appContext.filesDir, "models").apply { mkdirs() }
    private val thumbsDir: File = File(appContext.cacheDir, "thumbs").apply { mkdirs() }

    /**
     * Eindeutiger Dateiname.
     *
     * Früher wurde nur `System.currentTimeMillis()` verwendet — beim
     * „Alle speichern" entstanden dadurch innerhalb einer Millisekunde
     * mehrere Dateien mit demselben Namen, die einander überschrieben
     * haben (stiller Datenverlust). Jetzt wird zusätzlich ein Zähler
     * hochgezählt und notfalls ein freier Name gesucht.
     */
    private val counter = java.util.concurrent.atomic.AtomicLong(0)

    private fun uniqueFile(dir: File, extension: String, suffix: String = ""): File {
        while (true) {
            val stamp = System.currentTimeMillis()
            val seq = counter.incrementAndGet()
            val file = File(dir, "${stamp}_${seq}${suffix}.$extension")
            if (!file.exists()) return file
        }
    }

    /**
     * Übernimmt eine fertige Datei in den Modellordner — per `renameTo`,
     * also ohne die Bytes durch den Heap zu schicken.
     *
     * Liegt die Quelle auf einem anderen Dateisystem (oder schlägt das
     * Umbenennen fehl), wird gestreamt kopiert und die Quelle erst nach
     * erfolgreichem Kopieren gelöscht.
     */
    fun adoptFile(source: File): File {
        val target = uniqueFile(modelsDir, source.extension.ifBlank { "glb" })
        if (source.renameTo(target)) return target
        source.inputStream().use { input ->
            FileOutputStream(target).use { out -> input.copyTo(out, 256 * 1024) }
        }
        source.delete()
        return target
    }

    /** Schreibt Modell-Bytes in eine Datei und gibt den Pfad zurück. */
    fun saveModel(bytes: ByteArray, extension: String = "glb"): File {
        val file = uniqueFile(modelsDir, extension)
        FileOutputStream(file).use { it.write(bytes) }
        return file
    }

    /**
     * Schreibt Modell-Bytes aus einem InputStream (Streaming für große Dateien).
     *
     * @param maxBytes Obergrenze (0 = unbegrenzt). Wird sie überschritten,
     *   bricht der Download ab und die angebrochene Datei wird gelöscht —
     *   sonst füllt ein einzelnes riesiges Modell den Gerätespeicher.
     */
    fun saveModelStream(
        input: java.io.InputStream,
        extension: String = "glb",
        maxBytes: Long = 0L
    ): File {
        val file = uniqueFile(modelsDir, extension, "_stream")
        try {
            FileOutputStream(file).use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (maxBytes > 0 && total > maxBytes) {
                        throw IllegalStateException(
                            "Modell ist größer als das Limit von ${maxBytes / (1024 * 1024)} MB"
                        )
                    }
                    out.write(buffer, 0, read)
                }
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return file
    }

    /**
     * Schreibt Rohdaten aus dem WebView in den Modellordner.
     *
     * Fuer Bytes, die erst nach der Inhaltspruefung ein Format bekommen: Eine
     * `.gltf` kann ihre Geschwisterdateien nur nachladen, wenn die Datei einen
     * Pfad hat (siehe [ModelRepository.finalizeDownload]). Die Endung ist hier
     * nur vorlaeufig.
     */
    fun saveIncoming(bytes: ByteArray, extension: String = "gltf"): File =
        saveModel(bytes, extension)

    fun saveThumbnail(bytes: ByteArray): File {
        val file = uniqueFile(thumbsDir, "png")
        FileOutputStream(file).use { it.write(bytes) }
        return file
    }

    fun delete(filePath: String) {
        File(filePath).delete()
    }

    /**
     * Exportiert die GLB in den öffentlichen Download-Ordner.
     *
     * Ab Android 10 (API 29) über MediaStore — ohne Speicher-Berechtigung.
     * Auf Android 8/9 (API 26–28) über den klassischen Weg in den
     * öffentlichen Download-Ordner (dort ist noch WRITE_EXTERNAL_STORAGE nötig,
     * das nur für diesen Fall im Manifest mit maxSdkVersion begrenzt ist).
     *
     * Gibt die content-URI zurück oder null bei Fehler.
     */
    @Suppress("DEPRECATION")
    fun exportToDownloads(source: File, displayName: String, format: String = "glb"): Uri? {
        if (!source.exists() || source.length() == 0L) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportViaMediaStore(source, displayName, mimeFor(format))
            } else {
                exportLegacy(source, displayName)
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Passender MIME-Typ zur Endung — sonst zeigt Android ein falsches Symbol. */
    private fun mimeFor(format: String): String = ModelMime.forFormat(format)

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exportViaMediaStore(source: File, displayName: String, mime: String): Uri? {
        val resolver = appContext.contentResolver
        val values = android.content.ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ThreeD")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null

        // Scheitert das Schreiben, ist der Eintrag in der Download-Liste
        // angelegt und auf "ausstehend" — also unsichtbar, aber vorhanden,
        // und der Platz bleibt belegt. Deshalb: aufräumen und Fehler melden.
        // Vorher lief das durch: openOutputStream lieferte null (kein
        // Fehler), die Datei blieb leer, und die App meldete trotzdem
        // "gespeichert".
        val written = try {
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
                true
            } ?: false
        } catch (_: Exception) {
            false
        }

        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }

        // Auch das Freigeben kann scheitern — dann ist die Datei zwar
        // geschrieben, aber für andere Apps nicht sichtbar. Als Erfolg
        // melden wäre eine Lüge.
        val published = runCatching {
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null) > 0
        }.getOrDefault(false)

        if (!published) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }
        return uri
    }

    @Suppress("DEPRECATION")
    private fun exportLegacy(source: File, displayName: String): Uri? {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "ThreeD"
        ).apply { mkdirs() }
        val target = File(dir, displayName)
        return try {
            source.copyTo(target, overwrite = true)
            // Auf API 26–28 gibt es kein IS_PENDING. Ein halb geschriebener
            // Rest waere hier eine kaputte Datei im Download-Ordner —
            // deshalb pruefen und aufraeumen statt melden.
            if (target.length() == source.length()) Uri.fromFile(target) else {
                target.delete()
                null
            }
        } catch (_: Exception) {
            target.delete()
            null
        }
    }

    /**
     * Intent zum Teilen der Datei (Mail, Messenger, Cloud, …).
     * Nutzt denselben FileProvider wie [openIntent].
     */
    fun shareIntent(file: File, format: String, subject: String): Intent? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                file
            )
            Intent(Intent.ACTION_SEND).apply {
                type = mimeFor(format)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Intent zum Öffnen der Datei in einer anderen App. */
    /**
     * Intent zum Oeffnen in einer anderen App.
     *
     * Der MIME-Typ muss zum gespeicherten Format passen, nicht fest GLB
     * sein: Android waelt die Ziel-App anhand des Typs. Ein OBJ als
     * "model/gltf-binary" angeboten landet entweder bei der falschen App
     * oder bei gar keiner — obwohl ein OBJ-Betrachter installiert ist.
     */
    fun openIntent(file: File, format: String = "glb"): Intent? {
        return try {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeFor(format))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }
}
