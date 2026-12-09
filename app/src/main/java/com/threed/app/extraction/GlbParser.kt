package com.threed.app.extraction

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reiner Kotlin-GLB-Parser (keine Android-Abhängigkeit, unit-testbar).
 * Liest Header + JSON-Chunk und extrahiert Metadaten/Statistiken:
 * Vertex-/Triangle-Zahl, Meshes, Nodes, Materialien, Texturen,
 * Animationen, Skins, Morph Targets, Kompression, asset-Info.
 *
 * GLB-Layout (glTF 2.0):
 *  Header (12 B): magic "glTF" (0x46546C67), version, length
 *  JSON-Chunk: chunkLength, chunkType "JSON" (0x4E4F534A), JSON-Daten
 *  BIN-Chunk (optional): chunkLength, chunkType "BIN\0" (0x004E4942), Daten
 */
object GlbParser {

    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_TYPE_JSON = 0x4E4F534A

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class Stats(
        val vertexCount: Long? = null,
        val triangleCount: Long? = null,
        /** Anzahl der Primitive ueber alle Meshes (ein Mesh kann mehrere haben). */
        val primitiveCount: Int? = null,
        /**
         * Punktwolken (`mode: 0`) und Linien (`mode: 1..3`).
         *
         * Der Befund: `triangleCount` rechnete `indexCount / 3` ohne den
         * Modus anzusehen. Eine Punktwolke mit 30 000 Punkten meldete
         * damit "10 000 Dreiecke" — eine Zahl, die es im Modell nicht
         * gibt. Wer sie liest, schliesst auf Flaechen, die nicht da sind.
         */
        val pointCount: Long? = null,
        val lineCount: Long? = null,
        val meshCount: Int? = null,
        val nodeCount: Int? = null,
        val materialCount: Int? = null,
        val textureCount: Int? = null,
        val imageCount: Int? = null,
        val animationCount: Int? = null,
        val skinCount: Int? = null,
        val hasSkins: Boolean = false,
        val hasMorphTargets: Boolean = false,
        val hasCameras: Boolean = false,
        /**
         * Anzahl der Kameras.
         *
         * Der Befund: Der Parser kannte nur `hasCameras`, das Repository
         * schrieb daraus `1` oder `0` in die Datenbank — und die
         * Detailansicht zeigte "Kameras: ja". Ein Modell mit vier
         * festgelegten Ansichten war damit von einem mit einer nicht zu
         * unterscheiden. Die Zahl lag im JSON vor (`cameras`-Array) und
         * wurde weggeworfen.
         */
        val cameraCount: Int = 0,
        val hasLights: Boolean = false,
        /**
         * Steht in Knoten, Meshes oder im Asset ein `extras`-Block?
         *
         * `extras` ist das Feld, in das glTF beliebige Metadaten legt —
         * Quellenangaben, Hersteller, eigene Kennungen. Im GLB-Export
         * entsteht es aus `userData` (three.js) bzw. `metadata` (Babylon).
         * Fehlt es, ist ein Metadatenverlust von einem Modell ohne
         * Metadaten nicht zu unterscheiden — deshalb wird es gezaehlt.
         */
        val hasExtras: Boolean = false,
        val compression: String = "none",
        val generator: String? = null,

        /**
         * glTF-Version, die das Asset anspricht (`asset.version`).
         *
         * Der Befund (Kapitel 126): Das Feld hiess `generatorVersion` und
         * wurde als "Generatorversion" gelesen — gefuellt wurde es aber mit
         * `asset.version`. Laut Schema beschreibt `version` die *glTF*-Version
         * ("The glTF version that the asset targets"), waehrend `generator`
         * das Werkzeug benennt. Es gibt im Schema kein Feld fuer eine
         * Generatorversion.
         *
         * Die Anzeige war trotzdem richtig (`glTF-Version`), der Name
         * trotzdem irrefuehrend: Wer ihn liest, erwartet "Blender 4.1" und
         * bekommt "2.0". Ein Name, der das Falsche verspricht, ist eine Falle
         * fuer die naechste Aenderung.
         */
        val gltfVersion: String? = null,

        val copyright: String? = null,
        val extensionsUsed: List<String>? = null,
        val extensionsRequired: List<String>? = null,
        /**
         * Auswertung von Animationen, Skins und Morph-Targets.
         *
         * Ein reiner Zaehler (`animationCount`) sagt nicht, ob die Daten
         * etwas tun — siehe [AnimationInfo]. Hier steht beides: die Zahl
         * fuer die Anzeige und die Bewertung fuer die Aussage.
         */
        val animation: AnimationInfo.Result = AnimationInfo.Result(),
        /** Abgeleiteter Zustand (laeuft / nur Pose / nur Blendshapes / …). */
        val animationStatus: AnimationStatus.Status =
            AnimationStatus.of(AnimationInfo.Result())
    ) {
        /**
         * Hat der Parser **nichts** gefunden — also auch keine Struktur?
         *
         * Der Befund (Kapitel 126): Die Bedingung war
         * `meshCount == null && nodeCount == null`. Das beschreibt aber eine
         * Datei ohne Meshes und ohne Knoten, nicht "leer": Eine reine
         * Punktwolke hat beides und trotzdem keine Dreiecke.
         *
         * Beim Nachsehen kam etwas Groesseres heraus: Diese Eigenschaft wird
         * von **keiner** Produktionsstelle gelesen. Alle acht Aufrufstellen
         * sind Tests — sie pruefen, dass eine kaputte Datei nicht als Modell
         * durchgeht. Der eigentliche Waechter ist
         * [ModelVerdict.check]; diese Eigenschaft ist seine Testhilfe.
         *
         * Deshalb steht die Erwartung jetzt im Namen und nicht nur im Kopf:
         * "leer" heisst hier "der Parser hat nichts erkannt". Ein Modell mit
         * Punkten oder Linien ist das Gegenteil.
         */
        val isEmpty: Boolean
            get() = meshCount == null && nodeCount == null &&
                pointCount == null && lineCount == null
    }

