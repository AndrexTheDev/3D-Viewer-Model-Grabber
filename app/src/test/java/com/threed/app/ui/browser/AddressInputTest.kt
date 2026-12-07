package com.threed.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Adressleiste: Adresse oder Suche?
 *
 * Die Entscheidung passiert bei jeder Eingabe. Ein Fehler hier fällt
 * sofort auf — entweder landet eine Domain bei der Suchmaschine oder ein
 * Suchbegriff wird als Domain geladen und scheitert stillschweigend.
 */
class AddressInputTest {

    // --- Vollständige URLs --------------------------------------------

    @Test
    fun `complete urls are passed through`() {
        assertEquals("https://a.com/x", AddressInput.resolve("https://a.com/x"))
        assertEquals("http://a.com/x", AddressInput.resolve("http://a.com/x"))
    }

    @Test
    fun `surrounding whitespace is trimmed`() {
        assertEquals("https://a.com/x", AddressInput.resolve("  https://a.com/x  "))
    }

    @Test
    fun `empty input stays empty`() {
        assertNull(AddressInput.resolve(""))
        assertNull(AddressInput.resolve("   "))
    }

    // --- Domains ohne Schema -------------------------------------------

    @Test
    fun `plain domain gets https`() {
        assertEquals("https://sketchfab.com", AddressInput.resolve("sketchfab.com"))
        assertEquals("https://sketchfab.com/models", AddressInput.resolve("sketchfab.com/models"))
        assertEquals("https://threejs.org/examples/x.html?y=1",
            AddressInput.resolve("threejs.org/examples/x.html?y=1"))
    }

    @Test
    fun `domain with subdomain and hyphen works`() {
        assertEquals("https://cdn.my-site.co.uk/a",
            AddressInput.resolve("cdn.my-site.co.uk/a"))
    }

    @Test
    fun `country domains are recognised`() {
        assertEquals("https://example.de", AddressInput.resolve("example.de"))
        assertEquals("https://example.io", AddressInput.resolve("example.io"))
    }

    // --- Lokale Adressen ------------------------------------------------

    @Test
    fun `localhost with port is an address`() {
        assertEquals("https://localhost:3000", AddressInput.resolve("localhost:3000"))
        assertTrue(AddressInput.isHostWithPort("localhost:3000"))
    }

    @Test
    fun `ip with port is an address`() {
        assertEquals("https://192.168.0.10:8080/viewer",
            AddressInput.resolve("192.168.0.10:8080/viewer"))
        assertTrue(AddressInput.isHostWithPort("192.168.0.10:8080"))
    }

    @Test
    fun `port numbers out of range are not hosts`() {
        assertFalse(AddressInput.isHostWithPort("localhost:99999"))
        assertFalse(AddressInput.isHostWithPort("localhost:abc"))
        assertFalse(AddressInput.isHostWithPort("localhost"))
    }

    // --- Suchbegriffe --------------------------------------------------

    @Test
    fun `sentence becomes a search`() {
        val url = AddressInput.resolve("3d modell katze laden")!!
        assertTrue(url.startsWith(AddressInput.SEARCH_TEMPLATE))
        assertTrue(url.contains("katze"))
    }

    @Test
    fun `single word without dot becomes a search`() {
        val url = AddressInput.resolve("sketchfab")!!
        assertTrue(url.startsWith(AddressInput.SEARCH_TEMPLATE))
        assertEquals("https://duckduckgo.com/?q=sketchfab", url)
    }

    @Test
    fun `search encodes special characters`() {
        val url = AddressInput.resolve("modell & katze")!!
        // Leerzeichen werden zu + oder %20, das & muss kodiert sein
        assertFalse("Ein & darf die Query nicht aufbrechen: $url", url.contains("&katze"))
        assertTrue(url.contains("%26") || url.contains("%26".lowercase()))
    }

    @Test
    fun `custom search template is used`() {
        val url = AddressInput.resolve("katze", "https://search.example/?q=")!!
        assertTrue(url.startsWith("https://search.example/?q="))
    }

    // --- Andere Schemata ------------------------------------------------

    @Test
    fun `about and data urls are kept`() {
        assertEquals("about:blank", AddressInput.resolve("about:blank"))
        assertTrue(AddressInput.resolve("data:text/html,<h1>x</h1>")!!
            .startsWith("data:text/html"))
    }

    @Test
    fun `domain with port is not mistaken for a scheme`() {
        // "sketchfab.com:443" — der Teil nach dem Doppelpunkt ist ein Port
        assertEquals("https://sketchfab.com:443", AddressInput.resolve("sketchfab.com:443"))
    }
}
