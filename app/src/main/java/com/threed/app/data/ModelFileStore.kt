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

        /**
         * Schonfrist fuer Waisen.
         *
         * Der Eintrag zur Datei entsteht unmittelbar nach dem Schreiben; ein
         * Aufraeumlauf, der im selben Moment startet, saehe eine Datei ohne
         * Eintrag, die eine Millisekunde spaeter einen bekommt. Eine Stunde
         * ist grosszuegig — Waisen entstehen durch Abbrueche, nicht durch
         * schnelle Ablaeufe.
         */
        const val ORPHAN_GRACE_MS = 60L * 60 * 1000

        /** Dateinamen, die [uniqueFile] erzeugt: `<millis>_<seq>[_stream].<ext>`. */
        private val OWN_NAME = Regex("^\\d+_\\d+(_stream)?\\.[A-Za-z0-9]+$")

        /**
         * Dateien in [ordner], zu denen es keinen Eintrag gibt.
         *
         * Absichtlich ohne Android-Typen: eine reine Verzeichnisoperation,
         * damit die Regel ohne Geraet pruefbar ist. Konservativ in beide
         * Richtungen — fremde Namen werden nie angefasst, und eine Datei
         * innerhalb der Schonfrist gilt nicht als Waise.
         */
        internal fun orphans(
            ordner: File,
            known: Set<String>,
            now: Long = System.currentTimeMillis()
        ): List<File> {
            // Vergleich ueber den Dateinamen: `known` enthaelt Pfade, der
            // Aufraeumlauf arbeitet im Modellordner.
            val bekannt = known.mapNotNullTo(HashSet(known.size)) { pfad ->
                File(pfad).name.takeIf { it.isNotBlank() }
            }
            return ordner.listFiles()
                ?.filter { it.isFile }
                ?.filter { datei ->
                    datei.name !in bekannt &&
                        OWN_NAME.matches(datei.name) &&
                        // Schonfrist: Eine gerade geschriebene Datei, deren
                        // Eintrag noch folgt, darf nicht weggeraeumt werden.
                        now - datei.lastModified() > ORPHAN_GRACE_MS
                }
                ?.sortedBy { it.name }
                .orEmpty()
        }
    }

    private val appContext: Context = context.applicationContext
    private val modelsDir: File = File(appContext.filesDir, "models").apply { mkdirs() }
    private val thumbsDir: File = File(appContext.cacheDir, "thumbs").apply { mkdirs() }

    /**
     * Kapitel 155: Aufräumen kannte nur eine Richtung.
     *
     * `pruneMissingFiles` fragte: Gibt es zu jedem Eintrag eine Datei? Wenn
     * nicht, Eintrag weg. Die umgekehrte Frage wurde nie gestellt: Gibt es zu
     * jeder Datei einen Eintrag?
     *
     * Der Schreibpfad laedt die Frage ein, denn er schreibt in dieser
     * Reihenfolge:
     *
     * ```kotlin
     * val file = fileStore.saveModel(bytes, format)   // Datei liegt jetzt da
     * insertRecord(file = file, …)                    // … und erst jetzt der Eintrag
     * ```
     *
     * Bricht zwischen den beiden Zeilen etwas ab — Prozess beendet, Speicher
     * voll, Ausnahme aus `insertRecord` —, bleibt die Datei liegen. Sie ist
     * fuer den Nutzer unsichtbar (die Bibliothek zeigt Eintraege) und wird von
     * keiner Reinigung erfasst: `pruneMissingFiles` sucht Dateien zu
     * Eintraegen, nicht Eintraege zu Dateien.
     *
     * Folge: Die Datei belegt Platz bis zur Deinstallation. Die Einstellungen
     * zeigen den Verbrauch, „Aufräumen" meldet „nichts zu tun" — und der
     * Nutzer kann die Differenz nicht aufloesen.
     *
     * Diese Funktion beantwortet die zweite Richtung. Sie ist absichtlich
     * konservativ: Eine Datei gilt nur dann als Waise, wenn ihr Name dem
     * Muster von [uniqueFile] entspricht **und** sie nicht in [known] steht.
     * Alles, was nicht sicher zuzuordnen ist, bleibt liegen.
     */
    fun orphanFiles(known: Set<String>, now: Long = System.currentTimeMillis()): List<File> =
        orphans(modelsDir, known, now)

    /** Loescht die gefundenen Waisen und meldet die freigewordene Menge. */
    fun deleteOrphans(known: Set<String>, now: Long = System.currentTimeMillis()): Long {
        var frei = 0L
        orphanFiles(known, now).forEach { datei ->
            val groesse = datei.length()
            if (datei.delete()) frei += groesse
        }
        return frei
    }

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
        // Kapitel 159: Auch der Kopier-Zweig darf keine halbe Datei
        // hinterlassen. Die Quelle wird nur nach vollstaendigem Kopieren
        // geloescht — sie bleibt also nutzbar, wenn das Kopieren scheitert.
        writeOrDiscard(target) { out ->
            source.inputStream().use { input -> input.copyTo(out, 256 * 1024) }
        }
        source.delete()
        return target
    }

    /**
     * Schreibt Modell-Bytes in eine Datei und gibt den Pfad zurück.
     *
     * Kapitel 159: Bei einem Abbruch bleibt keine halbe Datei liegen.
     *
     * Der Befund: `saveModelStream` sicherte sich schon mit
     * `catch { file.delete() }` — diese Funktion nicht. Dieselbe Klasse, vier
     * Schreibwege, zwei Verhalten:
     *
     * | Funktion | sicherte sich vorher |
     * |---|---|
     * | `saveModelStream` | ja |
     * | `saveModel` | **nein** |
     * | `saveThumbnail` | **nein** |
     * | `adoptFile` (Kopier-Zweig) | **nein** |
     *
     * Ein `write` kann mitten im Schreiben scheitern — beim vollgelaufenen
     * Speicher (`ENOSPC`) nach einigen hundert Megabyte. Zurück blieb eine
     * Datei, die wie ein Modell heisst und keines ist. Sie erscheint in keiner
     * Liste; der Aufraeumlauf aus Kapitel 155 holt sie erst nach einer Stunde,
     * und nur wenn ihr Name dem Muster entspricht.
     */
    fun saveModel(bytes: ByteArray, extension: String = "glb"): File {
        val file = uniqueFile(modelsDir, extension)
        return writeOrDiscard(file) { out -> out.write(bytes) }
    }

    /**
     * Fuehrt [schreiben] aus und loescht [file], wenn es scheitert.
     *
     * Eine Stelle fuer alle Schreibwege: Solange jede Funktion ihre eigene
     * Sicherung trug (oder vergass), war jedes neue Schreibziel eine neue
     * Gelegenheit, sie zu vergessen.
     */
    private fun writeOrDiscard(file: File, schreiben: (FileOutputStream) -> Unit): File {
        try {
            FileOutputStream(file).use { out -> schreiben(out) }
        } catch (e: Exception) {
            // Der Loeschversuch darf den urspruenglichen Fehler nicht
            // verdecken: Scheitert er (z. B. weil das Verzeichnis weg ist),
            // ist die Ausnahme von `write` die interessante.
            runCatching { file.delete() }
            throw e
        }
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
        // Grenzprüfung liegt in StreamCopy: eigene Ausnahme mit dem Limit als
        // Grund statt IllegalStateException ("Ursache unklar" in der
        // Oberfläche). Aufgeraeumt wird ueber dieselbe Sicherung wie in allen
        // anderen Schreibwegen (Kapitel 159).
        return writeOrDiscard(file) { out ->
            StreamCopy.copy(input, out, maxBytes)
        }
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
        return writeOrDiscard(file) { out -> out.write(bytes) }
    }

    fun delete(filePath: String) {
        File(filePath).delete()
    }

    /**
     * Prueft, ob auf diesem Geraet eine Berechtigung fuer den oeffentlichen
     * Download-Ordner fehlt.
     *
     * Ab Android 10 (API 29) schreibt MediaStore ohne Berechtigung; darunter
     * braucht der klassische Weg WRITE_EXTERNAL_STORAGE — und zwar als
     * *Laufzeit*-Berechtigung, nicht nur als Manifest-Eintrag. Genau das
     * fehlte: Die Berechtigung stand im Manifest, wurde aber nie angefragt,
     * also schlug jeder Export auf Android 8/9 fehl, mit einer Meldung ueber
     * den freien Speicherplatz.
     */
    @Suppress("DEPRECATION")
    fun needsLegacyPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            appContext.checkSelfPermission(
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED

    /**
     * Exportiert die GLB in den öffentlichen Download-Ordner.
     *
     * Ab Android 10 (API 29) über MediaStore — ohne Speicher-Berechtigung.
     * Auf Android 8/9 (API 26–28) über den klassischen Weg in den
     * öffentlichen Download-Ordner (dort ist noch WRITE_EXTERNAL_STORAGE nötig,
     * das nur für diesen Fall im Manifest mit maxSdkVersion begrenzt ist).
     *
     * Liefert immer einen Grund: „hat nicht geklappt" ohne Ursache ist der
     * Fehler, den diese Klasse schon einmal hatte.
     */
    @Suppress("DEPRECATION")
    fun exportToDownloads(
        source: File,
        displayName: String,
        format: String = "glb"
    ): ExportResult {
        if (!source.exists() || source.length() == 0L) return ExportResult.SourceMissing

        if (needsLegacyPermission()) return ExportResult.PermissionNeeded

        return try {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportViaMediaStore(source, displayName, mimeFor(format))
            } else {
                exportLegacy(source, displayName)
            }
            // null heisst bei beiden Wegen: geschrieben, aber nicht sichtbar
            // oder nicht vollstaendig. Das ist kein Erfolg.
            uri?.let { ExportResult.Done(it.toString()) }
                ?: ExportResult.Rejected("nicht freigegeben")
        } catch (e: Exception) {
            // Ausnahme einordnen, damit die Meldung stimmt.
            ExportResult.classify(e.message ?: e.javaClass.simpleName)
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
        // Kapitel 149: Nicht ueberschreiben.
        //
        // Der Befund: `copyTo(target, overwrite = true)` ersetzte eine
        // vorhandene Datei gleichen Namens still. Auf Android 10+ legt
        // MediaStore bei Namenskonflikt dagegen automatisch "name (1).glb"
        // an. Dieselbe Handlung hatte damit auf zwei Android-Versionen zwei
        // verschiedene Ergebnisse — hier Datenverlust, dort eine zweite
        // Datei.
        val target = FreeFileName.reserveInDir(dir, displayName)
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
