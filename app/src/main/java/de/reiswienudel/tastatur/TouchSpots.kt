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
    /** Mehr als ein Fünftel der Taste verschiebt sich nie, sonst träfe man eine Taste nicht mehr, wenn man genau auf sie zielt. */
    internal const val MOST = 0.2f
    private const val NEW_COUNTS = 0.03f

    /** [x] und [y] als Teil der Breite und Höhe der Taste. */
    internal data class Spot(val x: Float, val y: Float, val count: Int) {
        private val trust get() = if (count < NEEDED) 0f else minOf(count, SURE) / SURE.toFloat()
        val moveX get() = (x * trust).coerceIn(-MOST, MOST)
        val moveY get() = (y * trust).coerceIn(-MOST, MOST)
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
            val spot = spots[name(form, key, keyboard)]
            val meantX = x - (spot?.moveX ?: 0f) * key.width
            val meantY = y - (spot?.moveY ?: 0f) * key.height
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

    private fun moveX(key: Key, keyboard: Keyboard) = (spots[name(form(), key, keyboard)]?.moveX ?: 0f) * key.width

    /** Die Stelle für die Suche nach Vorschlägen. Senkrecht rechnet die Vorlage schon selbst damit, dass man Tasten eher zu tief trifft. */
    @JvmStatic
    fun forSuggestions(code: Int, x: Int, y: Int, keyboard: Keyboard?): Int {
        if (keyboard == null || !Constants.isValidCoordinate(x) || code <= 0 || !Character.isLetter(code) || !keyboard.mId.element.isAlphabet || !isOn()) return x
        load(Settings.getCurrentContext() ?: return x)
        if (spots.isEmpty()) return x
        val key = keyFor(code, x, y, keyboard) ?: return x
        return (x - moveX(key, keyboard)).roundToInt()
    }

    /**
     * Ein Wort ist fertig, getippt war [typed], gemeint [meant]. Nur wo beide zusammenpassen, ist klar, welche Taste der Finger treffen wollte.
     * [pointers] kommen aus [forSuggestions], waagerecht ist darin schon etwas abgezogen.
     */
    @JvmStatic
    fun learn(context: Context, typed: String, meant: String, pointers: InputPointers, keyboard: Keyboard?) {
        if (keyboard == null || !keyboard.mId.element.isAlphabet || !isOn()) return
        val from = typed.lowercase().codePoints().toArray()
        val to = meant.lowercase().codePoints().toArray()
        if (from.size < 2 || from.size != to.size || from.size > pointers.pointerSize || from.indices.count { from[it] != to[it] } > 1) return
        load(context)
        val form = form()
        for (i in to.indices) {
            val x = pointers.xCoordinates[i]
            val y = pointers.yCoordinates[i]
            if (!Constants.isValidCoordinate(x) || !Constants.isValidCoordinate(y)) continue
            // waagerecht verschoben hat die Taste, die geschrieben wurde
            val moved = keyFor(from[i], x, y, keyboard)?.let { moveX(it, keyboard) } ?: continue
            val key = keyFor(to[i], x, y, keyboard) ?: continue
            val offX = (x + moved - middleX(key)) / key.width
            val offY = (y - middleY(key)) / key.height
            if (abs(offX) > 1 || abs(offY) > 1) continue // etwas anderes, zum Beispiel aus einem Auswahlfeld
            val name = name(form, key, keyboard)
            val old = spots[name] ?: Spot(0f, 0f, 0)
            // am Anfang der einfache Durchschnitt, später zählt Neues immer gleich viel
            val weight = maxOf(1f / (old.count + 1), NEW_COUNTS)
            spots[name] = Spot(old.x + (offX - old.x) * weight, old.y + (offY - old.y) * weight, minOf(old.count + 1, SURE))
            changed = true
        }
    }
}
