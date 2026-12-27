package com.threed.app.data

import android.webkit.CookieManager
import com.threed.app.data.db.ExtractedModelDao
import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.extraction.GlbParser
import com.threed.app.extraction.GltfReferences
import com.threed.app.extraction.GltfRepacker
import com.threed.app.extraction.GltfSiblingLoader
import com.threed.app.extraction.ModelDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val fileStore: ModelFileStore,
    /**
     * Liefert den aktuellen Timeout und die Größenbegrenzung. Wird beim
     * Download abgefragt, damit Änderungen in den Einstellungen sofort
     * wirken (vorher waren beide Werte gespeichert, aber unbenutzt).
     */
    private val limits: () -> Limits = { Limits() }
) {

    /** Serializes thumbnail replacement against other replacements and deletion. */
    private val thumbnailMutex = Mutex()

    /** Makes the URL check and Room insert one atomic repository operation. */
    private val recordInsertGate = RecordInsertGate()

    /**
     * Fehler beim Nachladen — mit unterscheidbarer Ursache, damit die
     * Oberfläche „zu groß" von „kein Modell" und „Serverfehler" trennen
     * kann, statt überall denselben Satz zu zeigen.
     */
    class DownloadException(
        val reason: Reason,
        message: String,
        /**
         * Bei [Reason.MISSING_SIBLINGS] und [Reason.REPACK_FAILED]: welche
         * Dateien gebraucht werden bzw. warum es nicht ging. Leer sonst.
         */
        val detail: List<String> = emptyList()
    ) : Exception(message) {
        enum class Reason {
            HTTP_STATUS,
            TOO_LARGE,
            NOT_A_MODEL,
            NETWORK,

            /**
             * Eine `.gltf`, deren Buffer und Texturen als Geschwisterdateien
             * daneben liegen (oder gar nicht erreichbar sind). Allein
             * gespeichert waere sie in jedem Programm unbrauchbar — deshalb
             * wird sie nicht abgelegt, sondern der fehlende Teil gemeldet.
             */
            MISSING_SIBLINGS,

            /** Umpacken der .gltf zu GLB fehlgeschlagen. */
            REPACK_FAILED
        }
    }

    /** Download-Grenzen aus den Einstellungen. */
    data class Limits(
        val timeoutSeconds: Int = 120,
        val maxModelSizeMb: Int = 0
    )

    private fun enforceModelSize(actualBytes: Long) {
        val maximumMb = limits().maxModelSizeMb
        if (ModelSizeLimit.exceeds(actualBytes, maximumMb)) {
            throw DownloadException(
                DownloadException.Reason.TOO_LARGE,
                "$maximumMb MB"
            )
        }
    }

    /** Deletes a staged file if the current configured limit rejects it. */
    private fun enforceFileSize(file: File) {
        try {
            enforceModelSize(file.length())
        } catch (e: DownloadException) {
            fileStore.delete(file.absolutePath)
            throw e
        }
    }

    /**
     * Beobachtet nur Eintraege, deren Modell-Datei noch existiert.
     *
     * Die Room-Zeile kann nach einem Dateiverlust bis zum naechsten
     * `pruneMissingFiles()` noch vorhanden sein. Browser-Haekchen und
     * Bibliotheksliste duerfen diesen Eintrag in der Zwischenzeit nicht als
     * gespeichert anzeigen. Die Dateipruefung laeuft auf IO, nicht im UI.
     * Der Aufraeumlauf entfernt den veralteten Datenbankverweis weiterhin.
     */
    fun observeModels(): Flow<List<ExtractedModelEntity>> = dao.observeAll()
        .map { models -> ModelFilePresence.existing(models) }
        .flowOn(Dispatchers.IO)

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
        name: String? = null,
        replaceExisting: Boolean = false,
        /**
         * Bereits fertig geprüfte Statistik. Wird vom Szene-Export mitgegeben:
         * `finishSceneExport` hat die Datei für die Treueprüfung schon
         * geparst, und ein zweites Parsen direkt danach ist bei einem großen
         * GLB unnötige Arbeit (zweimal Header + JSON-Chunk von der Platte).
         */
        knownStats: GlbParser.Stats? = null
    ): ExtractedModelEntity = withContext(Dispatchers.IO) {
        enforceModelSize(bytes.size.toLong())
        val file = fileStore.saveModel(bytes, format)
        insertRecord(
            file = file,
            sourceUrl = sourceUrl,
            sourcePage = sourcePage,
            format = format,
            extractionSource = extractionSource,
            name = name,
            replaceExisting = replaceExisting,
            knownStats = knownStats
        ).model
    }

    /**
     * Übernimmt eine bereits geschriebene Datei als Modell.
     *
     * Für Szene-Exporte: Die Chunks liegen schon als Datei vor (siehe
     * [com.threed.app.extraction.SceneExportStore]). Ein `readBytes()` +
     * `saveModel()` würde dieselben bis zu 512 MB ein zweites Mal in den
     * Speicher laden und auf die Platte schreiben — bei großen Szenen der
     * sichere Weg in einen OOM. Hier wird die Datei nur verschoben.
     */
    suspend fun saveFromFile(
        file: File,
        sourceUrl: String,
        sourcePage: String,
        format: String,
        extractionSource: String,
        name: String? = null
    ): ExtractedModelEntity = withContext(Dispatchers.IO) {
        enforceModelSize(file.length())
        val moved = fileStore.adoptFile(file)
        insertRecord(
            file = moved,
            sourceUrl = sourceUrl,
            sourcePage = sourcePage,
            format = format,
            extractionSource = extractionSource,
            name = name
        ).model
    }

    /**
     * Lädt ein Modell per URL nach (Strategie B/D).
     * Sendet die Cookies der WebView mit, damit signierte/authentifizierte
     * URLs funktionieren.
     */
    /**
     * Ergebnis eines Speichervorgangs. [wasNew] = false bedeutet, dass die
     * Datei bereits in der Bibliothek lag und nichts übertragen wurde.
     */
    data class SaveOutcome(
        val model: ExtractedModelEntity,
        val wasNew: Boolean,
        /**
         * Anzahl der Geschwisterdateien, die in ein GLB eingebettet wurden
         * (0 bei allen anderen Formaten). Fuer die Rueckmeldung: Eine
         * umgepackte glTF ist mehr als "gespeichert".
         */
        val packedSiblings: Int = 0
    )

    /**
     * True, wenn für diese URL bereits ein Bibliothekseintrag existiert.
     *
     * Verglichen wird über [UrlKey], nicht über die rohe URL: Sonst gilt
     * dasselbe Modell mit Cache-Buster als neu. Ältere Einträge wurden mit
     * einer anderen Regel gespeichert; deshalb werden beide Formen geprüft.
     * Ein Treffer zaehlt nur, wenn seine Modell-Datei noch eine Datei ist;
     * stale Zeilen werden beim Nachschlagen entfernt.
     */
    suspend fun existsForUrl(url: String): Boolean = withContext(Dispatchers.IO) {
        findExisting(url) != null
    }

    /**
     * Lädt ein Modell per URL nach (Strategie B/D). Ist es bereits
     * vorhanden, wird nichts erneut geladen.
     */
    suspend fun downloadIfNew(
        url: String,
        sourcePage: String,
        extractionSource: String,
        onSiblingsFound: (suspend (Int) -> Unit)? = null
    ): SaveOutcome = withContext(Dispatchers.IO) {
        findExisting(url)?.let { return@withContext SaveOutcome(it, false) }
        download(url, sourcePage, extractionSource, false, onSiblingsFound)
    }

    suspend fun downloadFromUrl(
        url: String,
        sourcePage: String,
        extractionSource: String,
        replaceExisting: Boolean = false,
        /**
         * Wird mit der Anzahl der Geschwisterdateien aufgerufen, sobald
         * feststeht, dass eine .gltf umgepackt werden muss. Fuer die
         * Rueckmeldung waehrend des Ladens.
         */
        onSiblingsFound: (suspend (Int) -> Unit)? = null
    ): ExtractedModelEntity = withContext(Dispatchers.IO) {
        download(url, sourcePage, extractionSource, replaceExisting, onSiblingsFound).model
    }

    private suspend fun download(
        url: String,
        sourcePage: String,
        extractionSource: String,
        replaceExisting: Boolean,
        onSiblingsFound: (suspend (Int) -> Unit)?
    ): SaveOutcome {
        val cookieHeader = CookieManager.getInstance().getCookie(url) ?: ""
        val limits = limits()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            // Timeout aus den Einstellungen (Sekunden)
            readTimeout = (limits.timeoutSeconds.coerceAtLeast(10)) * 1000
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
                throw DownloadException(
                    DownloadException.Reason.HTTP_STATUS,
                    "HTTP $code"
                )
            }
            val format = ModelDetector.formatFromUrl(url)
            val maxBytes = ModelSizeLimit.maxBytes(limits.maxModelSizeMb)

            // Größe vorab prüfen: Wenn der Server sie nennt, wird gar nicht
            // erst übertragen. Behauptet er eine unrealistisch kleine Größe
            // (oder schweigt er), greift die laufende Prüfung unten.
            val declared = connection.contentLengthLong
            if (maxBytes > 0 && declared > maxBytes) {
                throw DownloadException(
                    DownloadException.Reason.TOO_LARGE,
                    "${maxBytes / (1024 * 1024)} MB"
                )
            }

            // Inhaltstyp prüfen, BEVOR Bytes auf die Platte gehen: Eine
            // Fehlerseite mit 200 OK ("weiche 404") ist kein Modell.
            val mimeType = connection.contentType
            val mime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
            if (mime.startsWith("text/html") || mime.startsWith("application/xhtml")) {
                throw DownloadException(
                    DownloadException.Reason.NOT_A_MODEL,
                    "text/html"
                )
            }

            val file = try {
                connection.inputStream.use { stream ->
                    fileStore.saveModelStream(stream, format, maxBytes)
                }
            } catch (e: SizeLimitExceeded) {
                // Das Limit griff erst beim Streamen: Der Server hatte keine
                // Laenge genannt (bei signierten URLs und CDNs der Normalfall).
                // Ohne diese Uebersetzung landete der Abbruch als
                // IllegalStateException in "die Ursache ist unklar" — obwohl
                // der Nutzer das Limit selbst gesetzt hatte.
                throw DownloadException(
                    DownloadException.Reason.TOO_LARGE,
                    "${e.maxMegabytes} MB"
                )
            }

            // Format an den echten Bytes nachbessern (Server liefern Modelle
            // oft ohne Endung aus; dann wäre "glb" geraten und falsch) und
            // dabei prüfen, ob der Inhalt überhaupt ein Modell ist.
            val head = readHead(file, 256)
            val verdict = com.threed.app.extraction.ModelVerdict.check(head, url, mimeType)
            if (!verdict.isAccepted) {
                fileStore.delete(file.absolutePath)
                throw DownloadException(
                    DownloadException.Reason.NOT_A_MODEL,
                    "${verdict.reason}"
                )
            }
            return finalizeDownload(
                file = file,
                url = url,
                sourcePage = sourcePage,
                extractionSource = extractionSource,
                format = verdict.format,
                replaceExisting = replaceExisting,
                onSiblingsFound = onSiblingsFound
            )
        } catch (e: DownloadException) {
            // Schon eingeordnet — unveraendert weiterreichen.
            throw e
        } catch (e: java.io.IOException) {
            // Verbindungsabbruch, Timeout, DNS, SSL: Alles, was der Server
            // nicht zu verantworten hat. Vorher kam das roh beim Aufrufer an
            // und wurde zu "die Ursache ist unklar" — Reason.NETWORK gab es
            // zwar samt Text in beiden Sprachen, wurde aber nirgends erzeugt.
            throw DownloadException(
                DownloadException.Reason.NETWORK,
                e.message ?: e.javaClass.simpleName
            )
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Schreibt Bytes aus dem WebView vorlaeufig in den Modellordner.
     *
     * Noetig, weil eine `.gltf` ihre Geschwisterdateien nur nachladen kann,
     * wenn sie als Datei vorliegt: [GltfRepacker] arbeitet auf dem geparsten
     * JSON, und der Weg dorthin fuehrt ueber die Datei. Ohne diesen Schritt
     * wurden die Bytes direkt gespeichert — als `.gltf` ohne Buffer und
     * Texturen daneben.
     */
    suspend fun stageIncoming(bytes: ByteArray, format: String): File =
        withContext(Dispatchers.IO) {
            enforceModelSize(bytes.size.toLong())
            fileStore.saveIncoming(bytes, if (format.isBlank()) "gltf" else format)
        }

    /**
     * Bringt eine heruntergeladene Datei in die Bibliothek.
     *
     * Getrennt vom Download, damit die Byte-Quelle austauschbar ist: Der
     * WebView-Pfad laedt selbst und uebergibt hier nur die Datei. Sonst
     * haette eine im WebView geladene `.gltf` (hooks.js) nie ihre
     * Geschwisterdateien bekommen — genau der Fehler, der in der Bibliothek
     * als unoeffnbarer Eintrag landete.
     *
     * @param format Format laut Inhaltspruefung (nicht laut Endung)
     */
    suspend fun finalizeDownload(
        file: File,
        url: String,
        sourcePage: String,
        extractionSource: String,
        format: String,
        replaceExisting: Boolean = false,
        onSiblingsFound: (suspend (Int) -> Unit)? = null
    ): SaveOutcome = withContext(Dispatchers.IO) {
        enforceFileSize(file)
        if (format == "gltf") {
            repackSiblings(
                file = file,
                url = url,
                sourcePage = sourcePage,
                extractionSource = extractionSource,
                replaceExisting = replaceExisting,
                onSiblingsFound = onSiblingsFound
            )
        } else {
            val saved = insertRecord(
                file, url, sourcePage, format, extractionSource, null, replaceExisting
            )
            SaveOutcome(saved.model, saved.wasNew)
        }
    }

    /**
     * Packt eine heruntergeladene `.gltf` samt Buffer und Texturen zu einem
     * GLB.
     *
     * Was vorher passierte: Die JSON wurde gespeichert, die Geschwisterdateien
     * blieben liegen. Der Eintrag stand in der Bibliothek, die Vorschau
     * scheiterte, und der Export war in jedem Programm kaputt — ohne einen
     * Hinweis, warum. Jetzt gilt: entweder vollstaendig oder gar nicht.
     */
    private suspend fun repackSiblings(
        file: File,
        url: String,
        sourcePage: String,
        extractionSource: String,
        replaceExisting: Boolean,
        onSiblingsFound: (suspend (Int) -> Unit)?
    ): SaveOutcome {
        val root = try {
            kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }
                .parseToJsonElement(file.readText(Charsets.UTF_8))
                .let { it as? kotlinx.serialization.json.JsonObject }
        } catch (_: Exception) {
            null
        }
        // Kein lesbares JSON: Dann ist es keine glTF, sondern etwas anderes —
        // die Inhaltspruefung hat nur auf "{" erkannt.
        if (root == null) {
            fileStore.delete(file.absolutePath)
            throw DownloadException(
                DownloadException.Reason.NOT_A_MODEL,
                "glTF"
            )
        }

        val references = GltfReferences.scan(root)
        if (references.isSelfContained) {
            // Eingebettete Daten: Die Datei ist fuer sich nutzbar, bleibt .gltf.
            val saved = insertRecord(
                file, url, sourcePage, "gltf", extractionSource, null, replaceExisting
            )
            return SaveOutcome(saved.model, saved.wasNew)
        }

        // Fern liegende Verweise sind ladbar; unsichere Pfade nicht. Fehlt
        // etwas, wird gar nichts gespeichert.
        // Kapitel 143: Die Zahl, die dem Nutzer gemeldet wird, ist die Zahl
        // der Dateien, die WIRKLICH nachgeladen werden. Vorher stand hier
        // `references.external.size` — das zaehlt auch absolute URLs mit, die
        // gar nicht aufgeloest werden muessen.
        val needed = references.external.map { it.uri }
        onSiblingsFound?.invoke(references.loadCount)
        val reader = GltfSiblingLoader.reader(
            gltfUrl = url,
            cookie = { target -> CookieManager.getInstance().getCookie(target) ?: "" },
            referer = sourcePage.ifBlank { url }
        )
        when (val result = GltfRepacker.repack(root, reader)) {
            is GltfRepacker.Result.MissingFiles -> {
                fileStore.delete(file.absolutePath)
                throw DownloadException(
                    DownloadException.Reason.MISSING_SIBLINGS,
                    "glTF braucht Geschwisterdateien",
                    detail = result.missing
                )
            }
            is GltfRepacker.Result.Failed -> {
                fileStore.delete(file.absolutePath)
                throw DownloadException(
                    DownloadException.Reason.REPACK_FAILED,
                    result.reason
                )
            }
            is GltfRepacker.Result.Repacked -> {
                fileStore.delete(file.absolutePath)
                val glb = fileStore.saveModel(result.glb, "glb")
                val saved = insertRecord(
                    glb, url, sourcePage, "glb", extractionSource, null, replaceExisting
                )
                return SaveOutcome(
                    model = saved.model,
                    wasNew = saved.wasNew,
                    packedSiblings = result.embeddedBuffers + result.embeddedImages
                )
            }
        }
    }

    /** Liest höchstens [count] Bytes vom Dateianfang (für die Formatprüfung). */
    private fun readHead(file: File, count: Int): ByteArray = try {
        file.inputStream().use { stream ->
            val buffer = ByteArray(count)
            val read = stream.read(buffer)
            if (read <= 0) ByteArray(0) else buffer.copyOf(read)
        }
    } catch (_: Exception) {
        ByteArray(0)
    }

    /**
     * Sucht einen vorhandenen Eintrag für diese URL — exakt oder über den
     * gemeinsamen [UrlKey].
     *
     * Der exakte Treffer zuerst: Er ist der häufigste Fall und billig. Erst
     * wenn er fehlt, wird der Schlüssel gebildet. Das [allOnce] ist der
     * Preis dafür, dass alte Einträge (gespeichert mit der früheren,
     * engeren Regel) weiterhin als Dubletten erkannt werden; bei ein paar
     * hundert Einträgen ist das unmerklich.
     */
    private suspend fun findExisting(url: String): ExtractedModelEntity? {
        val key = UrlKey.of(url)
        usableExisting(dao.getByUrl(url))?.let { return it }
        if (key != url) usableExisting(dao.getByUrl(key))?.let { return it }

        // Alt-Eintraege koennen die fruehere URL-Normalisierung verwenden.
        // Fehlende Dateien dabei entfernen und weitersuchen: Ein veralteter
        // Treffer darf einen noch gueltigen Dubletten-Eintrag nicht verdecken.
        for (candidate in dao.allOnce()) {
            if (UrlKey.of(candidate.sourceUrl) == key) {
                usableExisting(candidate)?.let { return it }
            }
        }
        return null
    }

    /** Veraltete DB-Zeile entfernen, statt sie als erfolgreichen Treffer zu melden. */
    private suspend fun usableExisting(model: ExtractedModelEntity?): ExtractedModelEntity? =
        thumbnailMutex.withLock {
            if (model == null) return@withLock null
            if (ModelFilePresence.isPresent(model.filePath)) return@withLock model
            model.thumbnailPath?.let { fileStore.delete(it) }
            dao.delete(model)
            null
        }

    private suspend fun insertRecord(
        file: File,
        sourceUrl: String,
        sourcePage: String,
        format: String,
        extractionSource: String,
        name: String?,
        replaceExisting: Boolean = false,
        knownStats: GlbParser.Stats? = null
    ): InsertRecordOutcome {
        enforceFileSize(file)
        // Metadaten aus dem GLB parsen (nur bei GLB sinnvoll). Liegt die
        // Auswertung schon vor, wird sie übernommen statt neu gelesen.
        val isGlb = format == "glb" || ModelDetector.isGlb(readHead(file, 12))
        val stats = knownStats ?: if (isGlb) {
            GlbParser.parse(file)
        } else {
            GlbParser.Stats()
        }
        if (isGlb && stats.parseStatus == GlbParser.ParseStatus.INVALID) {
            fileStore.delete(file.absolutePath)
            throw DownloadException(
                DownloadException.Reason.NOT_A_MODEL,
                "Ungültige GLB-Datei"
            )
        }

        // URL-Lookup und Insert bilden eine kritische Sequenz. Ohne das
        // gemeinsame Gate koennen zwei Coroutines beide "nicht vorhanden"
        // lesen und danach zwei Room-Zeilen fuer dieselbe URL einfuegen.
        return recordInsertGate.withLock {
            // Doppelte Einträge vermeiden: dieselbe Datei wurde schon gespeichert.
            val existing = findExisting(sourceUrl)
            if (existing != null && !replaceExisting) {
                // Neue Datei wieder verwerfen, den vorhandenen Eintrag behalten
                fileStore.delete(file.absolutePath)
                // Kapitel 151: Auch der "schon vorhanden"-Zweig meldet ein
                // Ereignis. Es wurde zwar nichts neu geschrieben, aber fuer den
                // Nutzer ist es dasselbe Ergebnis — und der Screenshot zeigt
                // ohnehin die aktuelle Szene.
                //
                // Vorher setzte diese Stelle nur `lastSavedModelId`, ohne den
                // Zaehler zu erhoehen. Der beobachtende Effekt konnte damit eine
                // ID sehen, die zu keinem Ereignis gehoerte.
                reportSaved(existing.id)
                return@withLock InsertRecordOutcome(existing, wasNew = false)
            }
            if (existing != null && replaceExisting) {
                thumbnailMutex.withLock {
                    val current = dao.getById(existing.id) ?: existing
                    fileStore.delete(current.filePath)
                    current.thumbnailPath?.let { fileStore.delete(it) }
                    dao.delete(current)
                }
            }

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
                primitiveCount = stats.primitiveCount,
                pointCount = stats.pointCount,
                lineCount = stats.lineCount,
                animationCount = stats.animationCount,
                // Die Auswertung kennt die Kennungen; die Texte entstehen erst in
                // der Oberflaeche (Sprache).
                animationWarnings = stats.animationStatus.warnings
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString(";"),
                hasSkins = stats.hasSkins,
                skinCount = stats.skinCount,
                hasExtras = stats.hasExtras,
                hasMorphTargets = stats.hasMorphTargets,
                imageCount = stats.imageCount,
                cameraCount = stats.cameraCount,
                hasLights = stats.hasLights,
                gltfVersion = stats.gltfVersion,
                compression = stats.compression,
                generator = stats.generator,
                copyright = stats.copyright,
                extensionsUsed = stats.extensionsUsed?.joinToString(","),
                extensionsRequired = stats.extensionsRequired?.joinToString(","),
                animationChannelCount = stats.animation.channelCount,
                animationDurationSeconds = stats.animation.durationSeconds,
                animationPaths = stats.animation.paths.takeIf { it.isNotEmpty() }?.joinToString(","),
                jointCount = stats.animation.jointCount,
                morphTargetCount = stats.animation.morphTargetCount,
                animationKind = stats.animationStatus.kind.name
            )
            val id = dao.insert(entity)
            reportSaved(id)
            InsertRecordOutcome(entity.copy(id = id), wasNew = true)
        }
    }

    private data class InsertRecordOutcome(
        val model: ExtractedModelEntity,
        val wasNew: Boolean
    )

    suspend fun setFavorite(id: Long, favorite: Boolean) =
        withContext(Dispatchers.IO) { dao.setFavorite(id, favorite) }

    /**
     * Benennt ein Modell um.
     *
     * Viele Server liefern Modelle unter URLs ohne Dateinamen
     * (`/api/asset/7f3a`) — dann heißt der Eintrag „7f3a". Ohne
     * Umbenennen bleibt die Bibliothek unbrauchbar.
     *
     * @return der tatsächlich gespeicherte Name (leere Eingaben werden
     *         abgelehnt, damit kein Eintrag namenlos wird)
     */
    suspend fun rename(model: ExtractedModelEntity, newName: String): String {
        val cleaned = newName.trim().replace(Regex("""\s{2,}"""), " ").take(120)
        if (cleaned.isBlank()) return model.name
        withContext(Dispatchers.IO) { dao.setName(model.id, cleaned) }
        return cleaned
    }

    /**
     * Setzt das Vorschaubild für ein Modell (Screenshot des Viewers
     * zum Zeitpunkt der Extraktion). Ein vorheriges Bild wird erst nach dem
     * erfolgreichen Room-Update geloescht.
     */
    suspend fun setThumbnail(id: Long, pngBytes: ByteArray): File =
        withContext(Dispatchers.IO) {
            thumbnailMutex.withLock {
                val existing = dao.getById(id)
                    ?: throw IllegalStateException("Modell $id existiert nicht mehr")
                val file = fileStore.saveThumbnail(pngBytes)
                val updated = dao.setThumbnail(id, file.absolutePath)
                if (updated != 1) {
                    // Sicherer Fall: Room bestaetigt, dass keine Zeile auf
                    // dieses PNG verweist. Bei einer Ausnahme waere dagegen
                    // unklar, ob SQLite bereits committed hat; dann wird die
                    // neue Datei bewusst nicht blind geloescht.
                    fileStore.delete(file.absolutePath)
                    throw IllegalStateException(
                        "Modell $id wurde waehrend des Thumbnail-Schreibens entfernt"
                    )
                }

                ThumbnailPathRule.previousToDelete(
                    existing.thumbnailPath,
                    file.absolutePath
                )?.let(fileStore::delete)
                file
            }
        }

    /**
     * Das zuletzt gespeicherte Modell — ID **und** Zaehler in einem Wert.
     *
     * Kapitel 151. Der Befund: `BrowserScreen` beobachtete `savedCount` aus
     * der Bruecke und las im selben Effekt `lastSavedModelId` hier. Zwei
     * getrennte Zustaende, die zusammengehoeren, aber nicht gekoppelt waren.
     *
     * Zwei Folgen, beide am Code gemessen:
     *
     *  1. **Ein Pfad zaehlt gar nicht mit.** `downloadIfNew` („Alle
     *     speichern") speichert Modelle, ruft aber `countSaved()` nicht. Der
     *     beobachtende Effekt laeuft nie — diese Modelle bekommen **kein
     *     Vorschaubild**, ohne dass es irgendwo steht.
     *  2. **Die ID kann zu einem anderen Modell gehoeren.** Wer den Zaehler
     *     erhoeht, liest die ID erst beim Ausfuehren des Effekts. Hat
     *     inzwischen ein anderer Pfad gespeichert, beschreibt der Screenshot
     *     das falsche Modell.
     *
     * Die Loesung ist kein zweiter Zaehler, sondern ein Paar: Es gibt keinen
     * Weg, den Zaehler zu erhoehen, ohne die ID zu setzen.
     */
    data class SavedEvent(
        /** Zaehler — jede Speicherung erhoeht ihn, auch dieselbe ID erneut. */
        val count: Long = 0,
        /** Das Modell des zuletzt gemeldeten Ereignisses. */
        val modelId: Long? = null,
        /** Noch nicht quittierte Ereignisse; bewahrt auch uebersprungene Flow-Staende. */
        val pending: List<SavedRecord> = emptyList()
    ) {
        /** Fuegt ein Ereignis hinzu, ohne aeltere unquittierte IDs zu verlieren. */
        fun append(id: Long): SavedEvent {
            val next = count + 1
            return copy(
                count = next,
                modelId = id,
                pending = pending + SavedRecord(next, id)
            )
        }

        /** Entfernt nur quittierte Ereignisse; parallel angehaengte bleiben erhalten. */
        fun acknowledge(through: Long): SavedEvent =
            copy(pending = pending.filter { it.count > through })
    }

    /** Ein einzeln adressierbares Speichereignis in der quittierbaren Warteschlange. */
    data class SavedRecord(val count: Long, val modelId: Long)

    private val _saved = MutableStateFlow(SavedEvent())
    val saved: StateFlow<SavedEvent> = _saved.asStateFlow()

    /**
     * Meldet ein gespeichertes Modell — Zaehler und ID in einem Schritt.
     *
     * `StateFlow` darf Zwischenstaende zusammenfassen. Darum bleibt jedes
     * Ereignis bis zur Quittierung in [SavedEvent.pending]; ein schneller
     * Sammel-Export verliert so keine Thumbnail-Zuordnung.
     */
    fun reportSaved(id: Long) {
        lastSavedModelId = id
        _saved.update { it.append(id) }
    }

    /** Quittiert alle Ereignisse bis einschliesslich [through]. */
    fun acknowledgeSaved(through: Long) {
        _saved.update { it.acknowledge(through) }
    }

    /** ID des zuletzt gespeicherten Modells (für Thumbnail-Zuordnung). */
    @Volatile
    var lastSavedModelId: Long? = null
        private set

    /**
     * Loescht Modell, Datei und Vorschaubild.
     *
     * Bewusst auf Dispatchers.IO: Hier wird das Dateisystem angefasst, und
     * beim Loeschen mehrerer Modelle nacheinander summiert sich das. Vorher
     * lief das auf dem Main-Thread — bei 30 Modellen eine echte ANR-Gefahr.
     */
    suspend fun delete(model: ExtractedModelEntity) = withContext(Dispatchers.IO) {
        thumbnailMutex.withLock {
            // Re-read the row: the caller may hold an older thumbnailPath
            // while setThumbnail has already committed a replacement.
            val current = dao.getById(model.id) ?: model
            fileStore.delete(current.filePath)
            current.thumbnailPath?.let { fileStore.delete(it) }
            dao.delete(current)
            if (lastSavedModelId == model.id) lastSavedModelId = null
        }
    }

    /**
     * Entfernt Verweise auf Dateien, die nicht mehr existieren
     * (z. B. nachdem Android den Cache geleert hat). Verhindert, dass
     * die Bibliothek Einträge zeigt, die sich nicht mehr öffnen lassen.
     */
    suspend fun pruneMissingFiles(): Int = withContext(Dispatchers.IO) {
        thumbnailMutex.withLock {
            val missing = dao.allOnce().filter { !ModelFilePresence.isPresent(it.filePath) }
            missing.forEach {
                it.thumbnailPath?.let { t -> fileStore.delete(t) }
                dao.delete(it)
            }
            // Kapitel 155: Die zweite Richtung. Bisher fiel hier nur auf, zu
            // welchem Eintrag keine Datei gehoert — nicht, zu welcher Datei kein
            // Eintrag. Der Schreibpfad laedt Waisen ein: `saveModel` legt die
            // Datei an, `insertRecord` folgt gleich darauf; bricht es dazwischen
            // ab, belegt die Datei Platz, ohne dass sie irgendwo erscheint.
            // `orphanFiles` ist absichtlich konservativ (Namensmuster plus
            // Schonfrist) — alles Unklare bleibt liegen.
            val verbliebene = dao.allOnce().mapTo(HashSet()) { it.filePath }
            fileStore.deleteOrphans(verbliebene)
            missing.size
        }
    }

    /**
     * Exportiert das Modell in den Download-Ordner.
     *
     * Der Dateiname behält seine ursprüngliche Endung: Ein OBJ als „.glb"
     * zu speichern macht die Datei für jedes Programm unbrauchbar, weil
     * die Endung das Format bestimmt. Fehlt die Endung, wird sie aus dem
     * gespeicherten Format ergänzt.
     */
    suspend fun export(model: ExtractedModelEntity): ExportResult =
        withContext(Dispatchers.IO) {
            // Namenslogik in ExportFileName: dort ist getestet, dass ein
            // Punkt im Namen („Modell 2.0") nicht als Endung durchgeht und
            // Kürzen die Endung nicht verschluckt.
            val name = ExportFileName.build(model.name, model.format)
            fileStore.exportToDownloads(File(model.filePath), name, model.format)
        }

    /**
     * Anzahl und belegte Modellbytes aus demselben Room-Snapshot und den
     * tatsaechlichen Dateien. Rohe DB-Zaehler koennen nach Dateiverlust noch
     * stale Zeilen enthalten (Kapitel 163).
     */
    suspend fun storageTotals(): ModelStorageTotals = withContext(Dispatchers.IO) {
        ModelStorageTotalsRule.from(dao.allOnce())
    }

    suspend fun totalSizeBytes(): Long = storageTotals().bytes
    suspend fun count(): Int = storageTotals().modelCount
}
