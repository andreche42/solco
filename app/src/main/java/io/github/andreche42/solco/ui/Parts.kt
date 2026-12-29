package io.github.andreche42.solco.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Found

@Composable
fun IconAction(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), label) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack) },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
    )
}

/** Says at a glance whether something is a record or a CD. */
@Composable
fun FormatBadge(format: Format, name: String? = null, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val vinyl = format == Format.VINYL
    Surface(
        modifier,
        shape = MaterialTheme.shapes.small,
        color = if (vinyl) colors.inverseSurface else colors.tertiaryContainer,
        contentColor = if (vinyl) colors.inverseOnSurface else colors.onTertiaryContainer,
    ) {
        Text(
            // The archive writes 12" Vinyl: the size is worth keeping, the word is ours to translate.
            stringResource(if (vinyl) R.string.vinyl else R.string.cd) +
                (name?.let { Regex("^\\d+\"").find(it) }?.let { " ${it.value}" } ?: ""),
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** A page with nothing to show yet, or something to say. */
@Composable
fun Message(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    art: @Composable () -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterHorizontally,
    ) {
        art()
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            detail,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        actions()
    }
}

/** An edition to pick, from a search or a barcode that several share. */
@Composable
fun FoundRow(found: Found, covers: List<Any>, enabled: Boolean, onPick: (Format) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = { found.format?.let(onPick) },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled && found.format != null,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(covers, "", "", Modifier.size(72.dp).clip(MaterialTheme.shapes.medium), plain = true)
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(found.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        found.artist.ifBlank { stringResource(R.string.unknown_artist) },
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        Modifier.padding(top = 4.dp),
                        Arrangement.spacedBy(8.dp),
                        Alignment.CenterVertically,
                    ) {
                        found.format?.let { FormatBadge(it, found.formatName) }
                        Text(
                            listOfNotNull(found.year?.toString(), found.country?.let(::countryName), found.label).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // The archive doesn't say what it is, so its owner does.
            if (found.format == null) FormatChoice(enabled, onPick, Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun FormatChoice(enabled: Boolean, onPick: (Format) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        listOf(Format.VINYL to R.string.set_vinyl, Format.CD to R.string.set_cd).forEach { (format, label) ->
            androidx.compose.material3.FilledTonalButton({ onPick(format) }, Modifier.weight(1f), enabled) {
                Text(stringResource(label))
            }
        }
    }
}

/** MusicBrainz has a few codes for more than one country, which Android has no names for. */
fun countryName(code: String): String? = when (code) {
    "XE" -> "Europe"
    "XW", "XU", "XG", "XC" -> null
    else -> java.util.Locale("", code).displayCountry
}
