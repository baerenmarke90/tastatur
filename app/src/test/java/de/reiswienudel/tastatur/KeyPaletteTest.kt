// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.common.ColorType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36]) // ohne und mit Farben des Geräts
class KeyPaletteTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun Schrift_ist_auf_jeder_Taste_gut_lesbar() = listOf(false, true).forEach { dark ->
        val p = KeyPalette.of(context, dark)
        mapOf(
            "Taste" to (p.text to p.key), "Hinweis" to (p.hint to p.key), "Sondertaste" to (p.specialText to p.special), "Eingabe" to (p.accentText to p.accent),
            "Fenster" to (p.text to p.popup), "Vorschläge" to (p.text to p.ground),
        ).forEach { (what, colors) -> assertTrue("$what dunkel=$dark", ColorUtils.calculateContrast(colors.first, colors.second) >= 4.5) }
        assertTrue("Tasten heben sich ab", p.key != p.ground)
    }

    @Test fun das_Schema_ist_die_Voreinstellung_und_meldet_Aenderungen() {
        val colors = KeyboardTheme.getColorsForCurrentTheme(context)
        assertTrue(colors is AppKeyColors)
        assertTrue(colors.hasKeyBorders)
        assertFalse(colors.haveColorsChanged(context))
        assertEquals(KeyPalette.of(context, false).accentText, colors.get(ColorType.ACTION_KEY_ICON))
        assertEquals(KeyPalette.of(context, false).key, colors.get(ColorType.KEY_BACKGROUND))
    }
}
