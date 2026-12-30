// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.InputPointers
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.dictionary.ExpandableBinaryDictionary
import helium314.keyboard.latin.utils.Log
import tribixbite.cleverkeys.swipe.OnnxCtcEmissionModel
import tribixbite.cleverkeys.swipe.ctc.CtcAlternateForm
import tribixbite.cleverkeys.swipe.ctc.CtcBeamDecoder
import tribixbite.cleverkeys.swipe.ctc.CtcCandidate
import tribixbite.cleverkeys.swipe.ctc.CtcFeaturizer
import tribixbite.cleverkeys.swipe.ctc.CtcLayout
import tribixbite.cleverkeys.swipe.ctc.CtcLexiconTrie
import tribixbite.cleverkeys.swipe.ctc.CtcScoringParams
import tribixbite.cleverkeys.swipe.ctc.CtcSurfaceForms
import java.io.File
import java.io.IOException
import java.text.Normalizer
import java.util.WeakHashMap
import kotlin.math.hypot
import kotlin.math.ln

/**
 * Erkennt Wörter, die über die Buchstaben gewischt werden. Alles läuft auf dem Gerät, gespeichert wird von der Fingerspur nichts.
 *
 * Ein kleines neuronales Netz aus CleverKeys sagt, wann der Finger über welchem Buchstaben war. Welche Wörter es gibt, kommt aus unseren eigenen Wörterbüchern.
 * Das Netz kennt a bis z: ü wird mit u zusammen gesucht, danach entscheidet, was häufiger ist, und die andere Schreibweise steht in den Vorschlägen.
 */
object Glide {
    private const val MODEL = "models/ctc_swipe_encoder.onnx"
    private const val MAX_WORDS = 80_000
    private const val RESULTS = 8
    private const val VERSION = 1
    private const val KEEP = 90L * 24 * 60 * 60 * 1000 // so lange bleibt der Zwischenspeicher eines Wörterbuchs, das niemand mehr benutzt

    /** Wie viel die Häufigkeit zählt. Zwischen 2 und 5 kommt bei deutschen Testspuren fast dasselbe heraus. */
    private const val FREQUENCY_WEIGHT = 3.0

    /** Eine halbe Taste näher am ö wiegt mehr, als „schon“ häufiger ist als „schön“. */
    private const val UMLAUT_WEIGHT = 4.0

    /** So viel zählt ein eigenes oder gelerntes Wort mindestens, auf der Skala der Wörterbücher (1 bis 255). */
    private const val OWN_FREQUENCY = 150

    val alphabet = CharArray(26) { 'a' + it }
    private val params = CtcScoringParams.tunedV2(topK = RESULTS).copy(lambda = FREQUENCY_WEIGHT)

    private var model: OnnxCtcEmissionModel? = null
    private var broken = false
    private val loading = Any()
    private val main = WeakHashMap<Dictionary, Lexicon>()
    private val own = WeakHashMap<ExpandableBinaryDictionary, Lexicon>()

    /** Lädt Netz und Wörter vorab, sonst dauert das erste gewischte Wort. Nicht auf dem Haupt-Thread aufrufen. */
    fun prepare(context: Context, mainDictionary: Dictionary?, ownDictionaries: List<ExpandableBinaryDictionary>) {
        model(context)
        mainDictionary?.let { lexicon(context, it) }
        ownDictionaries.forEach(::refresh)
    }

