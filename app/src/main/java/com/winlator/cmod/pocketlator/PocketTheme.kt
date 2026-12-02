package com.winlator.cmod.pocketlator

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Optional accent colour on top of the selected Winlator theme, and the in-game overlay scheme. */
object PocketTheme {
    /** Accent choices (0 = theme default). */
    val ACCENTS: List<Pair<Int, String>> = listOf(
        0 to "Standard",
        0xFF00E5A8.toInt() to "Mint",
        0xFF4FC3F7.toInt() to "Blau",
        0xFFFFB300.toInt() to "Amber",
        0xFFFF5370.toInt() to "Rot",
        0xFFB388FF.toInt() to "Lila"
    )

    @JvmStatic
    fun accent(context: Context): Int = PocketPrefs.globalInt(context, PocketPrefs.ACCENT_COLOR, 0)

    @JvmStatic
    fun applyAccent(context: Context, scheme: ColorScheme): ColorScheme {
        val a = accent(context)
        if (a == 0) return scheme
        val c = Color(a)
        return scheme.copy(primary = c, onPrimary = Color.Black, secondary = c, tertiary = c,
            primaryContainer = c.copy(alpha = 0.28f).compositeOverBlack())
    }

    private fun Color.compositeOverBlack(): Color = Color(red * alpha, green * alpha, blue * alpha, 1f)

    fun overlayScheme(context: Context): ColorScheme {
        val a = accent(context).takeIf { it != 0 }?.let { Color(it) } ?: Color(0xFF00E5A8)
        return darkColorScheme(
            primary = a, onPrimary = Color.Black,
            primaryContainer = Color(0xFF1A1A1A), onPrimaryContainer = Color.White,
            secondaryContainer = Color(0xFF15211D), onSecondaryContainer = Color(0xFFDDEDE7),
            background = Color.Black, onBackground = Color.White,
            surface = Color(0xFF0A0A0A), onSurface = Color.White,
            surfaceVariant = Color(0xFF141414), onSurfaceVariant = Color(0xFFB0B0B0),
            outline = Color(0xFF444444), outlineVariant = Color(0xFF262626)
        )
    }
}
