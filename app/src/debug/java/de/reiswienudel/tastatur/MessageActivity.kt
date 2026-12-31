// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.app.Activity
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat

/** Nur in der Testfassung: ein schlichtes Gespräch als Hintergrund für die Bilder im Store. Die Tastatur darin ist die echte. */
class MessageActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        actionBar?.hide()
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val colors = Look.colors(this, dark)
        val dp = resources.displayMetrics.density
        fun px(value: Int) = (value * dp).toInt()
        fun View.round(color: Color, corner: Int) { background = GradientDrawable().apply { setColor(color.toArgb()); cornerRadius = corner * dp } }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            fitsSystemWindows = true
            setBackgroundColor(colors.surface.toArgb())
        }
        intent.getStringArrayExtra("texte").orEmpty().forEachIndexed { index, line ->
            val mine = index % 2 == 1
            column.addView(TextView(this).apply {
                text = line
                textSize = 17f
                maxWidth = px(280)
                setPadding(px(16), px(11), px(16), px(11))
                setTextColor((if (mine) colors.onPrimaryContainer else colors.onSurface).toArgb())
                round(if (mine) colors.primaryContainer else colors.surfaceContainerHigh, 20)
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = if (mine) Gravity.END else Gravity.START
                setMargins(px(16), px(6), px(16), px(6))
            })
        }
        val field = EditText(this).apply {
            contentDescription = "nachricht"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            textSize = 17f
            setPadding(px(20), px(13), px(20), px(13))
            setTextColor(colors.onSurface.toArgb())
            round(colors.surfaceContainerHighest, 26)
        }
        column.addView(field, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { setMargins(px(12), px(10), px(12), px(12)) })
        setContentView(column)
        WindowCompat.getInsetsController(window, column).isAppearanceLightStatusBars = !dark
        field.requestFocus()
    }
}
