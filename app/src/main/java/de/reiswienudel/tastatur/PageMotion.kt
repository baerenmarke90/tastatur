// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset

/** Seitenwechsel: Die neue Seite kommt von rechts, zurück geht sie dorthin. Ohne Animationen in Android wechselt sie auf einen Schlag. */
object PageMotion {
    private val slide = tween<IntOffset>(Look.PAGE)
    private val fade = tween<Float>(Look.PAGE)

    val open: EnterTransition = slideInHorizontally(slide) { it }
    val leave: ExitTransition = slideOutHorizontally(slide) { -it / 5 } + fadeOut(fade)
    val comeBack: EnterTransition = slideInHorizontally(slide) { -it / 5 } + fadeIn(fade)
    val close: ExitTransition = slideOutHorizontally(slide) { it }

    // Bei der Zurück-Geste vom Rand: Die Seite folgt dem Finger, darum gleichmäßig. Darunter liegt die vorige ruhig und deutlich.
    val comeBackWithFinger: EnterTransition = EnterTransition.None
    val closeWithFinger: ExitTransition = slideOutHorizontally(tween(Look.PAGE, easing = LinearEasing)) { it }
}
