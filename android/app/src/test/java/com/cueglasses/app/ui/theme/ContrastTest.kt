package com.cueglasses.app.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ContrastTest {
    @Test
    fun darkThemeTextMeetsWcagAa() {
        assertAa("dark body", 0xFFF4F7FA, 0xFF0B0D10)
        assertAa("dark helper", 0xFFD5DEE8, 0xFF0B0D10)
        assertAa("dark helper on surface", 0xFFD5DEE8, 0xFF161B22)
        assertAa("dark primary", 0xFF7CDBD5, 0xFF0B0D10)
        assertAa("dark button", 0xFF042422, 0xFF7CDBD5)
        assertAa("dark error", 0xFFFFB4AB, 0xFF0B0D10)
        assertAa("dark home status", 0xFF7DDEA0, 0xFF161B22)
        assertAa("dark menu text", 0xFFF4F7FA, 0xFF1C232C)
        assertAa("dark disabled button", 0xFFD5DEE8, 0xFF222933)
    }

    @Test
    fun lightThemeTextMeetsWcagAa() {
        assertAa("light body", 0xFF12171C, 0xFFF5F7F8)
        assertAa("light helper", 0xFF3A4654, 0xFFF5F7F8)
        assertAa("light helper on surface", 0xFF3A4654, 0xFFFFFFFF)
        assertAa("light primary", 0xFF0C6B66, 0xFFF5F7F8)
        assertAa("light button", 0xFFFFFFFF, 0xFF0C6B66)
        assertAa("light error", 0xFFB3261E, 0xFFF5F7F8)
        assertAa("light home status", 0xFF1B7A3A, 0xFFFFFFFF)
        assertAa("light menu text", 0xFF12171C, 0xFFEEF2F4)
        assertAa("light disabled button", 0xFF3A4654, 0xFFE4EAED)
    }

    private fun assertAa(name: String, foreground: Long, background: Long) {
        val ratio = contrast(foreground, background)
        assertTrue("$name contrast $ratio is below WCAG AA", ratio >= 4.5)
    }

    private fun contrast(foreground: Long, background: Long): Double {
        val lighter = max(luminance(foreground), luminance(background))
        val darker = min(luminance(foreground), luminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(color: Long): Double {
        fun channel(shift: Int): Double {
            val value = ((color shr shift) and 0xFF) / 255.0
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
