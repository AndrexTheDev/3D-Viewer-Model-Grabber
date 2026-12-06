package com.threed.app.extraction

import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reiner Kotlin-GLB-Parser (keine native Abhängigkeit).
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
    private const val CHUNK_TYPE_BIN = 0x004E4942

    data class Stats(
        val vertexCount: Long? = null,
        val triangleCount: Long? = null,
        val meshCount: Int? = null,
        val nodeCount: Int? = null,
        val materialCount: Int? = null,
        val textureCount: Int? = null,
        val animationCount: Int? = null,
        val hasSkins: Boolean = false,
        val hasMorphTargets: Boolean = false,
        val compression: String = "none",
        val generator: String? = null,
        val copyright: String? = null,
        val extensionsUsed: List<String>? = null
    )

    fun parse(file: File): Stats {
        return try {
            val bytes = file.readBytes()
            parse(bytes)
        } catch (e: Exception) {
            Stats()
        }
    }

    fun parse(bytes: ByteArray): Stats {
        if (bytes.size < 20) return Stats()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val magic = buffer.getInt(0)
        if (magic != GLB_MAGIC) return Stats()

        val jsonChunkLength = buffer.getInt(12)
        val jsonChunkType = buffer.getInt(16)
        if (jsonChunkType != CHUNK_TYPE_JSON) return Stats()

        val jsonStart = 20
        val jsonEnd = minOf(jsonStart + jsonChunkLength, bytes.size)
        val jsonText = String(bytes, jsonStart, jsonEnd - jsonStart, Charsets.UTF_8)
        val root = JSONObject(jsonText)

        return extractStats(root)
    }

    private fun extractStats(root: JSONObject): Stats {
        val accessors = root.optJSONArray("accessors")
        val meshes = root.optJSONArray("meshes")
        val nodes = root.optJSONArray("nodes")
        val materials = root.optJSONArray("materials")
        val textures = root.optJSONArray("textures")
        val animations = root.optJSONArray("animations")
        val skins = root.optJSONArray("skins")
        val asset = root.optJSONObject("asset")
        val extensionsUsed = root.optJSONArray("extensionsUsed")

        // Vertex-/Triangle-Zahl aus POSITION-Accessors + Index-Accessors
        var vertices = 0L
        var triangles = 0L
        var hasMorph = false

        if (meshes != null) {
            for (m in 0 until meshes.length()) {
                val primitives = meshes.optJSONObject(m)?.optJSONArray("primitives") ?: continue
                for (p in 0 until primitives.length()) {
                    val prim = primitives.optJSONObject(p) ?: continue
                    val attributes = prim.optJSONObject("attributes")
                    val positionIdx = attributes?.optInt("POSITION", -1) ?: -1
                    if (positionIdx >= 0 && accessors != null) {
                        vertices += accessors.optJSONObject(positionIdx)?.optLong("count", 0) ?: 0
                    }
                    val indicesIdx = prim.optInt("indices", -1)
                    if (indicesIdx >= 0 && accessors != null) {
                        val indexCount = accessors.optJSONObject(indicesIdx)?.optLong("count", 0) ?: 0
                        triangles += indexCount / 3
                    } else if (positionIdx >= 0 && accessors != null) {
                        // Nicht-indiziert: Vertices / 3
                        val count = accessors.optJSONObject(positionIdx)?.optLong("count", 0) ?: 0
                        triangles += count / 3
                    }
                    if (prim.has("targets")) hasMorph = true
                }
            }
        }

        // Kompression erkennen
        val extList = mutableListOf<String>()
        if (extensionsUsed != null) {
            for (i in 0 until extensionsUsed.length()) {
                extList.add(extensionsUsed.optString(i))
            }
        }
        val compression = when {
            extList.any { it.contains("draco", ignoreCase = true) } -> "draco"
            extList.any { it.contains("meshopt", ignoreCase = true) } -> "meshopt"
            extList.any { it.contains("basis", ignoreCase = true) } -> "ktx2"
            else -> "none"
        }

        return Stats(
            vertexCount = vertices.takeIf { it > 0 },
            triangleCount = triangles.takeIf { it > 0 },
            meshCount = meshes?.length(),
            nodeCount = nodes?.length(),
            materialCount = materials?.length(),
            textureCount = textures?.length(),
            animationCount = animations?.length(),
            hasSkins = (skins?.length() ?: 0) > 0,
            hasMorphTargets = hasMorph,
            compression = compression,
            generator = asset?.optString("generator")?.takeIf { it.isNotBlank() },
            copyright = asset?.optString("copyright")?.takeIf { it.isNotBlank() },
            extensionsUsed = extList.takeIf { it.isNotEmpty() }
        )
    }
}
