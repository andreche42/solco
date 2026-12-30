package io.github.andreche42.solco.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Found
import io.github.andreche42.solco.solco
import java.util.concurrent.Executors

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
fun ScanScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, onSearch: (String) -> Unit, onManual: (String) -> Unit, model: ScanModel = viewModel()) {
    val context = LocalContext.current
    val view = LocalView.current
    val state by model.state.collectAsStateWithLifecycle()
    var typing by rememberSaveable { mutableStateOf(false) }
    var torch by rememberSaveable { mutableStateOf(false) }

    fun isAllowed() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(isAllowed()) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        allowed = granted
        // Without a reason to give, Android didn't ask at all: only its settings page can help.
        if (!granted && context.activity()?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false) {
            context.open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}")
        }
    }
    LifecycleResumeEffect(Unit) {
        allowed = isAllowed()
        onPauseOrDispose { }
    }
    LaunchedEffect(state) {
        if (state is Scan.Looking) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (state is Scan.Added) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
    BackHandler(state !is Scan.Ready) { model.reset() }

    ScanContent(
        state = state,
        allowed = allowed,
        torch = torch,
        onTorch = { torch = it },
        covers = context.solco.covers.let { covers -> { disc -> covers.of(disc) } },
        foundCovers = context.solco.covers.let { covers -> { found -> covers.of(found) } },
        onBack = onBack,
        onAllow = { ask.launch(Manifest.permission.CAMERA) },
        onType = { typing = true },
        onOpen = onOpen,
        onSearch = onSearch,
        onManual = onManual,
        onChoose = model::choose,
        onUndo = model::undo,
        onClose = model::reset,
        camera = { CameraView(torch, model::onSeen) },
    )
    if (typing) TypeCode({ typing = false }) { model.onTyped(it).also { valid -> if (valid) typing = false } }
}

