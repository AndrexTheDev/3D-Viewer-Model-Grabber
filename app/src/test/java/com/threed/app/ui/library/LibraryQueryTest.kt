package com.threed.app.ui.library

import com.threed.app.data.db.ExtractedModelEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suche und Sortierung der Bibliothek.
 *
 * Die Suche war vorher verkehrt herum implementiert: geprüft wurde
 * `"komprimiert".contains(suchbegriff)` — also ob der Suchbegriff das Wort
 * enthält. Damit fand „komprimiert" nichts, und jeder Bruchteil wie „iert"
 * fand alle komprimierten Modelle.
 */
class LibraryQueryTest {

    private fun model(
        id: Long = 1,
        name: String = "Modell",
        url: String = "https://a.com/m.glb",
        page: String = "https://a.com",
        format: String = "glb",
        source: String = "network",
        compression: String = "none",
        size: Long = 1000,
        at: Long = 1000,
        favorite: Boolean = false
    ) = ExtractedModelEntity(
        id = id,
        name = name,
        sourceUrl = url,
        sourcePage = page,
        format = format,
        extractionSource = source,
        sizeBytes = size,
        filePath = "/data/x/$id.glb",
        compression = compression,
        extractedAt = at,
        isFavorite = favorite
    )

    // --- Freitext -------------------------------------------------------

    @Test
    fun `empty query matches everything`() {
        assertTrue(LibraryQuery.matches(model(), ""))
        assertTrue(LibraryQuery.matches(model(), "   "))
    }

    @Test
    fun `name is searched case insensitively`() {
        assertTrue(LibraryQuery.matches(model(name = "Roter Sportwagen"), "sportwagen"))
        assertTrue(LibraryQuery.matches(model(name = "Roter Sportwagen"), "ROTER"))
        assertFalse(LibraryQuery.matches(model(name = "Roter Sportwagen"), "fahrrad"))
    }

    @Test
    fun `url page and format are searched`() {
        assertTrue(LibraryQuery.matches(model(url = "https://cdn.a.com/boot.glb"), "cdn.a.com"))
        assertTrue(LibraryQuery.matches(model(page = "https://sketchfab.com/x"), "sketchfab"))
        assertTrue(LibraryQuery.matches(model(format = "obj"), "obj"))
    }

    @Test
    fun `extraction source is searched`() {
        assertTrue(LibraryQuery.matches(model(source = "webgl-buffer"), "webgl"))
        assertTrue(LibraryQuery.matches(model(source = "scene-export"), "scene-export"))
    }

    // --- Kompression: der eigentliche Fehler ----------------------------

    @Test
    fun `searching komprimiert finds compressed models`() {
        val compressed = model(compression = "draco")
        val plain = model(compression = "none")
        assertTrue("komprimiertes Modell muss gefunden werden",
            LibraryQuery.matches(compressed, "komprimiert"))
        assertFalse("unkomprimiertes Modell darf nicht treffen",
            LibraryQuery.matches(plain, "komprimiert"))
    }

    @Test
    fun `searching compressed finds compressed models in english`() {
        assertTrue(LibraryQuery.matches(model(compression = "meshopt"), "compressed"))
    }

    @Test
    fun `uncompressed is not caught by the compressed term`() {
        // "unkomprimiert" enthält "komprimiert" — die Reihenfolge der
        // Prüfung muss das berücksichtigen.
        val plain = model(compression = "none")
        assertTrue(LibraryQuery.matches(plain, "unkomprimiert"))
        assertFalse(LibraryQuery.matches(model(compression = "draco"), "unkomprimiert"))
    }

    @Test
    fun `unpacked models count as compressed history`() {
        // Ein entpacktes Modell ist unkomprimiert, stammt aber aus einem
        // komprimierten — es soll unter „entpackt" zu finden sein.
        val decoded = model(compression = "none", source = "decoded")
        assertTrue(LibraryQuery.matches(decoded, "entpackt"))
        assertTrue(LibraryQuery.matches(decoded, "decoded"))
    }