    /** Null, solange die Wörter noch nicht geladen sind. Gewartet wird darauf nicht, sonst stünde auch das Tippen still. */
    fun suggest(context: Context, points: InputPointers, keyboard: Keyboard, mainDictionary: Dictionary?, ownDictionaries: List<ExpandableBinaryDictionary>): List<SuggestedWordInfo>? {
        if (mainDictionary == null || points.pointerSize < 2 || keyboard.mId.isSplitLayout) return emptyList() // geteilt liegen die Hälften zu weit auseinander
        val lexicon = ready(mainDictionary) ?: return null
        val board = Board.of(keyboard) ?: return emptyList()
        val n = points.pointerSize
        val found = words(
            context, board,
            DoubleArray(n) { board.x(points.xCoordinates[it].toDouble()) }, DoubleArray(n) { board.y(points.yCoordinates[it].toDouble()) }, DoubleArray(n) { points.times[it].toDouble() },
            listOf(lexicon) + ownDictionaries.mapNotNull { synchronized(own) { own[it] } },
        )
        ownDictionaries.forEach(::refresh) // für das nächste Wort, damit gerade Gelerntes dabei ist
        return found.map {
            SuggestedWordInfo(it.word, "", (it.finalScore * 50_000).toInt().coerceAtLeast(1), SuggestedWordInfo.KIND_CORRECTION, mainDictionary, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        }
    }

    /** Die besten Wörter zur Spur. Die Punkte liegen zwischen 0 und 1 im Rechteck um alle Buchstabentasten, die Zeit zählt in Millisekunden. */
    @Synchronized
    fun words(context: Context, board: Board, x: DoubleArray, y: DoubleArray, time: DoubleArray, lexicons: List<Lexicon>, params: CtcScoringParams = this.params): List<CtcCandidate> {
        val model = model(context) ?: return emptyList()
        val emissions = model.emit(CtcFeaturizer.featurize(x, y, time), board.keys)
        return lexicons.flatMap { CtcSurfaceForms.expand(CtcBeamDecoder.decode(emissions, it.trie, params), it.display, it.others, params.lambda, RESULTS) }
            .let { byUmlaut(it, board, x, y) }
            .sortedByDescending { it.finalScore }.distinctBy { it.word }.take(RESULTS)
    }

    /**
     * Für das Netz sind „schön“ und „schon“ dasselbe. Welches gemeint ist, zeigt sich daran, ob der Finger bis zum ö ging. Verglichen wird nur zwischen
     * solchen Paaren: Wer für „für“ einfach über das u wischt, bekommt es trotzdem.
     */
    internal fun byUmlaut(found: List<CtcCandidate>, board: Board, x: DoubleArray, y: DoubleArray): List<CtcCandidate> =
        found.groupBy { surface(it.word) }.values.flatMap { same ->
            val missed = same.map { board.missed(it.word, x, y) }
            same.mapIndexed { i, word -> word.copy(finalScore = word.finalScore - UMLAUT_WEIGHT * (missed[i] - missed.min())) }
        }

    @Synchronized
    private fun model(context: Context): OnnxCtcEmissionModel? {
        if (model == null && !broken) {
            try {
                val environment = OrtEnvironment.getEnvironment()
                val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) }
                model = OnnxCtcEmissionModel(environment, environment.createSession(context.assets.open(MODEL).use { it.readBytes() }, options))
            } catch (e: Throwable) { // auch, wenn die Bibliothek auf diesem Gerät nicht läuft: Tippen muss weiter gehen
                Log.e("Glide", "swipe typing is not available", e)
                broken = true
            }
        }
        return model
    }

    /** Lädt die Wörter, wenn sie noch nicht da sind. Null, wenn das Wörterbuch währenddessen geschlossen wurde: Mit halben Listen käme nur Unsinn heraus. */
    fun lexicon(context: Context, dictionary: Dictionary): Lexicon? = synchronized(loading) {
        ready(dictionary) ?: best(context, dictionary)?.let { Lexicon(it.asSequence()) }?.also { synchronized(main) { main[dictionary] = it } }
    }

    private fun ready(dictionary: Dictionary) = synchronized(main) { main[dictionary] }

    private fun read(lines: Sequence<String>) = lines.map { it.substringBefore('\t') to it.substringAfter('\t').toInt() }.toList().takeIf { it.isNotEmpty() }

    /**
     * Die häufigsten Wörter. Für die mitgelieferten Wörterbücher liegen sie bei (tools/glide_woerter.py). Ein eigenes ganz durchzusehen dauert lange, darum
     * kommt das Ergebnis danach in den Zwischenspeicher. Dort steht nur, was auch im Wörterbuch steht, nichts Getipptes.
     */
    private fun best(context: Context, dictionary: Dictionary): List<Pair<String, Int>>? {
        val name = dictionary.contentId?.filter(Char::isLetterOrDigit)?.takeIf { it.isNotEmpty() }?.let { "$VERSION-$MAX_WORDS-${it.take(100)}.txt" }
        val folder = File(context.cacheDir, "glide")
        if (name != null) try {
            context.assets.open("glide/$name").bufferedReader().useLines(::read)?.let { return it }
        } catch (_: IOException) {
            // keines von den mitgelieferten
        }
        val file = name?.let { File(folder, it) }
        try {
            if (file?.isFile == true) file.useLines(block = ::read)?.let { return it }
        } catch (_: Exception) { // beschädigt: neu lesen
            file?.delete()
        }
        // Nach Häufigkeit in Fächern, damit nur die häufigsten in den Speicher kommen
        val words = Array(256) { ArrayList<String>() }
        if (!dictionary.forEachWord { word, frequency -> if (frequency in 1..255 && surface(word) != null) words[frequency] += word }) return null
        val best = (255 downTo 1).asSequence().flatMap { frequency -> words[frequency].asSequence().map { it to frequency } }.take(MAX_WORDS).toList()
        if (file != null && best.isNotEmpty()) try {
            folder.mkdirs()
            folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP }?.forEach { it.delete() }
            val part = File(folder, "neu")
            part.bufferedWriter().use { out -> best.forEach { (word, frequency) -> out.append(word).append('\t').append("$frequency\n") } }
            part.renameTo(file)
        } catch (_: IOException) {
            // dann eben beim nächsten Mal wieder
        }
        return best
    }

    private fun refresh(dictionary: ExpandableBinaryDictionary) = dictionary.readAllWords { words ->
        val lexicon = Lexicon(words.asSequence().map { it.mWord to it.mProbabilityInfo.mProbability.coerceIn(OWN_FREQUENCY, 255) })
        synchronized(own) { own[dictionary] = lexicon }
    }

    /** Wie das Wort auf den Tasten a bis z liegt, null, wenn es sich so nicht wischen lässt. */
    fun surface(word: String): String? {
        val letters = StringBuilder(word.length)
        for (c in Normalizer.normalize(word.lowercase().replace("ß", "ss"), Normalizer.Form.NFD)) when {
            c in 'a'..'z' -> letters.append(c)
            c == '\'' || c == '’' || c == '-' || Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit
            else -> return null
        }
        return letters.toString().takeIf { it.isNotEmpty() }
    }

    /** Wörter mit Häufigkeit, so geordnet, dass die Suche sie Buchstabe für Buchstabe durchgehen kann. */
    class Lexicon(words: Sequence<Pair<String, Int>>) {
        val trie = CtcLexiconTrie(alphabet)
        val display = HashMap<String, String>()
        val others = HashMap<String, Array<CtcAlternateForm>>()

        init {
            val forms = HashMap<String, MutableList<Pair<String, Int>>>()
            words.forEach { (word, frequency) ->
                val surface = surface(word) ?: return@forEach
                val same = forms.getOrPut(surface) { ArrayList(1) }
                if (same.none { it.first == word }) same += word to frequency
            }
            forms.forEach { (surface, same) ->
                same.sortByDescending { it.second }
                trie.insert(surface, same[0].second.toDouble())
                if (same[0].first != surface) display[surface] = same[0].first
                if (same.size > 1) others[surface] = Array(same.size - 1) { CtcAlternateForm(same[it + 1].first, ln(same[it + 1].second.toDouble())) }
            }
        }
    }

    /** Wo die Buchstabentasten liegen. */
    class Board(letters: Map<Char, Place>) {
        /** Mitte und halbe Größe einer Taste. */
        class Place(val x: Double, val y: Double, val halfWidth: Double, val halfHeight: Double)

        private val left = letters.values.minOf { it.x - it.halfWidth }
        private val top = letters.values.minOf { it.y - it.halfHeight }
        private val width = letters.values.maxOf { it.x + it.halfWidth } - left
        private val height = letters.values.maxOf { it.y + it.halfHeight } - top
        val keys: CtcFeaturizer.PaddedLayout

        init {
            val main = alphabet.map { letters.getValue(it) }
            // Umlaute haben eigene Tasten, zählen aber zu ihrem Grundbuchstaben
            val extra = letters.filterKeys { it !in 'a'..'z' }.mapNotNull { (letter, place) -> surface("$letter")?.singleOrNull()?.let { alphabet.indexOf(it) to place } }
            keys = CtcFeaturizer.buildPaddedLayout(CtcLayout(
                alphabet, FloatArray(26) { x(main[it].x).toFloat() }, FloatArray(26) { y(main[it].y).toFloat() },
                IntArray(extra.size) { extra[it].first }, FloatArray(extra.size) { x(extra[it].second.x).toFloat() }, FloatArray(extra.size) { y(extra[it].second.y).toFloat() },
            ))
        }

        /** Grundbuchstabe und die Taste des Umlauts dazu, soweit es sie gibt. */
        private val umlauts = letters.filterKeys { it !in 'a'..'z' }.entries.mapNotNull { (letter, place) -> surface("$letter")?.singleOrNull()?.let { Triple(it, letter, place) } }

        /**
         * Wie schlecht die Spur zu den Umlauten im Wort passt. Es zählt nur, ob der Finger bis zur Taste des Umlauts ging: Von w nach ü kommt er
         * immer auch am u vorbei, umgekehrt aber nicht.
         */
        fun missed(word: String, x: DoubleArray, y: DoubleArray): Double {
            val lower = word.lowercase()
            return umlauts.sumOf { (base, umlaut, key) ->
                val has = umlaut in lower
                if (!has && base !in lower) return@sumOf 0.0
                val away = x.indices.minOf { hypot((x[it] - x(key.x)) * width / (2 * key.halfWidth), (y[it] - y(key.y)) * height / (2 * key.halfHeight)) }
                if (has) away.coerceAtMost(2.0) else (1 - away).coerceAtLeast(0.0)
            }
        }

        fun x(raw: Double) = (raw - left) / width
        fun y(raw: Double) = (raw - top) / height

        companion object {
            /** Null, wenn auf dieser Seite nicht alle Buchstaben liegen, zum Beispiel bei den Ziffern. */
            fun of(keyboard: Keyboard): Board? {
                val letters = HashMap<Char, Place>()
                for (key in keyboard.sortedKeys) {
                    val letter = key.code.takeIf { it > 0 && Character.isLetter(it) && it <= Char.MAX_VALUE.code }?.toChar()?.lowercaseChar() ?: continue
                    letters.putIfAbsent(letter, Place(key.x + key.width / 2.0, key.y + key.height / 2.0, key.width / 2.0, key.height / 2.0))
                }
                return if (alphabet.all { it in letters }) Board(letters) else null
            }
        }
    }
}
