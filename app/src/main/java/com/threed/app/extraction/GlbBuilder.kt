package com.threed.app.extraction

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

/**
 * Baut aus rohen Geometriedaten ein gültiges GLB (glTF 2.0, binär).
 *
 * Zweck: Wenn eine Seite ihre Szene nicht über Three.js/Babylon exportieren
 * kann (kein GLTFExporter vorhanden), schickt das Hook-Skript die
 * Vertex-/Index-/UV-/Normalen-Daten aus den gepufferten WebGL-Attributen.
 * Dieses Objekt setzt daraus einen GLB-Container zusammen — ohne native
 * Abhängigkeit, daher vollständig unit-testbar.
 *
 * Erzeugte Struktur:
 *  Primitive 0 = Position (FLOAT VEC3, min/max gesetzt — von der Spec gefordert)
 *  + optional Indizes (UINT32 SCALAR), Normalen, UVs, Vertex-Farben
 *  + Material (PBR, optional Basisfarbe und Doppelseitigkeit)
 *
 * Enthaltene Texturen: nur, wenn das Hook-Skript sie als PNG/JPEG liefert
 * (imageBase64 + imageMime) — dann als eigene BIN-View mit mimeType.
 */
object GlbBuilder {

    const val GLB_MAGIC = 0x46546C67
    const val CHUNK_TYPE_JSON = 0x4E4F534A
    const val CHUNK_TYPE_BIN = 0x004E4942

    /** Vertragsversion zwischen hooks.js und App. */
    /**
     * Fassung des Payload-Formats.
     *
     * 1: ein Mesh (positions/normals/uvs/colors/indices)
     * 2: wie 1, zusaetzlich `meshCount` und `droppedTriangles`. Die
     *    Bytefelder sind unveraendert zusammengefuehrt (eine Position-Liste
     *    ueber alle Meshes, Indizes mit Versatz) — eine aeltere App-Fassung
     *    liest v2 deshalb ohne Aenderung und ohne Fehler.
     */
    const val PAYLOAD_VERSION = 2

    enum class ComponentType(val gltfValue: Int, val size: Int) {
        FLOAT(5126, 4),
        UNSIGNED_INT(5125, 4),
        UNSIGNED_SHORT(5123, 2)
    }

    data class Geometry(
        /** XYZ-Gleitkommazahlen, Länge = 3 * Vertexanzahl */
        val positions: FloatArray,
        /** XYZ-Normalen, optional (gleiche Länge wie positions) */
        val normals: FloatArray? = null,
        /** UV-Koordinaten, optional (Länge = 2 * Vertexanzahl) */
        val uvs: FloatArray? = null,
        /**
         * Zweite UV-Ebene, optional (Länge = 2 * Vertexanzahl).
         *
         * Der Befund: Der Rekonstruktionspfad las aus den Zeichenpuffern
         * nur EINE UV-Ebene. Modelle mit Lightmaps oder Detailtexturen
         * tragen zwei; die zweite ging verloren, ohne dass es auffiel —
         * eine Lightmap-Textur landet dann auf der falschen Ebene und das
         * Modell ist falsch beleuchtet.
         */
        val uvs2: FloatArray? = null,
        /** Vertex-Farben RGBA, optional (Länge = 4 * Vertexanzahl) */
        val colors: FloatArray? = null,
        /**
         * Tangenten (XYZW), optional (Länge = 4 * Vertexanzahl).
         *
         * Der Befund: Im Puffer-Format sind COLOR_0 (RGBA) und TANGENT
         * (xyz + Vorzeichen) beide VEC4. Die Zuordnung nahm das erste VEC4
         * als Farbe — war es eine Tangente, wurde eine Richtung als Farbe
         * geschrieben (das Modell wird rosa) und die Tangente fehlte.
         */
        val tangents: FloatArray? = null,
        /** Dreiecksindizes, optional; ohne Indizes wird 0..n-1 verwendet */
        val indices: IntArray? = null,
        /**
         * Linienindizes (Paare), optional.
         *
         * Der Befund: Linien wurden beim Aufzeichnen verworfen und nur
         * gezaehlt. Ein Drahtgittermodell ergab eine leere Datei, obwohl
         * glTF 2.0 Linien selbst kennt (`primitive.mode` 1 = LINES).
         */
        val lines: IntArray? = null,
        val name: String = "Extracted",
        val baseColorFactor: FloatArray? = null,
        val doubleSided: Boolean = true,
        /** Eingebettete Textur (PNG/JPEG), optional */
        val imageBytes: ByteArray? = null,
        val imageMimeType: String? = null
    ) {
        val vertexCount: Int get() = positions.size / 3

        fun isValid(): Boolean =
            positions.isNotEmpty() &&
                positions.size % 3 == 0 &&
                // Drei Vertices fuer Dreiecke, zwei fuer Linien (ein
                // Drahtgitter aus einer einzigen Linie ist duenn, aber
                // gueltig).
                vertexCount >= (if (lines != null && indices == null) 2 else 3) &&
                (normals == null || normals.size == positions.size) &&
                (uvs == null || uvs.size == vertexCount * 2) &&
                // Der Befund: `uvs2` ohne `uvs` ist nicht darstellbar. glTF
                // verlangt, dass Texturkoordinaten-Ebenen lueckenlos bei
                // TEXCOORD_0 beginnen — eine Datei mit nur TEXCOORD_1 ist
                // ungueltig, und ein Betrachter zeigt die Textur gar nicht
                // oder an der falschen Stelle. Gemessen: Ein Payload mit
                // uvs2 und ohne uvs ergab ein GLB mit TEXCOORD_1 und ohne
                // TEXCOORD_0, ohne Fehler.
                (uvs2 == null || (uvs != null && uvs2.size == vertexCount * 2)) &&
                (colors == null || colors.size == vertexCount * 4) &&
                (tangents == null || tangents.size == vertexCount * 4)
    }

