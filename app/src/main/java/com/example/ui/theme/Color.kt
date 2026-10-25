package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Colors
val LightBg = Color(0xFFCDE3EA) // User's requested soft background #CDE3EA
val LightSurface = Color(0xFFDADDDE) // User's requested surface #DADDDE
val LightSurfaceVariant = Color(0xFFD2D7D9)
val LightBorder = Color(0xFFB0B7BA) // Matching soft border
val LightBorderSubtle = Color(0xFFC4CCD0)
val LightTextPrimary = Color(0xFF1F2937) // Comfortable Dark Slate (No harsh deep blue)
val LightTextSecondary = Color(0xFF4B5563)
val LightTextMuted = Color(0xFF6B7280)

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
val Slate100 = Color(0xFFDADDDE) // Soft slate container matching #DADDDE
val Slate50 = Color(0xFFD2D7D9)

// Brand Identity Colors (Modern FinTech Emerald)
val BrandPrimary = Color(0xFF059669)
val BrandAccent = Color(0xFF10B981)
val BrandLightBg = Color(0xFFECFDF5)

// Financial Status Colors (Traffic Light System)
// 1. Paid / No Dues: Soft Emerald Mint (#ECFDF5) + Deep Forest Green text (#047857)
val RentPaidGreen = Color(0xFF047857)
val RentPaidGreenBg = Color(0xFFECFDF5)
val RentPaidGreenBorder = Color(0xFFA7F3D0)

// 2. Pending / Bakaya: Soft Rose background (#FFF1F2) + Deep Rose text (#BE123C)
val RentDueRed = Color(0xFFBE123C)
val RentDueRedBg = Color(0xFFFFF1F2)
val RentDueRedBorder = Color(0xFFFECDD3)

// 3. Electricity / Power: Warm Amber background (#FEF3C7) + Gold-Orange text (#B45309)
val PowerAmber = Color(0xFFB45309)
val PowerAmberBg = Color(0xFFFEF3C7)
val PowerAmberBorder = Color(0xFFFDE68A)

// 4. Advance Payment: Soft Blue background (#E0F2FE) + Deep Cyan/Blue text (#0284C7)
val AdvancePurple = Color(0xFF0284C7)
val AdvancePurpleBg = Color(0xFFE0F2FE)
val AdvancePurpleBorder = Color(0xFFBAE6FD)

val AccentBlue = Color(0xFF0284C7)
val AccentBlueBg = Color(0xFFE0F2FE)
val GoldAccent = PowerAmber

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
    val powerAmberBg: Color,
    val powerAmberBorder: Color,
    val powerAmberText: Color,
    val advancePurpleBg: Color,
    val advancePurpleBorder: Color,
    val advancePurpleText: Color,
    val brandPrimary: Color,
    val brandAccent: Color,
    val accentTeal: Color,
    val accentBlue: Color,
    val accentGold: Color,
    val navBarBg: Color,
    val navBarSelectedIcon: Color,
    val navBarSelectedText: Color,
    val navBarIndicator: Color,
    val navBarUnselected: Color,
    val dialogBg: Color,
    val dialogInputBg: Color,
    val fintechEmerald: Color = Color(0xFF059669),
    val fintechEmeraldDark: Color = Color(0xFF047857),
    val cardGradient: List<Color> = listOf(Color(0xFFE6F3F7), Color(0xFFDADDDE))
)

