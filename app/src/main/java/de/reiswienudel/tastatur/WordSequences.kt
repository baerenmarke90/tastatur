// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.Log
import java.io.DataInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.pow

/**
 * How likely a word is after the two words before it. The dictionary comes from newspapers and hardly knows what follows what, so this is counted in everyday sentences:
 * the German ones of Tatoeba (CC BY 2.0 FR), by tools/autokorrektur/folgen.py. Its comment explains the file. There are no sentences in it.
 * tools/autokorrektur/Folgen.java calculates in the same way.
 */
class WordSequences(input: InputStream) {
    private val total: Int
    private val words: Array<String>
    private val counts: IntArray
    private val followed: IntArray
    private val pairs: IntArray
    private val pairCounts: ByteArray
    private val triplePairs: IntArray
    private val tripleWords: ShortArray
    private val tripleCounts: ByteArray
    private val letters: ByteArray

    init {
        DataInputStream(input.buffered(1 shl 16)).use {
            fun ints(size: Int): IntArray {
                val bytes = ByteArray(size * 4).also(it::readFully)
                return IntArray(size).also(java.nio.ByteBuffer.wrap(bytes).asIntBuffer()::get)
            }
            require(it.readInt() == MAGIC)
            total = it.readInt()
            words = Array(it.readInt()) { _ -> String(ByteArray(it.readUnsignedByte()).also(it::readFully)) }
            counts = ints(words.size)
            followed = ints(words.size)
            pairs = ints(it.readInt())
            pairCounts = ByteArray(pairs.size).also(it::readFully)
            triplePairs = ints(it.readInt())
            tripleWords = ShortArray(triplePairs.size).also(java.nio.ByteBuffer.wrap(ByteArray(triplePairs.size * 2).also(it::readFully)).asShortBuffer()::get)
            tripleCounts = ByteArray(triplePairs.size).also(it::readFully)
            letters = ByteArray(LETTERS * LETTERS).also(it::readFully)
        }
    }

    /** What follows a word or two: how often anything does, and how many different words. */
    private class Followers(val all: Double, val different: Double)
    private val afterOne = ConcurrentHashMap<Int, Followers>()
    private val afterTwo = ConcurrentHashMap<Int, Followers>()

    /** What is too rare to be in the file was there once each. */
    private fun followers(counts: ByteArray, from: Int, to: Int, all: Double): Followers {
        var known = 0.0
        for (i in from..<to) known += POWERS[counts[i].toInt() and 0xff]
        return Followers(max(all, known), to - from + max(0.0, all - known))
    }

    private fun number(word: String): Int = words.binarySearch(word, FIRST_WORD).let { if (it < 0) RARE else it }

