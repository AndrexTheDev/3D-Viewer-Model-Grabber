package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Der Payload aus der Puffer-Rekonstruktion: mehrere Meshes und
 * weggefallene Dreiecke.
 *
 * Der Befund: `hooks.js` nahm genau **einen** Positionspuffer (den an
 * Attribut 0) und einen Indexpuffer (den laengsten). Bei einer Szene mit
 * zwei Meshes — jedes mit eigenem VBO, wie es jede Engine macht — kam
 * damit nur das letzte an. Kein Fehler, keine Meldung: ein Modell mit
 * einem Bruchteil der Teile.
 */
class HookPayloadMultiMeshTest {

    private fun payload(
        positions: String,
        indices: String,
        meshCount: Int? = null,
        dropped: Int? = null
    ): String {
        val extra = buildString {
            if (meshCount != null) append(",\"meshCount\":$meshCount")
            if (dropped != null) append(",\"droppedTriangles\":$dropped")
        }
        return """{"v":2,"name":"Test","positions":$positions,"indices":$indices$extra}"""
    }

    @Test
    fun `two meshes are merged with shifted indices`() {
        // 4 Vertices (Mesh A) + 3 Vertices (Mesh B); die Indizes von B
        // wurden im Skript bereits um 4 verschoben.
        val json = payload(
            positions = "[0,0,0, 1,0,0, 1,1,0, 0,1,0, 10,10,10, 11,10,10, 10,11,10]",
            indices = "[0,1,2, 0,2,3, 4,5,6]",
            meshCount = 2
        )
        val result = GlbBuilder.fromHookPayloadDetailed(json, "https://example.com")
        assertNotNull(result)
        val stats = GlbParser.parse(result!!.glb)
        assertEquals(7L, stats.vertexCount)
        // Zwei Dreiecke aus A, eines aus B.
        assertEquals(3L, stats.triangleCount)
        assertEquals(2, result.meshCount)
    }

    @Test
    fun `dropped triangles are reported`() {
        val json = payload(
            positions = "[0,0,0, 1,0,0, 1,1,0, 0,1,0]",
            indices = "[0,1,2, 0,2,3]",
            dropped = 5
        )
        val result = GlbBuilder.fromHookPayloadDetailed(json, "https://example.com")
        assertNotNull(result)
        assertEquals(5, result!!.droppedTriangles)
    }

    @Test
    fun `an older payload without the new fields still works`() {
        // Fassung 1 kennt weder meshCount noch droppedTriangles. Sie darf
        // nicht abgelehnt werden: Eine aeltere Seite soll weiter
        // funktionieren.
        val json = """{"v":1,"name":"Alt","positions":[0,0,0, 1,0,0, 0,1,0],"indices":[0,1,2]}"""
        val result = GlbBuilder.fromHookPayloadDetailed(json, "https://example.com")
        assertNotNull(result)
        assertEquals(1, result!!.meshCount)
        assertEquals(0, result.droppedTriangles)
    }

    @Test
    fun `a payload from the future is rejected`() {
        // Umgekehrt muss es abgelehnt werden: Ein Format, das wir nicht
        // kennen, koennte Felder anders bedeuten.
        val json = """{"v":99,"positions":[0,0,0, 1,0,0, 0,1,0],"indices":[0,1,2]}"""
        assertNull(GlbBuilder.fromHookPayloadDetailed(json, "https://example.com"))
    }

    @Test
    fun `the payload version is two`() {
        assertEquals(2, GlbBuilder.PAYLOAD_VERSION)
    }
}
