// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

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
        if (first.mScore < SAME_LETTERS_WEIGHED || !first.isFromMain || first.mWord == typed || first.isKindOf(SuggestedWordInfo.KIND_WHITELIST) || !pairs.knows(previous) || isWord(typed, frequency)) return
        fun share(info: SuggestedWordInfo) = pairs.share(info.mWord, previous, frequency(info.mWord))
        val here = share(first)
        if (suggestions.none { it.mScore in GOOD_OTHER_WORD..<SAME_LETTERS_WEIGHED && it.isFromMain && frequency(it.mWord) >= 0 && share(it) > MUCH_MORE * here }) return
        suggestions.removeAll { it.mScore >= SAME_LETTERS_WEIGHED && it.isFromMain && share(it) <= here }
    }

    /** "Sie" at the beginning of a sentence is a word, although the dictionary only has "sie". */
    private fun isWord(typed: String, frequency: (String) -> Int) = frequency(typed) >= 0 || frequency(typed.replaceFirstChar { it.lowercaseChar() }) >= 0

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
        if (first.mScore < CLEAR_SCORE || ' ' in word || distance(typed.lowercase(), word) > typed.length / 2f) return false
        val second = suggestions.firstOrNull {
            val other = it.mWord.lowercase()
            !it.isEmoji && other != word && other != typed.lowercase() && !other.startsWith(word) && !(word.startsWith(other) && word.length - other.length <= 2)
        } ?: return true
        return first.mScore - second.mScore >= CLEAR_LEAD
    }

    private val ROWS = listOf("qwertzuiopü", "asdfghjklöä", "yxcvbnm")
    private fun place(letter: Char): Pair<Float, Int>? {
        val row = ROWS.indexOfFirst { letter in it }
        return if (row < 0) null else (ROWS[row].indexOf(letter).let { if (row == 2) 1.65f + it * 1.1f else it.toFloat() }) to row
    }

    /** Whether the two letters are right next to each other on a German keyboard. */
    internal fun isNeighbor(a: Char, b: Char): Boolean {
        val (x, row) = place(a) ?: return false
        val (otherX, otherRow) = place(b) ?: return false
        return a != b && abs(x - otherX) <= 1.2f && abs(row - otherRow) <= 1
    }

    /** Like [Typos.distance], but the key next to the right one is only half a mistake. */
    internal fun distance(a: String, b: String): Float {
        val d = Array(a.length + 1) { i -> FloatArray(b.length + 1) { j -> if (i == 0) j.toFloat() else if (j == 0) i.toFloat() else 0f } }
        for (i in 1..a.length) for (j in 1..b.length) {
            val wrong = if (a[i - 1] == b[j - 1]) 0f else if (isNeighbor(a[i - 1], b[j - 1])) 0.5f else 1f
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + wrong)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    private const val MIN_MIX_UP_LENGTH = 4
    private const val MIX_UP_SCORE = -150_000
    private const val MIX_UP_WEIGHT = 40_000
    private const val MIX_UP_COST = 0.2f
    /** How often a letter is hit by chance instead of the right one. */
    private const val BY_CHANCE = 0.02f

    /**
     * [typed] is no word and nothing else is sure enough, but this user often hits just these keys instead of the right ones. Then the word that fits to these habits is meant.
     * [share] tells how often the second letter comes instead of the first one, 0 if that is no habit.
     */
    fun mixUp(suggestions: List<SuggestedWordInfo>, typed: String, share: (Char, Char) -> Float): SuggestedWordInfo? {
        val from = typed.lowercase()
        if (from.length < MIN_MIX_UP_LENGTH || !from.all { it.isLetter() }) return null
        class Fit(val info: SuggestedWordInfo, val word: String, val score: Float, val mistakes: Float, val habits: Int)
        val fits = suggestions.filter { !it.isEmoji }.map { info ->
            val word = info.mWord.lowercase()
            if (word == from) return null
            if (' ' in word) Fit(info, word, info.mScore.toFloat(), Float.MAX_VALUE, 0) else habits(from, word, share).let { (mistakes, bonus, habits) ->
                Fit(info, word, info.mScore + MIX_UP_WEIGHT * bonus, mistakes, habits.toInt())
            }
        }.sortedByDescending { it.score }
        val first = fits.firstOrNull() ?: return null
        if (first.score < MIX_UP_SCORE || first.habits == 0 || first.mistakes > from.length / 4f || !first.info.isAppropriateForAutoCorrection
            || !(first.info.isFromMain || first.info.mSourceDict?.mDictType == Dictionary.TYPE_USER_HISTORY)) return null
        val second = fits.firstOrNull { it.word != first.word && !it.word.startsWith(first.word) && !(first.word.startsWith(it.word) && first.word.length - it.word.length <= 2) }
        return first.info.takeIf { second == null || first.score - second.score >= CLEAR_LEAD }
    }

    /** Like [distance], but a habit hardly counts as a mistake. Returns the mistakes, how much more likely the habits make the word, and their number. */
    private fun habits(typed: String, word: String, share: (Char, Char) -> Float): Triple<Float, Float, Float> {
        var above = Array(word.length + 1) { Triple(it.toFloat(), 0f, 0f) }
        for (i in 1..typed.length) {
            val row = Array(word.length + 1) { Triple(i.toFloat(), 0f, 0f) }
            for (j in 1..word.length) {
                val hit = typed[i - 1]
                val meant = word[j - 1]
                val habit = if (hit == meant) 0f else share(meant, hit)
                val wrong = if (hit == meant) 0f else if (habit > 0) MIX_UP_COST else if (isNeighbor(hit, meant)) 0.5f else 1f
                val (other, more, less) = Triple(above[j - 1], above[j], row[j - 1])
                row[j] = if (other.first + wrong <= minOf(more.first, less.first) + 1)
                    Triple(other.first + wrong, other.second + if (habit > 0) ln(habit / BY_CHANCE) else 0f, other.third + if (habit > 0) 1 else 0)
                else if (more.first <= less.first) more.copy(first = more.first + 1) else less.copy(first = less.first + 1)
            }
            above = row
        }
        return above[word.length]
    }

    /** How far the finger usually is from the middle of the key, as part of the key. */
    private const val SPREAD = 0.3f
    private const val MUCH_LIKELIER = 60

    /**
     * [typed] is a word, but so is another one with the key next to it, such as "sollen" and "wollen". The other one is meant if it fits much better to the word before,
     * and the finger was not clearly on the typed key. [away] is the square of the distance of the finger from the middle of the key of a letter, for the letter at an index.
     */
    fun neighborWord(suggestions: List<SuggestedWordInfo>, typed: String, pairs: WordPairs, previous: String?, frequency: (String) -> Int, away: (Int, Char) -> Float?): SuggestedWordInfo? {
        if (previous == "^" || !pairs.knows(previous) || typed.any { !it.isLowerCase() } || frequency(typed) < 0) return null
        // upper and lower case together, this is not about them
        fun share(word: String) = listOf(word.lowercase(), word.lowercase().replaceFirstChar { it.uppercaseChar() }).maxOf { pairs.share(it, previous, frequency(it)) }
        val here = share(typed)
        return suggestions.filter { it.isFromMain && it.mWord.length == typed.length }.mapNotNull { info ->
            val other = info.mWord.lowercase()
            val index = typed.indices.singleOrNull { typed[it] != other[it] } ?: return@mapNotNull null
            val fromTyped = away(index, typed[index]) ?: return@mapNotNull null
            val fromOther = away(index, other[index]) ?: return@mapNotNull null
            info to share(other) / here * exp(-(fromOther - fromTyped) / (2 * SPREAD * SPREAD)).toDouble()
        }.filter { it.second > MUCH_LIKELIER }.maxByOrNull { it.second }?.first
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
