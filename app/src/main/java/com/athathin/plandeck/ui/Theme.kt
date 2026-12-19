package com.athathin.plandeck.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.athathin.plandeck.updates.FollowLook
import com.athathin.plandeck.updates.Look

/** PlanDeck's colors: the PC app's dark look, or a light one (Settings › Appearance). */
object Pd {
    val Background get() = Look.pick(Color(0xFF15161C), Color(0xFFF3F4F7))
    val Panel get() = Look.pick(Color(0xFF1D1F28), Color(0xFFFFFFFF))
    val Key get() = Look.pick(Color(0xFF262935), Color(0xFFEBEDF2))
    val Line get() = Look.pick(Color(0xFF353948), Color(0xFFD0D4DE))
    val Text get() = Look.pick(Color(0xFFF2F2F7), Color(0xFF1B1D24))
    val Muted get() = Look.pick(Color(0xFF9A9DB0), Color(0xFF5E6272))
    val Faint get() = Look.pick(Color(0xFF6E7186), Color(0xFF9195A3))
    val Accent = Color(0xFF7C5CFF)
    val AccentSoft get() = Look.pick(Color(0xFF9D84FF), Color(0xFF5B3FE0))
    val Good get() = Look.pick(Color(0xFF3DD68C), Color(0xFF16935A))
    val Bad get() = Look.pick(Color(0xFFFF6B6B), Color(0xFFC9343A))
    val Star get() = Look.pick(Color(0xFFF5C542), Color(0xFFB07A00))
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

    /** The dark tint (the widgets and the dark look use it). */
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
    /** A note's or event's background in the app: the dark tint, or in the light look a sixth of the color over white. */
    fun tintColor(name: String) = if (Look.dark) Color(tint(name)) else lerp(Color.White, strongColor(name), 0.16f)
}

@Composable
fun PlanDeckTheme(content: @Composable () -> Unit) {
    Look.init(LocalContext.current)   // the note widget's picker gets the chosen look too
    FollowLook()
    val scheme = if (Look.dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = scheme.copy(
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
            // messages at the bottom (snackbars) in the app's own colors, not Android's
            inverseSurface = Pd.Key,
            inverseOnSurface = Pd.Text,
            inversePrimary = Pd.Accent,
            outline = Pd.Line,
            outlineVariant = Pd.Line,
            error = Pd.Bad,
        ),
        content = content,
    )
}
