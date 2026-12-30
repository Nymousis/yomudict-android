package com.yomidict.app.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

internal enum class UiLanguage(val label: String) {
    ENGLISH("English"), CHINESE("简体中文"), RUSSIAN("Русский")
}

internal enum class ColorMode { SYSTEM, LIGHT, DARK }

internal enum class DictionaryFont(val css: String) {
    DEFAULT(""), SANS_SERIF("sans-serif"), SERIF("serif"), MONOSPACE("monospace")
}

internal data class AppPreferences(
    val language: UiLanguage = UiLanguage.ENGLISH,
    val colorMode: ColorMode = ColorMode.SYSTEM,
    val latinFont: DictionaryFont = DictionaryFont.DEFAULT,
    val japaneseFont: DictionaryFont = DictionaryFont.DEFAULT,
    val textSize: Int = 100
)

internal val LocalAppPreferences = compositionLocalOf { AppPreferences() }

private fun storage(context: Context) = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

@Composable
internal fun observeAppPreferences(context: Context): AppPreferences {
    val prefs = remember(context) { storage(context) }
    fun read() = AppPreferences(
        language = UiLanguage.entries.find { it.name == prefs.getString("language", null) } ?: UiLanguage.ENGLISH,
        colorMode = ColorMode.entries.find { it.name == prefs.getString("colorMode", null) } ?: ColorMode.SYSTEM,
        latinFont = DictionaryFont.entries.find { it.name == prefs.getString("latinFont", null) } ?: DictionaryFont.DEFAULT,
        japaneseFont = DictionaryFont.entries.find { it.name == prefs.getString("japaneseFont", null) } ?: DictionaryFont.DEFAULT,
        textSize = prefs.getInt("textSize", 100).coerceIn(80, 150)
    )
    var value by remember(prefs) { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> value = read() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        value = read()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value
}

internal fun saveAppPreferences(context: Context, settings: AppPreferences) {
    storage(context).edit().putString("language", settings.language.name)
        .putString("colorMode", settings.colorMode.name)
        .putString("latinFont", settings.latinFont.name)
        .putString("japaneseFont", settings.japaneseFont.name)
        .putInt("textSize", settings.textSize).apply()
}

@Composable
internal fun useDarkTheme(mode: ColorMode): Boolean = when (mode) {
    ColorMode.SYSTEM -> isSystemInDarkTheme()
    ColorMode.LIGHT -> false
    ColorMode.DARK -> true
}
