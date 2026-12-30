// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Settings
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tippfehler sollen nicht zu eigenen Wörtern werden, eigene Wörter schon. */
@RunWith(RobolectricTestRunner::class)
class LearnedTyposTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun reset() {
        Settings.init(context)
        LearnedTypos.forgetAll()
        Typos.forgetAll(context)
    }

    private fun info(word: String, score: Int, from: String = Dictionary.TYPE_MAIN) = SuggestedWordInfo(word, "", score * 1000, SuggestedWordInfo.KIND_CORRECTION, Dictionary.PhonyDictionary(from),
        SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)

    private fun learns(typed: String, vararg offered: Pair<String, Int>, from: String = Dictionary.TYPE_MAIN): Boolean {
        val word = info(typed, 2_000, Dictionary.TYPE_USER_TYPED)
        val list = arrayListOf(word).apply { offered.forEach { (other, score) -> add(info(other, score, from)) } }
        val words = SuggestedWords(list, null, word, false, false, false, SuggestedWords.INPUT_STYLE_TYPING, 0)
        return LearnedTypos.mayLearn(context, typed, words, Locale.GERMANY) { if (it == "Garten") 150 else -1 }
    }

    @Test fun was_einem_bekannten_Wort_aehnelt_erst_beim_dritten_Mal() {
        assertEquals(listOf(false, false, true), List(3) { learns("gsrten", "Garten" to 400) })
    }

    @Test fun auch_wenn_die_Vorschlaege_einen_Buchstaben_hinterher_sind() {
        val words = SuggestedWords(arrayListOf(info("gsrte", 2_000, Dictionary.TYPE_USER_TYPED), info("Garten", 300)), null, info("gsrte", 2_000, Dictionary.TYPE_USER_TYPED), false, false, false, SuggestedWords.INPUT_STYLE_TYPING, 0)
        assertFalse(LearnedTypos.mayLearn(context, "gsrten", words, Locale.GERMANY) { -1 })
        assertTrue(LearnedTypos.mayLearn(context, "gsrten.de", words, Locale.GERMANY) { -1 }, "eine Adresse")
    }

    @Test fun verbessert_zaehlt_es_nicht_mit() {
        repeat(2) { assertFalse(learns("gsrten", "Garten" to 400)) }
        assertTrue(LearnedTypos.isFixed(context, "gsrten", "Garten"))
        LearnedTypos.forget("gsrten")
        assertFalse(learns("gsrten", "Garten" to 400))
    }

    @Test fun eigene_Woerter_sofort() {
        assertTrue(learns("Garten", "Karten" to 300), "bekannt")
        assertTrue(learns("quarzplumps", "Quark" to -300), "ähnelt nichts")
        assertTrue(learns("quarzplumps"), "gar kein Vorschlag")
        assertTrue(learns("gehts", "geht" to 400), "Umgangssprache")
        assertTrue(learns("gartenparty", "Garten Party" to 300), "nur in zwei Wörtern")
        assertTrue(learns("gsrten", "Gsrtens" to 300, from = Dictionary.TYPE_USER_HISTORY), "nur Gelerntes")
        Typos.leave(context, "gsrten")
        assertTrue(learns("gsrten", "Garten" to 400), "eine Verbesserung wurde zurückgenommen")
        assertFalse(LearnedTypos.isFixed(context, "gsrten", "Garten"))
    }

    @Test fun nur_ein_aehnliches_Wort_ist_eine_Verbesserung() {
        assertTrue(LearnedTypos.isFixed(context, "nru", "nur"))
        assertFalse(LearnedTypos.isFixed(context, "montag", "zahnarzt"), "ein anderer Gedanke")
        assertFalse(LearnedTypos.isFixed(context, "garten", "Garten"), "nur groß")
    }
}
