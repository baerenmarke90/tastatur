// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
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
    /** What is left of [SAME_LETTERS] at least after [weighPairs]. */
    private const val SAME_LETTERS_WEIGHED = 850_000
    private const val MUCH_MORE = 1000
    private const val CLEAR_LEAD = 100_000
    /** Below this nothing fits, even the best is only guessed. */
    private const val CLEAR_SCORE = -100_000
    private const val MIN_CLEAR_LENGTH = 3
    private const val UMLAUT_LOST = 250_000
    private const val UMLAUT_ADDED = 100_000
    private const val SWAPPED = 80_000
    /** Up to here a short word is so rare that it is only meant if it is typed exactly like that: "Ur", "Kien", "mA". */
    private const val RARE = 115
    private const val COMMON = 165
    /** Rare in newspapers, but everybody writes them. */
    private val WELL_KNOWN = setOf("usb", "pdf", "url", "gps", "sms", "faq", "dvd")
    private const val SHORT = 4
    private const val CLOSE = 200_000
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
                info.withScore(info.mScore - less)
            }
        }
        if (changed) suggestions.sortByDescending { it.mScore }
    }

    /**
     * "un" is rather "und" or "uns" than "UN", and "ma" is "mal", not "mA". The dictionary prefers these rare words because their letters are the same.
     * [frequency] is that of the main dictionary, from 0 to 255.
     */
    fun dropExotic(suggestions: MutableList<SuggestedWordInfo>, typed: String, frequency: (String) -> Int) {
        val first = suggestions.firstOrNull() ?: return
        if (typed in WELL_KNOWN || typed.length > SHORT || typed.any { !it.isLowerCase() } || !first.isExotic(typed, frequency) || suggestions.any { it.mWord == typed }) return
        if (suggestions.none { it.mScore in CLOSE..<SAME_LETTERS && it.isFromMain && frequency(it.mWord) >= COMMON }) return
        suggestions.removeAll { it.isExotic(typed, frequency) }
    }
    private fun SuggestedWordInfo.isExotic(typed: String, frequency: (String) -> Int) =
        mScore >= SAME_LETTERS && mWord != typed && isFromMain && !isKindOf(SuggestedWordInfo.KIND_WHITELIST) && frequency(mWord) <= RARE
    private val SuggestedWordInfo.isFromMain get() = mSourceDict?.mDictType == Dictionary.TYPE_MAIN

    /** What fits to the word before and to everyday language counts more. Learned words and names keep their scores, they have their own. */
    fun weighPairs(suggestions: MutableList<SuggestedWordInfo>, pairs: WordPairs, previous: String?, frequency: (String) -> Int) {
        suggestions.replaceAll { info ->
            if (!info.isFromMain || info.isKindOf(SuggestedWordInfo.KIND_WHITELIST)) info
            else info.withScore(info.mScore + (WordPairs.WEIGHT * pairs.more(info.mWord, previous, frequency(info.mWord))).toInt())
        }
        suggestions.sortByDescending { it.mScore }
    }

    /**
     * "nicht Mohr" is hardly ever written, "nicht mehr" all the time. The dictionary prefers the first one for "mohr", because the letters are the same.
     * So it goes if another word that fits well is much more common after the word before.
     */
    fun dropUnlikely(suggestions: MutableList<SuggestedWordInfo>, typed: String, pairs: WordPairs, previous: String?, frequency: (String) -> Int) {
        val first = suggestions.firstOrNull() ?: return
        if (first.mScore < SAME_LETTERS_WEIGHED || !first.isFromMain || first.mWord == typed || first.isKindOf(SuggestedWordInfo.KIND_WHITELIST) || !pairs.knows(previous) || frequency(typed) >= 0) return
        fun share(info: SuggestedWordInfo) = pairs.share(info.mWord, previous, frequency(info.mWord))
        val here = share(first)
        if (suggestions.none { it.mScore in GOOD_OTHER_WORD..<SAME_LETTERS_WEIGHED && it.isFromMain && frequency(it.mWord) >= 0 && share(it) > MUCH_MORE * here }) return
        suggestions.removeAll { it.mScore >= SAME_LETTERS_WEIGHED && it.isFromMain && share(it) <= here }
    }

    /** "ich turne", "ich turn": the dictionary only has "turnen", but these are right, too. */
    fun isVerbForm(typed: String, locale: Locale, frequency: (String) -> Int): Boolean {
        if (locale.language != "de" || typed.length < SHORT || typed.drop(1).any { !it.isLowerCase() }) return false
        val word = typed.lowercase(locale)
        return frequency(word) < 0 && frequency(word.replaceFirstChar { it.uppercaseChar() }) < 0 && frequency(word + if (word.endsWith('e')) "n" else "en") >= 0
    }

    /** Two letters next to each other are swapped, everything else is the same. */
    internal fun isSwapped(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        val i = a.indices.firstOrNull { a[it] != b[it] } ?: return false
        return i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2)
    }

    /** Swapped letters are typical for fast typing, so "usn" is rather "uns" than "und". */
    fun preferSwapped(suggestions: MutableList<SuggestedWordInfo>, typed: String, locale: Locale) {
        val word = typed.lowercase(locale)
        var changed = false
        suggestions.replaceAll { info ->
            if (info.mScore >= SAME_LETTERS || !isSwapped(word, info.mWord.lowercase(locale))) info else {
                changed = true
                info.withScore(info.mScore + SWAPPED)
            }
        }
        if (changed) suggestions.sortByDescending { it.mScore }
    }

    private fun SuggestedWordInfo.withScore(score: Int) =
        SuggestedWordInfo(mWord, mPrevWordsContext, score, mKindAndFlags, mSourceDict, mIndexOfTouchPointOfSecondWord, mAutoCommitFirstWordConfidence)

    private fun umlautChange(typed: String, word: String) = UMLAUTS.maxOf { (umlaut, vowel) ->
        val umlauts = word.count { it == umlaut } - typed.count { it == umlaut }
        val vowels = word.count { it == vowel } - typed.count { it == vowel }
        if (umlauts < 0 && vowels > 0) UMLAUT_LOST else if (umlauts > 0 && vowels < 0) UMLAUT_ADDED else 0
    }

    /**
     * The typed word is none, and one suggestion is far ahead of all others. Then it is meant, even if up to half of the letters are wrong.
     * It never becomes two words that way, or "spotify" would be "Spot fix".
     * Other forms of the same word don't count as others.
     */
    fun isClear(suggestions: List<SuggestedWordInfo>, typed: String): Boolean {
        val first = suggestions.firstOrNull() ?: return false
        if (typed.length < MIN_CLEAR_LENGTH || !first.isAppropriateForAutoCorrection || first.isEmoji || !(first.isFromMain || first.mSourceDict?.mDictType == Dictionary.TYPE_USER_HISTORY)) return false
        val word = first.mWord.lowercase()
        if (first.mScore < CLEAR_SCORE || ' ' in word || Typos.distance(typed.lowercase(), word) > (typed.length + 1) / 2) return false
        val second = suggestions.firstOrNull {
            val other = it.mWord.lowercase()
            !it.isEmoji && other != word && other != typed.lowercase() && !other.startsWith(word) && !(word.startsWith(other) && word.length - other.length <= 2)
        } ?: return true
        return first.mScore - second.mScore >= CLEAR_LEAD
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
