package com.threed.app.extraction

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.math.BigDecimal
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Reiner Kotlin-GLB-Parser (keine Android-Abhängigkeit, unit-testbar).
 * Liest Header + JSON-Chunk, prüft Chunkgrenzen und extrahiert
 * Metadaten/Statistiken: Vertex-/Triangle-Zahl, Meshes, Nodes, Materialien,
 * Texturen, Animationen, Skins, Morph Targets, Kompression, asset-Info.
 *
 * GLB-Layout (glTF 2.0):
 *  Header (12 B): magic "glTF" (0x46546C67), version, length
 *  JSON-Chunk: chunkLength, chunkType "JSON" (0x4E4F534A), JSON-Daten
 *  BIN-Chunk (optional): chunkLength, chunkType "BIN\0" (0x004E4942), Daten
 */
object GlbParser {

    private const val GLB_MAGIC = 0x46546C67
    private const val CHUNK_TYPE_JSON = 0x4E4F534A
    private const val CHUNK_TYPE_BIN = 0x004E4942

    // JsonElement + decoded String need several times the raw chunk size.
    // A model-size setting of 0 means unlimited, so a valid but enormous
    // JSON chunk must not be allowed to exhaust the app heap during analysis.
    private const val MAX_JSON_CHUNK_BYTES = 8 * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    enum class ParseStatus {
        /** Header, JSON-chunk bounds or JSON content are malformed. */
        INVALID,
        /** JSON was parsed and statistics are available (including zero counts). */
        ANALYZED,
        /** Header and JSON-chunk bounds are valid, but JSON exceeds the analysis limit. */
        OVERSIZED_JSON
    }

    data class Stats(
        val parseStatus: ParseStatus = ParseStatus.INVALID,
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
        /** True only when the JSON was parsed successfully; false is not a zero count. */
        val metadataAvailable: Boolean
            get() = parseStatus == ParseStatus.ANALYZED

        val isEmpty: Boolean
            get() = meshCount == null && nodeCount == null &&
                pointCount == null && lineCount == null
    }

