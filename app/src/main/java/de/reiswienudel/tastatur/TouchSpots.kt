// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.accessibility.AccessibilityUtils
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.common.InputPointers
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.protectedPrefs
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Wo die Finger auf den Buchstaben landen. Wer das „n“ meist etwas zu weit links trifft, bekommt an der Grenze zum „b“ eher ein „n“.
 * Gemerkt wird je Taste nur der durchschnittliche Abstand zur Mitte, nie was oder in welcher Reihenfolge jemand schreibt.
 * Jede Form der Tastatur hat eigene Werte, denn mit zwei Daumen trifft man anders als mit einem.
 */
object TouchSpots {
    const val ON = "adaptive_touch"
    const val ON_BY_DEFAULT = true
    internal const val ALL = "touch_spots"

    /** Vorher ist es Zufall. */
    internal const val NEEDED = 20
    private const val SURE = 50
    /** Weiter verschiebt sich eine Taste nie, sonst träfe man sie nicht mehr, wenn man genau auf sie zielt. */
    internal const val MOST = 0.4f
    /** So oft muss eine Taste getroffen sein, damit ihr eigener Wert so viel zählt wie der ihrer Reihe. */
    private const val OWN_COUNTS = 15
    /** So viele Treffer braucht eine Reihe, bis sie ganz zählt. */
    private const val ROW_SURE = 60
    /** Ein Ausreißer zieht den Durchschnitt nicht weiter weg als das. */
    private const val FARTHEST = 0.8f
    private const val NEW_COUNTS = 0.05f

    /** [x] und [y] als Teil der Breite und Höhe der Taste. */
    internal data class Spot(val x: Float, val y: Float, val count: Int)

    /** Wie weit eine Taste sich verschiebt, als Teil ihrer Breite und Höhe. */
    private class Move(val x: Float, val y: Float)
    private val none = Move(0f, 0f)
    private val moves = HashMap<Key, Move>()
    private var movesFor: Pair<Keyboard, String>? = null

    /**
     * Daumen verfehlen meist eine ganze Reihe in dieselbe Richtung. Darum gilt für jede Taste der Durchschnitt ihrer Reihe, und je öfter sie selbst getroffen wurde,
     * desto mehr ihr eigener. Hätte nur eine von zwei Nachbarinnen einen Wert, nähme sie der anderen Treffer weg.
     */
    private fun move(key: Key, keyboard: Keyboard, form: String): Move {
        val now = keyboard to form
        if (movesFor?.first !== keyboard || movesFor?.second != form) { moves.clear(); movesFor = now }
        return moves.getOrPut(key) {
            val row = keyboard.sortedKeys.filter { it.y == key.y && isLetter(it) }.mapNotNull { spots[name(form, it, keyboard)] }
            val count = row.sumOf { it.count }
            if (count < NEEDED) return@getOrPut none
            val trust = minOf(count, ROW_SURE) / ROW_SURE.toFloat()
            val own = spots[name(form, key, keyboard)]?.takeIf { it.count > 0 }
            val share = if (own == null) 0f else own.count / (own.count + OWN_COUNTS).toFloat()
            fun mix(value: (Spot) -> Float): Float {
                val average = row.sumOf { (value(it) * it.count).toDouble() }.toFloat() / count
                return (trust * (average * (1 - share) + (own?.let(value) ?: 0f) * share)).coerceIn(-MOST, MOST)
            }
            Move(mix { it.x }, mix { it.y })
        }
    }

    private var text: String? = null
    private val spots = HashMap<String, Spot>()
    private var changed = false

    private fun load(context: Context) {
        try {
            val stored = context.protectedPrefs().getString(ALL, null).orEmpty()
            if (stored == text) return
            text = stored
            changed = false
            spots.clear()
            moves.clear()
            spots.putAll(parse(stored))
        } catch (_: Exception) {
            // Gerät noch gesperrt: dann gilt jede Taste genau da, wo sie ist
        }
    }

    internal fun parse(text: String): Map<String, Spot> = if (text.isEmpty()) emptyMap() else try {
        Json.decodeFromString<Map<String, String>>(text).mapNotNull { (name, value) ->
            val parts = value.split(" ")
            val x = parts.getOrNull(0)?.toFloatOrNull()?.takeIf { abs(it) <= 1 } ?: return@mapNotNull null
            val y = parts.getOrNull(1)?.toFloatOrNull()?.takeIf { abs(it) <= 1 } ?: return@mapNotNull null
            name to Spot(x, y, parts.getOrNull(2)?.toIntOrNull()?.coerceIn(0, SURE) ?: return@mapNotNull null)
        }.toMap()
    } catch (_: IllegalArgumentException) {
        emptyMap()
    }

    /** Beim Verlassen des Textfelds, nicht bei jedem Wort. */
    @JvmStatic
    fun save(context: Context) {
        if (!changed) return
        try {
            fun Float.short() = (this * 1000).roundToInt() / 1000f
            val new = Json.encodeToString(spots.toSortedMap().mapValues { (_, it) -> "${it.x.short()} ${it.y.short()} ${it.count}" })
            context.protectedPrefs().edit { putString(ALL, new) }
            text = new
            changed = false
        } catch (_: Exception) {
            // Gerät noch gesperrt: dann eben später
        }
    }

    fun reset(context: Context) {
        context.protectedPrefs().edit { remove(ALL) }
        spots.clear()
        moves.clear()
        text = ""
        changed = false
    }

    private fun isOn() = Settings.getValues()?.mAdaptTouch == true && !AccessibilityUtils.instance.isAccessibilityEnabled

    private fun form(): String {
        val settings = Settings.getValues()
        return "${KeyboardShape.current()} ${settings.mDisplayOrientation} ${if (FoldableUtils.isFolded) 1 else 0}"
    }

