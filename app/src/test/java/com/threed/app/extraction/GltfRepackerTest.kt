package com.threed.app.extraction

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Umpacken von glTF + Geschwisterdateien zu GLB.
 *
 * Der Test, auf den es ankommt: **Rundlauf**. Nach dem Umacken wird das
 * Ergebnis mit dem eigenen Parser gelesen — und die Geometrie muss byteweise
 * dieselbe sein. Ein Repacker, der nur "sieht aus wie GLB" erzeugt, waere
 * schlimmer als keiner, weil er ein unbrauchbares Modell als brauchbar
 * ausgeben wuerde.
 */
class GltfRepackerTest {

    private val json = Json { ignoreUnknownKeys = true }

    /** Baut eine glTF, die auf [files] verweist, mit zwei Buffern und zwei Bildern. */
    private fun gltf(): String = """
        {
          "asset": {"version": "2.0", "generator": "Test"},
          "scene": 0,
          "scenes": [{"nodes": [0]}],
          "nodes": [{"mesh": 0}],
          "meshes": [{"primitives": [{"attributes": {"POSITION": 0}, "indices": 1}]}],
          "buffers": [
            {"uri": "geometry.bin", "byteLength": 24},
            {"uri": "indices.bin", "byteLength": 12}
          ],
          "bufferViews": [
            {"buffer": 0, "byteOffset": 0, "byteLength": 24},
            {"buffer": 1, "byteOffset": 0, "byteLength": 12}
          ],
          "accessors": [
            {"bufferView": 0, "componentType": 5126, "count": 2, "type": "VEC3",
             "min": [0,0,0], "max": [1,1,1]},
            {"bufferView": 1, "componentType": 5123, "count": 6, "type": "SCALAR"}
          ],
          "images": [{"uri": "color.png"}, {"uri": "normal.png"}]
        }
    """.trimIndent()

    private val geometry = ByteArray(24) { it.toByte() }
    private val indices = ByteArray(12) { (it + 100).toByte() }
    private val png = ByteArray(16) { 7 }
    private val normalPng = ByteArray(8) { 9 }

    private val files = mapOf(
        "geometry.bin" to geometry,
        "indices.bin" to indices,
        "color.png" to png,
        "normal.png" to normalPng
    )

    private fun repack(
        jsonText: String = gltf(),
        extraFiles: Map<String, ByteArray> = files
    ) = GltfRepacker.repack(
        root = json.parseToJsonElement(jsonText).jsonObject,
        readFile = { extraFiles[it] }
    )

    /** Liest JSON-Chunk und BIN-Chunk aus einem GLB. */
    private fun readGlb(glb: ByteArray): Pair<kotlinx.serialization.json.JsonObject, ByteArray> {
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("Magic falsch", 0x46546C67, buffer.getInt(0))
        assertEquals("Version falsch", 2, buffer.getInt(4))
        assertEquals("Laenge im Header falsch", glb.size, buffer.getInt(8))
        val jsonLength = buffer.getInt(12)
        assertEquals("JSON-Chunk-Typ falsch", 0x4E4F534A, buffer.getInt(16))
        val jsonText = String(glb, 20, jsonLength, Charsets.UTF_8)
        val binStart = 20 + jsonLength
        val binLength = buffer.getInt(binStart)
        assertEquals("BIN-Chunk-Typ falsch", 0x004E4942, buffer.getInt(binStart + 4))
        val bin = glb.copyOfRange(binStart + 8, binStart + 8 + binLength)
        return json.parseToJsonElement(jsonText).jsonObject to bin
    }

    @Test
    fun `missing files are reported by name`() {
        val result = repack(extraFiles = mapOf("geometry.bin" to geometry))
        assertTrue("Erwartet MissingFiles: $result", result is GltfRepacker.Result.MissingFiles)
        val missing = (result as GltfRepacker.Result.MissingFiles).missing
        assertEquals(listOf("color.png", "indices.bin", "normal.png"), missing)
    }

    @Test
    fun `all files present produces glb`() {
        val result = repack()
        assertTrue("Erwartet Repacked: $result", result is GltfRepacker.Result.Repacked)
    }

