// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.compose.runtime.Composable
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.common.InputPointers

/** In der Fassung für alle wird nichts mitgeschrieben. Was es in der Testfassung gibt, steht unter src/debug. */
@Suppress("UNUSED_PARAMETER")
object TypingLog {
    @JvmStatic
    fun word(context: Context, typed: String, written: String, picked: Boolean, known: Boolean, before: NgramContext, offered: SuggestedWords, fingers: InputPointers, keyboard: Keyboard?,
             frequency: (String) -> Int) = Unit
    @JvmStatic
    fun changed(context: Context, from: String, to: String, byKeyboard: Boolean) = Unit
    @JvmStatic
    fun reverted(context: Context, typed: String, written: String) = Unit
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun TypingLogEntry(open: () -> Unit) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
fun TypingLogScreen(onBack: () -> Unit) = Unit
