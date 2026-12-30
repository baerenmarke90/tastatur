// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R

// Kleine Bausteine aus gewöhnlichem Material 3 Expressive, für diese App geschrieben.

/** Überschrift über einer Gruppe. */
@Composable
fun Headline(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
)

/** Welche Zeile einer Gruppe das ist. Daraus macht Material die Ecken, beim Drücken werden sie runder. */
private data class Position(val index: Int, val count: Int)

private val LocalPosition = compositionLocalOf { Position(0, 1) }

/** Sagt der Zeile darin, dass sie Zeile [index] von [count] ist. */
@Composable
fun Segment(index: Int, count: Int, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalPosition provides Position(index.coerceAtLeast(0), count.coerceAtLeast(1)), content)

/** Zeilen, die zusammengehören. */
@Composable
fun Segments(vararg rows: @Composable () -> Unit) = Column(Modifier.padding(horizontal = Look.edge), Arrangement.spacedBy(Look.gap)) {
    rows.forEachIndexed { index, row -> Segment(index, rows.size, row) }
}

/** Eine Zeile mit Titel, darunter [text], links ein Symbol, rechts [end]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Line(
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    start: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val shapes = LocalPosition.current.let { ListItemDefaults.segmentedShapes(it.index, it.count) }
    val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val below: (@Composable () -> Unit)? = text?.takeIf { it.isNotEmpty() }?.let { { Text(it) } }
    if (onClick == null) {
        SegmentedListItem(shapes, modifier, leadingContent = start, trailingContent = end, supportingContent = below, verticalAlignment = Alignment.CenterVertically, colors = colors) { Text(title) }
    } else {
        SegmentedListItem(onClick, shapes, modifier, leadingContent = start, trailingContent = end, supportingContent = below, verticalAlignment = Alignment.CenterVertically, colors = colors) { Text(title) }
    }
}

/** Eine Zeile, die als Ganzes ein Schalter ist: TalkBack liest Titel und Zustand zusammen. */
@Composable
fun ToggleLine(title: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, text: String? = null, @DrawableRes icon: Int? = null) = Line(
    title,
    modifier.semantics {
        role = Role.Switch
        toggleableState = ToggleableState(on)
    },
    text, start = icon?.let { { Symbol(it) } }, end = { Switch(on, null) }, onClick = { onChange(!on) },
)

/** Langer Text auf derselben Fläche wie die Zeilen. */
@Composable
fun TextBlock(text: String) = Text(
    text,
    Modifier.padding(horizontal = Look.edge).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(Look.outerCorner)).padding(16.dp),
    color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall,
)

@Composable
fun Symbol(@DrawableRes id: Int, tint: Color = MaterialTheme.colorScheme.primary) = Icon(painterResource(id), null, Modifier.size(Look.icon), tint)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Back(onBack: () -> Unit) = IconButton(onBack, shapes = IconButtonDefaults.shapes()) {
    Icon(painterResource(R.drawable.lucide_arrow_left), stringResource(R.string.back))
}

/** Eine Unterseite. Der große Titel zieht sich beim Scrollen zusammen. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val ground = MaterialTheme.colorScheme.surface
    Scaffold(
        Modifier.nestedScroll(bar.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = { Back(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ground, scrolledContainerColor = ground),
                scrollBehavior = bar,
            )
        },
        containerColor = ground,
    ) { space ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(space), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = Look.pageWidth).fillMaxWidth()) {
                content()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