    @Test
    fun `result is a valid glb container`() {
        val result = repack() as GltfRepacker.Result.Repacked
        val (root, bin) = readGlb(result.glb)
        assertEquals("2.0", root["asset"]!!.jsonObject["version"]!!.jsonPrimitive.content)
        // Ein Buffer, ohne uri (= BIN-Chunk).
        val buffers = root["buffers"]!!.jsonArray
        assertEquals(1, buffers.size)
        assertEquals(bin.size.toLong(), buffers[0].jsonObject["byteLength"]!!.jsonPrimitive.long)
    }

    @Test
    fun `roundtrip keeps geometry bytes`() {
        // Das eigentliche Versprechen: Die Geometrie ist unveraendert.
        val result = repack() as GltfRepacker.Result.Repacked
        val (root, bin) = readGlb(result.glb)

        val views = root["bufferViews"]!!.jsonArray
        val firstView = views[0].jsonObject
        assertEquals(0L, firstView["buffer"]!!.jsonPrimitive.long)
        val offset = firstView["byteOffset"]!!.jsonPrimitive.long.toInt()
        val length = firstView["byteLength"]!!.jsonPrimitive.long.toInt()
        val chunk = bin.copyOfRange(offset, offset + length)
        assertTrue("Geometrie verändert", chunk.contentEquals(geometry))
    }

    @Test
    fun `second buffer is shifted correctly`() {
        val result = repack() as GltfRepacker.Result.Repacked
        val (root, bin) = readGlb(result.glb)

        val views = root["bufferViews"]!!.jsonArray
        val second = views[1].jsonObject
        val offset = second["byteOffset"]!!.jsonPrimitive.long.toInt()
        val length = second["byteLength"]!!.jsonPrimitive.long.toInt()
        val chunk = bin.copyOfRange(offset, offset + length)
        assertTrue("Indices verändert oder falsch verschoben", chunk.contentEquals(indices))
    }

    @Test
    fun `images become buffer views with mime type`() {
        val result = repack() as GltfRepacker.Result.Repacked
        val (root, _) = readGlb(result.glb)

        val images = root["images"]!!.jsonArray
        assertEquals(2, images.size)
        images.forEach { image ->
            val obj = image.jsonObject
            assertNotNull("Bild ohne bufferView: $obj", obj["bufferView"])
            assertNotNull("Bild ohne mimeType: $obj", obj["mimeType"])
            assertTrue("uri nicht entfernt", obj["uri"] == null)
        }
        assertTrue(images[0].jsonObject["mimeType"]!!.jsonPrimitive.content.startsWith("image/png"))
    }

    @Test
    fun `image bytes survive`() {
        val result = repack() as GltfRepacker.Result.Repacked
        val (root, bin) = readGlb(result.glb)
        val view = root["bufferViews"]!!.jsonArray[
            root["images"]!!.jsonArray[0].jsonObject["bufferView"]!!.jsonPrimitive.content.toInt()
        ].jsonObject
        val offset = view["byteOffset"]!!.jsonPrimitive.long.toInt()
        val length = view["byteLength"]!!.jsonPrimitive.long.toInt()
        assertTrue("Bilddaten verändert", bin.copyOfRange(offset, offset + length).contentEquals(png))
    }

    @Test
    fun `animations and skins survive repacking`() {
        // Der Punkt dieser Runde: Umacken darf Animationen und Rigging nicht
        // beruehren. Sie haengen an Accessors, die an bufferViews haengen —
        // nur die Offsets aendern sich.
        val jsonText = gltf().replace(
            "\"images\"",
            """
            "skins": [{"joints": [0], "inverseBindMatrices": 0}],
            "animations": [{
              "channels": [{"target": {"node": 0, "path": "rotation"}, "sampler": 0}],
              "samplers": [{"input": 0, "output": 1}]
            }],
            "images"
            """.trimIndent()
        )
        val result = repack(jsonText = jsonText) as GltfRepacker.Result.Repacked
        val (root, _) = readGlb(result.glb)

        assertEquals(1, root["skins"]!!.jsonArray.size)
        assertEquals(1, root["animations"]!!.jsonArray.size)
        val channels = root["animations"]!!.jsonArray[0].jsonObject["channels"]!!.jsonArray
        assertEquals(1, channels.size)
        assertEquals(
            "rotation",
            channels[0].jsonObject["target"]!!.jsonObject["path"]!!.jsonPrimitive.content
        )
        // Die Auswertung, die in der letzten Runde dazukam, sieht sie auch.
        val info = AnimationInfo.analyze(root)
        assertTrue("Animation nach Repack nicht mehr nutzbar", info.hasUsableAnimation)
        assertEquals(1, info.skinCount)
    }

