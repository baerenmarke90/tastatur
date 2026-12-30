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

    private val frequencies = mapOf("UN" to 111, "USB" to 96, "und" to 250, "uns" to 190, "Uhr" to 189, "Ur" to 64, "Bus" to 140, "bis" to 205, "müde" to 115, "Mode" to 125)
    private fun left(typed: String, vararg all: Pair<String, Int>, from: String = Dictionary.TYPE_MAIN) = all.mapTo(mutableListOf()) { (word, score) ->
        SuggestedWordInfo(word, "", score * 1000, SuggestedWordInfo.KIND_CORRECTION, Dictionary.PhonyDictionary(from), SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
    }.also { Certainty.dropExotic(it, typed) { word -> frequencies[word] ?: -1 } }.map { it.mWord }

    @Test fun ein_seltenes_Kuerzel_verdraengt_kein_haeufiges_Wort() {
        assertEquals(listOf("und", "uns"), left("un", "UN" to 1606, "und" to 567, "uns" to 381))
        assertEquals(listOf("Uhr"), left("ur", "Ur" to 1460, "Uhr" to 429))
        assertEquals(listOf("USB", "uns"), left("usb", "USB" to 1600, "uns" to 500), "bekannt genug")
        assertEquals(listOf("UN", "und"), left("UN", "UN" to 1606, "und" to 567), "groß getippt ist es gemeint")
        assertEquals(listOf("Bus", "bis"), left("bus", "Bus" to 1700, "bis" to 500), "häufig genug")
        assertEquals(listOf("müde", "Mode"), left("mude", "müde" to 1600, "Mode" to 400), "nichts Häufiges in der Nähe")
        assertEquals(listOf("UN", "und"), left("un", "UN" to 1606, "und" to 567, from = Dictionary.TYPE_USER_HISTORY), "selbst gelernt")
    }

    @Test fun ein_grosser_Vorsprung_ist_eindeutig() {
        fun clear(typed: String, vararg all: Pair<String, Int>, from: String = Dictionary.TYPE_MAIN) = Certainty.isClear(all.map { (word, score) ->
            SuggestedWordInfo(word, "", score * 1000, SuggestedWordInfo.KIND_CORRECTION or SuggestedWordInfo.KIND_FLAG_APPROPRIATE_FOR_AUTO_CORRECTION, Dictionary.PhonyDictionary(from),
                SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        }, typed)
        assertTrue(clear("gwsrern", "gestern" to 210, "Western" to 40))
        assertTrue(clear("gwsrern", "gestern" to 210), "nichts anderes in Sicht")
        assertTrue(clear("schnwk", "schnell" to 190, "schnelle" to 150, "schmal" to 10), "nur eine andere Form")
        assertFalse(clear("gwsrern", "gestern" to 210, "Western" to 140))
        assertFalse(clear("gw", "gern" to 210), "zu kurz")
        assertFalse(clear("gwsrern", "gestern" to -150), "passt alles nicht")
        assertFalse(clear("qpm", "Öl" to 210), "Buchstabensalat")
        assertTrue(clear("hstrrm", "Garten" to 210), "überall nur eine Taste daneben")
        assertFalse(clear("tortillachips", "Tortilla Chips" to 210), "aus einem Wort werden nie zwei")
        assertFalse(clear("gwsrern", "Gestern" to 210, from = Dictionary.TYPE_CONTACTS), "ein Name aus den Kontakten")
    }

    @Test fun vertauschte_Buchstaben_zaehlen_mehr() {
        fun first(typed: String, vararg all: Pair<String, Int>) = words(*all).also { Certainty.preferSwapped(it, typed, Locale.GERMANY) }.first().mWord
        assertEquals("uns", first("usn", "und" to 563, "uns" to 503))
        assertEquals("sich", first("idch", "sich" to 531, "dich" to 411), "zu weit weg")
        assertTrue(Certainty.isSwapped("nihct", "nicht"))
        listOf("nicht" to "nicht", "nich" to "nicht", "hcint" to "nicht", "nocht" to "nicht").forEach { (a, b) -> assertFalse(Certainty.isSwapped(a, b), a) }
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
