package io.github.andreche42.solco.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Found
import io.github.andreche42.solco.solco
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** @param text to begin with. From then on the field keeps its own and tells [onText]. */
@Composable
fun SearchField(text: String, onText: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    val field = rememberTextFieldState(text)
    val tell by rememberUpdatedState(onText)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { tell(it) } }
    TextField(
        field,
        modifier.fillMaxWidth(),
        placeholder = { Text(hint, maxLines = 1) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
        trailingIcon = {
            if (field.text.isNotEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.clear)) { field.clearText() }
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
        onKeyboardAction = { focus.clearFocus() },
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

private sealed interface Results {
    data object Start : Results
    data object Loading : Results
    data object Offline : Results
    data class Ready(val found: List<Found>) : Results
}

/** @param barcode of the disc in hand, when its code wasn't in the archive: it's kept with the disc */
@Composable
fun SearchScreen(barcode: String?, onBack: () -> Unit, onOpen: (Long) -> Unit, onManual: () -> Unit) {
    val app = LocalContext.current.solco
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<Results>(Results.Start) }
    var adding by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    LaunchedEffect(text.trim(), attempt) {
        if (text.trim().length < 2) {
            results = Results.Start
            return@LaunchedEffect
        }
        delay(500) // until the typing pauses
        results = Results.Loading
        results = try {
            Results.Ready(app.archive.byName(text))
        } catch (_: IOException) {
            Results.Offline
        }
    }

    fun add(found: Found, format: Format) {
        adding = true
        scope.launch {
            try {
                val mine = app.collection.withRelease(found.releaseId)
                    ?: app.collection.add(app.archive.album(found, format, barcode))
                onOpen(mine.id)
            } catch (_: IOException) {
                results = Results.Offline
            } finally {
                adding = false
            }
        }
    }

    Scaffold(topBar = { BackBar(stringResource(R.string.by_name), onBack) }) { inner ->
        Column(
            Modifier.fillMaxSize().padding(top = inner.calculateTopPadding()).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SearchField(
                text, { text = it }, stringResource(R.string.search_hint),
                Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 8.dp).focusRequester(focus),
            )
            val state = if (adding) Results.Loading else results
            if (state is Results.Ready && state.found.isNotEmpty()) {
                LazyColumn(
                    Modifier.widthIn(max = 640.dp),
                    contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, inner.calculateBottomPadding() + 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.found, key = { it.releaseId }) { found ->
                        FoundRow(found, remember(found) { app.covers.of(found) }, true, { add(found, it) })
                    }
                    item { Box(Modifier.fillMaxWidth(), Alignment.Center) { ManualButton(onManual) } }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    Arrangement.spacedBy(16.dp),
                    Alignment.CenterHorizontally,
                ) {
                    when (state) {
                        Results.Loading -> {
                            TurningRecord(Modifier.padding(top = 32.dp).size(96.dp))
                            Text(stringResource(R.string.looking_up))
                        }
                        Results.Offline -> Message(stringResource(R.string.offline_title), stringResource(R.string.offline_detail)) {
                            Button({ attempt++ }) { Text(stringResource(R.string.retry)) }
                        }
                        else -> {
                            val start = state == Results.Start
                            Text(
                                stringResource(if (start) R.string.search_start else R.string.search_nothing),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            ManualButton(onManual)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualButton(onClick: () -> Unit) = TextButton(onClick) { Text(stringResource(R.string.manual)) }

/** For discs no archive knows about. */
@Composable
fun ManualScreen(barcode: String?, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val app = LocalContext.current.solco
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf("") }
    var artist by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf("") }
    var format by rememberSaveable { mutableStateOf(Format.VINYL) }
    var saving by remember { mutableStateOf(false) }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)

    Scaffold(topBar = { BackBar(stringResource(R.string.manual), onBack) }) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).padding(20.dp), Arrangement.spacedBy(16.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(Format.VINYL to R.string.vinyl, Format.CD to R.string.cd).forEachIndexed { index, (value, label) ->
                        SegmentedButton(format == value, { format = value }, SegmentedButtonDefaults.itemShape(index, 2)) {
                            Text(stringResource(label))
                        }
                    }
                }
                OutlinedTextField(
                    title, { title = it }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.title)) }, singleLine = true, keyboardOptions = words,
                )
                OutlinedTextField(
                    artist, { artist = it }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.artist)) }, singleLine = true, keyboardOptions = words,
                )
                OutlinedTextField(
                    year, { new -> year = new.filter { it.isDigit() }.take(4) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.year)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                )
                Row(Modifier.fillMaxWidth(), Arrangement.End) {
                    Button(
                        {
                            saving = true
                            scope.launch {
                                val disc = Disc(
                                    title = title.trim(), artist = artist.trim(), format = format,
                                    year = year.toIntOrNull(), barcode = barcode,
                                )
                                onOpen(app.collection.add(Album(disc, emptyList())).id)
                            }
                        },
                        enabled = title.isNotBlank() && !saving,
                    ) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}
