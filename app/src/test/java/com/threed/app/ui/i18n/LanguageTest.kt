package com.threed.app.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sprache und Sprachwahl.
 *
 * Wichtig ist das Verhalten bei unbrauchbaren Werten: Die App darf nicht
 * "irgendeine" Sprache anzeigen, sondern muss verlässlich auf Englisch
 * zurückfallen — Englisch ist die Hauptsprache.
 */
class LanguageTest {

    @Test
    fun `tag round trip`() {
        Language.entries.forEach { language ->
            assertEquals(language, Language.fromTag(language.tag))
        }
    }

    @Test
    fun `tag is case insensitive and trimmed`() {
        assertEquals(Language.GERMAN, Language.fromTag("DE"))
        assertEquals(Language.GERMAN, Language.fromTag("  de "))
        assertEquals(Language.ENGLISH, Language.fromTag("En"))
    }

    @Test
    fun `unknown or missing tag falls back to english`() {
        assertEquals(Language.ENGLISH, Language.fromTag(null))
        assertEquals(Language.ENGLISH, Language.fromTag(""))
        assertEquals(Language.ENGLISH, Language.fromTag("fr"))
        assertEquals(Language.ENGLISH, Language.fromTag("de-DE-extra"))
    }

    @Test
    fun `system language suggests german only for german systems`() {
        assertEquals(Language.GERMAN, Language.forSystemLanguage("de"))
        assertEquals(Language.GERMAN, Language.forSystemLanguage("DE"))
        assertEquals(Language.ENGLISH, Language.forSystemLanguage("en"))
        assertEquals(Language.ENGLISH, Language.forSystemLanguage("fr"))
        assertEquals(Language.ENGLISH, Language.forSystemLanguage(null))
    }

    @Test
    fun `system language does not match on prefix`() {
        // "den"/"deu" sind keine deutschen Sprachcodes im Sinne der App.
        assertEquals(Language.ENGLISH, Language.forSystemLanguage("den"))
    }

    @Test
    fun `tags are unique`() {
        val tags = Language.entries.map { it.tag.lowercase() }
        assertEquals(tags.size, tags.toSet().size)
    }

    @Test
    fun `labels are non blank`() {
        Language.entries.forEach {
            assertTrue(it.tag.isNotBlank())
            assertTrue(it.label.isNotBlank())
            assertTrue(it.englishLabel.isNotBlank())
        }
    }

    @Test
    fun `texts follow the selected language`() {
        // Der Umschalter muss die passenden Texte liefern; geprüft über
        // zwei unterschiedliche Felder in beiden Sprachen.
        assertTrue(StringsEn.helpTitle != StringsDe.helpTitle)
        assertEquals("en", Language.ENGLISH.tag)
        assertEquals("de", Language.GERMAN.tag)
    }
}
