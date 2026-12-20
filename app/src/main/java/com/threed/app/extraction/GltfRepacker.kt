package com.threed.app.extraction

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Packt eine glTF-JSON mit ihren Geschwisterdateien zu einem GLB zusammen.
 *
 * Der Befund: Eine Seite liefert haeufig `scene.gltf` **neben** `scene.bin`
 * und Texturen. Die App lud nur die JSON — danach stand ein Eintrag in der
 * Bibliothek, dessen Vorschau scheitert und dessen Export in jedem Programm
 * unbrauchbar ist, weil die Geschwisterdateien fehlen. Ohne Hinweis.
 *
 * Der entscheidende Punkt: **Man muss die Binaerdaten nicht verstehen, um
 * sie umzupacken.** Nach glTF 2.0 ist ein Buffer nur ein Blob, auf den
 * `bufferViews` mit `byteOffset` zeigen. Legt man mehrere Buffer hintereinander
 * in einen gemeinsamen Block und verschiebt alle BufferView-Offsets der
 * hinteren Buffer um die jeweilige Startposition, bleibt die Bedeutung
 * erhalten — unabhaengig davon, was in den Bytes steht (Geometrie,
 * Animationen, Skins, Morph-Targets).
 *
 * Die Kette bleibt dabei intakt: Ein Accessor zeigt auf einen bufferView,
 * ein bufferView auf Buffer 0 mit verschobenem Offset, und Animations-Sampler
 * zeigen auf Accessors. Nichts davon muss umgeschrieben werden.
 */
object GltfRepacker {

    /** Groesster Buffer, den wir im Speicher zusammenfuehren. */
    const val MAX_BUFFER_BYTES = 96L * 1024 * 1024

    sealed class Result {
        /** Umgepackt: [glb] ist das fertige GLB. */
        data class Repacked(
            val glb: ByteArray,
            val embeddedBuffers: Int,
            val embeddedImages: Int
        ) : Result()

        /**
         * Nicht moeglich, weil Dateien fehlen. [missing] nennt sie, damit die
         * App ehrlich melden kann, was gebraucht wuerde.
         */
        data class MissingFiles(val missing: List<String>) : Result()

        /** Geht nicht (zu gross, ungueltig). [reason] ist Klartext. */
        data class Failed(val reason: String) : Result()
    }

