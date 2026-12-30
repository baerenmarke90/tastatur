// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard

import android.graphics.Paint
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyDetector
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.PopupKeysKeyboard
import helium314.keyboard.keyboard.internal.KeyboardBuilder
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.UniqueKeysCache
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Größen und Abstände der Tasten, ausgemessen am 30.12.2026 auf einem Bildschirm mit 1080 Bildpunkten Breite. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class KeySizeTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)

    private fun keyboard(locale: Locale = Locale.GERMANY, layout: String = "qwertz+"): Keyboard {
        latinIME.prefs().edit(commit = true) { clear().putBoolean(Settings.PREF_SHOW_EMOJI_KEY, true) }
        Settings.getInstance().loadSettings(latinIME, locale, InputAttributes(EditorInfo(), false, latinIME.packageName))
        val params = KeyboardLayoutSet.Params()
        fun set(name: String, value: Any) = KeyboardLayoutSet.Params::class.java.getDeclaredField(name).apply { isAccessible = true }.set(params, value)
        set("editorInfo", EditorInfo())
        set("subtype", RichInputMethodSubtype.get(SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(locale, layout, true)))
        set("keyboardWidth", 1080)
        set("keyboardHeight", (1080 * 0.6335).toInt())
        set("settingsValues", Settings.getValues())
        return KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE)).load(KeyboardId(KeyboardElement.ALPHABET, params)).build()
    }

    private fun Keyboard.rows() = sortedKeys.filterNot { it.isSpacer }.groupBy { it.y }.toSortedMap().values.map { row -> row.sortedBy { it.x } }
    private fun near(expected: Int, actual: Int, what: String) = assertTrue(abs(expected - actual) <= 1, "$what: $actual statt $expected")

    @Test fun Tasten_und_Abstaende_haben_die_gemessene_Groesse() {
        val rows = keyboard().rows()
        assertEquals(listOf(11, 11, 9, 6), rows.map { it.size })
        rows.forEachIndexed { i, row ->
            near(15 + i * 161, row[0].y, "Reihe $i oben")
            near(12, row.first().drawX, "Reihe $i linker Rand")
            near(1068, row.last().let { it.drawX + it.drawWidth }, "Reihe $i rechter Rand")
            row.forEach { near(132, it.height, "Höhe $it") }
            row.zipWithNext { a, b -> near(12, b.drawX - a.drawX - a.drawWidth, "Lücke $a $b") }
        }
        rows.take(2).flatten().forEach { near(85, it.drawWidth, "$it") }
        listOf(148, 94, 94, 95, 95, 95, 95, 95, 149).zip(rows[2]).forEach { (width, key) -> near(width, key.drawWidth, "$key") }
        listOf(148, 94, 94, 414, 94, 148).zip(rows[3]).forEach { (width, key) -> near(width, key.drawWidth, "$key") }
    }

    @Test fun am_aeussersten_Rand_trifft_man_die_Randtaste() {
        for ((locale, layout) in listOf(Locale.GERMANY to "qwertz+", Locale.US to "qwerty")) {
            val keyboard = keyboard(locale, layout)
            val detector = KeyDetector().also { it.setKeyboard(keyboard, 0f, 0f) }
            keyboard.rows().take(3).forEach { row ->
                val y = row[0].y + row[0].height / 2
                if (row[0].drawX < 20) assertEquals(row[0], detector.detectHitKey(0, y), "links $layout")
                if (row.last().let { it.drawX + it.drawWidth } > 1060) assertEquals(row.last(), detector.detectHitKey(1079, y), "rechts $layout")
            }
        }
    }

    /** Die Blase mit dem einen Zeichen saß zu weit links und war schmaler als die Taste. */
    @Test fun die_Blase_sitzt_mittig_und_ist_so_breit_wie_die_Taste() {
        val keyboard = keyboard()
        fun popup(key: Key, preview: Boolean) = PopupKeysKeyboard.Builder(latinIME, key, keyboard, preview, 25, Paint()).build() as PopupKeysKeyboard
        listOf('m', 'y', 'k').forEach { letter ->
            val key = keyboard.getKey(letter.code)!!
            assertEquals(1, key.popupKeys!!.size, "$letter")
            popup(key, true).let {
                near(key.drawWidth, it.mOccupiedWidth, "$letter Breite")
                near(it.mOccupiedWidth / 2, it.defaultCoordX, "$letter Mitte")
            }
            popup(key, false).let { near(it.mOccupiedWidth / 2, it.defaultCoordX, "$letter Mitte ohne Vorschau") }
        }
    }
}
