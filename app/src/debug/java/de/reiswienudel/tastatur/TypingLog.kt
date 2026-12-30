// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.common.InputPointers
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Nur in Testfassungen, in der Fassung für alle steht an dieser Stelle nichts: schreibt auf Wunsch mit, wo die Autokorrektur eingreift oder danebenliegt.
 *
 * Ab Werk aus. Richtig getippte Wörter werden nur gezählt. Mailadressen, Links, Zahlen und Codes bleiben draußen, ebenso alles aus Passwortfeldern und
 * privaten Fenstern, dafür sorgt InputLogic. Die Datei bleibt auf dem Gerät und außerhalb jeder Sicherung, bis der Nutzer sie selbst teilt.
 * Einträge verfallen nach [DAYS] Tagen, ausschalten löscht alles.
 */
object TypingLog {
    const val TITLE = "Tippprotokoll"
    const val DAYS = 7
    internal const val MOST = 400
    private const val TAG = "TypingLog"
    private const val DAY = 24 * 60 * 60 * 1000L
    /** So häufig ist nur ein Allerweltswort wie „ich“ oder „mit“, das verrät nichts. Andere Wörter davor stehen als „…“ da. */
    private const val EVERYDAY = 170

    private fun file(context: Context) = File(context.noBackupFilesDir, "typing_log.txt")
    /** Wie viele Wörter richtig getippt waren. Gibt es die Datei, ist das Mitschreiben an. */
    private fun counter(context: Context) = File(context.noBackupFilesDir, "typing_log_good.txt")

    fun isOn(context: Context) = counter(context).exists()
    fun turn(context: Context, on: Boolean) = if (on) counter(context).writeText("0") else { counter(context).delete(); file(context).delete(); Unit }
    fun good(context: Context) = try { counter(context).readText().toIntOrNull() ?: 0 } catch (_: IOException) { 0 }
    fun read(context: Context, today: Long = System.currentTimeMillis() / DAY): List<String> = try {
        file(context).readLines().filter { line -> today - (line.substringBefore('\t').toLongOrNull() ?: 0) < DAYS }
    } catch (_: IOException) { emptyList() }
    fun delete(context: Context, line: String) = write(context, read(context) - line)
    private fun write(context: Context, lines: List<String>) = file(context).writeText(lines.takeLast(MOST).joinToString("") { it + "\n" })

    /** [typed] steht jetzt als [written] da. [known]: getippt wurde ein Wort aus dem Wörterbuch. */
    @JvmStatic
    fun word(context: Context, typed: String, written: String, picked: Boolean, known: Boolean, before: NgramContext, offered: SuggestedWords, fingers: InputPointers, keyboard: Keyboard?,
             frequency: (String) -> Int) {
        if (!isOn(context)) return
        if (typed == written && known) return later { counter(context).takeIf { it.exists() }?.writeText("${good(context) + 1}") }
        if (!isPlain(typed) || !isPlain(written)) return
        val how = if (picked) "gewählt" else if (typed != written) "ersetzt" else if (Settings.getValues().mAutoCorrectEnabled) "bleibt" else "bleibt, Feld ohne Autokorrektur"
        val last = before.extractPrevWordsContextArray().lastOrNull().orEmpty()
        val context1 = if (last.isEmpty() || last == NgramContext.BEGINNING_OF_SENTENCE_TAG || frequency(last) >= EVERYDAY) last else "…"
        val words = (0 until minOf(offered.size(), 6)).map { offered.getInfo(it) }.filterNot { it.isEmoji }.joinToString(" ") {
            val type = it.mSourceDict?.mDictType
            // was nicht aus dem Wörterbuch kommt, kann ein Name aus den Kontakten sein
            "${if (type == Dictionary.TYPE_MAIN || it.mWord == written || it.mWord == typed) it.mWord else "…"}:${it.mScore / 1000}:$type"
        }
        add(context, how, context1, typed, written, words, fingers(typed, fingers, keyboard), "%.2f".format(Locale.ROOT, CorrectionStrength.shift(context)))
    }

    /** Der Nutzer hat [from] danach selbst in [to] geändert. Hat er etwas anderes geschrieben, geht das niemanden etwas an. */
    @JvmStatic
    fun changed(context: Context, from: String, to: String, byKeyboard: Boolean) {
        if (isOn(context) && isPlain(from) && isPlain(to) && Typos.distance(from.lowercase(), to.lowercase()) <= 2)
            add(context, "geändert", if (byKeyboard) "war ersetzt" else "war getippt", from, to)
    }

    /** Der Nutzer hat aus [written] wieder [typed] gemacht. */
    @JvmStatic
    fun reverted(context: Context, typed: String, written: String) {
        if (isOn(context) && isPlain(typed) && isPlain(written)) add(context, "zurück", "", typed, written)
    }

    /** Ein gewöhnliches Wort: keine Mailadresse, kein Link, keine Zahl und kein Code. */
    internal fun isPlain(word: String) = word.length in 2..25 && word.all { it.isLetter() || it == '\'' || it == '-' } && word.drop(1).none { it.isUpperCase() }

    /** Je Buchstabe, wie weit der Finger wirklich neben der Mitte der Taste lag, in Prozent ihrer Größe, also ohne die Anpassung in [TouchSpots]. */
    private fun fingers(typed: String, at: InputPointers, keyboard: Keyboard?): String {
        if (keyboard == null || at.pointerSize < typed.length) return ""
        return typed.mapIndexed { i, c ->
            val key = keyboard.getKey(c.lowercaseChar().code) ?: return@mapIndexed "?"
            val (x, y) = TouchSpots.touched(c.lowercaseChar().code, at.xCoordinates[i], at.yCoordinates[i], keyboard)
            "${100 * (x - key.x - key.width / 2) / key.width.coerceAtLeast(1)},${100 * (y - key.y - key.height / 2) / key.height.coerceAtLeast(1)}"
        }.joinToString(" ")
    }

    private fun add(context: Context, vararg parts: String) {
        val line = (listOf("${System.currentTimeMillis() / DAY}") + parts).joinToString("\t")
        later { if (isOn(context)) write(context, read(context) + line) } // dazwischen kann ausgeschaltet worden sein
    }

    /** Eines nach dem anderen, sonst gehen Einträge verloren. */
    internal val writer = Executors.newSingleThreadExecutor()

    private fun later(work: () -> Unit) = writer.execute {
        try { work() } catch (e: IOException) { Log.w(TAG, "could not write", e) }
    }
}
