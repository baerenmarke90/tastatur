// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Das Aussehen als reine Zahlen: Farben, Maße, Schrift und Zeiten, so wie man sie in den anderen Apps von Reis wie Nudel sieht. Diese Datei ist für
 * diese App geschrieben und gehört mit ihr unter die GPL. Alles andere ist gewöhnliches Material 3 Expressive.
 */
object Look {
    // Maße
    val edge = 16.dp
    val gap = 2.dp
    val outerCorner = 20.dp
    val fieldCorner = 16.dp
    val touch = 48.dp
    val icon = 24.dp
    val pageWidth = 640.dp

    // Zeiten in Millisekunden
    const val PAGE = 250

    // Schrift
    val type = Typography().run {
        copy(
            headlineSmall = text(26, 32, 500),
            titleLarge = text(22, 28, 400),
            titleSmall = text(14, 20, 500),
            bodyLarge = text(16, 24, 400),
            bodyMedium = text(14, 20, 400),
            bodySmall = text(12, 16, 400),
            labelLarge = text(14, 20, 500),
        )
    }

    private fun text(size: Int, line: Int, weight: Int) = TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

    // Farben für Geräte ohne eigene Farben (Android 10 und 11)
    private val light = lightColorScheme(
        primary = Color(0xFF3F5F84), onPrimary = Color.White, primaryContainer = Color(0xFFD3E4FF), onPrimaryContainer = Color(0xFF001C38),
        secondary = Color(0xFF545F70), onSecondary = Color.White, secondaryContainer = Color(0xFFD8E3F8), onSecondaryContainer = Color(0xFF111C2B),
        background = Color(0xFFF8F9FF), onBackground = Color(0xFF191C20), surface = Color(0xFFF8F9FF), onSurface = Color(0xFF191C20),
        surfaceVariant = Color(0xFFDFE2EB), onSurfaceVariant = Color(0xFF43474E), surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F3FA),
        surfaceContainer = Color(0xFFECEEF4), surfaceContainerHigh = Color(0xFFE6E8EE), surfaceContainerHighest = Color(0xFFE1E2E8),
        outline = Color(0xFF73777F), outlineVariant = Color(0xFFC3C6CF), error = Color(0xFFBA1A1A), onError = Color.White,
    )
    private val dark = darkColorScheme(
        primary = Color(0xFFA7C8F2), onPrimary = Color(0xFF07315A), primaryContainer = Color(0xFF26476B), onPrimaryContainer = Color(0xFFD3E4FF),
        secondary = Color(0xFFBCC7DB), onSecondary = Color(0xFF263141), secondaryContainer = Color(0xFF3C4758), onSecondaryContainer = Color(0xFFD8E3F8),
        background = Color(0xFF111418), onBackground = Color(0xFFE1E2E8), surface = Color(0xFF111418), onSurface = Color(0xFFE1E2E8),
        surfaceVariant = Color(0xFF43474E), onSurfaceVariant = Color(0xFFC3C6CF), surfaceContainerLowest = Color(0xFF0C0E13), surfaceContainerLow = Color(0xFF191C20),
        surfaceContainer = Color(0xFF1D2024), surfaceContainerHigh = Color(0xFF272A2F), surfaceContainerHighest = Color(0xFF32353A),
        outline = Color(0xFF8D9199), outlineVariant = Color(0xFF43474E), error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    )

    /** Ein Hinweis, der Aufmerksamkeit braucht, aber kein Fehler ist. */
    fun warning(dark: Boolean) = if (dark) Color(0xFFFFB95C) else Color(0xFF8A5100)

    /** Das Farbschema der Einstellungen. Unsere eigenen Farben sieht nur, wer Android 11 oder älter hat, danach richtet es sich nach dem Hintergrundbild. */
    fun colors(context: Context, isDark: Boolean): ColorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        isDark -> dark
        else -> light
    }
}

/** Material 3 Expressive: Bewegungen federn. Wer sie in Android abschaltet, sieht auch hier keine. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialExpressiveTheme(Look.colors(LocalContext.current, dark), motionScheme = MotionScheme.expressive(), typography = Look.type, content = content)