val LightAppThemeColors = AppThemeColors(
    isDark = false,
    background = Color(0xFFCDE3EA), // User's requested soft background #CDE3EA
    surface = Color(0xFFDADDDE), // User's requested #DADDDE for white
    surfaceVariant = Color(0xFFD2D7D9),
    surfaceCard = Color(0xFFDADDDE), // User's requested #DADDDE for white
    border = Color(0xFFB0B7BA),
    borderLight = Color(0xFFC4CCD0),
    textPrimary = Color(0xFF1F2937), // Comfortable Dark Slate (No harsh deep blue)
    textSecondary = Color(0xFF4B5563),
    textMuted = Color(0xFF6B7280),
    headerGradient = listOf(Color(0xFFCDE3EA), Color(0xFFD4E2E8), Color(0xFFCDE3EA)),
    headerText = Color(0xFF1F2937),
    headerSubtext = Color(0xFF4B5563),
    rentDueBg = RentDueRedBg,
    rentDueBorder = RentDueRedBorder,
    rentDueText = RentDueRed,
    rentPaidBg = RentPaidGreenBg,
    rentPaidBorder = RentPaidGreenBorder,
    rentPaidText = RentPaidGreen,
    powerAmberBg = Color(0xFFFEF3C7),
    powerAmberBorder = Color(0xFFFDE68A),
    powerAmberText = Color(0xFFB45309),
    advancePurpleBg = Color(0xFFE0F2FE),
    advancePurpleBorder = Color(0xFFBAE6FD),
    advancePurpleText = Color(0xFF0284C7),
    brandPrimary = Color(0xFF059669), // FinTech Emerald #059669
    brandAccent = Color(0xFF10B981), // FinTech Emerald Highlight
    accentTeal = Color(0xFF059669),
    accentBlue = Color(0xFF0284C7),
    accentGold = Color(0xFFB45309),
    navBarBg = Color(0xFFDADDDE), // Matching footer background #DADDDE
    navBarSelectedIcon = Color(0xFF047857), // FinTech Emerald Active Icon
    navBarSelectedText = Color(0xFF047857), // FinTech Emerald Active Text
    navBarIndicator = Color(0xFFA7F3D0), // Soft Emerald Mint indicator pill
    navBarUnselected = Color(0xFF6B7280),
    dialogBg = Color(0xFFDADDDE), // Matching dialog surface #DADDDE
    dialogInputBg = Color(0xFFE8ECEE),
    fintechEmerald = Color(0xFF059669),
    fintechEmeraldDark = Color(0xFF047857),
    cardGradient = listOf(Color(0xFFE6F3F7), Color(0xFFDADDDE))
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
    headerGradient = listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF0B0F19)),
    headerText = Color(0xFFF8FAFC),
    headerSubtext = Color(0xFF94A3B8),
    rentDueBg = Color(0xFF450A0A),
    rentDueBorder = Color(0xFF7F1D1D),
    rentDueText = Color(0xFFFCA5A5),
    rentPaidBg = Color(0xFF052E16),
    rentPaidBorder = Color(0xFF166534),
    rentPaidText = Color(0xFF86EFAC),
    powerAmberBg = Color(0xFF451A03),
    powerAmberBorder = Color(0xFF78350F),
    powerAmberText = Color(0xFFFDE68A),
    advancePurpleBg = Color(0xFF082F49),
    advancePurpleBorder = Color(0xFF0284C7),
    advancePurpleText = Color(0xFF38BDF8),
    brandPrimary = Color(0xFF10B981),
    brandAccent = Color(0xFF34D399),
    accentTeal = Color(0xFF14B8A6),
    accentBlue = Color(0xFF38BDF8),
    accentGold = Color(0xFFFBBF24),
    navBarBg = Color(0xFF131C2E),
    navBarSelectedIcon = Color(0xFF34D399),
    navBarSelectedText = Color(0xFF34D399),
    navBarIndicator = Color(0xFF064E3B),
    navBarUnselected = Color(0xFF94A3B8),
    dialogBg = Color(0xFF131C2E),
    dialogInputBg = Color(0xFF1E293B),
    fintechEmerald = Color(0xFF10B981),
    fintechEmeraldDark = Color(0xFF059669),
    cardGradient = listOf(Color(0xFF1E293B), Color(0xFF0F172A))
)

val LocalAppThemeColors = staticCompositionLocalOf { LightAppThemeColors }

object AppTheme {
    val colors: AppThemeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppThemeColors.current
}


