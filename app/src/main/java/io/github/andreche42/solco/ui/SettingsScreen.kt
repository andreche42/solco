package io.github.andreche42.solco.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.andreche42.solco.BuildConfig
import io.github.andreche42.solco.Changelog
import io.github.andreche42.solco.R

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(topBar = { BackBar(stringResource(R.string.settings), onBack) }) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 600.dp).padding(20.dp), Arrangement.spacedBy(12.dp)) {
                // Before Android 13 an app follows the language of the phone.
                if (Build.VERSION.SDK_INT >= 33) {
                    Surface(
                        { context.open(Settings.ACTION_APP_LOCALE_SETTINGS, "package:${context.packageName}") },
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        ListItem(
                            { Text(stringResource(R.string.language)) },
                            Modifier.padding(horizontal = 6.dp),
                            supportingContent = { Text(stringResource(R.string.language_detail)) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
                UpdateSetting()
                BackupSetting()
                Paragraph(stringResource(R.string.data_title), stringResource(R.string.data_detail)) {
                    TextButton({ context.open(Intent.ACTION_VIEW, "https://musicbrainz.org") }) {
                        Text(stringResource(R.string.data_open))
                    }
                }
                Paragraph(stringResource(R.string.privacy_title), stringResource(R.string.privacy_detail))
                var news by rememberSaveable { mutableStateOf(false) }
                TextButton({ news = true }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.news)) }
                if (news) ChangelogSheet(Changelog.ALL) { news = false }
                Text(
                    stringResource(R.string.version, BuildConfig.VERSION_NAME),
                    Modifier.fillMaxWidth().padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun Paragraph(title: String, detail: String, action: @Composable () -> Unit = {}) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(22.dp), Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action()
        }
    }
}

fun Context.open(action: String, data: String) {
    try {
        startActivity(Intent(action, data.toUri()))
    } catch (_: ActivityNotFoundException) {
        // No browser, or a maker that left the page out: there is nowhere to go.
    }
}
