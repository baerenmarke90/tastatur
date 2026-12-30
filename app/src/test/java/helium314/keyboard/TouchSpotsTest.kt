// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard

import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import de.reiswienudel.tastatur.TouchSpots
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyDetector
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.internal.KeyboardBuilder
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.UniqueKeysCache
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.common.InputPointers
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.Random
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Die Tasten passen sich den Fingern an, aber jede bleibt treffbar, und gemerkt wird nichts Geschriebenes. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class TouchSpotsTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val keyboard by lazy { keyboard(KeyboardElement.ALPHABET) }
    private val detector by lazy { KeyDetector().also { it.setKeyboard(keyboard, 0f, 0f) } }

    @BeforeTest fun reset() {
        latinIME.prefs().edit(commit = true) { clear() }
        TouchSpots.reset(latinIME)
        load()
    }

    private fun load() = Settings.getInstance().loadSettings(latinIME, Locale.GERMANY, InputAttributes(EditorInfo(), false, latinIME.packageName))

    private fun keyboard(element: KeyboardElement): Keyboard {
        val params = KeyboardLayoutSet.Params()
        fun set(name: String, value: Any) = KeyboardLayoutSet.Params::class.java.getDeclaredField(name).apply { isAccessible = true }.set(params, value)
        set("editorInfo", EditorInfo())
        set("subtype", RichInputMethodSubtype.get(SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(Locale.GERMANY, "qwertz+", true)))
        set("keyboardWidth", 1100)
        set("keyboardHeight", 600)
        return KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE)).load(KeyboardId(element, params)).build()
    }

    private fun key(letter: Char): Key = keyboard.getKey(letter.code)!!
    private fun hit(x: Float, y: Float) = detector.detectHitKey(x.toInt(), y.toInt())?.code?.toChar()

    /** Schreibt [word] so, dass jeder Finger um [x] und [y] einer Taste danebentrifft. */
    private fun write(word: String, x: Float, y: Float = 0f, typed: String = word, times: Int = 1) = repeat(times) {
        val pointers = InputPointers(48)
        word.forEachIndexed { i, letter ->
            val key = key(letter)
            val px = (key.x + key.width * (0.5f + x)).toInt()
            val py = (key.y + key.height * (0.5f + y)).toInt()
            val (usedX, usedY) = TouchSpots.forSuggestions(typed[i].code, px, py, keyboard)
            pointers.addPointerAt(i, usedX, usedY, 0, 0)
        }
        TouchSpots.learn(latinIME, typed, word, pointers, keyboard)
    }

    /** Eine Stelle knapp links von „n“, also noch auf dem „b“. */
    private fun leftOfN() = key('n').let { it.x - key('b').width * 0.07f to it.y + it.height / 2f }

    @Test fun wer_zu_weit_links_trifft_bekommt_die_gemeinte_Taste() {
        val (x, y) = leftOfN()
        assertEquals('b', hit(x, y))
        write("nn", -0.3f, times = 5)
        assertEquals('b', hit(x, y), "zehnmal ist noch Zufall")
        write("nn", -0.3f, times = 30)
        assertEquals('n', hit(x, y))
        assertEquals('b', hit(key('b').x + key('b').width / 2f, y), "die Mitte bleibt")
    }

    @Test fun jede_Taste_bleibt_treffbar_auch_wenn_alles_daneben_geht() {
        val letters = "qwertzuiopüasdfghjklöäyxcvbnm"
        listOf(-0.9f to -0.9f, 0.9f to 0.9f, -0.9f to 0.9f).forEach { (x, y) ->
            TouchSpots.reset(latinIME)
            letters.windowed(2, 2, true).filter { it.length == 2 }.forEach { write(it, x, y, times = 60) }
            letters.forEach { assertEquals(it, hit(key(it).x + key(it).width / 2f, key(it).y + key(it).height / 2f), "$x $y") }
        }
    }

    @Test fun die_Stelle_fuer_die_Vorschlaege_wandert_mit_und_schaukelt_sich_nicht_auf() {
        write("nn", -0.15f, times = 200)
        val key = key('n')
        val touched = (key.x + key.width * 0.35f).toInt()
        val (used, _) = TouchSpots.forSuggestions('n'.code, touched, key.y + key.height / 2, keyboard)
        assertTrue(abs(used - (key.x + key.width / 2f)) < key.width * 0.03f, "$used")
    }

    @Test fun gelernt_wird_nur_wo_klar_ist_was_gemeint_war() {
        write("nn", -0.3f, typed = "bb", times = 40) // zwei Buchstaben anders
        assertEquals('b', leftOfN().let { hit(it.first, it.second) })
        write("in", -0.3f, typed = "ib", times = 60) // ein Tippfehler, den die Autokorrektur verbessert hat
        assertEquals('n', leftOfN().let { hit(it.first, it.second) })
    }

    /** Daumen, die in der obersten Reihe fast eine halbe Taste zu weit links und zu tief landen: Danach sitzt fast alles. */
    @Test fun wer_eine_ganze_Reihe_verfehlt_trifft_sie_danach() {
        val top = "qwertzuiopü"
        val chance = Random(5)
        fun touch(letter: Char): Pair<Float, Float> = key(letter).let {
            val (x, y) = if (letter in top) -0.42f to 0.45f else 0f to 0f
            it.x + it.width * (0.5f + x + chance.nextGaussian().toFloat() * 0.18f) to it.y + it.height * (0.5f + y + chance.nextGaussian().toFloat() * 0.15f)
        }
        val words = listOf("heute", "nicht", "weiter", "reicht", "lustig", "abend", "schnell", "gestern", "warten", "zeit", "morgen", "kommt", "etwas", "besser", "wieder", "immer")
        fun hits() = words.flatMap { it.toList() }.let { all -> (1..4).sumOf { all.count { c -> touch(c).let { (x, y) -> hit(x, y) } == c } } * 25 / all.size }
        val before = hits()
        repeat(12) {
            words.forEach { word ->
                val touches = word.map { touch(it) }
                val typed = touches.map { (x, y) -> hit(x, y) ?: '?' }.joinToString("")
                if ('?' in typed || typed.any { !it.isLetter() }) return@forEach
                val pointers = InputPointers(48)
                touches.forEachIndexed { i, (x, y) -> TouchSpots.forSuggestions(typed[i].code, x.toInt(), y.toInt(), keyboard).let { (usedX, usedY) -> pointers.addPointerAt(i, usedX, usedY, 0, 0) } }
                TouchSpots.learn(latinIME, typed, word, pointers, keyboard)
            }
        }
        val after = hits()
        assertTrue(after >= 95 && after - before >= 8, "vorher $before %, nachher $after %")
        "qwertzuiopüasdfghjklöäyxcvbnm".forEach { assertEquals(it, hit(key(it).x + key(it).width / 2f, key(it).y + key(it).height / 2f), "genau gezielt") }
    }

    @Test fun was_verschoben_wurde_laesst_sich_zurueckrechnen() {
        write("nn", -0.3f, 0.2f, times = 60)
        val (x, y) = TouchSpots.forSuggestions('n'.code, 700, 420, keyboard)
        val (backX, backY) = TouchSpots.touched('n'.code, x, y, keyboard)
        assertTrue(abs(backX - 700) <= 1 && abs(backY - 420) <= 1, "$backX $backY")
    }

    @Test fun ausgeschaltet_gilt_die_Taste_unter_dem_Finger() {
        write("nn", -0.3f, times = 40)
        latinIME.prefs().edit(commit = true) { putBoolean(TouchSpots.ON, false) }
        load()
        assertEquals('b', leftOfN().let { hit(it.first, it.second) })
    }

    @Test fun gespeichert_werden_nur_Durchschnitte() {
        write("nebenan", -0.2f, times = 30)
        TouchSpots.save(latinIME)
        latinIME.protectedPrefs().edit(commit = true) {}
        val stored = latinIME.protectedPrefs().getString(TouchSpots.ALL, null)!!
        assertFalse("nebenan" in stored)
        val names = TouchSpots.parse(stored).keys.toList()
        assertEquals(names.sorted(), names, "nicht in der Reihenfolge, in der getippt wurde")
        assertEquals("aben".toSet(), names.map { it.substringAfterLast(" ").toInt().toChar() }.toSet())
        assertTrue(TouchSpots.parse(stored).values.all { it.count <= 50 }, "mehr Male verrät die Zahl nicht")
        assertEquals(emptyMap(), TouchSpots.parse("kaputt"))
        assertEquals(emptyMap(), TouchSpots.parse("""{"FULL 1 0 n":"9 0 20","FULL 1 0 m":"x"}"""))
    }

    @Test fun Zahlen_und_Zeichen_verschieben_sich_nicht() {
        write("nn", -0.3f, times = 40)
        val symbols = keyboard(KeyboardElement.SYMBOLS)
        val other = KeyDetector().apply { setKeyboard(symbols, 0f, 0f) }
        symbols.sortedKeys.filter { !it.isSpacer }.forEach { assertEquals(it.code, other.detectHitKey(it.x + it.width / 2, it.y + it.height / 2).code) }
    }
}
