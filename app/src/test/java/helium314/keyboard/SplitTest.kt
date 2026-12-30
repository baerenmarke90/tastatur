// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard

import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import helium314.keyboard.keyboard.Key.KeyParams
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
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
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Die geteilte Tastatur: z, h und b auf beiden Hälften, gerade Kanten, nichts fehlt. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class SplitTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)

    @AfterTest fun reset() = split(false)

    private fun split(on: Boolean, numbers: Boolean = false) {
        latinIME.prefs().edit(commit = true) {
            clear()
            putBoolean(Settings.PREF_SHOW_NUMBER_ROW, numbers)
        }
        listOf(false, true).forEach { landscape -> listOf(false, true).forEach { folded -> Settings.getInstance().writeSplitKeyboardEnabled(on, landscape, folded) } }
        Settings.getInstance().loadSettings(latinIME, Locale.GERMANY, InputAttributes(EditorInfo(), false, latinIME.packageName))
    }

    private fun rows(locale: Locale, layout: String, element: KeyboardElement = KeyboardElement.ALPHABET): List<List<KeyParams>> {
        val params = KeyboardLayoutSet.Params()
        fun set(name: String, value: Any) = KeyboardLayoutSet.Params::class.java.getDeclaredField(name).apply { isAccessible = true }.set(params, value)
        set("editorInfo", EditorInfo())
        set("subtype", RichInputMethodSubtype.get(SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(locale, layout, true)))
        set("keyboardWidth", 1000)
        set("keyboardHeight", 300)
        set("settingsValues", Settings.getValues())
        val builder = KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE))
        builder.load(KeyboardId(element, params)).build()
        @Suppress("UNCHECKED_CAST")
        return KeyboardBuilder::class.java.getDeclaredField("keysInRows").apply { isAccessible = true }.get(builder) as List<List<KeyParams>>
    }

    /** Die breiteste Lücke einer Reihe trennt die Hälften. */
    private fun List<KeyParams>.halves(): Pair<List<KeyParams>, List<KeyParams>> {
        val gap = filter { it.isSpacer }.maxBy { it.mAbsoluteWidth }
        return subList(0, indexOf(gap)) to subList(indexOf(gap) + 1, size)
    }

    private fun List<KeyParams>.letters() = filter { !it.isSpacer && it.mCode > 0 && Character.isLetter(it.mCode) }.joinToString("") { it.mLabel!! }

    @Test fun die_mittleren_Tasten_liegen_auf_beiden_Seiten() {
        split(true)
        val german = rows(Locale.GERMANY, "qwertz+").map { it.halves() }
        assertEquals(listOf("qwertz" to "zuiopü", "asdfgh" to "hjklöä", "yxcvb" to "bnm", "" to ""), german.map { it.first.letters() to it.second.letters() })
        val english = rows(Locale.US, "qwerty").map { it.halves() }
        assertEquals(listOf("qwerty" to "yuiop", "asdfgh" to "hjkl", "zxcvb" to "bnm", "" to ""), english.map { it.first.letters() to it.second.letters() })
    }

    @Test fun beide_Haelften_haben_gerade_Kanten_und_gleich_breite_Tasten() {
        listOf(false, true).forEach { numbers ->
            split(true, numbers)
            for ((locale, layout) in listOf(Locale.GERMANY to "qwertz+", Locale.US to "qwerty")) {
                val rows = rows(locale, layout)
                assertEquals(if (numbers) 5 else 4, rows.size)
                val edges = rows.map { row -> row.halves().let { (left, right) -> left.last().let { it.xPos + it.mAbsoluteWidth } to right.first().xPos } }
                edges.forEach { assertTrue(abs(it.first - edges[0].first) < 2 && abs(it.second - edges[0].second) < 2, "$locale $edges") }
                rows.forEach { row -> assertTrue(abs(row.last().let { it.xPos + it.mAbsoluteWidth } - rows[0].last().let { it.xPos + it.mAbsoluteWidth }) < 2, "rechter Rand") }
                val widths = rows.flatten().filter { !it.isSpacer && it.mCode > 0 && Character.isLetter(it.mCode) }.map { it.mAbsoluteWidth }
                assertTrue(widths.max() - widths.min() < 0.5f, "$widths")
            }
        }
    }

    @Test fun ungeteilt_gibt_es_jede_Taste_nur_einmal() {
        split(false)
        assertEquals("qwertzuiopüasdfghjklöäyxcvbnm", rows(Locale.GERMANY, "qwertz+").flatten().letters())
    }

    @Test fun die_Zeichenseite_teilt_sich_auch() {
        split(true)
        val whole = rows(Locale.GERMANY, "qwertz+", KeyboardElement.SYMBOLS)
        assertTrue(whole.all { row -> row.halves().let { it.first.isNotEmpty() && it.second.isNotEmpty() } })
    }
}
