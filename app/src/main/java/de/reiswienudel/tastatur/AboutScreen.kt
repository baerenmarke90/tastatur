// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R

/** Datenschutz, Herkunft, Lizenz und Quellcode. Die GPL verlangt diese Hinweise in der App. */
@Composable
fun AboutScreen(onBack: () -> Unit, onLicenses: () -> Unit) = SubPage(stringResource(R.string.about_title), onBack) {
    val context = LocalContext.current
    Headline(stringResource(R.string.privacy_title))
    Segments(
        { Fact(R.string.privacy_no_internet, R.string.privacy_no_internet_text, R.drawable.lucide_wifi_off) },
        { Fact(R.string.privacy_learned, R.string.privacy_learned_text, R.drawable.lucide_book_open) },
        { Fact(R.string.privacy_passwords, R.string.privacy_passwords_text, R.drawable.lucide_lock) },
        { stringResource(R.string.privacy_policy_url).let { url -> Line(stringResource(R.string.privacy_policy), text = url, onClick = { context.openLink(url) }) } },
    )
    Headline(stringResource(R.string.english_ime_name))
    Segments(
        { Line(stringResource(R.string.about_version), text = BuildConfig.VERSION_NAME) },
        { Line(stringResource(R.string.about_origin), text = stringResource(R.string.about_origin_text, Licenses.TEMPLATE_COMMIT)) },
        { Fact(R.string.about_license, R.string.about_license_text) },
        { Line(stringResource(R.string.about_source), text = Licenses.SOURCE, onClick = { context.openLink(Licenses.SOURCE) }) },
        { Line(stringResource(R.string.licenses_title), onClick = onLicenses) },
    )
}

@Composable
private fun Fact(title: Int, text: Int, icon: Int? = null) = Line(stringResource(title), text = stringResource(text), start = icon?.let { { Symbol(it) } })
