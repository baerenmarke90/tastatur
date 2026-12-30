// SPDX-License-Identifier: GPL-3.0-only
// Am 29.12.2026 geändert: Farben und Schrift kommen aus Look.kt.
package helium314.keyboard.latin.utils

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import de.reiswienudel.tastatur.AppTheme

@Composable
fun Theme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) = AppTheme(dark, content)

const val previewDark = true
