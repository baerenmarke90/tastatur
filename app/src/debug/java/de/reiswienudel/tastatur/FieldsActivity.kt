// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.text.Spanned
import android.text.style.SuggestionSpan
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/** Ein Feld je Art, dazu die letzte Aktion der Eingabetaste. Nur in der Testfassung. `--es feld password` öffnet gleich ein bestimmtes. */
class FieldsActivity : Activity() {
    @SuppressLint("SetTextI18n")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        val action = TextView(this).apply {
            contentDescription = "action"
            text = "-"
        }
        column.addView(action)
        FIELDS.entries.forEachIndexed { index, (name, setting) ->
            val field = ListeningEditText(this).apply {
                id = 1000 + index // gleich nach dem Drehen, damit der Text bleibt
                contentDescription = name
                hint = name
                inputType = setting.first
                imeOptions = setting.second
                setOnEditorActionListener { _, id, _ ->
                    action.text = "$id"
                    false
                }
            }
            column.addView(field)
            if (name == intent.getStringExtra("feld")) field.requestFocus()
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }

    /** Merkt sich, was die Tastatur dem Feld außer dem sichtbaren Text noch mitgibt. */
    @SuppressLint("AppCompatCustomView")
    private class ListeningEditText(context: Context) : EditText(context) {
        override fun onCreateInputConnection(info: EditorInfo): InputConnection? = super.onCreateInputConnection(info)?.let {
            object : InputConnectionWrapper(it, false) {
                override fun commitText(text: CharSequence, position: Int) = super.commitText(text.listen(), position)
                override fun setComposingText(text: CharSequence, position: Int) = super.setComposingText(text.listen(), position)
            }
        }

        private fun CharSequence.listen() = also {
            committed += "$it"
            if (it is Spanned) it.getSpans(0, it.length, SuggestionSpan::class.java).forEach { span -> extras += span.suggestions }
        }
    }

    override fun onResume() {
        super.onResume()
        shown = WeakReference(this)
    }

    companion object {
        private var shown = WeakReference<FieldsActivity>(null)

        /** Meldet das Feld neu an, wie es viele Anmeldeseiten von sich aus tun. */
        fun restartInput() = shown.get()?.run { currentFocus?.let(getSystemService(InputMethodManager::class.java)::restartInput) }

        /** Alle Texte und alle Vorschläge, die daran hingen. */
        val committed = CopyOnWriteArrayList<String>()
        val extras = CopyOnWriteArrayList<String>()

        private const val TEXT = InputType.TYPE_CLASS_TEXT
        private const val NUMBER = InputType.TYPE_CLASS_NUMBER
        val FIELDS = linkedMapOf(
            "text" to (TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE to 0),
            "search" to (TEXT to EditorInfo.IME_ACTION_SEARCH),
            "send" to (TEXT to EditorInfo.IME_ACTION_SEND),
            "password" to (TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD to EditorInfo.IME_ACTION_DONE),
            "visible" to (TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD to EditorInfo.IME_ACTION_DONE),
            "pin" to (NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD to EditorInfo.IME_ACTION_DONE),
            "number" to (NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED to EditorInfo.IME_ACTION_NEXT),
            "phone" to (InputType.TYPE_CLASS_PHONE to EditorInfo.IME_ACTION_DONE),
            "date" to (InputType.TYPE_CLASS_DATETIME to EditorInfo.IME_ACTION_DONE),
            "email" to (TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS to EditorInfo.IME_ACTION_NEXT),
            "login" to (TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS to EditorInfo.IME_ACTION_NEXT),
        )
    }
}
