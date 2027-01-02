// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.ComposedData
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.common.InputPointers
import helium314.keyboard.latin.dictionary.Dictionary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/** Brings together what [Decision] needs: the suggestions of the dictionaries, the fingers, and the words before. Only for languages with [WordSequences]. */
object Meant {
    /** [isSure]: the first suggestion is what should be written instead of the typed word. [isKnown]: the typed word is one. */
    class Answer(val isSure: Boolean, val isKnown: Boolean)

    /** What the user writes is likely, even if no dictionary knows it. */
    private const val LEARNED = 1e-4
    private const val NAME = 1e-5
    /** "ich turne": the dictionary only has "turnen". Such forms are rarer than the word itself. */
    private const val VERB_FORM = 0.05
    private val LINKS = listOf("", "n", "s", "en", "es", "er", "e")
    private const val COMMON_NOUN = 60
    private const val MIN_FIRST_NOUN = 3
    private const val MIN_SECOND_NOUN = 4
    /** How much more likely two nouns are put together than it would be by chance. */
    private const val COMPOUND = 0.56
    private const val LONGEST = 29
    private const val MIN_TWO_WORDS = 4
    private const val MOST_PLACES = 3
    /** The letters above the space bar. They are hit instead of it with the lower part of the key. */
    private const val ABOVE_SPACE = "cvbnm"
    private const val LOWER_PART = 0.1
    private const val PARTS = 3
    private const val CLEAR = 0.999
    private const val MOST_REMEMBERED = 30
    /** How much a step of the strength of auto-correction counts, from 0 to 1. 0.6 is normal. */
    private const val CAUTION = 8.0
    private const val NORMAL_STRENGTH = 0.6

    /**
     * Sorts [suggestions], the most likely first.
     * [ask] gets suggestions for a part of the word, [words] knows how often words are used.
     * @return null if this can't be judged here, then the order is as before
     */
    fun find(typed: String, pointers: InputPointers, keyboard: Keyboard, context: NgramContext, suggestions: MutableList<SuggestedWordInfo>, locale: Locale, strength: Float,
             words: SecondLanguage.Words, ask: (ComposedData) -> Collection<SuggestedWordInfo>): Answer? {
        val sequences = WordSequences.get(locale.language) ?: return null
        val word = typed.lowercase(locale)
        if (word.isEmpty() || word.length > LONGEST || typed.drop(1).any { !it.isLowerCase() } || !word.all(WordSequences::isLetter)) return null
        if (suggestions.any { it.isKindOf(SuggestedWordInfo.KIND_WHITELIST) || it.isKindOf(SuggestedWordInfo.KIND_SHORTCUT) && !it.isEmoji }) return null
        val frequency = words::frequency
        val fingers = Touches(word, pointers, keyboard)
        val before = sequences.before(context)
        val upper = word.replaceFirstChar { it.uppercaseChar() }

        val infos = LinkedHashMap<String, SuggestedWordInfo?>()
        val shares = HashMap<String, Double>()
        fun add(name: String, share: Double, info: SuggestedWordInfo?) {
            if (infos[name] == null) infos[name] = info
            shares[name] = max(shares[name] ?: 0.0, share)
        }
        for (info in suggestions) if (!info.isEmoji) {
            val type = info.mSourceDict?.mDictType
            val share = if (' ' in info.mWord) shareOfAll(info.mWord, sequences, before, frequency) else sequences.share(info.mWord, before, frequency(info.mWord))
            add(info.mWord, when (type) { Dictionary.TYPE_MAIN -> share; Dictionary.TYPE_USER_HISTORY, Dictionary.TYPE_USER -> max(share, LEARNED); else -> max(share, NAME) }, info)
        }
        var putTogether: String? = null
        val known = listOf(word, upper).filter { frequency(it) >= 0 || sequences.contains(it) }
        known.forEach { add(it, sequences.share(it, before, frequency(it)), null) }
        if (known.isEmpty() && Certainty.isVerbForm(word, locale, words::ofMainLanguage))
            add(word, VERB_FORM * sequences.share(word + if (word.endsWith('e')) "n" else "en", before, frequency(word + if (word.endsWith('e')) "n" else "en")), null)
        if (known.isEmpty() && locale.language == "de") compound(word, words::ofMainLanguage)?.let { add(upper, COMPOUND * it, null); putTogether = upper }

        val table = Decision.Table(fingers)
        fun decide() = Decision.decide(table, shares.map { (name, share) -> Decision.Candidate(name, share, name != putTogether) }, sequences.spelling(word), CAUTION * (NORMAL_STRENGTH - strength))
        var result = decide()
        // this asks the dictionaries several times more, so only if it is not clear anyway
        if (known.isEmpty() && word.length >= MIN_TWO_WORDS && result.share < CLEAR) {
            val more = twoWords(fingers, pointers, before, ask, words)
            more.forEach { add(it, shareOfAll(it, sequences, before, frequency), null) }
            if (more.isNotEmpty()) result = decide()
        }
        val order = result.likely.map { it.word }
        val rest = suggestions.filter { it.isEmoji }
        suggestions.clear()
        order.mapTo(suggestions) { infos[it] ?: SuggestedWordInfo(it, "", 0, SuggestedWordInfo.KIND_CORRECTION or SuggestedWordInfo.KIND_FLAG_APPROPRIATE_FOR_AUTO_CORRECTION,
            Dictionary.DICTIONARY_HARDCODED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE) }
        suggestions += rest
        if (words.isRight(typed)) return Answer(isSure = false, isKnown = true)
        // who wrote it in upper case meant it
        val winner = result.winner?.word?.takeUnless { it == typed || typed[0].isUpperCase() && it.equals(typed, true) }
        return Answer(winner != null, known.isNotEmpty())
    }

