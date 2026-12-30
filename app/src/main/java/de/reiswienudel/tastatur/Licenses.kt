// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Was von anderen in der App steckt. Einzelheiten in docs/lizenzen.md. */
object Licenses {
    const val TEMPLATE_COMMIT = "0c60dffb"

    /** The GPL wants everybody who has the app to be able to get its source code. */
    const val SOURCE = "https://github.com/baerenmarke90/tastatur"

    class Part(val id: String, val name: String, val purpose: Int, val version: String, val copyright: String, val license: String, val file: String, val url: String)

    val all = listOf(
        Part("heliboard", "HeliBoard", R.string.purpose_template, "4.2, Commit $TEMPLATE_COMMIT", "HeliBorg and contributors; based on OpenBoard, Simple Keyboard, Indic Keyboard, FlorisBoard", "GPL-3.0", "GPL-3.0.txt", "https://github.com/HeliBorg/HeliBoard"),
        Part("aosp", "Android Open Source Keyboard (LatinIME)", R.string.purpose_aosp, "AOSP", "The Android Open Source Project; LineageOS", "Apache-2.0", "Apache-2.0.txt", "https://android.googlesource.com/platform/packages/inputmethods/LatinIME/"),
        Part("dictionaries", "AOSP Dictionaries", R.string.purpose_dictionaries, "en-US, en-GB", "The Android Open Source Project", "Apache-2.0", "Apache-2.0.txt", "https://codeberg.org/Helium314/aosp-dictionaries"),
        Part("wortschatz", "Wortschatz, Universität Leipzig", R.string.purpose_dictionaries, "de, 18 (2023)", "Leipzig Corpora Collection, Universität Leipzig; compiled by Helium314", "CC BY 4.0", "CC-BY-4.0.txt", "https://wortschatz.uni-leipzig.de"),
        Part("tatoeba", "Tatoeba", R.string.purpose_pairs, "deu, 26.12.2026", "Tatoeba and its contributors; only word counts, no sentences", "CC BY 2.0 FR", "Tatoeba-CC-BY-2.0.txt", "https://tatoeba.org"),
        Part("cleverkeys", "CleverKeys", R.string.purpose_glide, "Commit 8bd2cb2f", "tribixbite and contributors; based on swipe-library by FUTO", "GPL-3.0", "GPL-3.0.txt", "https://github.com/tribixbite/CleverKeys"),
        Part("onnxruntime", "ONNX Runtime", R.string.purpose_glide, "1.21.1", "Microsoft Corporation", "MIT", "ONNX-MIT.txt", "https://onnxruntime.ai"),
        Part("androidx", "AndroidX, Jetpack Compose", R.string.purpose_androidx, "Compose BOM 2026.12.00", "The Android Open Source Project", "Apache-2.0", "Apache-2.0.txt", "https://developer.android.com/jetpack/androidx"),
        Part("kotlin", "Kotlin, kotlinx", R.string.purpose_kotlin, "2.4.21", "JetBrains s.r.o.", "Apache-2.0", "Apache-2.0.txt", "https://kotlinlang.org"),
        Part("reorderable", "Reorderable", R.string.purpose_androidx, "3.1.0", "Calvin Liang", "Apache-2.0", "Apache-2.0.txt", "https://github.com/Calvin-LL/Reorderable"),
        Part("colorpicker", "colorpicker-compose", R.string.purpose_androidx, "1.1.3", "skydoves (Jaewoong Eum)", "Apache-2.0", "Apache-2.0.txt", "https://github.com/skydoves/colorpicker-compose"),
        Part("lucide", "Lucide", R.string.purpose_icons, "1.96.0", "Lucide Icons and Contributors; Cole Bemis (Feather)", "ISC, MIT", "Lucide-ISC.txt", "https://lucide.dev"),
        Part("emoji-pattern", "emoji-test-regex-pattern", R.string.purpose_emoji_pattern, "17.0", "Mathias Bynens", "MIT", "Emoji-MIT.txt", "https://github.com/mathiasbynens/emoji-test-regex-pattern"),
        Part("khipro", "Khipro", R.string.purpose_khipro, "2024", "rank_coder", "MIT", "Khipro-MIT.txt", "https://github.com/rank-coder/khipro-m17n"),
        Part("unicode", "Unicode Emoji, CLDR", R.string.purpose_emoji, "17.0, CLDR 49.1", "Unicode, Inc.", "Unicode-3.0", "Unicode-3.0.txt", "https://www.unicode.org/emoji/"),
    )
}

@Composable
fun LicensesScreen(onBack: () -> Unit, onOpen: (String) -> Unit) = SubPage(stringResource(R.string.licenses_title), onBack) {
    Text(stringResource(R.string.licenses_intro), Modifier.padding(horizontal = 28.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
    Segments(*Licenses.all.map<Licenses.Part, @Composable () -> Unit> { part ->
        { Line(part.name, text = "${stringResource(part.purpose)}, ${part.license}") { onOpen(part.id) } }
    }.toTypedArray())
}

/** Ein Bestandteil mit Urheber, Adresse und dem ganzen Lizenztext. */
@Composable
fun LicenseScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val part = Licenses.all.firstOrNull { it.id == id } ?: return
    var text by remember(id) { mutableStateOf("") }
    LaunchedEffect(id) {
        text = withContext(Dispatchers.IO) { context.assets.open("licenses/${part.file}").use { it.readBytes().decodeToString() } }.trim()
    }
    SubPage(part.name, onBack) {
        Segments(
            { Line(stringResource(R.string.about_version), text = part.version) },
            { Line(stringResource(R.string.license_copyright), text = part.copyright) },
            {
                Line(part.url.removePrefix("https://"), end = { Symbol(R.drawable.lucide_external_link) }) {
                    // Öffnet den Browser, die App selbst geht nie ins Netz.
                    context.openLink(part.url)
                }
            },
        )
        Headline(part.license)
        TextBlock(text)
    }
}
