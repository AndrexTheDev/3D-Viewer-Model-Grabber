package com.threed.app.extraction

import android.util.Base64
import android.webkit.JavascriptInterface
import com.threed.app.data.ModelRepository
import com.threed.app.ui.i18n.BridgeMessages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ein im Browser erkanntes Modell (noch nicht gespeichert). */
data class DetectedModel(
    val url: String,
    val format: String,
    val source: String, // fetch, xhr, blob-url, network, dom-scan, scene-export
    val sizeBytes: Long? = null,
    val detectedAt: Long = System.currentTimeMillis()
) {
    /**
     * Vergleichsschlüssel ohne Cache-Buster und Fragment. Damit wird
     * dieselbe Datei nicht mehrfach gelistet, wenn die Seite sie mit
     * wechselndem `?v=…` anfragt.
     */
    val normalizedKey: String
        get() = com.threed.app.data.UrlKey.of(url)
}

/**
 * Native Seite der JS-Injektion (hooks.js / three_export.js / babylon_export.js).
 * Wird als "ThreeDBridge" in der WebView registriert.
 *
 * Alle Methoden laufen auf dem WebView-Thread — deshalb schwere Arbeit
 * (Base64-Decode, Datei-IO) in Coroutines auslagern.
 *
 * Sicherheit: Nur diese Klasse ist als JavascriptInterface exponiert,
 * keine generischen Interfaces. Die WebView lädt ausschließlich
 * https-Seiten (cleartextTraffic=false im Manifest).
 */
private const val MAX_PARALLEL_JOBS = 4
private const val STALE_JOB_MS = 10 * 60 * 1000L

/**
 * Obergrenzen für Szene-Exporte. Bewusst als echte Grenzen formuliert:
 * Der Speicherplatz wird überprüft, bevor geschrieben wird — nicht erst,
 * wenn der Prozess am Heap-Limit scheitert.
 */
private const val TOTAL_EXPORT_LIMIT_BYTES = 1_000L * 1024 * 1024      // 1 GB gesamt
private const val JOB_EXPORT_LIMIT_BYTES = 512L * 1024 * 1024          // 512 MB je Export