    @Test
    fun `data uri buffer is decoded`() {
        val jsonText = """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"uri": "data:application/octet-stream;base64,AAECAwQ=", "byteLength": 5}],
              "bufferViews": [{"buffer": 0, "byteOffset": 0, "byteLength": 5}]
            }
        """.trimIndent()
        val result = repack(jsonText = jsonText, extraFiles = emptyMap())
        assertTrue("Erwartet Repacked: $result", result is GltfRepacker.Result.Repacked)
        val (_, bin) = readGlb((result as GltfRepacker.Result.Repacked).glb)
        assertTrue(
            "Base64 falsch dekodiert",
            bin.copyOfRange(0, 5).contentEquals(byteArrayOf(0, 1, 2, 3, 4))
        )
    }

    @Test
    fun `buffer without uri is kept empty`() {
        // Sonderfall: eine .gltf mit bereits gesetztem BIN-Buffer.
        val jsonText = """
            {
              "asset": {"version": "2.0"},
              "buffers": [{"byteLength": 0}],
              "bufferViews": []
            }
        """.trimIndent()
        val result = repack(jsonText = jsonText, extraFiles = emptyMap())
        assertTrue("Erwartet Repacked: $result", result is GltfRepacker.Result.Repacked)
    }

    @Test
    fun `gltf without buffers fails clearly`() {
        val result = repack("""{"asset":{"version":"2.0"}}""", emptyMap())
        assertTrue(result is GltfRepacker.Result.Failed)
    }

    @Test
    fun `missing byteOffset is written explicitly`() {
        // Ein bufferView ohne byteOffset bedeutet 0. Nach dem Verschieben
        // muss der Wert explizit stehen, sonst zeigt er auf den falschen
        // Buffer-Anfang.
        val jsonText = """
            {
              "asset": {"version": "2.0"},
              "buffers": [
                {"uri": "a.bin", "byteLength": 4},
                {"uri": "b.bin", "byteLength": 4}
              ],
              "bufferViews": [
                {"buffer": 0, "byteLength": 4},
                {"buffer": 1, "byteLength": 4}
              ]
            }
        """.trimIndent()
        val result = GltfRepacker.repack(
            json.parseToJsonElement(jsonText).jsonObject,
            { ByteArray(4) { 1 } }
        ) as GltfRepacker.Result.Repacked
        val (root, _) = readGlb(result.glb)
        val second = root["bufferViews"]!!.jsonArray[1].jsonObject
        assertEquals(
            "Offset des zweiten Buffers nicht gesetzt",
            4L,
            second["byteOffset"]!!.jsonPrimitive.long
        )
    }

    @Test
    fun `aggregate size limit stops before loading remaining siblings`() {
        val root = json.parseToJsonElement(
            """
                {
                  "asset": {"version": "2.0"},
                  "buffers": [
                    {"uri": "a.bin", "byteLength": 4},
                    {"uri": "b.bin", "byteLength": 4},
                    {"uri": "c.bin", "byteLength": 4}
                  ],
                  "bufferViews": []
                }
            """.trimIndent()
        ).jsonObject
        var reads = 0

        val result = GltfRepacker.repack(
            root = root,
            readFile = {
                reads++
                ByteArray(4)
            },
            maxTotalBytes = 5
        )

        assertTrue("Die kumulative Grenze muss als Fehler enden", result is GltfRepacker.Result.Failed)
        assertEquals("Nach Ueberschreiten der Grenze keine weiteren Dateien laden", 2, reads)
    }

    @Test
    fun `empty data uri is rejected`() {
        assertEquals(null, GltfRepacker.decodeDataUri("data:application/octet-stream;base64,")
            ?.takeIf { it.isNotEmpty() })
        assertEquals(null, GltfRepacker.decodeDataUri("keine-daten-uri"))
    }
}
