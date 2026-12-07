package com.threed.app.ui.i18n

/**
 * Unterstützte Sprachen.
 *
 * Englisch ist die Hauptsprache der App; Deutsch ist vollständig
 * gleichwertig. Die Auswahl wird gespeichert und gilt sofort, ohne
 * Neustart — bewusst nicht über Android-Ressourcen (`values-de/`),
 * weil die Texte dann an XML gebunden wären und ein Sprachwechsel zur
 * Laufzeit einen Activity-Neustart bräuchte.
 */
enum class Language(val tag: String, val label: String, val englishLabel: String) {
    ENGLISH("en", "English", "English"),
    GERMAN("de", "Deutsch", "German");

    companion object {
        /**
         * Sprache aus einem gespeicherten Kürzel. Unbekannte oder leere
         * Werte fallen auf Englisch zurück (Hauptsprache), nicht auf die
         * Systemsprache — sonst wäre das Verhalten bei kaputter Einstellung
         * unvorhersehbar.
         */
        fun fromTag(tag: String?): Language =
            entries.firstOrNull { it.tag.equals(tag?.trim(), ignoreCase = true) } ?: ENGLISH

        /**
         * Vorschlag anhand der Systemsprache. Wird nur beim allerersten
         * Start verwendet; danach entscheidet die gespeicherte Wahl.
         */
        fun forSystemLanguage(languageCode: String?): Language =
            if (languageCode?.equals("de", ignoreCase = true) == true) GERMAN else ENGLISH
    }
}
