package io.github.andreche42.solco.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Draft
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.solco
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Survives Android closing the app while the camera is open. */
private val DraftSaver = Saver<Draft?, String>({ it?.let(Json::encodeToString) }, { Json.decodeFromString<Draft>(it) })

/**
 * For discs no archive knows about, and for what the archive got wrong or left out.
 *
 * @param id of the disc to change, or null for a new one
 * @param barcode of the new disc, when its code wasn't in the archive
 */
@Composable
fun EditScreen(id: Long?, barcode: String?, onBack: () -> Unit, onDone: (Long) -> Unit) {
    val context = LocalContext.current
    val app = context.solco
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf<Album?>(null) }
    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(if (id == null) Draft(barcode = barcode.orEmpty()) else null) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != null) {
            old = app.collection.album(id).first() ?: return@LaunchedEffect onBack()
            if (draft == null) draft = Draft.of(old!!)
        }
    }
    val shown = draft ?: return
    val start = old?.let(Draft::of) ?: Draft(barcode = barcode.orEmpty())

    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    fun open(uri: Uri) {
        scope.launch {
            // Coil also turns the picture the way it was taken.
            val request = ImageRequest.Builder(context).data(uri).size(2048).allowHardware(false)
                .memoryCacheKey(null as String?).build()
            val result = SingletonImageLoader.get(context).execute(request)
            picture = (result as? SuccessResult)?.image?.toBitmap()
            failed = picture == null
        }
    }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(::open) }
    val take = rememberLauncherForActivityResult(TakePicture()) { taken -> if (taken) open(context.shot()) }
    fun shoot() = try {
        take.launch(context.shot())
    } catch (_: ActivityNotFoundException) {
        failed = true // a phone without a camera app
    }
    // Android wants it from an app that uses the camera elsewhere, even to open the camera app.
    val allow = rememberLauncherForActivityResult(RequestPermission()) { if (it) shoot() }

    EditContent(
        draft = shown,
        new = id == null,
        changed = shown != start,
        saving = saving || (id != null && old == null),
        photoFailed = failed,
        covers = remember(shown.photo, old) { app.covers.of(shown.album(old).disc) },
        onChange = { draft = it },
        onTake = {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) shoot()
            else allow.launch(Manifest.permission.CAMERA)
        },
        onPick = { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
        onBack = onBack,
        onSave = {
            saving = true
            scope.launch {
                val album = shown.album(old)
                onDone(if (id == null) app.collection.add(album).id else id.also { app.collection.update(album) })
            }
        },
    )
    picture?.let { whole ->
        CropDialog(whole, { picture = null }) { square ->
            picture = null
            scope.launch {
                try {
                    val photo = app.covers.photo(whole, square)
                    draft = draft?.copy(photo = photo)
                } catch (_: IOException) {
                    failed = true
                }
            }
        }
    }
}

/** Where the camera app leaves its picture. There's only one at a time, and Android clears it away when it needs room. */
private fun Context.shot(): Uri {
    val folder = File(cacheDir, "shots").apply { mkdirs() }
    return FileProvider.getUriForFile(this, "$packageName.files", File(folder, "cover.jpg"))
}

@Composable
fun EditContent(
    draft: Draft,
    new: Boolean,
    changed: Boolean,
    saving: Boolean,
    photoFailed: Boolean,
    covers: List<Any>,
    onChange: (Draft) -> Unit,
    onTake: () -> Unit,
    onPick: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    var asking by remember { mutableStateOf(false) }
    val leave = { if (changed) asking = true else onBack() }
    BackHandler(changed) { asking = true }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = { TextButton({ asking = false; onBack() }) { Text(stringResource(R.string.discard)) } },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.keep_writing)) } },
        )
    }

    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
    Scaffold(
        topBar = {
            BackBar(stringResource(if (new) R.string.manual else R.string.edit), leave) {
                Button(onSave, Modifier.padding(end = 12.dp), enabled = draft.title.isNotBlank() && !saving) {
                    Text(stringResource(if (new) R.string.add else R.string.save))
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).padding(20.dp), Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(covers, draft.title, "", Modifier.size(140.dp).clip(MaterialTheme.shapes.large))
                    Column {
                        Text(stringResource(R.string.cover), style = MaterialTheme.typography.titleMedium)
                        FilledTonalButton(onTake, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cover_take)) }
                        OutlinedButton(onPick, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cover_pick)) }
                        if (draft.photo != null) {
                            TextButton({ onChange(draft.copy(photo = null)) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cover_remove)) }
                        }
                    }
                }
                if (photoFailed) Text(stringResource(R.string.cover_failed), color = MaterialTheme.colorScheme.error)

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(Format.VINYL to R.string.vinyl, Format.CD to R.string.cd).forEachIndexed { index, (value, label) ->
                        SegmentedButton(draft.format == value, { onChange(draft.with(value)) }, SegmentedButtonDefaults.itemShape(index, 2)) {
                            Text(stringResource(label))
                        }
                    }
                }
                if (draft.format == Format.VINYL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(12, 10, 7).forEach { size ->
                            val chosen = draft.size == size
                            FilterChip(chosen, { onChange(draft.copy(size = size.takeUnless { chosen })) }, { Text("$size\"") })
                        }
                    }
                }
                Field(R.string.title, draft.title, words) { onChange(draft.copy(title = it)) }
                Field(R.string.artist, draft.artist, words) { onChange(draft.copy(artist = it)) }

                Tracks(draft, onChange)

                Text(stringResource(R.string.details), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                val digits = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                Field(R.string.year, draft.year, digits) { new -> onChange(draft.copy(year = new.filter(Char::isDigit).take(4))) }
                Field(R.string.record_label, draft.label, words) { onChange(draft.copy(label = it)) }
                Field(
                    R.string.catalog_number, draft.catalogNumber,
                    KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
                ) { onChange(draft.copy(catalogNumber = it)) }
                Field(R.string.barcode, draft.barcode, digits.copy(imeAction = ImeAction.Done)) { new ->
                    onChange(draft.copy(barcode = new.filter(Char::isDigit).take(14)))
                }
            }
        }
    }
}

