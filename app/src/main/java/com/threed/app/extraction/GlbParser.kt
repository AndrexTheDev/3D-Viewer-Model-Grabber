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
        val hasLights: Boolean = false,
        val compression: String = "none",
        val generator: String? = null,
        val generatorVersion: String? = null,
        val copyright: String? = null,
        val extensionsUsed: List<String>? = null,
        val extensionsRequired: List<String>? = null
    ) {
        val isEmpty: Boolean get() = meshCount == null && nodeCount == null
    }

    fun parse(file: File): Stats = try {
        parse(file.readBytes())
    } catch (_: Exception) {
        Stats()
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
        var hasMorph = false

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

                if (positionCount != null) vertices += positionCount

                val indicesIdx = prim.longOrNull("indices")?.toInt() ?: -1
                val indexCount = accessors
                    ?.getOrNull(indicesIdx)
                    ?.let { (it as? JsonObject)?.longOrNull("count") }

                triangles += when {
                    indexCount != null -> indexCount / 3
                    positionCount != null -> positionCount / 3
                    else -> 0L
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

        val hasLights = usedList.any { it.contains("lights", ignoreCase = true) }

        return Stats(
            vertexCount = vertices.takeIf { it > 0 },
            triangleCount = triangles.takeIf { it > 0 },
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
            hasLights = hasLights,
            compression = compression,
            generator = asset?.stringOrNull("generator"),
            generatorVersion = asset?.stringOrNull("version"),
            copyright = asset?.stringOrNull("copyright"),
            extensionsUsed = usedList.takeIf { it.isNotEmpty() },
            extensionsRequired = requiredList.takeIf { it.isNotEmpty() }
        )
    }

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNullSafe(): String? =
        try {
            if (this is kotlinx.serialization.json.JsonNull) null else content
        } catch (_: Exception) {
            null
        }
}
