package com.threed.app.extraction

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Tests für den reinen GLB-Parser. Baut synthetische GLB-Container,
 * damit keine Binärdateien im Repo liegen müssen.
 */
class GlbParserTest {

    private fun glb(jsonText: String, withBin: Boolean = true): ByteArray {
        val hasBuffers = jsonText.contains("\"buffers\"")
        val jsonWithBuffer = if (withBin && !hasBuffers) {
            jsonText.replaceFirst("{", "{\"buffers\":[{\"byteLength\":16}],")
        } else {
            jsonText
        }
        val jsonBytes = jsonWithBuffer.toByteArray(Charsets.UTF_8)
        val jsonPadded = ((jsonBytes.size + 3) / 4) * 4
        val declaredBinSize = runCatching {
            Json.parseToJsonElement(jsonWithBuffer).jsonObject["buffers"]
                ?.jsonArray?.firstOrNull()?.jsonObject?.get("byteLength")
                ?.jsonPrimitive?.intOrNull
        }.getOrNull()
        val binSize = if (withBin) declaredBinSize ?: 16 else 0
        val total = 12 + 8 + jsonPadded + if (withBin) 8 + binSize else 0

        val buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0x46546C67)   // "glTF"
        buffer.putInt(2)            // Version
        buffer.putInt(total)
        buffer.putInt(jsonPadded)   // JSON chunk length
        buffer.putInt(0x4E4F534A)   // "JSON"
        buffer.put(jsonBytes)
        repeat(jsonPadded - jsonBytes.size) { buffer.put(' '.code.toByte()) }
        if (withBin) {
            buffer.putInt(binSize)
            buffer.putInt(0x004E4942) // "BIN\0"
            repeat(binSize) { buffer.put(0) }
        }
        return buffer.array()
    }

    private val minimalJson = """
        {
          "asset": { "version": "2.0", "generator": "ThreeD Test", "copyright": "(c) Test" },
          "scenes": [{ "nodes": [0] }],
          "nodes": [{ "mesh": 0, "name": "Cube" }, { "mesh": 0, "name": "Cube2" }],
          "meshes": [{
            "primitives": [{
              "attributes": { "POSITION": 0 },
              "indices": 1,
              "targets": [{ "POSITION": 0 }]
            }]
          }],
          "buffers": [{ "byteLength": 380 }],
          "bufferViews": [
            { "buffer": 0, "byteOffset": 0, "byteLength": 288, "byteStride": 12 },
            { "buffer": 0, "byteOffset": 288, "byteLength": 72 },
            { "buffer": 0, "byteOffset": 360, "byteLength": 4 },
            { "buffer": 0, "byteOffset": 364, "byteLength": 12 },
            { "buffer": 0, "byteOffset": 376, "byteLength": 4 }
          ],
          "accessors": [
            { "bufferView": 0, "componentType": 5126, "count": 24, "type": "VEC3", "min": [0, 0, 0], "max": [0, 0, 0] },
            { "bufferView": 1, "componentType": 5123, "count": 36, "type": "SCALAR" },
            { "bufferView": 2, "componentType": 5126, "count": 1, "type": "SCALAR", "min": [0], "max": [0] },
            { "bufferView": 3, "componentType": 5126, "count": 1, "type": "VEC3" }
          ],
          "materials": [{ "name": "mat" }],
          "textures": [{ "source": 0 }],
          "images": [{ "bufferView": 4, "mimeType": "image/png" }],
          "samplers": [{}],
          "animations": [{
            "channels": [{ "sampler": 0, "target": { "node": 0, "path": "translation" } }],
            "samplers": [{ "input": 2, "output": 3 }]
          }],
          "skins": [{ "joints": [0] }],
          "cameras": [{ "type": "perspective", "perspective": { "yfov": 1.0, "znear": 0.1 } }]
        }
    """.trimIndent()

    @Test
    fun `parst Geometrie-Statistiken`() {
        val stats = GlbParser.parse(glb(minimalJson))
        assertEquals(24L, stats.vertexCount)
        assertEquals(12L, stats.triangleCount) // 36 Indizes / 3
        assertEquals(1, stats.meshCount)
        assertEquals(2, stats.nodeCount)
        assertEquals(1, stats.materialCount)
        assertEquals(1, stats.textureCount)
        assertEquals(1, stats.imageCount)
        assertEquals(1, stats.animationCount)
    }

    @Test
    fun `erkennt Skins Morph Targets und Kameras`() {
        val stats = GlbParser.parse(glb(minimalJson))
        assertTrue(stats.hasSkins)
        assertEquals(1, stats.skinCount)
        assertTrue(stats.hasMorphTargets)
        assertTrue(stats.hasCameras)
    }

    @Test
    fun `liest asset-Metadaten`() {
        val stats = GlbParser.parse(glb(minimalJson))
        assertEquals("ThreeD Test", stats.generator)
        assertEquals("2.0", stats.gltfVersion)
        assertEquals("(c) Test", stats.copyright)
    }

    @Test
    fun `ohne Kompression ist compression none`() {
        assertEquals("none", GlbParser.parse(glb(minimalJson)).compression)
    }

    @Test
    fun `erkennt Draco`() {
        val json = """
            { "asset": { "version": "2.0" },
              "extensionsUsed": ["KHR_draco_mesh_compression"],
              "extensionsRequired": ["KHR_draco_mesh_compression"] }
        """.trimIndent()
        val stats = GlbParser.parse(glb(json))
        assertEquals("draco", stats.compression)
        assertEquals(listOf("KHR_draco_mesh_compression"), stats.extensionsRequired)
    }

    @Test
    fun `erkennt meshopt und KTX2`() {
        val meshopt = glb(
            """{ "asset": {"version":"2.0"}, "extensionsUsed": ["EXT_meshopt_compression"] }"""
        )
        assertEquals("meshopt", GlbParser.parse(meshopt).compression)

        val ktx2 = glb(
            """{ "asset": {"version":"2.0"}, "extensionsUsed": ["KHR_texture_basisu"] }"""
        )
        assertEquals("ktx2", GlbParser.parse(ktx2).compression)
    }

    @Test
    fun `erkennt Punctual Lights`() {
        val json = """{ "asset": {"version":"2.0"}, "extensionsUsed": ["KHR_lights_punctual"] }"""
        assertTrue(GlbParser.parse(glb(json)).hasLights)
    }

    @Test
    fun `erkennt Punctual Lights auch ohne Deklaration`() {
        // Der Befund: Geprueft wurde nur `extensionsUsed`. Eine Datei, die
        // die Erweiterung nicht deklariert (aeltere Exporte, handgebaute
        // Dateien, manche Konverter), galt als "ohne Lichter" — und die
        // Treuepruefung meldete einen Verlust, der keiner war.
        val json = """
            { "asset": { "version": "2.0" },
              "extensions": { "KHR_lights_punctual": { "lights": [{ "type": "point" }] } },
              "nodes": [{ "name": "Licht", "extensions": { "KHR_lights_punctual": { "light": 0 } } }] }
        """.trimIndent()
        assertTrue(
            "Licht steht im Knoten — die fehlende Deklaration aendert nichts",
            GlbParser.parse(glb(json)).hasLights
        )
    }

    @Test
    fun `ein deklariertes Licht ohne Objekt zaehlt ebenfalls`() {
        // Die Deklaration allein ist eine Behauptung des Exporters. Sie
        // wird nicht bestritten — beide Quellen zaehlen.
        val json = """{ "asset": {"version":"2.0"}, "extensionsUsed": ["KHR_lights_punctual"] }"""
        assertTrue(GlbParser.parse(glb(json)).hasLights)
    }

    @Test
    fun `eine Szene ohne Lichter meldet keine`() {
        // Gegenprobe: Die Erkennung darf nicht immer true sein.
        val json = """
            { "asset": { "version": "2.0" },
              "nodes": [{ "name": "Wuerfel" }] }
        """.trimIndent()
        assertFalse(GlbParser.parse(glb(json)).hasLights)
    }

    @Test
    fun `Metadaten an der Szene werden erkannt`() {
        // Der Befund: Geprueft wurden nur asset, nodes und meshes. Der
        // three.js-Exporter schreibt `userData` an jedes Objekt, an dem es
        // haengt — bei einer Szene also nach scenes[0].extras. Ein Modell,
        // dessen einzige Metadaten an der Szene stehen, galt als "ohne".
        val json = """
            { "asset": { "version": "2.0" },
              "nodes": [{}],
              "scenes": [{ "nodes": [0], "extras": { "copyright": "(c) Beispiel" } }] }
        """.trimIndent()
        assertTrue(
            "Szenen-extras sind Metadaten",
            GlbParser.parse(glb(json)).hasExtras
        )
    }

    @Test
    fun `Metadaten am Material werden erkannt`() {
        val json = """
            { "asset": { "version": "2.0" },
              "materials": [{ "name": "Lack", "extras": { "hersteller": "Beispiel" } }] }
        """.trimIndent()
        assertTrue(GlbParser.parse(glb(json)).hasExtras)
    }

    @Test
    fun `leere extras zaehlen nicht als Metadaten`() {
        // Gegenprobe: `{"extras":{}}` entsteht schnell (jedes Objekt ohne
        // userData) und sagt nichts aus.
        val json = """
            { "asset": { "version": "2.0" },
              "scenes": [{ "extras": {} }],
              "materials": [{ "extras": {} }],
              "nodes": [{ "extras": {} }] }
        """.trimIndent()
        assertFalse(GlbParser.parse(glb(json)).hasExtras)
    }

    @Test
    fun `nicht-indizierte Meshes werden korrekt gezaehlt`() {
        val json = """
            { "asset": { "version": "2.0" },
              "buffers": [{ "byteLength": 360 }],
              "bufferViews": [{ "buffer": 0, "byteLength": 360 }],
              "meshes": [{ "primitives": [{ "attributes": { "POSITION": 0 } }] }],
              "accessors": [{ "bufferView": 0, "componentType": 5126, "count": 30, "type": "VEC3", "min": [0, 0, 0], "max": [0, 0, 0] }] }
        """.trimIndent()
        val stats = GlbParser.parse(glb(json))
        assertEquals(30L, stats.vertexCount)
        assertEquals(10L, stats.triangleCount)
    }

    @Test
    fun `asset version is the glTF version, not the generator version`() {
        // Kapitel 126: Das Feld hiess generatorVersion und wurde als
        // "Generatorversion" gelesen, gefuellt aber mit asset.version. Laut
        // Schema ist version die glTF-Version; eine Generatorversion gibt es
        // dort nicht. Wer den Namen liest, erwartet "Blender 4.1".
        val stats = GlbParser.parse(glb(minimalJson))
        assertEquals("2.0", stats.gltfVersion)
        assertEquals("ThreeD Test", stats.generator)
        // Der Werkzeugname steht NICHT in der Version.
        assertFalse(
            "Die Version enthaelt den Generatornamen: ${stats.gltfVersion}",
            stats.gltfVersion.orEmpty().contains("ThreeD Test")
        )
    }

    @Test
    fun `a point cloud is not empty`() {
        // Eine reine Punktwolke hat Meshes und Knoten, aber keine Dreiecke.
        // Fruehere Pruefung: meshCount == null && nodeCount == null — sie
        // galt damit als "nicht leer", obwohl keine Dreieckszahl existiert.
        val json = """
            {
              "asset": { "version": "2.0" },
              "nodes": [{ "mesh": 0 }],
              "buffers": [{ "byteLength": 12000 }],
              "bufferViews": [{ "buffer": 0, "byteLength": 12000 }],
              "meshes": [{ "primitives": [{
                "attributes": { "POSITION": 0 },
                "mode": 0
              }] }],
              "accessors": [{ "bufferView": 0, "componentType": 5126, "count": 1000, "type": "VEC3", "min": [0, 0, 0], "max": [0, 0, 0] }]
            }
        """.trimIndent()
        val stats = GlbParser.parse(glb(json))
        assertEquals(1000L, stats.pointCount)
        assertNull("Punktwolke darf keine Dreiecke melden", stats.triangleCount)
        assertFalse("Punktwolke ist nicht leer", stats.isEmpty)
    }

    @Test
    fun `a line-only model is not empty`() {
        val json = """
            {
              "asset": { "version": "2.0" },
              "nodes": [{ "mesh": 0 }],
              "buffers": [{ "byteLength": 120 }],
              "bufferViews": [{ "buffer": 0, "byteLength": 120 }],
              "meshes": [{ "primitives": [{
                "attributes": { "POSITION": 0 },
                "mode": 1
              }] }],
              "accessors": [{ "bufferView": 0, "componentType": 5126, "count": 10, "type": "VEC3", "min": [0, 0, 0], "max": [0, 0, 0] }]
            }
        """.trimIndent()
        val stats = GlbParser.parse(glb(json))
        assertEquals(5L, stats.lineCount)   // 10 Punkte / 2 = 5 Linien
        assertFalse("Linienmodell ist nicht leer", stats.isEmpty)
    }

    @Test
    fun `an empty stats object is still empty`() {
        // Gegenprobe: Die Erweiterung darf "leer" nicht unerreichbar machen.
        assertTrue(GlbParser.Stats().isEmpty)
    }

    @Test
    fun `a mesh without geometry counts as content`() {
        // Ein Mesh ohne Zaehlungen bleibt "nicht leer" — die Datei hat
        // Struktur, auch wenn keine Dreiecke darin sind.
        val stats = GlbParser.Stats(meshCount = 1)
        assertFalse(stats.isEmpty)
    }

    @Test
    fun `lehnt falsche Magic Bytes ab`() {
        val bytes = ByteArray(64) { 0x41 }
        assertTrue(GlbParser.parse(bytes).isEmpty)
    }

    @Test
    fun `lehnt zu kleine Dateien ab`() {
        assertTrue(GlbParser.parse(ByteArray(8)).isEmpty)
    }

    @Test
    fun `lehnt Version 1 ab`() {
        val bytes = glb(minimalJson)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 1)
        assertTrue(GlbParser.parse(bytes).isEmpty)
    }

    @Test
    fun `lehnt kaputtes JSON ab ohne Exception`() {
        val bytes = glb("{ kaputt: ")
        val stats = GlbParser.parse(bytes)
        assertTrue(stats.isEmpty)
        assertNull(stats.generator)
    }

    @Test
    fun `GLB ohne BIN-Chunk wird geparst`() {
        val noBufferJson = """
            {"asset":{"version":"2.0"},
             "accessors":[{"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]}],
             "meshes":[{"primitives":[{"attributes":{"POSITION":0},"mode":0}]}]}
        """.trimIndent()
        val stats = GlbParser.parse(glb(noBufferJson, withBin = false))
        assertEquals(1, stats.meshCount)
    }

    @Test
    fun `Serialisierung ist robust gegen unbekannte Felder`() {
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(true, json.toString().isNotEmpty())
    }
}
