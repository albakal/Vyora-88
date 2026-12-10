package com.example.ui.theme

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale

val VyoraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

val LocalVyoraResources = compositionLocalOf<Resources> {
    error("LocalVyoraResources not provided")
}

object VyoraTheme {
    val tokens: VyoraThemeTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalVyoraThemeTokens.current
}

@Composable
fun vString(@StringRes id: Int): String {
    return LocalVyoraResources.current.getString(id)
}

@Composable
fun vString(@StringRes id: Int, vararg args: Any): String {
    return LocalVyoraResources.current.getString(id, *args)
}

@Composable
fun VyoraTheme(
    themeId: String = AppThemeCatalog.DEFAULT_THEME_ID,
    themeMode: String = "dark",
    language: String = "ar",
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    val preset = remember(themeId) { AppThemeCatalog.findById(themeId) }
    val colorScheme = if (isDark) preset.darkColorScheme else preset.lightColorScheme
    val themeTokens = if (isDark) preset.darkTokens else preset.lightTokens

    val baseContext = LocalContext.current
    val localizedResources = remember(language, baseContext) {
        runCatching {
            val locale = Locale.forLanguageTag(language)
            val config = Configuration(baseContext.resources.configuration).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
            baseContext.createConfigurationContext(config).resources
        }.getOrElse { baseContext.resources }
    }
    val layoutDirection = if (language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalVyoraResources provides localizedResources,
        LocalVyoraThemeTokens provides themeTokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VyoraTypography,
            shapes = VyoraShapes,
            content = content
        )
    }
}
