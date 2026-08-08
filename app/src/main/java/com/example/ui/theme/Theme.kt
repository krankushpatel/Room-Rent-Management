package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = NaturalSurfaceVariant,
    secondary = NaturalSecondary,
    tertiary = NaturalTertiary,
    background = NaturalHeaderBg,
    surface = NaturalHeaderSurface,
    onPrimary = NaturalTextPrimary,
    onBackground = NaturalBg,
    onSurface = NaturalBg
  )

private val LightColorScheme =
  lightColorScheme(
    primary = NaturalPrimary,
    secondary = NaturalSecondary,
    tertiary = NaturalTertiary,
    background = NaturalBg,
    surface = NaturalSurface,
    surfaceVariant = NaturalSurfaceVariant,
    onPrimary = Color.White,
    onBackground = NaturalTextPrimary,
    onSurface = NaturalTextPrimary,
    onSurfaceVariant = NaturalTextSecondary,
    outline = NaturalBorder
  )

@Composable
fun RentManagerTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false, // Set false to preserve our custom Khatabook ledger palette
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