    /** "Hexensuppe": German nouns can be put together, with a letter or two in between at most. @return the share of both parts, or null if it is no such word */
    internal fun compound(word: String, frequency: (String) -> Int): Double? {
        fun noun(part: String) = frequency(part.replaceFirstChar { it.uppercaseChar() }).takeIf { it >= COMMON_NOUN }?.let(WordSequences::inDictionary)
        return (MIN_FIRST_NOUN..word.length - MIN_SECOND_NOUN).mapNotNull { at ->
            val second = noun(word.substring(at)) ?: return@mapNotNull null
            val first = word.substring(0, at)
            LINKS.filter { first.endsWith(it) && first.length - it.length >= MIN_FIRST_NOUN }.mapNotNull { noun(first.dropLast(it.length)) }.maxOrNull()?.let { it * second }
        }.maxOrNull()
    }

    private fun shareOfAll(words: String, sequences: WordSequences, before: WordSequences.Before, frequency: (String) -> Int): Double {
        var context = before
        return words.split(' ').fold(1.0) { all, word -> all * sequences.share(word, context, frequency(word)).also { context = sequences.next(context, word) } }
    }

    /** With every letter the beginning of the word is the same again. Only in memory, and only for the last few questions. */
    private val answers = object : LinkedHashMap<List<Any>, List<String>>() {
        override fun removeEldestEntry(eldest: Map.Entry<List<Any>, List<String>>) = size > MOST_REMEMBERED
    }
    private fun remembered(question: List<Any>, answer: () -> List<String>): List<String> {
        synchronized(answers) { answers[question] }?.let { return it }
        return answer().also { synchronized(answers) { answers[question] = it } }
    }

