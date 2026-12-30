// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.NgramContext.WordInfo
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Settings
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Zwei Wörter auf einmal: nur Gelerntes und feste Wendungen, höchstens ein Vorschlag, und die einzelnen Wörter bleiben vorn. */
@RunWith(RobolectricTestRunner::class)
class TwoWordsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val history = Dictionary.PhonyDictionary(Dictionary.TYPE_USER_HISTORY)
    private val main = Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN)

    @Before fun reset() {
        Settings.init(context)
        TwoWords.forget(context, null)
    }

    /** „<S>“ steht für den Satzanfang, das letzte Wort steht direkt vor dem Cursor. */
    private fun after(text: String) = NgramContext(*text.split(' ').reversed().map { if (it == "<S>") WordInfo.BEGINNING_OF_SENTENCE_WORD_INFO else WordInfo(it) }.toTypedArray())
    private fun word(word: String, score: Int = 255, from: Dictionary = history) =
        SuggestedWordInfo(word, "", score, SuggestedWordInfo.KIND_PREDICTION, from, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
    private fun phrase(text: String, locale: Locale = Locale.GERMANY) = TwoWords.phrase(after(text), locale)

    private fun strip(text: String, vararg next: SuggestedWordInfo, learned: Boolean = true, then: Map<String, List<SuggestedWordInfo>> = emptyMap()): List<String> {
        val strip = next.toMutableList()
        TwoWords.add(strip, next.toList(), after(text), Locale.GERMANY, learned) { then[it.extractPrevWordsContextArray().last()].orEmpty() }
        return strip.map { it.mWord }
    }

    @Test fun feste_Wendungen() {
        assertEquals("freundlichen Grüßen", phrase("<S> Mit"))
        assertEquals("Dank für", phrase("<S> Vielen"))
        assertEquals("mir leid", phrase("<S> Es tut"))
        assertEquals("ganzen Tag", phrase("habe heute den") ?: phrase("<S> den"))
        assertEquals("know if", phrase("<S> let me", Locale.US))
        assertEquals("freundlichen Grüssen", phrase("<S> Mit", Locale.forLanguageTag("de-CH")))
        assertNull(phrase("<S> Mit", Locale.FRANCE))
    }

    @Test fun mitten_im_Satz_draengt_sich_nichts_auf() {
        listOf("ich fahre mit", "ich liebe", "das ist für", "<S> gestern habe ich", "er kommt bis", "wir sehen das").forEach { assertNull(phrase(it), it) }
    }

    @Test fun Gelerntes_kommt_an_dritter_Stelle() {
        val next = arrayOf(word("heute"), word("morgen", 90, main), word("oft", 80, main))
        val then = mapOf("heute" to listOf(word("Abend"), word("noch", 100)))
        assertEquals(listOf("heute", "morgen", "heute Abend", "oft"), strip("wir grillen", *next, then = then))
        assertEquals(listOf("heute", "morgen", "oft"), strip("wir grillen", *next, then = then, learned = false), "Lernen aus")
    }

    @Test fun eine_Wendung_steht_in_der_Mitte_ausser_man_schreibt_sonst_etwas_anderes() {
        // Platz 0 ist die Mitte der Leiste
        assertEquals(listOf("Dank für", "Jahren", "Menschen"), strip("<S> Vielen", word("Jahren", 90, main), word("Menschen", 80, main)))
        assertEquals(listOf("Leuten", "Jahren", "Dank für"), strip("<S> Vielen", word("Leuten"), word("Jahren", 90, main)))
        // nach „Es“ und „Ich bin“ geht fast alles, da bleiben die einzelnen Wörter vorn
        assertEquals(listOf("gibt", "ist", "tut mir"), strip("<S> Es", word("gibt", 90, main), word("ist", 80, main)))
        assertEquals("gleich da", strip("<S> Ich bin", word("mir", 90, main), word("nicht", 80, main))[2])
        assertEquals("mir leid", strip("<S> Es tut", word("mir", 90, main), word("weh", 80, main))[0])
        assertEquals(listOf("Dank für", "Leuten"), strip("<S> Vielen", word("Leuten"), learned = false), "Lernen aus")
    }

    @Test fun nur_was_ziemlich_sicher_ist() {
        assertEquals(listOf("heute"), strip("wir grillen", word("heute", 150), then = mapOf("heute" to listOf(word("Abend")))))
        assertEquals(listOf("heute"), strip("wir grillen", word("heute"), then = mapOf("heute" to listOf(word("Abend", 200)))))
        assertEquals(listOf("heute"), strip("wir grillen", word("heute", from = main), then = mapOf("heute" to listOf(word("Abend", from = main)))), "aus dem Wörterbuch nie")
        assertEquals(listOf("Donaudampfschifffahrt"), strip("wir machen", word("Donaudampfschifffahrt"), then = mapOf("Donaudampfschifffahrt" to listOf(word("morgen")))), "zu lang")
    }

    @Test fun Entferntes_kommt_nicht_wieder() {
        assertEquals(listOf("Dank für"), strip("<S> Vielen"))
        TwoWords.block(context, "Dank für")
        assertEquals(emptyList(), strip("<S> Vielen"))
        TwoWords.forget(context, "Haus")
        assertEquals(emptyList(), strip("<S> Vielen"))
        TwoWords.forget(context, "Dank")
        assertEquals(listOf("Dank für"), strip("<S> Vielen"))
    }
}
