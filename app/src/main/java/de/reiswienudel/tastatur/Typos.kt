// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.protectedPrefs
import kotlinx.serialization.json.Json
import kotlin.math.pow

/**
 * Aus [from] macht der Nutzer am ehesten [to], das zählt [count] Mal. Ohne [to] soll [from] so bleiben, wie es ist. [time] in Sekunden seit 1970.
 * [others]: was er sonst noch daraus gemacht hat, das Stärkste zuerst.
 */
data class Typo(val from: String, val to: String?, val count: Int, val time: Long, val others: List<Typo> = emptyList()) {
    val isActive get() = to == null || count >= Typos.NEEDED
}

/**
 * Merkt sich, welche Tippfehler jemand immer wieder selbst verbessert, und welche Verbesserungen er zurückgenommen hat.
 * Liegt auf dem Gerät und in der Sicherung durch Android, siehe [AndroidBackup], im Speicher, der erst nach dem Entsperren aufgeht. In privaten Feldern kommt nichts dazu, dafür sorgt InputLogic.
 */
object Typos {
    /** Einmal kann Zufall sein. */
    const val NEEDED = 2
    private const val MAX = 300
    /** Mehr zählt nicht, sonst käme eine neue Gewohnheit nie gegen eine alte an. */
    internal const val MOST = 8
    private const val MOST_OTHERS = 3
    /** Nach dieser Zeit zählt eine Verbesserung nur noch halb so viel wie eine neue. */
    private const val HALF_LIFE = 90 * 24 * 60 * 60.0
    /** Was darunter fällt, ist verblasst: einmal Verbessertes nach drei Monaten, oft Verbessertes nach einem Jahr. */
    private const val FADED = 0.5
    /** Zurückgenommen wird bewusst, darum hält es länger als einmal Verbessertes: neun Monate, ab dem letzten Mal, als er es so schrieb. */
    private const val LEFT_COUNTS = 4
    private const val DAY = 24 * 60 * 60
    internal const val ALL = "learned_typos"

    private var read: Pair<String, Map<String, Typo>>? = null

    /** Der Schlüssel ist klein geschrieben, denn am Satzanfang schreibt die Tastatur von selbst groß. */
    fun all(context: Context, now: Long = now()): Map<String, Typo> = try {
        val text = context.protectedPrefs().getString(ALL, null).orEmpty()
        val all = read?.takeIf { it.first == text }?.second ?: parse(text).also { read = text to it }
        all.filterValues { weight(it, now) >= FADED }
    } catch (_: Exception) { // Gerät noch gesperrt: tippen geht vor
        emptyMap()
    }

    internal fun parse(text: String): Map<String, Typo> = if (text.isEmpty()) emptyMap() else try {
        Json.decodeFromString<Map<String, String>>(text).mapNotNull { (from, value) ->
            val all = value.split("\n").mapNotNull line@{ line ->
                val (count, time, to) = line.split("\t", limit = 3).takeIf { it.size == 3 } ?: return@line null
                Typo(from, to.ifEmpty { null }, count.toIntOrNull() ?: return@line null, time.toLongOrNull() ?: 0)
            }
            if (all.isEmpty()) null else from to all.first().copy(others = all.drop(1))
        }.toMap()
    } catch (_: IllegalArgumentException) {
        emptyMap()
    }

    internal fun write(all: Collection<Typo>) =
        Json.encodeToString(all.sortedByDescending { it.time }.take(MAX).associate { typo ->
            typo.from to (listOf(typo) + typo.others).joinToString("\n") { "${it.count}\t${it.time}\t${it.to.orEmpty()}" }
        })

    private fun save(context: Context, all: Map<String, Typo>) = try {
        context.protectedPrefs().edit { if (all.isEmpty()) remove(ALL) else putString(ALL, write(all.values)) }
    } catch (_: Exception) {
        // Gerät noch gesperrt: dann eben nicht
    }

    private fun now() = System.currentTimeMillis() / 1000

    /**
     * Der Nutzer hat [from] selbst in [to] geändert. Was er bisher daraus gemacht hat, zählt danach weniger, und umso weniger, je öfter er dabei bleibt:
     * Ein Ausreißer ändert also nichts, eine neue Gewohnheit setzt sich nach wenigen Malen durch.
     */
    @JvmOverloads
    fun corrected(context: Context, from: String, to: String, now: Long = now()) {
        val all = all(context, now)
        val known = all[from.lowercase()]?.let { listOf(it) + it.others }.orEmpty().filter { it.to != null }
        val count = minOf((known.firstOrNull { it.to.equals(to, true) }?.count ?: 0) + 1, MOST)
        val less = if (count >= NEEDED) 2 else 1
        val others = known.filterNot { it.to.equals(to, true) }.map { it.copy(count = it.count - less, others = emptyList()) }.filter { it.count > 0 }
        val sorted = (others + Typo(from.lowercase(), to, count, now)).sortedWith(compareByDescending<Typo> { weight(it, now) }.thenByDescending { it.time })
        save(context, all + (from.lowercase() to sorted.first().copy(others = sorted.drop(1).take(MOST_OTHERS))))
    }

    private fun weight(typo: Typo, now: Long) = (if (typo.to == null) LEFT_COUNTS else typo.count) * 0.5.pow((now - typo.time).coerceAtLeast(0) / HALF_LIFE)

