// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Which word is meant: one probability made of where the fingers were, how common the word is, and what was written before.
 * The word exactly as typed takes part, too, even if nobody knows it. So there is no list of special cases that could contradict each other.
 * The numbers are measured with tools/autokorrektur/Neu.java, which calculates in the same way.
 */
object Decision {
    /** Where the fingers were. Letters are always in lower case. */
    interface Fingers {
        /** One letter for each touch: the key that was hit. */
        val typed: String
        /** The square of the distance to the middle of the key of [letter], weighed by how far fingers usually spread, or null if there is no such key. */
        fun away(touch: Int, letter: Char): Double?
        /** The same for the space bar, where every place along its length is right. */
        fun awayFromSpace(touch: Int): Double
        /** How often this user hits [hit] instead of [meant], 0 if that is no habit. */
        fun habit(meant: Char, hit: Char): Float = 0f
    }

    /** [share] is how likely the word is here, before looking at the fingers. [isKnown]: somebody has written it before, it is not just put together. */
    class Candidate(val word: String, val share: Double, val isKnown: Boolean = true)

    /** [likely] are the candidates, the best first, each word only once. [winner] is what should be written, null if the typed word stays. [share]: how sure that is, from 0 to 1. */
    class Result(val likely: List<Candidate>, val winner: Candidate?, val share: Double)

    /** How far fingers usually are from the middle of a key, as part of the width of a key and the height of a row. */
    const val SPREAD_X = 0.288
    const val SPREAD_Y = 0.235
    private const val EXTRA = -9.818
    private const val EXTRA_TWICE = -2.528
    /** "dass" is a word itself, so the second "s" was hardly an accident. */
    private const val EXTRA_TWICE_IN_WORD = -5.0
    private const val FORGOTTEN = -4.787
    private const val FORGOTTEN_TWICE = -3.848
    private const val FORGOTTEN_SPACE = -5.089
    private const val SWAPPED = -4.088
    private const val WITHOUT_UMLAUT = -8.045
    private const val MISSED_SPACE = -0.848
    /** The key next to the right one, hit in its middle: that happens more often than any other. */
    private const val NEXT_KEY = -5.893
    /** However far away the finger was, it may have been an accident. */
    private const val ANYWHERE = -13.958
    private const val WEIGHT_OF_WORD = 0.588
    private const val NOBODY_KNOWS = -8.091
    private const val WEIGHT_OF_SPELLING = 0.412
    private const val AS_TYPED = 0.338
    /** From here on the best word is written. Below, several are about as likely. */
    private const val SURE = 0.561
    private const val LONGEST_DIFFERENCE = 4
    private const val LETTERS = "abcdefghijklmnopqrstuvwxyzäöüß"

    /**
     * [spelling] is how much the typed letters look like a word, see [WordSequences.spelling].
     * [caution] is added for what was typed: more than 0 corrects less, less than 0 corrects more.
     */
    internal fun decide(table: Table, candidates: List<Candidate>, spelling: Double, caution: Double = 0.0): Result {
        val typed = table.typed
        val asTyped = typed.indices.sumOf { table.exactly(it, typed[it]) } + NOBODY_KNOWS + WEIGHT_OF_SPELLING * spelling + caution
        val twice = if (candidates.any { it.isKnown && it.word.lowercase() == typed }) EXTRA_TWICE_IN_WORD else EXTRA_TWICE
        val scores = candidates.map { it to fits(table, it.word, twice) + WEIGHT_OF_WORD * ln(it.share) + (if (it.word.lowercase() == typed) AS_TYPED + caution else 0.0) }
            .sortedByDescending { it.second }.distinctBy { it.first.word.lowercase() }
        val (best, score) = scores.firstOrNull() ?: return Result(emptyList(), null, 0.0)
        val top = max(score, asTyped)
        val share = exp(score - top) / (exp(asTyped - top) + scores.sumOf { exp(it.second - top) })
        val isTyped = best.word.lowercase() == typed
        return Result(scores.map { it.first }, best.takeIf { isTyped || score > asTyped && share >= SURE }, if (isTyped || score > asTyped) share else 0.0)
    }

    /** How likely each touch meant each letter, as logarithm. Calculated once for all candidates, as there are many. */
    internal class Table(fingers: Fingers) {
        val typed = fingers.typed
        private val letters = Array(typed.length) { touch -> DoubleArray(LETTERS.length) { finger(fingers, touch, LETTERS[it]) } }
        private val spaces = DoubleArray(typed.length) { max(-fingers.awayFromSpace(it) / 2, ANYWHERE) + MISSED_SPACE }

        fun exactly(touch: Int, letter: Char): Double = LETTERS.indexOf(letter).let { if (it < 0) ANYWHERE else letters[touch][it] }

        fun meant(touch: Int, letter: Char): Double {
            if (letter == ' ') return spaces[touch]
            val plain = when (letter) { 'ä' -> 'a'; 'ö' -> 'o'; 'ü' -> 'u'; else -> return exactly(touch, letter) }
            return max(exactly(touch, letter), exactly(touch, plain) + WITHOUT_UMLAUT)
        }

        private fun finger(fingers: Fingers, touch: Int, letter: Char): Double {
            val hit = typed[touch]
            // it has no key, so nobody gets it by accident
            if (hit == 'ß' || letter == 'ß') return if (hit == letter) 0.0 else ANYWHERE
            val away = fingers.away(touch, letter) ?: return ANYWHERE
            val habit = fingers.habit(letter, hit)
            return max(max(-away / 2, if (Certainty.isNeighbor(hit, letter)) NEXT_KEY else ANYWHERE), if (habit > 0) ln(habit.toDouble()) else ANYWHERE)
        }
    }

    /** How well the fingers fit to [word], as logarithm: the cheapest way to get from one to the other. */
    internal fun fits(table: Table, word: String, twice: Double = EXTRA_TWICE): Double {
        val typed = table.typed
        // most people write "ss" and leave the rest to the keyboard, but it can be chosen by a long press
        val meant = word.lowercase().let { if ('ß' in typed) it else it.replace("ß", "ss") }
        if (abs(typed.length - meant.length) > LONGEST_DIFFERENCE) return -99.0
        var beforeLast = DoubleArray(0)
        var last = DoubleArray(meant.length + 1)
        for (j in 1..meant.length) last[j] = last[j - 1] + forgotten(meant, j - 1)
        for (i in 1..typed.length) {
            val now = DoubleArray(meant.length + 1)
            now[0] = last[0] + EXTRA
            for (j in 1..meant.length) {
                val letter = meant[j - 1]
                var best = last[j] + if (typed[i - 1] == letter) twice else EXTRA
                best = max(best, now[j - 1] + forgotten(meant, j - 1))
                best = max(best, last[j - 1] + table.meant(i - 1, letter))
                if (i > 1 && j > 1 && letter != ' ' && meant[j - 2] != ' ' && letter != meant[j - 2])
                    best = max(best, beforeLast[j - 2] + table.exactly(i - 2, letter) + table.exactly(i - 1, meant[j - 2]) + SWAPPED)
                now[j] = best
            }
            beforeLast = last
            last = now
        }
        return last[meant.length]
    }

    private fun forgotten(meant: String, index: Int) = when {
        meant[index] == ' ' -> FORGOTTEN_SPACE
        index > 0 && meant[index] == meant[index - 1] -> FORGOTTEN_TWICE
        else -> FORGOTTEN
    }
}