    /**
     * Kapitel 111: Indizes, die auf keinen Vertex zeigen.
     *
     * glTF 2.0 verlangt, dass jeder Index kleiner ist als die Vertexanzahl.
     * Geprueft wurde das nirgends — nur die Laenge der Listen.
     *
     * Der Recorder schreibt Indizes als u32. Ein negativer Index wird damit
     * zu 4294967295. Im Betrachter ist das ein Lesevorgang ausserhalb des
     * Vertexpuffers: Muell-Dreiecke durch den Ursprung, oder der
     * Zeichenaufruf bricht ab — je nach Treiber. Eine Datei, die das
     * verletzt, ist ungueltig, auch wenn sie sich oeffnen laesst.
     *
     * Bewusst KEINE Ablehnung der ganzen Geometrie: Ein einziger kaputter
     * Index in einem Modell mit 50000 Dreiecken wuerde sonst alles
     * verwerfen. Stattdessen bleiben nur vollstaendige Dreiecke uebrig, und
     * die Zahl der verworfenen steht im Ergebnis.
     */
    fun invalidIndexTriangles(geometry: Geometry): Int {
        val indices = geometry.indices ?: return 0
        val limit = geometry.vertexCount
        var kaputt = 0
        var t = 0
        while (t + 2 < indices.size) {
            val a = indices[t]; val b = indices[t + 1]; val c = indices[t + 2]
            if (a !in 0 until limit || b !in 0 until limit || c !in 0 until limit) kaputt++
            t += 3
        }
        return kaputt
    }

    /**
     * Linien-PAARE, die auf einen ungueltigen Vertex zeigen.
     *
     * Bewusst eigene Zaehlung statt "Positionen / 2": Ein Paar mit
     * zwei kaputten Werten ergaebe zwei Positionen, aber EIN betroffenes
     * Paar; zwei Paare mit je einem kaputten Wert ergaeben ebenfalls zwei
     * Positionen — und "1" waere falsch. Die Zahl in der Meldung ist die der
     * fehlenden Linien.
     */
    fun invalidLinePairs(values: IntArray?, limit: Int): Int {
        if (values == null) return 0
        var kaputt = 0
        var t = 0
        while (t + 1 < values.size) {
            val a = values[t]; val b = values[t + 1]
            if (a !in 0 until limit || b !in 0 until limit) kaputt++
            t += 2
        }
        return kaputt
    }

    /**
     * Entfernt Linien-Paare, die auf einen ungueltigen Vertex zeigen.
     *
     * Wie bei den Dreiecken: nur die betroffenen PAARE fallen weg, nicht der
     * ganze Export. Ein einzelner kaputter Wert in einem Drahtgitter mit
     * 4000 Linien wuerde sonst alles verwerfen.
     *
     * Rueckgabe `null`, wenn nichts zu entfernen war — dann bleibt das
     * Original unangetastet.
     */
    fun dropInvalidLinePairs(values: IntArray?, limit: Int): IntArray? {
        if (values == null) return null
        val out = ArrayList<Int>(values.size)
        var t = 0
        while (t + 1 < values.size) {
            val a = values[t]; val b = values[t + 1]
            if (a in 0 until limit && b in 0 until limit) {
                out.add(a); out.add(b)
            }
            t += 2
        }
        return if (out.size == values.size) null else out.toIntArray()
    }

    /**
     * Kapitel 114: Vertexfarben auf [0,1] begrenzen.
     *
     * glTF 2.0: "All components of each COLOR_0 accessor element MUST be
     * clamped to [0.0, 1.0] range." Der Validator meldet den Verstoss als
     * ACCESSOR_NON_CLAMPED.
     *
     * Erreichbar ist er leicht: Liefert eine Seite die Farbe als Bytes
     * (0..255) in einem FLOAT-Puffer, oder rechnet eine Engine mit
     * HDR-Werten, steht 255 oder 2.5 in der Datei. Betrachter beschneiden
     * das je nach Engine unterschiedlich oder gar nicht — ein Modell mit
     * 255er-Werten erscheint dann weiss, ohne dass jemand sagt warum.
     *
     * Begrenzt statt verworfen: Eine Farbe mit 2.5 ist "sehr hell", nicht
     * "unbrauchbar". Sie zu 1.0 zu machen erhaelt die Absicht; die ganze
     * Ebene wegzulassen wuerde das Modell grau.
     *
     * Rueckgabe der Zahl der geaenderten KOMPONENTEN (nicht Vertices):
     * Ein Vertex mit drei abweichenden Kanaelen ist ein Vertex, aber drei
     * Korrekturen — fuer den Nutzer ist die Zahl der Stellen interessanter.
     */
    fun clampColors(colors: FloatArray?): Int {
        if (colors == null) return 0
        var geaendert = 0
        for (i in colors.indices) {
            val v = colors[i]
            if (v != v) continue          // NaN: zaehlt bei nonFiniteValues
            val neu = if (v < 0f) 0f else if (v > 1f) 1f else v
            if (neu != v) {
                colors[i] = neu
                geaendert++
            }
        }
        return geaendert
    }

    /** Die Indizes ohne die Dreiecke aus [invalidIndexTriangles]. */
    fun dropInvalidIndexTriangles(geometry: Geometry): IntArray? {
        val indices = geometry.indices ?: return null
        val limit = geometry.vertexCount
        val out = ArrayList<Int>(indices.size)
        var t = 0
        while (t + 2 < indices.size) {
            val a = indices[t]; val b = indices[t + 1]; val c = indices[t + 2]
            if (a in 0 until limit && b in 0 until limit && c in 0 until limit) {
                out.add(a); out.add(b); out.add(c)
            }
            t += 3
        }
        return out.toIntArray()
    }