class JsBridge(
    private val repository: ModelRepository,
    private val scope: CoroutineScope,
    private val context: android.content.Context
) {

    private val _detected = MutableStateFlow<List<DetectedModel>>(emptyList())
    val detected: StateFlow<List<DetectedModel>> = _detected.asStateFlow()

    private val _errors = MutableStateFlow<List<String>>(emptyList())
    val errors: StateFlow<List<String>> = _errors.asStateFlow()

    private val _savedCount = MutableStateFlow(0)
    val savedCount: StateFlow<Int> = _savedCount.asStateFlow()

    /**
     * Zaehlt ein gespeichertes Modell hoch — atomar.
     *
     * Der Befund: Hier stand an fuenf Stellen
     *   _savedCount.value = _savedCount.value + 1
     * Alle fuenf laufen in `Dispatchers.IO`, und bis zu MAX_PARALLEL_JOBS
     * Exporte duerfen gleichzeitig laufen. `value = value + 1` ist ein
     * Lesen, Addieren und Schreiben in zwei Schritten: Enden zwei Exporte
     * im selben Moment, lesen beide denselben alten Wert und schreiben
     * beide denselben neuen — ein Inkrement geht verloren.
     *
     * Was daran haengt: `BrowserScreen` beobachtet den Zaehler und zeigt
     * bei einer Erhoehung die Meldung „gespeichert" **und** schiesst das
     * Vorschaubild. Ein verlorenes Inkrement heisst also: Ein Modell ist in
     * der Bibliothek, aber niemand sagt es, und es bekommt kein Bild.
     *
     * `update` ist die atomare Variante (compare-and-set in einer
     * Schleife); der Nebeneffekt laeuft nur, wenn das Update greift.
     */
    private fun countSaved() {
        _savedCount.update { it + 1 }
    }

    /**
     * URLs, die bereits in der Bibliothek liegen. Die Oberfläche zeigt sie
     * als „gespeichert" an, statt sie erneut übertragen zu lassen.
     */
    private val _savedUrls = MutableStateFlow<Set<String>>(emptySet())
    val savedUrls: StateFlow<Set<String>> = _savedUrls.asStateFlow()

    /**
     * Markiert eine URL als gespeichert (nach erfolgreichem Download).
     *
     * `update` statt `value = value + …`: Zwei parallele Downloads koennen
     * im selben Moment fertig werden. Ohne Atomaritaet liest der zweite den
     * alten Satz, haengt seine URL an und ueberschreibt damit die URL des
     * ersten — die erscheint in der Liste dann als *nicht* gespeichert und
     * wird erneut uebertragen.
     */
    fun markSaved(url: String) {
        if (url.isBlank()) return
        val key = normalizedKey(url)
        _savedUrls.update { it + key }
    }

    /**
     * Zustand nach einem Seitenwechsel zurücksetzen.
     *
     * Der Befund: Hier stand ein direktes Schreiben in die Flows —
     *   _savedUrls.value = emptySet()
     * Aufgerufen wird das aus `onPageStarted` (UI-Thread), waehrend
     * `markSaved` und `pushError` aus `Dispatchers.IO` kommen. Ein
     * gleichzeitiger Download kann seinen Eintrag zwischen „leeren" und
     * „veroeffentlichen" schreiben — der Reset ist dann weg, und die neue
     * Seite zeigt Modelle der alten als „schon gespeichert".
     *
     * `update` schliesst das Fenster nicht ganz (ein Eintrag einer alten
     * Seite kann immer noch nach dem Reset ankommen), aber es macht den
     * Reset selbst atomar: Es gibt keinen Moment, in dem ein Leser einen
     * halb geleerten Zustand sieht.
     */
    fun resetDetected() {
        _detected.update { emptyList() }
        _savedUrls.update { emptySet() }
        resetMessages()
    }

    /**
     * Leert Meldungen und Fehler — und zieht die beiden Zaehler auf 0 zurueck.
     *
     * Der Befund (Kapitel 160): `resetDetected()` leerte die Fundliste und den
     * Merksatz, aber nicht die Meldungs- und Fehlerlisten. Beide werden auf
     * die letzten fuenf gekuerzt und nie geleert, und die Oberflaeche liest
     * sie als GANZEN Satz:
     *
     *   - `localizedAll` verbindet alle Meldungen mit " - ",
     *   - die Fehlerzeile nimmt `errors.lastOrNull()`.
     *
     * Wer auf einer Seite fehlgeschlagene Exporte hatte und weiterklickt,
     * sieht deren Meldungen als Teil der Rueckmeldung der naechsten Seite.
     * Besonders unangenehm: ein Fehler von der alten Seite erscheint
     * womoeglich bei der ersten Aktion auf der neuen — als waere sie
     * gescheitert.
     *
     * Warum auch die Zaehler: Die Oberflaeche haengt an Zaehler UND Liste
     * (sonst bliebe eine zweite gleiche Meldung unsichtbar, Kapitel 106).
     * Beides muss in dieselbe Richtung, sonst gilt anschliessend
     * `count > savedBefore` fuer eine Meldung, die es gar nicht mehr gibt.
     *
     * `update` statt `value =` wie ueberall sonst: `onPageStarted` laeuft im
     * UI-Thread, `pushMessage`/`pushError` kommen aus `Dispatchers.IO`.
     */
    private fun resetMessages() {
        _messages.update { emptyList() }
        _errors.update { emptyList() }
        _messageCount.update { 0 }
        _errorCount.update { 0 }
    }

    /**
     * hooks.js sendet gefangene Modell-Bytes (Base64) hierher.
     * @param url Quell-URL (kann blob: sein)
     * @param base64 Modell-Daten als Base64
     * @param mimeType Content-Type der Antwort
     * @param source fetch / xhr / blob-url
     */
    @JavascriptInterface
    fun onModelData(url: String, base64: String, mimeType: String, source: String) {
        // Die Coroutine kann erst nach einer Navigation laufen; Quelle am
        // Callback-Eingang festhalten, nicht den spaeteren Seitenzustand lesen.
        val sourcePage = currentPageUrl
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                // Inhalt prüfen, bevor gespeichert wird. Ohne diese Prüfung
                // landete jede als Modell erkannte Antwort in der Bibliothek —
                // auch Fehlerseiten und Skripte.
                val verdict = ModelVerdict.check(
                    head = bytes.copyOf(minOf(bytes.size, 256)),
                    url = url,
                    mimeType = mimeType
                )
                if (!verdict.isAccepted) {
                    pushError(BridgeMessages.Kind.NOT_A_MODEL)
                    return@launch
                }
                // Bytes erst auf die Platte, dann entscheiden: Eine .gltf mit
                // Geschwisterdateien wird umgepackt (finalizeDownload), und
                // das braucht die Datei. Vorher wurden genau diese Bytes
                // direkt gespeichert — ohne Buffer und Texturen daneben, also
                // als Eintrag, der nie zu oeffnen war.
                val staged = repository.stageIncoming(bytes, verdict.format)
                val outcome = repository.finalizeDownload(
                    file = staged,
                    url = url,
                    sourcePage = sourcePage,
                    extractionSource = source,
                    format = verdict.format
                )
                if (outcome.packedSiblings > 0) {
                    // Hinweis, kein Fehler: Der Text existiert schon in
                    // beiden Sprachen (Strings.gltfPackedFmt) — er wird hier
                    // nur ueber die Kennung angefordert.
                    pushMessage(
                        BridgeMessages.Kind.GLTF_PACKED,
                        "${outcome.packedSiblings}"
                    )
                }
                countSaved()
            } catch (e: ModelRepository.DownloadException) {
                // Ehrlich benennen, was fehlt, statt "Speichern fehlgeschlagen".
                when (e.reason) {
                    ModelRepository.DownloadException.Reason.NOT_A_MODEL ->
                        pushError(BridgeMessages.Kind.NOT_A_MODEL)
                    ModelRepository.DownloadException.Reason.MISSING_SIBLINGS ->
                        pushError(BridgeMessages.Kind.GLTF_MISSING_SIBLINGS, e.detail.joinToString(", "))
                    ModelRepository.DownloadException.Reason.TOO_LARGE ->
                        pushError(BridgeMessages.Kind.MODEL_TOO_LARGE, e.message.orEmpty())
                    else -> pushError(BridgeMessages.Kind.SAVE_FAILED, e.message.orEmpty())
                }
            } catch (e: Exception) {
                pushError(BridgeMessages.Kind.SAVE_FAILED, e.message.orEmpty())
            }
        }
    }

    /**
     * Szene-Re-Export (three_export.js / babylon_export.js) — GLB als Base64.
     */
    @JavascriptInterface
    fun onSceneExported(base64: String, engine: String) {
        // Ohne jobId: kein Ausweg fuer die Treuepruefung. Der Weg ueber
        // onSceneExported ist der Ein-Aufruf-Fall (kleine Szene, kein
        // Chunk-Kanal) — dort wurde die Erwartung bisher nie abgeholt, ein
        // Verlust blieb also unbemerkt.
        onSceneExported(base64, engine, "")
    }

    /**
     * Wie [onSceneExported], mit der jobId des Exports.
     *
     * @param jobId Kennung, unter der die Seite ihre Erwartung angemeldet hat
     */
    @JavascriptInterface
    fun onSceneExportedWithJob(base64: String, engine: String, jobId: String) {
        onSceneExported(base64, engine, jobId)
    }

    private fun onSceneExported(base64: String, engine: String, jobId: String) {
        // Der komplette Export wird asynchron verarbeitet. Quelle beim
        // Callback sichern, sonst kann eine Navigation die Zuordnung aendern.
        val sourcePage = currentPageUrl
        // Bewusst KEINE Liste der Exporte im Speicher: Hier kam vorher jede
        // Szene als Base64-Zeichenkette in eine StateFlow-Liste, die niemand
        // las. Ein Export mit 40 MB belegt als Base64 ~53 MB String — und er
        // blieb bis zum Prozessende liegen. Die Bytes gehen direkt in die
        // Datei, mehr braucht die Oberfläche nicht.
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                if (!ModelDetector.isGlb(bytes)) {
                    pushError(BridgeMessages.Kind.EXPORT_NOT_GLB)
                    if (jobId.isNotEmpty()) exportExpectations.take(jobId)
                    return@launch
                }
                // Treuepruefung auch hier: Sonst gilt sie nur fuer Exporte
                // ueber den Chunk-Kanal.
                val stats = GlbParser.parse(bytes)
                if (jobId.isNotEmpty()) reportFidelity(jobId = jobId, stats = stats)
                repository.saveFromBytes(
                    knownStats = stats,
                    bytes = bytes,
                    sourceUrl = SourceUrl.build(
                        kind = SourceUrl.SCENE_EXPORT,
                        engine = engine,
                        pageUrl = sourcePage,
                        sequence = exportSequence.incrementAndGet()
                    ),
                    sourcePage = sourcePage,
                    format = "glb",
                    extractionSource = "scene-export"
                )
                countSaved()
            } catch (e: Exception) {
                pushError(BridgeMessages.Kind.SAVE_FAILED, e.message.orEmpty())
            }
        }
    }

    /**
     * Ein Modell wurde erkannt (Netzwerk / DOM-Scan), aber die Bytes
     * liegen noch nicht vor — die App lädt sie per HttpURLConnection nach.
     */
    @JavascriptInterface
    fun onDetectedModel(url: String, format: String, source: String) {
        if (url.isBlank() || !url.startsWith("http")) return // blob:/data: sind hier nutzlos
        // Begleitdateien (.bin, .mtl) sind keine Modelle. Ohne diese Pruefung
        // standen sie im Erkannt-Panel und liessen sich als unoeffnbarer
        // Eintrag speichern.
        if (ModelDetector.isSiblingFile(url)) return
        // Format nachbessern: hooks.js sendet bei unbekannter Endung "" —
        // dann aus URL/MIME ableiten, sonst bleibt es bei "unbekannt".
        val fmt = format.ifBlank {
            if (ModelDetector.hasModelExtension(url)) ModelDetector.formatFromUrl(url) else "unbekannt"
        }
        val key = normalizedKey(url)
        // Dublettenpruefung und Eintrag in EINEM update.
        //
        // Der Befund: Hier stand `val existing = _detected.value`, danach die
        // Dublettenpruefung, danach `_detected.value = existing + neu`. Zwei
        // gleichzeitige Aufrufe (mehrere Frames, ein Worker, ein zweiter
        // Iframe) lasen denselben Stand; der zweite ueberschrieb den ersten,
        // und das zuerst erkannte Modell verschwand wieder aus dem Panel.
        // Bei gleicher URL kam der Eintrag doppelt.
        //
        // `update` fuehrt Pruefung und Aenderung unter einem Lock aus. Die
        // Pruefung muss deshalb in die Lambda: Ausserhalb waere sie wieder
        // nur eine Momentaufnahme.
        _detected.update { existing ->
            if (existing.any { it.normalizedKey == key }) {
                existing
            } else {
                existing + DetectedModel(url, fmt, source)
            }
        }
    }

    /** Schlüssel, der dieselbe Datei trotz Cache-Buster erkennt. */
    private fun normalizedKey(url: String): String = com.threed.app.data.UrlKey.of(url)


    /**
     * Strategie E: Das Hook-Skript hat WebGL-Puffer aufgezeichnet und
     * rekonstruiert. Die App baut daraus mit dem GlbBuilder ein GLB.
     * @param payloadJson JSON mit positions/indices/uvs/colors (siehe hooks.js)
     */
    @JavascriptInterface
    fun onGeometryPayload(payloadJson: String) {
        val sourcePage = currentPageUrl
        scope.launch(Dispatchers.IO) {
            try {
                val result = GlbBuilder.fromHookPayloadDetailed(payloadJson, sourcePage)
                if (result == null) {
                    pushError(BridgeMessages.Kind.WEBGL_BUILD_FAILED)
                    return@launch
                }
                repository.saveFromBytes(
                    bytes = result.glb,
                    sourceUrl = SourceUrl.build(
                        kind = SourceUrl.WEBGL_BUFFER,
                        engine = "webgl",
                        pageUrl = sourcePage,
                        sequence = exportSequence.incrementAndGet()
                    ),
                    sourcePage = sourcePage,
                    format = "glb",
                    extractionSource = "webgl-buffer"
                )
                countSaved()
                // Ein Dreieck, das auf einen Vertex zeigt, den es nicht gibt,
                // kann nicht gezeichnet werden. Es faellt weg — und der
                // Nutzer soll es erfahren, statt eine still lueckenhafte
                // Datei zu bekommen. Kein Fehler: das Modell ist brauchbar.
                // Kapitel 111: Der Zaehler des Recorders deckt nur ab, was
                // er selbst weggeworfen hat. Ein Index ausserhalb des
                // Vertexbereichs fiel erst beim Bauen der GLB auf — dort
                // wird er jetzt entfernt und getrennt gezaehlt. Beide Zahlen
                // gehoeren in dieselbe Meldung: Fuer den Nutzer ist es
                // derselbe Verlust, und zwei Meldungen hintereinander waeren
                // eine Wand aus Text.
                val verloreneDreiecke =
                    result.droppedTriangles + result.invalidIndexTriangles
                if (verloreneDreiecke > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_DROPPED_TRIANGLES,
                        verloreneDreiecke.toString()
                    )
                }
                // Kapitel 128: Linien, die auf keinen Vertex zeigten, fallen
                // seit Kapitel 127 beim Bauen weg — gemeldet wurden sie nie.
                // Eigene Meldung: Der Text zu den Dreiecken spricht von
                // Flaechen, und ein Drahtgitter ist keines.
                if (result.invalidIndexLines > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_DROPPED_LINES,
                        result.invalidIndexLines.toString()
                    )
                }
                // Derselbe Aufruf mehrfach (Kapitel 98): kein Verlust,
                // sondern doppelte Geometrie aus Schatten- oder
                // Spiegelpaessen. Eigene Meldung, weil der Rat ein anderer
                // ist: Hier hilft kein Neuladen, und es fehlt nichts.
                if (result.repeatedDraws > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_REPEATED_DRAWS,
                        result.repeatedDraws.toString()
                    )
                }
                // Zeichenaufrufe, die das Limit nicht mehr erreicht hat:
                // Jeder ist ein Mesh, das in der Datei fehlt.
                if (result.skippedDraws > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_SKIPPED_MESHES,
                        result.skippedDraws.toString()
                    )
                }
                // Linien und Punkte: Sie lassen sich nicht als Dreiecke
                // darstellen. Wer nur Linien sieht, soll erfahren, dass die
                // Datei deshalb leer ist — nicht raten.
                if (result.skippedPrimitives > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_SKIPPED_PRIMITIVES,
                        result.skippedPrimitives.toString()
                    )
                }
                // Bytes jenseits der Groessengrenze: Ein Teil des Modells
                // fehlt. Gemeldet in MB, weil die Zahl sonst niemand liest.
                // Instanzierte Kopien: Der Rekonstruktionspfad legt nur
                // eine ab. Die Zahl nennt, wie viele es eigentlich sind.
                // Bisher las sie niemand — `instanceCount` stand im
                // Payload und versickerte.
                //
                // Gezaehlt werden ZUSATZKOPIEN, nicht Instanzen (Kapitel 99).
                //
                // Der Befund: Der Text sagte "N Kopien desselben Bauteils.
                // Gespeichert ist es einmal" — die Zahl war aber die Summe
                // der INSTANZEN ueber alle Aufrufe. Gemessen: zwei Aufrufe mit
                // je 3 Instanzen ergaben "6 Kopien", obwohl nur 5 fehlen und
                // es zwei Bauteile sind ("desselben Bauteils" war ebenfalls
                // falsch). Jetzt: gezeichnet minus gespeichert.
                //
                // `instanceOverflow` zaehlt die Instanzen, die nicht mehr in
                // `instanceCount` passten (Grenze 512) — ohne sie waere die
                // Zahl still gekappt.
                val gezeichnet = result.instanceCount + result.instanceOverflow
                val zusatzKopien = gezeichnet - result.instanceDraws
                if (zusatzKopien > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_INSTANCES_FLATTENED,
                        zusatzKopien.toString()
                    )
                }
                // Verworfene Blit-Quads: Nach Maximalfidelity darf ein
                // Filter nicht still arbeiten — er ist sichtbar zu machen.
                if (result.filteredQuads > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_FILTERED_QUADS,
                        result.filteredQuads.toString()
                    )
                }
                // Textur gesperrt (CORS): Der Nutzer bekommt ein Modell
                // ohne Bild und soll wissen, warum.
                if (result.textureBlocked) {
                    pushMessage(BridgeMessages.Kind.WEBGL_TEXTURE_BLOCKED)
                }
                // Komprimierte Texturen (ASTC/ETC2/S3TC): Ohne Dekoder
                // bleibt nur die Meldung. Sie nennt die Zahl, damit klar
                // ist, dass es nicht um eine einzelne Textur geht.
                if (result.compressedTextures > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_COMPRESSED_TEXTURES,
                        result.compressedTextures.toString()
                    )
                }
                // Attribute, die nur ein Teil der Einheiten hatte: nicht
                // uebernommen (halb gefuellt waere falsch), aber gemeldet.
                if (result.droppedAttributes > 0) {
                    // Der Text nennt ARTEN, nicht Vorkommnisse (Kapitel 95).
                    // Aeltere Payloads kennen das Feld nicht; dann bleibt die
                    // Vorkommniszahl — besser als "0 Arten" bei einem
                    // gemeldeten Verlust.
                    val kinds = if (result.droppedAttributeKinds > 0) {
                        result.droppedAttributeKinds
                    } else {
                        result.droppedAttributes
                    }
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES,
                        kinds.toString()
                    )
                }
                // Knochenzuordnung/Gewichte: eigene Ursache, eigene Meldung.
                if (result.skinningDropped > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_SKINNING_DROPPED,
                        result.skinningDropped.toString()
                    )
                }
                // Unendliche/nicht darstellbare Positionswerte: kein Verlust,
                // sondern kaputte Daten (Kapitel 91).
                if (result.nonFiniteValues > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_NON_FINITE,
                        result.nonFiniteValues.toString()
                    )
                }
                // Kapitel 112: Nullvektoren als Normale. Die schiefen sind
                // beim Export normiert worden und brauchen keine Meldung —
                // sie beschreiben dieselbe Richtung. Ein Nullvektor hat
                // keine, und daran laesst sich nichts reparieren: Die
                // betroffenen Stellen werden flach beleuchtet. Das ist der
                // einzige Grund, es zu sagen.
                if (result.zeroNormals > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_ZERO_NORMALS,
                        result.zeroNormals.toString()
                    )
                }
                // Kapitel 114: Farben ausserhalb [0,1] wurden begrenzt. Kein
                // Fehler — die Datei waere sonst formal ungueltig, und der
                // Betrachter haette je nach Engine anders beschnitten. Der
                // Hinweis sagt, dass die Farben kraeftiger sein koennen als im
                // Original.
                if (result.clampedColors > 0) {
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_CLAMPED_COLORS,
                        result.clampedColors.toString()
                    )
                }
                // Anzahlgrenze: eigene Meldung, weil die Bytes allein die
                // Ursache verschweigen (siehe HookResult.droppedBuffers).
                if (result.droppedBuffers > 0) {
                    // Zwei Zahlen, durch '|' getrennt: Anzahl und Menge
                    // (Kapitel 100). Die Menge gehoert zur Anzahl — die
                    // MB-Meldung darunter ist fuer die BYTE-Grenze.
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_DROPPED_BUFFERS,
                        "${result.droppedBuffers}|${result.countLimitBytes}"
                    )
                }
                if (result.droppedBytes > 0) {
                    // Der Befund (Kapitel 100): Hier stand
                    //   (droppedBytes / 1 MB).coerceAtLeast(1)
                    // — aus 54 KB wurden "Rund 1 MB". Die Umrechnung gehoert
                    // in den Text, die Bruecke reicht BYTES durch.
                    pushMessage(
                        BridgeMessages.Kind.WEBGL_PAYLOAD_TRUNCATED,
                        result.droppedBytes.toString()
                    )
                }
            } catch (e: Exception) {
                pushError(BridgeMessages.Kind.WEBGL_FAILED, e.message.orEmpty())
            }
        }
    }

    /**
     * Laufende Nummer je Export-Art.
     *
     * Grund: Die Quell-URL ist der Schluessel, an dem die Bibliothek
     * Dubletten erkennt. Ein fester Wert (`scene-export://three`) ist fuer
     * jede Seite gleich — der zweite Export wurde damit als Dublette
     * verworfen, samt Datei. Jeder Export bekommt deshalb eine eigene
     * Nummer.
     */
    private val exportSequence = java.util.concurrent.atomic.AtomicLong(0)


    // ------------------------------------------------------------------
    // Entpack-Ergebnis (komprimierte Modelle)
    // ------------------------------------------------------------------
    /**
     * Einmalige Wartende auf ein Entpack-Ergebnis (siehe BrowserScreen).
     * Wird von [onDecodeFinished] oder am Ende von [finishSceneExport]
     * benachrichtigt — je nachdem, was zuerst eintrifft.
     */
    private val decodeWaiters =
        java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<Boolean>>()

    /** Meldet ein Ergebnis an einen Wartenden (falls vorhanden). */
    private fun signalDecode(jobId: String, ok: Boolean) {
        decodeWaiters.remove(jobId)?.complete(ok)
    }

    /**
     * Wartet auf das Ergebnis des Entpackens eines bestimmten Auftrags.
     * Läuft aus, wenn das JS nie antwortet (Aufrufer setzt ein Zeitlimit).
     */
    suspend fun awaitDecodeResult(jobId: String, start: () -> Unit): Boolean {
        val waiter = kotlinx.coroutines.CompletableDeferred<Boolean>()
        decodeWaiters[jobId] = waiter
        return try {
            // Der Befund: Gestartet wurde VOR dem Eintragen des Wartenden.
            // Antwortet das JS sofort — bei einer kleinen Datei der
            // Normalfall —, lief signalDecode ins Leere, und der Aufrufer
            // wartete bis zum Zeitlimit auf ein Ergebnis, das schon da war.
            // Der Nutzer sah „Zeitueberschreitung beim Entpacken", obwohl
            // das Modell entpackt war.
            //
            // Deshalb kommt der Start als Lambda: Er laeuft erst, wenn der
            // Wartende eingetragen ist.
            start()
            waiter.await()
        } finally {
            // Nur den eigenen Wartenden entfernen: Ein zweiter Auftrag mit
            // derselben jobId darf nicht weggeraeumt werden.
            decodeWaiters.remove(jobId, waiter)
        }
    }

    @JavascriptInterface
    fun onDecodeFinished(jobId: String, success: Boolean, message: String) {
        // Die frueher hier gefuellte Ergebnisliste wurde von niemandem
        // gelesen und wuchs bei jedem Versuch — bei wiederholten Fehlern
        // ohne Grenze. Was zaehlt, ist die Meldung an den Nutzer und der
        // Wartende (siehe awaitDecodeResult).
        if (!success && message.isNotBlank()) pushError(message)
        signalDecode(jobId, success)
    }

    @JavascriptInterface
    fun onExportError(message: String) {
        pushError(message)
    }

    // ------------------------------------------------------------------
    // Dekoder-Bereitstellung für das Three.js-Bundle
    // Die App liefert ihre eigenen Asset-Dateien als Base64 in die Seite,
    // damit das Entpacken ohne Netzwerkzugriff funktioniert.
    // ------------------------------------------------------------------

    /** Wird von decode_glb.js gesetzt, sobald das Bundle bereit ist. */
    @Volatile
    var decoderAssetsAvailable: Boolean = false

    @JavascriptInterface
    fun getDecoderAsset(name: String): String {
        // Schutz gegen fremde Seiten: Die Dekoder-Dateien der App gehen nur
        // an Seiten, die für das Entpacken vorgesehen sind, und nur einmal
        // pro Seite. Ohne diese Prüfung könnte jede eingebundene Anzeige
        // (auch per iframe) ~770 KB App-Inhalte auslesen.
        if (!mayAccessDecoderAssets()) return ""
        return try {
            val path = when (name) {
                "draco_decoder.wasm" -> "decoders/draco/draco_decoder.wasm"
                "draco_wasm_wrapper.js" -> "decoders/draco/draco_wasm_wrapper.js"
                "draco_decoder.js" -> "decoders/draco/draco_decoder.js"
                "basis_transcoder.js" -> "decoders/basis/basis_transcoder.js"
                "basis_transcoder.wasm" -> "decoders/basis/basis_transcoder.wasm"
                else -> return ""
            }
            val bytes = context.assets.open(path).readBytes()
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Liefert einen Dateipfad-Stil-Pfad für die Decoder. Die Loader von
     * three.js hängen Dateinamen an den Pfad an; da die App die Dateien
     * unter einer App-URL ausliefert, genügt ein stabiler Pfad.
     */
    /**
     * Basis-URL für die Decoder-Dateien. DRACOLoader und KTX2Loader hängen
     * die jeweiligen Dateinamen selbst an, daher genügt der Ordner.
     * Ausgeliefert wird er von ExtractorWebViewClient.serveDecoderAsset().
     */
    @JavascriptInterface
    fun getDecoderPath(kind: String): String {
        return if (kind == "basis") {
            "$DECODER_BASE_URL/decoders/basis/"
        } else {
            "$DECODER_BASE_URL/decoders/draco/"
        }
    }

    companion object {
        /**
         * Basis-URL, unter der der WebViewClient die Decoder-Dateien aus
         * den App-Assets ausliefert (siehe ExtractorWebViewClient).
         */
        const val DECODER_BASE_URL = "https://threed.local"
    }

    // ------------------------------------------------------------------
    // Chunked-Szene-Export (für große GLBs)
    //
    // Die Chunks gehen in eine temporäre Datei, nicht in den Heap — siehe
    // SceneExportStore. Vorher sammelte ein ByteArrayOutputStream bis zu
    // 512 MB, was auf jedem Gerät vorher zum Prozess-Abbruch führte.
    // ------------------------------------------------------------------

    private val exportStore = SceneExportStore(
        dir = java.io.File(context.cacheDir, "export"),
        totalLimitBytes = TOTAL_EXPORT_LIMIT_BYTES,
        jobLimitBytes = JOB_EXPORT_LIMIT_BYTES
    )

    /** Höchstens so viele gleichzeitige Exporte (jeder hält eine Datei offen). */
    private val maxParallelExports = MAX_PARALLEL_JOBS

    /**
     * Was die Seite vor dem Export an Animationsdaten hatte.
     *
     * Kommt als eigene Meldung von aussen (siehe three_export.js): Nur die
     * Seite kennt ihre Clips. Ohne diese Angabe kann die App nicht
     * unterscheiden, ob ein Modell ohne Animationen gebaut wurde oder ob
     * der Export sie verloren hat — und genau diese Unterscheidung ist der
     * Unterschied zwischen "muss ich melden" und "ist in Ordnung".
     */
    private val exportExpectations = ExportExpectations()

    /**
     * Vergleicht, was die Seite hatte, mit dem, was im Export steht.
     *
     * Bewusst als Fehlermeldung: Der Export ist dann nicht das, was die
     * Seite gezeigt hat. Stillschweigend speichern hiesse, den Nutzer eine
     * starre Pose fuer eine Animation halten zu lassen.
     *
     * [stats] wird hereingereicht, weil der Aufrufer die Datei fuer die
     * Speicherung ohnehin parst — zweimal Header und JSON-Chunk von der
     * Platte zu lesen waere unnoetige Arbeit bei einem grossen GLB.
     */
    private fun reportFidelity(jobId: String, stats: GlbParser.Stats) {
        val expected = exportExpectations.take(jobId) ?: return
        // Nicht analysierbare GLBs (z. B. mit zu grossem JSON-Chunk) duerfen
        // nicht als Export mit null Animationen/Materialien bewertet werden.
        if (!stats.metadataAvailable) return
        val outcome = ExportFidelity.check(
            expected = expected,
            actual = ExportFidelity.Actual(
                animationCount = stats.animationCount ?: 0,
                skinCount = stats.skinCount ?: 0,
                materialCount = stats.materialCount ?: 0,
                textureCount = stats.textureCount ?: 0,
                hasMorphTargets = stats.hasMorphTargets,
                hasLights = stats.hasLights,
                hasCameras = stats.hasCameras,
                hasExtras = stats.hasExtras
            )
        )
        if (outcome is ExportFidelity.Outcome.Lost) {
            // Kapitel 146: Alle Verluste melden, nicht nur den ersten.
            //
            // Vorher stand hier `outcome.what.name` — ein Verlust. Bei einer
            // Seite mit Materialien, Texturen, Lichtern, Kameras und Metadaten,
            // deren Export nichts davon schreibt, erfuhr der Nutzer nur von den
            // Materialien. Nachholen ging nicht: `exportExpectations.take()`
            // hat den Eintrag oben schon entfernt.
            //
            // Kapitel 161: EINE Meldung statt fuenf.
            //
            // Kapitel 146 schickte je Verlust einen eigenen `pushError` — bis
            // zu fuenf, denn so viele haelt die Liste. Die Oberflaeche zeigt
            // davon aber genau EINEN (`errors.lastOrNull()`), und der letzte
            // ist der UNWICHTIGSTE: `all` ist nach Schwere sortiert, der
            // schwerste Fall steht vorn.
            //
            // Gemessen an `check`: acht Verluste sind gleichzeitig moeglich
            // (Animation+Rigging, Materialien, Texturen, Morphs, Lichter,
            // Kameras, Metadaten). Bei einem Export ohne all das meldete
            // Kapitel 146 also fuenf Eintraege, und der Nutzer las
            // "ohne Animation: Metadaten fehlen" — waehrend Animation UND
            // Rigging weg waren. Dazu kam: Die fuenf verdraengten jede andere
            // Meldung aus der Liste, und die Fortsetzung der Reihe fiel
            // stillschweigend weg.
            //
            // Jetzt reist die ganze Reihe in EINER Meldung (durch "|"
            // getrennt) und die Oberflaeche macht daraus einen Satz. Ein
            // Zaehler bleibt ein Zaehler: Fuenf Verluste sind ein Vorgang,
            // nicht fuenf.
            pushError(
                BridgeMessages.Kind.SAVED_WITHOUT_ANIMATION,
                // Kennungen, nicht Saetze: Der Text entsteht in der Oberflaeche.
                outcome.all.joinToString("|") { it.name }
            )
        }
    }

    /**
     * Meldet, ob die Seite Animationen und Rigging hatte (kommt aus dem JS).
     *
     * Beide Export-Pfade muessen das aufrufen — three_export.js und
     * babylon_export.js. Ohne Meldung kann die Treuepruefung nichts
     * vergleichen und meldet auch einen echten Verlust nicht.
     */
    /**
     * Vollstaendige Selbstauskunft der Seite.
     *
     * Getrennte Methode statt mehr Argumente an der alten: @JavascriptInterface
     * kann keine optionalen Parameter, und aeltere Skripte rufen weiter die
     * Drei-Argumente-Fassung.
     */
    @JavascriptInterface
    fun setExportContent(
        jobId: String,
        hadMaterials: Boolean,
        hadTextures: Boolean,
        hadMorphTargets: Boolean
    ) {
        exportExpectations.augment(
            jobId = jobId,
            hadMaterials = hadMaterials,
            hadTextures = hadTextures,
            hadMorphTargets = hadMorphTargets
        )
    }

    /**
     * Lichter, Kameras und Metadaten der Szene.
     *
     * Dritte Erweiterung der Selbstauskunft. Der Grund: Der three.js-Export
     * schreibt `KHR_lights_punctual`, `cameras` und `userData` als `extras`
     * — die Pruefung kannte aber nur Animationen, Skins, Materialien,
     * Texturen und Morphs. Ein Licht, das im Export fehlte, waere
     * unbemerkt geblieben.
     *
     * Eigene Methode statt vier weiterer Argumente an [setExportContent]:
     * Eine aeltere Bruecke kennt sie nicht und exportiert trotzdem.
     */
    @JavascriptInterface
    fun setExportSceneContent(
        jobId: String,
        hadLights: Boolean,
        hadCameras: Boolean,
        hadMetadata: Boolean
    ) {
        exportExpectations.augmentScene(
            jobId = jobId,
            hadLights = hadLights,
            hadCameras = hadCameras,
            hadMetadata = hadMetadata
        )
    }

    @JavascriptInterface
    fun setExportExpectation(jobId: String, hadAnimations: Boolean, hadSkins: Boolean) {
        // Die alte Signatur bleibt: Aeltere Export-Skripte (und die
        // Babylon-Seite) rufen sie mit drei Argumenten. Materialien und
        // Texturen sind dann unbekannt (null) — das ist besser, als einen
        // Verlust zu vermuten, der keiner ist.
        exportExpectations.register(
            jobId = jobId,
            hadAnimations = hadAnimations,
            hadSkins = hadSkins,
            now = System.currentTimeMillis()
        )
    }

    @JavascriptInterface
    fun beginSceneExport(jobId: String, engine: String, expectedBytes: Long) {
        val sourcePage = currentPageUrl
        exportStore.pruneStale(STALE_JOB_MS)
        // Sicherheitsnetz fuer Dateien, deren Auftrag nie wieder auftaucht
        // (Seite verlassen, Prozess neu). Ohne das sammelt sich Speicher im
        // Cache-Ordner, den niemand aufraeumt.
        exportStore.deleteOrphans()
        // Ein abgebrochener Export laesst seine Erwartung liegen; ohne diese
        // Aufraeumung waechst die Map ueber eine Sitzung hinweg.
        exportExpectations.prune(System.currentTimeMillis())
        val job = exportStore.begin(
            jobId,
            engine,
            expectedBytes,
            maxParallelExports,
            sourcePage = sourcePage
        )
        if (job == null) {
            when (exportStore.lastRefusal) {
                SceneExportStore.Failure.TOO_MANY ->
                    pushError(BridgeMessages.Kind.EXPORT_BUSY)
                else -> pushError(BridgeMessages.Kind.EXPORT_NOT_STARTED)
            }
        }
    }

    @JavascriptInterface
    fun appendSceneExportChunk(jobId: String, base64Chunk: String) {
        val bytes = try {
            android.util.Base64.decode(base64Chunk, android.util.Base64.DEFAULT)
        } catch (e: Exception) {
            pushError(BridgeMessages.Kind.EXPORT_CHUNK_FAILED, e.message.orEmpty())
            exportStore.abort(jobId)
            return
        }
        if (!exportStore.append(jobId, bytes)) {
            // Unbekannter Auftrag (abgebrochen oder nie begonnen) — ignorieren
            return
        }
        if (exportStore.isFailed(jobId)) {
            // Kapitel 117: Der Grund entscheidet ueber den genannten
            // Grenzwert. Vorher stand hier immer die Grenze JE EXPORT
            // (512 MB) — auch wenn die Gesamtgrenze (1 GB) der Grund war.
            // Der Nutzer haette 512 MB freigeraeumt, ohne etwas zu aendern.
            val grund = exportStore.failureReason(jobId)
            exportStore.abort(jobId)
            val grenze = if (grund == SceneExportStore.Failure.TOTAL_TOO_LARGE) {
                TOTAL_EXPORT_LIMIT_BYTES
            } else {
                JOB_EXPORT_LIMIT_BYTES
            }
            pushError(
                BridgeMessages.Kind.EXPORT_TOO_LARGE,
                value = "${grenze / (1024 * 1024)}"
            )
            signalDecode(jobId, false)
        }
    }

    @JavascriptInterface
    fun finishSceneExport(jobId: String) {
        // Vorher wurde hier `exportStore.finish(jobId) ?: return` verwendet.
        // finish() loescht die Datei nur, wenn der Auftrag als fehlerhaft
        // markiert war — bei "unbekannte jobId" und "WRITE_ERROR" kam also
        // ein null zurueck, und die bis dahin geschriebene .part-Datei
        // blieb liegen. Bei abgebrochenen Exporten sammelte sich so
        // Speicher im Cache-Ordner, den niemand mehr aufraeumt.
        val job = exportStore.finish(jobId) ?: run {
            pushError(BridgeMessages.Kind.EXPORT_INCOMPLETE)
            signalDecode(jobId, false)
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val head = readHead(job.file, 12)
                if (!ModelDetector.isGlb(head)) {
                    pushError(BridgeMessages.Kind.EXPORT_NOT_GLB)
                    job.file.delete()
                    signalDecode(jobId, false)
                    return@launch
                }
                // Treuepruefung: Hatte die Seite Animationen/Rigging, und
                // steht davon etwas im Export? Die Auswertung liest nur den
                // JSON-Chunk (siehe GlbParser.parse(File)).
                val stats = GlbParser.parse(job.file)
                reportFidelity(jobId = jobId, stats = stats)

                val isDecoded = job.engine.startsWith("decoded:")
                val saved = repository.saveFromFile(
                    file = job.file,
                    sourceUrl = if (isDecoded) {
                        SourceUrl.build(
                            kind = SourceUrl.DECODED,
                            engine = job.engine.removePrefix("decoded:"),
                            pageUrl = job.sourcePage,
                            sequence = exportSequence.incrementAndGet()
                        )
                    } else {
                        SourceUrl.build(
                            kind = SourceUrl.SCENE_EXPORT,
                            engine = job.engine,
                            pageUrl = job.sourcePage,
                            sequence = exportSequence.incrementAndGet()
                        )
                    },
                    sourcePage = job.sourcePage,
                    format = "glb",
                    extractionSource = if (isDecoded) "decoded" else "scene-export",
                    name = if (isDecoded) {
                        job.engine.removePrefix("decoded:").let { n ->
                            com.threed.app.extraction.CompressedModelReader.decodedFileName(
                                if (n.isBlank()) "modell.glb" else n
                            )
                        }
                    } else {
                        null
                    }
                )
                if (isDecoded) {
                    countSaved()
                    signalDecode(jobId, true)
                } else {
                    countSaved()
                }
            } catch (e: Exception) {
                pushError(BridgeMessages.Kind.SAVE_FAILED, e.message.orEmpty())
                job.file.delete()
                signalDecode(jobId, false)
            }
        }
    }

    /** Liest die ersten [count] Bytes einer Datei (Format prüfen, ohne alles zu laden). */
    private fun readHead(file: java.io.File, count: Int): ByteArray = try {
        file.inputStream().use { stream ->
            val buffer = ByteArray(count)
            val read = stream.read(buffer)
            if (read <= 0) ByteArray(0) else buffer.copyOf(read)
        }
    } catch (_: Exception) {
        ByteArray(0)
    }

    /**
     * Bricht alle laufenden Exporte ab, weil der Browser verlassen wurde.
     *
     * Kapitel 117: Vorher rief diese Stelle `exportStore.abortAll()` — die
     * Dateien verschwanden, und niemand sagte etwas. Der Nutzer sah nach dem
     * Zurueckkommen eine unveraenderte Bibliothek und konnte nicht wissen,
     * dass sein Modell zwei Sekunden vor dem Ziel abgebrochen wurde. Ein
     * stiller Abbruch sieht aus wie ein Absturz.
     *
     * Gemeldet wird nur, wenn wirklich etwas lief — eine leere Meldung bei
     * jedem Tab-Wechsel waere Rauschen, das die wichtigen Meldungen verdraengt
     * (die Liste haelt nur die letzten fuenf).
     */
    fun abortAllExports() {
        val abgebrochen = exportStore.abortAllForLeave()
        if (abgebrochen > 0) {
            pushMessage(
                BridgeMessages.Kind.EXPORTS_ABANDONED,
                abgebrochen.toString()
            )
        }
    }

    /** Informationsmeldung für die UI (kein Fehler, aber wichtig). */
    private val _messages = MutableStateFlow<List<String>>(emptyList())
    val messages: StateFlow<List<String>> = _messages.asStateFlow()

    /**
     * Zaehler der insgesamt eingegangenen Meldungen.
     *
     * Die Listen selbst kuerzen auf die letzten fuenf — mit ihnen allein
     * laesst sich ein wiederholter Text nicht von einem alten unterscheiden.
     * Ohne diesen Zaehler blieb der zweite identische Fehler unsichtbar.
     */
    private val _messageCount = kotlinx.coroutines.flow.MutableStateFlow(0)
    val messageCount: kotlinx.coroutines.flow.StateFlow<Int> = _messageCount.asStateFlow()

    private val _errorCount = kotlinx.coroutines.flow.MutableStateFlow(0)
    val errorCount: kotlinx.coroutines.flow.StateFlow<Int> = _errorCount.asStateFlow()

    fun pushMessage(message: String) {
        // Beides atomar: Die Oberflaeche haengt an BEIDEN — der Text kommt
        // aus der Liste, die Ausloesung aus dem Zaehler (sonst bliebe eine
        // zweite gleiche Meldung unsichtbar). Nicht-atomar konnte der
        // Zaehler hochgehen, waehrend die Liste den Text des anderen
        // Aufrufs trug.
        _messages.update { (it + message).takeLast(5) }
        _messageCount.update { it + 1 }
    }

    /** Meldet einen bekannten Fall (siehe [localized]). */
    fun pushMessage(kind: BridgeMessages.Kind, value: String = "") {
        pushMessage(BridgeMessages.encode(kind, value))
    }

    fun pushError(message: String) {
        _errors.update { (it + message).takeLast(5) }
        _errorCount.update { it + 1 }
    }

    /**
     * Meldet einen bekannten Fall statt eines fertigen Satzes.
     *
     * Warum: Diese Schicht kennt keine Sprache — sie stand hier aber bisher
     * nur auf Deutsch, und die Oberflaeche zeigte den Text unveraendert an.
     * Wer die App auf Englisch gestellt hatte, bekam an dieser Stelle
     * weiterhin Deutsch. Jetzt reist nur der Fall (plus Detail) nach oben,
     * formuliert wird in `BridgeMessages`.
     */
    fun pushError(kind: BridgeMessages.Kind, value: String = "") {
        if (kind == BridgeMessages.Kind.PAGE_LOAD_FAILED) {
            // Detail roh merken: Die Formatierung braucht den Fall, nicht
            // nur einen String.
            pushError(BridgeMessages.encodePageLoadFailed(value))
            return
        }
        pushError(BridgeMessages.encode(kind, value))
    }

    /**
     * Wandelt eine gespeicherte Meldung in Text der aktuellen Sprache.
     *
     * Unbekannte Meldungen (freie Texte von der Seite) bleiben, wie sie
     * sind — sie kommen vom Viewer, nicht von der App.
     */
    fun localized(message: String, t: com.threed.app.ui.i18n.Strings): String =
        BridgeMessages.localize(message, t)

    /**
     * Alle Meldungen einer Runde als EIN Text — die erste zuerst.
     *
     * Der Befund (Kapitel 106): Die Oberflaeche zeigte
     * `messages.lastOrNull()`, also die LETZTE Meldung. Seit Kapitel 101
     * schickt der `no-geometry`-Weg bis zu fuenf Meldungen hintereinander:
     *
     *   no-geometry:768:0:255:44
     *     -> "Keine Oberflaechen gefunden"        (Hauptaussage)
     *     -> "768 Punkte fehlen"                  (Ursache)
     *     -> "255 Bauteile doppelt gezeichnet"    (Nebenbefund)
     *     -> "44 Bauteile fehlen"                 (Nebenbefund)
     *
     * Der Nutzer sah die LETZTE davon — "44 Bauteile fehlen" — und die
     * Hauptaussage nie. Schlimmer: Bei einem reinen Punktwolken-Modell stand
     * am Ende "255 Bauteile doppelt gezeichnet", was nach einem anderen
     * Problem klingt als "dieses Modell hat keine Flaechen".
     *
     * Warum nicht jede Meldung einzeln zeigen: Snackbars ersetzen einander,
     * der Nutzer saehe nur die letzte — dasselbe Problem, nur langsamer.
     * Der erste Eintrag ist der wichtigste; er gehoert in die erste Zeile.
     */
    fun localizedAll(t: com.threed.app.ui.i18n.Strings): String =
        _messages.value.joinToString(" - ") { BridgeMessages.localize(it, t) }

    /**
     * Erlaubt den Zugriff auf die Dekoder-Dateien nur für die aktuell
     * geladene Seite und nur einmal pro Seitenaufruf. Das ist ausreichend,
     * weil decode_glb.js sie genau einmal beim ersten Entpacken anfordert.
     */
    private val decoderAssetsGranted = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * Läuft gerade ein von der App gestarteter Entpack-Job?
     *
     * Ohne dieses Flag gilt der Zugriff auf die App-Assets als gesperrt —
     * siehe [BridgeTrust]. Setzt der Browser vor dem Start eines Entpack-
     * Auftrags und löscht es nach Abschluss (oder Seitenwechsel).
     */
    @Volatile
    private var appAssetGrantOpen: Boolean = false

    /** Öffnet das Fenster für die Dekoder-Auslieferung (Entpack-Job läuft). */
    fun openAppAssetGrant() {
        decoderAssetsGranted.set(0)
        appAssetGrantOpen = true
    }

    /** Schließt das Fenster wieder (Entpack fertig oder Seitenwechsel). */
    fun closeAppAssetGrant() {
        appAssetGrantOpen = false
    }

    /**
     * Höchstens so oft darf eine Seite die Dekoder-Dateien anfordern.
     * decode_glb.js fragt sie einmalig ab und merkt sich das Ergebnis;
     * das Kontingent deckt Sonderfälle (mehrere Versuche) ab, ohne einer
     * fremden Seite das Auslesen zu erlauben.
     */
    private val decoderGrantLimit = 8

    /**
     * Setzt das Kontingent zurück. Wird bei jedem Seitenwechsel aufgerufen.
     */
    fun resetDecoderGrant() {
        decoderAssetsGranted.set(0)
        appAssetGrantOpen = false
    }

    /**
     * Kapitel 139: Die Pruefung fuer den Weg, der WIRKLICH benutzt wird.
     *
     * `mayAccessDecoderAssets` oben schuetzt nur `getDecoderAsset` — die
     * Bruecken-Methode, die das Bundle als Base64 liefert. Die ruft aber
     * niemand mehr: `decode_glb.js` holt die Dateien ueber
     * `getDecoderPath('draco'|'basis')` und laedt sie anschliessend per
     * HTTP von `https://threed.local/decoders/...`. Dieser Weg laeuft ueber
     * `shouldInterceptRequest` und wurde von `serveDecoderAsset`
     * ausgeliefert — ohne jede Herkunftspruefung.
     *
     * Gemessen: `serveDecoderAsset` enthielt weder `mayAccess` noch
     * `BridgeTrust`; die einzige Grenze war die Dateinamen-Liste gegen
     * Pfad-Ausbruch. Jede Seite im WebView konnte damit die ~770 KB
     * Dekoder-Dateien abrufen — genau das, was `BridgeTrust` verhindern
     * sollte, nur ueber die andere Tuer.
     *
     * Wie die Bruecken-Variante verbraucht auch diese Pruefung Kontingent:
     * ohne das waere sie fuer beliebig viele Anfragen offen, solange ein
     * Entpack-Job laeuft.
     */
    fun mayAccessDecoderFiles(): Boolean = mayAccessDecoderAssets()

    private fun mayAccessDecoderAssets(): Boolean {
        if (!BridgeTrust.mayAccessAppAssets(currentPageUrl, appAssetGrantOpen)) return false
        // Pruefung und Verbrauch in einem Schritt. Vorher stand hier
        // consumeGrant(...) gefolgt von incrementAndGet() — dazwischen
        // konnten mehrere Threads dasselbe Kontingent sehen (siehe
        // BridgeTrust.takeGrant).
        return BridgeTrust.takeGrant(decoderAssetsGranted, decoderGrantLimit)
    }

    /** Aktuelle Seiten-URL (wird vom WebViewClient gesetzt). */
    @Volatile
    var currentPageUrl: String = ""

}
