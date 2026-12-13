package com.athathin.plandeck.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** PlanDeck's colors: the same dark look as the PC app. */
object Pd {
    val Background = Color(0xFF15161C)
    val Panel = Color(0xFF1D1F28)
    val Key = Color(0xFF262935)
    val Line = Color(0xFF353948)
    val Text = Color(0xFFF2F2F7)
    val Muted = Color(0xFF9A9DB0)
    val Faint = Color(0xFF6E7186)
    val Accent = Color(0xFF7C5CFF)
    val AccentSoft = Color(0xFF9D84FF)
    val Good = Color(0xFF3DD68C)
    val Bad = Color(0xFFFF6B6B)
    val Star = Color(0xFFF5C542)
    val Gradient = Brush.linearGradient(listOf(Color(0xFF9D84FF), Color(0xFF6A4CF0)))
}

/** The PC app's nine colors for notes and events (Services/Palette.cs). */
object Palette {
    val names = listOf("Purple", "Blue", "Teal", "Green", "Yellow", "Orange", "Red", "Pink", "Gray")

    /** A color of the user's own, picked on the PC: "#RRGGBB". */
    fun isCustom(name: String) = name.length == 7 && name[0] == '#' && name.drop(1).all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }

    /** A custom color's dark tint: a fifth of it over the app's dark background (as the PC's Palette.cs). */
    private fun darken(hex: String): Int {
        fun c(at: Int, bg: Int) = Math.round(hex.substring(at, at + 2).toInt(16) * 0.22 + bg * 0.78).toInt()
        return (0xFF shl 24) or (c(1, 0x1A) shl 16) or (c(3, 0x1B) shl 8) or c(5, 0x24)
    }

    fun strong(name: String): Int = if (isCustom(name)) (0xFF000000 or name.drop(1).toLong(16)).toInt() else when (name) {
        "Blue" -> 0xFF4C8DFF
        "Teal" -> 0xFF2EC4B6
        "Green" -> 0xFF3DD68C
        "Yellow" -> 0xFFF5C542
        "Orange" -> 0xFFF58A42
        "Red" -> 0xFFE5484D
        "Pink" -> 0xFFE86BB8
        "Gray" -> 0xFF9A9DB0
        else -> 0xFF7C5CFF
    }.toInt()

    fun tint(name: String): Int = if (isCustom(name)) darken(name) else when (name) {
        "Blue" -> 0xFF1E2A44
        "Teal" -> 0xFF1B3533
        "Green" -> 0xFF1D3527
        "Yellow" -> 0xFF3A3320
        "Orange" -> 0xFF3D2A1E
        "Red" -> 0xFF3D2023
        "Pink" -> 0xFF3A2033
        "Gray" -> 0xFF2A2C35
        else -> 0xFF2A2346
    }.toInt()

    fun strongColor(name: String) = Color(strong(name))
    fun tintColor(name: String) = Color(tint(name))
}

@Composable
fun PlanDeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Pd.Accent,
            onPrimary = Color.White,
            primaryContainer = Pd.Accent,
            onPrimaryContainer = Color.White,
            secondaryContainer = Pd.Accent.copy(alpha = 0.28f),
            onSecondaryContainer = Pd.Text,
            background = Pd.Background,
            onBackground = Pd.Text,
            surface = Pd.Background,
            onSurface = Pd.Text,
            surfaceVariant = Pd.Key,
            onSurfaceVariant = Pd.Muted,
            surfaceContainer = Pd.Panel,
            surfaceContainerHigh = Pd.Panel,
            surfaceContainerHighest = Pd.Key,
            surfaceContainerLow = Pd.Panel,
            outline = Pd.Line,
            outlineVariant = Pd.Line,
            error = Pd.Bad,
        ),
        content = content,
    )
}
