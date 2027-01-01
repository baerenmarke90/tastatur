// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.NgramContext.WordInfo
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import helium314.keyboard.latin.utils.NgramContextUtils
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
        assertNull(pairs.upperCaseFor("wetter", null, frequency), "nichts bekannt")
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

    /** Am Satzanfang schreibt die Tastatur den ersten Buchstaben groß, im Wörterbuch stehen diese Wörter nur klein. Bis 0.2.20 wurde so aus „Sie“ immer „Sei“. */
    @Test fun genau_getippte_Woerter_bleiben_auch_am_Satzanfang() {
        val frequency = { word: String -> mapOf("sie" to 214, "sei" to 198, "mach" to 150, "nach" to 222, "na" to 120, "an" to 225)[word] ?: -1 }
        for ((typed, meant, other) in listOf(Triple("Sie", "sie", "sei"), Triple("Mach", "mach", "nach"), Triple("Na", "na", "an"))) for (previous in listOf("^", "glaube")) {
            val all = listOf(meant to 1900, other to 600).mapTo(mutableListOf()) { (word, score) ->
                SuggestedWordInfo(word, "", score * 1000, SuggestedWordInfo.KIND_CORRECTION, Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN), SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
            }
            Certainty.weighPairs(all, pairs, previous, frequency)
            Certainty.dropUnlikely(all, typed, pairs, previous, frequency)
            assertEquals(meant, all.first().mWord, "$typed nach $previous")
        }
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

    @Test fun ein_Nachbarbuchstabe_macht_ein_anderes_Wort() {
        val frequency = { word: String -> mapOf("sollen" to 190, "wollen" to 185, "Garten" to 150, "Karten" to 145)[word] ?: 160 }
        fun meant(previous: String?, typed: String, other: String, fromTyped: Float, fromOther: Float): String? = Certainty.neighborWord(
            listOf(SuggestedWordInfo(other, "", 400_000, SuggestedWordInfo.KIND_CORRECTION, Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN), SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)),
            typed, pairs, previous, frequency) { index, letter -> if (letter == typed[index]) fromTyped * fromTyped else fromOther * fromOther }?.mWord
        assertEquals("bin", meant("ich", "bon", "bin", 0.5f, 0.5f), "an der Grenze")
        assertNull(meant("ich", "bin", "bon", 0.5f, 0.5f), "das getippte passt besser")
        assertNull(meant("wir", "sollen", "wollen", 0.5f, 0.5f), "beides ist üblich")
        assertNull(meant("^", "bon", "bin", 0.5f, 0.5f), "am Satzanfang geht alles")
        assertNull(meant(null, "bon", "bin", 0.5f, 0.5f))
        assertNull(meant("ich", "bohne", "bin", 0.5f, 0.5f), "nicht nur ein Buchstabe")
    }

    @Test fun die_Entfernung_zaehlt_eine_Taste_daneben_halb() {
        assertEquals(0.5f, Certainty.distance("hsrten", "gsrten"))
        assertEquals(1f, Certainty.distance("parten", "garten"))
        assertEquals(1f, Certainty.distance("graten", "garten"))
        assertTrue(Certainty.isNeighbor('n', 'k') && Certainty.isNeighbor('e', 'r') && !Certainty.isNeighbor('q', 'p') && !Certainty.isNeighbor('a', 'a'))
    }

    @Test fun nach_einem_Komma_kommt_eher_dass_als_sass() {
        val frequency = { word: String -> mapOf("saß" to 130, "dass" to 218, "das" to 240)[word] ?: -1 }
        assertTrue(pairs.share("dass", ",", 218) > 1000 * pairs.share("saß", ",", 130))
        val all = listOf("saß" to 1700, "dass" to 620, "das" to 420).mapTo(mutableListOf()) { (word, score) ->
            SuggestedWordInfo(word, "", score * 1000, SuggestedWordInfo.KIND_CORRECTION, Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN), SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        }
        Certainty.dropUnlikely(all, "sass", pairs, ",", frequency)
        assertEquals("dass", all.first().mWord)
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
        val punctuation = SpacingAndPunctuations(ApplicationProvider.getApplicationContext<Context>().resources, false)
        fun before(text: String) = WordPairs.previous(NgramContextUtils.getNgramContextFromNthPreviousWord(text, punctuation, 1))
        assertEquals(",", before("ich weiß, "))
        assertEquals("weiß", before("ich weiß "))
        assertEquals("^", before("Ich weiß. "))
        assertNull(before("Ich sage: "), "nur ein Komma ist ein Komma")
    }

    @Test fun Unbekanntes_schadet_nicht() {
        assertTrue(pairs.more("Quastenflosser", "gibtesnicht", 40) in -3.0..3.0)
        assertTrue(pairs.share("uns", "sehen", 190) > pairs.share("und", "sehen", 250))
    }
}
