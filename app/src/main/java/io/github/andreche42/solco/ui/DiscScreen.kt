package io.github.andreche42.solco.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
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
fun DiscScreen(id: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val app = LocalContext.current.solco
    val scope = rememberCoroutineScope()
    val removed = LocalRemoved.current
    val album by remember(id) { app.collection.album(id) }.collectAsStateWithLifecycle(null)
    // Kept while leaving, when the disc is already gone from the collection.
    var last by remember { mutableStateOf<Album?>(null) }
    LaunchedEffect(album) { album?.let { last = it } }
    val player = rememberPreviewPlayer()
    (album ?: last)?.let { shown ->
        DiscContent(
            shown,
            remember(shown.disc) { app.covers.of(shown.disc) },
            onBack = onBack,
            onFormat = { scope.launch { app.collection.setFormat(id, it) } },
            onEdit = onEdit,
            onRemove = { removed.remove(shown); onBack() },
            listening = player.listening,
            progress = { player.progress },
            onListen = { track -> if (track == null) player.stop() else player.play(shown, track) },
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
    onEdit: () -> Unit = {},
    listening: Listening? = null,
    progress: () -> Float = { 0f },
    onListen: (Track?) -> Unit = {},
) {
    val disc = album.disc
    val sides = remember(album) { album.sides() }
    var sideIndex by rememberSaveable { mutableIntStateOf(0) }
    var track by rememberSaveable { mutableIntStateOf(0) }
    // Sides and tracks can go away when the disc is edited.
    if (sideIndex > 0 && sideIndex > sides.lastIndex) sideIndex = 0
    if (track > 0 && track > (sides.getOrNull(sideIndex)?.tracks?.lastIndex ?: 0)) track = 0
    var spinning by rememberSaveable { mutableStateOf(true) }
    val side = sides.getOrNull(sideIndex)

    Scaffold(
        topBar = { BackBar("", onBack) { DiscMenu(disc.format, onEdit, onFormat, onRemove) } },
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
                        onSpin = { spinning = it; if (!it) onListen(null) },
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
                                    { sideIndex = index; track = 0; onListen(null) },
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
                        Column {
                            Text(
                                stringResource(R.string.no_tracks),
                                Modifier.padding(vertical = 12.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(onEdit) { Text(stringResource(R.string.no_tracks_add)) }
                        }
                    }
                } else {
                    itemsIndexed(side.tracks, key = { _, it -> it.id }) { index, it ->
                        val heard = listening?.takeIf { asked -> asked.trackId == it.id }
                        TrackRow(it, index, side.tracks.size, spinning && index == track, index == track, heard, progress) {
                            track = index
                            spinning = true
                            onListen(it.takeUnless { heard?.active == true })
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
private fun TrackRow(
    track: Track,
    index: Int,
    count: Int,
    playing: Boolean,
    chosen: Boolean,
    listening: Listening?,
    progress: () -> Float,
    onClick: () -> Unit,
) {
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
        val filled = colors.onSecondaryContainer.copy(alpha = 0.12f)
        Column(Modifier.drawBehind { if (listening?.active == true) drawRect(filled, size = size.copy(width = size.width * progress())) }) {
            Row(
                Modifier.padding(start = 18.dp, end = 14.dp).heightIn(min = 54.dp).padding(vertical = 10.dp),
                Arrangement.spacedBy(14.dp),
                Alignment.CenterVertically,
            ) {
                Text(
                    track.number,
                    Modifier.widthIn(min = 26.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = muted(playing),
                )
                Text(track.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                track.lengthMs?.let {
                    Text(formatLength(it), style = MaterialTheme.typography.bodyMedium, color = muted(playing))
                }
                Box(Modifier.size(24.dp), Alignment.Center) {
                    if (listening?.phase == Listening.Phase.LOADING) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.onSecondaryContainer)
                    } else {
                        val on = listening?.active == true
                        Icon(
                            painterResource(if (on) R.drawable.ic_pause else R.drawable.ic_play),
                            stringResource(if (on) R.string.preview_stop else R.string.preview_play),
                            tint = muted(playing),
                        )
                    }
                }
            }
            AnimatedVisibility(listening != null && listening.phase != Listening.Phase.LOADING) {
                PreviewNote(listening)
            }
        }
    }
}

/** Whose the preview is, with the way to the whole song. Or why there is none. */
@Composable
private fun PreviewNote(listening: Listening?) {
    // Kept while the note folds away.
    var shown by remember { mutableStateOf(listening) }
    if (listening != null) shown = listening
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(start = 58.dp, end = 6.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(
                when (shown?.phase) {
                    Listening.Phase.NONE -> R.string.preview_none
                    Listening.Phase.FAILED -> R.string.preview_failed
                    else -> R.string.preview_credit
                },
            ),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
        )
        shown?.page?.let { page ->
            TextButton({ context.open(Intent.ACTION_VIEW, page) }) { Text(stringResource(R.string.preview_page)) }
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
private fun DiscMenu(format: Format, onEdit: () -> Unit, onFormat: (Format) -> Unit, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_more, stringResource(R.string.more)) { open = true }
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.edit)) },
                onClick = { open = false; onEdit() },
                leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null) },
            )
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
