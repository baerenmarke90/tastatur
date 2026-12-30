// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged

/**
 * Benimmt sich wie eine Chat-App: „Senden“ leert das Feld, startet es neu und hat danach selbst zu tun.
 * Läuft in einem eigenen Prozess, sonst müsste die Tastatur nie auf sie warten. Nur in der Testfassung.
 */
class ChatActivity : Activity() {
    private var cleared = 0L

    @SuppressLint("SetTextI18n")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val sent = TextView(this).apply { contentDescription = "sent" }
        val field = EditText(this).apply {
            contentDescription = "chat"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val send = Button(this).apply {
            contentDescription = "senden"
            text = "Senden"
            setOnClickListener {
                sent.text = "${sent.text}${field.text}|"
                field.text.clear()
                cleared = SystemClock.uptimeMillis()
                getSystemService(InputMethodManager::class.java).restartInput(field)
                field.post { work(field, PIECES) }
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            listOf(sent, field, send).forEach { addView(it) }
        })
        field.doAfterTextChanged {
            if (cleared != 0L && !it.isNullOrEmpty()) {
                Log.i("Testchat", "erster Buchstabe nach ${SystemClock.uptimeMillis() - cleared} ms")
                cleared = 0
            }
        }
        field.requestFocus()
    }

    /** Wie eine App, die gerade neu zeichnet: Stück für Stück, dazwischen kommt jeweils nur eine Frage der Tastatur dran. */
    private fun work(field: View, pieces: Int) {
        SystemClock.sleep(PIECE)
        if (pieces > 1) field.post { work(field, pieces - 1) }
    }

    companion object {
        const val PIECES = 8
        const val PIECE = 80L
    }
}