    /**
     * Packt um.
     *
     * @param root geparste glTF-JSON
     * @param readFile liefert den Inhalt einer referenzierten Datei oder null.
     *        Der Aufrufer entscheidet, woher sie kommt (Netz, Zwischenspeicher)
     *        — diese Klasse kennt kein Android und ist damit testbar.
     */
    fun repack(
        root: JsonObject,
        readFile: (String) -> ByteArray?,
        maxTotalBytes: Long = MAX_BUFFER_BYTES
    ): Result {
        require(maxTotalBytes >= 0) { "maxTotalBytes must not be negative" }
        val bufferObjects = root.arrayOrNull("buffers")?.mapNotNull { it as? JsonObject }
            ?: emptyList()
        val imageObjects = root.arrayOrNull("images")?.mapNotNull { it as? JsonObject }
            ?: emptyList()
        val views = root.arrayOrNull("bufferViews")?.mapNotNull { it as? JsonObject }
            ?: emptyList()

        if (bufferObjects.isEmpty()) {
            return Result.Failed("glTF ohne Buffer")
        }

        // --- 1. Externe Dateien laden ---
        val missing = mutableListOf<String>()
        val bufferBytes = mutableListOf<ByteArray>()
        var total = 0L

        bufferObjects.forEach { buffer ->
            val uri = uriOf(buffer)
            val bytes = when {
                uri.isEmpty() -> ByteArray(0)
                GltfReferences.kindOf(uri) == GltfReferences.Kind.EMBEDDED ->
                    decodeDataUri(uri) ?: return Result.Failed("Eingebettete Daten sind unlesbar")

                else -> readFile(uri) ?: run {
                    missing += uri
                    ByteArray(0)
                }
            }
            total += bytes.size
            if (total > maxTotalBytes) {
                return Result.Failed("Zusammen mehr als ${maxTotalBytes / (1024 * 1024)} MB")
            }
            bufferBytes += bytes
        }

        val imageBytes = LinkedHashMap<Int, ByteArray>()
        imageObjects.forEachIndexed { index, image ->
            if (image["bufferView"] != null) return@forEachIndexed
            val uri = uriOf(image)
            if (uri.isEmpty() || GltfReferences.kindOf(uri) == GltfReferences.Kind.EMBEDDED) {
                return@forEachIndexed
            }
            val bytes = readFile(uri)
            if (bytes == null) {
                missing += uri
            } else {
                total += bytes.size
                if (total > maxTotalBytes) {
                    return Result.Failed("Zusammen mehr als ${maxTotalBytes / (1024 * 1024)} MB")
                }
                imageBytes[index] = bytes
            }
        }

        if (missing.isNotEmpty()) return Result.MissingFiles(missing.distinct().sorted())

        // --- 2. Buffer hintereinander legen ---
        val starts = IntArray(bufferObjects.size)
        var pos = 0
        bufferBytes.forEachIndexed { index, bytes ->
            starts[index] = pos
            pos += paddedSize(bytes.size)
        }
        val merged = ByteArray(pos)
        bufferBytes.forEachIndexed { index, bytes ->
            System.arraycopy(bytes, 0, merged, starts[index], bytes.size)
        }

        // --- 3. BufferViews auf Buffer 0 und die neuen Offsets schieben ---
        val newViews = mutableListOf<JsonObject>()
        views.forEach { view ->
            val bufferIndex = (view["buffer"] as? JsonPrimitive)?.intOrNull ?: 0
            val offset = (view["byteOffset"] as? JsonPrimitive)?.longOrNull ?: 0L
            val shift = starts.getOrElse(bufferIndex) { 0 }
            newViews += buildJsonObject {
                view.forEach { (key, value) ->
                    when (key) {
                        "buffer" -> put("buffer", 0)
                        "byteOffset" -> put("byteOffset", shift + offset)
                        else -> put(key, value)
                    }
                }
                if (view["byteOffset"] == null) put("byteOffset", shift.toLong())
            }
        }

        // --- 4. Bilder als eigene BufferViews anhaengen ---
        val imageViewIndex = HashMap<Int, Int>()
        var writePos = merged.size
        val mergedWithImages = if (imageBytes.isEmpty()) {
            merged
        } else {
            val extra = ByteArray(imageBytes.values.sumOf { paddedSize(it.size) })
            var cursor = writePos
            imageBytes.forEach { (imageIndex, bytes) ->
                imageViewIndex[imageIndex] = newViews.size
                newViews += buildJsonObject {
                    put("buffer", 0)
                    put("byteOffset", cursor.toLong())
                    put("byteLength", bytes.size)
                }
                System.arraycopy(bytes, 0, extra, cursor - writePos, bytes.size)
                cursor += paddedSize(bytes.size)
            }
            writePos = cursor
            merged + extra
        }

        // --- 5. JSON neu aufbauen ---
        val newRoot = buildJsonObject {
            root.forEach { (key, value) ->
                if (key !in REPLACED) put(key, value)
            }
            putJsonArray("buffers") {
                add(buildJsonObject { put("byteLength", mergedWithImages.size) })
            }
            putJsonArray("bufferViews") { newViews.forEach { add(it) } }
            if (imageViewIndex.isNotEmpty()) {
                putJsonArray("images") {
                    imageObjects.forEachIndexed { index, image ->
                        val viewIndex = imageViewIndex[index]
                        if (viewIndex == null) {
                            add(image)
                        } else {
                            add(
                                buildJsonObject {
                                    image.forEach { (k, v) -> if (k != "uri") put(k, v) }
                                    put("bufferView", viewIndex)
                                    if (image["mimeType"] == null) {
                                        put("mimeType", guessMime(uriOf(image)))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        return Result.Repacked(
            glb = GlbBuilder.packGlb(newRoot, mergedWithImages),
            embeddedBuffers = bufferObjects.count {
                uriOf(it).isNotEmpty() &&
                    GltfReferences.kindOf(uriOf(it)) != GltfReferences.Kind.EMBEDDED
            },
            embeddedImages = imageBytes.size
        )
    }

    private fun uriOf(obj: JsonObject): String =
        (obj["uri"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun guessMime(uri: String): String {
        val lower = uri.lowercase()
        return when {
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".ktx2") -> "image/ktx2"
            else -> "image/png"
        }
    }

    /**
     * `data:…;base64,…` dekodieren.
     *
     * Bewusst `java.util.Base64` statt `android.util.Base64`: Die Einheit
     * bleibt damit ohne Android testbar. Verfuegbar ab API 26 (minSdk).
     */
    fun decodeDataUri(uri: String): ByteArray? {
        val comma = uri.indexOf(',')
        if (comma < 0) return null
        if (!uri.substring(0, comma).contains("base64", ignoreCase = true)) return null
        return try {
            java.util.Base64.getDecoder().decode(uri.substring(comma + 1))
        } catch (_: Exception) {
            null
        }
    }

    private fun paddedSize(size: Int): Int = ((size + 3) / 4) * 4

    private val REPLACED = setOf("buffers", "bufferViews", "images")

    private fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray
}