    /**
     * Erzeugt den GLB-Container.
     * @throws IllegalArgumentException wenn die Geometrie unbrauchbar ist.
     */
    fun build(geometry: Geometry): ByteArray {
        require(geometry.isValid()) {
            // Die Zahlen gehoeren dazu: Ohne sie ist "ungueltige Geometrie"
            // nicht von einem Fehler in dieser App zu unterscheiden.
            com.threed.app.ui.i18n.BridgeMessages.text(
                com.threed.app.ui.i18n.BridgeMessages.Kind.INVALID_GEOMETRY,
                // Die UV-Groessen gehoeren dazu, seit `uvs2` ohne `uvs`
                // abgelehnt wird (Kapitel 88): Bei einer Meldung, die nur
                // positions und normals nennt, waere genau dieser Fall
                // nicht zu erkennen — die Zahlen saehen richtig aus.
                value = "${geometry.vertexCount} (positions=${geometry.positions.size}, " +
                    "normals=${geometry.normals?.size}, uvs=${geometry.uvs?.size}, " +
                    "uvs2=${geometry.uvs2?.size})",
                t = com.threed.app.ui.i18n.StringsEn
            )
        }

        val vertexCount = geometry.vertexCount
        // Der Rueckfall "ohne Indizes = 0..n-1" gilt fuer Dreiecke. Bei
        // einem reinen Linienmodell waere er FALSCH: Er erzeugt ein
        // Dreiecks-Primitiv aus den Linien-Vertices — Flaechen, die nie
        // gezeichnet wurden. Dann bleibt die Dreiecksliste leer.
        val indices = geometry.indices
            ?: if (geometry.lines != null) IntArray(0) else IntArray(vertexCount) { it }

        // --- BIN-Chunk aufbauen (alle Views 4-Byte-ausgerichtet) ---
        val bin = ByteArrayOutputStream()
        var offset = 0

        fun append(bytes: ByteArray): Pair<Int, Int> {
            val start = offset
            bin.write(bytes)
            offset += bytes.size
            val pad = (4 - (offset % 4)) % 4
            repeat(pad) { bin.write(0) }
            offset += pad
            return start to bytes.size
        }

        fun floatsToBytes(values: FloatArray): ByteArray {
            val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            values.forEach { buffer.putFloat(it) }
            return buffer.array()
        }

        fun intsToBytes(values: IntArray): ByteArray {
            val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            values.forEach { buffer.putInt(it) }
            return buffer.array()
        }

        val (positionOffset, positionLength) = append(floatsToBytes(geometry.positions))
        val normalView = geometry.normals?.let { append(floatsToBytes(it)) }
        val uvView = geometry.uvs?.let { append(floatsToBytes(it)) }
        val uv2View = geometry.uvs2?.let { append(floatsToBytes(it)) }
        val colorView = geometry.colors?.let { append(floatsToBytes(it)) }
        val tangentView = geometry.tangents?.let { append(floatsToBytes(it)) }
        val (indexOffset, indexLength) = append(intsToBytes(indices))
        // Linien als eigener Indexblock. Sie zeigen in dieselbe Vertexliste
        // wie die Dreiecke; ein zweites Primitiv mit mode 1 teilt die
        // Attribute.
        val lineView = geometry.lines?.let { append(intsToBytes(it)) }
        val imageView = if (uvView != null && geometry.imageMimeType != null) {
            geometry.imageBytes?.let { append(it) }
        } else {
            null
        }

        val binBytes = bin.toByteArray()

        // --- Bounding Box (von der Spec für POSITION gefordert) ---
        val min = FloatArray(3) { Float.MAX_VALUE }
        val maxBounds = FloatArray(3) { -Float.MAX_VALUE }
        for (i in 0 until vertexCount) {
            for (axis in 0..2) {
                val v = geometry.positions[i * 3 + axis]
                if (v < min[axis]) min[axis] = v
                if (v > maxBounds[axis]) maxBounds[axis] = v
            }
        }

        // --- BufferViews & Accessors ---
        val bufferViews = mutableListOf<kotlinx.serialization.json.JsonElement>()
        val accessors = mutableListOf<kotlinx.serialization.json.JsonElement>()

        fun addView(byteOffset: Int, byteLength: Int, target: Int?): Int {
            bufferViews.add(
                buildJsonObject {
                    put("buffer", 0)
                    put("byteOffset", byteOffset)
                    put("byteLength", byteLength)
                    if (target != null) put("target", target)
                }
            )
            return bufferViews.size - 1
        }

        fun addFloatAccessor(
            view: Int,
            count: Int,
            type: String,
            withBounds: Boolean = false,
            componentCount: Int = 3
        ): Int {
            accessors.add(
                buildJsonObject {
                    put("bufferView", view)
                    put("componentType", ComponentType.FLOAT.gltfValue)
                    put("count", count)
                    put("type", type)
                    if (withBounds) {
                        putJsonArray("min") {
                            for (axis in 0 until componentCount) add(JsonPrimitive(min[axis]))
                        }
                        putJsonArray("max") {
                            for (axis in 0 until componentCount) add(JsonPrimitive(maxBounds[axis]))
                        }
                    }
                }
            )
            return accessors.size - 1
        }

        val positionView = addView(positionOffset, positionLength, ARRAY_BUFFER)
        val positionAccessor = addFloatAccessor(positionView, vertexCount, "VEC3", withBounds = true)

        val normalAccessor = normalView?.let {
            addFloatAccessor(addView(it.first, it.second, ARRAY_BUFFER), vertexCount, "VEC3")
        }
        val uvAccessor = uvView?.let {
            addFloatAccessor(addView(it.first, it.second, ARRAY_BUFFER), vertexCount, "VEC2", componentCount = 2)
        }
        val uv2Accessor = uv2View?.let {
            addFloatAccessor(addView(it.first, it.second, ARRAY_BUFFER), vertexCount, "VEC2", componentCount = 2)
        }
        val colorAccessor = colorView?.let {
            addFloatAccessor(addView(it.first, it.second, ARRAY_BUFFER), vertexCount, "VEC4", componentCount = 4)
        }
        val tangentAccessor = tangentView?.let {
            addFloatAccessor(addView(it.first, it.second, ARRAY_BUFFER), vertexCount, "VEC4", componentCount = 4)
        }

        // Kapitel 111: Ein Accessor mit count 0 ist laut Spec ungueltig
        // (count hat Minimum 1, glTF-Validator: ACCESSOR_COUNT_OUT_OF_RANGE).
        // Das kann jetzt eintreten: Wenn alle Dreiecke wegen ungueltiger
        // Indizes wegfallen, bleibt eine leere Liste — und die bekam bisher
        // trotzdem einen Accessor. Er wurde von keinem Primitiv referenziert,
        // also zeigte kein Betrachter einen Fehler; die Datei war trotzdem
        // formal ungueltig.
        // Auch die bufferView darf nicht entstehen: byteLength hat laut Spec
        // Minimum 1, und eine leere Indexliste ergaebe 0 Bytes.
        val indexAccessor = if (indices.isEmpty()) {
            null
        } else {
            val indexView = addView(indexOffset, indexLength, ELEMENT_ARRAY_BUFFER)
            accessors.add(
                buildJsonObject {
                    put("bufferView", indexView)
                    put("componentType", ComponentType.UNSIGNED_INT.gltfValue)
                    put("count", indices.size)
                    put("type", "SCALAR")
                }
            )
            accessors.size - 1
        }

        // Linien-Accessor, falls vorhanden. Gleicher Aufbau wie der
        // Dreiecks-Accessor: UNSIGNED_INT, SCALAR, ELEMENT_ARRAY_BUFFER.
        val lineAccessor = lineView?.let { view ->
            accessors.add(
                buildJsonObject {
                    put("bufferView", addView(view.first, view.second, ELEMENT_ARRAY_BUFFER))
                    put("componentType", ComponentType.UNSIGNED_INT.gltfValue)
                    put("count", geometry.lines!!.size)
                    put("type", "SCALAR")
                }
            )
            accessors.size - 1
        }

        // --- Material (+ optionale Textur) ---
        val hasTexture = imageView != null && geometry.imageMimeType != null
        val imageViewIndex = imageView?.let { addView(it.first, it.second, null) }

        val material = buildJsonObject {
            put("name", "ThreeD Material")
            if (geometry.doubleSided) put("doubleSided", true)
            putJsonObject("pbrMetallicRoughness") {
                val color = geometry.baseColorFactor
                putJsonArray("baseColorFactor") {
                    if (color != null && color.size >= 3) {
                        add(JsonPrimitive(color[0]))
                        add(JsonPrimitive(color[1]))
                        add(JsonPrimitive(color[2]))
                        add(JsonPrimitive(if (color.size > 3) color[3] else 1f))
                    } else {
                        add(JsonPrimitive(1f)); add(JsonPrimitive(1f))
                        add(JsonPrimitive(1f)); add(JsonPrimitive(1f))
                    }
                }
                put("metallicFactor", 0f)
                put("roughnessFactor", 0.8f)
                if (hasTexture) putJsonObject("baseColorTexture") { put("index", 0) }
            }
        }

        val attributes = buildJsonObject {
            put("POSITION", positionAccessor)
            normalAccessor?.let { put("NORMAL", it) }
            uvAccessor?.let { put("TEXCOORD_0", it) }
            uv2Accessor?.let { put("TEXCOORD_1", it) }
            colorAccessor?.let { put("COLOR_0", it) }
            tangentAccessor?.let { put("TANGENT", it) }
        }

        val root = buildJsonObject {
            putJsonObject("asset") {
                put("version", "2.0")
                put("generator", "ThreeD (Android) — GLB-Builder")
            }
            put("scene", 0)
            putJsonArray("scenes") {
                add(
                    buildJsonObject {
                        putJsonArray("nodes") { add(JsonPrimitive(0)) }
                    }
                )
            }
            putJsonArray("nodes") {
                add(
                    buildJsonObject {
                        put("mesh", 0)
                        put("name", geometry.name)
                    }
                )
            }
            putJsonArray("meshes") {
                add(
                    buildJsonObject {
                        put("name", geometry.name)
                        putJsonArray("primitives") {
                            // Dreiecks-Primitiv nur, wenn es welche gibt.
                            // Ein Accessor mit count 0 waere laut Spec
                            // ungueltig, und ein Rueckfall auf "alle
                            // Vertices" wuerde bei Linien Flaechen erfinden.
                            if (indices.isNotEmpty() && indexAccessor != null) {
                                add(
                                    buildJsonObject {
                                        put("attributes", attributes)
                                        put("indices", indexAccessor)
                                        put("material", 0)
                                        put("mode", 4) // TRIANGLES
                                    }
                                )
                            }
                            // Drahtgitter: Linien als eigenes Primitiv.
                            //
                            // Der Befund: Linien wurden beim Aufzeichnen
                            // verworfen. glTF 2.0 kennt `mode` 1 (LINES)
                            // direkt — ein Drahtgittermodell laesst sich
                            // verlustfrei ablegen.
                            //
                            // Steht auch dann, wenn es KEINE Dreiecke gibt:
                            // Ein Drahtgittermodell besteht nur aus diesem
                            // Primitiv.
                            if (lineAccessor != null) {
                                add(
                                    buildJsonObject {
                                        put("attributes", attributes)
                                        put("indices", lineAccessor)
                                        put("material", 0)
                                        put("mode", 1) // LINES
                                    }
                                )
                            }
                        }
                    }
                )
            }
            putJsonArray("accessors") { accessors.forEach { add(it) } }
            putJsonArray("bufferViews") { bufferViews.forEach { add(it) } }
            putJsonArray("buffers") {
                add(
                    buildJsonObject {
                        put("byteLength", binBytes.size)
                    }
                )
            }
            putJsonArray("materials") { add(material) }

            if (hasTexture) {
                putJsonArray("images") {
                    add(
                        buildJsonObject {
                            put("bufferView", imageViewIndex!!)
                            put("mimeType", geometry.imageMimeType!!)
                        }
                    )
                }
                putJsonArray("samplers") {
                    add(
                        buildJsonObject {
                            put("magFilter", 9729) // LINEAR
                            put("minFilter", 9987) // LINEAR_MIPMAP_LINEAR
                            put("wrapS", 10497)    // REPEAT
                            put("wrapT", 10497)
                        }
                    )
                }
                putJsonArray("textures") {
                    add(
                        buildJsonObject {
                            put("sampler", 0)
                            put("source", 0)
                        }
                    )
                }
            }
        }

        return packGlb(root, binBytes)
    }

