// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.R
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import kotlinx.coroutines.launch

/** Die Seite „Gelernte Wörter“ mit dem echten Speicher dahinter. */
@Composable
fun LearnedWordsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var words: List<LearnedWord>? by remember { mutableStateOf(null) }
    LaunchedEffect(Unit) { words = LearnedWords.read(context) }
    LearnedWordsPage(
        words, onBack,
        onForget = { word ->
            words = words?.minus(word)
            scope.launch {
                LearnedWords.forget(context, word)
                words = LearnedWords.read(context)
            }
        },
        onForgetAll = {
            LearnedWords.forgetAll(context)
            words = emptyList()
        },
    )
}

/** [words] ist null, solange noch gelesen wird. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LearnedWordsPage(words: List<LearnedWord>?, onBack: () -> Unit, onForget: (LearnedWord) -> Unit, onForgetAll: () -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var ask by rememberSaveable { mutableStateOf(false) }
    val shown = remember(words, search) { words.orEmpty().filter { it.word.contains(search.trim(), ignoreCase = true) } }
    val languages = remember(words) { words.orEmpty().distinctBy { it.locale }.size }
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val ground = MaterialTheme.colorScheme.surface
    Scaffold(
        Modifier.nestedScroll(bar.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(R.string.learned_title)) }, navigationIcon = { Back(onBack) }, scrollBehavior = bar,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ground, scrolledContainerColor = ground),
            )
        },
        containerColor = ground,
    ) { space ->
        Box(Modifier.fillMaxSize().padding(space), Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = Look.pageWidth).fillMaxSize().testTag("words")) {
                item { TextBlock(stringResource(R.string.learned_text)) }
                if (words?.isEmpty() == true) item { Headline(stringResource(R.string.learned_none)) }
                if (!words.isNullOrEmpty()) {
                    item {
                        // Was man hier sucht, will man vielleicht gerade vergessen. Es darf nicht wieder gelernt werden.
                        val fieldOptions = PlatformImeOptions("${LocalContext.current.packageName}.${InputAttributes.NO_LEARNING}")
                        OutlinedTextField(
                            search, { search = it }, Modifier.padding(horizontal = Look.edge).padding(top = 12.dp).fillMaxWidth().testTag("search"),
                            label = { Text(stringResource(R.string.learned_search)) }, singleLine = true, shape = RoundedCornerShape(Look.fieldCorner),
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, platformImeOptions = fieldOptions),
                        )
                        Headline(pluralStringResource(R.plurals.learned_count, shown.size, shown.size))
                    }
                    itemsIndexed(shown, { _, word -> "${word.locale.toLanguageTag()} ${word.word}" }) { index, word ->
                        Box(Modifier.animateItem().padding(horizontal = Look.edge).padding(bottom = Look.gap)) {
                            Segment(index, shown.size) {
                                Line(word.word, text = if (languages > 1) word.locale.displayLanguage else null, end = {
                                    IconButton({ onForget(word) }, shapes = IconButtonDefaults.shapes()) {
                                        Icon(painterResource(R.drawable.lucide_trash), stringResource(R.string.learned_forget, word.word))
                                    }
                                })
                            }
                        }
                    }
                    item { TextButton({ ask = true }, Modifier.padding(horizontal = Look.edge, vertical = 8.dp)) { Text(stringResource(R.string.learned_forget_all)) } }
                }
            }
        }
    }
    if (ask) ConfirmationDialog(
        onDismissRequest = { ask = false }, onConfirmed = onForgetAll,
        content = { Text(stringResource(R.string.learned_forget_all_text)) }, confirmButtonText = stringResource(R.string.learned_forget_all),
    )
}
