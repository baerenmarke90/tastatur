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
import kotlin.test.assertEquals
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