    /**
     * Liest Header und JSON-Chunk gezielt von der Platte und prueft die
     * Grenzen nachfolgender Chunks, ohne deren Nutzdaten einzulesen.
     *
     * Vorher stand hier `parse(file.readBytes())` — das lud die ganze
     * Datei in den Heap. Schon eine 96-MB-GLB belegt als ByteArray rund
     * 96 MB, und der JSON-Chunk ist davon typischerweise nur ein Bruchteil.
     * Auf einem Geraet mit wenig Speicher war das der Weg in einen
     * OutOfMemoryError, direkt nach dem erfolgreichen Download.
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
            if (Integer.toUnsignedLong(headerBuffer.getInt(8)) != file.length()) return Stats()

            val chunkHeader = ByteArray(8)
            raf.readFully(chunkHeader)
            val chunkBuffer = ByteBuffer.wrap(chunkHeader).order(ByteOrder.LITTLE_ENDIAN)
            val jsonChunkLength = chunkBuffer.getInt(0)
            if (chunkBuffer.getInt(4) != CHUNK_TYPE_JSON) return Stats()
            if (jsonChunkLength <= 0) return Stats()

            // Der Chunk darf nicht über das Dateiende hinausreichen —
            // sonst lesen wir Muell aus einem abgebrochenen Download.
            val available = (file.length() - 20).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            if (jsonChunkLength > available || jsonChunkLength % 4 != 0) return Stats()
            val jsonChunkEnd = 20L + jsonChunkLength
            val trailing = scanTrailingChunks(raf, jsonChunkEnd, file.length())
            if (!trailing.valid) return Stats()
            if (jsonChunkLength > MAX_JSON_CHUNK_BYTES) {
                return Stats(parseStatus = ParseStatus.OVERSIZED_JSON)
            }

            val jsonBytes = ByteArray(jsonChunkLength)
            raf.seek(20L)
            raf.readFully(jsonBytes)
            return try {
                val root = json.parseToJsonElement(
                    decodeJson(jsonBytes, 0, jsonBytes.size)
                ).jsonObject
                val readBinRange: (Long, Int) -> ByteArray? = { offset, length ->
                    val binDataOffset = trailing.binDataOffset
                    val binLength = trailing.binLength
                    if (binDataOffset == null || binLength == null || offset < 0L || length < 0 ||
                        offset > binLength - length.toLong()
                    ) {
                        null
                    } else {
                        try {
                            val data = ByteArray(length)
                            raf.seek(binDataOffset + offset)
                            raf.readFully(data)
                            data
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
                if (!assetVersionFits(root) ||
                    !extensionDeclarationsFit(root) ||
                    !buffersAndViewsFit(root, trailing.binLength, readBinRange)
                ) return Stats()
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
        if (Integer.toUnsignedLong(buffer.getInt(8)) != bytes.size.toLong()) return Stats()

        val jsonChunkLength = buffer.getInt(12)
        if (buffer.getInt(16) != CHUNK_TYPE_JSON) return Stats()
        if (jsonChunkLength <= 0) return Stats()

        val jsonStart = 20
        if (jsonChunkLength > bytes.size - jsonStart || jsonChunkLength % 4 != 0) return Stats()
        val jsonChunkEnd = jsonStart + jsonChunkLength
        val trailing = scanTrailingChunks(buffer, jsonChunkEnd, bytes.size)
        if (!trailing.valid) return Stats()
        if (jsonChunkLength > MAX_JSON_CHUNK_BYTES) {
            return Stats(parseStatus = ParseStatus.OVERSIZED_JSON)
        }
        val jsonEnd = jsonStart + jsonChunkLength

        return try {
            val root = json.parseToJsonElement(
                decodeJson(bytes, jsonStart, jsonEnd - jsonStart)
            ).jsonObject
            val readBinRange: (Long, Int) -> ByteArray? = { offset, length ->
                val binDataOffset = trailing.binDataOffset
                val binLength = trailing.binLength
                if (binDataOffset == null || binLength == null || offset < 0L ||
                    offset > binLength - length.toLong() ||
                    binDataOffset + offset > bytes.size.toLong() - length.toLong()
                ) {
                    null
                } else {
                    bytes.copyOfRange(
                        (binDataOffset + offset).toInt(),
                        (binDataOffset + offset + length).toInt()
                    )
                }
            }
            if (!assetVersionFits(root) ||
                !extensionDeclarationsFit(root) ||
                !buffersAndViewsFit(root, trailing.binLength, readBinRange)
            ) return Stats()
            extractStats(root)
        } catch (_: Exception) {
            Stats()
        }
    }

    /** Decodes GLB JSON as strict UTF-8; malformed sequences must not become replacement characters. */
    private fun decodeJson(bytes: ByteArray, offset: Int, length: Int): String =
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, offset, length))
            .toString()

    private data class TrailingChunks(
        val valid: Boolean,
        val binLength: Long?,
        val binDataOffset: Long? = null
    )

    /** Verifies all trailing chunk boundaries without reading their payloads. */
    private fun scanTrailingChunks(
        raf: java.io.RandomAccessFile,
        start: Long,
        end: Long
    ): TrailingChunks {
        var offset = start
        var binLength: Long? = null
        var binDataOffset: Long? = null
        val chunkHeader = ByteArray(8)
        while (offset < end) {
            val headerSize = chunkHeader.size.toLong()
            if (end - offset < headerSize) return TrailingChunks(false, null)
            raf.seek(offset)
            raf.readFully(chunkHeader)
            val header = ByteBuffer.wrap(chunkHeader).order(ByteOrder.LITTLE_ENDIAN)
            val chunkLength = Integer.toUnsignedLong(header.getInt(0))
            val chunkType = header.getInt(4)
            if (chunkLength % 4L != 0L || chunkType == CHUNK_TYPE_JSON) {
                return TrailingChunks(false, null)
            }
            if (chunkLength > end - offset - headerSize) return TrailingChunks(false, null)
            if (chunkType == CHUNK_TYPE_BIN) {
                if (binLength != null || offset != start) return TrailingChunks(false, null)
                binLength = chunkLength
                binDataOffset = offset + headerSize
            }
            offset += headerSize + chunkLength
        }
        return TrailingChunks(offset == end, binLength, binDataOffset)
    }

    /** ByteArray counterpart to [scanTrailingChunks]. */
    private fun scanTrailingChunks(buffer: ByteBuffer, start: Int, end: Int): TrailingChunks {
        var offset = start
        var binLength: Long? = null
        var binDataOffset: Long? = null
        while (offset < end) {
            if (end - offset < 8) return TrailingChunks(false, null)
            val chunkLength = Integer.toUnsignedLong(buffer.getInt(offset))
            val chunkType = buffer.getInt(offset + 4)
            if (chunkLength % 4L != 0L || chunkType == CHUNK_TYPE_JSON) {
                return TrailingChunks(false, null)
            }
            if (chunkLength > (end - offset - 8).toLong()) return TrailingChunks(false, null)
            if (chunkType == CHUNK_TYPE_BIN) {
                if (binLength != null || offset != start) return TrailingChunks(false, null)
                binLength = chunkLength
                binDataOffset = offset.toLong() + 8L
            }
            offset = (offset.toLong() + 8L + chunkLength).toInt()
        }
        return TrailingChunks(offset == end, binLength, binDataOffset)
    }

    /** glTF version string syntax: two decimal components without leading zeroes. */
    private val assetVersionPattern = Regex("(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})")

    /** Khronos root-array schemas require at least one item whenever an array is present. */
    private fun rootArraysMeetMinimum(root: JsonObject): Boolean {
        for (key in listOf(
            "accessors", "animations", "bufferViews", "buffers", "cameras", "images",
            "materials", "meshes", "nodes", "samplers", "scenes", "skins", "textures"
        )) {
            if (key in root) {
                val array = root[key] as? JsonArray ?: return false
                if (array.isEmpty()) return false
            }
        }
        return true
    }

    /** Validates extension declaration arrays and the required-subset-used constraint. */
    private fun extensionDeclarationsFit(root: JsonObject): Boolean {
        fun names(key: String): Set<String>? {
            if (key !in root) return emptySet()
            val array = root[key] as? JsonArray ?: return null
            if (array.isEmpty()) return null
            val result = mutableSetOf<String>()
            for (element in array) {
                val primitive = element as? JsonPrimitive ?: return null
                if (!primitive.isString || !result.add(primitive.content)) return null
            }
            return result
        }

        val used = names("extensionsUsed") ?: return false
        val required = names("extensionsRequired") ?: return false
        if (!used.containsAll(required)) return false

        fun extensionObjectsAreDeclared(element: JsonElement): Boolean {
            return when (element) {
                is JsonObject -> {
                    val extensionElement = element["extensions"]
                    val extensions = if (extensionElement != null) {
                        extensionElement as? JsonObject ?: return false
                    } else {
                        null
                    }
                    (extensions == null || used.containsAll(extensions.keys)) &&
                        element.values.all { child -> extensionObjectsAreDeclared(child) }
                }
                is JsonArray -> element.all { child -> extensionObjectsAreDeclared(child) }
                else -> true
            }
        }
        return extensionObjectsAreDeclared(root)
    }

    /** Validates root variants and every primitive mapping against the Khronos schema and cross-references. */
    private fun materialVariantsFit(root: JsonObject): Boolean {
        val rootExtensions = root["extensions"]?.let { it as? JsonObject ?: return false }
        val variantsExtension = rootExtensions?.get("KHR_materials_variants")?.let {
            it as? JsonObject ?: return false
        }
        val variants = if (variantsExtension != null) {
            val array = variantsExtension["variants"] as? JsonArray ?: return false
            if (array.isEmpty()) return false
            array.forEach { item ->
                val variant = item as? JsonObject ?: return false
                val name = variant["name"] as? JsonPrimitive ?: return false
                if (!name.isString) return false
            }
            array
        } else {
            null
        }
        val materials = optionalArray(root, "materials") ?: return false
        val meshes = optionalArray(root, "meshes") ?: return false
        for (meshElement in meshes) {
            val mesh = meshElement as? JsonObject ?: return false
            val primitives = mesh["primitives"]?.let { it as? JsonArray ?: return false }
                ?: continue
            for (primitiveElement in primitives) {
                val primitive = primitiveElement as? JsonObject ?: return false
                val extensions = primitive["extensions"]?.let { it as? JsonObject ?: return false }
                    ?: continue
                val extension = extensions["KHR_materials_variants"]?.let {
                    it as? JsonObject ?: return false
                } ?: continue
                val availableVariants = variants ?: return false
                val mappings = extension["mappings"] as? JsonArray ?: return false
                if (mappings.isEmpty()) return false
                val mappedVariantIndices = mutableSetOf<Int>()
                for (mappingElement in mappings) {
                    val mapping = mappingElement as? JsonObject ?: return false
                    val material = mapping["material"] ?: return false
                    if (referenceIndex(material, materials.size) == null) return false
                    val variantIndices = mapping["variants"] as? JsonArray ?: return false
                    if (variantIndices.isEmpty()) return false
                    val indicesInMapping = mutableSetOf<Int>()
                    for (variantElement in variantIndices) {
                        val index = referenceIndex(variantElement, availableVariants.size) ?: return false
                        if (!indicesInMapping.add(index) || !mappedVariantIndices.add(index)) return false
                    }
                }
            }
        }
        return true
    }

    /** Validates the required glTF asset/version fields and the minVersion ordering. */
    private fun assetVersionFits(root: JsonObject): Boolean {
        val asset = root["asset"] as? JsonObject ?: return false
        for (key in listOf("copyright", "generator")) {
            if (key in asset) {
                val value = asset[key] as? JsonPrimitive ?: return false
                if (!value.isString) return false
            }
        }
        val version = asset.stringOrNull("version") ?: return false
        val versionParts = parseAssetVersion(version) ?: return false
        if ("minVersion" !in asset) return true
        val minVersion = asset.stringOrNull("minVersion") ?: return false
        val minParts = parseAssetVersion(minVersion) ?: return false
        return minParts.first < versionParts.first ||
            (minParts.first == versionParts.first && minParts.second <= versionParts.second)
    }

    private fun parseAssetVersion(value: String): Pair<Long, Long>? {
        val match = assetVersionPattern.matchEntire(value) ?: return null
        val major = match.groupValues[1].toLongOrNull() ?: return null
        val minor = match.groupValues[2].toLongOrNull() ?: return null
        return major to minor
    }

    /** Checks declared buffer lengths and every bufferView range without loading payloads. */
    private fun buffersAndViewsFit(
        root: JsonObject,
        binLength: Long?,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        if (!rootArraysMeetMinimum(root)) return false
        val buffersElement = root["buffers"]
        val buffers = when (buffersElement) {
            null -> {
                if (binLength != null) return false
                emptyList()
            }
            is JsonArray -> buffersElement
            else -> return false
        }

        if (buffers.isEmpty() && binLength != null) return false

        val bufferLengths = ArrayList<Long>(buffers.size)
        buffers.forEachIndexed { index, element ->
            val buffer = element as? JsonObject ?: return false
            val declaredLength = buffer.longOrNull("byteLength") ?: return false
            if (declaredLength <= 0L) return false
            if (index == 0) {
                if ("uri" in buffer) return false
                if (binLength == null) {
                    if (declaredLength != 0L) return false
                } else if (binLength < declaredLength || binLength - declaredLength > 3L) {
                    return false
                }
            } else {
                val uri = buffer.stringOrNull("uri") ?: return false
                if (!iriReferenceFits(uri)) return false
            }
            bufferLengths += declaredLength
        }

        val views = when (val viewsElement = root["bufferViews"]) {
            null -> emptyList()
            is JsonArray -> viewsElement
            else -> return false
        }
        val viewObjects = ArrayList<JsonObject>(views.size)
        views.forEach { element ->
            val view = element as? JsonObject ?: return false
            if ("target" in view && view.longOrNull("target") !in setOf(34962L, 34963L)) {
                return false
            }
            if ("byteStride" in view) {
                val stride = view.longOrNull("byteStride") ?: return false
                if (stride !in 4L..252L || stride % 4L != 0L) return false
            }
            val bufferIndexLong = view.longOrNull("buffer") ?: return false
            if (bufferIndexLong < 0L || bufferIndexLong >= bufferLengths.size.toLong()) return false
            val bufferIndex = bufferIndexLong.toInt()
            val byteOffset = if ("byteOffset" in view) {
                view.longOrNull("byteOffset") ?: return false
            } else {
                0L
            }
            val byteLength = view.longOrNull("byteLength") ?: return false
            val bufferLength = bufferLengths[bufferIndex]
            val byteStride = view.longOrNull("byteStride")
            if (byteStride != null && byteStride > byteLength) return false
            if (byteOffset < 0L || byteLength <= 0L || byteOffset > bufferLength ||
                byteLength > bufferLength - byteOffset
            ) {
                return false
            }
            viewObjects += view
        }

        return accessorRangesFit(root, viewObjects, readBinRange) &&
            bufferViewUsageFits(root, viewObjects) &&
            meshAccessorReferencesFit(root, viewObjects, readBinRange) &&
            animationReferencesFit(root, viewObjects, readBinRange) &&
            sceneGraphReferencesFit(root, viewObjects, readBinRange) &&
            punctualLightsFit(root) &&
            cameraDefinitionsFit(root) &&
            textureReferencesFit(root, viewObjects) &&
            materialVariantsFit(root)
    }

    /** Enforces glTF's single-data-kind rules for buffer views. */
    private fun bufferViewUsageFits(root: JsonObject, views: List<JsonObject>): Boolean {
        val accessors = optionalArray(root, "accessors") ?: return false
        val usageByAccessor = Array(accessors.size) { mutableSetOf<String>() }
        val usageByView = Array(views.size) { mutableSetOf<String>() }
        val vertexAttributeAccessorsByView = Array(views.size) { mutableSetOf<Int>() }

        fun markAccessor(index: Int, usage: String): Boolean {
            val accessor = accessors.getOrNull(index) as? JsonObject ?: return false
            usageByAccessor[index].add(usage)
            if ("bufferView" in accessor) {
                val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size)
                    ?: return false
                usageByView[viewIndex].add(usage)
                if (usage == "vertex-attribute") vertexAttributeAccessorsByView[viewIndex].add(index)
            }
            return true
        }

        fun markAccessorReference(reference: JsonElement, usage: String): Boolean {
            val accessorIndex = accessorReferenceIndex(reference, accessors.size) ?: return false
            return markAccessor(accessorIndex, usage)
        }

        fun markViewReference(reference: JsonElement, usage: String): Boolean {
            val viewIndex = referenceIndex(reference, views.size) ?: return false
            usageByView[viewIndex].add(usage)
            return true
        }

        val meshes = optionalArray(root, "meshes") ?: return false
        for (meshElement in meshes) {
            val mesh = meshElement as? JsonObject ?: return false
            val primitives = when (val value = mesh["primitives"]) {
                null -> continue
                is JsonArray -> value
                else -> return false
            }
            for (primitiveElement in primitives) {
                val primitive = primitiveElement as? JsonObject ?: return false
                val attributes = primitive["attributes"] as? JsonObject ?: return false
                for (reference in attributes.values) {
                    if (!markAccessorReference(reference, "vertex-attribute")) return false
                }
                primitive["indices"]?.let { reference ->
                    if (!markAccessorReference(reference, "vertex-index")) return false
                }
                when (val targets = primitive["targets"]) {
                    null -> Unit
                    is JsonArray -> for (targetElement in targets) {
                        val target = targetElement as? JsonObject ?: return false
                        for (reference in target.values) {
                            if (!markAccessorReference(reference, "vertex-attribute")) return false
                        }
                    }
                    else -> return false
                }
            }
        }

        val skins = optionalArray(root, "skins") ?: return false
        for (skinElement in skins) {
            val skin = skinElement as? JsonObject ?: return false
            skin["inverseBindMatrices"]?.let { reference ->
                if (!markAccessorReference(reference, "inverse-bind-matrix")) return false
            }
        }

        val animations = optionalArray(root, "animations") ?: return false
        for (animationElement in animations) {
            val animation = animationElement as? JsonObject ?: return false
            val samplers = animation["samplers"] as? JsonArray ?: continue
            for (samplerElement in samplers) {
                val sampler = samplerElement as? JsonObject ?: return false
                for (key in listOf("input", "output")) {
                    val reference = sampler[key] ?: continue
                    val accessorIndex = accessorReferenceIndex(reference, accessors.size) ?: continue
                    if (!markAccessor(accessorIndex, "other-accessor")) return false
                }
            }
        }

        val images = optionalArray(root, "images") ?: return false
        for (imageElement in images) {
            val image = imageElement as? JsonObject ?: return false
            image["bufferView"]?.let { reference ->
                if (!markViewReference(reference, "image")) return false
            }
        }

        for (index in accessors.indices) {
            val accessor = accessors[index] as? JsonObject ?: return false
            if (usageByAccessor[index].isEmpty() && !markAccessor(index, "other-accessor")) return false
            val sparse = accessor["sparse"] ?: continue
            val sparseObject = sparse as? JsonObject ?: return false
            val indices = sparseObject["indices"] as? JsonObject ?: return false
            val values = sparseObject["values"] as? JsonObject ?: return false
            if (!markViewReference(indices["bufferView"] ?: return false, "sparse-index") ||
                !markViewReference(values["bufferView"] ?: return false, "sparse-value")
            ) {
                return false
            }
        }

        for (index in views.indices) {
            val view = views[index]
            val usages = usageByView[index]
            if (usages.size > 1) return false
            if ("target" in view && usages.isNotEmpty()) {
                val target = view.longOrNull("target") ?: return false
                val expectedTarget = when (usages.single()) {
                    "vertex-attribute" -> 34962L
                    "vertex-index" -> 34963L
                    else -> return false
                }
                if (target != expectedTarget) return false
            }
            if (vertexAttributeAccessorsByView[index].size > 1 && "byteStride" !in view) return false
            if ("byteStride" in view && usages != setOf("vertex-attribute")) return false
        }
        return true
    }

    /** Checks every accessor index used by mesh attributes, indices, and morph targets. */
    private fun meshAccessorReferencesFit(
        root: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val meshesElement = root["meshes"] ?: return true
        val meshes = meshesElement as? JsonArray ?: return false
        val accessors = root["accessors"] as? JsonArray ?: JsonArray(emptyList())
        val accessorCount = accessors.size
        val materials = optionalArray(root, "materials") ?: return false
        val meshQuantizationRequired = extensionIsRequired(root, "KHR_mesh_quantization")

        meshes.forEach { meshElement ->
            val mesh = meshElement as? JsonObject ?: return false
            val primitivesElement = mesh["primitives"] ?: return false
            val primitives = primitivesElement as? JsonArray ?: return false
            if (primitives.isEmpty()) return false
            primitives.forEach { primitiveElement ->
                val primitive = primitiveElement as? JsonObject ?: return false
                if ("mode" in primitive) {
                    val mode = primitive.longOrNull("mode") ?: return false
                    if (mode !in 0L..6L) return false
                }
                val attributes = primitive["attributes"] as? JsonObject ?: return false
                if (!indexedAttributesHaveNoGaps(attributes.keys)) return false
                val positionIndex = accessorReferenceIndex(attributes["POSITION"] ?: return false, accessorCount)
                    ?: return false
                val positionAccessor = accessors[positionIndex] as? JsonObject ?: return false
                if (positionAccessor.stringOrNull("type") != "VEC3" ||
                    !accessorBoundsFit(positionAccessor, componentCount = 3)
                ) return false
                val vertexCount = positionAccessor.longOrNull("count") ?: return false
                attributes.forEach { (semantic, reference) ->
                    val attributeIndex = accessorReferenceIndex(reference, accessorCount) ?: return false
                    val attributeAccessor = accessors[attributeIndex] as? JsonObject ?: return false
                    if (attributeAccessor.longOrNull("count") != vertexCount) return false
                    if (!accessorTargetFits(attributeAccessor, views, 34962L)) return false
                    if (!attributeAccessorFits(semantic, attributeAccessor, meshQuantizationRequired) ||
                        !vertexFloatValuesFit(semantic, attributeAccessor, views, readBinRange)
                    ) {
                        return false
                    }
                }
                if (!skinningJointIndicesUnique(attributes, accessors, views, vertexCount, readBinRange)) {
                    return false
                }
                val materialIndex = primitive["material"]?.let {
                    referenceIndex(it, materials.size) ?: return false
                }
                if (materialIndex != null) {
                    val material = materials[materialIndex] as? JsonObject ?: return false
                    val requiredTexCoords = materialTextureCoordinateSets(material) ?: return false
                    if (requiredTexCoords.any { "TEXCOORD_$it" !in attributes }) return false
                    if (!materialTangentSpaceFits(material, attributes)) return false
                }
                val indices = primitive["indices"]
                var primitiveVertexCount = vertexCount
                if (indices != null) {
                    val indicesAccessorIndex = accessorReferenceIndex(indices, accessorCount) ?: return false
                    val indicesAccessor = accessors[indicesAccessorIndex] as? JsonObject ?: return false
                    primitiveVertexCount = indicesAccessor.longOrNull("count") ?: return false
                    if (indicesAccessor.stringOrNull("type") != "SCALAR" ||
                        indicesAccessor.longOrNull("componentType") !in setOf(5121L, 5123L, 5125L)
                    ) {
                        return false
                    }
                    if (normalizedFlag(indicesAccessor) != false) return false
                    if (!indexAccessorValuesFit(indicesAccessor, views, vertexCount, readBinRange)) {
                        return false
                    }
                    if ("bufferView" in indicesAccessor) {
                        val viewIndex = referencedViewIndex(
                            indicesAccessor.longOrNull("bufferView"),
                            views.size
                        ) ?: return false
                        val indexView = views[viewIndex]
                        if ("byteStride" in indexView) return false
                        if ("target" in indexView && indexView.longOrNull("target") != 34963L) {
                            return false
                        }
                    }
                }
                val mode = primitive.longOrNull("mode") ?: 4L
                if (!primitiveTopologyFits(mode, primitiveVertexCount)) return false

                val targetsElement = primitive["targets"]
                if (targetsElement != null) {
                    val targets = targetsElement as? JsonArray ?: return false
                    if (targets.isEmpty()) return false
                    val meshTargetCount = meshMorphTargetCount(mesh) ?: return false
                    if (meshTargetCount != targets.size) return false
                    targets.forEach { targetElement ->
                        val target = targetElement as? JsonObject ?: return false
                        target.forEach { (semantic, reference) ->
                            if (semantic !in attributes) return false
                            val targetIndex = accessorReferenceIndex(reference, accessorCount) ?: return false
                            val targetAccessor = accessors[targetIndex] as? JsonObject ?: return false
                            if (targetAccessor.longOrNull("count") != vertexCount ||
                                !accessorTargetFits(targetAccessor, views, 34962L) ||
                                !morphTargetAttributeFits(semantic, targetAccessor, meshQuantizationRequired) ||
                                !vertexFloatValuesFit(
                                    semantic, targetAccessor, views, readBinRange, isMorphTarget = true
                                )
                            ) {
                                return false
                            }
                        }
                    }
                }
            }
            if ("weights" in mesh) {
                val targetCount = meshMorphTargetCount(mesh) ?: return false
                val weights = mesh["weights"] as? JsonArray ?: return false
                if (weights.isEmpty() || weights.size != targetCount ||
                    weights.any { finiteNumber(it) == null }
                ) {
                    return false
                }
            }
        }
        return true
    }

    /** Checks declared integer accessor bounds against dense and sparse BIN-backed values. */
    private fun integerAccessorBoundsMatch(
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val componentType = accessor.longOrNull("componentType") ?: return false
        val componentSize = when (componentType) {
            5120L, 5121L -> 1L
            5122L, 5123L -> 2L
            5125L -> 4L
            else -> return true
        }
        val hasMinimum = "min" in accessor
        val hasMaximum = "max" in accessor
        if (!hasMinimum && !hasMaximum) return true
        val count = accessor.longOrNull("count") ?: return false
        if (count <= 0L) return false
        val sparse = accessor["sparse"]?.let { it as? JsonObject ?: return false }
        if (sparse != null) {
            val sparseCount = sparse.longOrNull("count") ?: return false
            if (sparseCount <= 0L || sparseCount > count) return false
            if (sparseCount != count && "bufferView" in accessor) {
                return integerSparseDenseBaseBoundsMatch(
                    accessor, sparse, componentType, componentSize, count, sparseCount,
                    hasMinimum, hasMaximum, views, readBinRange
                )
            }
            return integerSparseBoundsMatch(
                accessor, sparse, componentType, componentSize, count, sparseCount,
                hasMinimum, hasMaximum, views, readBinRange
            )
        }
        if ("bufferView" !in accessor) return true
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
        val view = views[viewIndex]
        if (view.longOrNull("buffer") != 0L) return true

        val type = accessor.stringOrNull("type") ?: return false
        val componentOffsets = integerAccessorComponentOffsets(type, componentSize) ?: return false
        val componentCount = componentOffsets.size
        val minimum = LongArray(componentCount) { Long.MAX_VALUE }
        val maximum = LongArray(componentCount) { Long.MIN_VALUE }
        val elementSize = accessorElementSize(type, componentSize) ?: return false
        val stride = view.longOrNull("byteStride") ?: elementSize
        val baseOffset = try {
            Math.addExact(view.longOrNull("byteOffset") ?: 0L, accessor.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            return false
        }
        var first = 0L
        while (first < count) {
            val rows = minOf(128L, count - first).toInt()
            val byteCount = try {
                Math.toIntExact(Math.addExact(Math.multiplyExact(rows - 1L, stride), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val offset = try {
                Math.addExact(baseOffset, Math.multiplyExact(first, stride))
            } catch (_: ArithmeticException) {
                return false
            }
            val bytes = readBinRange(offset, byteCount) ?: return false
            if (bytes.size != byteCount) return false
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(rows) { row ->
                val rowOffset = Math.toIntExact(Math.multiplyExact(row.toLong(), stride))
                componentOffsets.forEachIndexed { component, componentOffset ->
                    data.position(rowOffset + Math.toIntExact(componentOffset))
                    val value = integerComponentValue(data, componentType) ?: return false
                    minimum[component] = minOf(minimum[component], value)
                    maximum[component] = maxOf(maximum[component], value)
                }
            }
            first += rows.toLong()
        }
        val declaredMinimum = if (hasMinimum) accessor["min"] as? JsonArray ?: return false else null
        val declaredMaximum = if (hasMaximum) accessor["max"] as? JsonArray ?: return false else null
        if (declaredMinimum?.size?.let { it != componentCount } == true ||
            declaredMaximum?.size?.let { it != componentCount } == true
        ) return false
        return (0 until componentCount).all { component ->
            (declaredMinimum == null ||
                finiteNumber(declaredMinimum[component]) == minimum[component].toDouble()) &&
                (declaredMaximum == null ||
                    finiteNumber(declaredMaximum[component]) == maximum[component].toDouble())
        }
    }

    /** Checks BIN-backed FLOAT accessor bounds after rounding JSON values to float32. */
    private fun floatAccessorBoundsMatch(
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        if (accessor.longOrNull("componentType") != 5126L || "min" !in accessor && "max" !in accessor) {
            return true
        }
        val type = accessor.stringOrNull("type") ?: return false
        val componentOffsets = integerAccessorComponentOffsets(type, 4L) ?: return false
        val componentCount = componentOffsets.size
        val elementSize = accessorElementSize(type, 4L) ?: return false
        val count = accessor.longOrNull("count") ?: return false
        val minimum = FloatArray(componentCount) { Float.POSITIVE_INFINITY }
        val maximum = FloatArray(componentCount) { Float.NEGATIVE_INFINITY }
        val sparse = accessor["sparse"]?.let { it as? JsonObject ?: return false }

        if (sparse != null) {
            return floatSparseAccessorBoundsMatch(
                accessor, sparse, views, readBinRange, componentOffsets, elementSize,
                count, minimum, maximum
            )
        }
        if ("bufferView" !in accessor) return true // Implicit-zero bounds are checked by accessorBoundsFieldsFit.
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
        val view = views[viewIndex]
        if (view.longOrNull("buffer") != 0L) return true
        val stride = view.longOrNull("byteStride") ?: elementSize
        val baseOffset = try {
            Math.addExact(view.longOrNull("byteOffset") ?: 0L, accessor.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            return false
        }
        var first = 0L
        while (first < count) {
            val rows = minOf(128L, count - first).toInt()
            val byteCount = try {
                Math.toIntExact(Math.addExact(Math.multiplyExact(rows - 1L, stride), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val offset = try {
                Math.addExact(baseOffset, Math.multiplyExact(first, stride))
            } catch (_: ArithmeticException) {
                return false
            }
            val bytes = readBinRange(offset, byteCount) ?: return false
            if (bytes.size != byteCount) return false
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(rows) { row ->
                val rowOffset = Math.toIntExact(Math.multiplyExact(row.toLong(), stride))
                componentOffsets.forEachIndexed { component, componentOffset ->
                    data.position(rowOffset + Math.toIntExact(componentOffset))
                    val value = data.float
                    if (!value.isFinite()) return false
                    minimum[component] = minOf(minimum[component], value)
                    maximum[component] = maxOf(maximum[component], value)
                }
            }
            first += rows.toLong()
        }
        return floatBoundsMatch(accessor, componentCount, minimum, maximum)
    }

    /** Computes effective bounds for BIN sparse data, preserving the base values not replaced. */
    private fun floatSparseAccessorBoundsMatch(
        accessor: JsonObject,
        sparse: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?,
        componentOffsets: LongArray,
        elementSize: Long,
        count: Long,
        minimum: FloatArray,
        maximum: FloatArray
    ): Boolean {
        val sparseCount = sparse.longOrNull("count") ?: return false
        if (sparseCount <= 0L || sparseCount > count) return false
        // Extension-provided or external base data cannot be inspected locally.
        if ("extensions" in accessor) return true

        val indices = sparse["indices"] as? JsonObject ?: return false
        val indicesViewIndex = referencedViewIndex(indices.longOrNull("bufferView"), views.size) ?: return false
        val indicesView = views[indicesViewIndex]
        if (indicesView.longOrNull("buffer") != 0L) return true
        val indicesComponentSize = when (indices.longOrNull("componentType")) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val indicesOffset = indices.longOrNull("byteOffset") ?: 0L
        if (indicesOffset < 0L) return false
        val indicesAbsoluteOffset = try {
            Math.addExact(indicesView.longOrNull("byteOffset") ?: 0L, indicesOffset)
        } catch (_: ArithmeticException) {
            return false
        }
        if (!sparseIndexValuesFit(
                indicesAbsoluteOffset, sparseCount, indicesComponentSize, count, readBinRange
            )
        ) return false

        val values = sparse["values"] as? JsonObject ?: return false
        val valuesViewIndex = referencedViewIndex(values.longOrNull("bufferView"), views.size) ?: return false
        val valuesView = views[valuesViewIndex]
        if (valuesView.longOrNull("buffer") != 0L) return true
        if ("byteStride" in valuesView) return false
        val valuesOffset = values.longOrNull("byteOffset") ?: 0L
        if (valuesOffset < 0L) return false
        val valuesAbsoluteOffset = try {
            Math.addExact(valuesView.longOrNull("byteOffset") ?: 0L, valuesOffset)
        } catch (_: ArithmeticException) {
            return false
        }

        if (sparseCount < count && "bufferView" in accessor) {
            val baseViewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
            val baseView = views[baseViewIndex]
            if (baseView.longOrNull("buffer") != 0L) return true
            return floatSparseDenseBaseBoundsMatch(
                accessor, baseView, readBinRange, componentOffsets, elementSize,
                count, sparseCount, indicesComponentSize, indicesAbsoluteOffset,
                valuesAbsoluteOffset, minimum, maximum
            )
        }

        // An omitted base bufferView denotes all-zero values; untouched rows affect every bound.
        if (sparseCount < count && "bufferView" !in accessor) {
            for (component in minimum.indices) {
                minimum[component] = 0f
                maximum[component] = 0f
            }
        }
        var first = 0L
        while (first < sparseCount) {
            val rows = minOf(128L, sparseCount - first).toInt()
            val byteCount = try {
                Math.toIntExact(Math.multiplyExact(rows.toLong(), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val offset = try {
                Math.addExact(valuesAbsoluteOffset, Math.multiplyExact(first, elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val bytes = readBinRange(offset, byteCount) ?: return false
            if (bytes.size != byteCount) return false
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(rows) { row ->
                val rowOffset = Math.toIntExact(Math.multiplyExact(row.toLong(), elementSize))
                componentOffsets.forEachIndexed { component, componentOffset ->
                    data.position(rowOffset + Math.toIntExact(componentOffset))
                    val value = data.float
                    if (!value.isFinite()) return false
                    minimum[component] = minOf(minimum[component], value)
                    maximum[component] = maxOf(maximum[component], value)
                }
            }
            first += rows.toLong()
        }
        return floatBoundsMatch(accessor, minimum.size, minimum, maximum)
    }

    /** Merges sparse replacements with their dense BIN base while keeping memory chunk-bounded. */
    private fun floatSparseDenseBaseBoundsMatch(
        accessor: JsonObject,
        baseView: JsonObject,
        readBinRange: (Long, Int) -> ByteArray?,
        componentOffsets: LongArray,
        elementSize: Long,
        count: Long,
        sparseCount: Long,
        indicesComponentSize: Long,
        indicesAbsoluteOffset: Long,
        valuesAbsoluteOffset: Long,
        minimum: FloatArray,
        maximum: FloatArray
    ): Boolean {
        val stride = baseView.longOrNull("byteStride") ?: elementSize
        val baseOffset = try {
            Math.addExact(baseView.longOrNull("byteOffset") ?: 0L, accessor.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            return false
        }
        var sparseLoaded = 0L
        var sparseBlockSize = 0
        var sparseBlockPosition = 0
        var sparseBlockIndices = LongArray(0)
        var sparseBlockValues = ByteArray(0)
        fun loadSparseBlock(): Boolean {
            val entries = minOf(128L, sparseCount - sparseLoaded).toInt()
            if (entries <= 0) return false
            val indexByteCount = try {
                Math.toIntExact(Math.multiplyExact(entries.toLong(), indicesComponentSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val indexOffset = try {
                Math.addExact(indicesAbsoluteOffset, Math.multiplyExact(sparseLoaded, indicesComponentSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val indexBytes = readBinRange(indexOffset, indexByteCount) ?: return false
            if (indexBytes.size != indexByteCount) return false
            val indexData = ByteBuffer.wrap(indexBytes).order(ByteOrder.LITTLE_ENDIAN)
            val blockIndices = LongArray(entries)
            repeat(entries) { index ->
                blockIndices[index] = when (indicesComponentSize) {
                    1L -> indexData.get().toLong() and 0xffL
                    2L -> indexData.short.toLong() and 0xffffL
                    4L -> indexData.int.toLong() and 0xffff_ffffL
                    else -> return false
                }
            }
            val valuesByteCount = try {
                Math.toIntExact(Math.multiplyExact(entries.toLong(), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val valuesOffset = try {
                Math.addExact(valuesAbsoluteOffset, Math.multiplyExact(sparseLoaded, elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val valueBytes = readBinRange(valuesOffset, valuesByteCount) ?: return false
            if (valueBytes.size != valuesByteCount) return false
            sparseBlockIndices = blockIndices
            sparseBlockValues = valueBytes
            sparseBlockSize = entries
            sparseBlockPosition = 0
            sparseLoaded += entries.toLong()
            return true
        }

        var first = 0L
        while (first < count) {
            val rows = minOf(128L, count - first).toInt()
            val baseByteCount = try {
                Math.toIntExact(Math.addExact(Math.multiplyExact(rows - 1L, stride), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val baseChunkOffset = try {
                Math.addExact(baseOffset, Math.multiplyExact(first, stride))
            } catch (_: ArithmeticException) {
                return false
            }
            val baseBytes = readBinRange(baseChunkOffset, baseByteCount) ?: return false
            if (baseBytes.size != baseByteCount) return false
            val baseData = ByteBuffer.wrap(baseBytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(rows) { row ->
                if (sparseBlockPosition >= sparseBlockSize && sparseLoaded < sparseCount) {
                    if (!loadSparseBlock()) return false
                }
                val accessorIndex = first + row.toLong()
                val hasReplacement = sparseBlockPosition < sparseBlockSize &&
                    sparseBlockIndices[sparseBlockPosition] == accessorIndex
                if (sparseBlockPosition < sparseBlockSize &&
                    sparseBlockIndices[sparseBlockPosition] < accessorIndex
                ) return false
                val baseRowOffset = Math.toIntExact(Math.multiplyExact(row.toLong(), stride))
                val replacementRowOffset = Math.toIntExact(
                    Math.multiplyExact(sparseBlockPosition.toLong(), elementSize)
                )
                val replacementData = if (hasReplacement) {
                    ByteBuffer.wrap(sparseBlockValues).order(ByteOrder.LITTLE_ENDIAN)
                } else {
                    null
                }
                componentOffsets.forEachIndexed { component, componentOffset ->
                    val valueOffset = Math.toIntExact(componentOffset)
                    val value = if (replacementData != null) {
                        replacementData.position(replacementRowOffset + valueOffset)
                        replacementData.float
                    } else {
                        baseData.position(baseRowOffset + valueOffset)
                        baseData.float
                    }
                    if (!value.isFinite()) return false
                    minimum[component] = minOf(minimum[component], value)
                    maximum[component] = maxOf(maximum[component], value)
                }
                if (hasReplacement) sparseBlockPosition++
            }
            first += rows.toLong()
        }
        if (sparseLoaded != sparseCount || sparseBlockPosition != sparseBlockSize) return false
        return floatBoundsMatch(accessor, minimum.size, minimum, maximum)
    }

    /** Accepts float bounds only when they match after conversion to their float32 storage type. */
    private fun floatBoundsMatch(
        accessor: JsonObject,
        componentCount: Int,
        minimum: FloatArray,
        maximum: FloatArray
    ): Boolean {
        val declaredMinimum = if ("min" in accessor) accessor["min"] as? JsonArray ?: return false else null
        val declaredMaximum = if ("max" in accessor) accessor["max"] as? JsonArray ?: return false else null
        if (declaredMinimum?.size?.let { it != componentCount } == true ||
            declaredMaximum?.size?.let { it != componentCount } == true
        ) return false
        fun roundedBound(values: JsonArray?, component: Int): Float? {
            val primitive = values?.getOrNull(component) as? JsonPrimitive ?: return null
            if (primitive.isString) return null
            return primitive.content.toFloatOrNull()?.takeIf { it.isFinite() }
        }
        return (0 until componentCount).all { component ->
            (declaredMinimum == null || roundedBound(declaredMinimum, component) == minimum[component]) &&
                (declaredMaximum == null || roundedBound(declaredMaximum, component) == maximum[component])
        }
    }

    /** Checks BIN-backed sparse values when the base is implicit zero or fully replaced. */
    private fun integerSparseBoundsMatch(
        accessor: JsonObject,
        sparse: JsonObject,
        componentType: Long,
        componentSize: Long,
        count: Long,
        sparseCount: Long,
        hasMinimum: Boolean,
        hasMaximum: Boolean,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val type = accessor.stringOrNull("type") ?: return false
        val componentOffsets = integerAccessorComponentOffsets(type, componentSize) ?: return false
        val componentCount = componentOffsets.size
        val elementSize = accessorElementSize(type, componentSize) ?: return false

        val indices = sparse["indices"] as? JsonObject ?: return false
        val indicesViewIndex = referencedViewIndex(indices.longOrNull("bufferView"), views.size) ?: return false
        val indicesView = views[indicesViewIndex]
        if (indicesView.longOrNull("buffer") != 0L) return true
        val indicesComponentSize = when (indices.longOrNull("componentType")) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val indicesOffset = indices.longOrNull("byteOffset") ?: 0L
        if (indicesOffset < 0L) return false
        val indicesAbsoluteOffset = try {
            Math.addExact(indicesView.longOrNull("byteOffset") ?: 0L, indicesOffset)
        } catch (_: ArithmeticException) {
            return false
        }
        // Validate the ordered sparse indexes before using the replacement payload.
        if (!sparseIndexValuesFit(
                indicesAbsoluteOffset, sparseCount, indicesComponentSize, count, readBinRange
            )
        ) return false

        val values = sparse["values"] as? JsonObject ?: return false
        val valuesViewIndex = referencedViewIndex(values.longOrNull("bufferView"), views.size) ?: return false
        val valuesView = views[valuesViewIndex]
        if (valuesView.longOrNull("buffer") != 0L) return true
        if ("byteStride" in valuesView) return false
        val valuesOffset = values.longOrNull("byteOffset") ?: 0L
        if (valuesOffset < 0L) return false
        val valuesAbsoluteOffset = try {
            Math.addExact(valuesView.longOrNull("byteOffset") ?: 0L, valuesOffset)
        } catch (_: ArithmeticException) {
            return false
        }

        val minimum = LongArray(componentCount) { Long.MAX_VALUE }
        val maximum = LongArray(componentCount) { Long.MIN_VALUE }
        val declaredMinimum = if (hasMinimum) accessor["min"] as? JsonArray ?: return false else null
        val declaredMaximum = if (hasMaximum) accessor["max"] as? JsonArray ?: return false else null
        if (declaredMinimum?.size?.let { it != componentCount } == true ||
            declaredMaximum?.size?.let { it != componentCount } == true
        ) return false

        var first = 0L
        while (first < sparseCount) {
            val rows = minOf(128L, sparseCount - first).toInt()
            val byteCount = try {
                Math.toIntExact(Math.multiplyExact(rows.toLong(), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val offset = try {
                Math.addExact(valuesAbsoluteOffset, Math.multiplyExact(first, elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val bytes = readBinRange(offset, byteCount) ?: return false
            if (bytes.size != byteCount) return false
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(rows) { row ->
                val rowOffset = Math.toIntExact(Math.multiplyExact(row.toLong(), elementSize))
                componentOffsets.forEachIndexed { component, componentOffset ->
                    data.position(rowOffset + Math.toIntExact(componentOffset))
                    val value = integerComponentValue(data, componentType) ?: return false
                    minimum[component] = minOf(minimum[component], value)
                    maximum[component] = maxOf(maximum[component], value)
                }
            }
            first += rows.toLong()
        }
        if (sparseCount < count) {
            for (component in 0 until componentCount) {
                minimum[component] = minOf(minimum[component], 0L)
                maximum[component] = maxOf(maximum[component], 0L)
            }
        }
        return (0 until componentCount).all { component ->
            (declaredMinimum == null ||
                finiteNumber(declaredMinimum[component]) == minimum[component].toDouble()) &&
                (declaredMaximum == null ||
                    finiteNumber(declaredMaximum[component]) == maximum[component].toDouble())
        }
    }

    /** Merges BIN-backed sparse replacements with a dense base accessor without materializing it. */
    private fun integerSparseDenseBaseBoundsMatch(
        accessor: JsonObject,
        sparse: JsonObject,
        componentType: Long,
        componentSize: Long,
        count: Long,
        sparseCount: Long,
        hasMinimum: Boolean,
        hasMaximum: Boolean,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val type = accessor.stringOrNull("type") ?: return false
        val componentOffsets = integerAccessorComponentOffsets(type, componentSize) ?: return false
        val componentCount = componentOffsets.size
        val elementSize = accessorElementSize(type, componentSize) ?: return false

        val baseViewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
        val baseView = views[baseViewIndex]
        if (baseView.longOrNull("buffer") != 0L) return true
        val stride = baseView.longOrNull("byteStride") ?: elementSize
        if (stride < elementSize) return false
        val baseOffset = try {
            Math.addExact(baseView.longOrNull("byteOffset") ?: 0L, accessor.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            return false
        }

        val indices = sparse["indices"] as? JsonObject ?: return false
        val indicesViewIndex = referencedViewIndex(indices.longOrNull("bufferView"), views.size) ?: return false
        val indicesView = views[indicesViewIndex]
        if (indicesView.longOrNull("buffer") != 0L) return true
        val indicesComponentSize = when (indices.longOrNull("componentType")) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val indicesOffset = indices.longOrNull("byteOffset") ?: 0L
        if (indicesOffset < 0L) return false
        val indicesAbsoluteOffset = try {
            Math.addExact(indicesView.longOrNull("byteOffset") ?: 0L, indicesOffset)
        } catch (_: ArithmeticException) {
            return false
        }
        if (!sparseIndexValuesFit(
                indicesAbsoluteOffset, sparseCount, indicesComponentSize, count, readBinRange
            )
        ) return false

        val values = sparse["values"] as? JsonObject ?: return false
        val valuesViewIndex = referencedViewIndex(values.longOrNull("bufferView"), views.size) ?: return false
        val valuesView = views[valuesViewIndex]
        if (valuesView.longOrNull("buffer") != 0L) return true
        if ("byteStride" in valuesView) return false
        val valuesOffset = values.longOrNull("byteOffset") ?: 0L
        if (valuesOffset < 0L) return false
        val valuesAbsoluteOffset = try {
            Math.addExact(valuesView.longOrNull("byteOffset") ?: 0L, valuesOffset)
        } catch (_: ArithmeticException) {
            return false
        }

        val minimum = LongArray(componentCount) { Long.MAX_VALUE }
        val maximum = LongArray(componentCount) { Long.MIN_VALUE }
        val declaredMinimum = if (hasMinimum) accessor["min"] as? JsonArray ?: return false else null
        val declaredMaximum = if (hasMaximum) accessor["max"] as? JsonArray ?: return false else null
        if (declaredMinimum?.size?.let { it != componentCount } == true ||
            declaredMaximum?.size?.let { it != componentCount } == true
        ) return false

        var sparseLoaded = 0L
        var sparseBlockSize = 0
        var sparseBlockPosition = 0
        var sparseBlockIndices = LongArray(0)
        var sparseBlockValues = ByteArray(0)
        fun loadSparseBlock(): Boolean {
            val entries = minOf(128L, sparseCount - sparseLoaded).toInt()
            if (entries <= 0) return false
            val indexByteCount = try {
                Math.toIntExact(Math.multiplyExact(entries.toLong(), indicesComponentSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val indexOffset = try {
                Math.addExact(indicesAbsoluteOffset, Math.multiplyExact(sparseLoaded, indicesComponentSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val indexBytes = readBinRange(indexOffset, indexByteCount) ?: return false
            if (indexBytes.size != indexByteCount) return false
            val indexData = ByteBuffer.wrap(indexBytes).order(ByteOrder.LITTLE_ENDIAN)
            val blockIndices = LongArray(entries)
            for (i in 0 until entries) {
                blockIndices[i] = when (indicesComponentSize) {
                    1L -> indexData.get().toLong() and 0xffL
                    2L -> indexData.short.toLong() and 0xffffL
                    4L -> indexData.int.toLong() and 0xffff_ffffL
                    else -> return false
                }
            }
            val valueByteCount = try {
                Math.toIntExact(Math.multiplyExact(entries.toLong(), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val valueOffset = try {
                Math.addExact(valuesAbsoluteOffset, Math.multiplyExact(sparseLoaded, elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val valueBytes = readBinRange(valueOffset, valueByteCount) ?: return false
            if (valueBytes.size != valueByteCount) return false
            sparseBlockIndices = blockIndices
            sparseBlockValues = valueBytes
            sparseBlockSize = entries
            sparseBlockPosition = 0
            sparseLoaded += entries.toLong()
            return true
        }

        var first = 0L
        while (first < count) {
            val rows = minOf(128L, count - first).toInt()
            val baseByteCount = try {
                Math.toIntExact(Math.addExact(Math.multiplyExact(rows - 1L, stride), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val baseChunkOffset = try {
                Math.addExact(baseOffset, Math.multiplyExact(first, stride))
            } catch (_: ArithmeticException) {
                return false
            }
            val baseBytes = readBinRange(baseChunkOffset, baseByteCount) ?: return false
            if (baseBytes.size != baseByteCount) return false
            val baseData = ByteBuffer.wrap(baseBytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(rows) { row ->
                if (sparseBlockPosition >= sparseBlockSize && sparseLoaded < sparseCount) {
                    if (!loadSparseBlock()) return false
                }
                val accessorIndex = first + row.toLong()
                val hasReplacement = sparseBlockPosition < sparseBlockSize &&
                    sparseBlockIndices[sparseBlockPosition] == accessorIndex
                if (sparseBlockPosition < sparseBlockSize &&
                    sparseBlockIndices[sparseBlockPosition] < accessorIndex
                ) return false
                val baseRowOffset = Math.toIntExact(Math.multiplyExact(row.toLong(), stride))
                val replacementRowOffset = Math.toIntExact(
                    Math.multiplyExact(sparseBlockPosition.toLong(), elementSize)
                )
                val replacementData = if (hasReplacement) {
                    ByteBuffer.wrap(sparseBlockValues).order(ByteOrder.LITTLE_ENDIAN)
                } else {
                    null
                }
                componentOffsets.forEachIndexed { component, componentOffset ->
                    val componentByteOffset = Math.toIntExact(componentOffset)
                    val value = if (replacementData != null) {
                        replacementData.position(replacementRowOffset + componentByteOffset)
                        integerComponentValue(replacementData, componentType) ?: return false
                    } else {
                        baseData.position(baseRowOffset + componentByteOffset)
                        integerComponentValue(baseData, componentType) ?: return false
                    }
                    minimum[component] = minOf(minimum[component], value)
                    maximum[component] = maxOf(maximum[component], value)
                }
                if (hasReplacement) sparseBlockPosition++
            }
            first += rows.toLong()
        }
        if (sparseLoaded != sparseCount || sparseBlockPosition != sparseBlockSize) return false
        return (0 until componentCount).all { component ->
            (declaredMinimum == null ||
                finiteNumber(declaredMinimum[component]) == minimum[component].toDouble()) &&
                (declaredMaximum == null ||
                    finiteNumber(declaredMaximum[component]) == maximum[component].toDouble())
        }
    }

    private fun integerAccessorComponentOffsets(type: String, componentSize: Long): LongArray? = when (type) {
        "SCALAR", "VEC2", "VEC3", "VEC4" -> {
            val components = when (type) {
                "SCALAR" -> 1
                "VEC2" -> 2
                "VEC3" -> 3
                else -> 4
            }
            LongArray(components) { it.toLong() * componentSize }
        }
        "MAT2", "MAT3", "MAT4" -> {
            val dimension = when (type) {
                "MAT2" -> 2
                "MAT3" -> 3
                else -> 4
            }
            val columnBytes = dimension.toLong() * componentSize
            val columnStride = (columnBytes + 3L) / 4L * 4L
            LongArray(dimension * dimension) { index ->
                val column = index / dimension
                val row = index % dimension
                column.toLong() * columnStride + row.toLong() * componentSize
            }
        }
        else -> null
    }

    private fun integerComponentValue(data: ByteBuffer, componentType: Long): Long? = when (componentType) {
        5120L -> data.get().toLong()
        5121L -> data.get().toLong() and 0xffL
        5122L -> data.short.toLong()
        5123L -> data.short.toLong() and 0xffffL
        5125L -> data.int.toLong() and 0xffff_ffffL
        else -> null
    }

    /** Returns the shared morph-target count, or null for an invalid primitive set. */
    private fun meshMorphTargetCount(mesh: JsonObject): Int? {
        val primitives = mesh["primitives"] as? JsonArray ?: return null
        var targetCount: Int? = null
        primitives.forEach { primitiveElement ->
            val primitive = primitiveElement as? JsonObject ?: return null
            val targetsElement = primitive["targets"] ?: return@forEach
            val targets = targetsElement as? JsonArray ?: return null
            if (targets.isEmpty()) return null
            if (targetCount != null && targetCount != targets.size) return null
            targetCount = targets.size
        }
        return targetCount ?: 0
    }

    /** Enforces the minimum and grouping rules for each glTF primitive topology. */
    private fun primitiveTopologyFits(mode: Long, vertexCount: Long): Boolean = when (mode) {
        0L -> vertexCount >= 1L // POINTS
        1L -> vertexCount >= 2L && vertexCount % 2L == 0L // LINES
        2L, 3L -> vertexCount >= 2L // LINE_LOOP, LINE_STRIP
        4L -> vertexCount >= 3L && vertexCount % 3L == 0L // TRIANGLES
        5L, 6L -> vertexCount >= 3L // TRIANGLE_STRIP, TRIANGLE_FAN
        else -> false
    }

    /** A direct vertex-attribute bufferView may only carry the ARRAY_BUFFER target. */
    private fun accessorTargetFits(
        accessor: JsonObject,
        views: List<JsonObject>,
        expectedTarget: Long
    ): Boolean {
        if ("bufferView" !in accessor) return true
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size)
            ?: return false
        val view = views[viewIndex]
        if (expectedTarget == 34962L) {
            val accessorOffset = accessor.longOrNull("byteOffset") ?: 0L
            if (accessorOffset % 4L != 0L) return false
            val componentSize = when (accessor.longOrNull("componentType")) {
                5120L, 5121L -> 1L
                5122L, 5123L -> 2L
                5125L, 5126L -> 4L
                else -> return false
            }
            if (componentSize != 4L && "byteStride" !in view) return false
        }
        return "target" !in view || view.longOrNull("target") == expectedTarget
    }

    /** Validates effective BIN-backed primitive indices, respecting sparse replacements. */
    private fun indexAccessorValuesFit(
        accessor: JsonObject,
        views: List<JsonObject>,
        vertexCount: Long,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val componentType = accessor.longOrNull("componentType") ?: return false
        val componentSize = when (componentType) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val count = accessor.longOrNull("count") ?: return false
        val sparseElement = accessor["sparse"]
        if (sparseElement == null) {
            return indexAccessorBaseRangeFits(
                accessor, views, 0L, count, componentSize, vertexCount, readBinRange
            )
        }
        val sparse = sparseElement as? JsonObject ?: return false
        if (!indexAccessorSparseBaseValuesFit(
                accessor, sparse, views, count, componentSize, vertexCount, readBinRange
            )
        ) {
            return false
        }

        val sparseCount = sparse.longOrNull("count") ?: return false
        val values = sparse["values"] as? JsonObject ?: return false
        val valuesViewIndex = referencedViewIndex(values.longOrNull("bufferView"), views.size)
            ?: return false
        val valuesView = views[valuesViewIndex]
        if (valuesView.longOrNull("buffer") == 0L) {
            val viewOffset = valuesView.longOrNull("byteOffset") ?: 0L
            val valuesOffset = values.longOrNull("byteOffset") ?: 0L
            val offset = try {
                Math.addExact(viewOffset, valuesOffset)
            } catch (_: ArithmeticException) {
                return false
            }
            if (!unsignedIndexValuesFit(offset, sparseCount, componentSize, vertexCount, readBinRange)) {
                return false
            }
        }
        return true
    }

    /** Skips invalid dense values that a sparse index accessor replaces. */
    private fun indexAccessorSparseBaseValuesFit(
        accessor: JsonObject,
        sparse: JsonObject,
        views: List<JsonObject>,
        accessorCount: Long,
        componentSize: Long,
        vertexCount: Long,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val indices = sparse["indices"] as? JsonObject ?: return false
        val indicesViewIndex = referencedViewIndex(indices.longOrNull("bufferView"), views.size)
            ?: return false
        val indicesView = views[indicesViewIndex]
        // External sparse indices cannot identify which dense BIN entries survive.
        if (indicesView.longOrNull("buffer") != 0L || "bufferView" !in accessor) return true
        val baseViewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size)
            ?: return false
        val baseView = views[baseViewIndex]
        if (baseView.longOrNull("buffer") != 0L) return true

        val indexSize = when (indices.longOrNull("componentType")) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val sparseCount = sparse.longOrNull("count") ?: return false
        val indexOffset = try {
            Math.addExact(
                indicesView.longOrNull("byteOffset") ?: 0L,
                indices.longOrNull("byteOffset") ?: 0L
            )
        } catch (_: ArithmeticException) {
            return false
        }
        val entriesPerChunk = (64 * 1024L / indexSize).coerceAtLeast(1L)
        var processed = 0L
        var previous = -1L
        var baseCursor = 0L
        while (processed < sparseCount) {
            val entries = minOf(entriesPerChunk, sparseCount - processed)
            val byteCount = (entries * indexSize).toInt()
            val byteOffset = try {
                Math.addExact(indexOffset, Math.multiplyExact(processed, indexSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val bytes = readBinRange(byteOffset, byteCount) ?: return false
            if (bytes.size != byteCount) return false
            val encodedIndices = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) {
                val index = when (indexSize) {
                    1L -> encodedIndices.get().toLong() and 0xffL
                    2L -> encodedIndices.short.toLong() and 0xffffL
                    else -> encodedIndices.int.toLong() and 0xffff_ffffL
                }
                if (index <= previous || index >= accessorCount) return false
                if (!indexAccessorBaseRangeFits(
                        accessor, views, baseCursor, index, componentSize, vertexCount, readBinRange
                    )
                ) {
                    return false
                }
                previous = index
                baseCursor = index + 1L
            }
            processed += entries
        }
        return indexAccessorBaseRangeFits(
            accessor, views, baseCursor, accessorCount, componentSize, vertexCount, readBinRange
        )
    }

    private fun indexAccessorBaseRangeFits(
        accessor: JsonObject,
        views: List<JsonObject>,
        rangeStart: Long,
        rangeEnd: Long,
        componentSize: Long,
        vertexCount: Long,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        if (rangeStart >= rangeEnd || "bufferView" !in accessor) return true
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
        val view = views[viewIndex]
        if (view.longOrNull("buffer") != 0L) return true
        val offset = try {
            val viewOffset = view.longOrNull("byteOffset") ?: 0L
            val accessorOffset = accessor.longOrNull("byteOffset") ?: 0L
            Math.addExact(
                Math.addExact(viewOffset, accessorOffset),
                Math.multiplyExact(rangeStart, componentSize)
            )
        } catch (_: ArithmeticException) {
            return false
        }
        return unsignedIndexValuesFit(
            offset, rangeEnd - rangeStart, componentSize, vertexCount, readBinRange
        )
    }

    private fun unsignedIndexValuesFit(
        offset: Long,
        count: Long,
        componentSize: Long,
        vertexCount: Long,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val maximumValue = when (componentSize) {
            1L -> 0xffL
            2L -> 0xffffL
            4L -> 0xffff_ffffL
            else -> return false
        }
        val entriesPerChunk = (64 * 1024L / componentSize).coerceAtLeast(1L)
        var processed = 0L
        while (processed < count) {
            val entries = minOf(entriesPerChunk, count - processed)
            val byteCount = (entries * componentSize).toInt()
            val byteOffset = try {
                Math.addExact(offset, Math.multiplyExact(processed, componentSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val data = readBinRange(byteOffset, byteCount) ?: return false
            if (data.size != byteCount) return false
            val values = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) {
                val value = when (componentSize) {
                    1L -> values.get().toLong() and 0xffL
                    2L -> values.short.toLong() and 0xffffL
                    else -> values.int.toLong() and 0xffff_ffffL
                }
                if (value == maximumValue || value >= vertexCount) return false
            }
            processed += entries
        }
        return true
    }

    /** Checks effective FLOAT vertex and morph values, including BIN-backed sparse replacements. */
    private fun vertexFloatValuesFit(
        semantic: String,
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?,
        isMorphTarget: Boolean = false
    ): Boolean {
        if (accessor.longOrNull("componentType") != 5126L) return true
        val componentCount = when (accessor.stringOrNull("type")) {
            "SCALAR" -> 1
            "VEC2" -> 2
            "VEC3" -> 3
            "VEC4" -> 4
            else -> return true
        }
        val count = accessor.longOrNull("count") ?: return false
        val elementSize = componentCount * 4L
        if ("sparse" in accessor) {
            return vertexFloatSparseValuesFit(
                semantic, accessor, views, readBinRange, componentCount, elementSize, count, isMorphTarget
            )
        }
        return vertexFloatRangeFits(
            semantic, accessor, views, readBinRange, componentCount, elementSize,
            0L, count, emptySet(), isMorphTarget
        )
    }

    /** Validates effective base values while omitting elements replaced by sparse data. */
    private fun vertexFloatRangeFits(
        semantic: String,
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?,
        componentCount: Int,
        elementSize: Long,
        rangeStart: Long,
        rangeEnd: Long,
        skippedIndices: Set<Long>,
        isMorphTarget: Boolean
    ): Boolean {
        if (rangeStart >= rangeEnd) return true
        if ("bufferView" !in accessor) {
            if ("extensions" in accessor) return true
            if (isMorphTarget || semantic != "TANGENT") return true
            if (rangeEnd - rangeStart > skippedIndices.size.toLong()) return false
            var index = rangeStart
            while (index < rangeEnd) {
                if (index !in skippedIndices) return false
                index++
            }
            return true
        }
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
        val view = views[viewIndex]
        if (view.longOrNull("buffer") != 0L) return true
        val stride = view.longOrNull("byteStride") ?: elementSize
        val start = try {
            Math.addExact(
                Math.addExact(
                    view.longOrNull("byteOffset") ?: 0L,
                    accessor.longOrNull("byteOffset") ?: 0L
                ),
                Math.multiplyExact(rangeStart, stride)
            )
        } catch (_: ArithmeticException) {
            return false
        }
        val entriesPerChunk = (64 * 1024L / stride).coerceAtLeast(1L)
        var processed = rangeStart
        while (processed < rangeEnd) {
            val entries = minOf(entriesPerChunk, rangeEnd - processed)
            val byteCount = try {
                Math.toIntExact(Math.addExact(Math.multiplyExact(entries - 1L, stride), elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val byteOffset = try {
                Math.addExact(start, Math.multiplyExact(processed - rangeStart, stride))
            } catch (_: ArithmeticException) {
                return false
            }
            val data = readBinRange(byteOffset, byteCount) ?: return false
            if (data.size != byteCount) return false
            val values = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) { localIndex ->
                val globalIndex = processed + localIndex
                if (globalIndex !in skippedIndices) {
                    values.position((localIndex.toLong() * stride).toInt())
                    if (!vertexFloatElementFits(values, semantic, componentCount, isMorphTarget)) return false
                }
            }
            processed += entries
        }
        return true
    }

    /** Validates sparse replacements and the unreplaced base ranges for a FLOAT accessor. */
    private fun vertexFloatSparseValuesFit(
        semantic: String,
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?,
        componentCount: Int,
        elementSize: Long,
        accessorCount: Long,
        isMorphTarget: Boolean
    ): Boolean {
        val sparse = accessor["sparse"] as? JsonObject ?: return false
        val sparseCount = sparse.longOrNull("count") ?: return false
        val indices = sparse["indices"] as? JsonObject ?: return false
        val replacements = sparse["values"] as? JsonObject ?: return false
        val indexViewIndex = referencedViewIndex(indices.longOrNull("bufferView"), views.size) ?: return false
        val valuesViewIndex = referencedViewIndex(replacements.longOrNull("bufferView"), views.size)
            ?: return false
        val indexView = views[indexViewIndex]
        val valuesView = views[valuesViewIndex]
        if (indexView.longOrNull("buffer") != 0L || valuesView.longOrNull("buffer") != 0L) return true
        if ("bufferView" in accessor) {
            val baseViewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
            if (views[baseViewIndex].longOrNull("buffer") != 0L) return true
        } else if ("extensions" in accessor) {
            return true
        }

        val indexSize = when (indices.longOrNull("componentType")) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val indexOffset = try {
            Math.addExact(indexView.longOrNull("byteOffset") ?: 0L, indices.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            return false
        }
        val valuesOffset = try {
            Math.addExact(
                valuesView.longOrNull("byteOffset") ?: 0L,
                replacements.longOrNull("byteOffset") ?: 0L
            )
        } catch (_: ArithmeticException) {
            return false
        }
        val entriesPerChunk = (64 * 1024L / maxOf(indexSize, elementSize)).coerceAtLeast(1L)
        var processed = 0L
        var previousIndex = -1L
        var baseCursor = 0L
        while (processed < sparseCount) {
            val entries = minOf(entriesPerChunk, sparseCount - processed)
            val indexByteCount = (entries * indexSize).toInt()
            val valuesByteCount = (entries * elementSize).toInt()
            val indexByteOffset = try {
                Math.addExact(indexOffset, Math.multiplyExact(processed, indexSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val replacementByteOffset = try {
                Math.addExact(valuesOffset, Math.multiplyExact(processed, elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val indexBytes = readBinRange(indexByteOffset, indexByteCount) ?: return false
            val replacementBytes = readBinRange(replacementByteOffset, valuesByteCount) ?: return false
            if (indexBytes.size != indexByteCount || replacementBytes.size != valuesByteCount) return false

            val decodedIndices = LongArray(entries.toInt())
            val indexBuffer = ByteBuffer.wrap(indexBytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) { localIndex ->
                val index = when (indexSize) {
                    1L -> indexBuffer.get().toLong() and 0xffL
                    2L -> indexBuffer.short.toLong() and 0xffffL
                    else -> indexBuffer.int.toLong() and 0xffff_ffffL
                }
                if (index <= previousIndex || index >= accessorCount) return false
                previousIndex = index
                decodedIndices[localIndex] = index
            }
            val replacedIndices = decodedIndices.toHashSet()
            val baseEnd = decodedIndices.last() + 1L
            if (!vertexFloatRangeFits(
                    semantic, accessor, views, readBinRange, componentCount, elementSize,
                    baseCursor, baseEnd, replacedIndices, isMorphTarget
                )
            ) return false

            val replacementBuffer = ByteBuffer.wrap(replacementBytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) { localIndex ->
                replacementBuffer.position((localIndex * elementSize).toInt())
                if (!vertexFloatElementFits(
                        replacementBuffer, semantic, componentCount, isMorphTarget
                    )
                ) return false
            }
            baseCursor = baseEnd
            processed += entries
        }
        return vertexFloatRangeFits(
            semantic, accessor, views, readBinRange, componentCount, elementSize,
            baseCursor, accessorCount, emptySet(), isMorphTarget
        )
    }

    private fun vertexFloatElementFits(
        values: ByteBuffer,
        semantic: String,
        componentCount: Int,
        isMorphTarget: Boolean
    ): Boolean {
        repeat(componentCount) { component ->
            val value = values.float
            if (!value.isFinite()) return false
            if (!isMorphTarget && semantic == "COLOR_0" && value !in 0.0f..1.0f) return false
            if (!isMorphTarget && semantic.startsWith("WEIGHTS_") && value < 0.0f) return false
            if (!isMorphTarget && semantic == "TANGENT" && component == 3 && abs(value) != 1.0f) return false
        }
        return true
    }

    private fun morphTargetAttributeFits(
        semantic: String,
        accessor: JsonObject,
        meshQuantizationRequired: Boolean
    ): Boolean {
        val type = accessor.stringOrNull("type") ?: return false
        val componentType = accessor.longOrNull("componentType") ?: return false
        val normalized = normalizedFlag(accessor) ?: return false
        if (semantic == "POSITION" || semantic == "NORMAL" || semantic == "TANGENT") {
            if (type != "VEC3") return false
            if (componentType == 5126L) return !normalized
            if (!meshQuantizationRequired) return false
            return when (semantic) {
                "POSITION" -> componentType in setOf(5120L, 5122L)
                else -> componentType in setOf(5120L, 5122L) && normalized
            }
        }
        return meshQuantizationRequired &&
            semanticIndex(semantic, "TEXCOORD_") != null &&
            type == "VEC2" && componentType in setOf(5120L, 5122L) && !normalized
    }

    private fun extensionIsRequired(root: JsonObject, extension: String): Boolean =
        (root["extensionsRequired"] as? JsonArray)?.any { element ->
            try {
                val primitive = element.jsonPrimitive
                primitive.isString && primitive.content == extension
            } catch (_: Exception) {
                false
            }
        } == true

    /** Validates optional accessor bound arrays against component dimensions and storage type. */
    private fun accessorBoundsFieldsFit(
        accessor: JsonObject,
        type: String,
        componentType: Long,
        requireZeroBounds: Boolean = false
    ): Boolean {
        val componentCount = when (type) {
            "SCALAR" -> 1
            "VEC2" -> 2
            "VEC3" -> 3
            "VEC4" -> 4
            "MAT2" -> 4
            "MAT3" -> 9
            "MAT4" -> 16
            else -> return false
        }
        val minimum = if ("min" in accessor) accessor["min"] as? JsonArray ?: return false else null
        val maximum = if ("max" in accessor) accessor["max"] as? JsonArray ?: return false else null
        val integerRange = when (componentType) {
            5120L -> BigDecimal("-128") to BigDecimal("127")
            5121L -> BigDecimal.ZERO to BigDecimal("255")
            5122L -> BigDecimal("-32768") to BigDecimal("32767")
            5123L -> BigDecimal.ZERO to BigDecimal("65535")
            5125L -> BigDecimal.ZERO to BigDecimal("4294967295")
            5126L -> null
            else -> return false
        }

        fun parseValues(array: JsonArray?): List<BigDecimal>? {
            if (array == null) return null
            if (array.size != componentCount) return null
            return array.map { element ->
                val primitive = element as? JsonPrimitive ?: return null
                if (primitive.isString) return null
                try {
                    BigDecimal(primitive.content)
                } catch (_: NumberFormatException) {
                    return null
                }
            }
        }

        val minValues = parseValues(minimum) ?: if (minimum != null) return false else null
        val maxValues = parseValues(maximum) ?: if (maximum != null) return false else null
        for (value in minValues.orEmpty() + maxValues.orEmpty()) {
            if (requireZeroBounds && value.compareTo(BigDecimal.ZERO) != 0) return false
            if (integerRange != null) {
                if (value.stripTrailingZeros().scale() > 0 ||
                    value < integerRange.first || value > integerRange.second
                ) return false
            } else if (!value.toFloat().isFinite()) {
                return false
            }
        }
        if (minValues != null && maxValues != null &&
            minValues.indices.any { minValues[it] > maxValues[it] }
        ) return false
        return true
    }

    /** Required accessor bounds must be finite, component-wise ordered numeric arrays. */
    private fun accessorBoundsFit(
        accessor: JsonObject,
        componentCount: Int,
        minimumMustBeNonNegative: Boolean = false
    ): Boolean {
        val minimum = accessor["min"] as? JsonArray ?: return false
        val maximum = accessor["max"] as? JsonArray ?: return false
        if (minimum.size != componentCount || maximum.size != componentCount) return false
        return (0 until componentCount).all { component ->
            val minValue = (minimum[component] as? kotlinx.serialization.json.JsonPrimitive)
                ?.takeUnless { it.isString }
                ?.content
                ?.toDoubleOrNull()
                ?.takeIf { it.isFinite() }
                ?: return@all false
            val maxValue = (maximum[component] as? kotlinx.serialization.json.JsonPrimitive)
                ?.takeUnless { it.isString }
                ?.content
                ?.toDoubleOrNull()
                ?.takeIf { it.isFinite() }
                ?: return@all false
            minValue <= maxValue && (!minimumMustBeNonNegative || minValue >= 0.0)
        }
    }

    private fun animationInputAccessorFits(
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        if (accessor.stringOrNull("type") != "SCALAR" ||
            accessor.longOrNull("componentType") != 5126L ||
            normalizedFlag(accessor) != false ||
            !accessorBoundsFit(accessor, componentCount = 1, minimumMustBeNonNegative = true)
        ) {
            return false
        }
        return animationAccessorViewFits(accessor, views) &&
            animationInputValuesFit(accessor, views, readBinRange)
    }

    /** Checks dense BIN-backed timestamps without loading an unbounded accessor at once. */
    private fun animationInputValuesFit(
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        // External buffers, sparse accessors, and extension-provided sources are structurally
        // checked elsewhere, but are not decoded here. Dense GLB BIN data can be verified exactly.
        if ("sparse" in accessor || "extensions" in accessor) return true
        if ("bufferView" !in accessor) return accessor.longOrNull("count") == 1L
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size)
            ?: return false
        val view = views[viewIndex]
        if (view.longOrNull("buffer") != 0L) return true
        val count = accessor.longOrNull("count") ?: return false
        val viewOffset = view.longOrNull("byteOffset") ?: 0L
        val accessorOffset = accessor.longOrNull("byteOffset") ?: 0L
        val start = try {
            Math.addExact(viewOffset, accessorOffset)
        } catch (_: ArithmeticException) {
            return false
        }
        var previous = Float.NEGATIVE_INFINITY
        var actualMinimum = Float.POSITIVE_INFINITY
        var actualMaximum = Float.NEGATIVE_INFINITY
        var processed = 0L
        val entriesPerChunk = 16 * 1024L
        while (processed < count) {
            val entries = minOf(entriesPerChunk, count - processed)
            val byteCount = (entries * 4L).toInt()
            val offset = try {
                Math.addExact(start, Math.multiplyExact(processed, 4L))
            } catch (_: ArithmeticException) {
                return false
            }
            val bytes = readBinRange(offset, byteCount) ?: return false
            if (bytes.size != byteCount) return false
            val values = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) {
                val value = values.float
                if (!value.isFinite() || value < 0f || value <= previous) return false
                previous = value
                actualMinimum = minOf(actualMinimum, value)
                actualMaximum = maxOf(actualMaximum, value)
            }
            processed += entries
        }
        val minPrimitive = (accessor["min"] as? JsonArray)?.singleOrNull()
            as? kotlinx.serialization.json.JsonPrimitive ?: return false
        val maxPrimitive = (accessor["max"] as? JsonArray)?.singleOrNull()
            as? kotlinx.serialization.json.JsonPrimitive ?: return false
        val declaredMinimum = minPrimitive.content.toFloatOrNull()?.takeIf { it.isFinite() }
            ?: return false
        val declaredMaximum = maxPrimitive.content.toFloatOrNull()?.takeIf { it.isFinite() }
            ?: return false
        return declaredMinimum == actualMinimum && declaredMaximum == actualMaximum
    }

    /** glTF animation sampler input/output views are tightly packed with no GPU target hint. */
    private fun animationAccessorViewFits(accessor: JsonObject, views: List<JsonObject>): Boolean {
        if ("bufferView" !in accessor) return true
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size)
            ?: return false
        val view = views[viewIndex]
        return "byteStride" !in view && "target" !in view
    }

    /** Returns null for a present normalized value that is not a JSON boolean. */
    private fun normalizedFlag(accessor: JsonObject): Boolean? {
        if ("normalized" !in accessor) return false
        return try {
            val value = accessor["normalized"]?.jsonPrimitive ?: return null
            if (value.isString) null else value.boolean
        } catch (_: Exception) {
            null
        }
    }

    /** Enforces unique non-zero-weight joint influences for BIN-backed dense skin attributes. */
    private fun skinningJointIndicesUnique(
        attributes: JsonObject,
        accessors: JsonArray,
        views: List<JsonObject>,
        vertexCount: Long,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        data class AttributePair(val joints: JsonObject, val weights: JsonObject)

        val pairs = mutableListOf<AttributePair>()
        val setIndices = attributes.keys.mapNotNull { semanticIndex(it, "JOINTS_") }.sorted()
        if (setIndices.isEmpty()) return true
        for (setIndex in setIndices) {
            val jointsIndex = accessorReferenceIndex(
                attributes["JOINTS_$setIndex"] ?: return false, accessors.size
            ) ?: return false
            val weightsIndex = accessorReferenceIndex(
                attributes["WEIGHTS_$setIndex"] ?: return false, accessors.size
            ) ?: return false
            val joints = accessors[jointsIndex] as? JsonObject ?: return false
            val weights = accessors[weightsIndex] as? JsonObject ?: return false
            if (!denseBinOrImplicitSource(joints, views) || !denseBinOrImplicitSource(weights, views)) {
                return true
            }
            pairs += AttributePair(joints, weights)
        }
        val exactQuantizedWeightSum = pairs.all { pair ->
            pair.weights.longOrNull("componentType") in setOf(5121L, 5123L) &&
                normalizedFlag(pair.weights) == true
        }

        val rowsPerChunk = 128L
        var firstVertex = 0L
        while (firstVertex < vertexCount) {
            val rows = minOf(rowsPerChunk, vertexCount - firstVertex).toInt()
            val usedJoints = Array(rows) { mutableSetOf<Long>() }
            val weightSums = if (exactQuantizedWeightSum) LongArray(rows) else null
            for (pair in pairs) {
                val jointRows = readDenseVec4Chunk(pair.joints, views, firstVertex, rows, readBinRange)
                    ?: return false
                val weightRows = readDenseVec4Chunk(pair.weights, views, firstVertex, rows, readBinRange)
                    ?: return false
                val weightComponentType = pair.weights.longOrNull("componentType") ?: return false
                repeat(rows) { row ->
                    repeat(4) { component ->
                        val weight = weightRows[row][component]
                        if (weight != 0.0 && !usedJoints[row].add(jointRows[row][component].toLong())) {
                            return false
                        }
                        if (weightSums != null) {
                            val rawWeight = weight.toLong()
                            weightSums[row] += if (weightComponentType == 5121L) rawWeight * 257L else rawWeight
                        }
                    }
                }
            }
            if (weightSums?.any { it != 65535L } == true) return false
            firstVertex += rows.toLong()
        }
        return true
    }

    private fun denseBinOrImplicitSource(accessor: JsonObject, views: List<JsonObject>): Boolean {
        if ("sparse" in accessor) return false
        if ("bufferView" !in accessor) return "extensions" !in accessor
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
        return views[viewIndex].longOrNull("buffer") == 0L
    }

    /** Reads a bounded chunk of one dense VEC4 joint or weight accessor. */
    private fun readDenseVec4Chunk(
        accessor: JsonObject,
        views: List<JsonObject>,
        firstElement: Long,
        elementCount: Int,
        readBinRange: (Long, Int) -> ByteArray?
    ): Array<DoubleArray>? {
        val componentType = accessor.longOrNull("componentType") ?: return null
        val componentSize = when (componentType) {
            5121L -> 1L
            5123L -> 2L
            5126L -> 4L
            else -> return null
        }
        if ("bufferView" !in accessor) {
            if ("extensions" in accessor) return null
            return Array(elementCount) { DoubleArray(4) }
        }
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return null
        val view = views[viewIndex]
        if (view.longOrNull("buffer") != 0L) return null
        val elementSize = componentSize * 4L
        val stride = view.longOrNull("byteStride") ?: elementSize
        val byteCount = try {
            Math.toIntExact(Math.addExact(Math.multiplyExact(elementCount - 1L, stride), elementSize))
        } catch (_: ArithmeticException) {
            return null
        }
        val byteOffset = try {
            Math.addExact(
                Math.addExact(
                    view.longOrNull("byteOffset") ?: 0L,
                    accessor.longOrNull("byteOffset") ?: 0L
                ),
                Math.multiplyExact(firstElement, stride)
            )
        } catch (_: ArithmeticException) {
            return null
        }
        val data = readBinRange(byteOffset, byteCount) ?: return null
        if (data.size != byteCount) return null
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        return Array(elementCount) { row ->
            buffer.position((row.toLong() * stride).toInt())
            DoubleArray(4) {
                when (componentType) {
                    5121L -> (buffer.get().toInt() and 0xff).toDouble()
                    5123L -> (buffer.short.toInt() and 0xffff).toDouble()
                    else -> buffer.float.toDouble()
                }
            }
        }
    }

    private fun attributeAccessorFits(
        semantic: String,
        accessor: JsonObject,
        meshQuantizationRequired: Boolean
    ): Boolean {
        val type = accessor.stringOrNull("type") ?: return false
        val componentType = accessor.longOrNull("componentType") ?: return false
        val normalized = normalizedFlag(accessor) ?: return false
        val isFloat = componentType == 5126L
        val isUnsignedByte = componentType == 5121L
        val isUnsignedShort = componentType == 5123L
        val isSignedByte = componentType == 5120L
        val isSignedShort = componentType == 5122L

        return when {
            semantic == "POSITION" -> type == "VEC3" &&
                ((!normalized && isFloat) || (meshQuantizationRequired &&
                    (isSignedByte || isUnsignedByte || isSignedShort || isUnsignedShort)))
            semantic == "NORMAL" -> type == "VEC3" &&
                ((!normalized && isFloat) || (meshQuantizationRequired && normalized &&
                    (isSignedByte || isSignedShort)))
            semantic == "TANGENT" -> type == "VEC4" &&
                ((!normalized && isFloat) || (meshQuantizationRequired && normalized &&
                    (isSignedByte || isSignedShort)))
            semantic.startsWith("TEXCOORD_") -> semanticIndex(semantic, "TEXCOORD_") != null &&
                type == "VEC2" &&
                ((!normalized && isFloat) || (normalized && (isUnsignedByte || isUnsignedShort)) ||
                    (meshQuantizationRequired &&
                        (isSignedByte || isUnsignedByte || isSignedShort || isUnsignedShort)))
            semantic.startsWith("COLOR_") -> semanticIndex(semantic, "COLOR_") != null &&
                type in setOf("VEC3", "VEC4") &&
                ((!normalized && isFloat) || (normalized && (isUnsignedByte || isUnsignedShort)))
            semantic.startsWith("JOINTS_") -> semanticIndex(semantic, "JOINTS_") != null &&
                type == "VEC4" && !normalized && (isUnsignedByte || isUnsignedShort)
            semantic.startsWith("WEIGHTS_") -> semanticIndex(semantic, "WEIGHTS_") != null &&
                type == "VEC4" &&
                ((!normalized && isFloat) || (normalized && (isUnsignedByte || isUnsignedShort)))
            else -> true
        }
    }

    private fun indexedAttributesHaveNoGaps(semantics: Set<String>): Boolean {
        val prefixes = listOf("TEXCOORD_", "COLOR_", "JOINTS_", "WEIGHTS_")
        val indicesByPrefix = mutableMapOf<String, MutableSet<Int>>()
        semantics.forEach { semantic ->
            val prefix = prefixes.firstOrNull { semantic.startsWith(it) } ?: return@forEach
            val index = semanticIndex(semantic, prefix) ?: return false
            indicesByPrefix.getOrPut(prefix) { mutableSetOf() }.add(index)
        }
        if (indicesByPrefix["JOINTS_"].orEmpty() != indicesByPrefix["WEIGHTS_"].orEmpty()) {
            return false
        }
        return indicesByPrefix.values.all { indices ->
            indices.sorted().withIndex().all { (expected, actual) -> expected == actual }
        }
    }

    private fun semanticIndex(semantic: String, prefix: String): Int? {
        if (!semantic.startsWith(prefix)) return null
        val suffix = semantic.removePrefix(prefix)
        if (suffix.isEmpty() || suffix.length > 9 || suffix.any { it !in '0'..'9' }) return null
        if (suffix.length > 1 && suffix.startsWith('0')) return null
        return suffix.toIntOrNull()
    }

    /** Checks skin-to-mesh requirements and available JOINTS values for one skinned node. */
    private fun skinnedNodeAttributesFit(
        node: JsonObject,
        meshes: JsonArray,
        skins: JsonArray,
        accessors: JsonArray,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val meshIndex = referenceIndex(node["mesh"] ?: return false, meshes.size) ?: return false
        val skinIndex = referenceIndex(node["skin"] ?: return false, skins.size) ?: return false
        val mesh = meshes[meshIndex] as? JsonObject ?: return false
        val skin = skins[skinIndex] as? JsonObject ?: return false
        val joints = skin["joints"] as? JsonArray ?: return false
        if (joints.isEmpty()) return false
        val primitives = mesh["primitives"] as? JsonArray ?: return false
        if (primitives.isEmpty()) return false

        for (primitiveElement in primitives) {
            val primitive = primitiveElement as? JsonObject ?: return false
            val attributes = primitive["attributes"] as? JsonObject ?: return false
            val jointSetIndices = attributes.keys.mapNotNull { semanticIndex(it, "JOINTS_") }.sorted()
            if (jointSetIndices.isEmpty()) return false
            for (setIndex in jointSetIndices) {
                val accessorIndex = accessorReferenceIndex(
                    attributes["JOINTS_$setIndex"] ?: return false, accessors.size
                ) ?: return false
                val accessor = accessors[accessorIndex] as? JsonObject ?: return false
                // External and sparse payload values are structurally checked elsewhere, but are
                // not decoded by this skin joint-count check.
                if (!denseBinOrImplicitSource(accessor, views)) continue
                val vertexCount = accessor.longOrNull("count") ?: return false
                var firstVertex = 0L
                while (firstVertex < vertexCount) {
                    val rows = minOf(128L, vertexCount - firstVertex).toInt()
                    val values = readDenseVec4Chunk(accessor, views, firstVertex, rows, readBinRange)
                        ?: return false
                    if (values.any { row -> row.any { it >= joints.size.toDouble() } }) return false
                    firstVertex += rows.toLong()
                }
            }
        }
        return true
    }

    /** Checks scene, node, mesh, camera, skin, and inverse-bind-matrix references. */
    private fun sceneGraphReferencesFit(
        root: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val nodes = optionalArray(root, "nodes") ?: return false
        val meshes = optionalArray(root, "meshes") ?: return false
        val skins = optionalArray(root, "skins") ?: return false
        val cameras = optionalArray(root, "cameras") ?: return false
        val scenes = optionalArray(root, "scenes") ?: return false
        val accessors = optionalArray(root, "accessors") ?: return false

        if ("scene" in root &&
            referenceIndex(root["scene"] ?: return false, scenes.size) == null
        ) {
            return false
        }
        scenes.forEach { sceneElement ->
            val scene = sceneElement as? JsonObject ?: return false
            val sceneNodes = scene["nodes"] ?: return@forEach
            val references = sceneNodes as? JsonArray ?: return false
            if (references.isEmpty()) return false
            val rootIndices = references.map { referenceIndex(it, nodes.size) ?: return false }
            if (rootIndices.toSet().size != rootIndices.size) return false
        }

        val childrenByNode = Array(nodes.size) { mutableListOf<Int>() }
        val parentCounts = IntArray(nodes.size)
        val parentByNode = IntArray(nodes.size) { -1 }
        nodes.forEachIndexed { nodeIndex, nodeElement ->
            val node = nodeElement as? JsonObject ?: return false
            if (!nodeTransformFits(node) || !nodeBehaviorExtensionsFit(node)) return false
            for ((key, count) in listOf(
                "mesh" to meshes.size,
                "skin" to skins.size,
                "camera" to cameras.size
            )) {
                val reference = node[key] ?: continue
                if (referenceIndex(reference, count) == null) return false
            }
            if ("weights" in node) {
                val meshIndex = referenceIndex(node["mesh"] ?: return false, meshes.size) ?: return false
                val mesh = meshes[meshIndex] as? JsonObject ?: return false
                val targetCount = meshMorphTargetCount(mesh) ?: return false
                val weights = node["weights"] as? JsonArray ?: return false
                if (targetCount == 0 || weights.size != targetCount || weights.any { finiteNumber(it) == null }) {
                    return false
                }
            }
            if ("skin" in node &&
                !skinnedNodeAttributesFit(node, meshes, skins, accessors, views, readBinRange)
            ) {
                return false
            }
            val childrenElement = node["children"] ?: return@forEachIndexed
            val children = childrenElement as? JsonArray ?: return false
            if (children.isEmpty()) return false
            children.forEach { childReference ->
                val childIndex = referenceIndex(childReference, nodes.size) ?: return false
                parentCounts[childIndex]++
                if (parentCounts[childIndex] > 1) return false
                parentByNode[childIndex] = nodeIndex
                childrenByNode[nodeIndex] += childIndex
            }
        }

        scenes.forEach { sceneElement ->
            val sceneNodes = (sceneElement as? JsonObject)?.get("nodes") as? JsonArray ?: return@forEach
            if (sceneNodes.any { root ->
                    val index = referenceIndex(root, nodes.size) ?: return false
                    parentCounts[index] != 0
                }
            ) {
                return false
            }
        }
        if (!nodeHierarchyIsAcyclic(childrenByNode, parentCounts)) return false

        fun isAncestorOrSelf(ancestor: Int, node: Int): Boolean {
            var current = node
            while (current >= 0) {
                if (current == ancestor) return true
                current = parentByNode[current]
            }
            return false
        }

        val sceneMembers = Array(scenes.size) { mutableSetOf<Int>() }
        scenes.forEachIndexed { sceneIndex, sceneElement ->
            val scene = sceneElement as? JsonObject ?: return false
            val roots = scene["nodes"] as? JsonArray ?: return@forEachIndexed
            val pending = java.util.ArrayDeque<Int>()
            roots.forEach { root -> pending.add(referenceIndex(root, nodes.size) ?: return false) }
            while (pending.isNotEmpty()) {
                val nodeIndex = pending.removeLast()
                if (!sceneMembers[sceneIndex].add(nodeIndex)) continue
                childrenByNode[nodeIndex].forEach { child -> pending.add(child) }
            }
        }

        val skinJointAncestors = IntArray(skins.size)
        skins.forEachIndexed { skinIndex, skinElement ->
            val skin = skinElement as? JsonObject ?: return false
            val joints = skin["joints"] as? JsonArray ?: return false
            if (joints.isEmpty()) return false
            val jointIndices = joints.map { referenceIndex(it, nodes.size) ?: return false }
            if (jointIndices.toSet().size != jointIndices.size) return false
            val commonAncestor = generateSequence(jointIndices.first()) { current ->
                parentByNode[current].takeIf { it >= 0 }
            }.firstOrNull { candidate -> jointIndices.all { isAncestorOrSelf(candidate, it) } }
                ?: return false
            skinJointAncestors[skinIndex] = commonAncestor
            val skeletonIndex = if ("skeleton" in skin) {
                referenceIndex(skin["skeleton"] ?: return false, nodes.size) ?: return false
            } else {
                null
            }
            if (skeletonIndex != null && jointIndices.any { !isAncestorOrSelf(skeletonIndex, it) }) {
                return false
            }
            val inverseBindMatrices = skin["inverseBindMatrices"] ?: return@forEachIndexed
            val accessorIndex = referenceIndex(inverseBindMatrices, accessors.size) ?: return false
            val accessor = accessors[accessorIndex] as? JsonObject ?: return false
            if (accessor.stringOrNull("type") != "MAT4" ||
                accessor.longOrNull("componentType") != 5126L ||
                (accessor.longOrNull("count") ?: return false) < joints.size.toLong()
            ) {
                return false
            }
            if ("bufferView" in accessor) {
                val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size)
                    ?: return false
                val view = views[viewIndex]
                if ("byteStride" in view || "target" in view) return false
            }
            if (!inverseBindMatricesFit(accessor, views, readBinRange)) return false
        }

        nodes.forEachIndexed { nodeIndex, nodeElement ->
            val node = nodeElement as? JsonObject ?: return false
            val skinIndex = node["skin"]?.let { referenceIndex(it, skins.size) } ?: return@forEachIndexed
            val jointAncestor = skinJointAncestors[skinIndex]
            if (sceneMembers.any { members ->
                    nodeIndex in members && jointAncestor !in members
                }
            ) {
                return false
            }
        }
        return true
    }

    /** Validates core camera projection fields and their cross-field constraints. */
    private fun cameraDefinitionsFit(root: JsonObject): Boolean {
        val cameras = optionalArray(root, "cameras") ?: return false
        for (cameraElement in cameras) {
            val camera = cameraElement as? JsonObject ?: return false
            val type = camera.stringOrNull("type") ?: return false
            val perspective = camera["perspective"]?.let { it as? JsonObject ?: return false }
            val orthographic = camera["orthographic"]?.let { it as? JsonObject ?: return false }
            if (type == "perspective" && perspective == null) return false
            if (type == "orthographic" && orthographic == null) return false

            if (perspective != null) {
                val yfov = finiteNumber(perspective["yfov"]) ?: return false
                val znear = finiteNumber(perspective["znear"]) ?: return false
                if (yfov <= 0.0 || znear <= 0.0) return false
                if ("aspectRatio" in perspective &&
                    (finiteNumber(perspective["aspectRatio"]) ?: return false) <= 0.0
                ) return false
                if ("zfar" in perspective) {
                    val zfar = finiteNumber(perspective["zfar"]) ?: return false
                    if (zfar <= 0.0 || zfar <= znear) return false
                }
            }
            if (orthographic != null) {
                val xmag = finiteNumber(orthographic["xmag"]) ?: return false
                val ymag = finiteNumber(orthographic["ymag"]) ?: return false
                val zfar = finiteNumber(orthographic["zfar"]) ?: return false
                val znear = finiteNumber(orthographic["znear"]) ?: return false
                if (xmag == 0.0 || ymag == 0.0 || znear < 0.0 || zfar <= 0.0 || zfar <= znear) {
                    return false
                }
            }
        }
        return true
    }

    /** Validates KHR_lights_punctual definitions and node-to-light references. */
    private fun punctualLightsFit(root: JsonObject): Boolean {
        val rootExtensions = root["extensions"]?.let { it as? JsonObject ?: return false }
        val punctualExtension = rootExtensions?.get("KHR_lights_punctual")?.let {
            it as? JsonObject ?: return false
        }
        val lights = if (punctualExtension != null) {
            val array = punctualExtension["lights"] as? JsonArray ?: return false
            if (array.isEmpty()) return false
            array.forEach { lightElement ->
                val light = lightElement as? JsonObject ?: return false
                val type = light.stringOrNull("type") ?: return false
                if ("color" in light &&
                    !numberArrayInRange(light["color"], expectedSize = 3, minimum = 0.0, maximum = 1.0)
                ) {
                    return false
                }
                if ("intensity" in light) {
                    val intensity = finiteNumber(light["intensity"]) ?: return false
                    if (intensity < 0.0) return false
                }
                if ("range" in light) {
                    val range = finiteNumber(light["range"]) ?: return false
                    if (range <= 0.0 || type !in setOf("point", "spot")) return false
                }
                val spot = light["spot"]?.let { it as? JsonObject ?: return false }
                if (type == "spot" && spot == null) return false
                if (spot != null) {
                    val inner = spot["innerConeAngle"]?.let { finiteNumber(it) ?: return false } ?: 0.0
                    val outer = spot["outerConeAngle"]?.let { finiteNumber(it) ?: return false }
                        ?: (Math.PI / 4.0)
                    if (inner < 0.0 || inner >= Math.PI / 2.0 ||
                        outer <= 0.0 || outer > Math.PI / 2.0 || inner >= outer
                    ) {
                        return false
                    }
                }
            }
            array
        } else {
            null
        }

        val nodes = optionalArray(root, "nodes") ?: return false
        for (nodeElement in nodes) {
            val node = nodeElement as? JsonObject ?: return false
            val extensions = node["extensions"]?.let { it as? JsonObject ?: return false }
                ?: continue
            val lightExtension = extensions["KHR_lights_punctual"]?.let {
                it as? JsonObject ?: return false
            } ?: continue
            val availableLights = lights ?: return false
            val light = lightExtension["light"] ?: return false
            if (referenceIndex(light, availableLights.size) == null) return false
        }
        return true
    }

    /** Validates the effective BIN-backed inverse-bind matrices, including sparse overrides. */
    private fun inverseBindMatricesFit(
        accessor: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val count = accessor.longOrNull("count") ?: return false
        val baseView = if ("bufferView" in accessor) {
            val index = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
            views[index]
        } else {
            null
        }
        if (baseView != null && baseView.longOrNull("buffer") != 0L) return true
        val baseOffset = if (baseView != null) {
            try {
                Math.addExact(baseView.longOrNull("byteOffset") ?: 0L, accessor.longOrNull("byteOffset") ?: 0L)
            } catch (_: ArithmeticException) {
                return false
            }
        } else {
            0L
        }

        val sparse = accessor["sparse"]?.let { it as? JsonObject ?: return false }
        val sparseCount = sparse?.longOrNull("count") ?: 0L
        val sparseIndices = sparse?.get("indices") as? JsonObject
        val sparseValues = sparse?.get("values") as? JsonObject
        val sparseIndexView = sparseIndices?.let {
            val index = referencedViewIndex(it.longOrNull("bufferView"), views.size) ?: return false
            views[index]
        }
        val sparseValueView = sparseValues?.let {
            val index = referencedViewIndex(it.longOrNull("bufferView"), views.size) ?: return false
            views[index]
        }
        if ((sparseIndexView != null && sparseIndexView.longOrNull("buffer") != 0L) ||
            (sparseValueView != null && sparseValueView.longOrNull("buffer") != 0L)
        ) return true

        fun offset(view: JsonObject, element: JsonObject): Long? = try {
            Math.addExact(view.longOrNull("byteOffset") ?: 0L, element.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            null
        }

        val indicesOffset = if (sparseIndices != null && sparseIndexView != null) {
            offset(sparseIndexView, sparseIndices) ?: return false
        } else 0L
        val valuesOffset = if (sparseValues != null && sparseValueView != null) {
            offset(sparseValueView, sparseValues) ?: return false
        } else 0L
        val indexSize = when (sparseIndices?.longOrNull("componentType")) {
            5121L -> 1
            5123L -> 2
            null -> 0
            else -> return false
        }
        var sparsePosition = 0L
        var nextSparseIndex = if (sparseCount > 0L) {
            val encoded = readBinRange(indicesOffset, indexSize) ?: return false
            val buffer = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN)
            when (indexSize) {
                1 -> buffer.get().toLong() and 0xffL
                2 -> buffer.short.toLong() and 0xffffL
                else -> return false
            }
        } else null

        fun matrixIsValid(offset: Long): Boolean {
            val bytes = readBinRange(offset, 64) ?: return false
            if (bytes.size != 64) return false
            val matrix = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val components = FloatArray(16) { matrix.float }
            return components.all { it.isFinite() } &&
                components[3] == 0f && components[7] == 0f &&
                components[11] == 0f && components[15] == 1f
        }

        for (matrixIndex in 0 until count) {
            val useSparse = nextSparseIndex == matrixIndex
            if (useSparse) {
                val matrixOffset = try {
                    Math.addExact(valuesOffset, Math.multiplyExact(sparsePosition, 64L))
                } catch (_: ArithmeticException) {
                    return false
                }
                if (!matrixIsValid(matrixOffset)) return false
                sparsePosition++
                if (sparsePosition < sparseCount) {
                    val indexOffset = try {
                        Math.addExact(indicesOffset, Math.multiplyExact(sparsePosition, indexSize.toLong()))
                    } catch (_: ArithmeticException) {
                        return false
                    }
                    val encoded = readBinRange(indexOffset, indexSize) ?: return false
                    val buffer = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN)
                    nextSparseIndex = when (indexSize) {
                        1 -> buffer.get().toLong() and 0xffL
                        2 -> buffer.short.toLong() and 0xffffL
                        else -> return false
                    }
                } else {
                    nextSparseIndex = null
                }
            } else if (baseView != null) {
                val matrixOffset = try {
                    Math.addExact(baseOffset, Math.multiplyExact(matrixIndex, 64L))
                } catch (_: ArithmeticException) {
                    return false
                }
                if (!matrixIsValid(matrixOffset)) return false
            }
            if (nextSparseIndex != null && nextSparseIndex!! < matrixIndex + 1L) return false
        }
        return sparsePosition == sparseCount
    }

    /** Validates the boolean payload fields on Khronos node behavior extensions. */
    private fun nodeBehaviorExtensionsFit(node: JsonObject): Boolean {
        val extensions = node["extensions"]?.let { it as? JsonObject ?: return false } ?: return true
        for ((extensionName, propertyName) in listOf(
            "KHR_node_visibility" to "visible",
            "KHR_node_hoverability" to "hoverable",
            "KHR_node_selectability" to "selectable"
        )) {
            if (extensionName !in extensions) continue
            val extension = extensions[extensionName] as? JsonObject ?: return false
            if (propertyName in extension) {
                val value = extension[propertyName] as? JsonPrimitive ?: return false
                if (value.isString || value.booleanOrNull == null) return false
            }
        }
        return true
    }

    /** Enforces mutually exclusive node transforms and finite, correctly shaped TRS values. */
    private fun nodeTransformFits(node: JsonObject): Boolean {
        val trsKeys = listOf("translation", "rotation", "scale")
        if ("matrix" in node) {
            if (trsKeys.any { it in node }) return false
            val matrix = finiteComponents(node["matrix"], 16) ?: return false
            val tolerance = 1e-5
            if (abs(matrix[3]) > tolerance || abs(matrix[7]) > tolerance ||
                abs(matrix[11]) > tolerance || abs(matrix[15] - 1.0) > tolerance
            ) {
                return false
            }
            val x = doubleArrayOf(matrix[0], matrix[1], matrix[2])
            val y = doubleArrayOf(matrix[4], matrix[5], matrix[6])
            val z = doubleArrayOf(matrix[8], matrix[9], matrix[10])
            val xLength = sqrt(x.sumOf { it * it })
            val yLength = sqrt(y.sumOf { it * it })
            val zLength = sqrt(z.sumOf { it * it })
            if (xLength == 0.0 || yLength == 0.0 || zLength == 0.0) return false
            val a = x.map { it / xLength }
            val b = y.map { it / yLength }
            val c = z.map { it / zLength }
            val determinant =
                a[0] * (b[1] * c[2] - b[2] * c[1]) -
                    b[0] * (a[1] * c[2] - a[2] * c[1]) +
                    c[0] * (a[1] * b[2] - a[2] * b[1])
            return abs(abs(determinant) - 1.0) <= tolerance
        }

        if ("translation" in node && finiteComponents(node["translation"], 3) == null) return false
        if ("scale" in node && finiteComponents(node["scale"], 3) == null) return false
        if ("rotation" in node) {
            val rotation = finiteComponents(node["rotation"], 4) ?: return false
            val length = sqrt(rotation.sumOf { it * it })
            if (!length.isFinite() || abs(length - 1.0) > 1e-5) return false
        }
        return true
    }

    private fun finiteComponents(element: JsonElement?, expectedCount: Int): DoubleArray? {
        val array = element as? JsonArray ?: return null
        if (array.size != expectedCount) return null
        return array.map { value ->
            val primitive = value as? JsonPrimitive ?: return null
            if (primitive.isString) return null
            primitive.content.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        }.toDoubleArray()
    }

    /** Checks image, texture, sampler, and core material texture references. */
    private fun textureReferencesFit(root: JsonObject, views: List<JsonObject>): Boolean {
        val images = optionalArray(root, "images") ?: return false
        val textures = optionalArray(root, "textures") ?: return false
        val samplers = optionalArray(root, "samplers") ?: return false
        val materials = optionalArray(root, "materials") ?: return false

        samplers.forEach { samplerElement ->
            val sampler = samplerElement as? JsonObject ?: return false
            for (key in listOf("magFilter", "minFilter", "wrapS", "wrapT")) {
                if (key in sampler && sampler.longOrNull(key) == null) return false
            }
        }

        images.forEach { imageElement ->
            val image = imageElement as? JsonObject ?: return false
            val hasUri = "uri" in image
            val hasView = "bufferView" in image
            if (hasUri == hasView) return false
            if (hasUri) {
                val uri = image["uri"] as? JsonPrimitive ?: return false
                if (!uri.isString || uri.content.isBlank() || !iriReferenceFits(uri.content)) return false
            }
            if ("mimeType" in image) {
                val mimeType = image["mimeType"] as? JsonPrimitive ?: return false
                if (!mimeType.isString || mimeType.content.isBlank()) return false
            }
            if (hasView) {
                val viewIndex = referenceIndex(image["bufferView"] ?: return false, views.size)
                    ?: return false
                if (views.getOrNull(viewIndex) == null || image.stringOrNull("mimeType") == null) return false
            }
        }

        textures.forEach { textureElement ->
            val texture = textureElement as? JsonObject ?: return false
            if ("source" in texture &&
                referenceIndex(texture["source"] ?: return false, images.size) == null
            ) {
                return false
            }
            if ("sampler" in texture &&
                referenceIndex(texture["sampler"] ?: return false, samplers.size) == null
            ) {
                return false
            }
            if ("extensions" in texture) {
                val extensions = texture["extensions"] as? JsonObject ?: return false
                if ("KHR_texture_basisu" in extensions) {
                    val basisu = extensions["KHR_texture_basisu"] as? JsonObject ?: return false
                    if (referenceIndex(basisu["source"] ?: return false, images.size) == null) {
                        return false
                    }
                }
            }
        }

        materials.forEach { materialElement ->
            val material = materialElement as? JsonObject ?: return false
            if (!materialCoreValuesFit(material) || !materialExtensionsFit(material, textures.size)) return false
            if (!textureInfoFits(material, "normalTexture", textures.size) ||
                !textureInfoFits(material, "occlusionTexture", textures.size) ||
                !textureInfoFits(material, "emissiveTexture", textures.size)
            ) {
                return false
            }
            val pbrElement = material["pbrMetallicRoughness"] ?: return@forEach
            val pbr = pbrElement as? JsonObject ?: return false
            if (!textureInfoFits(pbr, "baseColorTexture", textures.size) ||
                !textureInfoFits(pbr, "metallicRoughnessTexture", textures.size)
            ) {
                return false
            }
        }
        return true
    }

    /** Validates scalar fields and schema constraints for audited material extensions. */
    private fun materialExtensionsFit(material: JsonObject, textureCount: Int): Boolean {
        val extensions = if ("extensions" in material) {
            material["extensions"] as? JsonObject ?: return false
        } else {
            return true
        }

        if ("KHR_materials_unlit" in extensions &&
            extensions["KHR_materials_unlit"] !is JsonObject
        ) {
            return false
        }

        if ("KHR_materials_pbrSpecularGlossiness" in extensions) {
            val specularGlossiness = extensions["KHR_materials_pbrSpecularGlossiness"] as? JsonObject
                ?: return false
            if ("diffuseFactor" in specularGlossiness &&
                !numberArrayInRange(
                    specularGlossiness["diffuseFactor"],
                    expectedSize = 4,
                    minimum = 0.0,
                    maximum = 1.0
                )
            ) {
                return false
            }
            if ("specularFactor" in specularGlossiness &&
                !numberArrayInRange(
                    specularGlossiness["specularFactor"],
                    expectedSize = 3,
                    minimum = 0.0,
                    maximum = 1.0
                )
            ) {
                return false
            }
            if ("glossinessFactor" in specularGlossiness) {
                val glossiness = finiteNumber(specularGlossiness["glossinessFactor"]) ?: return false
                if (glossiness !in 0.0..1.0) return false
            }
            if (!textureInfoFits(specularGlossiness, "diffuseTexture", textureCount) ||
                !textureInfoFits(specularGlossiness, "specularGlossinessTexture", textureCount)
            ) {
                return false
            }
        }

        if ("KHR_materials_emissive_strength" in extensions) {
            val emissiveStrength = extensions["KHR_materials_emissive_strength"] as? JsonObject
                ?: return false
            if ("emissiveStrength" in emissiveStrength) {
                val strength = finiteNumber(emissiveStrength["emissiveStrength"]) ?: return false
                if (strength < 0.0) return false
            }
            if ("KHR_materials_unlit" in extensions) return false
        }

        if ("KHR_materials_ior" in extensions) {
            val iorExtension = extensions["KHR_materials_ior"] as? JsonObject ?: return false
            if ("ior" in iorExtension) {
                val ior = finiteNumber(iorExtension["ior"]) ?: return false
                if (ior != 0.0 && ior < 1.0) return false
            }
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_diffuse_transmission" in extensions) {
            val diffuseTransmission = extensions["KHR_materials_diffuse_transmission"] as? JsonObject
                ?: return false
            if ("diffuseTransmissionFactor" in diffuseTransmission) {
                val factor = finiteNumber(diffuseTransmission["diffuseTransmissionFactor"]) ?: return false
                if (factor !in 0.0..1.0) return false
            }
            if ("diffuseTransmissionColorFactor" in diffuseTransmission &&
                !numberArrayInRange(
                    diffuseTransmission["diffuseTransmissionColorFactor"],
                    expectedSize = 3,
                    minimum = 0.0,
                    maximum = 1.0
                )
            ) {
                return false
            }
            if (!textureInfoFits(diffuseTransmission, "diffuseTransmissionTexture", textureCount) ||
                !textureInfoFits(diffuseTransmission, "diffuseTransmissionColorTexture", textureCount)
            ) {
                return false
            }
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_retroreflection" in extensions) {
            val retroreflection = extensions["KHR_materials_retroreflection"] as? JsonObject ?: return false
            if ("retroreflectionFactor" in retroreflection) {
                val factor = finiteNumber(retroreflection["retroreflectionFactor"]) ?: return false
                if (factor !in 0.0..1.0) return false
            }
            if (!textureInfoFits(retroreflection, "retroreflectionTexture", textureCount)) return false
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_dispersion" in extensions) {
            val dispersion = extensions["KHR_materials_dispersion"] as? JsonObject ?: return false
            if ("dispersion" in dispersion) {
                val value = finiteNumber(dispersion["dispersion"]) ?: return false
                if (value < 0.0) return false
            }
            // Dispersion is defined as an enhancement to the volumetric transmission model.
            if ("KHR_materials_volume" !in extensions ||
                "KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_transmission" in extensions) {
            val transmission = extensions["KHR_materials_transmission"] as? JsonObject ?: return false
            if ("transmissionFactor" in transmission) {
                val factor = finiteNumber(transmission["transmissionFactor"]) ?: return false
                if (factor !in 0.0..1.0) return false
            }
            if (!textureInfoFits(transmission, "transmissionTexture", textureCount)) return false
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_clearcoat" in extensions) {
            val clearcoat = extensions["KHR_materials_clearcoat"] as? JsonObject ?: return false
            for (key in listOf("clearcoatFactor", "clearcoatRoughnessFactor")) {
                if (key in clearcoat) {
                    val factor = finiteNumber(clearcoat[key]) ?: return false
                    if (factor !in 0.0..1.0) return false
                }
            }
            if (!textureInfoFits(clearcoat, "clearcoatTexture", textureCount) ||
                !textureInfoFits(clearcoat, "clearcoatRoughnessTexture", textureCount) ||
                !textureInfoFits(clearcoat, "clearcoatNormalTexture", textureCount)
            ) {
                return false
            }
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_sheen" in extensions) {
            val sheen = extensions["KHR_materials_sheen"] as? JsonObject ?: return false
            if ("sheenColorFactor" in sheen &&
                !numberArrayInRange(sheen["sheenColorFactor"], expectedSize = 3, minimum = 0.0, maximum = 1.0)
            ) {
                return false
            }
            if ("sheenRoughnessFactor" in sheen) {
                val roughness = finiteNumber(sheen["sheenRoughnessFactor"]) ?: return false
                if (roughness !in 0.0..1.0) return false
            }
            if (!textureInfoFits(sheen, "sheenColorTexture", textureCount) ||
                !textureInfoFits(sheen, "sheenRoughnessTexture", textureCount)
            ) {
                return false
            }
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_anisotropy" in extensions) {
            val anisotropy = extensions["KHR_materials_anisotropy"] as? JsonObject ?: return false
            if ("anisotropyStrength" in anisotropy) {
                val strength = finiteNumber(anisotropy["anisotropyStrength"]) ?: return false
                if (strength !in 0.0..1.0) return false
            }
            if ("anisotropyRotation" in anisotropy &&
                finiteNumber(anisotropy["anisotropyRotation"]) == null
            ) {
                return false
            }
            if (!textureInfoFits(anisotropy, "anisotropyTexture", textureCount)) return false
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_specular" in extensions) {
            val specular = extensions["KHR_materials_specular"] as? JsonObject ?: return false
            if ("specularFactor" in specular) {
                val factor = finiteNumber(specular["specularFactor"]) ?: return false
                if (factor !in 0.0..1.0) return false
            }
            if ("specularColorFactor" in specular &&
                !numberArrayInRange(specular["specularColorFactor"], expectedSize = 3, minimum = 0.0, maximum = Double.MAX_VALUE)
            ) {
                return false
            }
            if (!textureInfoFits(specular, "specularTexture", textureCount) ||
                !textureInfoFits(specular, "specularColorTexture", textureCount)
            ) {
                return false
            }
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_iridescence" in extensions) {
            val iridescence = extensions["KHR_materials_iridescence"] as? JsonObject ?: return false
            if ("iridescenceFactor" in iridescence) {
                val factor = finiteNumber(iridescence["iridescenceFactor"]) ?: return false
                if (factor !in 0.0..1.0) return false
            }
            if ("iridescenceIor" in iridescence) {
                val ior = finiteNumber(iridescence["iridescenceIor"]) ?: return false
                if (ior < 1.0) return false
            }
            for (key in listOf("iridescenceThicknessMinimum", "iridescenceThicknessMaximum")) {
                if (key in iridescence) {
                    val thickness = finiteNumber(iridescence[key]) ?: return false
                    if (thickness < 0.0) return false
                }
            }
            if (!textureInfoFits(iridescence, "iridescenceTexture", textureCount) ||
                !textureInfoFits(iridescence, "iridescenceThicknessTexture", textureCount)
            ) {
                return false
            }
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }

        if ("KHR_materials_volume" in extensions) {
            val volume = extensions["KHR_materials_volume"] as? JsonObject ?: return false
            if ("thicknessFactor" in volume) {
                val thickness = finiteNumber(volume["thicknessFactor"]) ?: return false
                if (thickness < 0.0) return false
            }
            if ("attenuationDistance" in volume) {
                val distance = finiteNumber(volume["attenuationDistance"]) ?: return false
                if (distance <= 0.0) return false
            }
            if ("attenuationColor" in volume &&
                !numberArrayInRange(volume["attenuationColor"], expectedSize = 3, minimum = 0.0, maximum = 1.0)
            ) {
                return false
            }
            if (!textureInfoFits(volume, "thicknessTexture", textureCount)) return false
            if ("KHR_materials_unlit" in extensions ||
                "KHR_materials_pbrSpecularGlossiness" in extensions
            ) {
                return false
            }
        }
        return true
    }

    /** Checks an image URI using Java's URI parser, including relative and data references. */
    private fun iriReferenceFits(value: String): Boolean = try {
        URI(value)
        true
    } catch (_: Exception) {
        false
    }

    /** Validates the core material schema's factors, ranges, and scalar types. */
    private fun materialCoreValuesFit(material: JsonObject): Boolean {
        if ("alphaMode" in material) {
            val alphaMode = material["alphaMode"] as? JsonPrimitive ?: return false
            if (!alphaMode.isString) return false
        }
        if ("doubleSided" in material) {
            val doubleSided = material["doubleSided"] as? JsonPrimitive ?: return false
            if (doubleSided.isString || doubleSided.booleanOrNull == null) return false
        }
        if ("alphaCutoff" in material) {
            val cutoff = finiteNumber(material["alphaCutoff"]) ?: return false
            if (cutoff < 0.0) return false
        }
        if ("emissiveFactor" in material &&
            !numberArrayInRange(material["emissiveFactor"], expectedSize = 3, minimum = 0.0, maximum = 1.0)
        ) {
            return false
        }

        val pbr = material["pbrMetallicRoughness"]?.let { it as? JsonObject ?: return false }
            ?: return true
        if ("baseColorFactor" in pbr &&
            !numberArrayInRange(pbr["baseColorFactor"], expectedSize = 4, minimum = 0.0, maximum = 1.0)
        ) {
            return false
        }
        for (key in listOf("metallicFactor", "roughnessFactor")) {
            if (key in pbr) {
                val factor = finiteNumber(pbr[key]) ?: return false
                if (factor !in 0.0..1.0) return false
            }
        }
        return true
    }

    private fun numberArrayInRange(
        element: JsonElement?,
        expectedSize: Int,
        minimum: Double,
        maximum: Double
    ): Boolean {
        val values = element as? JsonArray ?: return false
        if (values.size != expectedSize) return false
        return values.all { value ->
            val number = finiteNumber(value) ?: return@all false
            number in minimum..maximum
        }
    }

    private fun textureInfoFits(owner: JsonObject, key: String, textureCount: Int): Boolean {
        val element = owner[key] ?: return true
        val textureInfo = element as? JsonObject ?: return false
        val index = textureInfo["index"] ?: return false
        if (referenceIndex(index, textureCount) == null) return false
        if (textureInfoTexCoord(textureInfo) == null) return false
        if (key in setOf("normalTexture", "clearcoatNormalTexture") && "scale" in textureInfo &&
            finiteNumber(textureInfo["scale"]) == null
        ) {
            return false
        }
        if (key == "occlusionTexture" && "strength" in textureInfo) {
            val strength = finiteNumber(textureInfo["strength"]) ?: return false
            if (strength !in 0.0..1.0) return false
        }
        return true
    }

    /** Validates KHR_texture_transform and returns its effective TEXCOORD set. */
    private fun textureInfoTexCoord(textureInfo: JsonObject): Long? {
        val baseTexCoord = if ("texCoord" in textureInfo) {
            textureInfo.longOrNull("texCoord")?.takeIf { it >= 0L } ?: return null
        } else {
            0L
        }
        val extensions = if ("extensions" in textureInfo) {
            textureInfo["extensions"] as? JsonObject ?: return null
        } else {
            null
        }
        val transform = (if (extensions != null && "KHR_texture_transform" in extensions) {
            extensions["KHR_texture_transform"] as? JsonObject ?: return null
        } else {
            null
        }) ?: return baseTexCoord

        if ("offset" in transform && !finiteNumberArray(transform["offset"], expectedSize = 2)) return null
        if ("scale" in transform && !finiteNumberArray(transform["scale"], expectedSize = 2)) return null
        if ("rotation" in transform && finiteNumber(transform["rotation"]) == null) return null
        return if ("texCoord" in transform) {
            transform.longOrNull("texCoord")?.takeIf { it >= 0L }
        } else {
            baseTexCoord
        }
    }

    private fun finiteNumberArray(element: JsonElement?, expectedSize: Int): Boolean {
        val values = element as? JsonArray ?: return false
        if (values.size != expectedSize) return false
        return values.all { finiteNumber(it) != null }
    }

    private fun finiteNumber(element: JsonElement?): Double? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        return primitive.content.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /** Clearcoat normal maps and anisotropy require tangent space or a base normal map. */
    private fun materialTangentSpaceFits(material: JsonObject, attributes: JsonObject): Boolean {
        val extensions = material["extensions"] as? JsonObject ?: return true
        val clearcoat = extensions["KHR_materials_clearcoat"] as? JsonObject
        val requiresTangentSpace = clearcoat?.containsKey("clearcoatNormalTexture") == true ||
            "KHR_materials_anisotropy" in extensions
        if (!requiresTangentSpace || "normalTexture" in material) return true
        return "NORMAL" in attributes && "TANGENT" in attributes
    }

    /** Resolves the core material UV sets each mesh primitive must provide. */
    private fun materialTextureCoordinateSets(material: JsonObject): Set<Long>? {
        val coordinates = mutableSetOf<Long>()
        fun collect(owner: JsonObject, key: String): Boolean {
            val element = owner[key] ?: return true
            val info = element as? JsonObject ?: return false
            val texCoord = textureInfoTexCoord(info) ?: return false
            coordinates += texCoord
            return true
        }

        for (key in listOf("normalTexture", "occlusionTexture", "emissiveTexture")) {
            if (!collect(material, key)) return null
        }
        val pbr = material["pbrMetallicRoughness"]?.let { it as? JsonObject ?: return null }
        if (pbr != null &&
            (!collect(pbr, "baseColorTexture") || !collect(pbr, "metallicRoughnessTexture"))
        ) {
            return null
        }
        val extensions = material["extensions"]?.let { it as? JsonObject ?: return null }
        for ((extensionName, textureKey) in listOf(
            "KHR_materials_diffuse_transmission" to "diffuseTransmissionTexture",
            "KHR_materials_diffuse_transmission" to "diffuseTransmissionColorTexture",
            "KHR_materials_pbrSpecularGlossiness" to "diffuseTexture",
            "KHR_materials_pbrSpecularGlossiness" to "specularGlossinessTexture",
            "KHR_materials_retroreflection" to "retroreflectionTexture",
            "KHR_materials_transmission" to "transmissionTexture",
            "KHR_materials_volume" to "thicknessTexture",
            "KHR_materials_clearcoat" to "clearcoatTexture",
            "KHR_materials_clearcoat" to "clearcoatRoughnessTexture",
            "KHR_materials_clearcoat" to "clearcoatNormalTexture",
            "KHR_materials_sheen" to "sheenColorTexture",
            "KHR_materials_sheen" to "sheenRoughnessTexture",
            "KHR_materials_anisotropy" to "anisotropyTexture",
            "KHR_materials_specular" to "specularTexture",
            "KHR_materials_specular" to "specularColorTexture",
            "KHR_materials_iridescence" to "iridescenceTexture",
            "KHR_materials_iridescence" to "iridescenceThicknessTexture"
        )) {
            val extension = extensions?.get(extensionName)?.let { it as? JsonObject ?: return null }
            if (extension != null && !collect(extension, textureKey)) return null
        }
        return coordinates
    }

    /** Uses Kahn's algorithm so a maliciously deep node chain cannot overflow the call stack. */
    private fun nodeHierarchyIsAcyclic(
        childrenByNode: Array<MutableList<Int>>,
        parentCounts: IntArray
    ): Boolean {
        val remainingParents = parentCounts.copyOf()
        val ready = java.util.ArrayDeque<Int>()
        remainingParents.indices.forEach { index ->
            if (remainingParents[index] == 0) ready.addLast(index)
        }
        var visited = 0
        while (ready.isNotEmpty()) {
            val node = ready.removeFirst()
            visited++
            childrenByNode[node].forEach { child ->
                remainingParents[child]--
                if (remainingParents[child] == 0) ready.addLast(child)
            }
        }
        return visited == childrenByNode.size
    }

    private fun optionalArray(root: JsonObject, key: String): JsonArray? =
        when (val value = root[key]) {
            null -> JsonArray(emptyList())
            is JsonArray -> value
            else -> null
        }

    private fun referenceIndex(reference: kotlinx.serialization.json.JsonElement, count: Int): Int? =
        accessorReferenceIndex(reference, count)

    /** Ensures animation channels resolve to compatible samplers, accessors, and targets. */
    private fun animationReferencesFit(
        root: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val animationsElement = root["animations"] ?: return true
        val animations = animationsElement as? JsonArray ?: return false
        val nodes = root["nodes"] as? JsonArray ?: JsonArray(emptyList())
        val meshes = root["meshes"] as? JsonArray ?: JsonArray(emptyList())
        val accessors = root["accessors"] as? JsonArray ?: JsonArray(emptyList())

        animations.forEach { animationElement ->
            val animation = animationElement as? JsonObject ?: return false
            val channels = animation["channels"] as? JsonArray ?: return false
            val samplers = animation["samplers"] as? JsonArray ?: return false
            if (channels.isEmpty() || samplers.isEmpty()) return false
            val targetedPaths = mutableListOf<List<String>>()
            channels.forEach { channelElement ->
                val channel = channelElement as? JsonObject ?: return false
                val target = channel["target"] as? JsonObject ?: return false
                val targetNodeIndex = if ("node" in target) {
                    accessorReferenceIndex(target["node"] ?: return false, nodes.size) ?: return false
                } else {
                    null
                }
                val path = target.stringOrNull("path") ?: return false
                val targetExtensions = target["extensions"]?.let { it as? JsonObject ?: return false }
                val pointerExtension = targetExtensions?.get("KHR_animation_pointer")?.let {
                    it as? JsonObject ?: return false
                }
                val pointerTokens = if (pointerExtension != null) {
                    if (path != "pointer" || targetNodeIndex != null) return false
                    val pointer = pointerExtension.stringOrNull("pointer") ?: return false
                    val tokens = jsonPointerTokens(pointer) ?: return false
                    if (tokens.isEmpty()) return false
                    tokens
                } else {
                    null
                }
                val pointerTargetAccessorType = pointerTokens?.let {
                    jsonPointerTargetShape(root, it) ?: return false
                }
                val canonicalPath = if (pointerTokens != null) {
                    pointerTokens
                } else {
                    if (path == "pointer" || targetNodeIndex == null ||
                        path !in setOf("translation", "rotation", "scale", "weights")
                    ) {
                        return false
                    }
                    listOf("nodes", targetNodeIndex.toString(), path)
                }
                if (targetedPaths.any { existing -> pointerTargetsOverlap(root, existing, canonicalPath) }) {
                    return false
                }
                targetedPaths += canonicalPath
                val samplerIndex = accessorReferenceIndex(channel["sampler"] ?: return false, samplers.size)
                    ?: return false
                val sampler = samplers[samplerIndex] as? JsonObject ?: return false
                val interpolation = if ("interpolation" in sampler) {
                    sampler.stringOrNull("interpolation") ?: return false
                } else {
                    "LINEAR"
                }
                if (interpolation !in setOf("STEP", "LINEAR", "CUBICSPLINE")) return false

                val inputIndex = accessorReferenceIndex(
                    sampler["input"] ?: return false,
                    accessors.size
                ) ?: return false
                val outputIndex = accessorReferenceIndex(
                    sampler["output"] ?: return false,
                    accessors.size
                ) ?: return false
                val inputAccessor = accessors[inputIndex] as? JsonObject ?: return false
                val outputAccessor = accessors[outputIndex] as? JsonObject ?: return false
                if (!animationInputAccessorFits(inputAccessor, views, readBinRange) ||
                    !animationAccessorViewFits(outputAccessor, views)
                ) {
                    return false
                }
                val inputCount = inputAccessor.longOrNull("count") ?: return false
                if (interpolation == "CUBICSPLINE" && inputCount < 2L) return false

                if (targetNodeIndex != null) {
                    val node = nodes[targetNodeIndex] as? JsonObject ?: return false
                    val weightCount = if (path == "weights") {
                        animationMorphTargetCount(node, meshes) ?: return false
                    } else {
                        1L
                    }
                    if (path in setOf("translation", "rotation", "scale") && "matrix" in node) {
                        return false
                    }
                    if (!animationOutputAccessorFits(
                            outputAccessor,
                            path,
                            interpolation,
                            inputCount,
                            weightCount,
                            views,
                            readBinRange
                        )
                    ) {
                        return false
                    }
                } else {
                    if (pointerTargetAccessorType == null ||
                        !animationPointerOutputAccessorFits(
                            outputAccessor,
                            pointerTargetAccessorType,
                            interpolation,
                            inputCount,
                            views,
                            readBinRange
                        )
                    ) {
                        return false
                    }
                }
            }
        }
        return true
    }

    private fun jsonPointerTokens(pointer: String): List<String>? {
        if (!pointer.startsWith("/")) return null
        val rawTokens = pointer.substring(1).split("/")
        val decoded = mutableListOf<String>()
        rawTokens.forEach { token ->
            val result = StringBuilder()
            var index = 0
            while (index < token.length) {
                if (token[index] != '~') {
                    result.append(token[index++])
                } else {
                    if (index + 1 >= token.length) return null
                    when (token[index + 1]) {
                        '0' -> result.append('~')
                        '1' -> result.append('/')
                        else -> return null
                    }
                    index += 2
                }
            }
            decoded += result.toString()
        }
        return decoded
    }

    private data class AnimationPointerShape(
        val accessorType: String,
        val valuesPerKeyframe: Long = 1L,
        val boolean: Boolean = false,
        val unitQuaternion: Boolean = false,
        val arrayValue: Boolean = false
    )

    /** Resolves only mutable glTF Asset Object Model pointers (plus app-specific extras). */
    private fun jsonPointerTargetShape(root: JsonObject, tokens: List<String>): AnimationPointerShape? {
        val pointer = tokens.joinToString(separator = "/", prefix = "/")
        val scalarPointers = listOf(
            "/cameras/*/orthographic/xmag", "/cameras/*/orthographic/ymag",
            "/cameras/*/orthographic/zfar", "/cameras/*/orthographic/znear",
            "/cameras/*/perspective/aspectRatio", "/cameras/*/perspective/yfov",
            "/cameras/*/perspective/zfar", "/cameras/*/perspective/znear",
            "/materials/*/alphaCutoff", "/materials/*/normalTexture/scale",
            "/materials/*/occlusionTexture/strength",
            "/materials/*/pbrMetallicRoughness/metallicFactor",
            "/materials/*/pbrMetallicRoughness/roughnessFactor",
            "/materials/*/extensions/KHR_materials_anisotropy/anisotropyRotation",
            "/materials/*/extensions/KHR_materials_anisotropy/anisotropyStrength",
            "/materials/*/extensions/KHR_materials_clearcoat/clearcoatFactor",
            "/materials/*/extensions/KHR_materials_clearcoat/clearcoatRoughnessFactor",
            "/materials/*/extensions/KHR_materials_clearcoat/clearcoatNormalTexture/scale",
            "/materials/*/extensions/KHR_materials_dispersion/dispersion",
            "/materials/*/extensions/KHR_materials_emissive_strength/emissiveStrength",
            "/materials/*/extensions/KHR_materials_ior/ior",
            "/materials/*/extensions/KHR_materials_iridescence/iridescenceFactor",
            "/materials/*/extensions/KHR_materials_iridescence/iridescenceIor",
            "/materials/*/extensions/KHR_materials_iridescence/iridescenceThicknessMaximum",
            "/materials/*/extensions/KHR_materials_iridescence/iridescenceThicknessMinimum",
            "/materials/*/extensions/KHR_materials_sheen/sheenRoughnessFactor",
            "/materials/*/extensions/KHR_materials_specular/specularFactor",
            "/materials/*/extensions/KHR_materials_transmission/transmissionFactor",
            "/materials/*/extensions/KHR_materials_volume/attenuationDistance",
            "/materials/*/extensions/KHR_materials_volume/thicknessFactor",
            "/materials/*/extensions/ADOBE_materials_clearcoat_specular/clearcoatIor",
            "/materials/*/extensions/ADOBE_materials_clearcoat_specular/clearcoatSpecularFactor",
            "/extensions/KHR_lights_punctual/lights/*/intensity",
            "/extensions/KHR_lights_punctual/lights/*/range",
            "/extensions/KHR_lights_punctual/lights/*/spot/innerConeAngle",
            "/extensions/KHR_lights_punctual/lights/*/spot/outerConeAngle",
            "/nodes/*/extensions/EXT_lights_ies/multiplier",
            "/extensions/EXT_lights_image_based/lights/*/intensity"
        )
        val vectorPointers = listOf(
            "/materials/*/emissiveFactor", "/materials/*/pbrMetallicRoughness/baseColorFactor",
            "/nodes/*/rotation", "/nodes/*/scale", "/nodes/*/translation",
            "/materials/*/extensions/KHR_materials_sheen/sheenColorFactor",
            "/materials/*/extensions/KHR_materials_specular/specularColorFactor",
            "/materials/*/extensions/KHR_materials_volume/attenuationColor",
            "/nodes/*/extensions/EXT_lights_ies/color",
            "/extensions/KHR_lights_punctual/lights/*/color",
            "/extensions/EXT_lights_image_based/lights/*/rotation",
            "/materials/*/extensions/ADOBE_materials_clearcoat_tint/clearcoatTintFactor"
        )
        val shape = when {
            scalarPointers.any { pointer.matchesGlTFPointer(it) } -> AnimationPointerShape("SCALAR")
            vectorPointers.any { pointer.matchesGlTFPointer(it) } -> when (tokens.lastOrNull()) {
                "emissiveFactor", "scale", "translation", "color", "attenuationColor", "sheenColorFactor", "specularColorFactor", "clearcoatTintFactor" ->
                    AnimationPointerShape("VEC3", arrayValue = true)
                "rotation" -> AnimationPointerShape(
                    "VEC4",
                    unitQuaternion = pointer.matchesGlTFPointer("/nodes/*/rotation") ||
                        pointer.matchesGlTFPointer("/extensions/EXT_lights_image_based/lights/*/rotation"),
                    arrayValue = true
                )
                "baseColorFactor" -> AnimationPointerShape("VEC4", arrayValue = true)
                else -> null
            }
            pointer.matchesGlTFPointer("/nodes/*/extensions/KHR_node_visibility/visible") ||
                pointer.matchesGlTFPointer("/nodes/*/extensions/KHR_node_hoverability/hoverable") ||
                pointer.matchesGlTFPointer("/nodes/*/extensions/KHR_node_selectability/selectable") ->
                AnimationPointerShape("SCALAR", boolean = true)
            pointer.matchesGlTFPointer("/nodes/*/weights") -> {
                val nodeIndex = tokens.getOrNull(1)?.toIntOrNull() ?: return null
                val nodes = root["nodes"] as? JsonArray ?: return null
                val node = nodes.getOrNull(nodeIndex) as? JsonObject ?: return null
                val meshes = root["meshes"] as? JsonArray ?: JsonArray(emptyList())
                val morphTargetCount = animationMorphTargetCount(node, meshes) ?: return null
                AnimationPointerShape("SCALAR", morphTargetCount, arrayValue = true)
            }
            pointer.matchesGlTFPointer("/nodes/*/weights/*") -> {
                val nodeIndex = tokens.getOrNull(1)?.toIntOrNull() ?: return null
                val weightIndex = tokens.getOrNull(3)?.toIntOrNull() ?: return null
                val nodes = root["nodes"] as? JsonArray ?: return null
                val node = nodes.getOrNull(nodeIndex) as? JsonObject ?: return null
                val meshes = root["meshes"] as? JsonArray ?: JsonArray(emptyList())
                val morphTargetCount = animationMorphTargetCount(node, meshes) ?: return null
                if (weightIndex >= morphTargetCount) return null
                AnimationPointerShape("SCALAR")
            }
            pointer.textureTransformPointer(root) -> when (tokens.lastOrNull()) {
                "offset", "scale" -> AnimationPointerShape("VEC2", arrayValue = true)
                "rotation" -> AnimationPointerShape("SCALAR")
                else -> null
            }
            else -> null
        }
        val targetValue = jsonPointerValueAt(root, tokens)
        if (shape != null) {
            if (targetValue == null && !pointerTargetHasDefault(root, tokens, pointer)) return null
            if (targetValue != null && !pointerValueMatchesShape(targetValue, shape)) return null
            return shape
        }
        if ("extras" !in tokens || targetValue == null) return null
        return jsonExtrasAnimationShape(targetValue)
    }

    private fun String.matchesGlTFPointer(template: String): Boolean {
        val actualTokens = split('/').drop(1)
        val templateTokens = template.split('/').drop(1)
        return actualTokens.size == templateTokens.size &&
            actualTokens.indices.all { index ->
                if (templateTokens[index] == "*") {
                    actualTokens[index].toIntOrNull()?.let { it >= 0 && it.toString() == actualTokens[index] } == true
                } else {
                    templateTokens[index] == actualTokens[index]
                }
            }
    }

    private fun String.textureTransformPointer(root: JsonObject): Boolean {
        val tokens = split('/').drop(1)
        val extensionIndex = tokens.indexOf("KHR_texture_transform")
        if (extensionIndex < 3 || extensionIndex != tokens.lastIndex - 1 ||
            tokens[0] != "materials" || tokens[1].toIntOrNull()?.let { it.toString() == tokens[1] } != true ||
            tokens[extensionIndex - 1] != "extensions" || tokens.last() !in setOf("offset", "rotation", "scale")
        ) {
            return false
        }
        val textureInfo = jsonPointerValueAt(root, tokens.take(extensionIndex - 1)) as? JsonObject ?: return false
        return "index" in textureInfo
    }

    private fun jsonPointerValueAt(root: JsonObject, tokens: List<String>): JsonElement? {
        var current: JsonElement = root
        tokens.forEach { token ->
            current = when (val container = current) {
                is JsonObject -> container[token] ?: return null
                is JsonArray -> {
                    if (token.isEmpty() || token.length > 1 && token.startsWith('0')) return null
                    val index = token.toIntOrNull() ?: return null
                    if (index < 0 || index >= container.size) return null
                    container[index]
                }
                else -> return null
            }
        }
        return current
    }

    private fun pointerTargetHasDefault(root: JsonObject, tokens: List<String>, pointer: String): Boolean {
        if (pointer.matchesGlTFPointer("/materials/*/pbrMetallicRoughness/baseColorFactor") ||
            pointer.matchesGlTFPointer("/materials/*/pbrMetallicRoughness/metallicFactor") ||
            pointer.matchesGlTFPointer("/materials/*/pbrMetallicRoughness/roughnessFactor")
        ) {
            val materials = root["materials"] as? JsonArray ?: return false
            val materialIndex = tokens.getOrNull(1)?.toIntOrNull() ?: return false
            return materials.getOrNull(materialIndex) is JsonObject
        }
        if (pointer.matchesGlTFPointer("/nodes/*/translation") ||
            pointer.matchesGlTFPointer("/nodes/*/rotation") ||
            pointer.matchesGlTFPointer("/nodes/*/scale")
        ) {
            val nodes = root["nodes"] as? JsonArray ?: return false
            val nodeIndex = tokens.getOrNull(1)?.toIntOrNull() ?: return false
            val node = nodes.getOrNull(nodeIndex) as? JsonObject ?: return false
            return "matrix" !in node || pointer.matchesGlTFPointer("/nodes/*/translation")
        }
        if (pointer.matchesGlTFPointer("/nodes/*/weights") || pointer.matchesGlTFPointer("/nodes/*/weights/*")) {
            val nodeIndex = tokens.getOrNull(1)?.toIntOrNull() ?: return false
            val nodes = root["nodes"] as? JsonArray ?: return false
            val node = nodes.getOrNull(nodeIndex) as? JsonObject ?: return false
            val meshes = root["meshes"] as? JsonArray ?: JsonArray(emptyList())
            val count = animationMorphTargetCount(node, meshes) ?: return false
            val weightIndex = tokens.getOrNull(3)?.toIntOrNull()
            return weightIndex == null || weightIndex < count
        }
        if (pointer.matchesGlTFPointer("/nodes/*/extensions/KHR_node_visibility/visible") ||
            pointer.matchesGlTFPointer("/nodes/*/extensions/KHR_node_hoverability/hoverable") ||
            pointer.matchesGlTFPointer("/nodes/*/extensions/KHR_node_selectability/selectable")
        ) {
            return jsonPointerValueAt(root, tokens.dropLast(1)) is JsonObject
        }
        if (pointer.textureTransformPointer(root)) {
            val extensionIndex = tokens.indexOf("KHR_texture_transform")
            return jsonPointerValueAt(root, tokens.take(extensionIndex + 1)) is JsonObject
        }
        if (tokens.firstOrNull() == "materials" && tokens.getOrNull(2) == "extensions") {
            return jsonPointerValueAt(root, tokens.take(4)) is JsonObject
        }
        if (tokens.firstOrNull() == "materials" &&
            (tokens.lastOrNull() == "scale" || tokens.lastOrNull() == "strength")
        ) {
            return jsonPointerValueAt(root, tokens.dropLast(1)) is JsonObject
        }
        if (pointer.matchesGlTFPointer("/extensions/KHR_lights_punctual/lights/*/color") ||
            pointer.matchesGlTFPointer("/extensions/KHR_lights_punctual/lights/*/intensity") ||
            pointer.matchesGlTFPointer("/extensions/KHR_lights_punctual/lights/*/spot/innerConeAngle") ||
            pointer.matchesGlTFPointer("/extensions/KHR_lights_punctual/lights/*/spot/outerConeAngle")
        ) {
            return jsonPointerValueAt(root, tokens.dropLast(1)) is JsonObject
        }
        if (pointer.matchesGlTFPointer("/nodes/*/extensions/EXT_lights_ies/color") ||
            pointer.matchesGlTFPointer("/nodes/*/extensions/EXT_lights_ies/multiplier")
        ) {
            return jsonPointerValueAt(root, tokens.dropLast(1)) is JsonObject
        }
        if (pointer.matchesGlTFPointer("/extensions/EXT_lights_image_based/lights/*/intensity") ||
            pointer.matchesGlTFPointer("/extensions/EXT_lights_image_based/lights/*/rotation")
        ) {
            return jsonPointerValueAt(root, tokens.dropLast(1)) is JsonObject
        }
        return false
    }

    private fun pointerValueMatchesShape(value: JsonElement, shape: AnimationPointerShape): Boolean {
        fun isNumber(element: JsonElement): Boolean {
            val primitive = element as? JsonPrimitive ?: return false
            return !primitive.isString && primitive.booleanOrNull == null &&
                primitive.content.toDoubleOrNull()?.isFinite() == true
        }
        if (shape.boolean) return (value as? JsonPrimitive)?.booleanOrNull != null
        if (!shape.arrayValue) return shape.accessorType == "SCALAR" && isNumber(value)
        val componentCount = when (shape.accessorType) {
            "VEC2" -> 2
            "VEC3" -> 3
            "VEC4" -> 4
            else -> shape.valuesPerKeyframe.toInt()
        }
        val values = value as? JsonArray ?: return false
        return values.size == componentCount && values.all(::isNumber)
    }

    private fun jsonExtrasAnimationShape(target: JsonElement): AnimationPointerShape? {
        fun isNumber(element: JsonElement): Boolean {
            val primitive = element as? JsonPrimitive ?: return false
            return !primitive.isString && primitive.booleanOrNull == null &&
                primitive.content.toDoubleOrNull()?.isFinite() == true
        }
        if (isNumber(target)) return AnimationPointerShape("SCALAR")
        val primitive = target as? JsonPrimitive
        if (primitive?.booleanOrNull != null) return AnimationPointerShape("SCALAR", boolean = true)
        val values = target as? JsonArray ?: return null
        if (values.isEmpty() || values.any { !isNumber(it) }) return null
        return when (values.size) {
            2 -> AnimationPointerShape("VEC2", arrayValue = true)
            3 -> AnimationPointerShape("VEC3", arrayValue = true)
            4 -> AnimationPointerShape("VEC4", arrayValue = true)
            else -> AnimationPointerShape("SCALAR", values.size.toLong(), arrayValue = true)
        }
    }

    /** Validates the float output stream against the shape of a pointer target. */
    private fun animationPointerOutputAccessorFits(
        accessor: JsonObject,
        targetShape: AnimationPointerShape,
        interpolation: String,
        inputCount: Long,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val componentType = accessor.longOrNull("componentType") ?: return false
        val normalized = normalizedFlag(accessor) ?: return false
        if (accessor.stringOrNull("type") != targetShape.accessorType) return false
        if (targetShape.boolean) {
            if (componentType != 5121L || normalized || interpolation != "STEP") return false
        } else if (componentType !in setOf(5120L, 5121L, 5122L, 5123L, 5125L, 5126L)) {
            return false
        }
        val interpolationFactor = if (interpolation == "CUBICSPLINE") 3L else 1L
        val expectedCount = try {
            Math.multiplyExact(
                Math.multiplyExact(inputCount, interpolationFactor),
                targetShape.valuesPerKeyframe
            )
        } catch (_: ArithmeticException) {
            return false
        }
        val checkQuaternion = targetShape.unitQuaternion &&
            (componentType == 5126L || normalized)
        val outputPath = if (checkQuaternion) "rotation" else "pointer"
        return accessor.longOrNull("count") == expectedCount &&
            animationOutputValuesFit(accessor, outputPath, interpolation, views, readBinRange)
    }

    /** A target array and an individual element of that array are overlapping targets. */
    private fun pointerTargetsOverlap(
        root: JsonObject,
        first: List<String>,
        second: List<String>
    ): Boolean {
        if (first == second) return true
        fun valueAt(tokens: List<String>): JsonElement? {
            var current: JsonElement = root
            tokens.forEach { token ->
                current = when (val container = current) {
                    is JsonObject -> container[token] ?: return null
                    is JsonArray -> {
                        if (token.isEmpty() || token.length > 1 && token.startsWith('0')) return null
                        val index = token.toIntOrNull() ?: return null
                        if (index < 0 || index >= container.size) return null
                        container[index]
                    }
                    else -> return null
                }
            }
            return current
        }
        fun isArrayTarget(path: List<String>): Boolean {
            if (valueAt(path) is JsonArray) return true
            val pointer = path.joinToString(separator = "/", prefix = "/")
            if (!pointer.matchesGlTFPointer("/nodes/*/weights")) return false
            return jsonPointerTargetShape(root, path) != null
        }
        fun containsArrayTarget(parent: List<String>, child: List<String>): Boolean =
            parent.size < child.size && child.take(parent.size) == parent && isArrayTarget(parent)
        return containsArrayTarget(first, second) || containsArrayTarget(second, first)
    }

    private fun animationOutputAccessorFits(
        accessor: JsonObject,
        path: String,
        interpolation: String,
        inputCount: Long,
        weightCount: Long,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val type = accessor.stringOrNull("type") ?: return false
        val componentType = accessor.longOrNull("componentType") ?: return false
        val normalized = normalizedFlag(accessor) ?: return false
        val shapeAndEncodingFit = when (path) {
            "translation", "scale" -> type == "VEC3" && componentType == 5126L && !normalized
            "rotation" -> type == "VEC4" &&
                ((componentType == 5126L && !normalized) ||
                    (componentType in setOf(5120L, 5121L, 5122L, 5123L) && normalized))
            "weights" -> type == "SCALAR" &&
                ((componentType == 5126L && !normalized) ||
                    (componentType in setOf(5120L, 5121L, 5122L, 5123L) && normalized))
            else -> false
        }
        if (!shapeAndEncodingFit) return false
        val interpolationFactor = if (interpolation == "CUBICSPLINE") 3L else 1L
        val expectedCount = try {
            Math.multiplyExact(Math.multiplyExact(inputCount, interpolationFactor), weightCount)
        } catch (_: ArithmeticException) {
            return false
        }
        return accessor.longOrNull("count") == expectedCount &&
            animationOutputValuesFit(accessor, path, interpolation, views, readBinRange)
    }

    /** Checks effective animation values from GLB BIN data without materializing large accessors. */
    private fun animationOutputValuesFit(
        accessor: JsonObject,
        path: String,
        interpolation: String,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val componentType = accessor.longOrNull("componentType") ?: return false
        val componentSize = when (componentType) {
            5120L, 5121L -> 1L
            5122L, 5123L -> 2L
            5125L, 5126L -> 4L
            else -> return false
        }
        val componentCount = when (accessor.stringOrNull("type")) {
            "SCALAR" -> 1
            "VEC2" -> 2
            "VEC3" -> 3
            "VEC4" -> 4
            else -> return false
        }
        val elementSize = componentSize * componentCount
        val count = accessor.longOrNull("count") ?: return false
        if ("sparse" in accessor) {
            return animationSparseOutputValuesFit(
                accessor,
                path,
                interpolation,
                componentType,
                componentCount,
                elementSize,
                count,
                views,
                readBinRange
            )
        }
        return animationOutputBaseRangeFits(
            accessor,
            path,
            interpolation,
            componentType,
            componentCount,
            elementSize,
            0L,
            count,
            emptySet(),
            views,
            readBinRange
        )
    }

    /** Applies sparse replacements while validating only the effective accessor values. */
    private fun animationSparseOutputValuesFit(
        accessor: JsonObject,
        path: String,
        interpolation: String,
        componentType: Long,
        componentCount: Int,
        elementSize: Long,
        accessorCount: Long,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val sparse = accessor["sparse"] as? JsonObject ?: return false
        val sparseCount = sparse.longOrNull("count") ?: return false
        val indices = sparse["indices"] as? JsonObject ?: return false
        val values = sparse["values"] as? JsonObject ?: return false
        val indexViewIndex = referencedViewIndex(indices.longOrNull("bufferView"), views.size) ?: return false
        val valuesViewIndex = referencedViewIndex(values.longOrNull("bufferView"), views.size) ?: return false
        val indexView = views[indexViewIndex]
        val valuesView = views[valuesViewIndex]
        // If the replacement positions are external, we cannot know which base values survive.
        if (indexView.longOrNull("buffer") != 0L || valuesView.longOrNull("buffer") != 0L) return true

        val indexSize = when (indices.longOrNull("componentType")) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val indexOffset = try {
            Math.addExact(indexView.longOrNull("byteOffset") ?: 0L, indices.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            return false
        }
        val valuesOffset = try {
            Math.addExact(valuesView.longOrNull("byteOffset") ?: 0L, values.longOrNull("byteOffset") ?: 0L)
        } catch (_: ArithmeticException) {
            return false
        }
        val maxEntriesByBytes = (64 * 1024L / maxOf(indexSize, elementSize)).coerceAtLeast(1L)
        var processed = 0L
        var previous = -1L
        var baseCursor = 0L
        while (processed < sparseCount) {
            val entries = minOf(maxEntriesByBytes, sparseCount - processed)
            val indexByteCount = (entries * indexSize).toInt()
            val valuesByteCount = (entries * elementSize).toInt()
            val indicesStart = try {
                Math.addExact(indexOffset, Math.multiplyExact(processed, indexSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val replacementsStart = try {
                Math.addExact(valuesOffset, Math.multiplyExact(processed, elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val indexBytes = readBinRange(indicesStart, indexByteCount) ?: return false
            val replacementBytes = readBinRange(replacementsStart, valuesByteCount) ?: return false
            if (indexBytes.size != indexByteCount || replacementBytes.size != valuesByteCount) return false

            val decodedIndices = LongArray(entries.toInt())
            val indexBuffer = ByteBuffer.wrap(indexBytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) { localIndex ->
                val index = when (indexSize) {
                    1L -> indexBuffer.get().toLong() and 0xffL
                    2L -> indexBuffer.short.toLong() and 0xffffL
                    else -> indexBuffer.int.toLong() and 0xffff_ffffL
                }
                if (index <= previous || index >= accessorCount) return false
                previous = index
                decodedIndices[localIndex] = index
            }
            val replacedIndices = decodedIndices.toHashSet()
            val baseEnd = decodedIndices.last() + 1L
            if (!animationOutputBaseRangeFits(
                    accessor, path, interpolation, componentType, componentCount,
                    elementSize, baseCursor, baseEnd, replacedIndices, views, readBinRange
                )
            ) {
                return false
            }

            val replacementBuffer = ByteBuffer.wrap(replacementBytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) { localIndex ->
                replacementBuffer.position((localIndex * elementSize).toInt())
                if (!animationOutputElementFits(
                        replacementBuffer,
                        componentType,
                        componentCount,
                        path,
                        interpolation,
                        decodedIndices[localIndex]
                    )
                ) {
                    return false
                }
            }
            baseCursor = baseEnd
            processed += entries
        }
        return animationOutputBaseRangeFits(
            accessor, path, interpolation, componentType, componentCount,
            elementSize, baseCursor, accessorCount, emptySet(), views, readBinRange
        )
    }

    /** Checks an accessor interval, omitting base values replaced by sparse data. */
    private fun animationOutputBaseRangeFits(
        accessor: JsonObject,
        path: String,
        interpolation: String,
        componentType: Long,
        componentCount: Int,
        elementSize: Long,
        rangeStart: Long,
        rangeEnd: Long,
        skippedIndices: Set<Long>,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        if (rangeStart >= rangeEnd) return true
        if ("bufferView" !in accessor) {
            if (path != "rotation") return true // implicit zero values are finite
            var globalIndex = rangeStart
            while (globalIndex < rangeEnd) {
                val isRotationValue = interpolation != "CUBICSPLINE" || globalIndex % 3L == 1L
                if (isRotationValue && globalIndex !in skippedIndices) return false
                globalIndex++
            }
            return true
        }
        val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size) ?: return false
        val view = views[viewIndex]
        if (view.longOrNull("buffer") != 0L) return true
        val viewOffset = view.longOrNull("byteOffset") ?: 0L
        val accessorOffset = accessor.longOrNull("byteOffset") ?: 0L
        val start = try {
            Math.addExact(Math.addExact(viewOffset, accessorOffset), Math.multiplyExact(rangeStart, elementSize))
        } catch (_: ArithmeticException) {
            return false
        }
        val entriesPerChunk = (64 * 1024L / elementSize).coerceAtLeast(1L)
        var processed = rangeStart
        while (processed < rangeEnd) {
            val entries = minOf(entriesPerChunk, rangeEnd - processed)
            val byteCount = (entries * elementSize).toInt()
            val byteOffset = try {
                Math.addExact(start, Math.multiplyExact(processed - rangeStart, elementSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val data = readBinRange(byteOffset, byteCount) ?: return false
            if (data.size != byteCount) return false
            val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) { localIndex ->
                val globalIndex = processed + localIndex
                if (globalIndex !in skippedIndices) {
                    buffer.position((localIndex * elementSize).toInt())
                    if (!animationOutputElementFits(
                            buffer, componentType, componentCount, path, interpolation, globalIndex
                        )
                    ) {
                        return false
                    }
                }
            }
            processed += entries
        }
        return true
    }

    private fun animationOutputElementFits(
        values: ByteBuffer,
        componentType: Long,
        componentCount: Int,
        path: String,
        interpolation: String,
        globalIndex: Long
    ): Boolean {
        val components = DoubleArray(componentCount) {
            when (componentType) {
                5126L -> values.float.toDouble()
                5120L -> (values.get().toInt() / 127.0).coerceAtLeast(-1.0)
                5121L -> (values.get().toInt() and 0xff) / 255.0
                5122L -> (values.short.toInt() / 32767.0).coerceAtLeast(-1.0)
                5123L -> (values.short.toInt() and 0xffff) / 65535.0
                5125L -> (values.int.toLong() and 0xffffffffL).toDouble()
                else -> Double.NaN
            }
        }
        if (componentType == 5126L && components.any { !it.isFinite() }) return false
        val isRotationValue = path == "rotation" &&
            (interpolation != "CUBICSPLINE" || globalIndex % 3L == 1L)
        if (isRotationValue) {
            val length = sqrt(components.sumOf { it * it })
            val tolerance = when (componentType) {
                5120L, 5121L -> 1e-2
                5122L, 5123L -> 1e-4
                else -> 1e-5
            }
            if (!length.isFinite() || abs(length - 1.0) > tolerance) return false
        }
        return true
    }

    private fun animationMorphTargetCount(node: JsonObject, meshes: JsonArray): Long? {
        val meshIndex = accessorReferenceIndex(node["mesh"] ?: return null, meshes.size) ?: return null
        val mesh = meshes[meshIndex] as? JsonObject ?: return null
        val primitives = mesh["primitives"] as? JsonArray ?: return null
        if (primitives.isEmpty()) return null
        var targetCount: Int? = null
        primitives.forEach { primitiveElement ->
            val primitive = primitiveElement as? JsonObject ?: return null
            val targetsElement = primitive["targets"] ?: return@forEach
            val targets = targetsElement as? JsonArray ?: return null
            if (targets.isEmpty()) return null
            if (targetCount != null && targetCount != targets.size) return null
            targetCount = targets.size
        }
        val count = targetCount ?: return null
        if ("weights" in mesh) {
            val weights = mesh["weights"] as? JsonArray ?: return null
            if (weights.size != count) return null
        }
        return count.toLong()
    }

    private fun accessorReferenceIndex(
        reference: kotlinx.serialization.json.JsonElement,
        count: Int
    ): Int? {
        val primitive = try {
            reference.jsonPrimitive
        } catch (_: Exception) {
            return null
        }
        if (primitive.isString) return null
        val index = try {
            primitive.long
        } catch (_: Exception) {
            return null
        }
        if (index < 0L || index >= count.toLong()) return null
        return index.toInt()
    }

    private fun accessorRangesFit(
        root: JsonObject,
        views: List<JsonObject>,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val accessorsElement = root["accessors"] ?: return true
        val accessors = accessorsElement as? JsonArray ?: return false
        accessors.forEach { element ->
            val accessor = element as? JsonObject ?: return false
            val componentType = accessor.longOrNull("componentType") ?: return false
            val normalized = normalizedFlag(accessor) ?: return false
            if (normalized && componentType !in setOf(5120L, 5121L, 5122L, 5123L)) return false
            val componentSize = when (componentType) {
                5120L, 5121L -> 1L
                5122L, 5123L -> 2L
                5125L, 5126L -> 4L
                else -> return false
            }
            val type = accessor.stringOrNull("type") ?: return false
            val hasImplicitZeroSource = "bufferView" !in accessor &&
                "sparse" !in accessor && "extensions" !in accessor
            if (!accessorBoundsFieldsFit(
                    accessor, type, componentType, requireZeroBounds = hasImplicitZeroSource
                )
            ) return false
            val elementSize = accessorElementSize(type, componentSize) ?: return false
            val count = accessor.longOrNull("count") ?: return false
            if (count <= 0L) return false
            if (!integerAccessorBoundsMatch(accessor, views, readBinRange) ||
                !floatAccessorBoundsMatch(accessor, views, readBinRange)
            ) return false
            if ("byteOffset" in accessor && "bufferView" !in accessor) return false

            if ("bufferView" in accessor) {
                val viewIndex = referencedViewIndex(accessor.longOrNull("bufferView"), views.size)
                    ?: return false
                if (!accessorRangeFits(accessor, views[viewIndex], count, componentSize, elementSize)) {
                    return false
                }
            }

            // Without a bufferView, the base accessor source is an implicit sequence of zero bytes.
            val sparse = accessor["sparse"]
            if (sparse != null && !sparseRangesFit(
                    sparse as? JsonObject ?: return false,
                    views,
                    count,
                    componentSize,
                    elementSize,
                    readBinRange
                )
            ) {
                return false
            }
        }
        return true
    }

    private fun accessorRangeFits(
        accessor: JsonObject,
        view: JsonObject,
        count: Long,
        componentSize: Long,
        elementSize: Long
    ): Boolean {
        val accessorOffset = if ("byteOffset" in accessor) {
            accessor.longOrNull("byteOffset") ?: return false
        } else {
            0L
        }
        val viewOffset = if ("byteOffset" in view) view.longOrNull("byteOffset") ?: return false else 0L
        val hasByteStride = "byteStride" in view
        val byteStride = if (hasByteStride) view.longOrNull("byteStride") ?: return false else elementSize
        if (accessorOffset < 0L || accessorOffset % componentSize != 0L ||
            (viewOffset % componentSize + accessorOffset % componentSize) % componentSize != 0L ||
            byteStride < elementSize ||
            (hasByteStride && (byteStride % 4L != 0L || byteStride !in 4L..252L))
        ) {
            return false
        }
        val viewLength = view.longOrNull("byteLength") ?: return false
        if (accessorOffset > viewLength || elementSize > viewLength - accessorOffset) return false
        val bytesAfterFirstElement = viewLength - accessorOffset - elementSize
        return count - 1L <= bytesAfterFirstElement / byteStride
    }

    private fun sparseRangesFit(
        sparse: JsonObject,
        views: List<JsonObject>,
        accessorCount: Long,
        componentSize: Long,
        elementSize: Long,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val sparseCount = sparse.longOrNull("count") ?: return false
        if (sparseCount <= 0L || sparseCount > accessorCount) return false
        val indices = sparse["indices"] as? JsonObject ?: return false
        val values = sparse["values"] as? JsonObject ?: return false
        val indicesViewIndex = referencedViewIndex(indices.longOrNull("bufferView"), views.size) ?: return false
        val valuesViewIndex = referencedViewIndex(values.longOrNull("bufferView"), views.size) ?: return false
        val indicesView = views[indicesViewIndex]
        val valuesView = views[valuesViewIndex]
        if ("byteStride" in indicesView || "byteStride" in valuesView ||
            "target" in indicesView || "target" in valuesView
        ) return false

        val indicesComponentSize = when (indices.longOrNull("componentType")) {
            5121L -> 1L
            5123L -> 2L
            5125L -> 4L
            else -> return false
        }
        val indicesOffset = if ("byteOffset" in indices) {
            indices.longOrNull("byteOffset") ?: return false
        } else {
            0L
        }
        val valuesOffset = if ("byteOffset" in values) {
            values.longOrNull("byteOffset") ?: return false
        } else {
            0L
        }
        if (!packedRangeFits(indicesView, indicesOffset, sparseCount, indicesComponentSize) ||
            !packedRangeFits(valuesView, valuesOffset, sparseCount, elementSize, componentSize)
        ) {
            return false
        }

        // External buffers cannot be inspected without fetching their URI. For BIN-backed
        // sparse indices, enforce glTF's strictly increasing, in-accessor index values.
        if (indicesView.longOrNull("buffer") == 0L) {
            val viewOffset = indicesView.longOrNull("byteOffset") ?: 0L
            val absoluteOffset = try {
                Math.addExact(viewOffset, indicesOffset)
            } catch (_: ArithmeticException) {
                return false
            }
            if (!sparseIndexValuesFit(
                    absoluteOffset,
                    sparseCount,
                    indicesComponentSize,
                    accessorCount,
                    readBinRange
                )
            ) {
                return false
            }
        }
        return true
    }

    private fun sparseIndexValuesFit(
        offset: Long,
        count: Long,
        componentSize: Long,
        accessorCount: Long,
        readBinRange: (Long, Int) -> ByteArray?
    ): Boolean {
        val componentType = when (componentSize) {
            1L -> 5121L
            2L -> 5123L
            4L -> 5125L
            else -> return false
        }
        val entriesPerChunk = (64 * 1024L / componentSize).coerceAtLeast(1L)
        var processed = 0L
        var previous = -1L
        while (processed < count) {
            val entries = minOf(entriesPerChunk, count - processed)
            val byteCount = (entries * componentSize).toInt()
            val byteOffset = try {
                Math.addExact(offset, Math.multiplyExact(processed, componentSize))
            } catch (_: ArithmeticException) {
                return false
            }
            val data = readBinRange(byteOffset, byteCount) ?: return false
            if (data.size != byteCount) return false
            val values = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            repeat(entries.toInt()) {
                val value = when (componentType) {
                    5121L -> values.get().toLong() and 0xffL
                    5123L -> values.short.toLong() and 0xffffL
                    else -> values.int.toLong() and 0xffff_ffffL
                }
                if (value >= accessorCount || value <= previous) return false
                previous = value
            }
            processed += entries
        }
        return true
    }

    private fun packedRangeFits(
        view: JsonObject,
        byteOffset: Long,
        count: Long,
        elementSize: Long,
        alignment: Long = elementSize
    ): Boolean {
        if (byteOffset < 0L || byteOffset % alignment != 0L || "byteStride" in view) return false
        val viewOffset = if ("byteOffset" in view) view.longOrNull("byteOffset") ?: return false else 0L
        if ((viewOffset % alignment + byteOffset % alignment) % alignment != 0L) return false
        val viewLength = view.longOrNull("byteLength") ?: return false
        if (byteOffset > viewLength) return false
        return count <= (viewLength - byteOffset) / elementSize
    }

    private fun referencedViewIndex(index: Long?, size: Int): Int? {
        if (index == null || index < 0L || index >= size.toLong()) return null
        return index.toInt()
    }

    private fun accessorElementSize(type: String, componentSize: Long): Long? = when (type) {
        "SCALAR" -> componentSize
        "VEC2" -> componentSize * 2L
        "VEC3" -> componentSize * 3L
        "VEC4" -> componentSize * 4L
        "MAT2", "MAT3", "MAT4" -> {
            val dimension = type.last().digitToInt()
            val columnSize = componentSize * dimension
            val alignedColumnSize = (columnSize + 3L) / 4L * 4L
            alignedColumnSize * dimension
        }
        else -> null
    }

    private fun JsonObject.arrayOrNull(key: String): JsonArray? =
        (this[key] as? JsonArray)

    private fun JsonObject.stringOrNull(key: String): String? =
        try {
            this[key]?.jsonPrimitive?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }

    /** glTF integer fields may use decimal or exponent notation when the value is integral. */
    private fun JsonObject.longOrNull(key: String): Long? =
        try {
            this[key]?.jsonPrimitive?.let { primitive ->
                if (primitive.isString) null else BigDecimal(primitive.content).longValueExact()
            }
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
            parseStatus = ParseStatus.ANALYZED,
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
