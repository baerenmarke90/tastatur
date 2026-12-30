// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import android.graphics.Bitmap
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.KeyboardView
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.delay

/** Die eigene Tastatur verkleinert über den Einstellungen. Sie wird neu gezeichnet, sobald sich [changes] ändert. */
@Composable
fun KeyboardPreview(changes: Int) {
    val context = LocalContext.current
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(changes) {
        if (picture == null) delay(Look.PAGE.toLong()) // erst die Seite hereinschieben, dann zeichnen
        picture = draw(context) ?: picture
    }
    val ratio = picture?.let { it.width / it.height.toFloat() }
        ?: remember { Settings.getValues().let { ResourceUtils.getKeyboardWidth(context, it) / ResourceUtils.getKeyboardHeight(context.resources, it).coerceAtLeast(1).toFloat() } }
    Box(Modifier.fillMaxWidth().padding(horizontal = Look.edge).padding(top = 12.dp), Alignment.Center) {
        val shape = Modifier.widthIn(max = 420.dp).fillMaxWidth(0.82f).aspectRatio(ratio).clip(RoundedCornerShape(Look.outerCorner))
        picture?.let { Image(BitmapPainter(it.asImageBitmap()), null, shape.testTag("preview"), contentScale = ContentScale.Fit) } ?: Box(shape)
    }
}

/** Zeichnet die Buchstabentastatur so, wie sie mit den jetzigen Einstellungen aussieht. */
internal fun draw(context: Context): Bitmap? = try {
    val values = Settings.getValues()
    val themed = ContextThemeWrapper(context, KeyboardTheme.getKeyboardTheme(context).mStyleId)
    KeyboardLayoutSet.onKeyboardThemeChanged() // sonst käme eine Tastatur von vor der Änderung zurück
    val keyboard = KeyboardLayoutSet.Builder(themed, EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, values)
        .setKeyboardGeometry(ResourceUtils.getKeyboardWidth(context, values), ResourceUtils.getKeyboardHeight(context.resources, values))
        .setSubtype(RichInputMethodSubtype.get(SubtypeSettings.getSelectedSubtype(context.prefs())))
        .build().getKeyboard(KeyboardElement.ALPHABET)
    val keys = KeyboardView(themed, null).apply { setKeyboard(keyboard) }
    val ground = View(themed)
    listOf(keys, ground).forEach {
        it.measure(View.MeasureSpec.makeMeasureSpec(keyboard.mOccupiedWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(keyboard.mOccupiedHeight, View.MeasureSpec.EXACTLY))
        it.layout(0, 0, keyboard.mOccupiedWidth, keyboard.mOccupiedHeight)
    }
    // eigene Farben, denn ein Hintergrundbild merkt sich darin die Größe, für die es zuerst gebraucht wurde
    KeyboardTheme.getColorsForCurrentTheme(context).setBackground(ground, ColorType.MAIN_BACKGROUND)
    createBitmap(keyboard.mOccupiedWidth, keyboard.mOccupiedHeight).applyCanvas {
        ground.draw(this)
        keys.draw(this)
    }
} catch (e: Exception) {
    Log.w("KeyboardPreview", "no preview", e)
    null
}