    /** Packt JSON + BIN in den GLB-Container (12-Byte-Header, 2 Chunks). */
    fun packGlb(json: JsonObject, bin: ByteArray): ByteArray {
        val jsonBytes = json.toString().toByteArray(Charsets.UTF_8)
        val jsonPadded = padJson(jsonBytes)
        val binPadded = if (bin.isEmpty()) ByteArray(0) else padTo4Array(bin)
        val hasBin = bin.isNotEmpty()

        val total = 12 + 8 + jsonPadded.size + if (hasBin) 8 + binPadded.size else 0
        val buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)

        buffer.putInt(GLB_MAGIC)
        buffer.putInt(2)          // glTF-Version
        buffer.putInt(total)
        buffer.putInt(jsonPadded.size)
        buffer.putInt(CHUNK_TYPE_JSON)
        buffer.put(jsonPadded)
        if (hasBin) {
            buffer.putInt(binPadded.size)
            buffer.putInt(CHUNK_TYPE_BIN)
            buffer.put(binPadded)
        }
        return buffer.array()
    }

    /** JSON-Chunk mit Leerzeichen (0x20) auf 4-Byte-Grenze auffüllen (Spec). */
    private fun padJson(bytes: ByteArray): ByteArray {
        val paddedSize = ((bytes.size + 3) / 4) * 4
        if (paddedSize == bytes.size) return bytes
        return bytes.copyOf(paddedSize).also { arr ->
            for (i in bytes.size until paddedSize) arr[i] = ' '.code.toByte()
        }
    }

    private fun padTo4Array(bytes: ByteArray): ByteArray {
        val paddedSize = max(0, ((bytes.size + 3) / 4) * 4)
        if (paddedSize == bytes.size) return bytes
        return bytes.copyOf(paddedSize)
    }

    private const val ARRAY_BUFFER = 34962
    private const val ELEMENT_ARRAY_BUFFER = 34963

    /**
     * Parst die Payload von hooks.js (JSON, siehe bridge-Export im Skript)
     * und baut daraus ein GLB. Gibt null zurück, wenn die Payload
     * unvollständig oder ungültig ist.
     */
    /**
     * Ergebnis eines Payloads: die GLB und was beim Zusammenfuehren
     * aufgefallen ist.
     *
     * [droppedTriangles] und [meshCount] sind keine Zierde: Ein Export, bei
     * dem Dreiecke weggefallen sind, ist nicht dasselbe wie einer, bei dem
     * alles da ist — und der Nutzer soll das erfahren, statt eine still
     * lueckenhafte Datei zu bekommen.
     */
    data class HookResult(
        val glb: ByteArray,
        val meshCount: Int = 1,
        val droppedTriangles: Int = 0,
        /**
         * Kapitel 111: Dreiecke, deren Indizes auf keinen Vertex zeigten und
         * die deshalb entfernt wurden. Getrennt von [droppedTriangles]: Das
         * zaehlt, was der Recorder schon weggeworfen hat — hier ist es erst
         * beim Bauen aufgefallen.
         */
        val invalidIndexTriangles: Int = 0,
        /**
         * Kapitel 127: Linien-Paare, die auf einen Vertex zeigten, den es
         * nicht gibt, und deshalb entfernt wurden.
         *
         * Eigene Zahl: [invalidIndexTriangles] betrifft Dreiecke, und die
         * Meldung dazu spricht von Flaechen. Ein Drahtgitter, dem Linien
         * fehlen, ist ein anderer Befund.
         */
        val invalidIndexLines: Int = 0,
        /**
         * Zeichenaufrufe, die dieselben Dreiecke noch einmal beschreiben
         * (Kapitel 98).
         *
         * Ein Schattenpass zeichnet jedes Mesh ein zweites Mal: gleicher
         * Positionspuffer, gleiche Modellmatrix, gleicher Indexpuffer,
         * gleiche Laenge — nur der Shader ist ein anderer. Der Recorder
         * fasst solche Aufrufe als Materialgruppen eines Meshes zusammen und
         * haengt die Indizes doppelt an. Gemessen: ein Dreieck, dreimal
         * gezeichnet, ergab `indices [0,1,2,0,1,2,0,1,2]` bei drei
         * Vertices — drei deckungsgleiche Flaechen, Z-Fighting und dreifache
         * Groesse.
         */
        val repeatedDraws: Int = 0,
        /**
         * Zeichenaufrufe, die wegen `MAX_DRAW_CALLS` nicht aufgezeichnet
         * wurden. Jeder entspricht einem Mesh, das in der Datei fehlt.
         *
         * Der Befund: Der Wert wurde im Skript gesetzt, aber nie
         * uebertragen — ein Export mit 256 statt 300 Meshes sah aus wie ein
         * vollstaendiger. Jetzt steht die Zahl im Payload und wird gemeldet.
         */
        val skippedDraws: Int = 0,
        /**
         * Gezeichnete Linien und Punkte, die nicht zu Dreiecken wurden.
         *
         * Der Befund: `appendTriangles` zaehlte sie in einen Zaehler, der
         * den Payload nie erreichte. Ein Liniennetz exportierte als leere
         * Datei, ohne dass jemand erfuhr, warum. Jetzt steht die Zahl im
         * Payload und wird gemeldet.
         */
        val skippedPrimitives: Int = 0,
        /**
         * Bytes, die die Groessengrenze der Aufzeichnung nicht mehr
         * durchgelassen hat (0 = alles aufgezeichnet).
         *
         * Der Befund: `oversize` wurde nur gemeldet, wenn gar kein Puffer
         * durchkam. Bei teilweiser Ueberschreitung entstand ein Modell mit
         * fehlenden Bauteilen, das wie ein vollstaendiges aussah —
         * gemessen: erster Puffer gezeichnet, zweiter mit 25 MB
         * verworfen, Status 'payload-sent', keine Meldung.
         */
        val droppedBytes: Long = 0L,
        /**
         * Puffer, die die Anzahlgrenze (64) nicht mehr durchgelassen hat.
         *
         * Der Befund: Bei `recorded.length >= MAX_BUFFERS` machte das Skript
         * nur `return` — der Puffer verschwand ohne Spur, `droppedBytes`
         * blieb 0. Gemessen: 70 Puffer angelegt, der gezeichnete war der
         * 70.; er fehlte im Export, und keine Zahl nannte ihn. Seit dem Fix
         * zaehlt das Skript die Bytes — aber 216 Byte in einer MB-Meldung
         * ("Rund 1 MB, Grenze 24 MB") beschreiben den Fall falsch. Die Zahl
         * der fehlenden Puffer ist die Aussage.
         */
        val droppedBuffers: Int = 0,
        /**
         * Bytes, die an der ANZAHL-Grenze (64 Puffer) verloren gingen
         * (Kapitel 100).
         *
         * Der Befund: Das Skript addierte sie zu [droppedBytes]. Das Feld
         * speist aber die Meldung "Rund N MB Geometrie passten nicht in einen
         * Durchgang (Grenze 24 MB)" — eine Ursache, die bei der Anzahlgrenze
         * nie gegriffen hat. Gemessen: 200 Puffer mit je 400 Byte ergaben
         * `droppedBuffers 138` und "Rund 1 MB" fuer 54 KB.
         */
        val countLimitBytes: Int = 0,
        /**
         * Attribute (UVs, Normalen, Farben, Tangenten), die im Puffer lagen,
         * aber nicht in die GLB kamen.
         *
         * Der Befund: Die Regel „nur wenn JEDE Einheit das Attribut hat"
         * ist richtig — eine halb gefuellte UV-Ebene setzt die fehlenden
         * Einheiten auf (0,0), also auf die falsche Texturstelle. Sie
         * arbeitete aber still: Gemessen an einer Einheit aus mehreren
         * Zeichenaufrufen mit je eigenem UV-Puffer (sechs Vertices, zwei
         * UV-Dreiergruppen) kamen die UVs nicht an, und alle acht
         * Verlustfelder standen auf 0. Ein Modell mit Textur kommt dann
         * ohne Texturkoordinaten an, und niemand sagt warum.
         */
        val droppedAttributes: Int = 0,
        /**
         * Wie viele verschiedene ATTRIBUTARTEN verworfen wurden (Kapitel 95).
         *
         * [droppedAttributes] zaehlt Vorkommnisse, dieser Wert die Arten.
         * Der Meldungstext nennt Arten ("Texturkoordinaten, Normalen oder
         * Farben") und griff darum auf die falsche Zahl zu: Zwei Einheiten
         * mit je einer kaputten Normale ergaben 2 und damit "zwei Arten von
         * Zusatzangaben", obwohl es eine Art war.
         *
         * 0, wenn der Recorder das Feld nicht mitgeschickt hat (aeltere
         * Payloads) — dann greift die Meldung auf [droppedAttributes]
         * zurueck, statt "0 Arten" zu behaupten.
         */
        val droppedAttributeKinds: Int = 0,
        /**
         * Skinning-Attribute (JOINTS_0/WEIGHTS_0), die im Puffer lagen und
         * nicht ins GLB kamen.
         *
         * Eigene Zahl, weil die Ursache eine andere ist: Dort fehlte ein
         * Attribut fuer einen Teil der Bauteile, hier wird es absichtlich
         * verworfen — ein GLB ohne Skelett kann damit nichts anfangen, und
         * als Vertexfarbe geschrieben war es falsch (Kapitel 85). Die
         * gemeinsame Meldung sagte dazu "Texturkoordinaten, Normalen oder
         * Farben" und beschrieb damit etwas, das nicht stimmte (Kapitel 86).
         */
        val skinningDropped: Int = 0,
        /**
         * Kapitel 112: Normalen, die nicht die Laenge 1 hatten und beim
         * Export normiert wurden. Sie beschreiben dieselbe Richtung, nur
         * nicht genau — kein Verlust, aber ein Hinweis auf die Quelle.
         */
        val skewedNormals: Int = 0,
        /**
         * Kapitel 112: Nullvektoren als Normale. Sie haben KEINE Richtung;
         * normieren laesst sich da nichts. Die Flaechen werden flach oder
         * schwarz beleuchtet — das ist der eine Normalenfehler, der nicht
         * reparierbar ist.
         */
        val zeroNormals: Int = 0,
        /**
         * Kapitel 114: Farbkomponenten ausserhalb [0,1], die begrenzt
         * wurden. glTF verlangt den Bereich; ein Wert wie 255 (unkonvertierte
         * Byte-Farbe) oder 2.5 (HDR) ist sonst formal ungueltig.
         */
        val clampedColors: Int = 0,
        /**
         * Attributwerte (Positionen, Normalen, UVs, Tangenten, Farben), die
         * als Zahl nicht lesbar waren (NaN, Infinity oder gar nichts) und
         * durch 0 ersetzt werden mussten.
         *
         * Eigene Zahl, weil die Ursache eine andere ist als bei allen
         * Verlustfeldern davor: Hier ist nichts weggefallen, es war schon
         * vorher kaputt — im Puffer stand eine Zahl, die keine ist.
         * Gemessen (Kapitel 91): Ein Vertex mit NaN landete im Ursprung,
         * ohne Meldung.
         *
         * Der erste Anlauf vergass das `val` — Kotlin meldet das erst beim
         * Bauen, und der Klammerpruefer sieht es nicht (Kapitel 92).
         *
         * Der Name war zuerst `nonFinitePositions`, weil nur die Positionen
         * gezaehlt wurden. Seit Kapitel 94 zaehlen alle Attribute mit — ein
         * Feldname, der nur eines von fuenf nennt, ist irrefuehrend.
         */
        val nonFiniteValues: Int = 0,
        /**
         * Gezeichnete Instanzen, die NICHT als eigene Kopien im GLB stehen.
         *
         * Der Befund: Das Skript zaehlte `instanceDraws` und
         * `instanceCount` in den Payload — gelesen hat sie niemand. Ein
         * instanzierter Zeichenaufruf mit 2 Instanzen ergab ein GLB mit
         * einem Dreieck: Die zweite Kopie fehlte, ohne Meldung.
         *
         * Warum nicht einfach verdoppeln: Wie der Vertex-Shader ein
         * Instanz-Attribut verwendet (Verschiebung? Farbe? Matrix?) steht
         * im Shader, und den liest niemand. Aus einem VEC3-Attribut eine
         * Translation zu *raten* waere schlimmer als der Verlust: Es
         * entstehen Kopien an falschen Stellen, die wie echte aussehen.
         * Deshalb wird der Verlust gemeldet, nicht erfunden.
         */
        val instanceCount: Int = 0,
        /**
         * Gezeichnete Instanzen, die nicht mehr in [instanceCount] passten
         * (Kapitel 99).
         *
         * Der Befund: `MAX_INSTANCES` = 512 stand mit dem Kommentar da, es
         * schuetze vor "sehr viel mehr Puffern, eine Matrix je Instanz". Das
         * stimmt nicht — je Instanz wird nichts angelegt. Das Limit deckelt
         * eine MELDUNG: 1000 gezeichnete Instanzen wurden als 512 gemeldet,
         * die uebrigen 488 still verschluckt. Gemessen: ein Aufruf mit 1000
         * Instanzen und einer mit 5 ergaben `instanceCount` 517 bei 1005
         * gezeichneten Kopien.
         */
        val instanceOverflow: Int = 0,
        /**
         * Wie viele Zeichenaufrufe instanziiert waren (Kapitel 99).
         *
         * Der Befund: Das Skript schrieb `instanceDraws` seit Runde 53 in
         * jeden Payload; gelesen hat es niemand. Solange die Meldung die
         * Summe der Instanzen nannte, fiel das nicht auf. Mit der richtigen
         * Einheit (Zusatzkopien = gezeichnet minus gespeichert) braucht man
         * beide Zahlen: Ohne diese hier waere "1 Aufruf mit 3 Instanzen"
         * von "3 Aufrufe mit je 1" nicht zu unterscheiden.
         */
        val instanceDraws: Int = 0,
        /**
         * Vollbild-Quads, die als Blit-Schritt erkannt und verworfen wurden.
         *
         * Der Befund: Der Filter lief im Skript, der Zaehler erreichte aber
         * weder Payload noch Oberflaeche. Nach der Maximalfidelity-Vorgabe
         * darf kein Filter still arbeiten — wer ein flaches Modell mit vier
         * Vertices in [-1,1] exportiert, soll wissen, dass es als
         * Blit-Quad eingeordnet wurde.
         */
        val filteredQuads: Int = 0,
        /**
         * Die Textur liess sich nicht lesen, weil das Canvas durch eine
         * fremde Quelle gesperrt war (CORS). Das ist eine harte Grenze des
         * Browsers, keine Luecke bei uns — aber der Nutzer soll sie sehen.
         */
        val textureBlocked: Boolean = false,
        /**
         * Komprimierte Textur-Uploads (ETC2, ASTC, S3TC).
         *
         * Der Befund: `compressedTexImage2D` war gar nicht angehaengt, und
         * die Dokumentation behauptete, solche Uploads wuerden ueber
         * `textureBlocked` gemeldet. Gemessen: der Hook existierte nicht,
         * der Zaehler blieb leer, ein Viewer mit ASTC-Texturen lieferte ein
         * Modell ohne Textur und ohne Grund.
         *
         * Dekodiert wird nicht: Die Bytes sind GPU-Kompression, ein Dekoder
         * waere eine eigene Bibliothek (gegen die Leitplanke "keine
         * externen Abhaengigkeiten"). glTF kennt diese Formate nicht; Basis
         * Universal (KHR_texture_basisu) ist ein anderes Format.
         */
        val compressedTextures: Int = 0
    )

    fun fromHookPayload(payloadJson: String, pageUrl: String): ByteArray? =
        fromHookPayloadDetailed(payloadJson, pageUrl)?.glb

    fun fromHookPayloadDetailed(payloadJson: String, pageUrl: String): HookResult? {
        return try {
            val root = kotlinx.serialization.json.Json
                .parseToJsonElement(payloadJson) as? JsonObject ?: return null

            val version = (root["v"] as? JsonPrimitive)?.content?.toIntOrNull() ?: PAYLOAD_VERSION
            if (version > PAYLOAD_VERSION) return null

            // Der Zaehler entsteht VOR dem ersten Parsen: Sonst muesste ich
            // die Positionen ein zweites Mal lesen, nur um sie zu zaehlen
            // (der Fehler aus Kapitel 91).
            val unbrauchbar = IntArray(1)
            val positions = parseFloatArray(root["positions"], unbrauchbar, 0)
                ?: return null
            // Eine Linie braucht sechs Zahlen (zwei Vertices), ein Dreieck
            // neun. Die Untergrenze richtet sich nach dem Inhalt.
            val hasLines = (parseIntArray(root["lines"])?.size ?: 0) >= 2
            val minPositions = if (hasLines) 6 else 9
            if (positions.size < minPositions) return null

            val name = (root["name"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                ?: "Extracted"

            // Der Befund (Kapitel 91): Ein Vertex mit NaN oder Infinity kam
            // als `null` an — JSON kennt keine der beiden Zahlen, und
            // `JSON.stringify` macht daraus still `null`. Der Parser machte
            // daraus 0.0. Gemessen: [0,0,0, 1,0,0, NaN,1,0] ergab
            // [0,0,0, 1,0,0, 0,0,0] — der Vertex liegt danach im Ursprung
            // statt an seiner Stelle, das Dreieck ist verbogen, und es gab
            // keine Meldung. Bei lauter NaN kollabiert das Modell zu einem
            // Punkt, und isValid() sagt weiterhin "gueltig".
            // Nur EINMAL parsen: Das Ergebnis oben gilt fuer Geometrie UND
            // Zaehler. Ein zweiter Lesevorgang koennte einen anderen Zaehler
            // ergeben, wenn sich das Feld dazwischen aendert — und
            // `?: positions` haette den Fehler verdeckt statt ihn zu zeigen
            // (Kapitel 91).
            val geometry = Geometry(
                positions = positions,
                // Kapitel 94: Auch die uebrigen Attribute zaehlen mit. Ein
                // NaN in einer Normale oder UV war im Parser genauso still
                // wie in den Positionen — der Recorder verwirft solche
                // Ebenen inzwischen (Kapitel 93), aber der Parser ist die
                // zweite Tuer: Ein Payload aus einem aelteren Lauf oder von
                // Hand kaeme sonst weiterhin als 0.0 durch.
                normals = parseFloatArray(root["normals"], unbrauchbar, 0),
                uvs = parseFloatArray(root["uvs"], unbrauchbar, 0),
                uvs2 = parseFloatArray(root["uvs2"], unbrauchbar, 0),
                tangents = parseFloatArray(root["tangents"], unbrauchbar, 0),
                colors = parseFloatArray(root["colors"], unbrauchbar, 0),
                indices = parseIntArray(root["indices"]),
                lines = parseIntArray(root["lines"]),
                name = name,
                baseColorFactor = parseFloatArray(root["baseColorFactor"]),
                doubleSided = (root["doubleSided"] as? JsonPrimitive)?.content?.toBoolean() ?: true,
                imageBytes = (root["imageBase64"] as? JsonPrimitive)?.content?.let {
                    java.util.Base64.getDecoder().decode(it)
                },
                imageMimeType = (root["imageMime"] as? JsonPrimitive)?.content
            )
            // Kapitel 111: Ein Index, der auf keinen Vertex zeigt, macht die
            // Datei ungueltig. Vorher ging er ungeprueft durch, weil nur die
            // Laenge der Listen geprueft wurde.
            //
            // Die betroffenen DREIECKE fallen weg, nicht der ganze Export:
            // Ein einzelner kaputter Index in einem Modell mit 50000
            // Dreiecken wuerde sonst alles verwerfen. Ein Dreieck mit einem
            // ungueltigen Index ist nicht darstellbar — halb gezeichnet waere
            // es eine Flaeche, die nie existierte.
            // Kapitel 114: Farben auf [0,1] begrenzen, BEVOR gebaut wird.
            val verletzteFarben = clampColors(geometry.colors)
            val kaputteDreiecke = invalidIndexTriangles(geometry)
            val bereinigtIndizes = if (kaputteDreiecke > 0) {
                dropInvalidIndexTriangles(geometry)
            } else {
                geometry.indices
            }
            // Kapitel 127: Die Linien-Indizes brauchen dieselbe Pruefung.
            // Sie gingen ungeprueft in die Datei (ACCESSOR_INDEX_OOB).
            val kaputteLinienPaare = invalidLinePairs(geometry.lines, geometry.vertexCount)
            val bereinigtLinien = dropInvalidLinePairs(geometry.lines, geometry.vertexCount)
            val bereinigt = geometry.copy(
                indices = bereinigtIndizes,
                lines = bereinigtLinien ?: geometry.lines
            )
            val glb = build(bereinigt)
            HookResult(
                glb = glb,
                meshCount = (root["meshCount"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 1,
                droppedTriangles = (root["droppedTriangles"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                invalidIndexTriangles = kaputteDreiecke,
                invalidIndexLines = kaputteLinienPaare,
                clampedColors = verletzteFarben,
                repeatedDraws = (root["repeatedDraws"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                skippedDraws = (root["skippedDraws"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                skippedPrimitives = (root["skippedPrimitives"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                droppedBytes = (root["droppedBytes"] as? JsonPrimitive)?.content
                    ?.toLongOrNull() ?: 0L,
                droppedBuffers = (root["droppedBuffers"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                countLimitBytes = (root["countLimitBytes"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                droppedAttributes = (root["droppedAttributes"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                droppedAttributeKinds = (root["droppedAttributeKinds"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                skinningDropped = (root["skinningDropped"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                skewedNormals = (root["skewedNormals"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                zeroNormals = (root["zeroNormals"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                nonFiniteValues = unbrauchbar[0],
                instanceCount = (root["instanceCount"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                instanceOverflow = (root["instanceOverflow"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                instanceDraws = (root["instanceDraws"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                filteredQuads = (root["filteredQuads"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0,
                textureBlocked = (root["textureBlocked"] as? JsonPrimitive)?.content
                    ?.toBoolean() ?: false,
                compressedTextures = (root["compressedTextures"] as? JsonPrimitive)?.content
                    ?.toIntOrNull() ?: 0
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Liest ein Zahlenfeld aus dem Payload.
     *
     * Der Befund (Kapitel 91): Ein Vertex mit NaN oder Infinity in der
     * Position kam als `null` an — JSON kennt keine der beiden Zahlen, und
     * `JSON.stringify` macht daraus still `null`. Hier wurde daraus `0.0`.
     * Gemessen: `[0,0,0, 1,0,0, NaN,1,0]` ergab `[0,0,0, 1,0,0, 0,0,0]` —
     * der Vertex liegt danach im Ursprung statt an seiner Stelle, das
     * Dreieck ist verbogen, und es gibt keine Meldung. Bei `Infinity` ist
     * es dasselbe, bei lauter NaN kollabiert das ganze Modell zu einem
     * Punkt, und `isValid()` sagt weiterhin „gueltig".
     *
     * Deshalb wird die Zahl der unbrauchbaren Werte zurueckgegeben. `null`
     * im Feld heisst „nicht lesbar" und ist etwas anderes als eine 0 —
     * Letzteres ist ein gueltiger Koordinatenwert.
     */
    private fun parseFloatArray(
        element: kotlinx.serialization.json.JsonElement?,
        nonFinite: IntArray? = null,
        slot: Int = 0
    ): FloatArray? {
        val array = element as? JsonArray ?: return null
        val out = FloatArray(array.size)
        var kaputt = 0
        array.forEachIndexed { i, el ->
            // `null` (aus NaN/Infinity) liefert `null`, nicht 0.
            val wert = (el as? JsonPrimitive)?.content?.toFloatOrNull()
            if (wert == null || !wert.isFinite()) {
                kaputt++
                out[i] = 0f
            } else {
                out[i] = wert
            }
        }
        // ADDIEREN, nicht setzen. Alle Aufrufer teilen sich denselben Slot;
        // mit `=` gewann das zuletzt gelesene Attribut, und ein NaN in einer
        // Normale verschwand wieder, sobald die Farben sauber waren. Der
        // Test `unbrauchbare Werte in mehreren Attributen ...` hat genau
        // das gefunden (3 erwartet, 2 bekommen).
        if (nonFinite != null) nonFinite[slot] += kaputt
        return out
    }

    private fun parseIntArray(element: kotlinx.serialization.json.JsonElement?): IntArray? {
        val array = element as? JsonArray ?: return null
        val out = IntArray(array.size)
        array.forEachIndexed { i, el ->
            out[i] = (el as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
        }
        return out
    }
}
