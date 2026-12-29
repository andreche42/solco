package io.github.andreche42.solco.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.solco
import java.text.Collator
import java.text.Normalizer

enum class Order(val label: Int) {
    ADDED(R.string.sort_added),
    ARTIST(R.string.sort_artist),
    TITLE(R.string.sort_title),
    YEAR(R.string.sort_year),
}

/** The part of the collection to show. Accents and capitals don't matter in [text]. */
fun arrange(discs: List<Disc>, format: Format?, text: String, order: Order): List<Disc> {
    val words = plain(text).split(' ').filter { it.isNotEmpty() }
    val chosen = discs.filter { disc ->
        val name = plain("${disc.artist} ${disc.title}")
        (format == null || disc.format == format) && words.all { it in name }
    }
    val names = Collator.getInstance()
    // On a shelf, The Beatles are under B.
    fun shelf(name: String) = name.removePrefix("The ")
    return when (order) {
        Order.ADDED -> chosen
        Order.ARTIST -> chosen.sortedWith(compareBy<Disc, String>(names) { shelf(it.artist) }.thenBy { it.year ?: Int.MAX_VALUE })
        Order.TITLE -> chosen.sortedWith(compareBy(names) { shelf(it.title) })
        Order.YEAR -> chosen.sortedBy { it.year ?: Int.MAX_VALUE }
    }
}

private fun plain(text: String) =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

@Composable
fun HomeScreen(onOpen: (Long) -> Unit, onScan: () -> Unit, onSearch: () -> Unit, onSettings: () -> Unit) {
    val app = LocalContext.current.solco
    val discs by remember { app.collection.discs }.collectAsStateWithLifecycle(null)
    // Until the collection has been read, there is nothing true to show.
    discs?.let { HomeContent(it, app.covers::of, onOpen, onScan, onSearch, onSettings, updateNotice()) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    discs: List<Disc>,
    covers: (Disc) -> List<Any>,
    onOpen: (Long) -> Unit,
    onScan: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    notice: (@Composable () -> Unit)? = null,
) {
    val preferences = LocalContext.current.let { remember { it.getSharedPreferences("home", Context.MODE_PRIVATE) } }
    var order by remember { mutableStateOf(Order.entries.getOrElse(preferences.getInt("order", 0)) { Order.ADDED }) }
    var format by rememberSaveable { mutableStateOf<Format?>(null) }
    var finding by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val shown = remember(discs, format, text, order) { arrange(discs, format, text, order) }
    val grid = rememberLazyGridState()
    val scrolling = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val atTop by remember { derivedStateOf { grid.firstVisibleItemIndex == 0 } }

    BackHandler(finding) { finding = false; text = "" }

    Scaffold(
        Modifier.nestedScroll(scrolling.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.collection), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    if (discs.isNotEmpty()) {
                        IconAction(
                            if (finding) R.drawable.ic_close else R.drawable.ic_search,
                            stringResource(if (finding) R.string.clear else R.string.find),
                        ) { finding = !finding; text = "" }
                        SortButton(order) {
                            order = it
                            preferences.edit { putInt("order", it.ordinal) }
                        }
                    }
                    IconAction(R.drawable.ic_info, stringResource(R.string.settings), onSettings)
                },
                scrollBehavior = scrolling,
            )
        },
        floatingActionButton = {
            if (discs.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.scan)) },
                    icon = { Icon(painterResource(R.drawable.ic_barcode), stringResource(R.string.scan)) },
                    onClick = onScan,
                    expanded = atTop,
                )
            }
        },
    ) { inner ->
        if (discs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
                EmptyShelf(onScan, onSearch)
            }
            return@Scaffold
        }
        LazyVerticalGrid(
            GridCells.Adaptive(160.dp),
            Modifier.fillMaxSize().padding(top = inner.calculateTopPadding()),
            grid,
            PaddingValues(start = 16.dp, end = 12.dp, bottom = inner.calculateBottomPadding() + 96.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "tools") {
                Column(Modifier.padding(end = 8.dp)) {
                    if (finding) FindField(text) { text = it } else notice?.invoke()
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        listOf(null to R.string.filter_all, Format.VINYL to R.string.filter_vinyl, Format.CD to R.string.filter_cd)
                            .forEach { (value, label) ->
                                FilterChip(format == value, { format = value }, { Text(stringResource(label)) }, shape = CircleShape)
                            }
                        Text(
                            pluralStringResource(R.plurals.discs, shown.size, shown.size),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "nothing") {
                    Message(stringResource(R.string.find_nothing), stringResource(R.string.find_nothing_detail))
                }
            }
            items(shown, key = { it.id }) { disc ->
                DiscOnShelf(disc, remember(disc) { covers(disc) }, { onOpen(disc.id) }, Modifier.animateItem())
            }
            if (text.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "by name") {
                    Box(Modifier.fillMaxWidth(), Alignment.Center) {
                        OutlinedButton(onSearch) { Text(stringResource(R.string.by_name)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscOnShelf(disc: Disc, covers: List<Any>, onOpen: () -> Unit, modifier: Modifier) {
    Surface(onOpen, modifier, shape = MaterialTheme.shapes.large, color = Color.Transparent) {
        Column {
            Sleeve(
                disc.format, covers, disc.title, disc.artist,
                Modifier.fillMaxWidth().aspectRatio(1.16f),
                Modifier.sharedSleeve(disc.id),
            )
            Text(
                disc.title,
                Modifier.padding(top = 10.dp, end = 8.dp),
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                disc.artist.ifBlank { stringResource(R.string.unknown_artist) },
                Modifier.padding(bottom = 4.dp, end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyShelf(onScan: () -> Unit, onSearch: () -> Unit) {
    Message(
        stringResource(R.string.empty_title),
        stringResource(R.string.empty_detail),
        art = {
            Sleeve(Format.VINYL, emptyList(), "", "", Modifier.size(240.dp, 206.dp).padding(bottom = 12.dp))
        },
    ) {
        Button(onScan, Modifier.padding(top = 12.dp)) {
            Icon(painterResource(R.drawable.ic_barcode), null, Modifier.padding(end = 8.dp).size(20.dp))
            Text(stringResource(R.string.scan))
        }
        OutlinedButton(onSearch) { Text(stringResource(R.string.by_name)) }
    }
}

@Composable
private fun FindField(text: String, onText: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
    SearchField(text, onText, stringResource(R.string.find), Modifier.padding(bottom = 8.dp).focusRequester(focus))
}

@Composable
private fun SortButton(order: Order, onOrder: (Order) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_sort, stringResource(R.string.sort)) { open = true }
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large) {
            Order.entries.forEach {
                DropdownMenuItem(
                    text = { Text(stringResource(it.label)) },
                    onClick = { onOrder(it); open = false },
                    trailingIcon = { if (it == order) Icon(painterResource(R.drawable.ic_check), null) },
                )
            }
        }
    }
}
