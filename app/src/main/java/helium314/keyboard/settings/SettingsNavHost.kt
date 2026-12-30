// SPDX-License-Identifier: GPL-3.0-only
// Changed on 2026-12-29 for this app, see NOTICE.md.
package helium314.keyboard.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.reiswienudel.tastatur.AboutScreen
import de.reiswienudel.tastatur.OurAppsScreen
import de.reiswienudel.tastatur.LearnedWordsScreen
import de.reiswienudel.tastatur.LicenseScreen
import de.reiswienudel.tastatur.LicensesScreen
import de.reiswienudel.tastatur.Page
import de.reiswienudel.tastatur.PageMotion
import de.reiswienudel.tastatur.PageScreen
import de.reiswienudel.tastatur.ReplacementsScreen
import de.reiswienudel.tastatur.SetupScreen
import de.reiswienudel.tastatur.TypingLogScreen
import de.reiswienudel.tastatur.TyposScreen
import helium314.keyboard.latin.BuildConfig
import de.reiswienudel.tastatur.rememberKeyboardStatus
import helium314.keyboard.latin.common.LocaleUtils.constructLocale
import helium314.keyboard.latin.settings.SettingsSubtype.Companion.toSettingsSubtype
import helium314.keyboard.settings.screens.ColorsScreen
import helium314.keyboard.settings.screens.DebugScreen
import helium314.keyboard.settings.screens.DictionaryScreen
import helium314.keyboard.settings.screens.LanguageScreen
import helium314.keyboard.settings.screens.MainSettingsScreen
import helium314.keyboard.settings.screens.PersonalDictionariesScreen
import helium314.keyboard.settings.screens.PersonalDictionaryScreen
import helium314.keyboard.settings.screens.SecondaryLayoutScreen
import helium314.keyboard.settings.screens.SubtypeScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@Composable
fun SettingsNavHost(
    onClickBack: () -> Unit,
    startDestination: String? = null,
) {
    val navController = rememberNavController()
    val target = SettingsDestination.navTarget.collectAsState()

    fun goBack() {
        if (!navController.popBackStack()) onClickBack()
    }

    NavHost(
        navController = navController,
        startDestination = startDestination ?: SettingsDestination.Settings,
        enterTransition = { PageMotion.open },
        exitTransition = { PageMotion.leave },
        popEnterTransition = { PageMotion.comeBack },
        popExitTransition = { PageMotion.close },
        predictivePopEnterTransition = { PageMotion.comeBackWithFinger },
        predictivePopExitTransition = { PageMotion.closeWithFinger },
    ) {
        composable(SettingsDestination.Settings) {
            MainSettingsScreen(
                open = { navController.navigate(it) },
                onClickBack = ::goBack,
            )
        }
        composable(SettingsDestination.About) {
            AboutScreen(onBack = ::goBack, onLicenses = dropUnlessResumed { navController.navigate(SettingsDestination.Licenses) })
        }
        composable(SettingsDestination.OurApps) {
            OurAppsScreen(onBack = ::goBack)
        }
        composable(SettingsDestination.Licenses) {
            LicensesScreen(onBack = ::goBack) { id -> navController.navigate(SettingsDestination.License + id) }
        }
        composable(SettingsDestination.License + "{id}") {
            LicenseScreen(it.arguments?.getString("id").orEmpty(), onBack = ::goBack)
        }
        composable(SettingsDestination.Setup) {
            SetupScreen(rememberKeyboardStatus(), onBack = ::goBack, onDone = ::goBack)
        }
        composable(SettingsDestination.Replacements) {
            ReplacementsScreen(onBack = ::goBack)
        }
        if (BuildConfig.DEBUG) composable(SettingsDestination.TypingLog) {
            TypingLogScreen(onBack = ::goBack)
        }
        composable(SettingsDestination.Typos) {
            TyposScreen(onBack = ::goBack)
        }
        composable(SettingsDestination.LearnedWords) {
            LearnedWordsScreen(onBack = ::goBack)
        }
        composable(SettingsDestination.Page + "{page}") {
            PageScreen(Page.valueOf(it.arguments?.getString("page")!!), onBack = ::goBack)
        }
        composable(SettingsDestination.Debug) {
            DebugScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.PersonalDictionary + "{locale}") {
            val locale = it.arguments?.getString("locale")?.takeIf { loc -> loc.isNotBlank() }?.constructLocale()
            PersonalDictionaryScreen(
                onClickBack = ::goBack,
                locale = locale
            )
        }
        composable(SettingsDestination.PersonalDictionaries) {
            PersonalDictionariesScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Languages) {
            LanguageScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Dictionaries) {
            DictionaryScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Layouts) {
            SecondaryLayoutScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Colors + "{theme}") {
            ColorsScreen(isNight = false, theme = it.arguments?.getString("theme"), onClickBack = ::goBack)
        }
        composable(SettingsDestination.ColorsNight + "{theme}") {
            ColorsScreen(isNight = true, theme = it.arguments?.getString("theme"), onClickBack = ::goBack)
        }
        composable(SettingsDestination.Subtype + "{subtype}") {
            SubtypeScreen(initialSubtype = it.arguments?.getString("subtype")!!.toSettingsSubtype(), onClickBack = ::goBack)
        }
    }
    if (target.value != SettingsDestination.Settings/* && target.value != navController.currentBackStackEntry?.destination?.route*/)
        navController.navigate(route = target.value)
}

object SettingsDestination {
    const val Settings = "settings"
    const val About = "about"
    const val OurApps = "our_apps"
    const val Licenses = "licenses"
    const val License = "license/"
    const val Setup = "setup"
    const val Replacements = "replacements"
    const val Typos = "typos"
    const val TypingLog = "typing_log"
    const val LearnedWords = "learned_words"
    const val Page = "page/"
    const val Debug = "debug"
    const val Colors = "colors/"
    const val ColorsNight = "colors_night/"
    const val PersonalDictionaries = "personal_dictionaries"
    const val PersonalDictionary = "personal_dictionary/"
    const val Languages = "languages"
    const val Subtype = "subtype/"
    const val Layouts = "layouts"
    const val Dictionaries = "dictionaries"
    val navTarget = MutableStateFlow(Settings)

    private val navScope = CoroutineScope(Dispatchers.Default)
    fun navigateTo(target: String) {
        if (navTarget.value == target) {
            // triggers recompose twice, but that's ok as it's a rare event
            navTarget.value = Settings
            navScope.launch { delay(10); navTarget.value = target }
        } else
            navTarget.value = target
        navScope.launch { delay(50); navTarget.value = Settings }
    }
}