    /** The first place where the pair is or would be. */
    private fun findPair(before: Int, word: Int): Int {
        val pair = before shl 16 or word
        var low = 0
        var high = pairs.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (Integer.compareUnsigned(pairs[middle], pair) < 0) low = middle + 1 else high = middle
        }
        return low
    }

    private fun findTriple(pair: Int, word: Int): Int {
        var low = 0
        var high = triplePairs.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (triplePairs[middle] < pair || triplePairs[middle] == pair && (tripleWords[middle].toInt() and 0xffff) < word) low = middle + 1 else high = middle
        }
        return low
    }

    /** The two words before, as numbers in the file. [first] is -1 if there is none. */
    data class Before(val first: Int, val second: Int)

    /** The share of [word] among all words that follow [before]. [frequency] is the one in the dictionary, for words that are not in these sentences, or -1. */
    fun share(word: String, before: Before, frequency: Int): Double {
        val w = number(word)
        var share = ((if (w == RARE) 0 else counts[w]) + ALONE * inDictionary(frequency)) / (total + ALONE)
        val (a, b) = before
        val one = afterOne.getOrPut(b) { followers(pairCounts, findPair(b, 0), if (b + 1 == words.size) pairs.size else findPair(b + 1, 0), followed[b].toDouble()) }
        if (one.all > 0) {
            val at = findPair(b, w)
            val count = if (w != RARE && at < pairs.size && pairs[at] == (b shl 16 or w)) POWERS[pairCounts[at].toInt() and 0xff] else 0.0
            share = (count + (one.different + 1) * share) / (one.all + one.different + 1)
        }
        if (a < 0) return share
        val pair = findPair(a, b)
        if (pair == pairs.size || pairs[pair] != (a shl 16 or b)) return share
        val two = afterTwo.getOrPut(pair) { followers(tripleCounts, findTriple(pair, 0), findTriple(pair + 1, 0), POWERS[pairCounts[pair].toInt() and 0xff]) }
        val at = findTriple(pair, w)
        val count = if (w != RARE && at < triplePairs.size && triplePairs[at] == pair && (tripleWords[at].toInt() and 0xffff) == w) POWERS[tripleCounts[at].toInt() and 0xff] else 0.0
        return (count + (two.different + 1) * share) / (two.all + two.different + 1)
    }

    fun contains(word: String) = number(word) != RARE

    /** At the beginning of a sentence every word is in upper case. What counts is how it is written elsewhere. */
    private fun usual(word: String): String {
        val lower = word.replaceFirstChar { it.lowercaseChar() }
        val inLower = number(lower)
        val asIs = number(word)
        return if (inLower != RARE && (asIs == RARE || counts[inLower] > counts[asIs])) lower else word
    }

    fun before(context: NgramContext): Before {
        val all = context.extractPrevWordsContextArray() // the last one is right before the cursor
        if (all.isEmpty()) return Before(-1, if (context.mIsAfterComma) COMMA else RARE)
        fun at(i: Int): Int = all.getOrNull(i)?.let { word ->
            if (word == NgramContext.BEGINNING_OF_SENTENCE_TAG) START else number(if (all.getOrNull(i - 1) == NgramContext.BEGINNING_OF_SENTENCE_TAG) usual(word) else word)
        } ?: -1
        return Before(at(all.lastIndex - 1), at(all.lastIndex))
    }

    /** The context of the word after [word]. */
    fun next(before: Before, word: String) = Before(before.second, number(word))

    /** How much the letters look like a German word, as logarithm. Words that nobody knows are rather names than a mess of letters. */
    fun spelling(word: String): Double {
        var last = WORD_START
        var sum = 0
        for (letter in word) {
            val now = index(letter)
            sum += letters[last * LETTERS + now].toInt() and 0xff
            last = now
        }
        return -(sum + (letters[last * LETTERS + WORD_END].toInt() and 0xff)) / 16.0
    }

    companion object {
        private const val MAGIC = 0x52575032 // "RWP2"
        private const val FOLDER = "word_sequences"
        private const val START = 0
        private const val COMMA = 1
        private const val RARE = 2
        private const val FIRST_WORD = 3
        private const val ALONE = 3_000_000.0
        private const val NOT_IN_DICTIONARY = 1e-9
        private const val LETTERS = 32
        private const val OTHER_LETTER = 29
        private const val WORD_START = 30
        private const val WORD_END = 31
        private val POWERS = DoubleArray(256) { 2.0.pow(it / 12.0) }

        private fun index(letter: Char) = when (letter) { in 'a'..'z' -> letter - 'a'; 'ä' -> 26; 'ö' -> 27; 'ü' -> 28; else -> OTHER_LETTER }
        /** Only words of these letters can be judged. */
        fun isLetter(letter: Char) = letter == 'ß' || index(letter) != OTHER_LETTER

        /** The share of a word with this [frequency] in the dictionary, measured with the sentences of Tatoeba by tools/autokorrektur/Eich.java. */
        internal fun inDictionary(frequency: Int) = if (frequency < 0) NOT_IN_DICTIONARY else 10.0.pow(-8.05 + 0.0272 * frequency - 0.05 * max(0, 20 - frequency))

        private fun Array<String>.binarySearch(word: String, from: Int) = java.util.Arrays.binarySearch(this, from, size, word, BY_BYTES)
        /** The file is sorted by UTF-8, which is the same as by code points. */
        private val BY_BYTES = Comparator<String> { a, b ->
            val i = a.indices.firstOrNull { it >= b.length || a[it] != b[it] } ?: return@Comparator a.length - b.length
            if (i >= b.length) 1 else a.codePointAt(i) - b.codePointAt(i)
        }

        private val loaded = ConcurrentHashMap<String, WordSequences>()
        private val loading = ConcurrentHashMap.newKeySet<String>()

        /** Loads in the background, so that typing never waits for it. */
        @JvmStatic
        fun prepare(context: Context, language: String) {
            if (loaded.containsKey(language) || !loading.add(language)) return
            val assets = context.applicationContext.assets
            ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
                try {
                    if ("$language.bin" in assets.list(FOLDER).orEmpty()) loaded[language] = WordSequences(assets.open("$FOLDER/$language.bin"))
                } catch (e: Exception) {
                    Log.e("WordSequences", "can't load", e)
                } finally {
                    loading -= language
                }
            }
        }

        /** null while it is still loading, or if there is nothing for this language. */
        fun get(language: String): WordSequences? = loaded[language]
    }
}
