// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.Log
import java.io.DataInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.log10
import kotlin.math.pow

/**
 * How often words are used in everyday sentences, and how often one word follows another. The dictionary comes from newspapers and knows few pairs, not even "das Wetter".
 * The numbers are counted by tools/autokorrektur/paare.py from the German sentences of Tatoeba (CC BY 2.0 FR), its comment explains the file. There are no sentences in it.
 * The weights are measured with tools/autokorrektur/Saetze.java, which calculates in the same way.
 */
class WordPairs(input: InputStream) {
    private class Names(input: DataInputStream) {
        private val names = Array(input.readInt()) { String(ByteArray(input.readUnsignedByte()).also(input::readFully)) }
        val counts = IntArray(names.size) { input.readInt() }
        fun find(name: String) = names.binarySearch(name)
    }

    private val total: Int
    private val words: Names
    private val before: Names
    private val pairs: IntArray
    private val counts: ByteArray

    init {
        DataInputStream(input.buffered(1 shl 16)).use {
            require(it.readInt() == MAGIC)
            total = it.readInt()
            words = Names(it)
            before = Names(it)
            pairs = IntArray(it.readInt()) { _ -> it.readInt() }
            counts = ByteArray(pairs.size).also(it::readFully)
        }
    }

    private fun count(before: Int, word: Int): Double {
        val pair = before shl 16 or word
        var low = 0
        var high = pairs.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val order = Integer.compareUnsigned(pairs[middle], pair)
            if (order == 0) return 2.0.pow((counts[middle].toInt() and 0xff) / 12.0)
            if (order < 0) low = middle + 1 else high = middle - 1
        }
        return 0.0
    }

    /** The share of [word] among all words that follow [previous], see [previous]. [frequency] is the one in the dictionary, for words that are not in these sentences. */
    fun share(word: String, previous: String?, frequency: Int): Double {
        val w = words.find(word)
        val alone = ((if (w < 0) 0 else words.counts[w]) + ALONE * inDictionary(frequency)) / (total + ALONE)
        val b = if (previous == null) -1 else before.find(previous)
        if (b < 0) return alone
        return ((if (w < 0) 0.0 else count(b, w)) + UNKNOWN * alone) / (before.counts[b] + UNKNOWN)
    }

    fun knows(previous: String?) = previous != null && before.find(previous) >= 0

    /** How much more likely [word] is here than the dictionary thinks, in powers of ten. Without a known word before it counts half. Two words at once are not in the dictionary. */
    fun more(word: String, previous: String?, frequency: Int): Double {
        if (frequency < 0) return 0.0
        val more = log10(share(word, previous, frequency) / inDictionary(frequency)).coerceIn(-MOST, MOST)
        return if (knows(previous)) more else more / 2
    }

    /** "das wetter" is rather "das Wetter". @return the word in upper case, or null if lower case is right or possible */
    fun upperCaseFor(typed: String, previous: String?, frequency: (String) -> Int): String? {
        if (previous == null || previous == START || typed.length < 2 || typed.any { !it.isLowerCase() }) return null
        val lower = frequency(typed)
        if (lower < 0) return null // the dictionary only has it in upper case, then it is corrected anyway
        val word = typed.replaceFirstChar { it.uppercaseChar() }
        val upper = frequency(word)
        // the dictionary does not know everything, such as "Hause"
        return if ((upper >= 0 || words.find(word) >= 0) && share(word, previous, upper) > CLEARLY * share(typed, previous, lower)) word else null
    }

    companion object {
        private const val MAGIC = 0x52575031 // "RWP1"
        private const val FOLDER = "word_pairs"
        private const val START = "^"
        private const val COMMA = ","
        private const val ALONE = 200_000.0
        private const val UNKNOWN = 10.0
        private const val MOST = 3.0
        private const val CLEARLY = 2.0
        /** What the scores of the suggestions gain when a word is ten times more likely. */
        const val WEIGHT = 50_000

        /** In the dictionary each step of [frequency] is 15 % more. The most common words have 250 and make up about 3 % of all words. */
        private fun inDictionary(frequency: Int) = 0.03 * 10.0.pow(0.0607 * (frequency.coerceAtLeast(0) - 250))

        /** The word before, in the way it is written in the file, or null if there is none. A comma counts as one. */
        fun previous(context: NgramContext): String? =
            context.extractPrevWordsContextArray().lastOrNull()?.let { if (it == NgramContext.BEGINNING_OF_SENTENCE_TAG) START else it.lowercase() } ?: if (context.mIsAfterComma) COMMA else null

        private val loaded = ConcurrentHashMap<String, WordPairs>()
        private val loading = ConcurrentHashMap.newKeySet<String>()

        /** Loads in the background, so that typing never waits for it. */
        @JvmStatic
        fun prepare(context: Context, language: String) {
            if (loaded.containsKey(language) || !loading.add(language)) return
            val assets = context.applicationContext.assets
            ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
                try {
                    if ("$language.bin" in assets.list(FOLDER).orEmpty()) loaded[language] = WordPairs(assets.open("$FOLDER/$language.bin"))
                } catch (e: Exception) {
                    Log.e("WordPairs", "can't load pairs", e)
                } finally {
                    loading -= language
                }
            }
        }

        /** null while it is still loading, or if there are no pairs for this language. */
        fun get(language: String): WordPairs? = loaded[language]
    }
}
