package io.github.andreche42.solco.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Backup
import io.github.andreche42.solco.solco
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupSetting() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }

    fun work(failure: Int, action: suspend () -> String) {
        busy = true
        said = null
        scope.launch {
            said = try {
                // Leaving the page halfway must not leave half a file.
                withContext(NonCancellable + Dispatchers.IO) { action() }
            } catch (e: IOException) {
                Log.w("Solco", "Backup", e)
                resources.getString(failure)
            } catch (e: SecurityException) {
                Log.w("Solco", "Backup", e)
                resources.getString(failure)
            }
            busy = false
        }
    }

    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) work(R.string.export_failed) {
            val count = context.export(uri)
            resources.getQuantityString(R.plurals.exported, count, count)
        }
    }
    val import = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) work(R.string.import_failed) {
            val (added, had) = context.solco.collection.addAll(Backup.read(context.read(uri)))
            listOfNotNull(
                if (added == 0) resources.getString(R.string.imported_none) else resources.getQuantityString(R.plurals.imported, added, added),
                if (added > 0 && had > 0) resources.getQuantityString(R.plurals.import_had, had, had) else null,
            ).joinToString(" ")
        }
    }

    Paragraph(stringResource(R.string.backup_title), stringResource(R.string.backup_detail)) {
        said?.let {
            Text(
                it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ export.open("solco-${LocalDate.now()}.json") }, enabled = !busy) { Text(stringResource(R.string.export_file)) }
            // Phones disagree on the kind of a .json file, so all are offered and the content is checked.
            OutlinedButton({ import.open(arrayOf("*/*")) }, enabled = !busy) { Text(stringResource(R.string.import_file)) }
        }
    }
}

private fun <T> ActivityResultLauncher<T>.open(input: T) = try {
    launch(input)
} catch (_: ActivityNotFoundException) {
    // A phone without a file picker.
}

private suspend fun Context.export(uri: Uri): Int {
    val albums = solco.collection.albums()
    val stream = contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write $uri")
    stream.use { it.write(Backup.write(albums, solco.covers::readPhoto).toByteArray()) }
    return albums.size
}

private fun Context.read(uri: Uri): String {
    val stream = contentResolver.openInputStream(uri) ?: throw IOException("Can't read $uri")
    return stream.use {
        val bytes = java.io.ByteArrayOutputStream()
        val piece = ByteArray(64 * 1024)
        while (true) {
            val count = it.read(piece)
            if (count < 0) break
            bytes.write(piece, 0, count)
            // Even hundreds of photographed covers take less: this must be a film picked by mistake.
            if (bytes.size() > 150_000_000) throw IOException("Too big")
        }
        bytes.toString("UTF-8")
    }
}
