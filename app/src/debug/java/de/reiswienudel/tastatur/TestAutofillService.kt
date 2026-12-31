// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.InlinePresentation
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.autofill.inline.v1.InlineSuggestionUi

/** Nur in der Testfassung, für DeviceTest: tut wie ein Passwortmanager und bietet in jedem Feld einen erfundenen Zugang an. */
@RequiresApi(Build.VERSION_CODES.R)
class TestAutofillService : AutofillService() {
    @SuppressLint("RestrictedApi") // so machen es die Passwortmanager auch
    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val spec = request.inlineSuggestionsRequest?.inlinePresentationSpecs?.firstOrNull()
        val id = request.fillContexts.last().structure.focused() ?: return callback.onSuccess(null)
        val dataset = Dataset.Builder(RemoteViews(packageName, android.R.layout.simple_list_item_1).apply { setTextViewText(android.R.id.text1, NAME) })
        dataset.setValue(id, AutofillValue.forText(VALUE))
        if (spec != null) {
            val tap = PendingIntent.getActivity(this, 0, Intent(this, FieldsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val slice = InlineSuggestionUi.newContentBuilder(tap).setTitle(NAME).setStartIcon(Icon.createWithResource(this, android.R.drawable.ic_lock_lock)).setContentDescription(NAME).build().slice
            dataset.setInlinePresentation(InlinePresentation(slice, spec, false))
        }
        callback.onSuccess(FillResponse.Builder().addDataset(dataset.build()).build())
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) = callback.onSuccess()

    private fun AssistStructure.focused(): AutofillId? = (0 until windowNodeCount).firstNotNullOfOrNull { getWindowNodeAt(it).rootViewNode.focused() }
    private fun AssistStructure.ViewNode.focused(): AutofillId? = if (isFocused && autofillType != 0) autofillId else (0 until childCount).firstNotNullOfOrNull { getChildAt(it).focused() }

    companion object {
        const val NAME = "Testzugang"
        const val VALUE = "erfunden123"
    }
}
