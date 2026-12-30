// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.protectedPrefs

/**
 * Wie stark die Autokorrektur eingreift, passt sich an: Nimmt jemand ihre Verbesserungen zurück, wird sie vorsichtiger, holt er sie von Hand nach, mutiger.
 * Gemerkt wird nur eine Zahl, wie weit das von der eingestellten Stärke weg ist, nie ein Wort.
 */
object CorrectionStrength {
    const val ON = "adaptive_correction"
    const val ON_BY_DEFAULT = true
    internal const val SHIFT = "adaptive_correction_shift"
    /** Weiter entfernt sie sich nie von dem, was eingestellt ist. */
    const val MOST = 0.35f
    private const val LEAST_CONFIDENCE = 0.1f
    /** Knapp unter „Sehr stark“, denn ab da sind auch kurze Wörter nicht mehr geschützt, siehe Suggest. */
    internal const val MOST_CONFIDENCE = 0.79f

    /** Eine falsche Verbesserung ärgert mehr als eine fehlende. Im Gleichgewicht kommt auf zwei fehlende eine falsche. */
    private const val STEP_BACK = 0.04f
    private const val STEP_AHEAD = 0.02f
    /** Altes verliert nach und nach an Gewicht. */
    private const val KEEP = 0.99f

    fun shift(context: Context): Float = try {
        context.protectedPrefs().getFloat(SHIFT, 0f)
    } catch (_: Exception) { // Gerät noch gesperrt
        0f
    }

    @JvmStatic
    fun tooMuch(context: Context) = move(context, -STEP_BACK)

    @JvmStatic
    fun tooLittle(context: Context) = move(context, STEP_AHEAD)

    private fun move(context: Context, step: Float) = try {
        context.protectedPrefs().edit { putFloat(SHIFT, (shift(context) * KEEP + step).coerceIn(-MOST, MOST)) }
    } catch (_: Exception) {
        // Gerät noch gesperrt: dann eben nicht
    }

    fun reset(context: Context) = context.protectedPrefs().edit { remove(SHIFT) }

    internal fun confidence(set: Float, shift: Float): Float = when {
        shift < 0 -> (set + shift).coerceAtLeast(minOf(set, LEAST_CONFIDENCE))
        else -> (set + shift).coerceAtMost(maxOf(set, MOST_CONFIDENCE))
    }

    /** @return null, wenn einfach die eingestellte Stärke gilt */
    fun current(settings: SettingsValues): Float? {
        if (!settings.mAdaptCorrection || !settings.mUsePersonalizedDicts) return null
        val shift = shift(Settings.getCurrentContext() ?: return null)
        return if (shift == 0f) null else confidence(settings.mAutoCorrectConfidence, shift)
    }
}
