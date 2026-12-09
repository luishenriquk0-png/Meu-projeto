package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

enum class AstraThemeMode(val id: String, val label: String) {
  GRAPHITE("graphite", "Cinza Grafite"),
  LIGHT("light", "Claro"),
  DARK("dark", "Escuro");

  companion object {
    fun fromId(id: String?): AstraThemeMode =
      entries.firstOrNull { it.id == id } ?: GRAPHITE
  }
}

val LocalAstraPalette = staticCompositionLocalOf { GraphitePalette }

private val AstraShapes =
  Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(5.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp),
  )

object AstraTheme {
  val palette: AstraPalette
    @Composable @ReadOnlyComposable get() = LocalAstraPalette.current

  val ControlRadius = 4.dp
  val PopupRadius = 6.dp
  val TabTopRadius = 5.dp
}

@Composable
fun AstraEditorTheme(
  themeMode: AstraThemeMode = AstraThemeMode.GRAPHITE,
  content: @Composable () -> Unit,
) {
  val palette =
    when (themeMode) {
      AstraThemeMode.GRAPHITE -> GraphitePalette
      AstraThemeMode.LIGHT -> LightPalette
      AstraThemeMode.DARK -> DarkPalette
    }

  val colorScheme =
    if (palette.isDark) {
      darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.textPrimary,
        secondary = palette.surfaceElevated,
        onSecondary = palette.textPrimary,
        background = palette.editorBg,
        onBackground = palette.textPrimary,
        surface = palette.panelBg,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border,
        error = palette.errorText,
      )
    } else {
      lightColorScheme(
        primary = palette.accent,
        onPrimary = palette.surfaceElevated,
        secondary = palette.chromeBg,
        onSecondary = palette.textPrimary,
        background = palette.editorBg,
        onBackground = palette.textPrimary,
        surface = palette.panelBg,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.chromeBg,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border,
        error = palette.errorText,
      )
    }

  CompositionLocalProvider(LocalAstraPalette provides palette) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AstraTypography,
      shapes = AstraShapes,
      content = content,
    )
  }
}
