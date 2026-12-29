package io.github.andreche42.solco.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Track
import io.github.andreche42.solco.data.formatLength
import io.github.andreche42.solco.data.grooves
import io.github.andreche42.solco.data.sides
import io.github.andreche42.solco.solco
import kotlinx.coroutines.launch

@Composable
fun DiscScreen(id: Long, onBack: () -> Unit) {
    val app = LocalContext.current.solco
    val scope = rememberCoroutineScope()
    val removed = LocalRemoved.current
    val album by remember(id) { app.collection.album(id) }.collectAsStateWithLifecycle(null)
    // Kept while leaving, when the disc is already gone from the collection.
    var last by remember { mutableStateOf<Album?>(null) }
    LaunchedEffect(album) { album?.let { last = it } }
    (album ?: last)?.let { shown ->
        DiscContent(
            shown,
            remember(shown.disc) { app.covers.of(shown.disc) },
            onBack = onBack,
            onFormat = { scope.launch { app.collection.setFormat(id, it) } },
            onRemove = { removed.remove(shown); onBack() },
        )
    }
}

@Composable
fun DiscContent(
    album: Album,
    covers: List<Any>,
    onBack: () -> Unit,
    onFormat: (Format) -> Unit,
    onRemove: () -> Unit,
) {
    val disc = album.disc
    val sides = remember(album) { album.sides() }
    var sideIndex by rememberSaveable { mutableIntStateOf(0) }
    var track by rememberSaveable { mutableIntStateOf(0) }
    var spinning by rememberSaveable { mutableStateOf(true) }
    val side = sides.getOrNull(sideIndex)

    Scaffold(
        topBar = { BackBar("", onBack) { DiscMenu(disc.format, onFormat, onRemove) } },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(top = inner.calculateTopPadding()), Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 600.dp),
                contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, inner.calculateBottomPadding() + 24.dp),
            ) {
                item(key = "deck") {
                    Turntable(
                        format = disc.format,
                        cover = covers,
                        side = sideIndex,
                        grooves = remember(side) { side?.grooves() ?: listOf(0f, 1f) },
                        track = track,
                        trackNumber = side?.tracks?.getOrNull(track)?.number ?: "1",
                        spinning = spinning,
                        onSpin = { spinning = it },
                    )
                }
                item(key = "title") { Heading(album, covers) }
                if (sides.size > 1) {
                    item(key = "sides") {
                        Row(
                            Modifier.padding(bottom = 8.dp).horizontalScroll(rememberScrollState()),
                            Arrangement.spacedBy(8.dp),
                        ) {
                            sides.forEachIndexed { index, it ->
                                FilterChip(
                                    index == sideIndex,
                                    { sideIndex = index; track = 0 },
                                    {
                                        Text(
                                            if (it.letter != null) stringResource(R.string.side, it.letter)
                                            else stringResource(R.string.disc_number, it.medium),
                                        )
                                    },
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                )
                            }
                        }
                    }
                }
                if (side == null) {
                    item(key = "none") {
                        Text(
                            stringResource(R.string.no_tracks),
                            Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    itemsIndexed(side.tracks, key = { _, it -> it.id }) { index, it ->
                        TrackRow(it, index, side.tracks.size, spinning && index == track, index == track) {
                            track = index
                            spinning = true
                        }
                    }
                }
                item(key = "edition") { Edition(album) }
            }
        }
    }
}

@Composable
private fun Heading(album: Album, covers: List<Any>) {
    val disc = album.disc
    Row(
        Modifier.fillMaxWidth().padding(vertical = 20.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Cover(
            covers, disc.title, "",
            Modifier.size(124.dp).sharedSleeve(disc.id).clip(MaterialTheme.shapes.large),
        )
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(disc.title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                disc.artist.ifBlank { stringResource(R.string.unknown_artist) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                FormatBadge(disc.format, disc.formatName)
                disc.year?.let {
                    Text("$it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, index: Int, count: Int, playing: Boolean, chosen: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (big, small) = 24.dp to 6.dp
    Surface(
        onClick,
        Modifier.fillMaxWidth().padding(vertical = 1.5.dp).semantics { selected = chosen },
        shape = RoundedCornerShape(
            topStart = if (index == 0) big else small, topEnd = if (index == 0) big else small,
            bottomStart = if (index == count - 1) big else small, bottomEnd = if (index == count - 1) big else small,
        ),
        color = if (playing) colors.secondaryContainer else colors.surfaceContainer,
        contentColor = if (playing) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically,
        ) {
            Text(
                track.number,
                Modifier.widthIn(min = 26.dp),
                style = MaterialTheme.typography.labelLarge,
                color = if (playing) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
            Text(track.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            track.lengthMs?.let {
                Text(formatLength(it), style = MaterialTheme.typography.bodyMedium, color = muted(playing))
            }
        }
    }
}

@Composable
private fun muted(playing: Boolean) =
    if (playing) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun Edition(album: Album) {
    val disc = album.disc
    val lengths = album.tracks.map { it.lengthMs }
    val facts = listOf(
        R.string.record_label to disc.label,
        R.string.catalog_number to disc.catalogNumber,
        R.string.country to disc.country?.let(::countryName),
        // A sum with a track missing would be wrong.
        R.string.total_length to lengths.filterNotNull().takeIf { it.isNotEmpty() && it.size == lengths.size }?.sum()?.let(::formatLength),
        R.string.barcode to disc.barcode,
    ).filter { it.second != null }
    if (facts.isEmpty()) return
    Column(Modifier.padding(top = 24.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.details), style = MaterialTheme.typography.titleMedium)
        facts.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(label), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    value!!, Modifier.weight(1.4f),
                    style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun DiscMenu(format: Format, onFormat: (Format) -> Unit, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_more, stringResource(R.string.more)) { open = true }
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large) {
            val other = if (format == Format.VINYL) Format.CD else Format.VINYL
            DropdownMenuItem(
                text = { Text(stringResource(if (other == Format.CD) R.string.set_cd else R.string.set_vinyl)) },
                onClick = { open = false; onFormat(other) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_album), null) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.remove)) },
                onClick = { open = false; onRemove() },
                leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null) },
            )
        }
    }
}
