package com.yomidict.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

private enum class SettingsPage { HOME, ANKI, APPEARANCE, ABOUT }

@Composable
internal fun AppSettingsScreen() {
    val context = LocalContext.current
    val preferences = LocalAppPreferences.current
    var page by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    var languagePicker by rememberSaveable { mutableStateOf(false) }
    BackHandler(page != SettingsPage.HOME) { page = SettingsPage.HOME }

    Column(Modifier.fillMaxSize()) {
        if (page != SettingsPage.HOME) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { page = SettingsPage.HOME }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = ui("Back"))
                }
                if (page != SettingsPage.ANKI) {
                    Text(ui(if (page == SettingsPage.ABOUT) "About" else "Appearance"),
                        style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        when (page) {
            SettingsPage.HOME -> Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(ui("Settings"), Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
                SettingsRow(ui("Anki Cards"), ui("Decks, templates and update rules"), Icons.Default.Style) {
                    page = SettingsPage.ANKI
                }
                HorizontalDivider()
                SettingsRow(ui("Language"), preferences.language.label, Icons.Default.Language) {
                    languagePicker = true
                }
                SettingsRow(ui("Appearance"), ui("Theme, dictionary fonts and text size"), Icons.Default.TextFields) {
                    page = SettingsPage.APPEARANCE
                }
                HorizontalDivider()
                SettingsRow(ui("About"), ui("Version, source code and KOReader plugin"), Icons.Default.Info) {
                    page = SettingsPage.ABOUT
                }
            }
            SettingsPage.ANKI -> AnkiSettingsScreen()
            SettingsPage.APPEARANCE -> AppearanceSettings(preferences) { saveAppPreferences(context, it) }
            SettingsPage.ABOUT -> AboutSettings()
        }
    }

    if (languagePicker) {
        SettingsChoices(ui("Language"), UiLanguage.entries, preferences.language, { it.label },
            onClose = { languagePicker = false }) {
            saveAppPreferences(context, preferences.copy(language = it))
            languagePicker = false
        }
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String, icon: ImageVector? = null, click: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = icon?.let { vector -> { Icon(vector, contentDescription = null) } },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = click)
    )
}

private enum class AppearanceOption { THEME, LATIN, JAPANESE, TEXT_SIZE }

@Composable
private fun AppearanceSettings(preferences: AppPreferences, update: (AppPreferences) -> Unit) {
    var picker by rememberSaveable { mutableStateOf<AppearanceOption?>(null) }
    fun themeLabel(mode: ColorMode) = when (mode) {
        ColorMode.SYSTEM -> "Follow system"
        ColorMode.LIGHT -> "Light"
        ColorMode.DARK -> "Dark"
    }
    fun fontLabel(font: DictionaryFont) = when (font) {
        DictionaryFont.DEFAULT -> "Default"
        DictionaryFont.SANS_SERIF -> "Sans serif"
        DictionaryFont.SERIF -> "Serif"
        DictionaryFont.MONOSPACE -> "Monospace"
    }
    val themes = ColorMode.entries.associateWith { ui(themeLabel(it)) }
    val fonts = DictionaryFont.entries.associateWith { ui(fontLabel(it)) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SettingsRow(ui("Theme"), themes.getValue(preferences.colorMode)) { picker = AppearanceOption.THEME }
        SettingsRow(ui("Latin font"), fonts.getValue(preferences.latinFont)) { picker = AppearanceOption.LATIN }
        SettingsRow(ui("Japanese font"), fonts.getValue(preferences.japaneseFont)) { picker = AppearanceOption.JAPANESE }
        SettingsRow(ui("Dictionary text size"), "${preferences.textSize}%") { picker = AppearanceOption.TEXT_SIZE }
        HorizontalDivider()
        Text(ui("Font preview"), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        Text("Dictionary · ABC abc", Modifier.padding(horizontal = 16.dp),
            fontFamily = previewFont(preferences.latinFont))
        Text("日本語の辞書 · かなカナ", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            fontFamily = previewFont(preferences.japaneseFont))
    }
    val close = { picker = null }
    when (picker) {
        AppearanceOption.THEME -> SettingsChoices(ui("Theme"), ColorMode.entries, preferences.colorMode,
            themes::getValue, onClose = close) { update(preferences.copy(colorMode = it)); close() }
        AppearanceOption.LATIN -> SettingsChoices(ui("Latin font"), DictionaryFont.entries, preferences.latinFont,
            fonts::getValue, onClose = close) { update(preferences.copy(latinFont = it)); close() }
        AppearanceOption.JAPANESE -> SettingsChoices(ui("Japanese font"), DictionaryFont.entries, preferences.japaneseFont,
            fonts::getValue, onClose = close) { update(preferences.copy(japaneseFont = it)); close() }
        AppearanceOption.TEXT_SIZE -> SettingsChoices(ui("Dictionary text size"),
            listOf(80, 90, 100, 110, 125, 150), preferences.textSize, { "$it%" },
            onClose = close) { update(preferences.copy(textSize = it)); close() }
        null -> Unit
    }
}

private fun previewFont(font: DictionaryFont): FontFamily = when (font) {
    DictionaryFont.DEFAULT -> FontFamily.Default
    DictionaryFont.SANS_SERIF -> FontFamily.SansSerif
    DictionaryFont.SERIF -> FontFamily.Serif
    DictionaryFont.MONOSPACE -> FontFamily.Monospace
}

@Composable
private fun AboutSettings() {
    val context = LocalContext.current
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, url, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ListItem(headlineContent = { Text("yomudict") },
            supportingContent = { Text("${ui("Version")} ${info.versionName.orEmpty()}") })
        SettingsRow(ui("GitHub repository"), "Nymousis/yomudict-android") {
            open("https://github.com/Nymousis/yomudict-android")
        }
        SettingsRow(ui("KOReader plugin"), ui("Install Ydict in KOReader")) {
            open("https://github.com/Nymousis/yomudict-android/tree/HEAD/integrations/koreader")
        }
        SettingsRow(ui("Yomitan upstream"), "GPL-3.0-or-later") {
            open("https://github.com/yomidevs/yomitan")
        }
    }
}

@Composable
private fun <T> SettingsChoices(
    title: String, values: List<T>, current: T, label: (T) -> String, onClose: () -> Unit, onSelect: (T) -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column {
                values.forEach { value ->
                    ListItem(
                        headlineContent = { Text(label(value)) },
                        leadingContent = { RadioButton(selected = current == value, onClick = null) },
                        modifier = Modifier.clickable { onSelect(value) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(ui("Cancel")) } }
    )
}
