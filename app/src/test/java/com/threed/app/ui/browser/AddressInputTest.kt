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

    /**
     * Eine Kopie von `ExtractionSettings.DEFAULT_SEARCH`.
     *
     * Bewusst kopiert: Die Einstellungen brauchen Android, dieser Test nicht.
     * Aendert sich der Standard dort, faellt es in
     * `SettingsNormalizeTest` auf — der prueft, dass er `{q}` enthaelt.
     */
    private val DEFAULT_SEARCH_FOR_TEST = "https://duckduckgo.com/?q={q}"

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

    @Test
    fun `template with placeholder is filled, not appended to`() {
        // Kapitel 125: Der Test oben benutzte eine Vorlage OHNE {q} — und
        // genau das liefern die Einstellungen nicht. DEFAULT_SEARCH ist
        // "https://duckduckgo.com/?q={q}". Daraus wurde "?q={q}sketchfab",
        // die Suche ging mit dem Text {q} davor an die Suchmaschine.
        val url = AddressInput.resolve("sketchfab", "https://duckduckgo.com/?q={q}")!!
        assertEquals("https://duckduckgo.com/?q=sketchfab", url)
        assertFalse("Platzhalter steht noch in der URL: $url", url.contains("{q}"))
    }

    @Test
    fun `the template the settings really deliver works`() {
        // Nicht die Test-Vorlage, sondern der echte Standardwert. Ohne diesen
        // Test haette der Fehler weitergelebt, weil beide Seiten ihre eigene
        // Annahme geprueft haetten.
        val real = DEFAULT_SEARCH_FOR_TEST
        val url = AddressInput.resolve("modell laden", real)!!
        assertEquals("https://duckduckgo.com/?q=modell+laden", url)
        assertFalse("Platzhalter steht noch in der URL: $url", url.contains("{q}"))
    }

    @Test
    fun `placeholder is replaced everywhere, not only the first time`() {
        // Eine Vorlage darf {q} mehrfach enthalten. Ein replaceFirst liesse
        // den zweiten Platzhalter stehen.
        val url = AddressInput.search("cube", "https://x.example/{q}?q={q}")
        assertEquals("https://x.example/cube?q=cube", url)
    }

    @Test
    fun `template without placeholder still appends`() {
        // Alte Form bleibt gueltig: Ohne {q} weiss die Vorlage nicht, wohin
        // der Begriff gehoert.
        assertEquals("https://x.example/?q=cube", AddressInput.search("cube", "https://x.example/?q="))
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
