package com.threed.app.extraction

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parser ueber den Dateipfad statt ueber ein ByteArray.
 *
 * Der Unterschied ist nicht kosmetisch: Vorher las `parse(file)` die
 * komplette Datei ein, um an den JSON-Chunk zu kommen. Schon bei einer
 * 96-MB-GLB sind das 96 MB Heap fuer einen Chunk, der typischerweise wenige
 * Kilobyte gross ist — der Weg in einen OutOfMemoryError direkt nach dem
 * erfolgreichen Download.
 */
class GlbParserFileTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun glbBytes(
        jsonText: String,
        binSize: Int,
        addPositionBounds: Boolean = true,
        addAssetVersion: Boolean = true,
        declareUsedExtensions: Boolean = true
    ): ByteArray {
        val hasBuffers = jsonText.contains("\"buffers\"")
        val jsonWithBuffer = if (binSize > 0 && !hasBuffers) {
            jsonText.replaceFirst("{", "{\"buffers\":[{\"byteLength\":$binSize}],")
        } else {
            jsonText
        }
        val withAsset = if (addAssetVersion) withAssetVersion(jsonWithBuffer) else jsonWithBuffer
        val withBounds = if (addPositionBounds) withPositionBounds(withAsset) else withAsset
        val fixtureJson = if (declareUsedExtensions) withUsedExtensionDeclarations(withBounds) else withBounds
        val jsonBytes = fixtureJson.toByteArray(Charsets.UTF_8)
        val jsonPadded = ((jsonBytes.size + 3) / 4) * 4
        val hasBin = binSize > 0
        val total = 12 + 8 + jsonPadded + if (hasBin) 8 + binSize else 0
        val buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0x46546C67)
        buffer.putInt(2)
        buffer.putInt(total)
        buffer.putInt(jsonPadded)
        buffer.putInt(0x4E4F534A)
        buffer.put(jsonBytes)
        repeat(jsonPadded - jsonBytes.size) { buffer.put(' '.code.toByte()) }
        if (hasBin) {
            buffer.putInt(binSize)
            buffer.putInt(0x004E4942)
            repeat(binSize) { buffer.put(0) }
        }
        return buffer.array()
    }

    /** Keep synthetic glTF fixtures valid unless a test opts out explicitly. */
    private fun withAssetVersion(jsonText: String): String = try {
        val root = Json.parseToJsonElement(jsonText).jsonObject
        if ("asset" in root) {
            val asset = root["asset"] as? JsonObject ?: return jsonText
            if ("version" in asset) return jsonText
            JsonObject(root.toMutableMap().apply {
                put("asset", JsonObject(asset.toMutableMap().apply {
                    put("version", JsonPrimitive("2.0"))
                }))
            }).toString()
        } else {
            JsonObject(root.toMutableMap().apply {
                put("asset", JsonObject(mapOf("version" to JsonPrimitive("2.0"))))
            }).toString()
        }
    } catch (_: Exception) {
        jsonText
    }

    /** Keep synthetic extension-use declarations consistent unless a test opts out. */
    private fun withUsedExtensionDeclarations(jsonText: String): String = try {
        val root = Json.parseToJsonElement(jsonText).jsonObject
        val extensionNames = linkedSetOf<String>()
        fun collect(element: JsonElement) {
            when (element) {
                is JsonObject -> {
                    (element["extensions"] as? JsonObject)?.keys?.let(extensionNames::addAll)
                    element.values.forEach { child -> collect(child) }
                }
                is JsonArray -> element.forEach { child -> collect(child) }
                else -> Unit
            }
        }
        collect(root)
        if (extensionNames.isEmpty()) return jsonText

        val usedNames = when (val usedElement = root["extensionsUsed"]) {
            null -> mutableListOf()
            is JsonArray -> {
                if (usedElement.isEmpty()) return jsonText
                val values = mutableListOf<String>()
                usedElement.forEach { element ->
                    val primitive = element as? JsonPrimitive ?: return jsonText
                    if (!primitive.isString) return jsonText
                    values += primitive.content
                }
                if (values.toSet().size != values.size) return jsonText
                values
            }
            else -> return jsonText
        }
        extensionNames.forEach { if (it !in usedNames) usedNames += it }
        JsonObject(root.toMutableMap().apply {
            put("extensionsUsed", JsonArray(usedNames.map { JsonPrimitive(it) }))
        }).toString()
    } catch (_: Exception) {
        jsonText
    }

    /** Keep synthetic POSITION fixtures valid unless a test opts out explicitly. */
    private fun withPositionBounds(jsonText: String): String = try {
        val root = Json.parseToJsonElement(jsonText).jsonObject
        val accessors = root["accessors"] as? JsonArray ?: return jsonText
        val meshes = root["meshes"] as? JsonArray ?: return jsonText
        val positionIndices = mutableSetOf<Int>()
        meshes.forEach { meshElement ->
            val primitives = (meshElement as? JsonObject)?.get("primitives") as? JsonArray
                ?: return@forEach
            primitives.forEach primitiveLoop@ { primitiveElement ->
                val attributes = (primitiveElement as? JsonObject)?.get("attributes") as? JsonObject
                    ?: return@primitiveLoop
                val position = attributes["POSITION"] as? JsonPrimitive ?: return@primitiveLoop
                position.intOrNull?.let(positionIndices::add)
            }
        }
        if (positionIndices.isEmpty()) return jsonText
        val updatedAccessors = JsonArray(accessors.mapIndexed { index, element ->
            if (index !in positionIndices) return@mapIndexed element
            val accessor = element as? JsonObject ?: return@mapIndexed element
            JsonObject(accessor.toMutableMap().apply {
                if ("min" !in this) put("min", JsonArray(listOf(JsonPrimitive(0), JsonPrimitive(0), JsonPrimitive(0))))
                if ("max" !in this) put("max", JsonArray(listOf(JsonPrimitive(0), JsonPrimitive(0), JsonPrimitive(0))))
            })
        })
        val boundedRoot = JsonObject(root.toMutableMap().apply { put("accessors", updatedAccessors) })
        val normalizedMeshes = JsonArray(meshes.map { meshElement ->
            val mesh = meshElement as? JsonObject ?: return@map meshElement
            val primitives = mesh["primitives"] as? JsonArray ?: return@map meshElement
            val normalizedPrimitives = JsonArray(primitives.map { primitiveElement ->
                val primitive = primitiveElement as? JsonObject ?: return@map primitiveElement
                if ("mode" in primitive) return@map primitiveElement
                val attributes = primitive["attributes"] as? JsonObject
                val countAccessorIndex = (primitive["indices"] as? JsonPrimitive)?.intOrNull
                    ?: (attributes?.get("POSITION") as? JsonPrimitive)?.intOrNull
                    ?: return@map primitiveElement
                val accessor = updatedAccessors.getOrNull(countAccessorIndex) as? JsonObject
                    ?: return@map primitiveElement
                val count = (accessor["count"] as? JsonPrimitive)?.intOrNull
                    ?: return@map primitiveElement
                if (count >= 3 && count % 3 == 0) primitiveElement else {
                    JsonObject(primitive.toMutableMap().apply { put("mode", JsonPrimitive(0)) })
                }
            })
            JsonObject(mesh.toMutableMap().apply { put("primitives", normalizedPrimitives) })
        })
        return JsonObject(boundedRoot.toMutableMap().apply { put("meshes", normalizedMeshes) }).toString()
    } catch (_: Exception) {
        jsonText
    }

    private fun sparseAccessorGlb(
        componentType: Int,
        indices: ByteArray,
        indicesTarget: Int? = null,
        valuesTarget: Int? = null
    ): ByteArray {
        val componentSize = when (componentType) {
            5121 -> 1
            5123 -> 2
            5125 -> 4
            else -> error("unsupported sparse index component type")
        }
        require(indices.size % componentSize == 0)
        val sparseCount = indices.size / componentSize
        val valuesOffset = (indices.size + 3) / 4 * 4
        val valuesLength = sparseCount * 12 // VEC3 FLOAT values
        val binSize = valuesOffset + valuesLength
        val indicesTargetJson = indicesTarget?.let { ",\"target\":$it" } ?: ""
        val valuesTargetJson = valuesTarget?.let { ",\"target\":$it" } ?: ""
        val json = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":$binSize}],
             "bufferViews":[{"buffer":0,"byteLength":${indices.size}$indicesTargetJson},
                            {"buffer":0,"byteOffset":$valuesOffset,"byteLength":$valuesLength$valuesTargetJson}],
             "accessors":[{"componentType":5126,"count":5,"type":"VEC3",
               "sparse":{"count":$sparseCount,
                 "indices":{"bufferView":0,"componentType":$componentType},
                 "values":{"bufferView":1}}}]}
        """.trimIndent()
        val bytes = glbBytes(json, binSize)
        val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        indices.copyInto(bytes, 20 + jsonLength + 8)
        return bytes
    }

    private fun sparsePrimitiveIndexGlb(
        baseIndices: ByteArray,
        sparseIndex: Int,
        replacementValue: Int
    ): ByteArray {
        require(baseIndices.size == 3)
        val json = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":48}],
             "bufferViews":[{"buffer":0,"byteLength":36,"target":34962},
                            {"buffer":0,"byteOffset":36,"byteLength":3,"target":34963},
                            {"buffer":0,"byteOffset":40,"byteLength":1},
                            {"buffer":0,"byteOffset":44,"byteLength":1}],
             "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
                          {"bufferView":1,"componentType":5121,"count":3,"type":"SCALAR",
                           "sparse":{"count":1,"indices":{"bufferView":2,"componentType":5121},
                                     "values":{"bufferView":3}}}],
             "meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}]}
        """.trimIndent()
        val bytes = glbBytes(json, binSize = 48)
        val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val binOffset = 20 + jsonLength + 8
        baseIndices.copyInto(bytes, binOffset + 36)
        bytes[binOffset + 40] = sparseIndex.toByte()
        bytes[binOffset + 44] = replacementValue.toByte()
        return bytes
    }

    private fun indexedPrimitiveGlb(
        indexBytes: ByteArray,
        componentType: Int = 5121,
        byteStride: Int? = null,
        target: Int? = null,
        positionTarget: Int? = null,
        mode: Int? = null
    ): ByteArray {
        val componentSize = when (componentType) {
            5121 -> 1
            5123 -> 2
            5125 -> 4
            else -> error("unsupported index component type")
        }
        require(indexBytes.isNotEmpty() && indexBytes.size % componentSize == 0)
        val count = indexBytes.size / componentSize
        val stride = byteStride ?: componentSize
        val indexViewLength = (count - 1) * stride + componentSize
        val declaredBufferLength = 36 + indexViewLength
        val binSize = (declaredBufferLength + 3) / 4 * 4
        val strideJson = byteStride?.let { ",\"byteStride\":$it" } ?: ""
        val targetJson = target?.let { ",\"target\":$it" } ?: ""
        val positionTargetJson = positionTarget?.let { ",\"target\":$it" } ?: ""
        val modeJson = mode?.let { ",\"mode\":$it" } ?: ""
        val json = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":$declaredBufferLength}],
             "bufferViews":[{"buffer":0,"byteLength":36$positionTargetJson},
                            {"buffer":0,"byteOffset":36,"byteLength":$indexViewLength$strideJson$targetJson}],
             "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
                          {"bufferView":1,"componentType":$componentType,"count":$count,"type":"SCALAR"}],
             "meshes":[{"primitives":[{"attributes":{"POSITION":0}$modeJson,"indices":1}]}]}
        """.trimIndent()
        val bytes = glbBytes(json, binSize)
        val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val binOffset = 20 + jsonLength + 8 + 36
        for (index in 0 until count) {
            val sourceOffset = index * componentSize
            val targetOffset = binOffset + index * stride
            indexBytes.copyInto(bytes, targetOffset, sourceOffset, sourceOffset + componentSize)
        }
        return bytes
    }

    private fun unindexedPrimitiveGlb(vertexCount: Int, mode: Int): ByteArray {
        val byteLength = vertexCount * 12
        val json = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":$byteLength}],
             "bufferViews":[{"buffer":0,"byteLength":$byteLength}],
             "accessors":[{"bufferView":0,"componentType":5126,"count":$vertexCount,"type":"VEC3"}],
             "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":$mode}]}]}
        """.trimIndent()
        return glbBytes(json, binSize = byteLength)
    }

    private var counter = 0

    /** Jeder Aufruf eine eigene Datei — newFile lehnt doppelte Namen ab. */
    private fun write(bytes: ByteArray): File =
        temp.newFile("m${counter++}.glb").also { it.writeBytes(bytes) }

    @Test
    fun `parses metadata from file`() {
        val json = """
            {"asset":{"version":"2.0","generator":"Test"},"nodes":[{}],
             "accessors":[{"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]}],
             "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]},
                       {"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}
        """.trimIndent()
        val stats = GlbParser.parse(write(glbBytes(json, binSize = 64)))
        assertTrue(stats.metadataAvailable)
        assertEquals(2, stats.meshCount)
        assertEquals(1, stats.nodeCount)
        assertEquals("Test", stats.generator)
    }

    @Test
    fun `large binary chunk does not change the result`() {
        // 4 MB BIN-Chunk: der JSON-Teil bleibt winzig. Das Ergebnis muss
        // gleich sein — und darf nicht davon abhaengen, alles gelesen zu haben.
        val json = """{"asset":{"version":"2.0"}}"""
        val small = GlbParser.parse(write(glbBytes(json, binSize = 8)))
        val large = GlbParser.parse(write(glbBytes(json, binSize = 4 * 1024 * 1024)))
        assertEquals(small.meshCount, large.meshCount)
        assertEquals(small.generator, large.generator)
    }

    @Test
    fun `JSON chunks above the analysis limit are skipped by both entry points`() {
        // Ein grosser, aber valider JSON-Chunk darf beim Parsen nicht als
        // ByteArray, String und vollstaendiger JsonElement-Baum im Heap landen.
        val json = """{"asset":{"version":"2.0","generator":"large"}}"""
            .toByteArray(Charsets.UTF_8)
        val jsonLength = 8 * 1024 * 1024 + 4
        val totalLength = 20 + jsonLength
        val bytes = ByteArray(totalLength) { ' '.code.toByte() }
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0x46546C67)
        header.putInt(2)
        header.putInt(totalLength)
        header.putInt(jsonLength)
        header.putInt(0x4E4F534A)
        System.arraycopy(json, 0, bytes, 20, json.size)

        assertTrue(
            "ByteArray-Parser muss grosse JSON-Chunks ueberspringen",
            GlbParser.parse(bytes).isEmpty
        )
        assertFalse(GlbParser.parse(bytes).metadataAvailable)
        val fileStats = GlbParser.parse(write(bytes))
        assertTrue("Datei-Parser muss grosse JSON-Chunks ueberspringen", fileStats.isEmpty)
        assertFalse(fileStats.metadataAvailable)
        assertEquals(GlbParser.ParseStatus.OVERSIZED_JSON, fileStats.parseStatus)
    }

    @Test
    fun `embedded buffer length must fit the padded BIN chunk`() {
        val emptyBuffer = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":0}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(emptyBuffer).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(emptyBuffer)).parseStatus)

        val json = """{"asset":{"version":"2.0"},"buffers":[{"byteLength":68}]}"""
        val malformed = glbBytes(json, binSize = 64)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(malformed).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(malformed)).parseStatus)

        val missingBin = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":4}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingBin).parseStatus)
        val unreferencedBin = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[]}""",
            binSize = 64
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(unreferencedBin).parseStatus)

        // GLB darf den BIN-Chunk mit bis zu drei Padding-Bytes auffuellen.
        val padded = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":61}]}""",
            binSize = 64
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(padded).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(padded)).parseStatus)
    }

    @Test
    fun `integer glTF fields accept integral decimal and exponent notation`() {
        val valid = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":4.0}],"bufferViews":[{"buffer":0e0,"byteOffset":0.0,"byteLength":4e0}],"accessors":[{"bufferView":0.0,"componentType":5126e0,"count":1.0,"type":"SCALAR","min":[0],"max":[0]}]}""",
            binSize = 4
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        val fractional = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":4.5}]}""",
            binSize = 4
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(fractional).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(fractional)).parseStatus)
    }

    @Test
    fun `non first GLB buffers must declare a valid external URI`() {
        val malformedUri = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":4},{"uri":"bad uri","byteLength":4}]}""",
            binSize = 4
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(malformedUri).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(malformedUri)).parseStatus)

        val missingUri = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "buffers":[{"byteLength":4},{"byteLength":4}]}
            """.trimIndent(),
            binSize = 4
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingUri).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(missingUri)).parseStatus)

        val externalBuffer = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "buffers":[{"byteLength":4},{"uri":"external.bin","byteLength":4}]}
            """.trimIndent(),
            binSize = 4
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(externalBuffer).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(externalBuffer)).parseStatus)
    }

    @Test
    fun `bufferView ranges stay within their declared buffer`() {
        val json = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":64}],
             "bufferViews":[{"buffer":0,"byteOffset":60,"byteLength":8}]}
        """.trimIndent()
        val outOfRange = glbBytes(json, binSize = 64)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(outOfRange).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(outOfRange)).parseStatus)
        val invalidIndex = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":64}],
                 "bufferViews":[{"buffer":1,"byteOffset":0,"byteLength":8}]}
            """.trimIndent(),
            binSize = 64
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidIndex).parseStatus)

        val atBoundary = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":64}],
                 "bufferViews":[{"buffer":0,"byteOffset":56,"byteLength":8}]}
            """.trimIndent(),
            binSize = 64
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(atBoundary).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(atBoundary)).parseStatus)
    }

    @Test
    fun `inverse bind matrices require finite values and affine final row`() {
        fun matrixGlb(values: FloatArray): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"nodes":[{}],"buffers":[{"byteLength":64}],
                     "bufferViews":[{"buffer":0,"byteLength":64}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"MAT4"}],
                     "skins":[{"joints":[0],"inverseBindMatrices":0}]}
                """.trimIndent(),
                binSize = 64
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
                position(20 + jsonLength + 8)
                values.forEach { putFloat(it) }
            }
            return bytes
        }

        val identity = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }
        val invalidMatrices = listOf(
            identity.copyOf().also { it[0] = Float.NaN },
            identity.copyOf().also { it[3] = 0.01f },
            identity.copyOf().also { it[7] = Float.POSITIVE_INFINITY },
            identity.copyOf().also { it[15] = 0f }
        )
        val valid = matrixGlb(identity)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        invalidMatrices.forEach { values ->
            val bytes = matrixGlb(values)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        fun sparseMatrixGlb(values: FloatArray): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"nodes":[{}],"buffers":[{"byteLength":68}],
                     "bufferViews":[{"buffer":0,"byteLength":1},
                                    {"buffer":0,"byteOffset":4,"byteLength":64}],
                     "accessors":[{"componentType":5126,"count":1,"type":"MAT4",
                       "sparse":{"count":1,"indices":{"bufferView":0,"componentType":5121},
                                 "values":{"bufferView":1}}}],
                     "skins":[{"joints":[0],"inverseBindMatrices":0}]}
                """.trimIndent(),
                binSize = 68
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
                position(20 + jsonLength + 8)
                put(0)
                position(20 + jsonLength + 8 + 4)
                values.forEach { putFloat(it) }
            }
            return bytes
        }
        val sparseValid = sparseMatrixGlb(identity)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(sparseValid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(sparseValid)).parseStatus)
        val sparseInvalid = sparseMatrixGlb(identity.copyOf().also { it[15] = 0f })
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(sparseInvalid).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(sparseInvalid)).parseStatus)
    }

    @Test
    fun `inverse bind matrix views cannot define stride or GPU target`() {
        val invalidProperties = listOf(
            "\"byteStride\":64",
            "\"target\":34962"
        )
        invalidProperties.forEach { property ->
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"nodes":[{}],"buffers":[{"byteLength":64}],
                     "bufferViews":[{"buffer":0,"byteLength":64,$property}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"MAT4"}],
                     "skins":[{"joints":[0],"inverseBindMatrices":0}]}
                """.trimIndent(),
                binSize = 64
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `skins require unique joints and enough inverse bind matrices`() {
        val extraMatrices = glbBytes(
            """
                {"asset":{"version":"2.0"},"nodes":[{}],"buffers":[{"byteLength":128}],
                 "bufferViews":[{"buffer":0,"byteLength":128}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"MAT4"}],
                 "skins":[{"joints":[0],"inverseBindMatrices":0}]}
            """.trimIndent(),
            binSize = 128
        )
        val binStart = 20 + ByteBuffer.wrap(extraMatrices).order(ByteOrder.LITTLE_ENDIAN).getInt(12) + 8
        val extraMatrixData = ByteBuffer.wrap(extraMatrices).order(ByteOrder.LITTLE_ENDIAN)
        repeat(2) { index ->
            extraMatrixData.position(binStart + index * 64)
            FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }
                .forEach { extraMatrixData.putFloat(it) }
        }
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(extraMatrices).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(extraMatrices)).parseStatus)

        val invalidSkins = listOf(
            """{"asset":{"version":"2.0"},"nodes":[{}],"skins":[{}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{}],"skins":[{"joints":[]}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{},{}],"skins":[{"joints":[0,0]}]}""",
            """
                {"asset":{"version":"2.0"},"nodes":[{},{}],"buffers":[{"byteLength":64}],
                 "bufferViews":[{"buffer":0,"byteLength":64}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"MAT4"}],
                 "skins":[{"joints":[0,1],"inverseBindMatrices":0}]}
            """.trimIndent()
        )
        invalidSkins.forEach { jsonText ->
            val bytes = glbBytes(jsonText, binSize = if ("\"buffers\"" in jsonText) 64 else 0)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `glTF asset versions are required well formed and consistently ordered`() {
        val valid = glbBytes(
            """{"asset":{"version":"2.10","minVersion":"2.0"}}""",
            binSize = 0,
            addAssetVersion = false
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        val invalidJson = listOf(
            """{"meshes":[]}""",
            """{"asset":"2.0"}""",
            """{"asset":{}}""",
            """{"asset":{"version":2.0}}""",
            """{"asset":{"version":"02.0"}}""",
            """{"asset":{"version":"2.00"}}""",
            """{"asset":{"version":"2.0.1"}}""",
            """{"asset":{"version":"2.0","minVersion":"2.00"}}""",
            """{"asset":{"version":"2.0","minVersion":"2.1"}}""",
            """{"asset":{"version":"2.0","minVersion":2.0}}"""
        )
        invalidJson.forEach { jsonText ->
            val bytes = glbBytes(jsonText, binSize = 0, addAssetVersion = false)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `primitive topology enforces vertex minimums and group sizes`() {
        val validCounts = listOf(
            0 to listOf(1),
            1 to listOf(2, 4),
            2 to listOf(2, 3),
            3 to listOf(2, 3, 4),
            4 to listOf(3, 6),
            5 to listOf(3),
            6 to listOf(3)
        )
        validCounts.forEach { (mode, counts) ->
            counts.forEach { count ->
                val nonIndexed = unindexedPrimitiveGlb(count, mode)
                assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(nonIndexed).parseStatus)
                assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(nonIndexed)).parseStatus)

                val indices = indexedPrimitiveGlb(ByteArray(count), mode = mode)
                assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(indices).parseStatus)
                assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(indices)).parseStatus)
            }
        }

        val invalidCounts = listOf(
            1 to listOf(1, 3),
            2 to listOf(1),
            3 to listOf(1),
            4 to listOf(1, 2, 4),
            5 to listOf(1, 2),
            6 to listOf(1, 2)
        )
        invalidCounts.forEach { (mode, counts) ->
            counts.forEach { count ->
                val nonIndexed = unindexedPrimitiveGlb(count, mode)
                assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(nonIndexed).parseStatus)
                assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(nonIndexed)).parseStatus)

                val indices = indexedPrimitiveGlb(ByteArray(count), mode = mode)
                assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(indices).parseStatus)
                assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(indices)).parseStatus)
            }
        }

        // An omitted mode is TRIANGLES, not POINTS.
        val defaultMode = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":24}],
               "bufferViews":[{"buffer":0,"byteLength":24}],
               "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"VEC3",
                             "min":[0,0,0],"max":[0,0,0]}],
               "meshes":[{"primitives":[{"attributes":{"POSITION":0}}]}]}""",
            binSize = 24,
            addPositionBounds = false
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(defaultMode).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(defaultMode)).parseStatus)
    }

    @Test
    fun `primitive indices accessor must not be normalized`() {
        val bytes = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":24}],
                 "bufferViews":[{"buffer":0,"byteLength":24}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                              {"bufferView":0,"componentType":5123,"count":3,"type":"SCALAR","normalized":true}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}]}
            """.trimIndent(),
            binSize = 24
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
    }

    @Test
    fun `mesh attribute semantics require their defined element types`() {
        val invalidAttributes = listOf(
            "NORMAL" to "SCALAR",
            "TANGENT" to "VEC3",
            "TEXCOORD_0" to "VEC3",
            "COLOR_0" to "SCALAR",
            "JOINTS_0" to "VEC3",
            "WEIGHTS_0" to "SCALAR",
            "TEXCOORD_" to "VEC2"
        )
        invalidAttributes.forEach { (semantic, type) ->
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":16}],
                     "bufferViews":[{"buffer":0,"byteLength":16}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":0,"componentType":5126,"count":1,"type":"$type"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"$semantic":1}}]}]}
                """.trimIndent(),
                binSize = 16
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `mesh attributes enforce semantic component formats and canonical indexes`() {
        fun makeGlb(
            attributeEntries: String,
            attributeAccessor: String,
            quantizationRequired: Boolean = false,
            byteStride: Int? = null,
            additionalAccessors: String = ""
        ): ByteArray {
            val extensions = if (quantizationRequired) {
                "\"extensionsUsed\":[\"KHR_mesh_quantization\"]," +
                    "\"extensionsRequired\":[\"KHR_mesh_quantization\"],"
            } else {
                ""
            }
            val stride = byteStride?.let { ",\"byteStride\":$it" } ?: ""
            val json = """
                {"asset":{"version":"2.0"},$extensions"buffers":[{"byteLength":24}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":12$stride}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3",
                               "min":[0,0,0],"max":[0,0,0]},
                              $attributeAccessor$additionalAccessors],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0,$attributeEntries}}]}]}
            """.trimIndent()
            return glbBytes(json, binSize = 24)
        }

        val invalidAttributes = listOf(
            "\"JOINTS_0\":1" to "\"bufferView\":1,\"componentType\":5126,\"count\":1,\"type\":\"VEC4\"",
            "\"WEIGHTS_0\":1" to "\"bufferView\":1,\"componentType\":5121,\"count\":1,\"type\":\"VEC4\"",
            "\"JOINTS_0\":1" to "\"bufferView\":1,\"componentType\":5121,\"count\":1,\"type\":\"VEC4\"",
            "\"WEIGHTS_0\":1" to "\"bufferView\":1,\"componentType\":5121,\"count\":1,\"type\":\"VEC4\",\"normalized\":true",
            "\"TEXCOORD_0\":1" to "\"bufferView\":1,\"componentType\":5121,\"count\":1,\"type\":\"VEC2\"",
            "\"COLOR_0\":1" to "\"bufferView\":1,\"componentType\":5120,\"count\":1,\"type\":\"VEC4\",\"normalized\":true",
            "\"NORMAL\":1" to "\"bufferView\":1,\"componentType\":5122,\"count\":1,\"type\":\"VEC3\",\"normalized\":true",
            "\"TEXCOORD_01\":1" to "\"bufferView\":1,\"componentType\":5126,\"count\":1,\"type\":\"VEC2\"",
            "\"COLOR_1000000000\":1" to "\"bufferView\":1,\"componentType\":5126,\"count\":1,\"type\":\"VEC4\"",
            "\"TEXCOORD_1\":1" to "\"bufferView\":1,\"componentType\":5126,\"count\":1,\"type\":\"VEC2\""
        )
        invalidAttributes.forEach { (attribute, accessorFields) ->
            val bytes = makeGlb(attribute, "{$accessorFields}")
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val validCoreAttributes = listOf(
            "\"TEXCOORD_0\":1" to "\"bufferView\":1,\"componentType\":5121,\"count\":1,\"type\":\"VEC2\",\"normalized\":true",
            "\"COLOR_0\":1" to "\"bufferView\":1,\"componentType\":5123,\"count\":1,\"type\":\"VEC4\",\"normalized\":true"
        )
        validCoreAttributes.forEach { (attribute, accessorFields) ->
            val bytes = makeGlb(attribute, "{$accessorFields}", byteStride = 12)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val validSkinAttributes = makeGlb(
            "\"JOINTS_0\":1,\"WEIGHTS_0\":2",
            "{\"bufferView\":1,\"componentType\":5121,\"count\":1,\"type\":\"VEC4\"}",
            byteStride = 12,
            additionalAccessors = ",{\"bufferView\":1,\"byteOffset\":4,\"componentType\":5123,\"count\":1,\"type\":\"VEC4\",\"normalized\":true}"
        )
        val skinAttributeData = ByteBuffer.wrap(validSkinAttributes).order(ByteOrder.LITTLE_ENDIAN)
        val skinJsonLength = skinAttributeData.getInt(12)
        skinAttributeData.position(20 + skinJsonLength + 8 + 12)
        byteArrayOf(0, 1, 2, 3).forEach { skinAttributeData.put(it) }
        skinAttributeData.position(20 + skinJsonLength + 8 + 16)
        listOf(16384, 16384, 16384, 16383).forEach { skinAttributeData.putShort(it.toShort()) }
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validSkinAttributes).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validSkinAttributes)).parseStatus)

        val quantizedNormal = makeGlb(
            "\"NORMAL\":1",
            "{\"bufferView\":1,\"componentType\":5120,\"count\":1,\"type\":\"VEC3\",\"normalized\":true}",
            quantizationRequired = true,
            byteStride = 4
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(quantizedNormal).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(quantizedNormal)).parseStatus)

        val quantizedTexcoord = makeGlb(
            "\"TEXCOORD_0\":1",
            "{\"bufferView\":1,\"componentType\":5121,\"count\":1,\"type\":\"VEC2\"}",
            quantizationRequired = true,
            byteStride = 4
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(quantizedTexcoord).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(quantizedTexcoord)).parseStatus)

        val contiguousTexcoords = makeGlb(
            "\"TEXCOORD_0\":1,\"TEXCOORD_1\":2",
            "{\"bufferView\":1,\"componentType\":5126,\"count\":1,\"type\":\"VEC2\"}",
            byteStride = 12,
            additionalAccessors = ",{\"bufferView\":1,\"componentType\":5126,\"count\":1,\"type\":\"VEC2\"}"
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(contiguousTexcoords).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(contiguousTexcoords)).parseStatus)
    }

    @Test
    fun `normalized accessor flag must match its component type`() {
        val normalizedFloat = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":12}],
                 "bufferViews":[{"buffer":0,"byteLength":12}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,
                               "type":"VEC3","normalized":true}]}
            """.trimIndent(),
            binSize = 12
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(normalizedFloat).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(normalizedFloat)).parseStatus)

        val normalizedString = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":12}],
                 "bufferViews":[{"buffer":0,"byteLength":12}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,
                               "type":"VEC3","normalized":"false"}]}
            """.trimIndent(),
            binSize = 12
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(normalizedString).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(normalizedString)).parseStatus)

        val normalizedUnsignedByte = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":4}],
                 "bufferViews":[{"buffer":0,"byteLength":3}],
                 "accessors":[{"bufferView":0,"componentType":5121,"count":1,
                               "type":"VEC3","normalized":true}]}
            """.trimIndent(),
            binSize = 4
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(normalizedUnsignedByte).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(normalizedUnsignedByte)).parseStatus)
    }

    @Test
    fun `invalid bufferView stride is rejected even when unused`() {
        val invalidStride = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":8}],
                 "bufferViews":[{"buffer":0,"byteLength":8,"byteStride":2}]}
            """.trimIndent(),
            binSize = 8
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidStride).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalidStride)).parseStatus)
    }

    @Test
    fun `accessor data must fit its bufferView`() {
        val outOfRange = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":16}],
                 "bufferViews":[{"buffer":0,"byteLength":16}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"VEC3"}]}
            """.trimIndent(),
            binSize = 16
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(outOfRange).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(outOfRange)).parseStatus)

        val exactFit = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":24}],
                 "bufferViews":[{"buffer":0,"byteLength":24}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"VEC3"}]}
            """.trimIndent(),
            binSize = 24
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(exactFit).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(exactFit)).parseStatus)

        val missingView = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":12}],
                 "accessors":[{"componentType":5126,"count":1,"type":"VEC3"}]}
            """.trimIndent(),
            binSize = 12
        )
        // With neither bufferView nor sparse overrides the base data is implicit zero.
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(missingView).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(missingView)).parseStatus)
    }

    @Test
    fun `mesh accessor references must resolve to declared accessors`() {
        val invalidPrimitives = listOf(
            """{"attributes":{"POSITION":1}}""",
            """{"attributes":{"POSITION":"0"}}""",
            """{"attributes":{"POSITION":0},"indices":1}""",
            """{"attributes":{"POSITION":0},"material":1}""",
            """{"attributes":{"POSITION":0},"targets":[{"POSITION":1}]}"""
        )
        invalidPrimitives.forEach { primitive ->
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":12}],
                     "bufferViews":[{"buffer":0,"byteLength":12}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"}],
                     "meshes":[{"primitives":[$primitive]}]}
                """.trimIndent(),
                binSize = 12
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `primitive mode outside the glTF enum is rejected`() {
        val bytes = glbBytes(
            """{"asset":{"version":"2.0"},"meshes":[{"primitives":[{"mode":7}]}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
    }

    @Test
    fun `texture and image references must resolve`() {
        val invalidReferences = listOf(
            """{"asset":{"version":"2.0"},"images":[{"uri":"image.png"}],"textures":[{"source":1}]}""",
            """{"asset":{"version":"2.0"},"images":[{"uri":"image.png"}],"samplers":[{}],"textures":[{"source":0,"sampler":1}]}""",
            """{"asset":{"version":"2.0"},"images":[{"uri":"image.png"}],"textures":[{"source":0}],"materials":[{"pbrMetallicRoughness":{"baseColorTexture":{"index":1}}}]}""",
            """{"asset":{"version":"2.0"},"images":[{"bufferView":0,"mimeType":"image/png"}]}"""
        )
        invalidReferences.forEach { json ->
            val bytes = glbBytes(json, binSize = 0)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `material factors and modes follow the core schema`() {
        val invalidMaterials = listOf(
            """{"alphaMode":1}""",
            """{"doubleSided":"true"}""",
            """{"alphaCutoff":-0.1}""",
            """{"alphaCutoff":1e10000}""",
            """{"emissiveFactor":[0,0]}""",
            """{"emissiveFactor":[0,-0.1,1]}""",
            """{"emissiveFactor":[0,0,1.01]}""",
            """{"pbrMetallicRoughness":{"baseColorFactor":[1,1,1]}}""",
            """{"pbrMetallicRoughness":{"baseColorFactor":[1,-0.1,1,1]}}""",
            """{"pbrMetallicRoughness":{"metallicFactor":1.01}}""",
            """{"pbrMetallicRoughness":{"roughnessFactor":-0.1}}""",
            """{"pbrMetallicRoughness":[]}"""
        )
        invalidMaterials.forEach { material ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"materials":[$material]}""",
                binSize = 0
            )
            assertEquals("Expected invalid material: $material", GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals("Expected invalid material file: $material", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val valid = glbBytes(
            """{"asset":{"version":"2.0"},"materials":[
               {"alphaMode":"CUSTOM","alphaCutoff":1.5,"doubleSided":true,
                "emissiveFactor":[0,0.5,1],
                "pbrMetallicRoughness":{"baseColorFactor":[0,0.5,1,1],
                  "metallicFactor":0,"roughnessFactor":1}}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
    }

    @Test
    fun `extension declarations follow schema and required subset rules`() {
        fun bytes(declarations: String? = null): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"}${declarations?.let { ",$it" }.orEmpty()}}""",
            binSize = 0
        )

        val invalidDeclarations = listOf(
            "\"extensionsUsed\":7",
            "\"extensionsUsed\":[]",
            "\"extensionsUsed\":[\"KHR_mesh_quantization\",7]",
            "\"extensionsUsed\":[\"KHR_mesh_quantization\",\"KHR_mesh_quantization\"]",
            "\"extensionsRequired\":\"KHR_mesh_quantization\"",
            "\"extensionsRequired\":[]",
            "\"extensionsRequired\":[\"KHR_mesh_quantization\"]",
            "\"extensionsUsed\":[\"KHR_mesh_quantization\"],\"extensionsRequired\":[\"EXT_missing\"]",
            "\"extensionsUsed\":[\"KHR_mesh_quantization\"],\"extensionsRequired\":[\"KHR_mesh_quantization\",\"KHR_mesh_quantization\"]"
        )
        invalidDeclarations.forEach { declarations ->
            val invalid = bytes(declarations)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf(
            null,
            "\"extensionsUsed\":[\"KHR_mesh_quantization\"]",
            "\"extensionsUsed\":[\"KHR_mesh_quantization\",\"EXT_custom\"]," +
                "\"extensionsRequired\":[\"KHR_mesh_quantization\"]"
        ).forEach { declarations ->
            val valid = bytes(declarations)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }
    }

    @Test
    fun `every extension object is declared in extensionsUsed`() {
        val undeclared = glbBytes(
            """{"asset":{"version":"2.0"},"nodes":[{"extensions":{"EXT_fixture_extension":{}}}]}""",
            binSize = 0,
            declareUsedExtensions = false
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(undeclared).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(undeclared)).parseStatus)

        val declared = glbBytes(
            """{"asset":{"version":"2.0"},"extensionsUsed":["EXT_fixture_extension"],"nodes":[{"extensions":{"EXT_fixture_extension":{}}}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(declared).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(declared)).parseStatus)
    }

    @Test
    fun `emissive strength and IOR extension values follow Khronos rules`() {
        fun bytes(extensions: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"materials":[{"extensions":$extensions}]}""",
            binSize = 0
        )

        val invalidExtensions = listOf(
            "[]",
            """{"KHR_materials_emissive_strength":true}""",
            """{"KHR_materials_emissive_strength":{"emissiveStrength":"2"}}""",
            """{"KHR_materials_emissive_strength":{"emissiveStrength":-0.01}}""",
            """{"KHR_materials_emissive_strength":{"emissiveStrength":1e10000}}""",
            """{"KHR_materials_ior":false}""",
            """{"KHR_materials_ior":{"ior":"1.5"}}""",
            """{"KHR_materials_ior":{"ior":0.5}}""",
            """{"KHR_materials_ior":{"ior":-1}}""",
            """{"KHR_materials_ior":{"ior":1e10000}}""",
            """{"KHR_materials_ior":{"ior":1.5},"KHR_materials_unlit":{}}""",
            """{"KHR_materials_ior":{},"KHR_materials_pbrSpecularGlossiness":{}}""",
            """{"KHR_materials_emissive_strength":{},"KHR_materials_unlit":{}}"""
        )
        invalidExtensions.forEach { extensions ->
            val invalid = bytes(extensions)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf(
            """{"KHR_materials_emissive_strength":{}}""",
            """{"KHR_materials_emissive_strength":{"emissiveStrength":0}}""",
            """{"KHR_materials_emissive_strength":{"emissiveStrength":1e100}}""",
            """{"KHR_materials_ior":{"ior":0}}""",
            """{"KHR_materials_ior":{"ior":1}}""",
            """{"KHR_materials_ior":{"ior":2.42}}""",
            """{"KHR_materials_ior":{"ior":1e100}}""",
            """{"KHR_materials_emissive_strength":{"emissiveStrength":5},"KHR_materials_ior":{"ior":1.5}}"""
        ).forEach { extensions ->
            val valid = bytes(extensions)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }
    }

    @Test
    fun `transmission and volume extensions validate values and texture references`() {
        fun materialGlb(extensions: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"extensionsUsed":["KHR_materials_transmission","KHR_materials_volume"],
               "images":[{"uri":"texture.png"}],"textures":[{"source":0}],"materials":[{"extensions":$extensions}]}""",
            binSize = 0
        )

        val invalidExtensions = listOf(
            """{"KHR_materials_transmission":true}""",
            """{"KHR_materials_transmission":{"transmissionFactor":"0.5"}}""",
            """{"KHR_materials_transmission":{"transmissionFactor":-0.01}}""",
            """{"KHR_materials_transmission":{"transmissionFactor":1.01}}""",
            """{"KHR_materials_transmission":{"transmissionFactor":1e10000}}""",
            """{"KHR_materials_transmission":{"transmissionTexture":[]}}""",
            """{"KHR_materials_transmission":{"transmissionTexture":{"index":1}}}""",
            """{"KHR_materials_volume":false}""",
            """{"KHR_materials_volume":{"thicknessFactor":"1"}}""",
            """{"KHR_materials_volume":{"thicknessFactor":-1}}""",
            """{"KHR_materials_volume":{"thicknessFactor":1e10000}}""",
            """{"KHR_materials_volume":{"attenuationDistance":0}}""",
            """{"KHR_materials_volume":{"attenuationDistance":-1}}""",
            """{"KHR_materials_volume":{"attenuationDistance":"2"}}""",
            """{"KHR_materials_volume":{"attenuationColor":[1,1]}}""",
            """{"KHR_materials_volume":{"attenuationColor":[0,1,1.01]}}""",
            """{"KHR_materials_volume":{"attenuationColor":[0,"x",1]}}""",
            """{"KHR_materials_volume":{"thicknessTexture":{"index":1}}}""",
            """{"KHR_materials_volume":{},"KHR_materials_unlit":{}}""",
            """{"KHR_materials_volume":{},"KHR_materials_pbrSpecularGlossiness":{}}""",
            """{"KHR_materials_transmission":{},"KHR_materials_unlit":{}}""",
            """{"KHR_materials_transmission":{},"KHR_materials_pbrSpecularGlossiness":{}}"""
        )
        invalidExtensions.forEach { extensions ->
            val invalid = materialGlb(extensions)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        val valid = materialGlb(
            """{"KHR_materials_transmission":{"transmissionFactor":1,"transmissionTexture":{"index":0}},
               "KHR_materials_volume":{"thicknessFactor":1e100,"thicknessTexture":{"index":0},
                 "attenuationDistance":0.0001,"attenuationColor":[0,0.5,1]}}"""
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        fun meshGlb(attributes: String): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},"extensionsUsed":["KHR_materials_transmission"],
                 "buffers":[{"byteLength":28}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":8},
                                {"buffer":0,"byteOffset":20,"byteLength":8}],
                 "accessors":[
                   {"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                   {"bufferView":1,"componentType":5126,"count":1,"type":"VEC2"},
                   {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                 "images":[{"uri":"texture.png"}],"textures":[{"source":0}],
                 "materials":[{"extensions":{"KHR_materials_transmission":{"transmissionTexture":{"index":0,"texCoord":1}}}}],
                 "meshes":[{"primitives":[{"attributes":$attributes,"material":0,"mode":0}]}]}
            """.trimIndent(),
            binSize = 28
        )
        val missingUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""")
        val presentUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""")
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(presentUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(presentUv)).parseStatus)
    }

    @Test
    fun `clearcoat material extension validates factors maps and tangent space`() {
        fun simpleGlb(extension: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"images":[{"uri":"coat.png"}],"textures":[{"source":0}],
               "materials":[{"extensions":{"KHR_materials_clearcoat":$extension}}]}""",
            binSize = 0
        )

        val invalidExtensions = listOf(
            "[]",
            "true",
            """{"clearcoatFactor":"0.5"}""",
            """{"clearcoatFactor":-0.01}""",
            """{"clearcoatFactor":1.01}""",
            """{"clearcoatFactor":1e10000}""",
            """{"clearcoatRoughnessFactor":"0.5"}""",
            """{"clearcoatRoughnessFactor":-1}""",
            """{"clearcoatRoughnessFactor":1.1}""",
            """{"clearcoatTexture":[]}""",
            """{"clearcoatTexture":{"index":1}}""",
            """{"clearcoatRoughnessTexture":{"index":1}}""",
            """{"clearcoatNormalTexture":{"index":1}}""",
            """{"clearcoatNormalTexture":{"index":0,"scale":"1"}}""",
            """{"clearcoatNormalTexture":{"index":0,"scale":1e10000}}"""
        )
        invalidExtensions.forEach { extension ->
            val invalid = simpleGlb(extension)
            assertEquals("Invalid clearcoat case: $extension", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid clearcoat file case: $extension", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf("KHR_materials_unlit", "KHR_materials_pbrSpecularGlossiness").forEach { incompatible ->
            val invalid = glbBytes(
                """{"asset":{"version":"2.0"},"materials":[{"extensions":{
                   "KHR_materials_clearcoat":{},"$incompatible":{}}}]}""",
                binSize = 0
            )
            assertEquals("Clearcoat incompatible with $incompatible", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Clearcoat file incompatible with $incompatible", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        val valid = simpleGlb(
            """{"clearcoatFactor":1,"clearcoatRoughnessFactor":0,
               "clearcoatTexture":{"index":0},"clearcoatRoughnessTexture":{"index":0},
               "clearcoatNormalTexture":{"index":0,"scale":-100}}"""
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        fun meshGlb(attributes: String, baseNormalTexture: Boolean, texCoord: Int = 0): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},"extensionsUsed":["KHR_materials_clearcoat"],
                 "buffers":[{"byteLength":28}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":8},
                                {"buffer":0,"byteOffset":20,"byteLength":8}],
                 "accessors":[
                   {"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                   {"bufferView":1,"componentType":5126,"count":1,"type":"VEC2"},
                   {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                 "images":[{"uri":"coat.png"}],"textures":[{"source":0}],
                 "materials":[{${if (baseNormalTexture) "\"normalTexture\":{\"index\":0}," else ""}
                   "extensions":{"KHR_materials_clearcoat":{"clearcoatNormalTexture":{"index":0,"texCoord":$texCoord}}}}],
                 "meshes":[{"primitives":[{"attributes":$attributes,"material":0,"mode":0}]}]}
            """.trimIndent(),
            binSize = 28
        )

        val missingTangentSpace = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""", false)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingTangentSpace).parseStatus)
        val baseNormalMapProvidesSpace = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""", true)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(baseNormalMapProvidesSpace).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(baseNormalMapProvidesSpace)).parseStatus)
        val missingClearcoatUv = meshGlb(
            """{"POSITION":0,"TEXCOORD_0":1}""",
            baseNormalTexture = true,
            texCoord = 1
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingClearcoatUv).parseStatus)
        val presentClearcoatUv = meshGlb(
            """{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""",
            baseNormalTexture = true,
            texCoord = 1
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(presentClearcoatUv).parseStatus)
    }

    @Test
    fun `sheen and anisotropy extensions validate schema textures UVs and tangent space`() {
        fun materialGlb(extensionName: String, extensionObject: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"images":[{"uri":"surface.png"}],"textures":[{"source":0}],
               "materials":[{"extensions":{"$extensionName":$extensionObject}}]}""",
            binSize = 0
        )

        val invalidExtensionObjects = listOf(
            "KHR_materials_sheen" to "[]",
            "KHR_materials_sheen" to """{"sheenColorFactor":[0,0]}""",
            "KHR_materials_sheen" to """{"sheenColorFactor":[0,0,"x"]}""",
            "KHR_materials_sheen" to """{"sheenColorFactor":[0,0,1.01]}""",
            "KHR_materials_sheen" to """{"sheenRoughnessFactor":"0.5"}""",
            "KHR_materials_sheen" to """{"sheenRoughnessFactor":-0.1}""",
            "KHR_materials_sheen" to """{"sheenRoughnessFactor":1.1}""",
            "KHR_materials_sheen" to """{"sheenColorTexture":{"index":1}}""",
            "KHR_materials_sheen" to """{"sheenRoughnessTexture":[]}""",
            "KHR_materials_anisotropy" to "true",
            "KHR_materials_anisotropy" to """{"anisotropyStrength":"0.5"}""",
            "KHR_materials_anisotropy" to """{"anisotropyStrength":-0.1}""",
            "KHR_materials_anisotropy" to """{"anisotropyStrength":1.1}""",
            "KHR_materials_anisotropy" to """{"anisotropyRotation":"0"}""",
            "KHR_materials_anisotropy" to """{"anisotropyRotation":1e10000}""",
            "KHR_materials_anisotropy" to """{"anisotropyTexture":{"index":1}}"""
        )
        invalidExtensionObjects.forEach { (name, value) ->
            val invalid = materialGlb(name, value)
            assertEquals("Invalid $name payload $value", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid $name file payload $value", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf(
            "KHR_materials_sheen" to """{"sheenColorFactor":[0,0.5,1],"sheenRoughnessFactor":1,"sheenColorTexture":{"index":0},"sheenRoughnessTexture":{"index":0}}""",
            "KHR_materials_sheen" to """{"sheenColorFactor":[0,0,0],"sheenRoughnessFactor":0}""",
            "KHR_materials_anisotropy" to """{"anisotropyStrength":1,"anisotropyRotation":-1000,"anisotropyTexture":{"index":0}}""",
            "KHR_materials_anisotropy" to """{"anisotropyStrength":0,"anisotropyRotation":1e100}"""
        ).forEach { (name, value) ->
            val valid = materialGlb(name, value)
            assertEquals("Valid $name payload $value", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals("Valid $name file payload $value", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }

        listOf("KHR_materials_unlit", "KHR_materials_pbrSpecularGlossiness").forEach { incompatible ->
            for (extensionName in listOf("KHR_materials_sheen", "KHR_materials_anisotropy")) {
                val invalid = glbBytes(
                    """{"asset":{"version":"2.0"},"materials":[{"extensions":{"$extensionName":{},"$incompatible":{}}}]}""",
                    binSize = 0
                )
                assertEquals("$extensionName incompatible with $incompatible", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            }
        }

        fun meshGlb(attributes: String, hasBaseNormalTexture: Boolean): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "extensionsUsed":["KHR_materials_sheen","KHR_materials_anisotropy"],
                 "buffers":[{"byteLength":28}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":8},
                                {"buffer":0,"byteOffset":20,"byteLength":8}],
                 "accessors":[
                   {"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                   {"bufferView":1,"componentType":5126,"count":1,"type":"VEC2"},
                   {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                 "images":[{"uri":"surface.png"}],"textures":[{"source":0},{"source":0}],
                 "materials":[{${if (hasBaseNormalTexture) "\"normalTexture\":{\"index\":0}," else ""}
                   "extensions":{"KHR_materials_sheen":{"sheenColorTexture":{"index":1,"texCoord":1}},
                                 "KHR_materials_anisotropy":{"anisotropyTexture":{"index":0}}}}],
                 "meshes":[{"primitives":[{"attributes":$attributes,"material":0,"mode":0}]}]}
            """.trimIndent(),
            binSize = 28
        )
        val missingUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""", true)
        val validUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""", true)
        val missingAnisotropySpace = meshGlb("""{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""", false)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validUv)).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingAnisotropySpace).parseStatus)
    }

    @Test
    fun `specular and iridescence extensions follow Khronos schemas`() {
        fun materialGlb(extensionName: String, extensionObject: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"images":[{"uri":"film.png"}],"textures":[{"source":0}],
               "materials":[{"extensions":{"$extensionName":$extensionObject}}]}""",
            binSize = 0
        )

        val invalidExtensionObjects = listOf(
            "KHR_materials_specular" to "[]",
            "KHR_materials_specular" to """{"specularFactor":"0.5"}""",
            "KHR_materials_specular" to """{"specularFactor":-0.1}""",
            "KHR_materials_specular" to """{"specularFactor":1.1}""",
            "KHR_materials_specular" to """{"specularColorFactor":[0,1]}""",
            "KHR_materials_specular" to """{"specularColorFactor":[0,-0.1,1]}""",
            "KHR_materials_specular" to """{"specularColorFactor":[0,"x",1]}""",
            "KHR_materials_specular" to """{"specularColorFactor":[0,1,1e10000]}""",
            "KHR_materials_specular" to """{"specularTexture":{"index":1}}""",
            "KHR_materials_specular" to """{"specularColorTexture":[]}""",
            "KHR_materials_iridescence" to "true",
            "KHR_materials_iridescence" to """{"iridescenceFactor":"0.5"}""",
            "KHR_materials_iridescence" to """{"iridescenceFactor":-0.1}""",
            "KHR_materials_iridescence" to """{"iridescenceFactor":1.1}""",
            "KHR_materials_iridescence" to """{"iridescenceIor":0.99}""",
            "KHR_materials_iridescence" to """{"iridescenceIor":"1.3"}""",
            "KHR_materials_iridescence" to """{"iridescenceThicknessMinimum":-0.1}""",
            "KHR_materials_iridescence" to """{"iridescenceThicknessMaximum":1e10000}""",
            "KHR_materials_iridescence" to """{"iridescenceTexture":{"index":1}}""",
            "KHR_materials_iridescence" to """{"iridescenceThicknessTexture":false}"""
        )
        invalidExtensionObjects.forEach { (name, value) ->
            val invalid = materialGlb(name, value)
            assertEquals("Invalid $name payload $value", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid $name file payload $value", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf(
            "KHR_materials_specular" to """{"specularFactor":0,"specularColorFactor":[0,100,1]}""",
            "KHR_materials_specular" to """{"specularFactor":1,"specularColorFactor":[2,3,4],"specularTexture":{"index":0},"specularColorTexture":{"index":0}}""",
            "KHR_materials_iridescence" to """{"iridescenceFactor":1,"iridescenceIor":1,"iridescenceThicknessMinimum":500,"iridescenceThicknessMaximum":100,"iridescenceTexture":{"index":0},"iridescenceThicknessTexture":{"index":0}}""",
            "KHR_materials_iridescence" to """{"iridescenceFactor":0,"iridescenceIor":100,"iridescenceThicknessMinimum":0,"iridescenceThicknessMaximum":1e100}"""
        ).forEach { (name, value) ->
            val valid = materialGlb(name, value)
            assertEquals("Valid $name payload $value", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals("Valid $name file payload $value", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }

        listOf("KHR_materials_unlit", "KHR_materials_pbrSpecularGlossiness").forEach { incompatible ->
            for (extensionName in listOf("KHR_materials_specular", "KHR_materials_iridescence")) {
                val invalid = glbBytes(
                    """{"asset":{"version":"2.0"},"materials":[{"extensions":{"$extensionName":{},"$incompatible":{}}}]}""",
                    binSize = 0
                )
                assertEquals("$extensionName incompatible with $incompatible", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            }
        }

        fun meshGlb(attributes: String): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "extensionsUsed":["KHR_materials_specular","KHR_materials_iridescence"],
                 "buffers":[{"byteLength":28}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":8},
                                {"buffer":0,"byteOffset":20,"byteLength":8}],
                 "accessors":[
                   {"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                   {"bufferView":1,"componentType":5126,"count":1,"type":"VEC2"},
                   {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                 "images":[{"uri":"film.png"}],"textures":[{"source":0},{"source":0}],
                 "materials":[{"extensions":{
                   "KHR_materials_specular":{"specularTexture":{"index":0}},
                   "KHR_materials_iridescence":{"iridescenceThicknessTexture":{"index":1,"texCoord":1}}}}],
                 "meshes":[{"primitives":[{"attributes":$attributes,"material":0,"mode":0}]}]}
            """.trimIndent(),
            binSize = 28
        )
        val missingUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""")
        val presentUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""")
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(presentUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(presentUv)).parseStatus)
    }

    @Test
    fun `diffuse transmission dispersion and retroreflection extensions follow Khronos schemas`() {
        fun materialGlb(materialExtensions: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"images":[{"uri":"translucent.png"}],"textures":[{"source":0}],
               "materials":[{"extensions":$materialExtensions}]}""",
            binSize = 0
        )

        val invalidMaterialExtensions = listOf(
            """{"KHR_materials_diffuse_transmission":[]}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionFactor":"0.5"}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionFactor":-0.1}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionFactor":1.1}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionFactor":1e10000}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionColorFactor":[0,1]}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionColorFactor":[0,-0.1,1]}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionColorFactor":[0,1,1.1]}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionTexture":{"index":1}}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionColorTexture":false}}""",
            """{"KHR_materials_dispersion":[]}""",
            """{"KHR_materials_dispersion":{"dispersion":"0.5"},"KHR_materials_volume":{}}""",
            """{"KHR_materials_dispersion":{"dispersion":-0.01},"KHR_materials_volume":{}}""",
            """{"KHR_materials_dispersion":{"dispersion":1e10000},"KHR_materials_volume":{}}""",
            """{"KHR_materials_dispersion":{"dispersion":0.5}}""",
            """{"KHR_materials_retroreflection":[]}""",
            """{"KHR_materials_retroreflection":{"retroreflectionFactor":"0.5"}}""",
            """{"KHR_materials_retroreflection":{"retroreflectionFactor":-0.1}}""",
            """{"KHR_materials_retroreflection":{"retroreflectionFactor":1.1}}""",
            """{"KHR_materials_retroreflection":{"retroreflectionFactor":1e10000}}""",
            """{"KHR_materials_retroreflection":{"retroreflectionTexture":{"index":1}}}""",
            """{"KHR_materials_retroreflection":{"retroreflectionTexture":false}}"""
        )
        invalidMaterialExtensions.forEach { extensions ->
            val invalid = materialGlb(extensions)
            assertEquals("Invalid material extensions $extensions", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid file material extensions $extensions", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf(
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionFactor":0,"diffuseTransmissionColorFactor":[0,0,0],"diffuseTransmissionTexture":{"index":0},"diffuseTransmissionColorTexture":{"index":0}}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionFactor":1,"diffuseTransmissionColorFactor":[1,0.5,1]}}""",
            """{"KHR_materials_dispersion":{"dispersion":0},"KHR_materials_volume":{}}""",
            """{"KHR_materials_dispersion":{"dispersion":2.04},"KHR_materials_volume":{}}""",
            """{"KHR_materials_dispersion":{"dispersion":1e100},"KHR_materials_volume":{}}""",
            """{"KHR_materials_diffuse_transmission":{"diffuseTransmissionFactor":0.5},"KHR_materials_dispersion":{"dispersion":0.3},"KHR_materials_volume":{}}""",
            """{"KHR_materials_retroreflection":{"retroreflectionFactor":0,"retroreflectionTexture":{"index":0}}}""",
            """{"KHR_materials_retroreflection":{"retroreflectionFactor":1}}"""
        ).forEach { extensions ->
            val valid = materialGlb(extensions)
            assertEquals("Valid material extensions $extensions", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals("Valid file material extensions $extensions", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }

        listOf("KHR_materials_unlit", "KHR_materials_pbrSpecularGlossiness").forEach { incompatible ->
            for (extensionName in listOf("KHR_materials_diffuse_transmission", "KHR_materials_dispersion", "KHR_materials_retroreflection")) {
                val otherExtensions = if (extensionName == "KHR_materials_dispersion") ",\"KHR_materials_volume\":{}" else ""
                val invalid = materialGlb(
                    """{"$extensionName":{}$otherExtensions,"$incompatible":{}}"""
                )
                assertEquals("$extensionName incompatible with $incompatible", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            }
        }

        fun meshGlb(attributes: String): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "extensionsUsed":["KHR_materials_diffuse_transmission","KHR_materials_retroreflection"],
                 "buffers":[{"byteLength":28}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":8},
                                {"buffer":0,"byteOffset":20,"byteLength":8}],
                 "accessors":[
                   {"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                   {"bufferView":1,"componentType":5126,"count":1,"type":"VEC2"},
                   {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                 "images":[{"uri":"translucent.png"}],"textures":[{"source":0}],
                 "materials":[{"extensions":{
                   "KHR_materials_diffuse_transmission":{"diffuseTransmissionColorTexture":{"index":0,"texCoord":1}},
                   "KHR_materials_retroreflection":{"retroreflectionTexture":{"index":0,"texCoord":1}}}}],
                 "meshes":[{"primitives":[{"attributes":$attributes,"material":0,"mode":0}]}]}
            """.trimIndent(),
            binSize = 28
        )
        val missingUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""")
        val presentUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""")
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(presentUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(presentUv)).parseStatus)
    }

    @Test
    fun `KHR material variants and unlit extensions follow Khronos schemas`() {
        fun variantsRootGlb(extensionObject: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"extensions":{"KHR_materials_variants":$extensionObject}}""",
            binSize = 0
        )

        listOf(
            "true",
            "{}",
            """{"variants":[]}""",
            """{"variants":"Red"}""",
            """{"variants":[null]}""",
            """{"variants":[{}]}""",
            """{"variants":[{"name":1}]}"""
        ).forEach { extensionObject ->
            val invalid = variantsRootGlb(extensionObject)
            assertEquals("Invalid variants root payload $extensionObject", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid variants root file payload $extensionObject", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }
        val validRoot = variantsRootGlb("""{"variants":[{"name":""},{"name":"Blue"}]}""")
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validRoot).parseStatus)

        fun primitiveVariantsGlb(primitiveExtension: String, includeRootVariants: Boolean = true): ByteArray {
            val rootExtension = if (includeRootVariants) {
                "\"extensions\":{\"KHR_materials_variants\":{\"variants\":[{\"name\":\"Red\"},{\"name\":\"Blue\"}]}} ,"
            } else {
                ""
            }
            return glbBytes(
                """
                    {"asset":{"version":"2.0"},$rootExtension
                     "buffers":[{"byteLength":12}],"bufferViews":[{"buffer":0,"byteLength":12}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]}],
                     "materials":[{},{}],"meshes":[{"primitives":[
                       {"attributes":{"POSITION":0},"mode":0,
                        "extensions":{"KHR_materials_variants":$primitiveExtension}}]}]}
                """.trimIndent(),
                binSize = 12
            )
        }

        listOf(
            "[]",
            "{}",
            """{"mappings":[]}""",
            """{"mappings":[{}]}""",
            """{"mappings":[{"material":0,"variants":[]}] }""",
            """{"mappings":[{"material":2,"variants":[0]}]}""",
            """{"mappings":[{"material":0,"variants":[2]}]}""",
            """{"mappings":[{"material":0,"variants":[0,0]}]}""",
            """{"mappings":[{"material":0,"variants":[0]},{"material":1,"variants":[0]}]}"""
        ).forEach { primitiveExtension ->
            val invalid = primitiveVariantsGlb(primitiveExtension)
            assertEquals("Invalid variant mappings $primitiveExtension", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid variant mapping file $primitiveExtension", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }
        val missingRootVariants = primitiveVariantsGlb("""{"mappings":[{"material":0,"variants":[0]}]}""", includeRootVariants = false)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingRootVariants).parseStatus)
        val validMappings = primitiveVariantsGlb(
            """{"mappings":[{"material":0,"variants":[0]},{"material":1,"variants":[1]}]}"""
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validMappings).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validMappings)).parseStatus)

        val invalidUnlit = glbBytes(
            """{"asset":{"version":"2.0"},"materials":[{"extensions":{"KHR_materials_unlit":true}}]}""",
            binSize = 0
        )
        val validUnlit = glbBytes(
            """{"asset":{"version":"2.0"},"materials":[{"extensions":{"KHR_materials_unlit":{"vendorHint":"ignored by schema"}}}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidUnlit).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validUnlit).parseStatus)
    }

    @Test
    fun `archived specular glossiness material extension follows Khronos schema`() {
        fun materialGlb(extensionObject: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"images":[{"uri":"legacy.png"}],"textures":[{"source":0}],
               "materials":[{"extensions":{"KHR_materials_pbrSpecularGlossiness":$extensionObject}}]}""",
            binSize = 0
        )

        listOf(
            "[]",
            """{"diffuseFactor":[0,0,1]}""",
            """{"diffuseFactor":[0,0,"x",1]}""",
            """{"diffuseFactor":[0,0,1,1.1]}""",
            """{"diffuseFactor":[0,0,1,1e10000]}""",
            """{"specularFactor":[0,1]}""",
            """{"specularFactor":[0,-0.1,1]}""",
            """{"specularFactor":[0,1.1,1]}""",
            """{"specularFactor":[0,"1",1]}""",
            """{"glossinessFactor":"0.5"}""",
            """{"glossinessFactor":-0.1}""",
            """{"glossinessFactor":1.1}""",
            """{"glossinessFactor":1e10000}""",
            """{"diffuseTexture":{"index":1}}""",
            """{"specularGlossinessTexture":false}"""
        ).forEach { extensionObject ->
            val invalid = materialGlb(extensionObject)
            assertEquals("Invalid specular-glossiness payload $extensionObject", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid specular-glossiness file payload $extensionObject", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf(
            "{}",
            """{"diffuseFactor":[0,0.5,1,1],"specularFactor":[0,0.5,1],"glossinessFactor":0,"diffuseTexture":{"index":0},"specularGlossinessTexture":{"index":0}}""",
            """{"diffuseFactor":[1,1,1,0],"specularFactor":[1,1,1],"glossinessFactor":1}"""
        ).forEach { extensionObject ->
            val valid = materialGlb(extensionObject)
            assertEquals("Valid specular-glossiness payload $extensionObject", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals("Valid specular-glossiness file payload $extensionObject", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }

        fun meshGlb(attributes: String): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "extensionsUsed":["KHR_materials_pbrSpecularGlossiness"],
                 "buffers":[{"byteLength":28}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":8},
                                {"buffer":0,"byteOffset":20,"byteLength":8}],
                 "accessors":[
                   {"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                   {"bufferView":1,"componentType":5126,"count":1,"type":"VEC2"},
                   {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                 "images":[{"uri":"legacy.png"}],"textures":[{"source":0},{"source":0}],
                 "materials":[{"extensions":{"KHR_materials_pbrSpecularGlossiness":
                   {"diffuseTexture":{"index":0},"specularGlossinessTexture":{"index":1,"texCoord":1}}}}],
                 "meshes":[{"primitives":[{"attributes":$attributes,"material":0,"mode":0}]}]}
            """.trimIndent(),
            binSize = 28
        )
        val missingUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""")
        val presentUv = meshGlb("""{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""")
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(presentUv).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(presentUv)).parseStatus)
    }

    @Test
    fun `KHR lights punctual follows schemas and validates node references`() {
        fun lightGlb(rootExtension: String? = null, nodeExtension: String? = null): ByteArray {
            val rootExtensionJson = rootExtension?.let {
                ",\"extensions\":{\"KHR_lights_punctual\":$it}"
            }.orEmpty()
            val nodeExtensionJson = nodeExtension?.let {
                ",\"nodes\":[{\"extensions\":{\"KHR_lights_punctual\":$it}}]"
            }.orEmpty()
            return glbBytes(
                """{"asset":{"version":"2.0"}$rootExtensionJson$nodeExtensionJson}""",
                binSize = 0
            )
        }

        listOf(
            "true",
            "{}",
            """{"lights":[]}""",
            """{"lights":[{}]}""",
            """{"lights":[{"type":1}]}""",
            """{"lights":[{"type":"point","color":[1,1]}]}""",
            """{"lights":[{"type":"point","color":[-0.1,0,1]}]}""",
            """{"lights":[{"type":"point","color":[0,1.1,1]}]}""",
            """{"lights":[{"type":"point","color":[0,0,1e10000]}]}""",
            """{"lights":[{"type":"point","intensity":-0.1}]}""",
            """{"lights":[{"type":"point","intensity":"1"}]}""",
            """{"lights":[{"type":"point","range":0}]}""",
            """{"lights":[{"type":"directional","range":10}]}""",
            """{"lights":[{"type":"spot"}]}""",
            """{"lights":[{"type":"spot","spot":true}]}""",
            """{"lights":[{"type":"spot","spot":{"innerConeAngle":-0.1}}]}""",
            """{"lights":[{"type":"spot","spot":{"innerConeAngle":1.5707963267948966}}]}""",
            """{"lights":[{"type":"spot","spot":{"outerConeAngle":0}}]}""",
            """{"lights":[{"type":"spot","spot":{"outerConeAngle":1.570796326794897}}]}""",
            """{"lights":[{"type":"spot","spot":{"innerConeAngle":0.8,"outerConeAngle":0.7}}]}"""
        ).forEach { extensionObject ->
            val invalid = lightGlb(rootExtension = extensionObject)
            assertEquals("Invalid punctual-light payload $extensionObject", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
            assertEquals("Invalid punctual-light file payload $extensionObject", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
        }

        listOf(
            """{"lights":[{"type":"directional","color":[0,0.5,1]}]}""",
            """{"lights":[{"type":"point","intensity":1e100,"range":0.001}]}""",
            """{"lights":[{"type":"spot","spot":{}}]}""",
            """{"lights":[{"type":"spot","spot":{"innerConeAngle":0.5,"outerConeAngle":1.5707963267948966}}]}""",
            """{"lights":[{"type":"future-light"}]}"""
        ).forEach { extensionObject ->
            val valid = lightGlb(rootExtension = extensionObject)
            assertEquals("Valid punctual-light payload $extensionObject", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals("Valid punctual-light file payload $extensionObject", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }

        val validNode = lightGlb(
            rootExtension = """{"lights":[{"type":"point"}]}""",
            nodeExtension = """{"light":0}"""
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validNode).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validNode)).parseStatus)
        listOf(
            lightGlb(rootExtension = """{"lights":[{"type":"point"}]}""", nodeExtension = "{}"),
            lightGlb(rootExtension = """{"lights":[{"type":"point"}]}""", nodeExtension = """{"light":"0"}"""),
            lightGlb(rootExtension = """{"lights":[{"type":"point"}]}""", nodeExtension = """{"light":1}"""),
            lightGlb(nodeExtension = """{"light":0}""")
        ).forEach { invalid ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
        }
    }

    @Test
    fun `KHR node visibility hoverability and selectability use booleans`() {
        fun nodeExtensionGlb(extensionName: String, payload: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"nodes":[{"extensions":{"$extensionName":$payload}}]}""",
            binSize = 0
        )

        for ((extensionName, propertyName) in listOf(
            "KHR_node_visibility" to "visible",
            "KHR_node_hoverability" to "hoverable",
            "KHR_node_selectability" to "selectable"
        )) {
            listOf(
                "true",
                "{\"$propertyName\":\"false\"}",
                "{\"$propertyName\":1}",
                "{\"$propertyName\":null}"
            ).forEach { payload ->
                val invalid = nodeExtensionGlb(extensionName, payload)
                assertEquals("Invalid $extensionName payload $payload", GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
                assertEquals("Invalid $extensionName file payload $payload", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
            }
            listOf(
                "{}",
                "{\"$propertyName\":true}",
                "{\"$propertyName\":false,\"authoringHint\":\"allowed extra\"}"
            ).forEach { payload ->
                val valid = nodeExtensionGlb(extensionName, payload)
                assertEquals("Valid $extensionName payload $payload", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
                assertEquals("Valid $extensionName file payload $payload", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
            }
        }
    }

    @Test
    fun `KHR texture transform fields follow its extension schema`() {
        val invalidTextureInfos = listOf(
            """{"index":0,"extensions":{"KHR_texture_transform":{"offset":[0]}}}""",
            """{"index":0,"extensions":{"KHR_texture_transform":{"offset":[0,"x"]}}}""",
            """{"index":0,"extensions":{"KHR_texture_transform":{"scale":[1,1,1]}}}""",
            """{"index":0,"extensions":{"KHR_texture_transform":{"rotation":"0"}}}""",
            """{"index":0,"extensions":{"KHR_texture_transform":{"rotation":1e10000}}}""",
            """{"index":0,"extensions":{"KHR_texture_transform":{"texCoord":-1}}}""",
            """{"index":0,"extensions":{"KHR_texture_transform":{"texCoord":1.5}}}""",
            """{"index":0,"extensions":[]}""",
            """{"index":0,"extensions":{"KHR_texture_transform":[]}}"""
        )
        invalidTextureInfos.forEach { textureInfo ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"textures":[{}],"materials":[{"emissiveTexture":$textureInfo}]}""",
                binSize = 0
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val valid = glbBytes(
            """{"asset":{"version":"2.0"},"textures":[{}],"materials":[
               {"emissiveTexture":{"index":0,"extensions":{"KHR_texture_transform":
                 {"offset":[-3.5,10],"scale":[0,-2],"rotation":-100,"texCoord":9}}}}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
    }

    @Test
    fun `KHR texture basisu source must reference an image`() {
        val invalidTextures = listOf(
            """{"extensions":{"KHR_texture_basisu":true}}""",
            """{"extensions":{"KHR_texture_basisu":{}}}""",
            """{"extensions":{"KHR_texture_basisu":{"source":"0"}}}""",
            """{"extensions":{"KHR_texture_basisu":{"source":1}}}""",
            """{"extensions":[]}"""
        )
        invalidTextures.forEach { texture ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"images":[{"uri":"texture.ktx2"}],"textures":[$texture]}""",
                binSize = 0
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val extensionOnly = glbBytes(
            """{"asset":{"version":"2.0"},"extensionsUsed":["KHR_texture_basisu"],
               "extensionsRequired":["KHR_texture_basisu"],"images":[{"uri":"texture.ktx2"}],"textures":[
               {"extensions":{"KHR_texture_basisu":{"source":0}}}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(extensionOnly).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(extensionOnly)).parseStatus)

        val fallback = glbBytes(
            """{"asset":{"version":"2.0"},"extensionsUsed":["KHR_texture_basisu"],
               "images":[{"uri":"fallback.png"},{"uri":"texture.ktx2"}],"textures":[
               {"source":0,"extensions":{"KHR_texture_basisu":{"source":1}}}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(fallback).parseStatus)
    }

    @Test
    fun `sampler filter and wrapping values must be JSON integers`() {
        val invalidSamplers = listOf(
            """{"magFilter":"9729"}""",
            """{"magFilter":9729.5}""",
            """{"minFilter":true}""",
            """{"wrapS":"10497"}""",
            """{"wrapT":10497.25}"""
        )
        invalidSamplers.forEach { sampler ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"samplers":[$sampler]}""",
                binSize = 0
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val valid = glbBytes(
            """{"asset":{"version":"2.0"},"samplers":[
               {"magFilter":9729,"minFilter":9987,"wrapS":10497,"wrapT":33071},
               {"wrapS":123456}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
    }

    @Test
    fun `texture info coordinate and scalar parameters follow glTF constraints`() {
        val invalidTextureInfos = listOf(
            """{"normalTexture":{"index":0,"texCoord":-1}}""",
            """{"normalTexture":{"index":0,"texCoord":1.5}}""",
            """{"normalTexture":{"index":0,"scale":"1"}}""",
            """{"normalTexture":{"index":0,"scale":1e10000}}""",
            """{"occlusionTexture":{"index":0,"strength":-0.01}}""",
            """{"occlusionTexture":{"index":0,"strength":1.01}}""",
            """{"occlusionTexture":{"index":0,"strength":"0.5"}}"""
        )
        invalidTextureInfos.forEach { textureInfo ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"textures":[{}],"materials":[$textureInfo]}""",
                binSize = 0
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
        val valid = glbBytes(
            """{"asset":{"version":"2.0"},"textures":[{}],"materials":[
               {"normalTexture":{"index":0,"scale":-2},
                "occlusionTexture":{"index":0,"strength":1}}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
    }

    @Test
    fun `material textures require their selected TEXCOORD attributes`() {
        fun meshGlb(
            attributes: String,
            texCoord: String = "1",
            transformTexCoord: String? = null
        ): ByteArray {
            val transform = transformTexCoord?.let {
                ",\"extensions\":{\"KHR_texture_transform\":{\"texCoord\":$it}}"
            }.orEmpty()
            return glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":28}],
                     "bufferViews":[{"buffer":0,"byteLength":12},
                                    {"buffer":0,"byteOffset":12,"byteLength":8},
                                    {"buffer":0,"byteOffset":20,"byteLength":8}],
                     "accessors":[
                       {"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                       {"bufferView":1,"componentType":5126,"count":1,"type":"VEC2"},
                       {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                     "textures":[{}],
                     "materials":[{"pbrMetallicRoughness":{"baseColorTexture":{"index":0,"texCoord":$texCoord$transform}}}],
                     "meshes":[{"primitives":[{"attributes":$attributes,"material":0,"mode":0}]}]}
                """.trimIndent(),
                binSize = 28
            )
        }

        val missingTexCoord = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""")
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingTexCoord).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(missingTexCoord)).parseStatus)

        val hasTexCoord1 = meshGlb("""{"POSITION":0,"TEXCOORD_0":1,"TEXCOORD_1":2}""")
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(hasTexCoord1).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(hasTexCoord1)).parseStatus)

        val defaultTexCoord0 = meshGlb("""{"POSITION":0,"TEXCOORD_0":1}""", texCoord = "0")
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(defaultTexCoord0).parseStatus)

        val extensionOverridesCore = meshGlb(
            """{"POSITION":0,"TEXCOORD_0":1}""",
            texCoord = "1",
            transformTexCoord = "0"
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(extensionOverridesCore).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(extensionOverridesCore)).parseStatus)
    }

    @Test
    fun `image URIs and optional MIME types must be well formed strings`() {
        val invalidImages = listOf(
            """{"uri":7}""",
            """{"uri":"textures/image name.png"}""",
            """{"uri":"textures/%GG.png"}""",
            """{"uri":"textures/image.png","mimeType":false}""",
            """{"uri":"textures/image.png","mimeType":" "}"""
        )
        invalidImages.forEach { image ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"images":[$image]}""",
                binSize = 0
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val valid = glbBytes(
            """{"asset":{"version":"2.0"},"images":[
               {"uri":"../textures/base%20color.png"},
               {"uri":"data:image/png;base64,AAAA","mimeType":"image/png"}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
    }

    @Test
    fun `buffer views cannot mix data kinds and byte stride is vertex-only`() {
        val interleavedAttributes = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":72}],
               "bufferViews":[{"buffer":0,"byteLength":72,"byteStride":24,"target":34962}],
               "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
                            {"bufferView":0,"byteOffset":12,"componentType":5126,"count":3,"type":"VEC3"}],
               "meshes":[{"primitives":[{"attributes":{"POSITION":0,"NORMAL":1}}]}]}""",
            binSize = 72
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(interleavedAttributes).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(interleavedAttributes)).parseStatus)

        val invalidCases = listOf(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":48}],
               "bufferViews":[{"buffer":0,"byteLength":36}],
               "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
                            {"bufferView":0,"componentType":5121,"count":3,"type":"SCALAR"}],
               "meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}]}""",
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":48}],
               "bufferViews":[{"buffer":0,"byteLength":12}],
               "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"}],
               "images":[{"bufferView":0,"mimeType":"image/png"}]}""",
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":48}],
               "bufferViews":[{"buffer":0,"byteLength":12,"target":34962}],
               "images":[{"bufferView":0,"mimeType":"image/png"}]}""",
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":48}],
               "bufferViews":[{"buffer":0,"byteLength":12,"byteStride":4}],
               "images":[{"bufferView":0,"mimeType":"image/png"}]}""",
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":48}],
               "bufferViews":[{"buffer":0,"byteLength":24,"target":34962}],
               "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                            {"bufferView":0,"byteOffset":12,"componentType":5126,"count":1,"type":"VEC3"}],
               "meshes":[{"primitives":[{"mode":0,"attributes":{"POSITION":0,"NORMAL":1}}]}]}""",
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":48}],
               "bufferViews":[{"buffer":0,"byteLength":12,"byteStride":16}],
               "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"}],
               "meshes":[{"primitives":[{"mode":0,"attributes":{"POSITION":0}}]}]}"""
        )
        invalidCases.forEach { json ->
            val bytes = glbBytes(json, binSize = 48)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `node scene and skin references must resolve`() {
        val invalidGraphs = listOf(
            """{"asset":{"version":"2.0"},"nodes":[{"mesh":1}],"meshes":[{}]}""",
            """{"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[1]}],"nodes":[{}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{}],"skins":[{"joints":[1]}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{"skin":0}],"skins":[{"joints":[0]}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{"children":[0]}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{"children":[2]},{"children":[2]},{}]}""",
            """{"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[1]}],"nodes":[{"children":[1]},{}]}"""
        )
        invalidGraphs.forEach { json ->
            val bytes = glbBytes(json, binSize = 0)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `skin skeleton must be an ancestor of every joint`() {
        val validHierarchies = listOf(
            """{"asset":{"version":"2.0"},"nodes":[{"children":[1,2]},{},{}],
               "skins":[{"joints":[1,2],"skeleton":0}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{"children":[1]},{"children":[2]},{}],
               "skins":[{"joints":[0,2],"skeleton":0}]}"""
        )
        validHierarchies.forEach { json ->
            val bytes = glbBytes(json, binSize = 0)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val invalidHierarchies = listOf(
            """{"asset":{"version":"2.0"},"nodes":[{},{}],"skins":[{"joints":[1],"skeleton":0}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{"children":[1,2]},{},{}],
               "skins":[{"joints":[1,2],"skeleton":1}]}"""
        )
        invalidHierarchies.forEach { json ->
            val bytes = glbBytes(json, binSize = 0)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `node transforms enforce TRS shape quaternion and matrix rules`() {
        val validNodes = listOf(
            "{}",
            """{"translation":[1,2,3],"rotation":[0,0,0,1],"scale":[1,1,1]}""",
            """{"matrix":[1,0,0,0,0,1,0,0,0,0,1,0,3,4,5,1]}""",
            """{"matrix":[-1,0,0,0,0,2,0,0,0,0,3,0,0,0,0,1]}"""
        )
        validNodes.forEach { node ->
            val bytes = glbBytes("""{"asset":{"version":"2.0"},"nodes":[$node]}""", binSize = 0)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val invalidNodes = listOf(
            """{"matrix":[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1],"translation":[0,0,0]}""",
            """{"translation":[0,0]}""",
            """{"scale":[1,"1",1]}""",
            """{"rotation":[0,0,0,0]}""",
            """{"rotation":[0,0,0,1,0]}""",
            """{"matrix":[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0]}""",
            """{"matrix":[1,0,0,1,0,1,0,0,0,0,1,0,0,0,0,1]}""",
            """{"matrix":[1,0,0,0,0.5,1,0,0,0,0,1,0,0,0,0,1]}"""
        )
        invalidNodes.forEach { node ->
            val bytes = glbBytes("""{"asset":{"version":"2.0"},"nodes":[$node]}""", binSize = 0)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `scene roots are unique within each scene but reusable across scenes`() {
        val duplicateRoots = glbBytes(
            """{"asset":{"version":"2.0"},"nodes":[{}],"scenes":[{"nodes":[0,0]}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(duplicateRoots).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(duplicateRoots)).parseStatus)

        val reusedRoot = glbBytes(
            """{"asset":{"version":"2.0"},"nodes":[{}],"scenes":[{"nodes":[0]},{"nodes":[0]}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(reusedRoot).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(reusedRoot)).parseStatus)
    }

    @Test
    fun `animation objects require non-empty channels and samplers`() {
        val invalidAnimations = listOf(
            """{"samplers":[{}]}""",
            """{"channels":[{}]}""",
            """{"channels":[],"samplers":[{}]}""",
            """{"channels":[{}],"samplers":[]}"""
        )
        invalidAnimations.forEach { animation ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"animations":[$animation]}""",
                binSize = 0
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `animation channels must resolve sampler and accessor references`() {
        val invalidAnimations = listOf(
            """{"channels":[{"target":{"node":0,"path":"rotation"},"sampler":1}],"samplers":[{"input":0,"output":1}]}""",
            """{"channels":[{"target":{"node":0,"path":"rotation"},"sampler":0}],"samplers":[{"input":0,"output":2}]}"""
        )
        invalidAnimations.forEach { animation ->
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"nodes":[{}],"buffers":[{"byteLength":20}],
                     "bufferViews":[{"buffer":0,"byteLength":4},{"buffer":0,"byteOffset":4,"byteLength":16}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"SCALAR"},
                                  {"bufferView":1,"componentType":5126,"count":1,"type":"VEC4"}],
                     "animations":[$animation]}
                """.trimIndent(),
                binSize = 20
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `animation channels enforce output accessor and interpolation rules`() {
        fun animationGlb(
            path: String,
            outputAccessor: String,
            interpolation: String? = null,
            node: String = "{}",
            inputCount: Int = 2,
            rotationUnit: Boolean = true,
            finiteOutput: Boolean = true
        ): ByteArray {
            val interpolationJson = interpolation?.let { ",\"interpolation\":\"$it\"" } ?: ""
            val inputMaximum = if (inputCount == 1) 0 else 1
            val json = """
                {"asset":{"version":"2.0"},"nodes":[$node],"buffers":[{"byteLength":96}],
                 "bufferViews":[{"buffer":0,"byteLength":8},
                                {"buffer":0,"byteOffset":8,"byteLength":88}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":$inputCount,"type":"SCALAR","min":[0],"max":[$inputMaximum]},
                              {"bufferView":1,$outputAccessor}],
                 "animations":[{"samplers":[{"input":0,"output":1$interpolationJson}],
                   "channels":[{"sampler":0,"target":{"node":0,"path":"$path"}}]}]}
            """.trimIndent()
            val bytes = glbBytes(json, binSize = 96)
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
                val binStart = 20 + jsonLength + 8
                position(binStart)
                putFloat(0f)
                if (inputCount > 1) putFloat(1f)
                if (path == "rotation") {
                    val componentType = Regex("\\\"componentType\\\":(\\d+)")
                        .find(outputAccessor)!!.groupValues[1].toInt()
                    val outputCount = Regex("\\\"count\\\":(\\d+)")
                        .find(outputAccessor)!!.groupValues[1].toInt()
                    position(binStart + 8)
                    repeat(outputCount) {
                        when (componentType) {
                            5126 -> {
                                putFloat(0f); putFloat(0f); putFloat(0f)
                                putFloat(if (rotationUnit) 1f else 0f)
                            }
                            5121 -> {
                                put(0.toByte()); put(0.toByte()); put(0.toByte())
                                put((if (rotationUnit) 0xff else 0).toByte())
                            }
                        }
                    }
                } else if (!finiteOutput) {
                    position(binStart + 8)
                    putFloat(Float.NaN)
                }
            }
            return bytes
        }

        val validCases = listOf(
            animationGlb("translation", "\"componentType\":5126,\"count\":2,\"type\":\"VEC3\""),
            animationGlb("rotation", "\"componentType\":5126,\"count\":2,\"type\":\"VEC4\"", "STEP"),
            animationGlb("rotation", "\"componentType\":5121,\"normalized\":true,\"count\":2,\"type\":\"VEC4\""),
            animationGlb("scale", "\"componentType\":5126,\"count\":6,\"type\":\"VEC3\"", "CUBICSPLINE")
        )
        validCases.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val invalidCases = listOf(
            animationGlb("translation", "\"componentType\":5126,\"count\":2,\"type\":\"VEC4\""),
            animationGlb("translation", "\"componentType\":5126,\"count\":1,\"type\":\"VEC3\""),
            animationGlb("translation", "\"componentType\":5121,\"normalized\":true,\"count\":2,\"type\":\"VEC3\""),
            animationGlb("rotation", "\"componentType\":5126,\"count\":2,\"type\":\"VEC3\""),
            animationGlb("rotation", "\"componentType\":5121,\"count\":2,\"type\":\"VEC4\""),
            animationGlb("rotation", "\"componentType\":5126,\"count\":2,\"type\":\"VEC4\"", rotationUnit = false),
            animationGlb("translation", "\"componentType\":5126,\"count\":2,\"type\":\"VEC3\"", finiteOutput = false),
            animationGlb("translation", "\"componentType\":5126,\"count\":6,\"type\":\"VEC3\"", "CUBIC"),
            animationGlb("translation", "\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"", "CUBICSPLINE", inputCount = 1),
            animationGlb("translation", "\"componentType\":5126,\"count\":2,\"type\":\"VEC3\"", "CUBICSPLINE", "{\"matrix\":[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]}")
        )
        invalidCases.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `KHR animation pointer validates targets shapes and duplicate properties`() {
        fun pointerGlb(
            pointer: String = "/materials/0/emissiveFactor",
            path: String = "pointer",
            nodeField: String = "",
            outputType: String = "VEC3",
            outputCount: Int = 2,
            outputComponentType: Int = 5126,
            interpolation: String? = null,
            materialIor: String = "\"ior\":1.5",
            visibleProperty: String = "\"visible\":true",
            duplicateChannel: Boolean = false
        ): ByteArray {
            val secondChannel = if (duplicateChannel) {
                ", {\"sampler\":0,\"target\":{\"path\":\"$path\",\"extensions\":{\"KHR_animation_pointer\":{\"pointer\":\"$pointer\"}}}}"
            } else {
                ""
            }
            val interpolationJson = interpolation?.let { ",\"interpolation\":\"$it\"" } ?: ""
            val json = """
                {"asset":{"version":"2.0"},"extensionsUsed":["KHR_animation_pointer","KHR_node_visibility","KHR_materials_ior"],
                 "nodes":[{"extensions":{"KHR_node_visibility":{$visibleProperty}}}],
                 "materials":[{"emissiveFactor":[0,0,0],"extensions":{"KHR_materials_ior":{$materialIor}},"extras":{"animatedValues":[0,0]}}],"buffers":[{"byteLength":32}],
                 "bufferViews":[{"buffer":0,"byteLength":8},{"buffer":0,"byteOffset":8,"byteLength":24}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"SCALAR","min":[0],"max":[1]},
                              {"bufferView":1,"componentType":$outputComponentType,"count":$outputCount,"type":"$outputType"}],
                 "animations":[{"samplers":[{"input":0,"output":1$interpolationJson}],
                   "channels":[{"sampler":0,"target":{$nodeField"path":"$path","extensions":{"KHR_animation_pointer":{"pointer":"$pointer"}}}}$secondChannel]}]}
            """.trimIndent()
            val bytes = glbBytes(json, binSize = 32)
            val binStart = 20 + ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12) + 8
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
                position(binStart)
                putFloat(0f); putFloat(1f)
                repeat(6) { putFloat(0f) }
            }
            return bytes
        }
        val validCases = listOf(
            pointerGlb(),
            pointerGlb(outputComponentType = 5123),
            pointerGlb(
                pointer = "/nodes/0/translation",
                outputType = "VEC3"
            ),
            pointerGlb(
                pointer = "/materials/0/pbrMetallicRoughness/metallicFactor",
                outputType = "SCALAR"
            ),
            pointerGlb(
                pointer = "/materials/0/extensions/KHR_materials_ior/ior",
                outputType = "SCALAR"
            ),
            pointerGlb(
                pointer = "/materials/0/extensions/KHR_materials_ior/ior",
                outputType = "SCALAR",
                materialIor = ""
            ),
            pointerGlb(
                pointer = "/nodes/0/extensions/KHR_node_visibility/visible",
                outputType = "SCALAR",
                outputComponentType = 5121,
                interpolation = "STEP",
                visibleProperty = ""
            ),
            pointerGlb(
                pointer = "/materials/0/extras/animatedValues",
                outputType = "VEC2",
                outputCount = 2
            )
        )
        validCases.forEach { valid ->
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        }

        val invalid = listOf(
            pointerGlb(pointer = "materials/0/emissiveFactor"),
            pointerGlb(pointer = "/materials/1/emissiveFactor"),
            pointerGlb(pointer = "/materials/0/name"),
            pointerGlb(pointer = "/materials/0/emissiveFactor/0", outputType = "SCALAR"),
            pointerGlb(path = "translation"),
            pointerGlb(nodeField = "\"node\":0,"),
            pointerGlb(outputType = "VEC4"),
            pointerGlb(outputCount = 1),
            pointerGlb(duplicateChannel = true)
        )
        invalid.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `weight animation output count matches mesh morph targets`() {
        fun weightsAnimationGlb(outputCount: Int): ByteArray {
            val json = """
                {"asset":{"version":"2.0"},"nodes":[{"mesh":0}],"buffers":[{"byteLength":40}],
                 "bufferViews":[{"buffer":0,"byteLength":8},
                                {"buffer":0,"byteOffset":8,"byteLength":8},
                                {"buffer":0,"byteOffset":16,"byteLength":12},
                                {"buffer":0,"byteOffset":28,"byteLength":12}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"SCALAR","min":[0],"max":[1]},
                              {"bufferView":1,"componentType":5126,"count":$outputCount,"type":"SCALAR"},
                              {"bufferView":2,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                              {"bufferView":3,"componentType":5126,"count":1,"type":"VEC3"}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":2},"targets":[{"POSITION":3}]}]}],
                 "animations":[{"samplers":[{"input":0,"output":1}],
                   "channels":[{"sampler":0,"target":{"node":0,"path":"weights"}}]}]}
            """.trimIndent()
            val bytes = glbBytes(json, binSize = 40)
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
                position(20 + jsonLength + 8)
                putFloat(0f)
                putFloat(1f)
            }
            return bytes
        }

        val valid = weightsAnimationGlb(outputCount = 2)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        val invalid = weightsAnimationGlb(outputCount = 1)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)
    }

    @Test
    fun `sparse animation outputs validate effective values after replacements`() {
        fun sparseRotationGlb(
            indices: List<Int>,
            quaternionW: List<Float>,
            includeBase: Boolean
        ): ByteArray {
            require(indices.isNotEmpty() && indices.size == quaternionW.size)
            val baseOffset = 8
            val baseLength = if (includeBase) 32 else 0
            val indicesOffset = baseOffset + baseLength
            val valuesOffset = (indicesOffset + indices.size + 3) / 4 * 4
            val valuesLength = quaternionW.size * 16
            val binSize = valuesOffset + valuesLength
            val indexViewIndex = if (includeBase) 2 else 1
            val valuesViewIndex = indexViewIndex + 1
            val baseView = if (includeBase) """,{"buffer":0,"byteOffset":$baseOffset,"byteLength":$baseLength}""" else ""
            val baseAccessorField = if (includeBase) "\"bufferView\":1," else ""
            val json = """
                {"asset":{"version":"2.0"},"nodes":[{}],"buffers":[{"byteLength":$binSize}],
                 "bufferViews":[{"buffer":0,"byteLength":8}$baseView,
                                {"buffer":0,"byteOffset":$indicesOffset,"byteLength":${indices.size}},
                                {"buffer":0,"byteOffset":$valuesOffset,"byteLength":$valuesLength}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"SCALAR","min":[0],"max":[1]},
                              {$baseAccessorField"componentType":5126,"count":2,"type":"VEC4",
                               "sparse":{"count":${indices.size},
                                 "indices":{"bufferView":$indexViewIndex,"componentType":5121},
                                 "values":{"bufferView":$valuesViewIndex}}}],
                 "animations":[{"samplers":[{"input":0,"output":1}],
                   "channels":[{"sampler":0,"target":{"node":0,"path":"rotation"}}]}]}
            """.trimIndent()
            val bytes = glbBytes(json, binSize)
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val binStart = 20 + jsonLength + 8
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
                position(binStart)
                putFloat(0f).putFloat(1f)
                position(binStart + indicesOffset)
                indices.forEach { put(it.toByte()) }
                position(binStart + valuesOffset)
                quaternionW.forEach { w -> putFloat(0f).putFloat(0f).putFloat(0f).putFloat(w) }
            }
            return bytes
        }

        val validReplacementOverInvalidBase = sparseRotationGlb(
            indices = listOf(0, 1), quaternionW = listOf(1f, 1f), includeBase = true
        )
        val validReplacementOverImplicitZeros = sparseRotationGlb(
            indices = listOf(0, 1), quaternionW = listOf(1f, 1f), includeBase = false
        )
        listOf(validReplacementOverInvalidBase, validReplacementOverImplicitZeros).forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val invalidOutputs = listOf(
            sparseRotationGlb(indices = listOf(0), quaternionW = listOf(1f), includeBase = false),
            sparseRotationGlb(indices = listOf(0, 1), quaternionW = listOf(0f, 1f), includeBase = false),
            sparseRotationGlb(indices = listOf(0, 1), quaternionW = listOf(Float.NaN, 1f), includeBase = false),
            sparseRotationGlb(indices = listOf(0), quaternionW = listOf(1f), includeBase = true)
        )
        invalidOutputs.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `animation sampler inputs enforce glTF accessor rules`() {
        fun animationGlb(
            inputAccessor: String,
            inputViewProperties: String = "",
            timestamps: List<Float> = listOf(0f, 1f)
        ): ByteArray {
            val json = """
                {"asset":{"version":"2.0"},"nodes":[{}],"buffers":[{"byteLength":40}],
                 "bufferViews":[{"buffer":0,"byteLength":16$inputViewProperties},
                                {"buffer":0,"byteOffset":16,"byteLength":24}],
                 "accessors":[$inputAccessor,
                              {"bufferView":1,"componentType":5126,"count":2,"type":"VEC3"}],
                 "animations":[{"samplers":[{"input":0,"output":1}],
                   "channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]}]}
            """.trimIndent()
            val bytes = glbBytes(json, binSize = 40)
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val binData = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            binData.position(20 + jsonLength + 8)
            timestamps.forEach { binData.putFloat(it) }
            return bytes
        }

        val validInput = "\"bufferView\":0,\"componentType\":5126,\"count\":2,\"type\":\"SCALAR\",\"min\":[0],\"max\":[1]"
        val valid = animationGlb("{$validInput}")
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        val invalidInputs = listOf(
            "\"bufferView\":0,\"componentType\":5126,\"count\":2,\"type\":\"VEC2\",\"min\":[0,0],\"max\":[1,1]",
            "\"bufferView\":0,\"componentType\":5123,\"count\":2,\"type\":\"SCALAR\",\"min\":[0],\"max\":[1]",
            "\"bufferView\":0,\"componentType\":5126,\"count\":2,\"type\":\"SCALAR\"",
            "\"componentType\":5126,\"count\":2,\"type\":\"SCALAR\",\"min\":[0],\"max\":[0]",
            "\"bufferView\":0,\"componentType\":5126,\"count\":2,\"type\":\"SCALAR\",\"min\":[-1],\"max\":[1]",
            "\"bufferView\":0,\"componentType\":5126,\"count\":2,\"type\":\"SCALAR\",\"min\":[1],\"max\":[0]"
        )
        val invalidTimestampGlbs = listOf(
            listOf(0f, 0f),
            listOf(1f, 0f),
            listOf(-1f, 0f),
            listOf(Float.NaN, 1f),
            listOf(0f, 2f)
        ).map { timestamps -> animationGlb("{$validInput}", timestamps = timestamps) }
        val invalidGlbs = invalidInputs.map { animationGlb("{$it}") } + invalidTimestampGlbs + listOf(
            animationGlb("{$validInput}", inputViewProperties = ",\"byteStride\":4"),
            animationGlb("{$validInput}", inputViewProperties = ",\"target\":34962")
        )
        invalidGlbs.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `dense FLOAT vertex attributes reject non-finite values and invalid COLOR_0 ranges`() {
        fun fixture(color: List<Float>): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":24}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":12,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3",
                                   "min":[0,0,0],"max":[0,0,0]},
                                  {"bufferView":1,"componentType":5126,"count":1,"type":"VEC3"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"COLOR_0":1},"mode":0}]}]}
                """.trimIndent(),
                binSize = 24
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 12)
            color.forEach { bin.putFloat(it) }
            return bytes
        }

        val valid = fixture(listOf(0f, 0.5f, 1f))
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        val invalidColors = listOf(
            listOf(-0.01f, 0.5f, 1f),
            listOf(0f, 1.01f, 1f),
            listOf(Float.NaN, 0.5f, 1f),
            listOf(0f, Float.POSITIVE_INFINITY, 1f)
        ).map { values -> fixture(values) }
        invalidColors.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        fun sparseColorFixture(color: List<Float>): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":28}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":4},
                                    {"buffer":0,"byteOffset":16,"byteLength":12}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3",
                                   "min":[0,0,0],"max":[0,0,0]},
                                  {"componentType":5126,"count":1,"type":"VEC3",
                                   "sparse":{"count":1,"indices":{"bufferView":1,"componentType":5121},
                                             "values":{"bufferView":2}}}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"COLOR_0":1},"mode":0}]}]}
                """.trimIndent(),
                binSize = 28
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 16)
            color.forEach { bin.putFloat(it) }
            return bytes
        }
        val validSparseColor = sparseColorFixture(listOf(0f, 0.5f, 1f))
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validSparseColor).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validSparseColor)).parseStatus)
        listOf(
            sparseColorFixture(listOf(-0.1f, 0.5f, 1f)),
            sparseColorFixture(listOf(0f, 1.1f, 1f)),
            sparseColorFixture(listOf(Float.NaN, 0.5f, 1f))
        ).forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val replacedInvalidBase = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":40}],
                 "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                {"buffer":0,"byteOffset":12,"byteLength":12,"target":34962},
                                {"buffer":0,"byteOffset":24,"byteLength":4},
                                {"buffer":0,"byteOffset":28,"byteLength":12}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3",
                               "min":[0,0,0],"max":[0,0,0]},
                              {"bufferView":1,"componentType":5126,"count":1,"type":"VEC3",
                               "sparse":{"count":1,"indices":{"bufferView":2,"componentType":5121},
                                         "values":{"bufferView":3}}}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0,"COLOR_0":1},"mode":0}]}]}
            """.trimIndent(),
            binSize = 40
        )
        val replacedBinLength = ByteBuffer.wrap(replacedInvalidBase).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val replacedBin = ByteBuffer.wrap(replacedInvalidBase).order(ByteOrder.LITTLE_ENDIAN)
        replacedBin.position(20 + replacedBinLength + 8 + 12)
        listOf(2f, 0f, 0f).forEach { replacedBin.putFloat(it) }
        replacedBin.position(20 + replacedBinLength + 8 + 28)
        listOf(0f, 0.5f, 1f).forEach { replacedBin.putFloat(it) }
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(replacedInvalidBase).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(replacedInvalidBase)).parseStatus)

        fun weightFixture(weights: List<Float>): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":32}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":4,"target":34962,"byteStride":4},
                                    {"buffer":0,"byteOffset":16,"byteLength":16,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3",
                                   "min":[0,0,0],"max":[0,0,0]},
                                  {"bufferView":1,"componentType":5121,"count":1,"type":"VEC4"},
                                  {"bufferView":2,"componentType":5126,"count":1,"type":"VEC4"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"JOINTS_0":1,"WEIGHTS_0":2},"mode":0}]}]}
                """.trimIndent(),
                binSize = 32
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 12)
            byteArrayOf(0, 1, 2, 3).forEach { bin.put(it) }
            bin.position(20 + jsonLength + 8 + 16)
            weights.forEach { bin.putFloat(it) }
            return bytes
        }
        val validWeights = weightFixture(listOf(0.25f, 0.25f, 0.25f, 0.25f))
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validWeights).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validWeights)).parseStatus)
        val negativeWeight = weightFixture(listOf(0.5f, -0.1f, 0.3f, 0.3f))
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(negativeWeight).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(negativeWeight)).parseStatus)

        fun tangentFixture(handedness: Float): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":28}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":16,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3",
                                   "min":[0,0,0],"max":[0,0,0]},
                                  {"bufferView":1,"componentType":5126,"count":1,"type":"VEC4"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"TANGENT":1},"mode":0}]}]}
                """.trimIndent(),
                binSize = 28
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 12)
            listOf(1f, 0f, 0f, handedness).forEach { bin.putFloat(it) }
            return bytes
        }
        listOf(-1f, 1f).forEach { handedness ->
            val bytes = tangentFixture(handedness)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }
        listOf(0f, 2f).forEach { handedness ->
            val bytes = tangentFixture(handedness)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `skinned meshes enforce joint ranges and unique active influences`() {
        fun fixture(weights: List<Float>): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":32}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":4,"target":34962,"byteStride":4},
                                    {"buffer":0,"byteOffset":16,"byteLength":16,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":1,"componentType":5121,"count":1,"type":"VEC4"},
                                  {"bufferView":2,"componentType":5126,"count":1,"type":"VEC4"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"JOINTS_0":1,"WEIGHTS_0":2},"mode":0}]}]}
                """.trimIndent(),
                binSize = 32
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 12)
            listOf(1, 1, 2, 3).forEach { bin.put(it.toByte()) }
            bin.position(20 + jsonLength + 8 + 16)
            weights.forEach { bin.putFloat(it) }
            return bytes
        }

        val repeatedZeroInfluence = fixture(listOf(0.5f, 0f, 0.5f, 0f))
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(repeatedZeroInfluence).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(repeatedZeroInfluence)).parseStatus)

        val repeatedActiveInfluence = fixture(listOf(0.5f, 0.5f, 0f, 0f))
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(repeatedActiveInfluence).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(repeatedActiveInfluence)).parseStatus)

        fun skinnedFixture(jointIndex: Int): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"nodes":[{"mesh":0,"skin":0},{}],
                     "skins":[{"joints":[1]}],"buffers":[{"byteLength":32}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":4,"target":34962,"byteStride":4},
                                    {"buffer":0,"byteOffset":16,"byteLength":16,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":1,"componentType":5121,"count":1,"type":"VEC4"},
                                  {"bufferView":2,"componentType":5126,"count":1,"type":"VEC4"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"JOINTS_0":1,"WEIGHTS_0":2},"mode":0}]}]}
                """.trimIndent(),
                binSize = 32
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 12)
            listOf(jointIndex, 0, 0, 0).forEach { bin.put(it.toByte()) }
            bin.position(20 + jsonLength + 8 + 16)
            listOf(1f, 0f, 0f, 0f).forEach { bin.putFloat(it) }
            return bytes
        }
        val missingSkinAttributes = glbBytes(
            """
                {"asset":{"version":"2.0"},"nodes":[{"mesh":0,"skin":0},{}],
                 "skins":[{"joints":[1]}],"buffers":[{"byteLength":12}],
                 "bufferViews":[{"buffer":0,"byteLength":12}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}
            """.trimIndent(),
            binSize = 12
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(missingSkinAttributes).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(missingSkinAttributes)).parseStatus)

        val inRange = skinnedFixture(jointIndex = 0)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(inRange).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(inRange)).parseStatus)
        val outOfRange = skinnedFixture(jointIndex = 1)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(outOfRange).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(outOfRange)).parseStatus)

        fun quantizedWeights(lastWeight: Int): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":36}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":4,"byteStride":4,"target":34962},
                                    {"buffer":0,"byteOffset":16,"byteLength":4,"byteStride":4,"target":34962},
                                    {"buffer":0,"byteOffset":20,"byteLength":8,"byteStride":8,"target":34962},
                                    {"buffer":0,"byteOffset":28,"byteLength":8,"byteStride":8,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":1,"componentType":5121,"count":1,"type":"VEC4"},
                                  {"bufferView":2,"componentType":5121,"count":1,"type":"VEC4","normalized":true},
                                  {"bufferView":3,"componentType":5123,"count":1,"type":"VEC4"},
                                  {"bufferView":4,"componentType":5123,"count":1,"type":"VEC4","normalized":true}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"JOINTS_0":1,"WEIGHTS_0":2,"JOINTS_1":3,"WEIGHTS_1":4},"mode":0}]}]}
                """.trimIndent(),
                binSize = 36
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 12)
            listOf(0, 1, 2, 3).forEach { bin.put(it.toByte()) }
            bin.position(20 + jsonLength + 8 + 16)
            listOf(1, 4, 16, 64).forEach { bin.put(it.toByte()) }
            bin.position(20 + jsonLength + 8 + 20)
            listOf(4, 5, 6, 7).forEach { bin.putShort(it.toShort()) }
            bin.position(20 + jsonLength + 8 + 28)
            listOf(640, 2080, 8200, lastWeight).forEach { bin.putShort(it.toShort()) }
            return bytes
        }
        val exactQuantizedSum = quantizedWeights(lastWeight = 32770)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(exactQuantizedSum).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(exactQuantizedSum)).parseStatus)
        val shortQuantizedSum = quantizedWeights(lastWeight = 32769)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(shortQuantizedSum).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(shortQuantizedSum)).parseStatus)
    }

    @Test
    fun `skin joints need a shared ancestor present in each instance scene`() {
        val jointsWithoutCommonAncestor = glbBytes(
            """
                {"asset":{"version":"2.0"},"nodes":[{},{}],
                 "skins":[{"joints":[0,1]}]}
            """.trimIndent(),
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(jointsWithoutCommonAncestor).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(jointsWithoutCommonAncestor)).parseStatus)

        fun skinnedScene(nodes: String, sceneRoots: String, jointIndex: Int): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"nodes":$nodes,"scenes":[{"nodes":$sceneRoots}],
                     "skins":[{"joints":[$jointIndex]}],"buffers":[{"byteLength":32}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":4,"byteStride":4,"target":34962},
                                    {"buffer":0,"byteOffset":16,"byteLength":16,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":1,"componentType":5121,"count":1,"type":"VEC4"},
                                  {"bufferView":2,"componentType":5126,"count":1,"type":"VEC4"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"JOINTS_0":1,"WEIGHTS_0":2},"mode":0}]}]}
                """.trimIndent(),
                binSize = 32
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8 + 12)
            repeat(4) { bin.put(0.toByte()) }
            bin.position(20 + jsonLength + 8 + 16)
            listOf(1f, 0f, 0f, 0f).forEach { bin.putFloat(it) }
            return bytes
        }

        val jointAndMeshShareScene = skinnedScene(
            nodes = """[{"children":[1,2]},{"mesh":0,"skin":0},{}]""",
            sceneRoots = "[0]",
            jointIndex = 2
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(jointAndMeshShareScene).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(jointAndMeshShareScene)).parseStatus)

        val jointAncestorOutsideScene = skinnedScene(
            nodes = """[{"mesh":0,"skin":0},{}]""",
            sceneRoots = "[0]",
            jointIndex = 1
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(jointAncestorOutsideScene).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(jointAncestorOutsideScene)).parseStatus)
    }

    @Test
    fun `Khronos arrays with minimum item counts reject empty and missing values`() {
        val emptyRootArrays = listOf(
            "accessors", "animations", "bufferViews", "buffers", "cameras", "images",
            "materials", "meshes", "nodes", "samplers", "scenes", "skins", "textures"
        )
        emptyRootArrays.forEach { key ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"$key":[]}""",
                binSize = 0
            )
            assertEquals("empty root array: $key", GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals("empty root array: $key", GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val invalidNestedArrays = listOf(
            """{"asset":{"version":"2.0"},"meshes":[{}]}""",
            """{"asset":{"version":"2.0"},"meshes":[{"primitives":[]}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{"children":[]}]}""",
            """{"asset":{"version":"2.0"},"nodes":[{}],"scenes":[{"nodes":[]}]}"""
        )
        invalidNestedArrays.forEach { json ->
            val bytes = glbBytes(json, binSize = 0)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `dense integer accessor bounds match raw BIN values`() {
        fun fixture(minimum: List<Int>, maximum: List<Int>): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":4}],
                     "bufferViews":[{"buffer":0,"byteLength":4}],
                     "accessors":[{"bufferView":0,"componentType":5121,"count":3,"type":"SCALAR",
                                   "min":$minimum,"max":$maximum}]}
                """.trimIndent(),
                binSize = 4
            )
            return bytes
        }
        fun assertBoth(label: String, bytes: ByteArray, expected: GlbParser.ParseStatus) {
            assertEquals("$label in-memory", expected, GlbParser.parse(bytes).parseStatus)
            assertEquals("$label file", expected, GlbParser.parse(write(bytes)).parseStatus)
        }

        val noDeclaredBounds = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":4}],
               "bufferViews":[{"buffer":0,"byteLength":4}],
               "accessors":[{"bufferView":0,"componentType":5121,"count":3,"type":"SCALAR"}]}""",
            binSize = 4
        )
        val baselineStatus = GlbParser.parse(noDeclaredBounds).parseStatus
        val boundedStatus = GlbParser.parse(fixture(listOf(0), listOf(0))).parseStatus
        assertEquals("baseline=$baselineStatus, bounded=$boundedStatus", GlbParser.ParseStatus.ANALYZED, boundedStatus)
        assertBoth("byte exact mismatch", fixture(listOf(1), listOf(1)), GlbParser.ParseStatus.INVALID)
        assertBoth("mixed declared bounds", fixture(listOf(0), listOf(1)), GlbParser.ParseStatus.INVALID)

        fun scalarFixture(minimum: Int, maximum: Int): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":4}],
                     "bufferViews":[{"buffer":0,"byteLength":4}],
                     "accessors":[
                       {"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]},
                       {"bufferView":0,"componentType":5123,"count":2,"type":"SCALAR","normalized":true,"min":[$minimum],"max":[$maximum]}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}
                """.trimIndent(),
                binSize = 4
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8)
            bin.putShort(1.toShort())
            bin.putShort(3.toShort())
            return bytes
        }
        assertBoth("ushort scalar exact bounds", scalarFixture(1, 3), GlbParser.ParseStatus.ANALYZED)
        assertBoth("ushort scalar low mismatch", scalarFixture(0, 3), GlbParser.ParseStatus.INVALID)

        fun paddedMatrixFixture(minimum: List<Int>, maximum: List<Int>): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":8}],
                     "bufferViews":[{"buffer":0,"byteLength":8}],
                     "accessors":[{"bufferView":0,"componentType":5121,"count":1,"type":"MAT2",
                                   "min":$minimum,"max":$maximum}]}
                """.trimIndent(),
                binSize = 8
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8)
            // MAT2 UBYTE stores each two-byte column in a four-byte-aligned slot.
            byteArrayOf(2, 9, 0x7f, 0x7f, 4, 7, 0x7f, 0x7f).forEach { value -> bin.put(value) }
            return bytes
        }
        assertBoth("padded matrix exact bounds", paddedMatrixFixture(listOf(2, 9, 4, 7), listOf(2, 9, 4, 7)), GlbParser.ParseStatus.ANALYZED)
        assertBoth("padded matrix mismatch", paddedMatrixFixture(listOf(2, 9, 4, 6), listOf(2, 9, 4, 7)), GlbParser.ParseStatus.INVALID)

        fun unsignedIntFixture(minimum: Long, maximum: Long): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":4}],
                     "bufferViews":[{"buffer":0,"byteLength":4}],
                     "accessors":[{"bufferView":0,"componentType":5125,"count":1,"type":"SCALAR",
                                   "min":[$minimum],"max":[$maximum]}]}
                """.trimIndent(),
                binSize = 4
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8)
            bin.putInt(-1)
            return bytes
        }
        assertBoth("uint exact max", unsignedIntFixture(4294967295L, 4294967295L), GlbParser.ParseStatus.ANALYZED)
        assertBoth("uint low mismatch", unsignedIntFixture(0, 4294967295L), GlbParser.ParseStatus.INVALID)
    }

    @Test
    fun `dense float accessor bounds match BIN values after float rounding`() {
        fun fixture(minimum: String, maximum: String, values: List<Float>): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":${values.size * 4}}],
                     "bufferViews":[{"buffer":0,"byteLength":${values.size * 4}}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":${values.size},"type":"SCALAR",
                                   "min":[$minimum],"max":[$maximum]}]}
                """.trimIndent(),
                binSize = values.size * 4
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8)
            values.forEach(bin::putFloat)
            return bytes
        }

        val exactBounds = fixture("-2.5", "3.5", listOf(1.2f, -2.5f, 3.5f))
        val roundedBounds = fixture("-2.5", "1.2", listOf(1.2f, -2.5f, 0.0f))
        val wrongMaximum = fixture("-2.5", "3.4", listOf(1.2f, -2.5f, 3.5f))
        assertEquals("exact bounds in-memory", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(exactBounds).parseStatus)
        assertEquals("exact bounds file", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(exactBounds)).parseStatus)
        assertEquals("rounded bounds in-memory", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(roundedBounds).parseStatus)
        assertEquals("rounded bounds file", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(roundedBounds)).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(wrongMaximum).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(wrongMaximum)).parseStatus)

        fun stridedPositionFixture(minimum: String): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":32}],
                     "bufferViews":[{"buffer":0,"byteLength":32,"byteStride":16,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":2,"type":"VEC3",
                                   "min":$minimum,"max":[7,4,5]}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}
                """.trimIndent(),
                binSize = 32
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8)
            listOf(1f, -3f, 2f, 99f, 7f, 4f, 5f, 99f).forEach(bin::putFloat)
            return bytes
        }
        val stridedPosition = stridedPositionFixture("[1,-3,2]")
        val wrongVectorMinimum = stridedPositionFixture("[1,-2,2]")
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(stridedPosition).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(stridedPosition)).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(wrongVectorMinimum).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(wrongVectorMinimum)).parseStatus)
    }

    @Test
    fun `sparse float accessor bounds reflect effective values`() {
        fun sparseFixture(
            bufferLength: Int,
            bufferViews: String,
            accessor: String,
            payload: (ByteBuffer, Int) -> Unit
        ): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":$bufferLength}],
                     "bufferViews":$bufferViews,"accessors":[$accessor]}
                """.trimIndent(),
                binSize = bufferLength
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val binStart = 20 + jsonLength + 8
            payload(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN), binStart)
            return bytes
        }
        fun assertBoth(bytes: ByteArray, expected: GlbParser.ParseStatus) {
            assertEquals(expected, GlbParser.parse(bytes).parseStatus)
            assertEquals(expected, GlbParser.parse(write(bytes)).parseStatus)
        }

        val completeReplacement = sparseFixture(
            bufferLength = 12,
            bufferViews = """[{"buffer":0,"byteLength":2},{"buffer":0,"byteOffset":4,"byteLength":8}]""",
            accessor = """{"componentType":5126,"count":2,"type":"SCALAR","min":[-2],"max":[4],"sparse":{"count":2,"indices":{"bufferView":0,"componentType":5121},"values":{"bufferView":1}}}"""
        ) { bin, start ->
            bin.position(start)
            bin.put(0).put(1)
            bin.position(start + 4)
            bin.putFloat(-2f).putFloat(4f)
        }
        assertBoth(completeReplacement, GlbParser.ParseStatus.ANALYZED)

        val implicitZeroOverride = sparseFixture(
            bufferLength = 8,
            bufferViews = """[{"buffer":0,"byteLength":1},{"buffer":0,"byteOffset":4,"byteLength":4}]""",
            accessor = """{"componentType":5126,"count":3,"type":"SCALAR","min":[0],"max":[2],"sparse":{"count":1,"indices":{"bufferView":0,"componentType":5121},"values":{"bufferView":1}}}"""
        ) { bin, start ->
            bin.position(start)
            bin.put(1)
            bin.position(start + 4)
            bin.putFloat(2f)
        }
        assertBoth(implicitZeroOverride, GlbParser.ParseStatus.ANALYZED)

        val denseBaseOverride = sparseFixture(
            bufferLength = 20,
            bufferViews = """[{"buffer":0,"byteLength":12},{"buffer":0,"byteOffset":12,"byteLength":1},{"buffer":0,"byteOffset":16,"byteLength":4}]""",
            accessor = """{"bufferView":0,"componentType":5126,"count":3,"type":"SCALAR","min":[-4],"max":[5],"sparse":{"count":1,"indices":{"bufferView":1,"componentType":5121},"values":{"bufferView":2}}}"""
        ) { bin, start ->
            bin.position(start)
            bin.putFloat(100f).putFloat(-4f).putFloat(5f)
            bin.position(start + 12)
            bin.put(0)
            bin.position(start + 16)
            bin.putFloat(-1f)
        }
        assertBoth(denseBaseOverride, GlbParser.ParseStatus.ANALYZED)

        val staleReplacedBaseBound = sparseFixture(
            bufferLength = 20,
            bufferViews = """[{"buffer":0,"byteLength":12},{"buffer":0,"byteOffset":12,"byteLength":1},{"buffer":0,"byteOffset":16,"byteLength":4}]""",
            accessor = """{"bufferView":0,"componentType":5126,"count":3,"type":"SCALAR","min":[-100],"max":[5],"sparse":{"count":1,"indices":{"bufferView":1,"componentType":5121},"values":{"bufferView":2}}}"""
        ) { bin, start ->
            bin.position(start)
            bin.putFloat(100f).putFloat(-4f).putFloat(5f)
            bin.position(start + 12)
            bin.put(0)
            bin.position(start + 16)
            bin.putFloat(-1f)
        }
        assertBoth(staleReplacedBaseBound, GlbParser.ParseStatus.INVALID)
    }

    @Test
    fun `sparse integer replacements determine accessor bounds`() {
        fun fixture(minimum: Int, maximum: Int): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":8}],
                     "bufferViews":[{"buffer":0,"byteLength":2},
                                    {"buffer":0,"byteOffset":4,"byteLength":4}],
                     "accessors":[{"componentType":5123,"count":2,"type":"SCALAR",
                       "min":[$minimum],"max":[$maximum],
                       "sparse":{"count":2,"indices":{"bufferView":0,"componentType":5121},
                                 "values":{"bufferView":1}}}]}
                """.trimIndent(),
                binSize = 8
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8)
            bin.put(0.toByte())
            bin.put(1.toByte())
            bin.position(20 + jsonLength + 8 + 4)
            bin.putShort(1.toShort())
            bin.putShort(3.toShort())
            return bytes
        }

        val valid = fixture(1, 3)
        val invalid = fixture(0, 3)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalid).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalid)).parseStatus)

        fun partialFixture(minimum: Int, maximum: Int): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":8}],
                     "bufferViews":[{"buffer":0,"byteLength":1},
                                    {"buffer":0,"byteOffset":4,"byteLength":2}],
                     "accessors":[{"componentType":5123,"count":3,"type":"SCALAR",
                       "min":[$minimum],"max":[$maximum],
                       "sparse":{"count":1,"indices":{"bufferView":0,"componentType":5121},
                                 "values":{"bufferView":1}}}]}
                """.trimIndent(),
                binSize = 8
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bin.position(20 + jsonLength + 8)
            bin.put(1.toByte())
            bin.position(20 + jsonLength + 8 + 4)
            bin.putShort(2.toShort())
            return bytes
        }

        val validPartial = partialFixture(0, 2)
        val invalidPartial = partialFixture(0, 3)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validPartial).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validPartial)).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidPartial).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalidPartial)).parseStatus)

        fun denseBaseFixture(minimum: Int, maximum: Int): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":56}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"byteStride":4,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":1},
                                    {"buffer":0,"byteOffset":16,"byteLength":1},
                                    {"buffer":0,"byteOffset":20,"byteLength":36,"target":34962}],
                     "accessors":[{"bufferView":0,"componentType":5121,"count":3,"type":"SCALAR",
                       "min":[$minimum],"max":[$maximum],
                       "sparse":{"count":1,"indices":{"bufferView":1,"componentType":5121},
                                 "values":{"bufferView":2}}},
                      {"bufferView":3,"componentType":5126,"count":3,"type":"VEC3",
                       "min":[0,0,0],"max":[0,0,0]}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":1,"_CUSTOM":0},"mode":0}]}]}
                """.trimIndent(),
                binSize = 56
            )
            val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
            val bin = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val binStart = 20 + jsonLength + 8
            bin.position(binStart)
            bin.put(1.toByte())
            bin.position(binStart + 4)
            bin.put(3.toByte())
            bin.position(binStart + 8)
            bin.put(5.toByte())
            bin.position(binStart + 12)
            bin.put(0.toByte())
            bin.position(binStart + 16)
            bin.put(6.toByte())
            return bytes
        }
        val validDenseBase = denseBaseFixture(3, 6)
        val staleBaseMinimum = denseBaseFixture(1, 6)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validDenseBase).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validDenseBase)).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(staleBaseMinimum).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(staleBaseMinimum)).parseStatus)

        val chunkBoundaryFixture = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":784}],
                 "bufferViews":[{"buffer":0,"byteLength":130},
                                {"buffer":0,"byteOffset":132,"byteLength":129},
                                {"buffer":0,"byteOffset":264,"byteLength":129}],
                 "accessors":[{"bufferView":0,"componentType":5121,"count":130,"type":"SCALAR",
                   "min":[3],"max":[6],
                   "sparse":{"count":129,"indices":{"bufferView":1,"componentType":5121},
                             "values":{"bufferView":2}}}]}
            """.trimIndent(),
            binSize = 784
        )
        val chunkJsonLength = ByteBuffer.wrap(chunkBoundaryFixture).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val chunkBin = ByteBuffer.wrap(chunkBoundaryFixture).order(ByteOrder.LITTLE_ENDIAN)
        val chunkBinStart = 20 + chunkJsonLength + 8
        repeat(130) { index ->
            val value = when (index) {
                0 -> 0
                128 -> 1
                129 -> 3
                else -> 2
            }
            chunkBin.position(chunkBinStart + index)
            chunkBin.put(value.toByte())
        }
        repeat(129) { index ->
            chunkBin.position(chunkBinStart + 132 + index)
            chunkBin.put(index.toByte())
            chunkBin.position(chunkBinStart + 264 + index)
            chunkBin.put(if (index == 128) 6.toByte() else 5.toByte())
        }
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(chunkBoundaryFixture).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(chunkBoundaryFixture)).parseStatus)
    }

    @Test
    fun `asset copyright and generator metadata must be strings`() {
        fun assetGlb(assetFields: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"$assetFields}}""",
            binSize = 0
        )
        listOf(
            "\"generator\":1",
            "\"copyright\":false",
            "\"generator\":[]",
            "\"copyright\":{}"
        ).forEach { fields ->
            val bytes = assetGlb(",$fields")
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
        val valid = assetGlb(",\"generator\":\"Tool\",\"copyright\":\"Creator\"")
        val validEmptyStrings = assetGlb(",\"generator\":\"\",\"copyright\":\"\"")
        listOf(valid, validEmptyStrings).forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `camera projection objects satisfy required and range constraints`() {
        fun cameraGlb(camera: String): ByteArray = glbBytes(
            """{"asset":{"version":"2.0"},"cameras":[$camera]}""",
            binSize = 0
        )
        fun assertBoth(camera: String, expected: GlbParser.ParseStatus) {
            val bytes = cameraGlb(camera)
            assertEquals("camera: $camera", expected, GlbParser.parse(bytes).parseStatus)
            assertEquals("camera file: $camera", expected, GlbParser.parse(write(bytes)).parseStatus)
        }

        listOf(
            """{"type":"perspective","perspective":{"yfov":1.0,"znear":0.1}}""",
            """{"type":"perspective","perspective":{"aspectRatio":1.5,"yfov":0.75,"znear":0.01,"zfar":100}}""",
            """{"type":"orthographic","orthographic":{"xmag":1,"ymag":2,"znear":0,"zfar":10}}""",
            """{"type":"perspective","perspective":{"yfov":3.5,"znear":0.1}}""",
            """{"type":"orthographic","orthographic":{"xmag":-1,"ymag":-2,"znear":0,"zfar":10}}""",
            """{"type":"vendor_projection"}"""
        ).forEach { assertBoth(it, GlbParser.ParseStatus.ANALYZED) }

        listOf(
            """{}""",
            """{"type":1}""",
            """{"type":"perspective"}""",
            """{"type":"perspective","perspective":{"znear":0.1}}""",
            """{"type":"perspective","perspective":{"yfov":0,"znear":0.1}}""",
            """{"type":"perspective","perspective":{"yfov":1,"znear":0}}""",
            """{"type":"perspective","perspective":{"aspectRatio":0,"yfov":1,"znear":0.1}}""",
            """{"type":"perspective","perspective":{"yfov":1,"znear":1,"zfar":1}}""",
            """{"type":"orthographic"}""",
            """{"type":"orthographic","orthographic":{"xmag":0,"ymag":1,"znear":0,"zfar":1}}""",
            """{"type":"orthographic","orthographic":{"xmag":1,"ymag":0,"znear":0,"zfar":1}}""",
            """{"type":"orthographic","orthographic":{"xmag":1,"ymag":1,"znear":-0.1,"zfar":1}}""",
            """{"type":"orthographic","orthographic":{"xmag":1,"ymag":1,"znear":1,"zfar":1}}"""
        ).forEach { assertBoth(it, GlbParser.ParseStatus.INVALID) }
    }

    @Test
    fun `morph target attributes and weight arrays match mesh target counts`() {
        fun morphGlb(meshes: String, nodes: String = "[]"): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},"nodes":$nodes,"buffers":[{"byteLength":12}],
                 "bufferViews":[{"buffer":0,"byteLength":12,"target":34962}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3",
                              "min":[0,0,0],"max":[0,0,0]}],
                 "meshes":$meshes}
            """.trimIndent(),
            binSize = 12
        )
        fun assertBoth(bytes: ByteArray, expected: GlbParser.ParseStatus) {
            assertEquals(expected, GlbParser.parse(bytes).parseStatus)
            assertEquals(expected, GlbParser.parse(write(bytes)).parseStatus)
        }

        val valid = morphGlb(
            """[{"weights":[0.25],"primitives":[{"attributes":{"POSITION":0},"mode":0,"targets":[{"POSITION":0}]}]}]""",
            nodes = """[{"mesh":0,"weights":[0.75]}]"""
        )
        assertBoth(valid, GlbParser.ParseStatus.ANALYZED)

        val targetAttributeAbsentFromBase = morphGlb(
            """[{"primitives":[{"attributes":{"POSITION":0},"mode":0,"targets":[{"NORMAL":0}]}]}]"""
        )
        assertBoth(targetAttributeAbsentFromBase, GlbParser.ParseStatus.INVALID)

        val inconsistentPrimitiveCounts = morphGlb(
            """[{"primitives":[{"attributes":{"POSITION":0},"mode":0,"targets":[{"POSITION":0}]},{"attributes":{"POSITION":0},"mode":0,"targets":[{"POSITION":0},{"POSITION":0}]}]}]"""
        )
        assertBoth(inconsistentPrimitiveCounts, GlbParser.ParseStatus.INVALID)

        val mismatchedMeshWeights = morphGlb(
            """[{"weights":[0.2,0.8],"primitives":[{"attributes":{"POSITION":0},"mode":0,"targets":[{"POSITION":0}]}]}]"""
        )
        assertBoth(mismatchedMeshWeights, GlbParser.ParseStatus.INVALID)

        val mismatchedNodeWeights = morphGlb(
            """[{"primitives":[{"attributes":{"POSITION":0},"mode":0,"targets":[{"POSITION":0}]}]}]""",
            nodes = """[{"mesh":0,"weights":[0.2,0.8]}]"""
        )
        assertBoth(mismatchedNodeWeights, GlbParser.ParseStatus.INVALID)

        val nodeWeightsWithoutMesh = morphGlb(
            meshes = "[]",
            nodes = """[{"weights":[1.0]}]"""
        )
        assertBoth(nodeWeightsWithoutMesh, GlbParser.ParseStatus.INVALID)
    }

    @Test
    fun `vertex attribute accessor counts must agree`() {
        val mismatchedCounts = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":24}],
                 "bufferViews":[{"buffer":0,"byteLength":24}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                              {"bufferView":0,"componentType":5126,"count":2,"type":"VEC3"}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0,"NORMAL":1}}]}]}
            """.trimIndent(),
            binSize = 24
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(mismatchedCounts).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(mismatchedCounts)).parseStatus)
    }

    @Test
    fun `morph targets require valid core or quantization extension attributes`() {
        listOf("POSITION", "NORMAL", "TANGENT").forEach { semantic ->
            val targetBounds = if (semantic == "POSITION") ",\"min\":[0,0,0],\"max\":[0,0,0]" else ""
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":40}],
                     "bufferViews":[{"buffer":0,"byteLength":12},
                                    {"buffer":0,"byteOffset":12,"byteLength":12},
                                    {"buffer":0,"byteOffset":24,"byteLength":16}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":1,"componentType":5126,"count":1,"type":"VEC3"$targetBounds},
                                  {"bufferView":2,"componentType":5126,"count":1,"type":"VEC4"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"NORMAL":0,"TANGENT":2},"targets":[{"$semantic":1}]}]}]}
                """.trimIndent(),
                binSize = 40
            )
            val morphBytes = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val morphJsonLength = morphBytes.getInt(12)
            morphBytes.position(20 + morphJsonLength + 8 + 36)
            morphBytes.putFloat(1f)
            assertEquals("core morph target $semantic", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals("core morph target file $semantic", GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val quantizedTexcoordTarget = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "extensionsUsed":["KHR_mesh_quantization"],
                 "extensionsRequired":["KHR_mesh_quantization"],
                 "buffers":[{"byteLength":24}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":4,"byteStride":4},
                                {"buffer":0,"byteOffset":16,"byteLength":8}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                              {"bufferView":1,"componentType":5122,"count":1,"type":"VEC2"},
                              {"bufferView":2,"componentType":5126,"count":1,"type":"VEC2"}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0,"TEXCOORD_0":2},"targets":[{"TEXCOORD_0":1}]}]}]}
            """.trimIndent(),
            binSize = 24
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(quantizedTexcoordTarget).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(quantizedTexcoordTarget)).parseStatus)

        val quantizedNormalTarget = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "extensionsUsed":["KHR_mesh_quantization"],
                 "extensionsRequired":["KHR_mesh_quantization"],
                 "buffers":[{"byteLength":32}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":8,"byteStride":8},
                                {"buffer":0,"byteOffset":20,"byteLength":12}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                              {"bufferView":1,"componentType":5120,"count":1,"type":"VEC3","normalized":true},
                              {"bufferView":2,"componentType":5126,"count":1,"type":"VEC3"}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0,"NORMAL":2},"targets":[{"NORMAL":1}]}]}]}
            """.trimIndent(),
            binSize = 32
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(quantizedNormalTarget).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(quantizedNormalTarget)).parseStatus)

        val invalidUnsignedQuantizedPosition = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "extensionsUsed":["KHR_mesh_quantization"],
                 "extensionsRequired":["KHR_mesh_quantization"],
                 "buffers":[{"byteLength":16}],
                 "bufferViews":[{"buffer":0,"byteLength":12},
                                {"buffer":0,"byteOffset":12,"byteLength":4,"byteStride":4}],
                 "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                              {"bufferView":1,"componentType":5121,"count":1,"type":"VEC3","normalized":true}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0},"targets":[{"POSITION":1}]}]}]}
            """.trimIndent(),
            binSize = 16
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidUnsignedQuantizedPosition).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalidUnsignedQuantizedPosition)).parseStatus)

        val invalidTargets = listOf(
            """{"TEXCOORD_0":1}""" to "VEC2",
            """{"NORMAL":1}""" to "VEC4"
        )
        invalidTargets.forEach { (target, type) ->
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":24}],
                     "bufferViews":[{"buffer":0,"byteLength":24}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":0,"componentType":5126,"count":1,"type":"$type"}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0},"targets":[$target]}]}]}
                """.trimIndent(),
                binSize = 24
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `vertex attributes enforce four byte alignment and packed component rules`() {
        fun fixture(accessorOffset: Int, withStride: Boolean): ByteArray {
            val stride = if (withStride) ",\"byteStride\":4" else ""
            return glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":16}],
                     "bufferViews":[{"buffer":0,"byteLength":12,"target":34962},
                                    {"buffer":0,"byteOffset":12,"byteLength":4,"target":34962$stride}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  {"bufferView":1,"byteOffset":$accessorOffset,"componentType":5121,"count":1,"type":"VEC2","normalized":true}],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0,"TEXCOORD_0":1},"mode":0}]}]}
                """.trimIndent(),
                binSize = 16
            )
        }

        val valid = fixture(accessorOffset = 0, withStride = true)
        val missingStride = fixture(accessorOffset = 0, withStride = false)
        val misalignedOffset = fixture(accessorOffset = 1, withStride = true)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
        listOf(missingStride, misalignedOffset).forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `primitive indices require unsigned scalar accessors`() {
        val invalidIndexAccessors = listOf(
            """{"bufferView":1,"componentType":5126,"count":3,"type":"SCALAR"}""",
            """{"bufferView":1,"componentType":5123,"count":3,"type":"VEC2"}"""
        )
        invalidIndexAccessors.forEach { accessor ->
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":24}],
                     "bufferViews":[{"buffer":0,"byteLength":12},
                                    {"buffer":0,"byteOffset":12,"byteLength":12}],
                     "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"},
                                  $accessor],
                     "meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}]}
                """.trimIndent(),
                binSize = 24
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `BIN-backed primitive indices reference vertices and exclude restart sentinels`() {
        val validIndices = listOf(
            5121 to byteArrayOf(0, 2, 1),
            5123 to byteArrayOf(0, 0, 2, 0, 1, 0),
            5125 to byteArrayOf(0, 0, 0, 0, 2, 0, 0, 0, 1, 0, 0, 0)
        )
        validIndices.forEach { (componentType, data) ->
            val bytes = indexedPrimitiveGlb(data, componentType)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val invalidIndices = listOf(
            5121 to byteArrayOf(0, 3, 1),
            5121 to byteArrayOf(0, -1, 1),
            5123 to byteArrayOf(0, 0, 3, 0, 1, 0),
            5123 to byteArrayOf(0, 0, -1, -1, 1, 0),
            5125 to byteArrayOf(0, 0, 0, 0, 3, 0, 0, 0, 1, 0, 0, 0),
            5125 to byteArrayOf(0, 0, 0, 0, -1, -1, -1, -1, 1, 0, 0, 0)
        )
        invalidIndices.forEach { (componentType, data) ->
            val bytes = indexedPrimitiveGlb(data, componentType)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `primitive index views cannot have stride or vertex array targets`() {
        val strided = indexedPrimitiveGlb(byteArrayOf(0, 1, 2), byteStride = 4)
        val wrongTarget = indexedPrimitiveGlb(byteArrayOf(0, 1, 2), target = 34962)
        val validElementTarget = indexedPrimitiveGlb(byteArrayOf(0, 1, 2), target = 34963)

        listOf(strided, wrongTarget).forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validElementTarget).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validElementTarget)).parseStatus)
    }

    @Test
    fun `POSITION accessors require finite ordered three component bounds`() {
        val badBounds = listOf(
            "",
            "\"min\":[0,0],\"max\":[0,0,0]",
            "\"min\":[0,\"0\",0],\"max\":[0,0,0]",
            "\"min\":[1,0,0],\"max\":[0,0,0]",
            "\"min\":[0,0,0],\"max\":[0,0,1e999]"
        )
        badBounds.forEach { bounds ->
            val bytes = glbBytes(
                """{"asset":{"version":"2.0"},"buffers":[{"byteLength":12}],"bufferViews":[{"buffer":0,"byteLength":12}],"accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3"${if (bounds.isNotEmpty()) ",$bounds" else ""}}],"meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}""",
                binSize = 12,
                addPositionBounds = false
            )
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }

        val valid = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":12}],"bufferViews":[{"buffer":0,"byteLength":12}],"accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]}],"meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}""",
            binSize = 12,
            addPositionBounds = false
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)
    }

    @Test
    fun `buffer view targets match glTF values and accessor roles`() {
        val invalidTarget = glbBytes(
            """{"asset":{"version":"2.0"},"buffers":[{"byteLength":4}],"bufferViews":[{"buffer":0,"byteLength":4,"target":12345}]}""",
            binSize = 4
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidTarget).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalidTarget)).parseStatus)

        val wrongVertexTarget = indexedPrimitiveGlb(
            byteArrayOf(0, 1, 2),
            positionTarget = 34963
        )
        val validVertexTarget = indexedPrimitiveGlb(
            byteArrayOf(0, 1, 2),
            positionTarget = 34962
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(wrongVertexTarget).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(wrongVertexTarget)).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validVertexTarget).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validVertexTarget)).parseStatus)

        val wrongSparseIndexTarget = sparseAccessorGlb(
            componentType = 5121,
            indices = byteArrayOf(0),
            indicesTarget = 34962
        )
        val wrongSparseValueTarget = sparseAccessorGlb(
            componentType = 5121,
            indices = byteArrayOf(0),
            valuesTarget = 34962
        )
        listOf(wrongSparseIndexTarget, wrongSparseValueTarget).forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `optional accessor bounds match the accessor shape and component type`() {
        fun fixture(componentType: Int, type: String, bounds: String, floatValue: Float = 0f): ByteArray {
            val bytes = glbBytes(
                """
                    {"asset":{"version":"2.0"},"buffers":[{"byteLength":16}],
                     "bufferViews":[{"buffer":0,"byteLength":16}],
                     "accessors":[{"bufferView":0,"componentType":$componentType,"count":1,"type":"$type"$bounds}]}
                """.trimIndent(),
                binSize = 16
            )
            if (componentType == 5126) {
                val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    .apply { position(20 + jsonLength + 8) }
                    .putFloat(floatValue)
            }
            return bytes
        }

        val validMinimumOnly = fixture(5126, "SCALAR", ",\"min\":[0]")
        val validMaximumOnly = fixture(5126, "SCALAR", ",\"max\":[1.5]", floatValue = 1.5f)
        listOf(validMinimumOnly, validMaximumOnly).forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }

        val invalidBounds = listOf(
            fixture(5126, "SCALAR", ",\"min\":[0,1]"),
            fixture(5126, "SCALAR", ",\"max\":[\"1\"]"),
            fixture(5123, "SCALAR", ",\"min\":[0.5]"),
            fixture(5123, "SCALAR", ",\"max\":[65536]"),
            fixture(5126, "SCALAR", ",\"min\":[2],\"max\":[1]")
        )
        invalidBounds.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `accessors without a bufferView use the implicit zero data source`() {
        val implicitZeroPosition = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "accessors":[{"componentType":5126,"count":1,"type":"VEC3",
                               "min":[0,0,0],"max":[0,0,0]}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}
            """.trimIndent(),
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(implicitZeroPosition).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(implicitZeroPosition)).parseStatus)

        val incorrectBounds = glbBytes(
            """
                {"asset":{"version":"2.0"},
                 "accessors":[{"componentType":5126,"count":1,"type":"VEC3",
                               "min":[0,0,0],"max":[1,0,0]}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}
            """.trimIndent(),
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(incorrectBounds).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(incorrectBounds)).parseStatus)
    }

    @Test
    fun `sparse accessor references are bounded too`() {
        val valid = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":16}],
                 "bufferViews":[{"buffer":0,"byteLength":4},{"buffer":0,"byteOffset":4,"byteLength":12}],
                 "accessors":[{"componentType":5126,"count":3,"type":"VEC3",
                   "sparse":{"count":1,"indices":{"bufferView":0,"componentType":5121},
                             "values":{"bufferView":1}}}]}
            """.trimIndent(),
            binSize = 16
        )
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(valid).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(valid)).parseStatus)

        val outOfRangeValues = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":16}],
                 "bufferViews":[{"buffer":0,"byteLength":4},{"buffer":0,"byteOffset":4,"byteLength":8}],
                 "accessors":[{"componentType":5126,"count":3,"type":"VEC3",
                   "sparse":{"count":1,"indices":{"bufferView":0,"componentType":5121},
                             "values":{"bufferView":1}}}]}
            """.trimIndent(),
            binSize = 16
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(outOfRangeValues).parseStatus)
    }

    @Test
    fun `accessor byteOffset requires a base bufferView`() {
        fun fixture(accessorByteOffset: String): ByteArray = glbBytes(
            """
                {"asset":{"version":"2.0"},"buffers":[{"byteLength":16}],
                 "bufferViews":[{"buffer":0,"byteLength":4},{"buffer":0,"byteOffset":4,"byteLength":12}],
                 "accessors":[{"$accessorByteOffset"componentType":5126,"count":3,"type":"VEC3",
                   "min":[0,0,0],"max":[0,0,0],
                   "sparse":{"count":1,"indices":{"bufferView":0,"componentType":5121},
                             "values":{"bufferView":1}}}]}
            """.trimIndent(),
            binSize = 16
        )

        val validSparseAccessor = sparseAccessorGlb(5121, byteArrayOf(0))
        val invalidOffsetWithoutBase = fixture("\"byteOffset\":0,")
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validSparseAccessor).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validSparseAccessor)).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidOffsetWithoutBase).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalidOffsetWithoutBase)).parseStatus)
    }

    @Test
    fun `sparse primitive indices validate effective values after replacements`() {
        val validOverride = sparsePrimitiveIndexGlb(byteArrayOf(-1, 1, 2), sparseIndex = 0, replacementValue = 0)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(validOverride).parseStatus)
        assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(validOverride)).parseStatus)

        val invalidCases = listOf(
            sparsePrimitiveIndexGlb(byteArrayOf(0, -1, 2), sparseIndex = 0, replacementValue = 0),
            sparsePrimitiveIndexGlb(byteArrayOf(0, 1, 2), sparseIndex = 0, replacementValue = 3),
            sparsePrimitiveIndexGlb(byteArrayOf(0, 1, 2), sparseIndex = 0, replacementValue = 255)
        )
        invalidCases.forEach { bytes ->
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `BIN-backed sparse indices must be strictly increasing and in range`() {
        val invalidIndices = listOf(
            5121 to byteArrayOf(2, 1),
            5121 to byteArrayOf(1, 1),
            5121 to byteArrayOf(5, 0),
            5123 to byteArrayOf(0, 0, 5, 0),
            5125 to byteArrayOf(0, 0, 0, 0, -1, -1, -1, -1)
        )
        invalidIndices.forEach { (componentType, data) ->
            val bytes = sparseAccessorGlb(componentType, data)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `BIN-backed sparse indices decode unsigned component widths`() {
        val validIndices = listOf(
            5121 to byteArrayOf(0, 2),
            5123 to byteArrayOf(0, 0, 2, 0),
            5125 to byteArrayOf(0, 0, 0, 0, 2, 0, 0, 0)
        )
        validIndices.forEach { (componentType, data) ->
            val bytes = sparseAccessorGlb(componentType, data)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(bytes).parseStatus)
            assertEquals(GlbParser.ParseStatus.ANALYZED, GlbParser.parse(write(bytes)).parseStatus)
        }
    }

    @Test
    fun `truncated BIN chunk is rejected by both entry points`() {
        val bytes = glbBytes("""{"asset":{"version":"2.0"},"meshes":[{}]}""", 64)
        val jsonLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val binHeaderOffset = 20 + jsonLength
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(binHeaderOffset, 68)

        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
    }

    @Test
    fun `header-only GLB is rejected as an invalid container`() {
        val bytes = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x46546C67)
            .putInt(2)
            .putInt(12)
            .array()

        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(bytes).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(bytes)).parseStatus)
    }

    @Test
    fun `declared total length must match the physical file`() {
        val original = glbBytes("""{"asset":{"version":"2.0"},"meshes":[{}]}""", 8)
        for (declaredLength in listOf(original.size - 4, original.size + 4)) {
            val malformed = original.copyOf()
            ByteBuffer.wrap(malformed).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(8, declaredLength)

            assertFalse(GlbParser.parse(malformed).metadataAvailable)
            assertFalse(GlbParser.parse(write(malformed)).metadataAvailable)
        }
    }

    @Test
    fun `truncated JSON chunk is rejected even when its prefix is valid JSON`() {
        val bytes = glbBytes("""{"asset":{"version":"2.0"},"meshes":[{}]}""", 0)
        val declaredChunkLength = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            .getInt(12)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(12, declaredChunkLength + 4)

        assertFalse(GlbParser.parse(bytes).metadataAvailable)
        assertFalse(GlbParser.parse(write(bytes)).metadataAvailable)
    }

    @Test
    fun `JSON syntax and UTF-8 must be strict in both parser entry points`() {
        val lenientJson = glbBytes(
            """{"asset":{version:"2.0"},"meshes":[{}]}""",
            binSize = 0
        )
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(lenientJson).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(lenientJson)).parseStatus)

        val invalidUtf8 = glbBytes(
            """{"asset":{"version":"2.0","generator":"X"},"meshes":[{}]}""",
            binSize = 0
        )
        val generatorByte = invalidUtf8.indexOf('X'.code.toByte())
        assertTrue("Test-GLB muss den Generator-Text enthalten", generatorByte >= 20)
        invalidUtf8[generatorByte] = 0xFF.toByte()
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(invalidUtf8).parseStatus)
        assertEquals(GlbParser.ParseStatus.INVALID, GlbParser.parse(write(invalidUtf8)).parseStatus)
    }

    @Test
    fun `truncated file yields empty stats`() {
        val bytes = glbBytes("""{"asset":{"version":"2.0"},"meshes":[{}]}""", 64)
        val truncated = write(bytes.copyOf(bytes.size / 3))
        val stats = GlbParser.parse(truncated)
        // Kein Absturz, keine erfundenen Zahlen aus halb gelesenem Muell.
        assertTrue("Unerwartete Werte: $stats", stats.meshCount == null)
    }

    @Test
    fun `file shorter than a header yields empty stats`() {
        val stats = GlbParser.parse(write(byteArrayOf(1, 2, 3)))
        assertTrue(stats.isEmpty)
    }

    @Test
    fun `wrong magic yields empty stats`() {
        val bytes = glbBytes("""{"meshes":[{}]}""", 8)
        bytes[0] = 'X'.code.toByte()
        assertTrue(GlbParser.parse(write(bytes)).isEmpty)
    }

    @Test
    fun `version 1 is rejected`() {
        val bytes = glbBytes("""{"meshes":[{}]}""", 8)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 1)
        assertTrue(GlbParser.parse(write(bytes)).isEmpty)
    }

    @Test
    fun `missing file yields empty stats`() {
        assertTrue(GlbParser.parse(File(temp.root, "fehlt.glb")).isEmpty)
    }
}
