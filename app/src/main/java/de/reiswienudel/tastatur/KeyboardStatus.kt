// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Wie weit Android mit unserer Tastatur ist. */
enum class KeyboardStatus { OFF, NOT_CHOSEN, READY }

private fun Context.inputMethods() = getSystemService(InputMethodManager::class.java)

fun Context.keyboardStatus(): KeyboardStatus {
    val chosen = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.let(ComponentName::unflattenFromString)
    return when {
        inputMethods().enabledInputMethodList.none { it.packageName == packageName } -> KeyboardStatus.OFF
        chosen != ComponentName(this, KeyboardService::class.java) -> KeyboardStatus.NOT_CHOSEN
        else -> KeyboardStatus.READY
    }
}

/** Schritt 1 von Android: die Liste aller Tastaturen zum Einschalten. */
fun Context.openKeyboardList() = startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))

/** Schritt 2 von Android: die Auswahl unter den eingeschalteten. */
fun Context.pickKeyboard() = inputMethods().showInputMethodPicker()

/** Der Stand, immer aktuell: Android meldet beide Einstellungen, sobald sie sich ändern. */
@Composable
fun rememberKeyboardStatus(): KeyboardStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf(context.keyboardStatus()) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(self: Boolean) {
                status = context.keyboardStatus()
            }
        }
        listOf(Settings.Secure.ENABLED_INPUT_METHODS, Settings.Secure.DEFAULT_INPUT_METHOD).forEach {
            context.contentResolver.registerContentObserver(Settings.Secure.getUriFor(it), false, observer)
        }
        status = context.keyboardStatus()
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return status
}
