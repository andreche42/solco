package io.github.andreche42.solco.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Updates
import io.github.andreche42.solco.solco

/** What the home has to say about updates, if anything: that there is one, or the question whether to be told. */
@Composable
fun updateNotice(): (@Composable () -> Unit)? {
    val context = LocalContext.current
    val news = context.solco.updateNews
    val available by news.available.collectAsStateWithLifecycle()
    val on by news.on.collectAsStateWithLifecycle()
    val ask by news.ask.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(RequestPermission()) { }
    val version = available
    return when {
        !on -> null
        version != null -> {
            {
                Notice(stringResource(R.string.update_title, version), stringResource(R.string.update_card)) {
                    Button({ context.open(Intent.ACTION_VIEW, Updates.PAGE) }) { Text(stringResource(R.string.update_open)) }
                }
            }
        }
        ask -> {
            {
                Notice(stringResource(R.string.updates_ask), stringResource(R.string.updates_detail)) {
                    TextButton({ news.asked(); news.turn(false) }) { Text(stringResource(R.string.updates_no)) }
                    Button({
                        news.asked()
                        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) { Text(stringResource(R.string.updates_yes)) }
                }
            }
        }
        else -> null
    }
}

@Composable
fun Notice(title: String, detail: String, actions: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Column(Modifier.padding(start = 20.dp, top = 18.dp, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) { actions() }
        }
    }
}

@Composable
fun UpdateSetting() {
    val context = LocalContext.current
    val news = context.solco.updateNews
    if (!news.offered) return
    val on by news.on.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(news.mayNotify()) }
    LifecycleResumeEffect(Unit) {
        allowed = news.mayNotify()
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { allowed = it }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Row(
                Modifier
                    .toggleable(on, role = Role.Switch) {
                        news.turn(it)
                        news.asked()
                        if (it && !allowed && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    .padding(22.dp),
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.updates_on), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.updates_detail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(on, null)
            }
            if (on && !allowed) {
                TextButton(
                    {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    },
                    Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                ) { Text(stringResource(R.string.updates_blocked)) }
            }
        }
    }
}
