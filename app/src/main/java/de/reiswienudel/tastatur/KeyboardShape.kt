// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import java.util.function.Consumer

/** Wie die Tastatur auf dem Bildschirm liegt. Eine Auswahl statt einzelner Schalter für einhändig, geteilt und schwebend. */
enum class KeyboardShape(@DrawableRes private val icon: Int, @StringRes private val title: Int) {
    FULL(R.drawable.shape_full, R.string.shape_full),
    SPLIT(R.drawable.shape_split, R.string.shape_split),
    LEFT(R.drawable.shape_left, R.string.shape_left),
    RIGHT(R.drawable.shape_right, R.string.shape_right),
    FLOATING(R.drawable.shape_floating, R.string.shape_floating);

    companion object {
        fun current(): KeyboardShape = Settings.getValues().let {
            when {
                it.mIsFloatingKeyboard -> FLOATING
                it.mOneHandedModeEnabled -> if (it.mOneHandedModeGravity == Gravity.LEFT) LEFT else RIGHT
                it.mIsSplitKeyboardEnabled -> SPLIT
                else -> FULL
            }
        }

        @JvmStatic
        fun next(): KeyboardShape = entries[(current().ordinal + 1) % entries.size]

        /** Das Schnellmenü in der Vorschlagsleiste: alle Formen, die gewählte hervorgehoben, dazu der Wechsel zu anderen Tastaturen, wenn es [onOther] gibt. */
        @JvmStatic
        fun choice(context: Context, onOther: Runnable?, onChoose: Consumer<KeyboardShape>): View = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            val colors = Settings.getValues().mColors
            fun button(@DrawableRes icon: Int, @StringRes title: Int, on: Boolean, onClick: () -> Unit) =
                addView(ImageButton(context, null, R.attr.suggestionWordStyle).apply {
                    scaleType = ImageView.ScaleType.CENTER
                    setImageResource(icon)
                    contentDescription = context.getString(title)
                    isActivated = on // die Farbe für „an“, wie bei den Knöpfen der Leiste
                    isSelected = on // für TalkBack
                    colors.setColor(this, ColorType.TOOL_BAR_KEY)
                    colors.setBackground(this, ColorType.STRIP_BACKGROUND)
                    if (on) {
                        setBackgroundResource(R.drawable.toolbar_expand_key_background)
                        colors.setColor(background, ColorType.TOOL_BAR_EXPAND_KEY_BACKGROUND)
                    }
                    setOnClickListener { onClick() }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            entries.forEach { shape -> button(shape.icon, shape.title, shape == current()) { onChoose.accept(shape) } }
            if (onOther != null) button(R.drawable.bar_globe, R.string.other_keyboard, false) { onOther.run() }
        }
    }
}
