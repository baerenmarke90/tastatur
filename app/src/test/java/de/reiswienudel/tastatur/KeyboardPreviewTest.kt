// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowProximityInfo
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.initPreview
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Die kleine Tastatur über den Einstellungen zeigt, was man gerade geändert hat. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h891dp", shadows = [ShadowProximityInfo::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyboardPreviewTest {
    @get:Rule val rule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun load() = initPreview(context)
    @After fun reset() = context.prefs().edit(commit = true) { clear() }

    private fun picture() = assertNotNull(draw(context))
    private fun Bitmap.ground() = getPixel(width / 2, 1)
    private fun Bitmap.colors() = (0 until width step 7).flatMap { x -> (0 until height step 7).map { y -> getPixel(x, y) } }.toSet().size

    @Test fun Farbe_und_Hoehe_aendern_das_Bild() {
        val before = picture()
        assertTrue(before.colors() > 3, "Tasten und Buchstaben sind zu sehen")
        context.prefs().edit(commit = true) { putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_BLACK) }
        assertNotEquals(before.ground(), picture().ground())
        context.prefs().edit(commit = true) { putFloat(createPrefKeyForBooleanSettings(Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, 0, 2), 1.3f) }
        assertTrue(picture().height > before.height * 1.2, "höher")
    }

    @Test fun auf_der_Seite_ist_sie_zu_sehen() {
        rule.setContent { AppTheme(dark = false) { PageScreen(Page.COLORS) {} } }
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithTag("preview").assertIsDisplayed()
    }
}