@Composable
fun ScanContent(
    state: Scan,
    allowed: Boolean,
    torch: Boolean,
    onTorch: (Boolean) -> Unit,
    covers: (Disc) -> List<Any>,
    foundCovers: (Found) -> List<Any>,
    onBack: () -> Unit,
    onAllow: () -> Unit,
    onType: () -> Unit,
    onOpen: (Long) -> Unit,
    onSearch: (String) -> Unit,
    onManual: (String) -> Unit,
    onChoose: (String, Found, Format) -> Unit,
    onUndo: (Disc) -> Unit,
    onClose: () -> Unit,
    camera: @Composable () -> Unit,
) {
    val dark = if (allowed) Color.Black else MaterialTheme.colorScheme.surface
    val ink = if (allowed) Color.White else MaterialTheme.colorScheme.onSurface
    Scaffold(
        containerColor = dark,
        contentColor = ink,
        topBar = {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
                    Spacer(Modifier.weight(1f))
                    IconAction(R.drawable.ic_keyboard, stringResource(R.string.type_code), onType)
                    if (allowed) {
                        IconToggleButton(
                            torch, onTorch,
                            colors = IconButtonDefaults.iconToggleButtonColors(
                                contentColor = Color.White,
                                checkedContainerColor = Color.White,
                                checkedContentColor = Color.Black,
                            ),
                        ) { Icon(painterResource(R.drawable.ic_flash), stringResource(R.string.torch)) }
                    }
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize()) {
            if (allowed) {
                camera()
                Frame(state)
            } else {
                Message(
                    stringResource(R.string.camera_title),
                    stringResource(R.string.camera_detail),
                    Modifier.align(Alignment.Center).padding(inner),
                    art = {
                        Icon(
                            painterResource(R.drawable.ic_barcode), null, Modifier.size(96.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                ) {
                    Button(onAllow) { Text(stringResource(R.string.camera_allow)) }
                    TextButton(onType) { Text(stringResource(R.string.type_code)) }
                }
            }
            AnimatedContent(
                state,
                Modifier.align(Alignment.BottomCenter),
                transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut()) },
                contentAlignment = Alignment.BottomCenter,
                label = "answer",
            ) { shown ->
                if (shown == Scan.Ready) {
                    Box(Modifier.fillMaxWidth())
                } else {
                    Answer(shown, covers, foundCovers, onOpen, onSearch, onManual, onChoose, onUndo, onClose)
                }
            }
        }
    }
}

/** A window on the camera, wide like a barcode. It tightens once there is a code. */
@Composable
private fun Frame(state: Scan) {
    val color = MaterialTheme.colorScheme.primaryContainer
    val tight by animateFloatAsState(if (state is Scan.Ready) 1f else 0.9f, spring(dampingRatio = 0.5f), label = "frame")
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val width = minOf(size.width * 0.82f, 420.dp.toPx()) * tight
        val window = Size(width, width * 0.58f)
        val corner = Offset((size.width - window.width) / 2, size.height * 0.36f - window.height / 2)
        val round = CornerRadius(28.dp.toPx())
        drawRect(Color.Black.copy(alpha = 0.55f))
        drawRoundRect(Color.Transparent, corner, window, round, blendMode = BlendMode.Clear)
        drawRoundRect(color, corner, window, round, style = Stroke(4.dp.toPx()))
    }
    if (state is Scan.Ready) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 72.dp), Alignment.BottomCenter) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
                Text(
                    stringResource(R.string.scan_hint),
                    Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun Answer(
    state: Scan,
    covers: (Disc) -> List<Any>,
    foundCovers: (Found) -> List<Any>,
    onOpen: (Long) -> Unit,
    onSearch: (String) -> Unit,
    onManual: (String) -> Unit,
    onChoose: (String, Found, Format) -> Unit,
    onUndo: (Disc) -> Unit,
    onClose: () -> Unit,
) {
    Surface(
        Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
            when (state) {
                Scan.Ready -> {}
                is Scan.Looking -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TurningRecord(Modifier.size(56.dp))
                    Column {
                        Text(stringResource(R.string.looking_up), style = MaterialTheme.typography.titleMedium)
                        Text(state.code, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                is Scan.Added -> {
                    val vinyl = state.disc.format == Format.VINYL
                    DiscAnswer(state.disc, covers(state.disc), stringResource(if (vinyl) R.string.added_vinyl else R.string.added_cd))
                    Text(
                        stringResource(R.string.scan_next),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Actions {
                        TextButton({ onUndo(state.disc) }) { Text(stringResource(R.string.undo)) }
                        Button({ onOpen(state.disc.id) }) { Text(stringResource(R.string.open)) }
                    }
                }
                is Scan.Already -> {
                    val vinyl = state.disc.format == Format.VINYL
                    DiscAnswer(state.disc, covers(state.disc), stringResource(if (vinyl) R.string.already_vinyl else R.string.already_cd))
                    Actions { Button({ onOpen(state.disc.id) }) { Text(stringResource(R.string.open)) } }
                }
                is Scan.Choose -> {
                    Heading(stringResource(R.string.choose_title), stringResource(R.string.choose_detail))
                    Column(
                        Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        Arrangement.spacedBy(10.dp),
                    ) {
                        state.found.forEach { found ->
                            FoundRow(found, remember(found) { foundCovers(found) }, true, { onChoose(state.code, found, it) })
                        }
                    }
                    Actions { TextButton(onClose) { Text(stringResource(R.string.cancel)) } }
                }
                is Scan.NotFound -> {
                    Heading(stringResource(R.string.not_found_title), stringResource(R.string.not_found_detail))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Button({ onSearch(state.code) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.by_name)) }
                        FilledTonalButton({ onManual(state.code) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.manual)) }
                        TextButton(onClose) { Text(stringResource(R.string.cancel)) }
                    }
                }
                is Scan.Offline -> {
                    Heading(stringResource(R.string.offline_title), stringResource(R.string.offline_detail))
                    Actions {
                        TextButton(onClose) { Text(stringResource(R.string.cancel)) }
                        FilledTonalButton(state.retry) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscAnswer(disc: Disc, covers: List<Any>, message: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Sleeve(disc.format, covers, "", "", Modifier.size(116.dp, 100.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(message, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(disc.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                disc.artist.ifBlank { stringResource(R.string.unknown_artist) },
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Heading(title: String, detail: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Actions(content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) { content() }

@Composable
private fun TypeCode(onClose: () -> Unit, onCode: (String) -> Boolean) {
    val code = rememberTextFieldState()
    var refused by remember { mutableStateOf<String?>(null) }
    val wrong = refused == code.text.toString()
    val done = { code.text.toString().let { if (!onCode(it)) refused = it } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.type_code)) },
        text = {
            OutlinedTextField(
                code,
                inputTransformation = {
                    val typed = asCharSequence().toString()
                    val digits = typed.filter { it.isDigit() }.take(13)
                    if (digits != typed) replace(0, length, digits)
                },
                supportingText = { Text(stringResource(if (wrong) R.string.wrong_code else R.string.type_code_detail)) },
                isError = wrong,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                onKeyboardAction = { done() },
            )
        },
        confirmButton = { Button(done, enabled = code.text.length >= 8) { Text(stringResource(R.string.look_up)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraView(torch: Boolean, onSeen: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context) }
    DisposableEffect(owner) {
        val thread = Executors.newSingleThreadExecutor()
        // The codes on records and CDs, and nothing else: no QR codes from the stickers.
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_UPC_A, Barcode.FORMAT_EAN_8)
                .build(),
        )
        controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        controller.setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        // The default 640x480 is too coarse for the thin bars of a CD.
        controller.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(android.util.Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
            )
            .build()
        controller.setImageAnalysisAnalyzer(thread) { frame ->
            val image = frame.image
            if (image == null) {
                frame.close()
            } else {
                scanner.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
                    .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue }?.let(onSeen) }
                    .addOnCompleteListener { frame.close() }
            }
        }
        controller.bindToLifecycle(owner)
        onDispose {
            controller.unbind()
            controller.clearImageAnalysisAnalyzer()
            scanner.close()
            thread.shutdown()
        }
    }
    LaunchedEffect(torch) { controller.enableTorch(torch) }
    AndroidView({ PreviewView(it).apply { this.controller = controller } }, Modifier.fillMaxSize().background(Color.Black))
}