    /** "fürbdiesen": the finger was a bit too high for the space bar. */
    private fun twoWords(fingers: Touches, pointers: InputPointers, before: WordSequences.Before, ask: (ComposedData) -> Collection<SuggestedWordInfo>, words: SecondLanguage.Words): List<String> {
        val word = fingers.typed
        fun parts(from: Int, to: Int): List<String> = remembered(listOf(before, words.isSecond, word.substring(from, to)) + (from..<to).flatMap { listOf(pointers.xCoordinates[it], pointers.yCoordinates[it]) }) {
            val part = word.substring(from, to)
            val found = listOf(part, part.replaceFirstChar { it.uppercaseChar() }).filterTo(LinkedHashSet()) { words.frequency(it) >= 0 }
            if (part.length > 1) ask(ComposedData(InputPointers(part.length).also { new -> for (i in from..<to) new.addPointer(pointers.xCoordinates[i], pointers.yCoordinates[i], 0, 0) }, false, part))
                .filter { ' ' !in it.mWord && !it.isEmoji }.mapTo(found) { it.mWord }
            found.take(PARTS + 1)
        }
        return (1..<word.length - 1).filter { word[it] in ABOVE_SPACE && fingers.isLow(it) }.sortedBy { fingers.awayFromSpace(it) }.take(MOST_PLACES)
            .flatMap { place -> parts(0, place).let { first -> if (first.isEmpty()) first else parts(place + 1, word.length).flatMap { second -> first.map { "$it $second" } } } }
    }

    /** The touches of [typed] on [keyboard]. Where there are none, such as for words that were written before, the middle of the key counts. */
    private class Touches(override val typed: String, private val pointers: InputPointers, private val keyboard: Keyboard) : Decision.Fingers {
        private val habits = MixUps.shares()
        private val valid = pointers.pointerSize == typed.length
        private val space = keyboard.getKey(Constants.CODE_SPACE)
        private val width = keyboard.mMostCommonKeyWidth.coerceAtLeast(1).toDouble()
        private val height = keyboard.mMostCommonKeyHeight.coerceAtLeast(1).toDouble()

        private fun hasPlace(touch: Int) = valid && Constants.isValidCoordinate(pointers.xCoordinates[touch]) && Constants.isValidCoordinate(pointers.yCoordinates[touch])
        /** On a split keyboard some letters are there twice. */
        private val keys: Map<Int, List<Key>> = keyboard.sortedKeys.filter { it.code > 0 }.groupBy { Character.toLowerCase(it.code) }
        private fun key(letter: Char, x: Double, y: Double): Key? = keys[letter.code]?.let { if (it.size == 1) it[0] else it.minByOrNull { key -> abs(key.middleX - x) + abs(key.middleY - y) } }
        private val Key.middleX get() = x + this.width / 2.0
        private val Key.middleY get() = y + this.height / 2.0

        private val places = typed.indices.map { i ->
            if (hasPlace(i)) pointers.xCoordinates[i].toDouble() to pointers.yCoordinates[i].toDouble()
            else key(typed[i], 0.0, 0.0)?.let { it.middleX to it.middleY + DOWN * height }
        }

        /** The finger was on another key, so the letter was picked from those that appear by a long press. That is no accident. */
        private val picked = typed.indices.map { i ->
            places[i]?.let { (x, y) -> key(typed[i], x, y)?.let { abs(it.middleX - x) > PICKED * width || abs(it.middleY - y) > PICKED * height } } != false
        }

        override fun away(touch: Int, letter: Char): Double? {
            if (picked[touch]) return if (typed[touch] == letter) 0.0 else null
            val (x, y) = places[touch] ?: return null
            val key = key(letter, x, y) ?: return null
            return square((x - key.middleX) / width / Decision.SPREAD_X) + square(((y - key.middleY) / height - DOWN) / Decision.SPREAD_Y)
        }

        override fun awayFromSpace(touch: Int): Double {
            val (x, y) = places[touch]?.takeUnless { picked[touch] } ?: return FAR
            val key = space ?: return FAR
            val beside = max(0.0, max(key.x - x, x - key.x - key.width))
            return square(beside / width / Decision.SPREAD_X) + square(((y - key.middleY) / height - DOWN) / Decision.SPREAD_Y)
        }

        fun isLow(touch: Int): Boolean = places[touch]?.let { (x, y) -> key(typed[touch], x, y)?.let { (y - it.middleY) / height > LOWER_PART } } == true

        override fun habit(meant: Char, hit: Char) = if (meant == hit) 0f else habits?.invoke(meant, hit) ?: 0f

        private fun square(x: Double) = x * x
    }

    /** Fingers usually hit a bit below the middle. */
    private const val DOWN = 0.03
    private const val FAR = 100.0
    /** Further from the middle than any finger that hit this key. */
    private const val PICKED = 1.3
}
