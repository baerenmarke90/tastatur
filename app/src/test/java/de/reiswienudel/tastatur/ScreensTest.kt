// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.LayoutType
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsContainer
import helium314.keyboard.settings.SettingsNavHost
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.settings.initPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h891dp")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var status by mutableStateOf(KeyboardStatus.OFF)

    @Test fun die_Einrichtung_folgt_dem_Stand_von_Android() {
        var done = false
        rule.setContent { AppTheme(dark = false) { SetupScreen(status, null) { done = true } } }
        rule.onNodeWithText("Tastatur einschalten").assertIsDisplayed()
        status = KeyboardStatus.NOT_CHOSEN
        rule.onNodeWithText("Tastatur auswählen").assertIsDisplayed()
        status = KeyboardStatus.READY
        rule.onNodeWithText("Alles bereit").assertIsDisplayed()
        rule.onNodeWithTag("try").assertIsDisplayed()
        rule.onNodeWithText("Fertig").performClick()
        rule.runOnIdle { assertTrue(done) }
    }

    @Test fun Einstellungen_und_Info_oeffnen_sich() {
        initPreview(context)
        rule.setContent { AppTheme(dark = true) { SettingsNavHost({}) } }
        rule.onNodeWithText("Tastatur ist ausgeschaltet").assertIsDisplayed()
        rule.onNodeWithText("Autokorrektur und Vorschläge").performScrollTo().performClick()
        rule.onNodeWithText("Autokorrektur").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Namen aus den Kontakten").performScrollTo().assertIsOff()
        rule.onNodeWithText("Webadressen erkennen").assertDoesNotExist()
        rule.onNodeWithText("Selten gebraucht").performScrollTo().performClick()
        rule.onNodeWithText("Webadressen erkennen").performScrollTo().assertIsDisplayed()
    }

    @Test fun gemerkte_Tippfehler_ansehen_und_vergessen() {
        initPreview(context)
        Typos.forgetAll(context)
        repeat(2) { Typos.corrected(context, "wiso", "wieso") }
        Typos.corrected(context, "acuh", "auch")
        Typos.leave(context, "nix")
        rule.setContent { AppTheme(dark = false) { TyposScreen {} } }
        rule.onNodeWithText("wiso → wieso").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Einmal gesehen, wird noch nicht verbessert").assertExists()
        rule.onNodeWithText("Bleibt, wie du es schreibst").assertExists()
        rule.onNodeWithContentDescription("„wiso“ vergessen").performScrollTo().performClick()
        rule.onNodeWithText("wiso → wieso").assertDoesNotExist()
        rule.onNodeWithText("Alles vergessen").performScrollTo().performClick()
        rule.onNode(hasText("Alles vergessen") and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithText("Noch nichts gelernt").assertExists()
        rule.runOnIdle { assertTrue(Typos.all(context).isEmpty()) }
    }

    /** Beim Wischen vom Rand folgt die Seite dem Finger, darunter kommt die vorige zum Vorschein. Loslassen in der Mitte bricht ab oder schließt. */
    @Test fun die_Zurueck_Geste_zieht_die_Seite_weg() {
        initPreview(context)
        lateinit var back: OnBackPressedDispatcher
        var left = false
        rule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            AppTheme(dark = false) { SettingsNavHost({ left = true }) }
        }
        fun swipe(progress: Float) = BackEventCompat(0f, 500f, progress, BackEventCompat.EDGE_LEFT)
        rule.onNodeWithText("Vibration und Ton").performScrollTo().performClick()
        rule.onNodeWithText("Ton").assertIsDisplayed()
        repeat(2) { turn ->
            rule.runOnUiThread { back.dispatchOnBackStarted(swipe(0f)); back.dispatchOnBackProgressed(swipe(0.5f)) }
            rule.waitForIdle()
            rule.onNodeWithText("Ton").assertExists()
            rule.onNodeWithText("Textersetzung").assertExists() // die vorige Seite liegt schon darunter
            rule.runOnUiThread { if (turn == 0) back.dispatchOnBackCancelled() else back.onBackPressed() }
            rule.waitForIdle()
            if (turn == 0) rule.onNodeWithText("Ton").assertIsDisplayed() else rule.onNodeWithText("Ton").assertDoesNotExist()
        }
        rule.onNodeWithText("Textersetzung").assertExists()
        rule.runOnIdle { assertFalse(left) }
    }

    @Test fun jede_Seite_oeffnet_sich() {
        initPreview(context)
        var page by mutableStateOf(Page.TYPING)
        rule.setContent { AppTheme(dark = false) { key(page) { PageScreen(page) {} } } }
        Page.entries.forEach {
            page = it
            rule.onNodeWithText(context.getString(it.title)).assertIsDisplayed()
            if (it.more.isNotEmpty()) rule.onNodeWithText("Selten gebraucht").performScrollTo().performClick()
            rule.waitForIdle()
        }
    }

    /** Beim Umsortieren darf keine Einstellung verschwinden oder doppelt stehen. */
    @Test fun jede_Einstellung_steht_auf_genau_einer_Seite() {
        val keys = Page.entries.flatMap { page -> (page.parts + page.more).flatMap { part -> part.items.map { it.key } } }
        assertEquals(keys.distinct(), keys)
        val elsewhere = LayoutType.entries.map { Settings.PREF_LAYOUT_PREFIX + it } + SettingsWithoutKey.BACKUP_RESTORE + AndroidBackup.ON // eigene Seite und Hauptseite
        assertEquals(SettingsContainer(context).keys - elsewhere.toSet(), keys.toSet())
    }

    @Test fun die_Staerke_ist_ab_Werk_automatisch() {
        initPreview(context)
        context.prefs().edit(commit = true) { clear() }
        fun visible(key: String) = Page.TYPING.parts.flatMap { it.items.toList() }.single { it.key == key }.shown(context.prefs())
        assertTrue(visible(CorrectionStrength.ON))
        assertFalse(visible(Settings.PREF_AUTO_CORRECT_CONFIDENCE))
        context.prefs().edit(commit = true) { putBoolean(CorrectionStrength.ON, false) }
        assertTrue("dann stellt man sie selbst ein", visible(Settings.PREF_AUTO_CORRECT_CONFIDENCE))
        context.prefs().edit(commit = true) { clear() }
    }

    @Test fun gelernte_Woerter_suchen_und_vergessen() {
        var words by mutableStateOf<List<LearnedWord>?>(listOf("Kuchen", "Kaffee", "Tee").mapIndexed { i, word -> LearnedWord(word, Locale.GERMAN, 9 - i) })
        rule.setContent { AppTheme(dark = false) { LearnedWordsPage(words, {}, { words = words!! - it }, { words = emptyList() }) } }
        rule.onNodeWithText("3 Wörter").assertExists()
        rule.onNodeWithTag("search").performTextInput("ku")
        rule.onNodeWithText("Tee").assertDoesNotExist()
        rule.onNodeWithTag("words").performScrollToNode(hasContentDescription("„Kuchen“ vergessen"))
        rule.onNodeWithContentDescription("„Kuchen“ vergessen").performClick()
        rule.onNodeWithTag("search").performTextClearance()
        rule.onNodeWithText("2 Wörter").assertExists()
        rule.onNodeWithTag("words").performScrollToNode(hasText("Alles vergessen"))
        rule.onNodeWithText("Alles vergessen").performClick()
        rule.runOnIdle { assertEquals(2, words!!.size) } // erst nach der Rückfrage
        rule.onNode(hasText("Alles vergessen") and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithText("Noch nichts gelernt").assertExists()
    }

    /** Ohne den Dialog darum: Ein Textfeld in einem Dialog kommt in Robolectric nie zur Ruhe, auch ein ganz gewöhnliches nicht. Den Dialog prüft DeviceTest. */
    @Test fun eine_eigene_Ersetzung_eintragen() {
        var from by mutableStateOf("")
        var to by mutableStateOf("")
        rule.setContent { AppTheme(dark = false) { EditFields(from, { from = it }, to, { to = it }, Replacements.standard) } }
        fun allowed() = Replacements.mayAdd(from, to, Replacements.standard)
        assertFalse(allowed())
        rule.onNodeWithTag("to").performTextInput("Mit freundlichen Grüßen")
        rule.onNodeWithTag("from").performTextInput(":)")
        rule.onNodeWithText("Das gibt es schon").assertIsDisplayed()
        assertFalse(allowed())
        rule.onNodeWithTag("from").performTextReplacement(":))")
        rule.onNodeWithText("„:)“ würde vorher schon ersetzt").assertIsDisplayed()
        assertFalse(allowed())
        rule.onNodeWithTag("from").performTextReplacement("m f g")
        rule.runOnIdle {
            assertEquals("mfg", from)
            assertTrue(allowed())
        }
    }

    @Test fun die_Ersetzungen_stehen_auf_ihrer_Seite() {
        Replacements.save(context, listOf(Replacement("mfg", "Mit freundlichen Grüßen")) + Replacements.standard)
        rule.setContent { AppTheme(dark = false) { ReplacementsScreen {} } }
        rule.onNodeWithText("mfg").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("<3").performScrollTo().assertIsDisplayed()
    }

    @Test fun eine_Zeile_mit_Schalter_ist_fuer_TalkBack_ein_Schalter() {
        var on by mutableStateOf(false)
        rule.setContent { AppTheme(dark = false) { Segments({ ToggleLine("Ton", on, { on = it }) }) } }
        rule.onNode(isToggleable()).assertIsOff().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        rule.onNodeWithText("Ton").performClick()
        rule.onNode(isToggleable()).assertIsOn()
    }

    @Test fun weitere_Apps_oeffnen_den_Play_Store() {
        rule.setContent { AppTheme(dark = false) { OurAppsScreen {} } }
        OurApps.all.forEach { app ->
            rule.onNodeWithText(app.name).performScrollTo().performClick()
            assertEquals("https://play.google.com/store/apps/details?id=${app.id}", shadowOf(context as Application).nextStartedActivity.dataString)
        }
        assertEquals(OurApps.all.size, OurApps.all.map { it.id }.toSet().size)
    }

    /** Die Testfassung führt zur veröffentlichten Tastatur. Gefragt wird vorher nichts. */
    @Test fun Tastatur_bewerten_oeffnet_unsere_Seite() {
        initPreview(context)
        rule.setContent { AppTheme(dark = false) { SettingsNavHost({}) } }
        rule.onNodeWithText("Tastatur bewerten").performScrollTo().performClick()
        assertEquals("https://play.google.com/store/apps/details?id=de.reiswienudel.tastatur", shadowOf(context as Application).nextStartedActivity.dataString)
    }

    /** Der ganze Text steht vorher da, und er enthält genau diese Zeilen: nichts Getipptes, nichts Gelerntes. */
    @Test fun Problem_melden_zeigt_den_Text_und_oeffnet_die_Mail_App() {
        initPreview(context)
        val text = "Was ist passiert?\n\n\nTastatur: ${BuildConfig.VERSION_NAME}\nAndroid: ${Build.VERSION.RELEASE}\n" +
            "Gerät: ${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}\nSprache der Tastatur: " +
            SubtypeSettings.getSelectedSubtype(context.prefs()).locale().getDisplayName(Locale.GERMANY)
        rule.setContent { AppTheme(dark = false) { SettingsNavHost({}) } }
        rule.onNodeWithText("Problem melden").performScrollTo().performClick()
        rule.onNode(hasText(text, substring = true)).assertExists()
        assertEquals(null, shadowOf(context as Application).nextStartedActivity)
        rule.onNodeWithText("Mail-App öffnen").performClick()
        val mail = shadowOf(context as Application).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, mail.action)
        assertEquals("mailto:kontakt@reiswienudel.de", mail.dataString)
        assertEquals("Tastatur ${BuildConfig.VERSION_NAME}: Problem", mail.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals(text, mail.getStringExtra(Intent.EXTRA_TEXT))
        rule.onNodeWithText("Mail-App öffnen").assertDoesNotExist()
    }

    @Test fun Problem_melden_ohne_Mail_App_bietet_das_Kopieren_an() {
        initPreview(context)
        shadowOf(context as Application).checkActivities(true)
        rule.setContent { AppTheme(dark = false) { SettingsNavHost({}) } }
        rule.onNodeWithText("Problem melden").performScrollTo().performClick()
        rule.onNodeWithText("Mail-App öffnen").performClick()
        rule.onNodeWithText("Keine Mail-App gefunden").assertIsDisplayed()
        rule.onNodeWithText("Kopieren").performClick()
        val copied = context.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals(ProblemReport.everything(context), copied)
        assertTrue(copied.startsWith("kontakt@reiswienudel.de\n"))
        rule.onNodeWithText("Keine Mail-App gefunden").assertDoesNotExist()
    }

    /** Manche Mail-Apps lassen Betreff und Text weg, darum ist der Knopf immer da. */
    @Test fun Problem_melden_laesst_sich_immer_kopieren() {
        initPreview(context)
        rule.setContent { AppTheme(dark = false) { SettingsNavHost({}) } }
        rule.onNodeWithText("Problem melden").performScrollTo().performClick()
        rule.onNodeWithText("Text kopieren").performClick()
        assertEquals(ProblemReport.everything(context), context.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
        assertEquals(null, shadowOf(context as Application).nextStartedActivity)
    }

    @Test fun Info_nennt_Herkunft_und_Lizenzen() {
        rule.setContent { AppTheme(dark = false) { AboutScreen({}, {}) } }
        rule.onNode(hasText("HeliBoard", substring = true)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Kein Zugriff auf das Internet").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Lizenzen").performScrollTo().assertIsDisplayed()
    }

    @Test fun jeder_Lizenztext_liegt_bei() = Licenses.all.forEach { part ->
        assertTrue(part.name, context.assets.open("licenses/${part.file}").use { it.readBytes().size } > 500)
    }

    @Test fun angeboten_werden_nur_Sprachen_mit_Woerterbuch() {
        initPreview(context)
        assertEquals(setOf("de", "en"), SubtypeSettings.getOfferedSubtypes().map { it.locale().language }.toSet())
        assertEquals(setOf("main_de.dict", "main_en-US.dict", "main_en-GB.dict"), context.assets.list("dicts")!!.toSet())
    }
}
