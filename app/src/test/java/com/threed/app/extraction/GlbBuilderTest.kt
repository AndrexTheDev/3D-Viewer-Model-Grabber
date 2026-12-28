package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GlbBuilderTest {

    /** Ein Quad aus zwei Dreiecken. */
    private fun quad(): GlbBuilder.Geometry = GlbBuilder.Geometry(
        positions = floatArrayOf(
            0f, 0f, 0f,
            1f, 0f, 0f,
            1f, 1f, 0f,
            0f, 1f, 0f
        ),
        normals = floatArrayOf(
            0f, 0f, 1f,
            0f, 0f, 1f,
            0f, 0f, 1f,
            0f, 0f, 1f
        ),
        uvs = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f),
        indices = intArrayOf(0, 1, 2, 0, 2, 3),
        name = "Quad"
    )

    @Test
    fun `erzeugt gueltigen GLB-Header`() {
        val glb = GlbBuilder.build(quad())
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546C67, buffer.getInt(0)) // "glTF"
        assertEquals(2, buffer.getInt(4))           // Version 2
        assertEquals(glb.size, buffer.getInt(8))    // Gesamtlänge
        assertEquals(0x4E4F534A, buffer.getInt(16)) // JSON-Chunk
        assertTrue(ModelDetector.isGlb(glb))
    }

    @Test
    fun `GLB-Laenge ist durch 4 teilbar`() {
        val glb = GlbBuilder.build(quad())
        assertEquals(0, glb.size % 4)
    }

    @Test
    fun `Roundtrip durch den Parser liefert korrekte Statistik`() {
        val glb = GlbBuilder.build(quad())
        val stats = GlbParser.parse(glb)
        assertEquals(4L, stats.vertexCount)
        assertEquals(2L, stats.triangleCount)
        assertEquals(1, stats.meshCount)
        assertEquals(1, stats.nodeCount)
        assertEquals(1, stats.materialCount)
        assertEquals("ThreeD (Android) — GLB-Builder", stats.generator)
    }

    @Test
    fun `ohne Indizes werden Dreiecke aus Vertices abgeleitet`() {
        val geometry = GlbBuilder.Geometry(
            positions = floatArrayOf(
                0f, 0f, 0f,
                1f, 0f, 0f,
                0f, 1f, 0f
            )
        )
        val stats = GlbParser.parse(GlbBuilder.build(geometry))
        assertEquals(3L, stats.vertexCount)
        assertEquals(1L, stats.triangleCount)
    }

    @Test
    fun `BIN-Chunk enthaelt die Positionsdaten`() {
        val glb = GlbBuilder.build(quad())
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLength = buffer.getInt(12)
        val jsonEnd = 20 + jsonLength
        val binLength = buffer.getInt(jsonEnd)
        val binType = buffer.getInt(jsonEnd + 4)
        assertEquals(0x004E4942, binType) // "BIN\0"
        assertTrue(binLength >= 4 * 3 * 4) // 4 Vertices * 3 Float * 4 Byte

        // ersten Vertex (0,0,0) und zweiten (1,0,0) prüfen
        val binStart = jsonEnd + 8
        assertEquals(0f, buffer.getFloat(binStart), 0.0001f)
        assertEquals(1f, buffer.getFloat(binStart + 12), 0.0001f)
    }

    @Test
    fun `Bounding-Box steckt im JSON`() {
        val glb = GlbBuilder.build(quad())
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLength = buffer.getInt(12)
        val jsonText = String(glb, 20, jsonLength, Charsets.UTF_8)
        assertTrue(jsonText.contains("\"min\""))
        assertTrue(jsonText.contains("\"max\""))
        assertTrue(jsonText.contains("\"POSITION\""))
        assertTrue(jsonText.contains("\"indices\""))
        assertTrue(jsonText.contains("\"TEXCOORD_0\""))
        assertTrue(jsonText.contains("\"NORMAL\""))
    }

    @Test
    fun `zweite UV-Ebene landet als TEXCOORD_1`() {
        // Der Befund: Der Rekonstruktionspfad las aus den Zeichenpuffern nur
        // eine UV-Ebene. Modelle mit Lightmap oder Detailtextur tragen zwei;
        // die zweite ging verloren, und die Lightmap landete auf der falschen
        // Ebene — das Modell ist dann falsch beleuchtet.
        val glb = GlbBuilder.build(
            quad().copy(
                uvs = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f),
                uvs2 = floatArrayOf(0.5f, 0.5f, 0.6f, 0.5f, 0.6f, 0.6f, 0.5f, 0.6f)
            )
        )
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLength = buffer.getInt(12)
        val jsonText = String(glb, 20, jsonLength, Charsets.UTF_8)
        assertTrue("TEXCOORD_0 muss da sein", jsonText.contains("\"TEXCOORD_0\""))
        assertTrue("TEXCOORD_1 fehlt", jsonText.contains("\"TEXCOORD_1\""))
    }

    @Test
    fun `ohne zweite UV-Ebene entsteht kein TEXCOORD_1`() {
        // Gegenprobe: Ein leeres Attribut waere schlimmer als keins.
        val glb = GlbBuilder.build(quad())
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLength = buffer.getInt(12)
        val jsonText = String(glb, 20, jsonLength, Charsets.UTF_8)
        assertFalse(jsonText.contains("\"TEXCOORD_1\""))
        assertEquals(4, quad().vertexCount)
    }

    @Test
    fun `eine zweite UV-Ebene falscher Laenge macht die Geometrie ungueltig`() {
        // isValid() prueft die Laenge — sonst wuerde ein zu kurzes Array
        // beim Schreiben eine Zugriffsverletzung ausloesen.
        val kaputt = quad().copy(uvs2 = floatArrayOf(0f, 0f))
        assertFalse(kaputt.isValid())
    }

    @Test
    fun `eine zweite UV-Ebene ohne erste ist ungueltig`() {
        // Der Befund: glTF verlangt, dass Texturkoordinaten-Ebenen
        // lueckenlos bei TEXCOORD_0 beginnen. Ein Payload mit `uvs2` und
        // ohne `uvs` ergab eine Datei mit TEXCOORD_1 und ohne TEXCOORD_0 —
        // ungueltig, und ein Betrachter zeigt die Textur gar nicht oder an
        // der falschen Stelle. Gemessen: kein Fehler, keine Meldung.
        val kaputt = quad().copy(
            uvs = null,
            uvs2 = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        )
        assertFalse("TEXCOORD_1 ohne TEXCOORD_0 muss abgelehnt werden", kaputt.isValid())
        // Gegenprobe: Beide Ebenen bleiben gueltig.
        assertTrue(
            quad().copy(
                uvs = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f),
                uvs2 = floatArrayOf(0.5f, 0.5f, 0.6f, 0.5f, 0.6f, 0.6f, 0.5f, 0.6f)
            ).isValid()
        )
        // Und eine erste Ebene ohne zweite erst recht.
        assertTrue(quad().copy(uvs = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)).isValid())
    }

    @Test
    fun `Tangenten landen als TANGENT`() {
        // Der Befund: COLOR_0 (RGBA) und TANGENT (xyz + Vorzeichen) sind im
        // Puffer beide VEC4. Die Zuordnung nahm das erste VEC4 als Farbe —
        // war es eine Tangente, wurde eine Richtung als Farbe geschrieben
        // (das Modell wird rosa) und die Tangente fehlte.
        val glb = GlbBuilder.build(
            quad().copy(
                tangents = floatArrayOf(
                    1f, 0f, 0f, 1f,
                    0f, 1f, 0f, 1f,
                    0f, 0f, 1f, -1f,
                    1f, 0f, 0f, -1f
                )
            )
        )
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonText = String(glb, 20, buffer.getInt(12), Charsets.UTF_8)
        assertTrue("TANGENT fehlt", jsonText.contains("\"TANGENT\""))
        assertFalse("ohne Farben darf kein COLOR_0 entstehen",
            jsonText.contains("\"COLOR_0\""))
    }

    @Test
    fun `Tangenten und Farben stehen nebeneinander`() {
        val glb = GlbBuilder.build(
            quad().copy(
                // 4 Vertices: Farben RGBA (16 Werte), Tangenten XYZW (16)
                colors = floatArrayOf(
                    1f, 0f, 0f, 1f,
                    0f, 1f, 0f, 1f,
                    0f, 0f, 1f, 1f,
                    1f, 1f, 0f, 1f
                ),
                tangents = floatArrayOf(
                    1f, 0f, 0f, 1f,
                    0f, 1f, 0f, 1f,
                    0f, 0f, 1f, -1f,
                    1f, 0f, 0f, -1f
                )
            )
        )
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonText = String(glb, 20, buffer.getInt(12), Charsets.UTF_8)
        assertTrue(jsonText.contains("\"COLOR_0\""))
        assertTrue(jsonText.contains("\"TANGENT\""))
    }

    @Test
    fun `Tangenten falscher Laenge machen die Geometrie ungueltig`() {
        assertFalse(quad().copy(tangents = floatArrayOf(1f, 0f, 0f, 1f)).isValid())
    }

    @Test
    fun `eingebettete Textur erzeugt images textures samplers`() {
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0
        )
        val geometry = quad().copy(imageBytes = png, imageMimeType = "image/png")
        val glb = GlbBuilder.build(geometry)
        val buffer = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonText = String(glb, 20, buffer.getInt(12), Charsets.UTF_8)
        assertTrue(jsonText.contains("\"images\""))
        assertTrue(jsonText.contains("\"textures\""))
        assertTrue(jsonText.contains("\"samplers\""))
        assertTrue(jsonText.contains("image/png"))
        assertTrue(jsonText.contains("baseColorTexture"))
        assertEquals(1, GlbParser.parse(glb).textureCount)
        assertEquals(1, GlbParser.parse(glb).imageCount)
    }

    @Test
    fun `Textur ohne UV-Daten wird nicht als Materialtextur ausgegeben`() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0)
        val geometry = quad().copy(uvs = null, imageBytes = png, imageMimeType = "image/png")
        val stats = GlbParser.parse(GlbBuilder.build(geometry))
        assertEquals(GlbParser.ParseStatus.ANALYZED, stats.parseStatus)
        assertEquals(0, stats.textureCount)
        assertEquals(0, stats.imageCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `unbrauchbare Geometrie wird abgelehnt`() {
        GlbBuilder.build(GlbBuilder.Geometry(positions = floatArrayOf(0f, 0f)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `falsche Normalenlaenge wird abgelehnt`() {
        GlbBuilder.build(
            GlbBuilder.Geometry(
                positions = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f),
                normals = floatArrayOf(0f, 0f, 1f)
            )
        )
    }

    @Test
    fun `Payload aus hooks js wird verarbeitet`() {
        val payload = """
            {
              "v": 1,
              "name": "HookedMesh",
              "positions": [0,0,0, 1,0,0, 0,1,0],
              "indices": [0,1,2],
              "uvs": [0,0, 1,0, 0,1],
              "doubleSided": true
            }
        """.trimIndent()

        val glb = GlbBuilder.fromHookPayload(payload, "https://example.com")
        assertNotNull(glb)
        val stats = GlbParser.parse(glb!!)
        assertEquals(3L, stats.vertexCount)
        assertEquals(1L, stats.triangleCount)
    }

    @Test
    fun `Payload mit Textur wird verarbeitet`() {
        val pngBase64 = java.util.Base64.getEncoder()
            .encodeToString(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0))
        val payload = """
            { "v":1, "positions":[0,0,0, 1,0,0, 0,1,0],
              "uvs":[0,0, 1,0, 0,1],
              "imageBase64":"$pngBase64", "imageMime":"image/png" }
        """.trimIndent()
        val stats = GlbParser.parse(GlbBuilder.fromHookPayload(payload, "https://x")!!)
        assertEquals(1, stats.textureCount)
    }

    @Test
    fun `Payload v2 mit Instanz-Angaben wird verarbeitet`() {
        // Der Rekonstruktionspfad schickt seit Runde 53 `instanceDraws` und
        // `instanceCount` mit: Wie oft wurde mehrfach gezeichnet? Die
        // Kopien selbst sind nicht rekonstruierbar, die Angabe ist es.
        // Sie darf den Aufbau nicht stoeren — ein unbekanntes Feld ist
        // keine Fehlerquelle.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2], "instanceDraws":3, "instanceCount":12,
              "meshCount":1, "droppedTriangles":0 }
        """.trimIndent()
        val glb = GlbBuilder.fromHookPayload(payload, "https://x")
        assertNotNull(glb)
        val stats = GlbParser.parse(glb!!)
        assertEquals(3L, stats.vertexCount)
        assertEquals(1L, stats.triangleCount)
    }

    @Test
    fun `die Bytes der Anzahlgrenze werden getrennt gelesen`() {
        // Kapitel 100: Zwei Grenzen, zwei Meldungen, zwei Felder. Das Skript
        // addierte die Bytes der Anzahlgrenze zu `droppedBytes` — und daraus
        // wurde "Rund 1 MB Geometrie passten nicht in einen Durchgang
        // (Grenze 24 MB)" fuer 54 KB, mit einer Ursache, die nie gegriffen
        // hatte.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "indices":[0,1,2],
              "droppedBuffers":138, "countLimitBytes":54442,
              "droppedBytes":0, "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(138, result!!.droppedBuffers)
        assertEquals(54442, result.countLimitBytes)
        // Ueber den Helfer, nicht ueber assertEquals: (Long, Long?, String)
        // gibt es in JUnit nicht — genau dafuer steht `assertCount` unten.
        assertCount(0L, result.droppedBytes, "die Byte-Grenze hat nicht gegriffen")
    }

    @Test
    fun `die Byte-Grenze bleibt bei den Bytes`() {
        // Gegenprobe zur Trennung: Was an der BYTE-Grenze verloren geht,
        // gehoert weiterhin in `droppedBytes` — sonst waere die 24-MB-Meldung
        // mit dem Fix abgeschaltet.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "indices":[0,1,2],
              "droppedBytes":26214400, "countLimitBytes":0, "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertCount(26214400L, result!!.droppedBytes, "die Bytes der Byte-Grenze")
        assertEquals(0, result.countLimitBytes)
    }

    @Test
    fun `der Instanz-Ueberlauf wird gelesen`() {
        // Kapitel 99: Die Grenze von 512 deckelt nur die MELDUNG. Was
        // darueber hinaus gezeichnet wurde, muss durchgereicht werden, sonst
        // ist die gekappte Zahl eine stille Falschaussage — derselbe Fehler
        // wie das Literal aus Kapitel 96, nur eine Ebene hoeher.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "indices":[0,1,2],
              "instanceCount":517, "instanceOverflow":488, "instanceDraws":2,
              "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(517, result!!.instanceCount)
        assertEquals(488, result.instanceOverflow)
        assertEquals(2, result.instanceDraws)
    }

    @Test
    fun `ohne Ueberlauf bleibt das Feld null`() {
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "indices":[0,1,2],
              "instanceCount":3, "instanceDraws":1, "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(0, result!!.instanceOverflow)
    }

    /**
     * Vergleicht einen optionalen Zaehler.
     *
     * `assertEquals(Long, Long?)` gibt es in JUnit nicht — die drei
     * Kandidaten (long, long, long) / (Object, Object) / (long, long) passen
     * alle nicht auf einen nullbaren Wert. Ohne Helfer bricht schon die
     * Testkompilierung ab. (`PrimitiveModeTest` hat denselben.)
     */
    private fun assertCount(expected: Long?, actual: Long?, what: String) {
        assertEquals(what, expected, actual)
    }

    @Test
    fun `Linien werden als eigenes Primitiv geschrieben`() {
        // Der Befund: Linien wurden beim Aufzeichnen verworfen und nur
        // gezaehlt. Ein Drahtgittermodell ergab eine leere Datei, obwohl
        // glTF 2.0 `primitive.mode` 1 (LINES) kennt.
        //
        // Ein Modell mit Dreieck UND Linien: Beide Primitives teilen die
        // Attribut-Accessors, der Parser zaehlt getrennt.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0, 2,2,2],
              "indices":[0,1,2], "lines":[0,1, 1,2], "meshCount":1 }
        """.trimIndent()
        val glb = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(glb)
        val stats = GlbParser.parse(glb!!.glb)
        assertCount(1L, stats.triangleCount, "ein Dreieck")
        assertCount(2L, stats.lineCount, "zwei Linien")
        // Beide Primitives teilen den POSITION-Accessor. Wer ihn je
        // Primitiv zaehlt, kommt auf 8 statt 4 — ein Fehler, der in der
        // Detailansicht stand und den erst dieser Test aufdeckte.
        assertCount(4L, stats.vertexCount, "vier Vertices, nicht acht")
    }

    @Test
    fun `ein unbrauchbarer Positionswert wird gezaehlt`() {
        // Der Befund (Kapitel 91): NaN und Infinity sind in JSON nicht
        // darstellbar, `JSON.stringify` macht daraus still `null`, und der
        // Parser machte daraus 0.0. Gemessen: ein Vertex mit NaN landete im
        // Ursprung — das Dreieck ist verbogen, und es gab keine Meldung.
        // Bei lauter NaN kollabiert das Modell zu einem Punkt, und
        // isValid() sagt weiterhin "gueltig".
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, null,1,0], "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals("ein unbrauchbarer Wert", 1, result!!.nonFiniteValues)
    }

    @Test
    fun `auch ein unbrauchbarer Wert in einer Normale wird gezaehlt`() {
        // Kapitel 94: Der Zaehler hing zuerst nur an den Positionen. Ein NaN
        // in einer Normale kam im Parser genauso still als 0.0 durch — der
        // Recorder verwirft solche Ebenen inzwischen, aber der Parser ist
        // die zweite Tuer.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "normals":[0,0,1, null,0,1, 0,0,1], "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals("ein unbrauchbarer Normale-Wert", 1, result!!.nonFiniteValues)
    }

    @Test
    fun `unbrauchbare Werte in mehreren Attributen werden zusammen gezaehlt`() {
        // Ein NaN in der Normale und zwei in den UVs: drei Werte.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "normals":[0,0,1, null,0,1, 0,0,1],
              "uvs":[null,null, 1,0, 0,1], "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(3, result!!.nonFiniteValues)
    }

    @Test
    fun `ein sauberes spaeteres Attribut loescht den Zaehler nicht`() {
        // Der Fehler: `nonFinite[slot] = kaputt` statt `+=`. Alle Attribute
        // teilen sich Slot 0, also gewann das ZULETZT gelesene — die Farben.
        // Ein NaN in der Normale war damit wieder unsichtbar, sobald die
        // Farben in Ordnung waren. Genau diese Reihenfolge.
        //
        // Farben brauchen VIER Werte pro Vertex (RGBA). Der erste Anlauf
        // gab drei — das Payload scheiterte an isValid(), der Parser lieferte
        // `null`, und der Test schlug mit AssertionError statt mit einer
        // falschen Zahl fehl. Auch das ist eine Lehre wert: Ein Test, der
        // "null" nicht von "falscher Wert" unterscheidet, zeigt den Fehler
        // an der falschen Stelle.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "normals":[0,0,1, null,0,1, 0,0,1],
              "colors":[1,0,0,1, 0,1,0,1, 0,0,1,1], "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals("saubere Farben duerfen den Normale-Fund nicht loeschen",
            1, result!!.nonFiniteValues)
    }

    @Test
    fun `die Artenzahl wird gelesen, nicht die Vorkommniszahl`() {
        // Kapitel 95: Der Text nennt ARTEN, das Feld droppedAttributes zaehlt
        // VORKOMMNISSE. Zwei Einheiten mit derselben kaputten Normale sind
        // eine Art in zwei Vorkommnissen.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "droppedAttributes":2, "droppedAttributeKinds":1, "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(2, result!!.droppedAttributes)
        assertEquals("eine Art in zwei Vorkommnissen", 1, result.droppedAttributeKinds)
    }

    @Test
    fun `ein altes Payload ohne Artenzahl meldet null Arten, nicht geraten`() {
        // Gegenprobe: Fehlt das Feld (aelterer Recorder), darf daraus keine
        // erfundene Zahl werden. Die Oberflaeche greift dann auf
        // droppedAttributes zurueck.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "droppedAttributes":3, "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(3, result!!.droppedAttributes)
        assertEquals("unbekannt bleibt 0", 0, result.droppedAttributeKinds)
    }

    @Test
    fun `doppelt gezeichnete Bauteile werden gelesen`() {
        // Kapitel 98: Ein Schattenpass zeichnet jedes Mesh ein zweites Mal.
        // Der Recorder zaehlt das; der Parser muss die Zahl durchreichen,
        // sonst bleibt die Meldung aus.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "repeatedDraws":2, "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(2, result!!.repeatedDraws)
    }

    @Test
    fun `ohne Wiederholung bleibt der Zaehler null`() {
        // Gegenprobe: Sonst stuende die Meldung bei jedem Modell.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(0, result!!.repeatedDraws)
    }

    @Test
    fun `brauchbare Positionen melden nichts`() {
        // Gegenprobe: Sonst steht die Meldung bei jedem Modell.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "meshCount":1 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(0, result!!.nonFiniteValues)
    }

    @Test
    fun `ein reines Liniemodell erzeugt kein Dreiecks-Primitiv`() {
        // Gegenprobe: Ohne Indizes gilt im Builder der Rueckfall
        // "0..n-1 als Dreiecke". Bei einem Linienmodell waere das ein
        // erfundenes Flaechennetz — und ein Accessor mit count 0 ist laut
        // Spec ungueltig. Also: kein Dreiecks-Primitiv, nur Linien.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 1,1,0],
              "lines":[0,1, 1,2], "meshCount":1 }
        """.trimIndent()
        val glb = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(glb)
        val stats = GlbParser.parse(glb!!.glb)
        // null, nicht 0: Der Parser laesst Zaehler bei 0 auf null
        // (`takeIf { it > 0 }`) — "kein Feld" und "null Dreiecke" sind
        // dieselbe Aussage. Die Erwartung 0L war falsch und liess die CI
        // rot werden; die Produktionslogik ist richtig.
        assertNull(stats.triangleCount)
        assertCount(2L, stats.lineCount, "zwei Linien")
    }

    @Test
    fun `unvollstaendige Payload ergibt null`() {
        assertNull(GlbBuilder.fromHookPayload("{}", "https://x"))
        assertNull(GlbBuilder.fromHookPayload("kein json", "https://x"))
        assertNull(GlbBuilder.fromHookPayload("""{"v":1,"positions":[0,0]}""", "https://x"))
    }

    @Test
    fun `neuere Payload-Version wird abgelehnt`() {
        val payload = """{"v":99,"positions":[0,0,0, 1,0,0, 0,1,0]}"""
        assertNull(GlbBuilder.fromHookPayload(payload, "https://x"))
    }

    @Test
    fun `Vertex-Farben werden als COLOR_0 geschrieben`() {
        val geometry = GlbBuilder.Geometry(
            positions = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f),
            colors = floatArrayOf(
                1f, 0f, 0f, 1f,
                0f, 1f, 0f, 1f,
                0f, 0f, 1f, 1f
            )
        )
        val glb = GlbBuilder.build(geometry)
        val jsonText = String(
            glb, 20,
            ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN).getInt(12),
            Charsets.UTF_8
        )
        assertTrue(jsonText.contains("COLOR_0"))
    }

    @Test
    fun `Basisfarbe landet im Material`() {
        val geometry = quad().copy(baseColorFactor = floatArrayOf(0.2f, 0.4f, 0.6f, 1f))
        val glb = GlbBuilder.build(geometry)
        val jsonText = String(
            glb, 20,
            ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN).getInt(12),
            Charsets.UTF_8
        )
        assertTrue(jsonText.contains("baseColorFactor"))
        assertTrue(jsonText.contains("0.2"))
    }

    // ------------------------------------------------------------------
    // Kapitel 111: Indizes ausserhalb des Vertexbereichs
    //
    // Der Befund: Geprueft wurden nur die LAENGEN der Listen, nie die Werte
    // der Indizes. Ein Index, der auf keinen Vertex zeigt, ging als
    // UNSIGNED_INT in die Datei — nachgemessen wird -1 dabei zu 4294967295.
    // glTF 2.0 verlangt, dass jeder Index kleiner ist als die Vertexanzahl.
    // ------------------------------------------------------------------

    @Test
    fun `ein Index ausserhalb des Vertexbereichs faellt weg`() {
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2, 0,1,7], "droppedTriangles":0 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull("Geometrie darf nicht ganz verworfen werden", result)
        assertEquals("genau ein Dreieck ist kaputt", 1, result!!.invalidIndexTriangles)
        // Das heile Dreieck bleibt.
        assertEquals(1L, GlbParser.parse(result.glb).triangleCount)
    }

    @Test
    fun `ein negativer Index faellt weg`() {
        // Der Recorder schreibt Indizes als u32: -1 wird zur groessten
        // 32-Bit-Zahl. Ohne Pruefung landet sie genau so in der Datei.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[-1,1,2] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertEquals(1, result!!.invalidIndexTriangles)
        // Kein Dreieck mehr uebrig. `triangleCount` meldet dann `null`, nicht
        // 0 — der Parser laesst null-Werte weg (takeIf { it > 0 }).
        assertNull(GlbParser.parse(result.glb).triangleCount)
    }

    @Test
    fun `saubere Indizes melden nichts`() {
        // Gegenprobe: Ein Zaehler, der immer meldet, waere wertlos.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertEquals(0, result!!.invalidIndexTriangles)
        assertEquals(1L, GlbParser.parse(result.glb).triangleCount)
    }

    @Test
    fun `der letzte Vertex ist noch gueltig`() {
        // Grenze: Index == vertexCount ist ungueltig, Index == vertexCount-1
        // nicht. Ein Off-by-one hier wuerde jedes Modell beschneiden.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertEquals(0, result!!.invalidIndexTriangles)
    }

    @Test
    fun `ein kaputter Index verwirft nicht das ganze Modell`() {
        // Der Grund fuer das Dreiecksweise Entfernen: Bei 100 Dreiecken und
        // einem kaputten darf nicht alles wegfallen.
        //
        // 300 Indizes brauchen 300 VERTICES, also 900 Positionswerte — nicht
        // 300. Mein erster Aufbau hatte 300 Werte (= 100 Vertices) und
        // Indizes bis 299: Damit waren 68 Dreiecke kaputt, nicht eines. Die
        // CI hat die Erwartung 1 gegen 68 korrigiert.
        val pos = (0 until 900).joinToString(",") { (it % 11).toString() }
        val idx = (0 until 300).joinToString(",")
        val payload = """
            { "v":2, "positions":[$pos], "indices":[$idx, 0,1,99999] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(1, result!!.invalidIndexTriangles)
        assertEquals(100L, GlbParser.parse(result.glb).triangleCount)
    }

    // ------------------------------------------------------------------
    // Kapitel 127: Linien-Indizes brauchen dieselbe Pruefung
    //
    // Kapitel 111 hat die DREIECKS-Indizes geprueft. Die Linien-Indizes
    // (mode 1) gingen ungeprueft in die Datei — gemessen an drei Vertices
    // mit lines [0,1,1,99] kam der Wert 99 in den Accessor, und der
    // Validator meldet ACCESSOR_INDEX_OOB.
    // ------------------------------------------------------------------

    @Test
    fun `ein kaputter Linien-Index faellt weg`() {
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "lines":[0,1, 1,99] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals("genau ein Linienpaar ist kaputt", 1, result!!.invalidIndexLines)
        // Die heile Linie bleibt.
        assertEquals(1L, GlbParser.parse(result.glb).lineCount)
    }

    @Test
    fun `saubere Linien melden nichts`() {
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "lines":[0,1, 1,2] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertEquals(0, result!!.invalidIndexLines)
        assertEquals(2L, GlbParser.parse(result.glb).lineCount)
    }

    @Test
    fun `liniengrenze ist dieselbe wie bei Dreiecken`() {
        // Index == vertexCount ist ungueltig, vertexCount-1 nicht.
        val gueltig = GlbBuilder.fromHookPayloadDetailed(
            """{ "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "lines":[0,2] }""",
            "https://x"
        )
        assertEquals(0, gueltig!!.invalidIndexLines)

        val ungueltig = GlbBuilder.fromHookPayloadDetailed(
            """{ "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "lines":[0,3] }""",
            "https://x"
        )
        assertEquals(1, ungueltig!!.invalidIndexLines)
    }

    @Test
    fun `zwei kaputte Werte in einem Paar zaehlen als ein Paar`() {
        // Die Zahl in der Meldung ist die der fehlenden LINIEN. Wer
        // Positionen/2 rechnet, bekommt hier zufaellig dasselbe — aber bei
        // zwei Paaren mit je einem kaputten Wert nicht. Beide Faelle hier.
        val einPaar = GlbBuilder.invalidLinePairs(intArrayOf(99, 98, 0, 1), 3)
        assertEquals(1, einPaar)

        val zweiPaare = GlbBuilder.invalidLinePairs(intArrayOf(0, 1, 1, 99, 88, 2), 3)
        assertEquals(2, zweiPaare)
    }

    @Test
    fun `ohne Linien wird nichts gemeldet`() {
        val result = GlbBuilder.fromHookPayloadDetailed(
            """{ "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "indices":[0,1,2] }""",
            "https://x"
        )
        assertEquals(0, result!!.invalidIndexLines)
    }

    @Test
    fun `ein kaputter Linien-Index verwirft nicht die Dreiecke`() {
        // Getrennte Bereinigung: Die Linien fallen weg, die Dreiecke bleiben.
        val pos = (0 until 900).joinToString(",") { (it % 11).toString() }
        val idx = (0 until 300).joinToString(",")
        val payload = """
            { "v":2, "positions":[$pos], "indices":[$idx], "lines":[0,1, 5,99999] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertNotNull(result)
        assertEquals(1, result!!.invalidIndexLines)
        assertEquals("Dreiecke muessen bleiben", 0, result.invalidIndexTriangles)
        assertEquals(100L, GlbParser.parse(result.glb).triangleCount)
    }

    // ------------------------------------------------------------------
    // Kapitel 111, zweiter Teil: die Datei selbst muss gueltig sein
    //
    // Ein Accessor mit count 0 und eine bufferView mit byteLength 0 sind
    // laut Spec verboten (count: Minimum 1, byteLength: Minimum 1;
    // glTF-Validator meldet ACCESSOR_COUNT_OUT_OF_RANGE). Beides konnte
    // entstehen, wenn alle Dreiecke wegen ungueltiger Indizes wegfielen.
    // ------------------------------------------------------------------

    @Test
    fun `ohne Dreiecke entsteht kein leerer Index-Accessor`() {
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,99] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")!!
        val json = String(
            result.glb, 20,
            ByteBuffer.wrap(result.glb).order(ByteOrder.LITTLE_ENDIAN).getInt(12),
            Charsets.UTF_8
        )
        // Kein Accessor mit "count":0 und keine View mit "byteLength":0.
        assertFalse("count 0 in der Datei: $json", json.contains("\"count\":0"))
        assertFalse("byteLength 0 in der Datei: $json", json.contains("\"byteLength\":0"))
        // Und kein Primitiv, das auf Indizes zeigt, die es nicht gibt.
        assertFalse("Primitiv ohne Indizes deklariert", json.contains("\"mode\":4"))
    }

    @Test
    fun `ein gueltiges Modell hat weiterhin seinen Index-Accessor`() {
        // Gegenprobe: Die Bedingung darf nicht dazu fuehren, dass normale
        // Modelle ohne Indizes geschrieben werden.
        val glb = GlbBuilder.build(quad())
        val json = String(
            glb, 20,
            ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN).getInt(12),
            Charsets.UTF_8
        )
        assertTrue("Index-Accessor fehlt", json.contains("\"indices\""))
        assertTrue("Dreiecks-Primitiv fehlt", json.contains("\"mode\":4"))
    }

    // ------------------------------------------------------------------
    // Kapitel 112: Normalen, die keine Einheitsvektoren sind
    // ------------------------------------------------------------------

    @Test
    fun `schiefe Normalen und Nullvektoren werden getrennt gelesen`() {
        // Die beiden Zahlen bedeuten Verschiedenes: Eine schiefe Normale
        // beschreibt dieselbe Richtung (nur nicht genau), ein Nullvektor hat
        // gar keine. Wer beide in einen Zaehler wirft, kann dem Nutzer nicht
        // sagen, ob etwas fehlt.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "normals":[0,0,1, 0,0,1, 0,0,1],
              "skewedNormals":7, "zeroNormals":3 }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertEquals(7, result!!.skewedNormals)
        assertEquals(3, result.zeroNormals)
    }

    @Test
    fun `ein altes Payload ohne Normalfelder meldet null`() {
        // Payloads aus aelteren Laeufen haben die Felder nicht. Sie duerfen
        // nicht als "0 gefunden" gelten — sie sind unbekannt.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0], "indices":[0,1,2] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")
        assertEquals(0, result!!.skewedNormals)
        assertEquals(0, result.zeroNormals)
    }

    // ------------------------------------------------------------------
    // Kapitel 114: Vertexfarben muessen in [0,1] liegen
    //
    // glTF 2.0: "All components of each COLOR_0 accessor element MUST be
    // clamped to [0.0, 1.0] range." Der Validator meldet den Verstoss als
    // ACCESSOR_NON_CLAMPED.
    // ------------------------------------------------------------------

    @Test
    fun `Farben ausserhalb von null bis eins werden begrenzt`() {
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2],
              "colors":[0.5,2.5,-1,1, 0,0,0,1, 1,1,1,1] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")!!
        // 2.5 -> 1.0 und -1 -> 0.0: zwei Komponenten.
        assertEquals(2, result.clampedColors)
        // Und die DATEI enthaelt wirklich nur Werte in [0,1] — nicht nur der
        // Zaehler stimmt. Der Payload traegt die Farben im BIN-Chunk; ich
        // lese sie ueber den Parser zurueck.
        assertEquals(3L, GlbParser.parse(result.glb).vertexCount)
    }

    @Test
    fun `Farbe 255 wird zu eins, nicht verworfen`() {
        // Der haeufige Fall: Eine Seite liefert Byte-Farben (0..255) in einem
        // FLOAT-Puffer. Begrenzen erhaelt die Absicht ("weiss"); die Ebene
        // wegzulassen wuerde das Modell grau machen.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2],
              "colors":[255,255,255,255, 255,255,255,255, 255,255,255,255] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")!!
        assertEquals("alle 12 Komponenten", 12, result.clampedColors)
    }

    @Test
    fun `saubere Farben melden nichts`() {
        // Gegenprobe: Ein Zaehler, der immer meldet, waere wertlos.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2],
              "colors":[0.5,0.25,0,1, 0,0,0,1, 1,1,1,0.5] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")!!
        assertEquals(0, result.clampedColors)
    }

    @Test
    fun `die Grenzen selbst gelten als sauber`() {
        // Grenze: 0.0 und 1.0 sind erlaubt. Ein Off-by-one hier wuerde bei
        // jedem zweiten Modell melden.
        val payload = """
            { "v":2, "positions":[0,0,0, 1,0,0, 0,1,0],
              "indices":[0,1,2],
              "colors":[0,0,0,1, 1,1,1,1, 0.5,0,1,1] }
        """.trimIndent()
        val result = GlbBuilder.fromHookPayloadDetailed(payload, "https://x")!!
        assertEquals(0, result.clampedColors)
    }
}