    private fun isLetter(key: Key) = !key.isSpacer && key.code > 0 && Character.isLetter(key.code)

    /** Geteilt gibt es manche Buchstaben auf beiden Hälften, jede Hand trifft ihren anders. */
    private fun name(form: String, key: Key, keyboard: Keyboard): String {
        val right = KeyboardShape.current() == KeyboardShape.SPLIT && middleX(key) > keyboard.mOccupiedWidth / 2
        return "$form ${Character.toLowerCase(key.code)}${if (right) "r" else ""}"
    }

    private fun middleX(key: Key) = key.x + key.width / 2f
    private fun middleY(key: Key) = key.y + key.height / 2f

    /** [hit] ist die Taste unter dem Finger, [near] sind alle in der Nähe. Vielleicht war trotzdem die Nachbarin gemeint. */
    @JvmStatic
    fun choose(hit: Key?, near: List<Key>, keyboard: Keyboard, x: Int, y: Int): Key? {
        if (hit == null || !isLetter(hit) || !keyboard.mId.element.isAlphabet || !isOn()) return hit
        load(Settings.getCurrentContext() ?: return hit)
        if (spots.isEmpty()) return hit
        val form = form()
        var best: Key = hit
        var bestDistance = Float.MAX_VALUE
        for (key in near) {
            if (!isLetter(key)) continue
            val move = move(key, keyboard, form)
            val meantX = x - move.x * key.width
            val meantY = y - move.y * key.height
            if (!key.isOnKey(meantX.roundToInt(), meantY.roundToInt())) continue
            val dx = (meantX - middleX(key)) / key.width
            val dy = (meantY - middleY(key)) / key.height
            val distance = dx * dx + dy * dy
            if (distance < bestDistance) {
                best = key
                bestDistance = distance
            }
        }
        return best
    }

    private fun keyFor(code: Int, x: Int, y: Int, keyboard: Keyboard): Key? =
        keyboard.sortedKeys.filter { isLetter(it) && Character.toLowerCase(it.code) == Character.toLowerCase(code) }
            .minByOrNull { abs(middleX(it) - x) + abs(middleY(it) - y) }

    /** Die Stelle für die Suche nach Vorschlägen: wo der Finger hinwollte. */
    fun forSuggestions(code: Int, x: Int, y: Int, keyboard: Keyboard?): Pair<Int, Int> = shifted(code, x, y, keyboard, -1)

    /** Das Gegenteil von [forSuggestions]: wo der Finger wirklich lag. */
    fun touched(code: Int, x: Int, y: Int, keyboard: Keyboard?): Pair<Int, Int> = shifted(code, x, y, keyboard, 1)

    private fun shifted(code: Int, x: Int, y: Int, keyboard: Keyboard?, direction: Int): Pair<Int, Int> {
        if (keyboard == null || !Constants.isValidCoordinate(x) || code <= 0 || !Character.isLetter(code) || !keyboard.mId.element.isAlphabet || !isOn()) return x to y
        load(Settings.getCurrentContext() ?: return x to y)
        if (spots.isEmpty()) return x to y
        val key = keyFor(code, x, y, keyboard) ?: return x to y
        val move = move(key, keyboard, form())
        return (x + direction * move.x * key.width).roundToInt() to (y + direction * move.y * key.height).roundToInt()
    }

    /**
     * Ein Wort ist fertig, getippt war [typed], gemeint [meant]. Nur wo beide zusammenpassen, ist klar, welche Taste der Finger treffen wollte. Bis zur Hälfte der
     * Buchstaben darf danebengegangen sein, sonst lernte sie gerade von denen nichts, die oft danebentreffen.
     * [pointers] kommen aus [forSuggestions], darin ist schon etwas abgezogen.
     */
    @JvmStatic
    fun learn(context: Context, typed: String, meant: String, pointers: InputPointers, keyboard: Keyboard?) {
        if (keyboard == null || !keyboard.mId.element.isAlphabet || !isOn()) return
        val from = typed.lowercase().codePoints().toArray()
        val to = meant.lowercase().codePoints().toArray()
        if (from.size < 2 || from.size != to.size || from.size > pointers.pointerSize || from.indices.count { from[it] != to[it] } > maxOf(1, from.size / 2)) return
        load(context)
        val form = form()
        for (i in to.indices) {
            val x = pointers.xCoordinates[i]
            val y = pointers.yCoordinates[i]
            if (!Constants.isValidCoordinate(x) || !Constants.isValidCoordinate(y)) continue
            // verschoben hat die Taste, die geschrieben wurde
            val (touchedX, touchedY) = touched(from[i], x, y, keyboard)
            val key = keyFor(to[i], x, y, keyboard) ?: continue
            val awayX = (touchedX - middleX(key)) / key.width
            val awayY = (touchedY - middleY(key)) / key.height
            if (abs(awayX) > 1.3f || abs(awayY) > 1.3f) continue // etwas anderes, zum Beispiel aus einem Auswahlfeld
            val offX = awayX.coerceIn(-FARTHEST, FARTHEST)
            val offY = awayY.coerceIn(-FARTHEST, FARTHEST)
            val name = name(form, key, keyboard)
            val old = spots[name] ?: Spot(0f, 0f, 0)
            // am Anfang der einfache Durchschnitt, später zählt Neues immer gleich viel
            val weight = maxOf(1f / (old.count + 1), NEW_COUNTS)
            spots[name] = Spot(old.x + (offX - old.x) * weight, old.y + (offY - old.y) * weight, minOf(old.count + 1, SURE))
            changed = true
        }
        moves.clear()
    }
}
