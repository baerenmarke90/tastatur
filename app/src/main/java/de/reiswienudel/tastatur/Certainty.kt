// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import java.util.Locale

/**
 * Better no correction than a wrong one: the typed word only changes if it is clear which word is meant. Everything else is just offered.
 * The numbers are measured with tools/autokorrektur, which has the same rules.
 */
object Certainty {
    /** More is only reached if the letters are the same, apart from upper case, umlauts and "ss" for "ß". */
    private const val SAME_LETTERS = 1_000_000
    /** Words that are common enough to be meant, if only an umlaut or "ß" is missing. "Dießen" is a town, so "diessen" is rather "diesen". */
    private const val SAME_LETTERS_AND_COMMON = 1_620_000
    private const val GOOD_OTHER_WORD = 450_000
    private const val MIN_LEAD = 30_000
    private const val UMLAUT_LOST = 250_000
    private const val UMLAUT_ADDED = 100_000
    private val UMLAUTS = listOf('ä' to 'a', 'ö' to 'o', 'ü' to 'u')

    /** Who types "würfde" means "würde", not "wurde". The dictionary treats both letters as equal, but on a German keyboard each has its own key. */
    fun weighUmlauts(suggestions: MutableList<SuggestedWordInfo>, typed: String, locale: Locale) {
        if (locale.language != "de") return
        val word = typed.lowercase(locale)
        var changed = false
        suggestions.replaceAll { info ->
            val less = if (info.mScore >= SAME_LETTERS) 0 else umlautChange(word, info.mWord.lowercase(locale))
            if (less == 0) info else {
                changed = true
                SuggestedWordInfo(info.mWord, info.mPrevWordsContext, info.mScore - less, info.mKindAndFlags, info.mSourceDict,
                    info.mIndexOfTouchPointOfSecondWord, info.mAutoCommitFirstWordConfidence)
            }
        }
        if (changed) suggestions.sortByDescending { it.mScore }
    }

    private fun umlautChange(typed: String, word: String) = UMLAUTS.maxOf { (umlaut, vowel) ->
        val umlauts = word.count { it == umlaut } - typed.count { it == umlaut }
        val vowels = word.count { it == vowel } - typed.count { it == vowel }
        if (umlauts < 0 && vowels > 0) UMLAUT_LOST else if (umlauts > 0 && vowels < 0) UMLAUT_ADDED else 0
    }

    /** Whether another word fits almost as well as the first one. [suggestions] are without the typed word. */
    fun isGuess(suggestions: List<SuggestedWordInfo>, typed: String): Boolean {
        val first = suggestions.firstOrNull() ?: return false
        if (first.isKindOf(SuggestedWordInfo.KIND_WHITELIST) || first.isKindOf(SuggestedWordInfo.KIND_SHORTCUT) || first.mWord.equals(typed, true)) return false
        val second = suggestions.firstOrNull { !it.mWord.equals(first.mWord, true) && !it.mWord.equals(typed, true) && !it.isEmoji } ?: return false
        return if (first.mScore < SAME_LETTERS) first.mScore - second.mScore < MIN_LEAD
            else first.mScore < SAME_LETTERS_AND_COMMON && second.mScore in GOOD_OTHER_WORD..<SAME_LETTERS
    }
}
