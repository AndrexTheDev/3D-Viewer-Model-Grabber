package com.threed.app.ui.i18n

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Sprache und Texte für die gesamte Oberfläche.
 *
 * Die Texte hängen an einem [CompositionLocal], nicht an Android-Ressourcen.
 * Grund: Ein Sprachwechsel soll sofort wirken. Mit `values-de/` müsste die
 * Activity neu erstellt werden, und der Browser-Tab würde seine WebView —
 * samt geöffneter Seite und Anmeldung — verlieren.
 */
val LocalStrings = staticCompositionLocalOf<Strings> { StringsEn }

/** Aktuelle Sprache (für Umschalter und Tests). */
val LocalLanguage = staticCompositionLocalOf { Language.ENGLISH }

/**
 * Der Umschalter selbst.
 *
 * Wichtig: Er wird **einmal** ganz oben erzeugt und über dieses Local
 * verteilt. Würde ein Bildschirm `rememberLanguageState()` erneut aufrufen,
 * entstünde ein zweiter, unabhängiger Zustand — ein Klick dort bliebe ohne
 * Wirkung, weil die Texte am oberen Zustand hängen. Genau dieser Fehler ist
 * beim ersten Durchlauf passiert.
 */
val LocalLanguageState = staticCompositionLocalOf<LanguageState?> { null }

/** Kurzschreibweise für ein Umschalt-Element in der Oberfläche. */
val languageSwitcher: LanguageState
    @Composable get() = checkNotNull(LocalLanguageState.current) {
        "ProvideStrings(...) fehlt oberhalb dieses Bildschirms"
    }

/** Kurzschreibweise: `strings.helpTitle` statt `LocalStrings.current.helpTitle`. */
val strings: Strings
    @Composable get() = LocalStrings.current

/** Persistente Sprachwahl (SharedPreferences, gleiche Datei wie die Einstellungen). */
object LanguageStore {

    private const val PREFS = "threed_settings"
    private const val KEY_LANGUAGE = "app_language"

    /** Gespeicherte Sprache; ohne gespeicherte Wahl die Systemsprache. */
    fun load(context: Context): Language {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANGUAGE, null)
        if (saved != null) return Language.fromTag(saved)
        val system = java.util.Locale.getDefault().language
        return Language.forSystemLanguage(system)
    }

    fun save(context: Context, language: Language) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.tag)
            .apply()
    }
}

/**
 * Stellt Texte für einen Teilbaum bereit und liefert einen Umschalter.
 *
 * Der Zustand lebt hier (nicht im ViewModel), weil die Sprache reine
 * Darstellungssache ist und über Neustarts hinweg aus SharedPreferences
 * kommt.
 */
@Composable
fun rememberLanguageState(context: Context = LocalContext.current): LanguageState {
    val initial = remember { LanguageStore.load(context) }
    val state = remember { mutableStateOf(initial) }
    return remember(state) {
        LanguageState(
            current = state,
            onChange = { language ->
                state.value = language
                LanguageStore.save(context, language)
            }
        )
    }
}

/** Sprache plus Umschalter. */
class LanguageState(
    private val current: MutableState<Language>,
    private val onChange: (Language) -> Unit
) {
    val language: Language get() = current.value
    val texts: Strings get() = if (current.value == Language.GERMAN) StringsDe else StringsEn
    fun set(language: Language) = onChange(language)
}

/** Bindet Texte und Sprache an den Teilbaum. */
@Composable
fun ProvideStrings(state: LanguageState, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalStrings provides state.texts,
        LocalLanguage provides state.language,
        LocalLanguageState provides state,
        content = content
    )
}
