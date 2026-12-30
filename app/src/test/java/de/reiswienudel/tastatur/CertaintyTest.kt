// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Lieber keine Verbesserung als eine falsche. Die Punkte sind die echten aus tools/autokorrektur. */
@RunWith(RobolectricTestRunner::class)
class CertaintyTest {
    private fun words(vararg words: Pair<String, Int>, kind: Int = SuggestedWordInfo.KIND_CORRECTION) = words.mapTo(mutableListOf()) { (word, score) ->
        SuggestedWordInfo(word, "", score * 1000, kind, Dictionary.DICTIONARY_USER_TYPED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
    }
    private fun sorted(typed: String, vararg all: Pair<String, Int>, locale: Locale = Locale.GERMANY) = words(*all).also { Certainty.weighUmlauts(it, typed, locale) }.map { it.mWord }

    @Test fun ein_getippter_Umlaut_zaehlt() {
        assertEquals("würde", sorted("würfde", "wurde" to 450, "würde" to 379).first())
        assertEquals("länger", sorted("läger", "Lager" to 523, "länger" to 293).first())
        assertEquals("offen", sorted("offekn", "öffnen" to 335, "offen" to 254).first())
        assertEquals("Spiel", sorted("süiel", "Spiel" to 460, "viel" to 300).first(), "ü liegt neben p, da ging keiner verloren")
        assertEquals("müde", sorted("mude", "müde" to 1600, "Mode" to 400).first(), "nur der Umlaut fehlt")
        assertEquals("wurde", sorted("würfde", "wurde" to 450, "würde" to 379, locale = Locale.US).first())
    }

    @Test fun fast_gleichauf_ist_geraten() {
        assertTrue(Certainty.isGuess(words("Fahrt" to 361, "fährt" to 355), "fhrt"))
        assertFalse(Certainty.isGuess(words("nicht" to 553, "nichts" to 113), "nihct"))
        assertFalse(Certainty.isGuess(words("Mode" to 361, "mode" to 355, "Made" to 200), "mdoe"), "nur anders geschrieben")
        assertFalse(Certainty.isGuess(words("groß" to 1796, "große" to 448), "gross"))
        assertTrue(Certainty.isGuess(words("Dießen" to 1579, "diesen" to 563), "diessen"))
        assertFalse(Certainty.isGuess(words("nicht" to 553), "nihct"))
        assertFalse(Certainty.isGuess(words(), "nihct"))
        assertFalse(Certainty.isGuess(words("für" to 361, "fast" to 355, kind = SuggestedWordInfo.KIND_WHITELIST), "fr"), "vom Wörterbuch so gewollt")
    }
}
