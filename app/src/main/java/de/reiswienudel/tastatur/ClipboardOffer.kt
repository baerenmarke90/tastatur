// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

/** Merkt sich die Tastatur nichts, steht hier, was das wäre, mit einem Knopf zum Einschalten. Wer nur einfügen will, kann das auch hier. */
class ClipboardOffer(private val page: View) {
    fun show(colors: Colors, height: Int, canPaste: Boolean, onPaste: () -> Unit, onStart: () -> Unit) {
        page.layoutParams = page.layoutParams.also { it.height = height }
        page.isVisible = true
        listOf(R.id.clipboard_off_title, R.id.clipboard_off_text).forEach { text(it).setTextColor(colors.get(ColorType.KEY_TEXT)) }
        button(R.id.clipboard_off_paste, colors.get(ColorType.FUNCTIONAL_KEY_BACKGROUND), colors.get(ColorType.FUNCTIONAL_KEY_TEXT), onPaste).isVisible = canPaste
        button(R.id.clipboard_off_start, colors.get(ColorType.ACTION_KEY_BACKGROUND), colors.get(ColorType.ACTION_KEY_ICON)) {
            page.context.prefs().edit { putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true) }
            hide()
            onStart()
        }
    }

    fun hide() {
        page.isVisible = false
    }

    private fun text(id: Int) = page.findViewById<TextView>(id).also { KeyboardTypeface.applyToTextView(it) }

    private fun button(id: Int, ground: Int, color: Int, action: () -> Unit) = text(id).apply {
        val shape = GradientDrawable().apply { setColor(ground); cornerRadius = 24 * resources.displayMetrics.density }
        background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, 40)), shape, null)
        setTextColor(color)
        setOnClickListener { action() }
    }
}
