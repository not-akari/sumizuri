package com.sumizuri.app.data.widget

import androidx.compose.ui.graphics.toArgb
import com.sumizuri.app.ui.theme.ThemeMode
import com.sumizuri.app.ui.theme.colorScheme
import com.sumizuri.app.ui.theme.onBlack
import com.sumizuri.app.ui.theme.spec.AppThemeSpec
import com.sumizuri.app.ui.theme.spec.ThemePresets
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val LookJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

// The colors a widget is drawn in as ARGB numbers: the page, a card on it, the text, quieter text, the accent with the text on it, and a day with no reading.
@Serializable
data class WidgetColors(
    val page: Int,
    val card: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val onAccent: Int,
    val faint: Int,
)

// The look the widgets are drawn in: the theme in use with the accent it has now, and how the person set light and dark. Until the app has opened once it is the first theme.
@Serializable
data class WidgetLook(
    val spec: AppThemeSpec = ThemePresets.first(),
    val mode: ThemeMode = ThemeMode.System,
    val oled: Boolean = false,
    val oledGlow: Boolean = false,
) {
    // Whether the widget is dark while the system is light or dark, since a person can hold the app to one of them.
    fun isDark(systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    fun specFor(dark: Boolean): AppThemeSpec = if (dark && oled) spec.onBlack(oledGlow) else spec

    // The same page and card colors the screens of the app use.
    fun colors(dark: Boolean): WidgetColors {
        val scheme = specFor(dark).colorScheme(dark)
        return WidgetColors(
            page = (if (dark) scheme.background else scheme.surfaceContainerLow).toArgb(),
            card = scheme.surfaceContainerHigh.toArgb(),
            text = scheme.onBackground.toArgb(),
            muted = scheme.onSurfaceVariant.toArgb(),
            accent = scheme.primary.toArgb(),
            onAccent = scheme.onPrimary.toArgb(),
            faint = scheme.onSurface.copy(alpha = 0.07f).toArgb(),
        )
    }

    fun encode(): String = LookJson.encodeToString(serializer(), this)

    companion object {
        fun decode(text: String?): WidgetLook =
            text?.let { runCatching { LookJson.decodeFromString(serializer(), it) }.getOrNull() } ?: WidgetLook()
    }
}
