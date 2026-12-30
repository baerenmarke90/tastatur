// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.Suggest
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class EmojiWordsTest {
    private val words = EmojiWords(sequenceOf(
        "🎂\tGeburtstagskuchen\tFest|Geburtstag|Kuchen|Torte", "🍰\tKuchen\tDessert|Torte|süß", "☕\tHeißgetränk\tKaffee|Tasse Tee", "❤️\trotes Herz\tLiebe", "kaputte Zeile",
    ))

    @Test fun beim_Tippen_zaehlen_nur_ganze_Woerter() {
        assertEquals(listOf("🍰", "🎂"), words.forWord("Kuchen"))
        assertEquals(emptyList(), words.forWord("Kuch"))
        assertEquals(emptyList(), words.forWord("Tasse"))
    }

    @Test fun die_echten_Listen_passen() {
        fun list(language: String) = File("src/main/assets/emoji_words/$language.txt").useLines { EmojiWords(it) }
        val german = list("de")
        assertEquals("🎂", german.forWord("Geburtstag").first())
        assertEquals("☕", german.forWord("Kaffee").first())
        assertEquals("🚗", german.forWord("Auto").first())
        assertEquals(emptyList(), german.forWord("nicht"), "Allerweltswörter stören beim Tippen")
        assertEquals("🍕", list("en").forWord("pizza").first())
        val shown = File("src/main/assets/emoji").listFiles()!!.filter { it.name !in listOf("minApi.txt", "EMOTICONS.txt") }.flatMap { it.readText().trim().split("|", "\n") }
            .mapNotNull { it.trim().split(" ").first().takeIf(String::isNotEmpty) }
        assertEquals(emptyList(), shown.filter { german.nameOf(it) == null && it.codePointCount(0, it.length) > 1 })
    }

    @Test fun die_Suche_findet_auch_Anfaenge_und_mehrere_Woerter() {
        assertEquals(listOf("🍰", "🎂"), words.search("kuch"))
        assertEquals(listOf("🎂"), words.search("geburt kuchen"))
        assertEquals(listOf("☕"), words.search("tee"))
        assertEquals(emptyList(), words.search("kuchen auto"))
        assertEquals(emptyList(), words.search(" "))
    }

    @Test fun der_Name_gilt_mit_und_ohne_unsichtbaren_Zusatz() {
        assertEquals("rotes Herz", words.nameOf("❤"))
        assertEquals("rotes Herz", words.nameOf("❤️"))
        assertEquals(null, words.nameOf("🚗"))
    }

    @Test fun das_erste_Emoji_steht_an_dritter_Stelle_und_verdraengt_kein_Wort() {
        val list = listOf("kuchen", "Kuchen", "Küchen", "🎂").map { SuggestedWordInfo(it, "", 0, SuggestedWordInfo.KIND_CORRECTION, Dictionary.DICTIONARY_HARDCODED, 0, 0) }.toMutableList()
        Suggest.addEmojis(listOf("🍰", "🎂", "🧁"), list)
        assertEquals(listOf("kuchen", "Kuchen", "🍰", "Küchen", "🎂", "🧁"), list.map { it.mWord })
    }
}