    /**
     * Nach jedem getippten Wort: Aus [from] wurde ohne sein Zutun [to]. War das gelernt, zählt es als Bestätigung, zunächst jedenfalls.
     * Ändert er es doch noch, zieht [corrected] das wieder ab. Auch was so bleiben soll, wie es ist, bleibt durch Benutzen frisch.
     */
    @JvmStatic
    @JvmOverloads
    fun confirmed(context: Context, from: String, to: String, now: Long = now()) {
        val all = all(context, now)
        val known = all[from.lowercase()] ?: return
        if (known.to == null) {
            if (from.equals(to, true) && now - known.time > DAY) save(context, all + (known.from to known.copy(time = now)))
            return
        }
        if (known.isActive && known.to.equals(to, true)) save(context, all + (known.from to known.copy(count = minOf(known.count + 1, MOST), time = now)))
    }

    /** Der Nutzer hat eine Verbesserung von [from] zurückgenommen. */
    fun leave(context: Context, from: String) = save(context, all(context) + (from.lowercase() to Typo(from.lowercase(), null, 1, now())))

    fun forget(context: Context, typo: Typo) = save(context, all(context) - typo.from)

    /** Vergisst, was zu [word] verbessert wird, ohne [word] alle Verbesserungen. Was so bleiben soll, wie es ist, bleibt. */
    @JvmStatic
    fun forgetTarget(context: Context, word: String?) {
        val all = all(context)
        val rest = all.values.mapNotNull { typo ->
            val fixes = (listOf(typo) + typo.others).filter { it.to == null || word != null && !it.to.equals(word, true) }
            fixes.firstOrNull()?.copy(others = fixes.drop(1))
        }.associateBy { it.from }
        if (rest != all) save(context, rest)
    }

    @JvmStatic
    fun forgetAll(context: Context) = save(context, emptyMap())

    /** Hat der Nutzer das schon einmal selbst verbessert? */
    fun isTypo(word: String): Boolean = Settings.getCurrentContext()?.let { all(it)[word.lowercase()]?.to } != null

    /** Was für das Getippte gilt. Groß getippt bleibt groß. */
    fun find(typed: String): Typo? {
        val context = Settings.getCurrentContext() ?: return null
        val typo = all(context)[typed.lowercase()]?.takeIf { it.isActive } ?: return null
        return if (typo.to != null && typed.first().isUpperCase()) typo.copy(to = typo.to.replaceFirstChar(Char::uppercaseChar)) else typo
    }

    /** Ist das ein verbesserter Tippfehler oder ein anderes Wort? Wer nur weiterschreibt („Tag“, „Tage“), hat sich nicht vertippt. */
    fun isCorrection(from: String, to: String): Boolean {
        val a = from.lowercase()
        val b = to.lowercase()
        return a.length >= 3 && b.length >= 3 && a != b && !b.startsWith(a) && (a + b).all { it.isLetter() || it == '\'' || it == '-' }
            && distance(a, b) <= if (a.length <= 4) 1 else 2
    }

    /** Wie viele Buchstaben fehlen, zu viel, falsch oder vertauscht sind. */
    internal fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }
}

/**
 * Beobachtet in einem Textfeld, ob ein gerade geschriebenes Wort an derselben Stelle durch ein ähnliches ersetzt wird.
 * byKeyboard: Was ersetzt wurde, hatte die Autokorrektur geschrieben, sie lag also falsch.
 */
class TypoWatcher @JvmOverloads constructor(
    /** Jede Änderung, auch eine, die nicht nach einem Tippfehler aussieht. */
    private val onChange: (from: String, to: String, byKeyboard: Boolean) -> Unit = { _, _, _ -> },
    private val onCorrection: (from: String, to: String, byKeyboard: Boolean) -> Unit,
) {
    private class Word(val start: Int, val typed: String, val written: String)

    private val words = ArrayDeque<Word>()

    /** In einem anderen oder geleerten Feld gelten die alten Stellen nicht mehr. */
    fun reset() = words.clear()

    /** An der Stelle [start] steht jetzt [written], getippt war [typed]. [picked]: aus den Vorschlägen gewählt. */
    fun onWord(start: Int, typed: String, written: String, picked: Boolean) {
        val before = words.firstOrNull { it.start == start }
        words.removeAll { it.start >= start } // was dahinter stand, ist verschoben
        when {
            before != null && before.written != written -> check(before.typed, written, !before.typed.equals(before.written, true))
            before == null && picked && typed != written -> check(typed, written, false)
        }
        words.addLast(Word(start, typed, written))
        if (words.size > 20) words.removeFirst()
    }

    /** Mit dem Cursor mitten in einem Wort verbessert, es heißt jetzt [word]. [cursor] war darin oder am Rand. */
    fun onEdited(cursor: Int, word: String) {
        val before = words.lastOrNull { cursor in it.start..it.start + maxOf(it.written.length, word.length) } ?: return
        if (before.written == word) return
        check(before.typed, word, !before.typed.equals(before.written, true))
        words.removeAll { it.start >= before.start }
        words.addLast(Word(before.start, word, word))
    }

    private fun check(from: String, to: String, byKeyboard: Boolean) {
        onChange(from, to, byKeyboard)
        if (Typos.isCorrection(from, to)) onCorrection(from, to, byKeyboard)
    }
}