@Composable
private fun Field(label: Int, text: String, keyboard: KeyboardOptions, onText: (String) -> Unit) = OutlinedTextField(
    text, onText, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, singleLine = true, keyboardOptions = keyboard,
)

@Composable
private fun Tracks(draft: Draft, onChange: (Draft) -> Unit) {
    var focused by remember { mutableStateOf<Int?>(null) }
    fun add(side: Int, after: Int? = null) {
        val (new, key) = draft.addLine(side, after)
        focused = key
        onChange(new)
    }
    val vinyl = draft.format == Format.VINYL
    Text(stringResource(R.string.tracks), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.tracks_hint),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    draft.sides.forEachIndexed { side, lines ->
        if (vinyl || draft.sides.size > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (vinyl) stringResource(R.string.side, draft.sideName(side)) else stringResource(R.string.disc_number, side + 1),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                )
                // One with tracks on it isn't thrown away by a slip of the finger.
                if (draft.sides.size > 1 && lines.all { it.title.isBlank() }) {
                    IconAction(R.drawable.ic_close, stringResource(R.string.side_remove)) { onChange(draft.removeSide(side)) }
                }
            }
        }
        lines.forEachIndexed { index, line ->
            key(line.key) {
                TrackLine(
                    draft.number(side, index), line, focused == line.key,
                    onChange = { new ->
                        // A list pasted from elsewhere, or the Enter of a real keyboard.
                        if ('\n' !in new.title) onChange(draft.change(side, new))
                        else if (new.title.trim().lines().size > 1) onChange(draft.paste(side, line.key, new.title))
                        else add(side, line.key)
                    },
                    onNext = { add(side, line.key) },
                    onRemove = { onChange(draft.remove(side, line.key)) },
                )
            }
        }
        FilledTonalButton({ add(side) }) { Text(stringResource(R.string.track_add)) }
    }
    if (draft.sides.last().isNotEmpty() && draft.sides.size < 20) {
        val next = draft.sides.size
        OutlinedButton({ onChange(draft.addSide()) }) {
            Text(
                if (vinyl) stringResource(R.string.side_add, draft.sideName(next)) else stringResource(R.string.disc_add, next + 1),
            )
        }
    }
}

@Composable
private fun TrackLine(
    number: String,
    line: Draft.Line,
    focused: Boolean,
    onChange: (Draft.Line) -> Unit,
    onNext: () -> Unit,
    onRemove: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focused) { if (focused) focus.requestFocus() }
    val length = stringResource(R.string.track_length, number)
    val title = stringResource(R.string.track_title, number)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(number, Modifier.widthIn(min = 28.dp), style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
            line.title, { onChange(line.copy(title = it)) },
            Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = title },
            placeholder = { Text(stringResource(R.string.title)) },
            maxLines = 1, // not a single line, which would swallow the new lines of a pasted list
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
        )
        OutlinedTextField(
            line.length, { new -> onChange(line.copy(length = new.filter(Char::isDigit).trimStart('0').take(6))) },
            Modifier.width(84.dp).semantics { contentDescription = length },
            placeholder = { Text("0:00") },
            singleLine = true,
            visualTransformation = Clock,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
        )
        IconAction(R.drawable.ic_close, stringResource(R.string.track_remove, number), onRemove)
    }
}

/** Shows 345 as 3:45, so that only digits are typed. */
private object Clock : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text.padStart(if (text.isEmpty()) 0 else 3, '0')
        val padding = digits.length - text.length
        fun colon(at: Int) = at > 0 && at < digits.length && (digits.length - at) % 2 == 0
        val shown = buildString { digits.forEachIndexed { i, digit -> if (colon(i)) append(':'); append(digit) } }
        val places = buildList { // of every digit, and the end
            var place = 0
            for (i in 0..digits.length) { if (i < digits.length && colon(i)) place++; add(place++) }
        }
        return TransformedText(AnnotatedString(shown), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = places[(offset + padding).coerceIn(0, digits.length)]
            override fun transformedToOriginal(offset: Int) =
                (places.indexOfFirst { it >= offset }.let { if (it < 0) digits.length else it } - padding).coerceIn(0, text.length)
        })
    }
}
