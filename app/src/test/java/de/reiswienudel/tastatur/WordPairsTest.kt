// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.NgramContext.WordInfo
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Das Wort davor entscheidet mit. Geprüft mit den echten Häufigkeiten, die Zahlen des Wörterbuchs stehen hier von Hand. */
@RunWith(RobolectricTestRunner::class)
class WordPairsTest {
    private val pairs = WordPairs(File("src/main/assets/word_pairs/de.bin").inputStream())
    private val dictionary = mapOf("Wetter" to 142, "wetter" to 59, "hause" to 50, "Dank" to 145, "dank" to 141, "Essen" to 149, "essen" to 129, "mir" to 173, "nur" to 207, "mit" to 232,
        "sie" to 214, "Sie" to 214, "gut" to 170, "Gut" to 120, "uns" to 190, "und" to 250)
    private val frequency = { word: String -> dictionary[word] ?: -1 }

    @Test fun Hauptwoerter_nach_dem_passenden_Wort_gross() {
        assertEquals("Wetter", pairs.upperCaseFor("wetter", "das", frequency))
        assertEquals("Hause", pairs.upperCaseFor("hause", "nach", frequency), "steht so nicht im Wörterbuch")
        assertEquals("Dank", pairs.upperCaseFor("dank", "vielen", frequency))
        assertEquals("Essen", pairs.upperCaseFor("essen", "das", frequency))
    }

    @Test fun was_klein_stimmt_bleibt_klein() {
        assertNull(pairs.upperCaseFor("essen", "gehen", frequency))
        assertNull(pairs.upperCaseFor("gut", "sehr", frequency))
        assertNull(pairs.upperCaseFor("sie", "dass", frequency))
        assertNull(pairs.upperCaseFor("wetter", null, frequency), "nach einem Komma weiß man nichts")
        assertNull(pairs.upperCaseFor("wetter", "^", frequency), "am Satzanfang schreibt die Tastatur sowieso groß")
        assertNull(pairs.upperCaseFor("Wetter", "das", frequency))
        assertNull(pairs.upperCaseFor("haus", "das", frequency), "kein kleines Wort, das übernimmt die Autokorrektur")
    }

    @Test fun das_Wort_davor_zaehlt_bei_den_Vorschlaegen() {
        fun first(previous: String, vararg all: Pair<String, Int>, from: String = Dictionary.TYPE_MAIN) = all.mapTo(mutableListOf()) { (word, score) ->
            SuggestedWordInfo(word, "", score * 1000, SuggestedWordInfo.KIND_CORRECTION, Dictionary.PhonyDictionary(from), SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        }.also { Certainty.weighPairs(it, pairs, previous, frequency) }.first().mWord
        assertEquals("mir", first("sag", "nur" to 450, "mir" to 400))
        assertEquals("nur", first("sag", "nur" to 450, "mir" to 400, from = Dictionary.TYPE_USER_HISTORY), "Gelerntes hat seine eigenen Punkte")
    }

    @Test fun Abwegiges_macht_dem_Ueblichen_Platz() {
        val frequency = { word: String -> mapOf("Mohr" to 87, "mehr" to 205, "Dank" to 145, "dann" to 195)[word] ?: -1 }
        fun left(previous: String?, typed: String, vararg all: Pair<String, Int>) = all.mapTo(mutableListOf()) { (word, score) ->
            SuggestedWordInfo(word, "", score * 1000, SuggestedWordInfo.KIND_CORRECTION, Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN), SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        }.also { Certainty.dropUnlikely(it, typed, pairs, previous, frequency) }.map { it.mWord }
        assertEquals(listOf("mehr"), left("nicht", "mohr", "Mohr" to 1550, "mehr" to 600))
        assertEquals(listOf("Mohr", "mehr"), left(null, "mohr", "Mohr" to 1550, "mehr" to 600), "ohne Wort davor")
        assertEquals(listOf("Mohr", "mehr"), left("nicht", "Mohr", "Mohr" to 1550, "mehr" to 600), "genau so getippt")
        assertEquals(listOf("Dank", "dann"), left("vielen", "dankk", "Dank" to 1700, "dann" to 600), "das ist üblich")
    }

    @Test fun Verbformen_die_im_Woerterbuch_fehlen_bleiben() {
        val frequency = { word: String -> mapOf("turnen" to 90, "Ernte" to 100, "ernten" to 90, "malen" to 110, "male" to 80)[word] ?: -1 }
        listOf("turne", "Turne", "turn").forEach { assertTrue(Certainty.isVerbForm(it, Locale.GERMANY, frequency), it) }
        listOf("ernte" to "ein Hauptwort", "male" to "steht im Wörterbuch", "turnr" to "vertippt", "tur" to "zu kurz").forEach { (word, why) -> assertFalse(Certainty.isVerbForm(word, Locale.GERMANY, frequency), why) }
        assertFalse(Certainty.isVerbForm("turne", Locale.US, frequency))
    }

    @Test fun das_Wort_davor() {
        assertEquals("ich", WordPairs.previous(NgramContext(WordInfo("Ich"), WordInfo("weil"))))
        assertEquals("^", WordPairs.previous(NgramContext.BEGINNING_OF_SENTENCE))
        assertNull(WordPairs.previous(NgramContext.EMPTY_PREV_WORDS_INFO))
    }

    @Test fun Unbekanntes_schadet_nicht() {
        assertTrue(pairs.more("Quastenflosser", "gibtesnicht", 40) in -3.0..3.0)
        assertTrue(pairs.share("uns", "sehen", 190) > pairs.share("und", "sehen", 250))
    }
}
