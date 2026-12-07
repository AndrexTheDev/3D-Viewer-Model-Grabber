package com.threed.app.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Relative glTF-Verweise gegen die eigene URL aufloesen.
 *
 * Der teuerste Fehler waere hier, stillschweigend eine falsche URL zu
 * liefern: Dann laedt die App eine 404-Seite als Buffer herunter und baut
 * daraus ein GLB, das aussieht wie ein Modell. Deshalb prüfen die Tests
 * jede Form von relativem Pfad einzeln.
 */
class GltfSiblingsTest {

    private val base = "https://cdn.example.com/assets/models/chair.gltf"

    @Test
    fun `simple sibling stays in the same directory`() {
        assertEquals(
            "https://cdn.example.com/assets/models/chair.bin",
            GltfSiblings.resolve(base, "chair.bin")
        )
    }

    @Test
    fun `nested path is appended`() {
        assertEquals(
            "https://cdn.example.com/assets/models/textures/base.png",
            GltfSiblings.resolve(base, "textures/base.png")
        )
    }

    @Test
    fun `parent directory is resolved`() {
        assertEquals(
            "https://cdn.example.com/assets/shared/x.bin",
            GltfSiblings.resolve(base, "../shared/x.bin")
        )
    }

    @Test
    fun `several parent steps are resolved`() {
        assertEquals(
            "https://cdn.example.com/x.bin",
            GltfSiblings.resolve(base, "../../x.bin")
        )
    }

    @Test
    fun `escaping above the host is refused`() {
        // Ein Pfad kann nicht ueber den Wurzelpunkt hinaus. Wer hier eine URL
        // baut, landet bei einem fremden Pfad — besser ehrlich null.
        assertNull(GltfSiblings.resolve(base, "../../../x.bin"))
    }

    @Test
    fun `absolute path stays on the same host`() {
        assertEquals(
            "https://cdn.example.com/shared/x.bin",
            GltfSiblings.resolve(base, "/shared/x.bin")
        )
    }

    @Test
    fun `absolute url is kept as is`() {
        assertEquals(
            "https://other.example/y.bin",
            GltfSiblings.resolve(base, "https://other.example/y.bin")
        )
    }

    @Test
    fun `protocol relative url takes the base scheme`() {
        assertEquals(
            "https://other.example/y.bin",
            GltfSiblings.resolve(base, "//other.example/y.bin")
        )
    }

    @Test
    fun `query of the base is not carried over`() {
        // ?v=2 gehoert zur glTF, nicht zu den Dateien daneben.
        assertEquals(
            "https://cdn.example.com/assets/models/chair.bin",
            GltfSiblings.resolve("$base?v=2", "chair.bin")
        )
    }

    @Test
    fun `port in the base is kept`() {
        assertEquals(
            "http://localhost:8080/models/a.bin",
            GltfSiblings.resolve("http://localhost:8080/models/x.gltf", "a.bin")
        )
    }

    @Test
    fun `base without path works`() {
        assertEquals(
            "https://cdn.example.com/x.bin",
            GltfSiblings.resolve("https://cdn.example.com", "x.bin")
        )
    }

    @Test
    fun `dot segments are normalized`() {
        assertEquals(
            "https://cdn.example.com/assets/models/x.bin",
            GltfSiblings.resolve(base, "./x.bin")
        )
        assertEquals(
            "https://cdn.example.com/assets/models/x.bin",
            GltfSiblings.resolve(base, "a/../x.bin")
        )
    }

    @Test
    fun `garbage base is refused instead of guessed`() {
        assertNull(GltfSiblings.resolve("keine-url", "x.bin"))
        assertNull(GltfSiblings.resolve("scene-export://three#page#1", "x.bin"))
    }

    @Test
    fun `empty uri is refused`() {
        assertNull(GltfSiblings.resolve(base, ""))
        assertNull(GltfSiblings.resolve(base, "   "))
    }

    @Test
    fun `urls for pairs relative with absolute`() {
        val pairs = GltfSiblings.urlsFor(base, listOf("a.bin", "t/b.png"))
        assertEquals(
            listOf(
                "a.bin" to "https://cdn.example.com/assets/models/a.bin",
                "t/b.png" to "https://cdn.example.com/assets/models/t/b.png"
            ),
            pairs
        )
    }

    @Test
    fun `unresolvable entries are dropped, not faked`() {
        val pairs = GltfSiblings.urlsFor(base, listOf("../../../x.bin", "ok.bin"))
        assertEquals(listOf("ok.bin" to "https://cdn.example.com/assets/models/ok.bin"), pairs)
    }
}