    /**
     * Liest nur, was der Parser braucht: 12 Byte Header, 8 Byte
     * Chunk-Kopf, dann den JSON-Chunk.
     *
     * Vorher stand hier `parse(file.readBytes())` — das lud die ganze
     * Datei in den Heap. Eine 96-MB-GLB (die Obergrenze des Downloads)
     * belegt als ByteArray rund 96 MB, und der JSON-Chunk ist davon
     * typischerweise nur ein Bruchteil. Auf einem Geraet mit wenig
     * Speicher war das der Weg in einen OutOfMemoryError, direkt nach
     * dem erfolgreichen Download.
     */
    fun parse(file: File): Stats = try {
        parseHeaderAndJson(file)
    } catch (_: Exception) {
        Stats()
    }

    /** Liest Header und JSON-Chunk gezielt von der Platte statt alles. */
    private fun parseHeaderAndJson(file: File): Stats {
        if (file.length() < 20) return Stats()
        java.io.RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            val headerBuffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            if (headerBuffer.getInt(0) != GLB_MAGIC) return Stats()
            if (headerBuffer.getInt(4) != 2) return Stats()

            val chunkHeader = ByteArray(8)
            raf.readFully(chunkHeader)
            val chunkBuffer = ByteBuffer.wrap(chunkHeader).order(ByteOrder.LITTLE_ENDIAN)
            val jsonChunkLength = chunkBuffer.getInt(0)
            if (chunkBuffer.getInt(4) != CHUNK_TYPE_JSON) return Stats()
            if (jsonChunkLength <= 0) return Stats()

            // Der Chunk darf nicht über das Dateiende hinausreichen —
            // sonst lesen wir Muell aus einem abgebrochenen Download.
            val available = (file.length() - 20).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            if (jsonChunkLength > available) return Stats()

            val jsonBytes = ByteArray(jsonChunkLength)
            raf.readFully(jsonBytes)
            return try {
                val root = json.parseToJsonElement(
                    String(jsonBytes, Charsets.UTF_8)
                ).jsonObject
                extractStats(root)
            } catch (_: Exception) {
                Stats()
            }
        }
    }

    fun parse(bytes: ByteArray): Stats {
        if (bytes.size < 20) return Stats()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        if (buffer.getInt(0) != GLB_MAGIC) return Stats()
        val version = buffer.getInt(4)
        if (version != 2) return Stats()

        val jsonChunkLength = buffer.getInt(12)
        if (buffer.getInt(16) != CHUNK_TYPE_JSON) return Stats()
        if (jsonChunkLength <= 0) return Stats()

        val jsonStart = 20
        val jsonEnd = minOf(jsonStart + jsonChunkLength, bytes.size)
        if (jsonEnd <= jsonStart) return Stats()

        return try {
            val root = json.parseToJsonElement(
                String(bytes, jsonStart, jsonEnd - jsonStart, Charsets.UTF_8)
            ).jsonObject
            extractStats(root)
        } catch (_: Exception) {
            Stats()
        }
    }

    private fun JsonObject.arrayOrNull(key: String): JsonArray? =
        (this[key] as? JsonArray)

    private fun JsonObject.stringOrNull(key: String): String? =
        try {
            this[key]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }

    private fun JsonObject.longOrNull(key: String): Long? =
        try {
            this[key]?.jsonPrimitive?.long
        } catch (_: Exception) {
            null
        }

    private fun extractStats(root: JsonObject): Stats {
        val accessors = root.arrayOrNull("accessors")
        val meshes = root.arrayOrNull("meshes")
        val nodes = root.arrayOrNull("nodes")
        val materials = root.arrayOrNull("materials")
        val textures = root.arrayOrNull("textures")
        val images = root.arrayOrNull("images")
        val animations = root.arrayOrNull("animations")
        val skins = root.arrayOrNull("skins")
        val cameras = root.arrayOrNull("cameras")
        val asset = root["asset"] as? JsonObject
        val extensionsUsed = root.arrayOrNull("extensionsUsed")
        val extensionsRequired = root.arrayOrNull("extensionsRequired")

        var vertices = 0L
        var triangles = 0L
        var points = 0L
        var lines = 0L
        var primitiveTotal = 0
        var hasMorph = false
        // Jeder POSITION-Accessor wird EINMAL gezaehlt.
        //
        // Der Befund: `vertices += positionCount` stand je Primitiv. Ein
        // Mesh mit zwei Primitives, die dieselben Attribute teilen (etwa
        // Dreiecke und Linien aus derselben Vertexliste, siehe Kapitel 67),
        // zaehlte die Vertices doppelt: 4 Vertices ergaben 8. Die Zahl
        // steht in der Detailansicht und war dort schlicht falsch.
        val countedPositionAccessors = mutableSetOf<Int>()

        meshes?.forEach { meshEl ->
            val primitives = (meshEl as? JsonObject)?.arrayOrNull("primitives") ?: return@forEach
            primitives.forEach { primEl ->
                val prim = primEl as? JsonObject ?: return@forEach
                if (prim["targets"] is JsonArray) hasMorph = true

                val attributes = prim["attributes"] as? JsonObject
                val positionIdx = attributes?.longOrNull("POSITION")?.toInt() ?: -1
                val positionCount = accessors
                    ?.getOrNull(positionIdx)
                    ?.let { (it as? JsonObject)?.longOrNull("count") }

                if (positionCount != null && positionIdx >= 0 &&
                    countedPositionAccessors.add(positionIdx)
                ) {
                    vertices += positionCount
                }

                val indicesIdx = prim.longOrNull("indices")?.toInt() ?: -1
                val indexCount = accessors
                    ?.getOrNull(indicesIdx)
                    ?.let { (it as? JsonObject)?.longOrNull("count") }

                // Der Modus entscheidet, was gezaehlt wird. Nach glTF 2.0:
                //   0 POINTS, 1 LINES, 2 LINE_LOOP, 3 LINE_STRIP,
                //   4 TRIANGLES (Vorgabe), 5 TRIANGLE_STRIP, 6 TRIANGLE_FAN
                // Ohne diese Unterscheidung galt jede Punktwolke als
                // Dreiecksnetz (siehe pointCount).
                primitiveTotal += 1
                val mode = prim.longOrNull("mode")?.toInt() ?: 4
                val count = indexCount ?: positionCount ?: 0L
                when (mode) {
                    0 -> points += count
                    1 -> lines += count / 2
                    2 -> lines += count
                    3 -> lines += maxOf(0L, count - 1)
                    5 -> triangles += maxOf(0L, count - 2)      // Strip
                    6 -> triangles += maxOf(0L, count - 2)      // Fan
                    // 4 TRIANGLES und alles Unbekannte: als Dreiecke zaehlen.
                    // Unbekannt heisst hier "so behandeln wie die Vorgabe" —
                    // lieber eine Zahl zu viel als gar keine.
                    else -> triangles += count / 3
                }
            }
        }

        val usedList = extensionsUsed?.mapNotNull { it.jsonPrimitive.contentOrNullSafe() } ?: emptyList()
        val requiredList = extensionsRequired?.mapNotNull { it.jsonPrimitive.contentOrNullSafe() } ?: emptyList()

        val compression = when {
            usedList.any { it.contains("draco", ignoreCase = true) } -> "draco"
            usedList.any { it.contains("meshopt", ignoreCase = true) } -> "meshopt"
            usedList.any { it.contains("basis", ignoreCase = true) } -> "ktx2"
            else -> "none"
        }

        // Lichter: `extensionsUsed` ist die erste Quelle, aber nicht die
        // einzige. Der Befund: Geprueft wurde NUR die Deklaration. Eine
        // Datei, die `KHR_lights_punctual` nicht in `extensionsUsed`
        // auffuehrt (aeltere Exporte, handgebaute Dateien, manche
        // Konverter), galt damit als "ohne Lichter" — die Treuepruefung
        // meldete dann einen Verlust, der keiner war. Umgekehrt ist die
        // Deklaration ohne Licht auch nur eine Behauptung. Gezaehlt wird
        // deshalb auch, was tatsaechlich in den Knoten steht.
        val declaredLights = usedList.any { it.contains("lights", ignoreCase = true) }
        val hasLightObjects = (root["extensions"] as? JsonObject)
            ?.get("KHR_lights_punctual") != null ||
            (nodes?.any { node ->
                val ext = (node as? JsonObject)?.get("extensions") as? JsonObject
                ext?.get("KHR_lights_punctual") != null
            } == true)
        val hasLights = declaredLights || hasLightObjects

        // `extras` ist das Feld, in das glTF beliebige Metadaten legt, und es
        // steht nicht an drei Stellen, sondern an fast jeder.
        //
        // Der Befund: Geprueft wurden asset, nodes und meshes. Der
        // three.js-Exporter schreibt `userData` aber an **jedes** Objekt,
        // an dem es haengt — bei einer Szene also nach `scenes[0].extras`.
        // Ein Modell, dessen einzige Metadaten an der Szene stehen
        // (Herkuft, Autor, Lizenz), galt damit als "ohne Metadaten", und
        // die Treuepruefung meldete einen Verlust, der keiner war.
        //
        // Ein leerer Block ist kein Metadatum — `{"extras":{}}` entsteht
        // schnell und sagt nichts aus.
        val nonEmptyExtras: (kotlinx.serialization.json.JsonElement?) -> Boolean = { el ->
            el is JsonObject && el.keys.isNotEmpty()
        }

        /**
         * Steht in einer der Listen ein Objekt mit nicht-leerem `extras`?
         * Eine Liste fehlt einfach, wenn es sie nicht gibt.
         */
        val anyExtras: (kotlinx.serialization.json.JsonArray?) -> Boolean = { list ->
            list?.any { nonEmptyExtras((it as? JsonObject)?.get("extras")) } == true
        }

        val hasExtras = nonEmptyExtras(asset?.get("extras")) ||
            anyExtras(root.arrayOrNull("scenes")) ||
            anyExtras(nodes) ||
            anyExtras(meshes) ||
            anyExtras(root.arrayOrNull("materials")) ||
            anyExtras(root.arrayOrNull("textures")) ||
            anyExtras(root.arrayOrNull("images")) ||
            anyExtras(root.arrayOrNull("animations")) ||
            anyExtras(skins) ||
            anyExtras(root.arrayOrNull("accessors"))

        // Animationen/Skins/Morphs im Detail auswerten. Der reine Zaehler
        // unten bleibt fuer die Anzeige, die Bewertung entscheidet, ob die
        // App "laeuft" behaupten darf.
        val animationInfo = AnimationInfo.analyze(root)

        return Stats(
            vertexCount = vertices.takeIf { it > 0 },
            triangleCount = triangles.takeIf { it > 0 },
            primitiveCount = primitiveTotal.takeIf { it > 0 },
            pointCount = points.takeIf { it > 0 },
            lineCount = lines.takeIf { it > 0 },
            meshCount = meshes?.size,
            nodeCount = nodes?.size,
            materialCount = materials?.size,
            textureCount = textures?.size,
            imageCount = images?.size,
            animationCount = animations?.size,
            skinCount = skins?.size,
            hasSkins = (skins?.size ?: 0) > 0,
            hasMorphTargets = hasMorph,
            hasCameras = (cameras?.size ?: 0) > 0,
            cameraCount = cameras?.size ?: 0,
            hasLights = hasLights,
            hasExtras = hasExtras,
            compression = compression,
            generator = asset?.stringOrNull("generator"),
            gltfVersion = asset?.stringOrNull("version"),
            copyright = asset?.stringOrNull("copyright"),
            extensionsUsed = usedList.takeIf { it.isNotEmpty() },
            extensionsRequired = requiredList.takeIf { it.isNotEmpty() },
            animation = animationInfo,
            animationStatus = AnimationStatus.of(animationInfo)
        )
    }

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNullSafe(): String? =
        try {
            if (this is kotlinx.serialization.json.JsonNull) null else content
        } catch (_: Exception) {
            null
        }
}
