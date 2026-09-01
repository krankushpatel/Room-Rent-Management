package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Colors
val LightBg = Color(0xFFFAF7F2)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF3EFEA)
val LightBorder = Color(0xFFE8E2D9)
val LightBorderSubtle = Color(0xFFF1F5F9)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF475569)
val LightTextMuted = Color(0xFF64748B)

// Dark Colors (Comfortable Eye-Safe Slate / Obsidian for night use)
val DarkBg = Color(0xFF0B0F19)
val DarkSurface = Color(0xFF131C2E)
val DarkSurfaceVariant = Color(0xFF1E293B)
val DarkSurfaceCard = Color(0xFF182234)
val DarkBorder = Color(0xFF2E3D56)
val DarkBorderSubtle = Color(0xFF1E293B)
val DarkTextPrimary = Color(0xFFF8FAFC)
val DarkTextSecondary = Color(0xFFCBD5E1)
val DarkTextMuted = Color(0xFF94A3B8)

// Legacy / Compatibility variables
val NaturalBg = LightBg
val NaturalSurface = LightSurface
val NaturalSurfaceVariant = LightSurfaceVariant
val NaturalBorder = LightBorder
val NaturalHeaderBg = Color(0xFF262320)
val NaturalHeaderSurface = Color(0xFF332F2C)
val NaturalPrimary = Color(0xFF2E2B2A)
val NaturalSecondary = Color(0xFF0F766E)
val NaturalTertiary = Color(0xFFB45309)
val NaturalTextPrimary = LightTextPrimary
val NaturalTextMuted = LightTextMuted
val NaturalTextSecondary = LightTextSecondary

val Slate900 = LightTextPrimary
val Slate800 = Color(0xFF1E293B)
val Slate700 = Color(0xFF334155)
val Slate600 = LightTextMuted
val Slate100 = Color(0xFFF1F5F9)
val Slate50 = Color(0xFFF8FAFC)

// Ledger Khatabook Dues & Paid Colors (Natural Tones)
val RentDueRed = Color(0xFFDC2626)
val RentDueRedBg = Color(0xFFFEF2F2)
val RentDueRedBorder = Color(0xFFFECACA)

val RentPaidGreen = Color(0xFF15803D)
val RentPaidGreenBg = Color(0xFFF0FDF4)
val RentPaidGreenBorder = Color(0xFFBBF7D0)

val AccentBlue = Color(0xFF0F766E)
val AccentBlueBg = Color(0xFFCCFBF1)
val GoldAccent = Color(0xFFB45309)

// Extended dynamic app colors
data class AppThemeColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceCard: Color,
    val border: Color,
    val borderLight: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val headerGradient: List<Color>,
    val headerText: Color,
    val headerSubtext: Color,
    val rentDueBg: Color,
    val rentDueBorder: Color,
    val rentDueText: Color,
    val rentPaidBg: Color,
    val rentPaidBorder: Color,
    val rentPaidText: Color,
    val accentTeal: Color,
    val accentBlue: Color,
    val accentGold: Color,
    val navBarBg: Color,
    val navBarSelectedIcon: Color,
    val navBarSelectedText: Color,
    val navBarIndicator: Color,
    val navBarUnselected: Color,
    val dialogBg: Color,
    val dialogInputBg: Color
)

val LightAppThemeColors = AppThemeColors(
    isDark = false,
    background = Color(0xFFFAF7F2),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF1F5F9),
    surfaceCard = Color(0xFFFFFFFF),
    border = Color(0xFFE2E8F0),
    borderLight = Color(0xFFF1F5F9),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B),
    headerGradient = listOf(Color(0xFFE1F5FE), Color(0xFFE0F2FE), Color(0xFFFAF7F2)),
    headerText = Color(0xFF0F172A),
    headerSubtext = Color(0xFF475569),
    rentDueBg = Color(0xFFFEF2F2),
    rentDueBorder = Color(0xFFFECACA),
    rentDueText = Color(0xFFDC2626),
    rentPaidBg = Color(0xFFF0FDF4),
    rentPaidBorder = Color(0xFFBBF7D0),
    rentPaidText = Color(0xFF15803D),
    accentTeal = Color(0xFF0D9488),
    accentBlue = Color(0xFF2563EB),
    accentGold = Color(0xFFD97706),
    navBarBg = Color(0xFFFFFFFF),
    navBarSelectedIcon = Color(0xFF1E3A8A),
    navBarSelectedText = Color(0xFF1E3A8A),
    navBarIndicator = Color(0xFFDBEAFE),
    navBarUnselected = Color(0xFF64748B),
    dialogBg = Color(0xFFFFFFFF),
    dialogInputBg = Color(0xFFF8FAFC)
)

val DarkAppThemeColors = AppThemeColors(
    isDark = true,
    background = Color(0xFF0B0F19),
    surface = Color(0xFF131C2E),
    surfaceVariant = Color(0xFF1E293B),
    surfaceCard = Color(0xFF182234),
    border = Color(0xFF2E3D56),
    borderLight = Color(0xFF1E293B),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF94A3B8),
    headerGradient = listOf(Color(0xFF0F172A), Color(0xFF131C2E), Color(0xFF0B0F19)),
    headerText = Color(0xFFF8FAFC),
    headerSubtext = Color(0xFF94A3B8),
    rentDueBg = Color(0xFF3B1219),
    rentDueBorder = Color(0xFF7F1D1D),
    rentDueText = Color(0xFFF87171),
    rentPaidBg = Color(0xFF062D1C),
    rentPaidBorder = Color(0xFF166534),
    rentPaidText = Color(0xFF4ADE80),
    accentTeal = Color(0xFF14B8A6),
    accentBlue = Color(0xFF38BDF8),
    accentGold = Color(0xFFFBBF24),
    navBarBg = Color(0xFF131C2E),
    navBarSelectedIcon = Color(0xFF38BDF8),
    navBarSelectedText = Color(0xFF38BDF8),
    navBarIndicator = Color(0xFF1E3A8A).copy(alpha = 0.55f),
    navBarUnselected = Color(0xFF94A3B8),
    dialogBg = Color(0xFF131C2E),
    dialogInputBg = Color(0xFF1E293B)
)

val LocalAppThemeColors = staticCompositionLocalOf { LightAppThemeColors }

object AppTheme {
    val colors: AppThemeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppThemeColors.current
}


