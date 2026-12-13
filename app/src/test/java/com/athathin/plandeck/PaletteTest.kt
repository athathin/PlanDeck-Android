package com.athathin.plandeck

import com.athathin.plandeck.ui.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    @Test
    fun customColorsFromThePcAreDrawnInTheirOwnColor() {
        assertTrue(Palette.isCustom("#5299E0"))
        assertFalse(Palette.isCustom("Blue"))
        assertFalse(Palette.isCustom("#12345G"))
        assertEquals(0xFF5299E0.toInt(), Palette.strong("#5299E0"))
        // the same dark tint as the PC's Palette.Darken: 22 % of the color over #1A1B24
        assertEquals(0xFF26374D.toInt(), Palette.tint("#5299E0"))
        assertEquals(0xFF4C8DFF.toInt(), Palette.strong("Blue"))
    }
}
