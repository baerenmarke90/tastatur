// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.view.View
import androidx.core.graphics.ColorUtils
import helium314.keyboard.keyboard.Key

/**
 * Solange eine Taste gehalten wird und ihre Zeichen zeigt, tritt der Rest der Tastatur zurück. Dafür legt sich die Farbe des Hintergrunds
 * halb durchsichtig über alle anderen Tasten.
 */
class Veil(private val view: View, private val ground: Int) {
    private var held: Key? = null
    private var alpha = 0f
    private var fade: ValueAnimator? = null

    fun show(key: Key) {
        held = key
        fadeTo(STRENGTH)
    }

    fun hide() {
        if (alpha > 0f || fade?.isRunning == true) fadeTo(0f)
    }

    /** Ohne Übergang, wenn die Tastatur verschwindet. */
    fun drop() {
        fade?.cancel()
        alpha = 0f
        held = null
    }

    private fun fadeTo(target: Float) {
        fade?.cancel()
        fade = ValueAnimator.ofFloat(alpha, target).apply {
            duration = TIME
            addUpdateListener {
                alpha = it.animatedValue as Float
                view.invalidate()
            }
            start()
        }
    }

    fun draw(canvas: Canvas) {
        val key = held ?: return
        if (alpha <= 0f) return
        val x = key.x + view.paddingLeft
        val y = key.y + view.paddingTop
        canvas.save()
        canvas.clipOutRect(x, y, x + key.width, y + key.height)
        canvas.drawColor(ColorUtils.setAlphaComponent(ground, (alpha * 255).toInt()))
        canvas.restore()
    }

    private companion object {
        const val STRENGTH = 0.55f
        const val TIME = 120L
    }
}