    @Test
    fun `partial fragment does not match everything`() {
        // Der alte Fehler: "iert" traf alle komprimierten Modelle.
        val compressed = model(compression = "draco")
        assertFalse(LibraryQuery.matches(compressed, "iert"))
    }

    @Test
    fun `compression names are searchable`() {
        assertTrue(LibraryQuery.matches(model(compression = "draco"), "draco"))
        assertTrue(LibraryQuery.matches(model(compression = "ktx2"), "ktx2"))
    }

    // --- Filter ---------------------------------------------------------

    @Test
    fun `favorites filter combines with search`() {
        val models = listOf(
            model(id = 1, name = "Boot", favorite = true),
            model(id = 2, name = "Boot 2", favorite = false),
            model(id = 3, name = "Auto", favorite = true)
        )
        val result = LibraryQuery.filter(models, "boot", favoritesOnly = true)
        assertEquals(1, result.size)
        assertEquals(1L, result.first().id)
    }

    @Test
    fun `filters alone keep all favorites`() {
        val models = listOf(model(id = 1, favorite = true), model(id = 2, favorite = false))
        assertEquals(1, LibraryQuery.filter(models, "", favoritesOnly = true).size)
        assertEquals(2, LibraryQuery.filter(models, "", favoritesOnly = false).size)
    }

    @Test
    fun `search hits inside url survive the favorites filter`() {
        val models = listOf(
            model(id = 1, url = "https://cdn.x/boot.glb", favorite = true),
            model(id = 2, url = "https://cdn.y/boot.glb", favorite = false)
        )
        val result = LibraryQuery.filter(models, "cdn.x", favoritesOnly = true)
        assertEquals(listOf(1L), result.map { it.id })
    }

    // --- Sortierung -----------------------------------------------------

    @Test
    fun `sorting by newest and oldest`() {
        val models = listOf(
            model(id = 1, at = 100),
            model(id = 2, at = 300),
            model(id = 3, at = 200)
        )
        assertEquals(listOf(2L, 3L, 1L), LibraryQuery.sort(models, SortMode.NEWEST).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), LibraryQuery.sort(models, SortMode.OLDEST).map { it.id })
    }

    @Test
    fun `sorting by size`() {
        val models = listOf(
            model(id = 1, size = 10),
            model(id = 2, size = 500),
            model(id = 3, size = 100)
        )
        assertEquals(listOf(2L, 3L, 1L), LibraryQuery.sort(models, SortMode.LARGEST).map { it.id })
    }

    @Test
    fun `sorting by name ignores case`() {
        val models = listOf(
            model(id = 1, name = "zebra"),
            model(id = 2, name = "Apple"),
            model(id = 3, name = "banane")
        )
        assertEquals(listOf(2L, 3L, 1L), LibraryQuery.sort(models, SortMode.NAME).map { it.id })
    }

    @Test
    fun `sorting keeps every entry`() {
        val models = (1L..20L).map { model(id = it) }
        assertEquals(20, LibraryQuery.sort(models, SortMode.NAME).size)
    }

    // --- Kombination ----------------------------------------------------

    @Test
    fun `apply filters and sorts together`() {
        val models = listOf(
            model(id = 1, name = "Boot", at = 100),
            model(id = 2, name = "Auto", at = 300),
            model(id = 3, name = "Boots", at = 200)
        )
        val result = LibraryQuery.apply(models, "boot", favoritesOnly = false, mode = SortMode.NEWEST)
        assertEquals(listOf(3L, 1L), result.map { it.id })
    }

    @Test
    fun `total size sums all entries`() {
        val models = listOf(model(size = 100), model(size = 250))
        assertEquals(350L, LibraryQuery.totalSize(models))
    }

    @Test
    fun `total size of empty list is zero`() {
        assertEquals(0L, LibraryQuery.totalSize(emptyList()))
    }
}
