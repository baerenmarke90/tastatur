// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.BlendModeColorFilterCompat
import androidx.core.graphics.BlendModeCompat
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.DefaultColors

/** Die Farben aus [Look] als Zahlen: Die Tasten sind gewöhnliche Views, kein Compose. */
data class KeyPalette(
    val ground: Int,
    val key: Int,
    val text: Int,
    val hint: Int,
    val special: Int,
    val specialText: Int,
    val accent: Int,
    val accentText: Int,
    /** Fläche der vergrößerten Taste und der Auswahl beim langen Drücken. */
    val popup: Int,
) {
    companion object {
        fun of(context: Context, dark: Boolean): KeyPalette {
            val c = Look.colors(context, dark)
            // Die Taste ist immer heller als der Grund, hell wie dunkel.
            val (ground, key) = if (dark) c.surface to c.surfaceContainerHigh else c.surfaceContainerHigh to c.surface
            return KeyPalette(
                ground.toArgb(), key.toArgb(), c.onSurface.toArgb(), c.onSurfaceVariant.toArgb(), c.secondaryContainer.toArgb(), c.onSecondaryContainer.toArgb(),
                c.primary.toArgb(), c.onPrimary.toArgb(), c.surfaceContainerHighest.toArgb(),
            )
        }
    }
}

/**
 * Das Farbschema „Wie die anderen Apps“. Wie die Farben auf Tasten, Leiste und Fenster kommen, macht [DefaultColors] aus der Vorlage; hier steht
 * nur, was anders sein soll.
 */
class AppKeyColors private constructor(private val palette: KeyPalette, private val dark: Boolean, private val base: DefaultColors) : Colors by base {
    constructor(context: Context, dark: Boolean, style: String, borders: Boolean, image: Drawable?) : this(KeyPalette.of(context, dark), dark, style, borders, image)

    private constructor(p: KeyPalette, dark: Boolean, style: String, borders: Boolean, image: Drawable?) : this(
        p, dark,
        DefaultColors(style, borders, p.accent, p.ground, p.key, p.special, p.key, p.text, p.hint, suggestionText = p.text, spaceBarText = p.hint, keyboardBackground = image),
    )

    override fun haveColorsChanged(context: Context) = KeyPalette.of(context, dark) != palette

    override fun get(color: ColorType): Int = own(color) ?: base.get(color)

    private fun own(color: ColorType): Int? = when (color) {
        ColorType.ACTION_KEY_ICON -> palette.accentText
        ColorType.FUNCTIONAL_KEY_TEXT -> palette.specialText
        ColorType.KEY_PREVIEW_BACKGROUND, ColorType.POPUP_KEYS_BACKGROUND, ColorType.MORE_SUGGESTIONS_BACKGROUND, ColorType.CLIPBOARD_SUGGESTION_BACKGROUND -> palette.popup
        ColorType.SUGGESTION_AUTO_CORRECT, ColorType.SUGGESTED_WORD, ColorType.SUGGESTION_TYPED_WORD, ColorType.SUGGESTION_VALID_WORD -> palette.text
        ColorType.TOOL_BAR_EXPAND_KEY_BACKGROUND -> palette.special
        ColorType.TOOL_BAR_EXPAND_KEY -> palette.specialText
        else -> null
    }

    /** Diese Farben setzt die Vorlage als Filter auf weiße Bilder. */
    private fun filter(color: ColorType) = when (color) {
        ColorType.ACTION_KEY_ICON, ColorType.TOOL_BAR_EXPAND_KEY, ColorType.KEY_PREVIEW_BACKGROUND, ColorType.MORE_SUGGESTIONS_BACKGROUND ->
            BlendModeColorFilterCompat.createBlendModeColorFilterCompat(get(color), BlendModeCompat.MODULATE)
        else -> null
    }

    override fun setColor(drawable: Drawable, color: ColorType) {
        val filter = filter(color)
        if (filter != null) drawable.colorFilter = filter else base.setColor(drawable, color)
    }

    override fun setColor(view: ImageView, color: ColorType) {
        val filter = filter(color)
        if (filter != null) view.colorFilter = filter else base.setColor(view, color)
    }

    override fun setBackground(view: View, color: ColorType) {
        val filter = filter(color)
        if (filter != null && view.background != null) view.background.colorFilter = filter else base.setBackground(view, color)
    }
}
