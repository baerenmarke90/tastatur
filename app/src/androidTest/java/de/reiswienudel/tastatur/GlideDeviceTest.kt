// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.common.ComposedData
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.dictionary.DictionaryFactory
import helium314.keyboard.latin.settings.SettingsValuesForSuggestion
import helium314.keyboard.latin.utils.JniUtils
import org.json.JSONObject
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tribixbite.cleverkeys.swipe.ctc.CtcScoringParams
import java.io.File
import java.util.Locale
import java.util.function.ObjIntConsumer
import kotlin.concurrent.thread

/** 30 deutsche Wörter, von Menschen auf einem Handy gewischt (Daten von FUTO, MIT, beigelegt bei CleverKeys), erkannt mit unserem Wörterbuch. */
@RunWith(AndroidJUnit4::class)
class GlideDeviceTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val context = tools.targetContext

    /** QWERTZ mit ü, ö und ä, wie beim Aufzeichnen: elf Tasten in den oberen Reihen. */
    private val board = Glide.Board(HashMap<Char, Glide.Board.Place>().apply {
        val width = 0.1
        listOf("qwertzuiopü" to 0.0, "asdfghjklöä" to 0.0, "yxcvbnm" to 2.0).forEachIndexed { row, (letters, start) ->
            letters.forEachIndexed { i, c -> put(c, Glide.Board.Place((start + i + 0.5) * width, row + 0.5, width / 2, 0.5)) }
        }
    })

    /** So entstand schon einmal ein Zwischenspeicher, der bei „Babyg“ aufhörte. */
    @Test fun ein_geschlossenes_Woerterbuch_ergibt_keine_halbe_Liste() {
        JniUtils.loadNativeLibrary()
        val folder = File(context.cacheDir, "glide").apply { deleteRecursively() }
        val whole = DictionaryFactory.createMainDictionaryCollection(context, Locale.GERMANY, false)
        val own = object : Dictionary(TYPE_MAIN, Locale.GERMANY) { // wie ein selbst hinzugefügtes, also ohne fertige Liste
            override fun getSuggestions(a: ComposedData?, b: NgramContext?, c: Long, d: SettingsValuesForSuggestion?, e: Int, f: Float, g: FloatArray?) = null
            override fun isInDictionary(word: String?) = whole.isInDictionary(word)
            override fun getContentId() = "test"
            override fun forEachWord(onWord: ObjIntConsumer<String>) = whole.forEachWord(onWord)
        }
        val closing = thread { SystemClock.sleep(1500); whole.close() }
        assertNull(Glide.lexicon(context, own))
        closing.join()
        assertTrue("nichts gespeichert", folder.listFiles().orEmpty().isEmpty())
    }

    @Test fun gewischte_deutsche_Woerter() {
        JniUtils.loadNativeLibrary()
        val before = Debug.getNativeHeapAllocatedSize() + Runtime.getRuntime().run { totalMemory() - freeMemory() }
        val start = SystemClock.uptimeMillis()
        val lexicon = Glide.lexicon(context, DictionaryFactory.createMainDictionaryCollection(context, Locale.GERMANY, false))
        val loading = SystemClock.uptimeMillis() - start
        checkNotNull(lexicon)
        val traces = tools.context.assets.open("replay_de.jsonl").bufferedReader().readLines().filter { it.isNotBlank() }.map(::JSONObject)
        val report = StringBuilder("Wörter ${lexicon.trie.wordCount}, geladen in $loading ms")
        var best = 0
        for (lambda in listOf(3.0, 4.0)) {
            var first = 0
            var offered = 0
            val misses = ArrayList<String>()
            val times = ArrayList<Long>()
            traces.forEach { trace ->
                val points = trace.getJSONArray("pts")
                fun column(i: Int) = DoubleArray(points.length()) { points.getJSONArray(it).getDouble(i) }
                val word = trace.getString("word")
                val begin = SystemClock.uptimeMillis()
                val found = Glide.words(context, board, column(0), column(1), column(2), listOf(lexicon), CtcScoringParams.tunedV2(topK = 8).copy(lambda = lambda)).map { it.word }
                times += SystemClock.uptimeMillis() - begin
                // Groß und klein steht in den Daten nicht
                if (found.firstOrNull().equals(word, true)) first++ else misses += "$word→${found.take(3)}"
                if (found.take(3).any { it.equals(word, true) }) offered++
            }
            report.append("\nGewicht $lambda: $first von ${traces.size} sofort, $offered unter den ersten drei, Mitte ${times.sorted()[times.size / 2]} ms, längste ${times.max()} ms, daneben $misses")
            if (lambda == 3.0) best = first
        }
        report.append("\nSpeicher +${(Debug.getNativeHeapAllocatedSize() + Runtime.getRuntime().run { totalMemory() - freeMemory() } - before) / 1_000_000} MB")
        tools.sendStatus(0, Bundle().apply { putString("wischen", report.toString()) })
        assertTrue(report.toString(), best >= traces.size * 2 / 3)
    }
}
