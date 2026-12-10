package com.squeeze.app.ui.scan

import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.statusBarsPadding
import com.squeeze.core.text.latinDigits

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.SystemClock
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview as CameraPreview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import com.squeeze.app.ui.components.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.audio.LocalSoundEngine
import com.squeeze.app.scan.DetectionFailure
import com.squeeze.core.audio.Cue
import com.squeeze.core.bodycomp.VisualAssessment
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.HeroMetric
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.Sex
import com.squeeze.core.scan.BodyPartMap
import com.squeeze.core.scan.NeckRefusal
import com.squeeze.core.scan.ScanFraming
import com.squeeze.core.scan.ScanSite
import com.squeeze.core.scan.ScanWarning
import com.squeeze.core.scan.ShapeIndices
import com.squeeze.core.scan.SilhouetteBodyFat
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Guided two-photograph body scan.
 *
 * No captured photo is ever displayed back or written to disk. Images exist only long
 * enough for inference; what survives is a set of circumferences.
 */
@Composable
fun ScanScreen(
    onFinished: () -> Unit,
    onClose: () -> Unit = {},
    onTurnScan: ((Double?) -> Unit)? = null,
    onVideoCheck: ((Double?) -> Unit)? = null,
    viewModel: ScanViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Kept for permission checks only; photo decoding lives in the ViewModel now so the
    // upload path has visible states end to end.

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    // Android stops showing the permission dialog after a second "Don't allow", and the
    // request then returns false instantly. Without this the camera button did nothing at all;
    // with it, the button opens the app's settings page where the camera can be allowed.
    var cameraBlocked by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        val activity = context.findActivity()
        cameraBlocked = !granted && activity != null &&
            !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }

    // Android's own question appears once when the scan opens, instead of a button to ask
    // for it. Saying no leaves uploading a photo, which needs no camera.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // Coming back from the settings page with the camera allowed should just work.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (hasCameraPermission) cameraBlocked = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.saved) { if (state.saved) onFinished() }

    when (state.step) {
        ScanStep.WEIGHT -> WeightStep(
            onClose = onClose,
            knownWeightKg = state.knownWeightKg,
            heightCm = state.profileHeightCm,
            onConfirm = viewModel::confirmWeight,
            onTurnScan = onTurnScan,
            onVideoCheck = onVideoCheck,
        )

        ScanStep.OPTIONAL_EXTRAS -> OptionalExtrasStep(
            hasSide = state.hasSide,
            hasBack = state.hasBack,
            onMeasureNow = viewModel::measureNow,
            onAddSide = viewModel::addSidePhoto,
            onAddBack = viewModel::addBackPhoto,
        )

        ScanStep.FRONT, ScanStep.SIDE, ScanStep.BACK -> CaptureStep(
            step = state.step,
            onClose = onClose,
            failure = state.failure,
            profileMissing = state.profileMissing,
            hasCameraPermission = hasCameraPermission,
            onRequestCamera = {
                if (cameraBlocked) {
                    context.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                } else {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            cameraBlocked = cameraBlocked,
            onCapture = viewModel::onPhotoCaptured,
            onExtraShots = viewModel::onExtraFrontShots,
            onPhotoPicked = viewModel::onPhotoPicked,
            onCheckFraming = viewModel::checkFraming,
        )

        ScanStep.ANALYSING -> state.scanner?.let { AiScannerView(it) } ?: AnalysingStep()

        ScanStep.RESULT -> ResultStep(
            state = state,
            onSave = viewModel::save,
            onRetake = viewModel::restart,
        )
    }
}

/**
 * The first thing a scan asks for, before the camera.
 *
 * A weight used to be an optional field on the result screen, collected after the photograph
 * and easy to skip. That made it look like a footnote, and it is not one: when the outline
 * cannot resolve the body — which is most photographs of most people, because the ratio the
 * method reads is flat across the lean range — the reported figure comes from height, weight
 * and sex. A scan taken without a weight cannot produce a figure about the person at all. It
 * falls back to the leanest number the method is allowed to claim, which is the same for
 * everybody who lands there.
 *
 * Prefilled with the last recorded weight, so the usual case is one tap. Skippable, because a
 * scan without a weight is worse than one with it and much better than one not taken.
 */
@Composable
private fun ScanModeCard(icon: String, title: String, sub: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(androidx.compose.ui.graphics.Color(0xFF0E1628), androidx.compose.ui.graphics.Color(0xFF143A6B)),
                ),
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(icon, fontSize = 28.sp, color = androidx.compose.ui.graphics.Color.White)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, fontWeight = FontWeight.ExtraBold, color = androidx.compose.ui.graphics.Color.White)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color(0xFF93A3C4))
        }
        com.squeeze.app.ui.components.Chevron(androidx.compose.ui.graphics.Color.White, 26.dp)
    }
}

/**
 * The start of a scan: the coach showing where to stand, today's weight as one big number,
 * and the other ways to scan underneath.
 */
@Composable
private fun WeightStep(
    onClose: () -> Unit,
    knownWeightKg: Double?,
    heightCm: Double? = null,
    onConfirm: (Double?) -> Unit,
    onTurnScan: ((Double?) -> Unit)? = null,
    onVideoCheck: ((Double?) -> Unit)? = null,
) {
    var weight by remember(knownWeightKg) {
        mutableStateOf(knownWeightKg?.let { "%.1f".format(java.util.Locale.ENGLISH, it) }.orEmpty())
    }
    // Which way to scan: 0 photos, 1 the 360 turn, 2 the coached video.
    var way by remember { mutableIntStateOf(0) }
    val gold = androidx.compose.ui.graphics.Color(0xFFF5C55E)
    val soft = androidx.compose.ui.graphics.Color(0xFFC9D6F0)
    val dark = com.squeeze.app.ui.theme.LocalIsDarkTheme.current
    val card = if (dark) com.squeeze.app.ui.theme.Brand.DarkCard else com.squeeze.app.ui.theme.Brand.Card
    val line = if (dark) com.squeeze.app.ui.theme.Brand.DarkLine else com.squeeze.app.ui.theme.Brand.Line
    // The last weight is in the field already. With none saved yet, plus and minus start
    // from a typical weight for the height, so reaching the right number takes few taps.
    fun nudge(by: Double) {
        val now = weight.toCm() ?: knownWeightKg ?: heightCm?.let { 22.5 * (it / 100.0) * (it / 100.0) - by } ?: 75.0
        val next = kotlin.math.round((now + by) * 10.0) / 10.0
        weight = "%.1f".format(java.util.Locale.ENGLISH, next.coerceIn(30.0, 300.0))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // The coach setting the phone up and stepping back: shown, not told.
        Box(Modifier.fillMaxWidth().height(340.dp)) {
            com.squeeze.app.ui.components.CoachClip(com.squeeze.app.R.raw.coach_scan_setup, Modifier.fillMaxSize(), poster = com.squeeze.app.R.drawable.coach2_quarter)
            Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to androidx.compose.ui.graphics.Color(0x8C07101F), 0.28f to androidx.compose.ui.graphics.Color.Transparent,
                        0.55f to androidx.compose.ui.graphics.Color(0xB3081C45), 0.82f to androidx.compose.ui.graphics.Color(0xF0081C45), 1f to MaterialTheme.colorScheme.background,
                    ),
                ),
            )
            GlassRound(androidx.compose.material.icons.Icons.Rounded.Close, onClose, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(16.dp))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("BODY SCAN", color = gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                Text("Stand where the coach shows you", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 4.dp))
                Text("Phone at chest height, then step back, head to feet.", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Today's weight: a big thin number on a fine ruler, the last one already in.
            val ink = com.squeeze.app.ui.components.Ink
            Row(Modifier.padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                com.squeeze.app.ui.components.Eyebrow("Weight today", Modifier.weight(1f))
                knownWeightKg?.let { com.squeeze.app.ui.components.Eyebrow(com.squeeze.app.i18n.tr("Last") + " · ⁦" + "%.1f".format(java.util.Locale.ENGLISH, it) + "⁩", color = ink.mute) }
            }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RoundStep("−") { nudge(-0.1) }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = weight,
                            onValueChange = { t -> weight = t.filter { it.isDigit() || it == '.' || it == ',' || it == '٫' }.take(5) },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = com.squeeze.app.ui.theme.Outfit,
                                fontSize = 64.sp,
                                fontWeight = FontWeight.ExtraLight,
                                letterSpacing = (-2).sp,
                                color = ink.text,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(ink.accent),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.Center) {
                                    if (weight.isEmpty()) androidx.compose.material3.Text("--.-", fontSize = 64.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.ExtraLight, color = ink.mute)
                                    inner()
                                }
                            },
                            modifier = Modifier.width(180.dp),
                        )
                        androidx.compose.material3.Text("kg", fontSize = 17.sp, color = ink.accent, modifier = Modifier.padding(bottom = 14.dp))
                    }
                    RoundStep("+") { nudge(0.1) }
                }
                // The ruler slides under the needle as the weight moves by tenths.
                val tenth = ((weight.toCm() ?: 0.0) * 10).toInt() % 10
                val major = ink.text
                val minor = ink.mute
                val needle = ink.accent
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                    val gap = size.width / 40f
                    val shift = tenth * gap
                    for (i in -2..42) {
                        val x = i * gap - shift
                        if (x < 0f || x > size.width) continue
                        val big = (i + 100) % 10 == 0
                        val h = if (big) 14.dp.toPx() else 7.dp.toPx()
                        drawLine(if (big) major.copy(alpha = 0.6f) else minor.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x, size.height - h), strokeWidth = 1.dp.toPx())
                    }
                    drawLine(needle, androidx.compose.ui.geometry.Offset(size.width / 2, size.height + 2f), androidx.compose.ui.geometry.Offset(size.width / 2, 0f), strokeWidth = 2.dp.toPx())
                }
            }
            Text(
                "Step on the scale in the morning before eating",
                style = MaterialTheme.typography.bodySmall,
                color = ink.sub,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            com.squeeze.app.ui.components.Eyebrow("Choose how", Modifier.padding(top = 10.dp))
            ScanWay(com.squeeze.app.ui.components.LineIcons.Scan, "3 photos", "Front, side and back · 30 s", card, line, selected = way == 0, badge = "FREE") { way = 0 }
            onTurnScan?.let { ScanWay(com.squeeze.app.ui.components.LineIcons.Compare, "360 turn", "One slow turn in front of the camera", card, line, selected = way == 1, crown = true) { way = 1 } }
            onVideoCheck?.let { ScanWay(com.squeeze.app.ui.components.LineIcons.Film, "Video with the coach", "Ten poses, one judges card", card, line, selected = way == 2, crown = true) { way = 2 } }

            Text(
                "Start the scan",
                color = androidx.compose.ui.graphics.Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .background(com.squeeze.app.ui.theme.Brand.Blue)
                    .clickable {
                        val kg = weight.toCm()
                        when (way) {
                            1 -> onTurnScan?.invoke(kg) ?: onConfirm(kg)
                            2 -> onVideoCheck?.invoke(kg) ?: onConfirm(kg)
                            else -> onConfirm(kg)
                        }
                    }
                    .padding(vertical = 16.dp),
            )
            Text(
                "Scan without weight",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { onConfirm(null) }.padding(vertical = 6.dp),
            )

            androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
        }
    }
}

/** A round minus or plus: a tap moves one step, holding it keeps going, faster. */
@Composable
private fun RoundStep(symbol: String, onClick: () -> Unit) {
    val step by androidx.compose.runtime.rememberUpdatedState(onClick)
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        step()
                        val repeat = scope.launch {
                            delay(400)
                            var gap = 120L
                            while (true) {
                                step()
                                delay(gap)
                                gap = (gap - 10).coerceAtLeast(40L)
                            }
                        }
                        tryAwaitRelease()
                        repeat.cancel()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Text(symbol, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface) }
}

@Composable
@Suppress("UNUSED_PARAMETER")
private fun ScanWay(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    sub: String,
    card: androidx.compose.ui.graphics.Color,
    line: androidx.compose.ui.graphics.Color,
    selected: Boolean = false,
    badge: String? = null,
    crown: Boolean = false,
    onClick: () -> Unit,
) {
    val ink = com.squeeze.app.ui.components.Ink
    Column {
        com.squeeze.app.ui.components.Hairline()
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = if (selected) ink.accent else ink.mute, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ink.text)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = ink.sub)
            }
            when {
                badge != null -> com.squeeze.app.ui.components.InkChip("Free", color = ink.good, fill = ink.good.copy(alpha = 0.14f))
                crown -> com.squeeze.app.ui.components.InkChip("Pro", color = ink.gold, fill = ink.gold.copy(alpha = 0.14f))
            }
            Box(
                Modifier.padding(start = 12.dp).size(20.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .border(if (selected) 6.dp else 1.5.dp, if (selected) ink.accent else ink.mute, androidx.compose.foundation.shape.CircleShape),
            )
        }
    }
}

/** A round glass button over the camera or the coach video. */
@Composable
private fun GlassRound(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(42.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(androidx.compose.ui.graphics.Color(0x8C07101F))
            .border(1.dp, androidx.compose.ui.graphics.Color(0x29FFFFFF), androidx.compose.foundation.shape.CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun CaptureStep(
    step: ScanStep,
    onClose: () -> Unit,
    failure: DetectionFailure?,
    profileMissing: Boolean,
    hasCameraPermission: Boolean,
    onRequestCamera: () -> Unit,
    cameraBlocked: Boolean,
    onCapture: (Bitmap) -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onExtraShots: (List<Bitmap>) -> Unit = {},
    /**
     * Judges a live preview frame, returning advice to fix or null when it is worth shooting.
     *
     * Suspending and supplied from outside because it runs the real detector: the point of
     * auto-capture is that the frame it fires on has already passed the same checks the scan
     * will apply afterwards, so a photo it takes cannot be rejected for framing.
     */
    onCheckFraming: suspend (Bitmap, Boolean) -> String?,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageCapture = remember { ImageCapture.Builder().build() }
    val scope = rememberCoroutineScope()
    val sound = LocalSoundEngine.current

    var useFrontCamera by remember { mutableStateOf(false) }
    var captureFailed by remember { mutableStateOf(false) }
    var timerSeconds by remember { mutableIntStateOf(DEFAULT_TIMER_SECONDS) }
    var countdown by remember { mutableIntStateOf(0) }

    // The coach leads by default: the photo takes itself once the pose is right.
    var autoDetect by remember(hasCameraPermission) { mutableStateOf(hasCameraPermission) }
    var framingHint by remember { mutableStateOf<String?>(null) }

    // Spoken guidance for the auto camera, on by default and remembered.
    val voicePrefs = remember { context.getSharedPreferences("squeeze_ui", android.content.Context.MODE_PRIVATE) }
    var voiceOn by remember { mutableStateOf(voicePrefs.getBoolean("voice_guide", true)) }
    val voice = remember { VoiceGuide(context) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    LaunchedEffect(autoDetect, voiceOn) {
        if (autoDetect && voiceOn) {
            delay(600)
            voice.say(
                if (step == ScanStep.SIDE) "Auto camera on. Turn side-on and step back so I can see you from head to feet."
                else "Auto camera on. Prop your phone up at chest height, then step back so I can see you from head to feet.",
                force = true,
            )
        } else {
            voice.stop()
        }
    }

    // Held so the zoom control has something to talk to. CameraControl only exists once a
    // camera is bound, so this is null until the provider callback has run.
    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }

    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            // Only the newest frame matters. Queueing them would mean the hint describes a
            // pose the user has already moved out of.
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? -> uri?.let(onPhotoPicked) }

    // The front photo is a burst of three, half a second apart; its girths are the median
    // of the three, so one breath or twist cannot move them. Side and back stay single.
    val burst = if (step == ScanStep.FRONT) 3 else 1
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    fun shoot() {
        captureFailed = false
        val shots = mutableListOf<Bitmap>()
        fun deliver() {
            if (shots.isEmpty()) {
                captureFailed = true
            } else {
                onExtraShots(shots.drop(1))
                onCapture(shots.first())
            }
        }
        fun take(n: Int) {
            imageCapture.takePicture(
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        // Only on a frame that actually decoded. A shutter sound for a capture
                        // that produced nothing would tell the user the opposite of the truth.
                        val bitmap = image.decodeToBitmap()
                        image.close()
                        if (bitmap != null) {
                            if (shots.isEmpty()) sound?.play(Cue.CAPTURE)
                            shots += bitmap
                        }
                        if (bitmap != null && n + 1 < burst) {
                            mainHandler.postDelayed({ take(n + 1) }, BURST_GAP_MS)
                        } else {
                            deliver()
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        // The step is unchanged when nothing was taken; the message says so,
                        // so the user taps again instead of waiting for a photo.
                        deliver()
                    }
                },
            )
        }
        take(0)
    }

    // Auto-detect: watch the preview and take the photo when the framing is actually right,
    // rather than making the user guess when to start a timer. The two failure modes this
    // removes are the two the scan cannot recover from — a body cut off at the feet, and a
    // body turned away from the lens — because both are decided before the shutter and no
    // amount of later arithmetic can undo either.
    LaunchedEffect(autoDetect, step) {
        if (!autoDetect) {
            imageAnalysis.clearAnalyzer()
            framingHint = null
            return@LaunchedEffect
        }

        var busy = false
        var lastCheck = 0L
        var goodStreak = 0

        imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(context)) { proxy ->
            val now = SystemClock.elapsedRealtime()
            // Two models per frame at preview rate would heat the phone and drop the
            // preview. A person getting into position does not move faster than this.
            if (busy || now - lastCheck < AUTO_DETECT_INTERVAL_MS) {
                proxy.close()
                return@setAnalyzer
            }
            lastCheck = now
            busy = true

            val frame = runCatching { proxy.toBitmap() }.getOrNull()
            val degrees = proxy.imageInfo.rotationDegrees
            proxy.close()

            if (frame == null) {
                busy = false
                return@setAnalyzer
            }

            scope.launch {
                val hint = onCheckFraming(frame.rotated(degrees), useFrontCamera)
                framingHint = hint
                if (voiceOn && hint != null && countdown == 0) voice.say(hint)

                if (hint == null) {
                    goodStreak++
                    // Consecutive good frames, not one. A single frame catches the moment an
                    // arm happens to swing clear and fires while the user is still walking
                    // into place.
                    if (goodStreak >= AUTO_DETECT_CONFIRMATIONS && countdown == 0) {
                        goodStreak = 0
                        busy = false

                        // The countdown re-checks the framing every second and abandons the
                        // shot if it breaks.
                        //
                        // It used to commit: once the count started, the shutter fired
                        // whatever happened next. That is the wrong half of the interval to
                        // stop watching. The user is three metres away and has just been told
                        // a photograph is coming — dropping an arm, turning to check the
                        // screen, shifting weight onto one leg are all things that happen in
                        // those three seconds, and every one of them is the framing error the
                        // detector had just confirmed was absent. An automatic capture that
                        // fires anyway is worse than a manual one, because nobody was
                        // watching when it went wrong.
                        var abandoned = false
                        countdown = AUTO_DETECT_COUNTDOWN_SECONDS
                        if (voiceOn) voice.say("Perfect. Hold still.", force = true)

                        while (countdown > 0) {
                            delay(1000)
                            if (framingHint != null) {
                                abandoned = true
                                break
                            }
                            countdown--
                            if (voiceOn && countdown > 0) voice.say("$countdown", force = true)
                        }

                        countdown = 0
                        if (!abandoned) {
                            shoot()
                            com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.SHUTTER)
                            if (voiceOn) voice.say("Got it.", force = true)
                        }
                        return@launch
                    }
                } else {
                    goodStreak = 0
                }
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (hasCameraPermission) {
            val previewView = remember { PreviewView(context) }

            // Binding belongs in an effect keyed on what it depends on, not in AndroidView's
            // update lambda. That lambda runs on every recomposition — every countdown tick,
            // every zoom nudge — and each run called unbindAll() and rebound the camera,
            // which is why the preview stuttered and the lens sometimes came back detached.
            LaunchedEffect(useFrontCamera, autoDetect) {
                val provider = ProcessCameraProvider.getInstance(context).awaitProvider()
                val preview = CameraPreview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                provider.unbindAll()
                camera = runCatching {
                    val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA
                    else CameraSelector.DEFAULT_BACK_CAMERA

                    // The analyser is only bound when the user asked for it. It runs the
                    // same pose and segmentation models the scan itself uses, which is not
                    // something to have running against the battery on every capture screen.
                    if (autoDetect) {
                        provider.bindToLifecycle(
                            lifecycleOwner, selector, preview, imageCapture, imageAnalysis,
                        )
                    } else {
                        provider.bindToLifecycle(
                            lifecycleOwner, selector, preview, imageCapture,
                        )
                    }
                }.getOrNull()
                zoomRatio = 1f

                // Focus and expose for the body, not the scene. Left to its own devices the
                // camera meters the whole frame, so a bright wall behind the subject pulls
                // the exposure down and flattens exactly the abdominal contrast the scan
                // needs to read. Metering on the centre — where the capture guide puts the
                // torso — costs nothing and sharpens the mask edge as well.
                camera?.let { bound ->
                    runCatching {
                        val factory = SurfaceOrientedMeteringPointFactory(1f, 1f)
                        val torso = factory.createPoint(0.5f, TORSO_METERING_Y)
                        bound.cameraControl.startFocusAndMetering(
                            FocusMeteringAction.Builder(torso, FocusMeteringAction.FLAG_AF)
                                .addPoint(torso, FocusMeteringAction.FLAG_AE)
                                .build(),
                        )
                    }
                }
            }

            // The camera is running: the screen stays awake.
            com.squeeze.app.ui.components.KeepScreenOn()
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    // Pinch to zoom, because the framing this method wants puts the phone
                    // several metres away and the body then occupies a fraction of a wide
                    // lens. Zooming in is also the least distorting way to fill the frame:
                    // it trades resolution for a longer effective focal length, where
                    // stepping closer instead adds the perspective error the scan warns
                    // about.
                    .pointerInput(camera) {
                        detectTransformGestures { _, _, gestureZoom, _ ->
                            val control = camera?.cameraControl ?: return@detectTransformGestures
                            val state = camera?.cameraInfo?.zoomState?.value
                                ?: return@detectTransformGestures
                            val next = (state.zoomRatio * gestureZoom)
                                .coerceIn(state.minZoomRatio, state.maxZoomRatio)
                            control.setZoomRatio(next)
                            zoomRatio = next
                        }
                    },
                factory = { previewView },
            )

            CaptureGuideOverlay()
            if (autoDetect && countdown == 0) LiveScanSweep()
            if (countdown > 0) CountdownOverlay(countdown)
        } else {
            CameraPermissionRequired(onRequest = onRequestCamera)
        }

        // Collapsed by default once the camera is live, expanded when it is not.
        //
        // The guide and the viewfinder want the same screen. Expanded over a preview it hid
        // the thing the user was trying to frame — they cannot copy a pose they cannot see
        // themselves failing to hold. But it has to be the first thing on an upload-only
        // screen, where there is no preview and nothing else explains what the photo needs.
        // So the default follows which of those the user is in, and either way it is one tap
        // to the other.
        var guideExpanded by remember(hasCameraPermission) { mutableStateOf(!hasCameraPermission) }

        Column(
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PoseHeader(step = step, onClose = onClose, holding = countdown > 0)
            // Nothing but the viewfinder while the camera is live and the guide is closed.
            //
            // Not even the step card. Somebody standing three metres away on a ten-second
            // timer is looking at one thing — whether they are in frame — and every panel
            // over the preview is a panel across the part of themselves they are checking.
            // The instructions have already been read by then; leaving them up trades the
            // only moment they matter for repeating something at the moment it does not.
            //
            // Failures and a missing height stay, because those are not instructions. They
            // are the reasons a capture will not work, and hiding them would leave someone
            // photographing themselves repeatedly for nothing.
            if (guideExpanded) {
                StepCard(step)
                PoseReference(step)
            }

            failure?.let { FailureCard(it) }

            if (profileMissing) {
                InfoCard(
                    "Add your height in Settings first.",
                )
            }
        }

        // The way back to the guide: an icon, in the corner, out of the frame's centre.
        // Small enough not to be a panel, present enough that the guide is never lost.
        if (hasCameraPermission) {
            FilledTonalIconButton(
                onClick = { guideExpanded = !guideExpanded },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 184.dp, end = 16.dp),
            ) {
                Icon(
                    imageVector = if (guideExpanded) Icons.Default.Close else Icons.Default.HelpOutline,
                    contentDescription = if (guideExpanded) "Hide the guide" else "How to stand",
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasCameraPermission) {
                // What the detector currently makes of the frame. Shown only while
                // auto-capture is armed, because otherwise it is a running commentary on a
                // photo the user has not asked to take.
                PoseCue(step = step, holding = countdown > 0)
                if (autoDetect) {
                    AiLiveBadge(framingHint)
                }

                if (captureFailed) {
                    Text(
                        "Missed it. Tap to try again.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = autoDetect,
                        onClick = { autoDetect = !autoDetect },
                        leadingIcon = if (autoDetect) {
                            { Icon(Icons.Default.Visibility, null, Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        label = { Text("Auto") },
                    )
                    if (autoDetect) {
                        FilterChip(
                            selected = voiceOn,
                            onClick = {
                                voiceOn = !voiceOn
                                voicePrefs.edit().putBoolean("voice_guide", voiceOn).apply()
                            },
                            leadingIcon = {
                                Icon(
                                    if (voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text("Voice") },
                        )
                    }

                    // Two fixed steps rather than a slider. The useful zooms here are "as
                    // wide as possible" and "framed on the body from across the room", and a
                    // slider invites fiddling with a setting that has one right answer per
                    // room.
                    ZOOM_STEPS.forEach { ratio ->
                        val control = camera?.cameraControl
                        val supported = camera?.cameraInfo?.zoomState?.value
                            ?.let { ratio <= it.maxZoomRatio } ?: false
                        if (!supported) return@forEach

                        FilterChip(
                            selected = zoomRatio in (ratio - 0.05f)..(ratio + 0.05f),
                            onClick = {
                                control?.setZoomRatio(ratio)
                                zoomRatio = ratio
                            },
                            label = { Text("%.0f×".format(ratio)) },
                        )
                    }
                }

                // A self-timer is not a nicety here: the framing that produces a good
                // measurement puts the user metres from the phone, where the shutter is out
                // of reach. Without it, every self-captured scan is taken at arm's length,
                // which is exactly the framing the method handles worst.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TIMER_OPTIONS.forEach { seconds ->
                        FilterChip(
                            selected = timerSeconds == seconds,
                            onClick = { timerSeconds = seconds },
                            leadingIcon = if (timerSeconds == seconds) {
                                { Icon(Icons.Default.Timer, null, Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            label = { Text(if (seconds == 0) "Off" else "${seconds}s") },
                        )
                    }
                }

                // Upload, a large round shutter, switch camera: the camera app layout people
                // already know, with the shutter where the thumb rests.
                val capture = {
                    if (countdown == 0) {
                        if (timerSeconds == 0) {
                            shoot()
                        } else {
                            scope.launch {
                                countdown = timerSeconds
                                while (countdown > 0) {
                                    delay(1000)
                                    countdown--
                                }
                                shoot()
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = com.squeeze.app.i18n.tr("Upload a photo"))
                    }
                    Box(
                        Modifier
                            .size(84.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .border(4.dp, Color.White, androidx.compose.foundation.shape.CircleShape)
                            .clickable(
                                enabled = countdown == 0,
                                onClickLabel = when (step) {
                                    ScanStep.SIDE -> "Capture side"
                                    ScanStep.BACK -> "Capture back"
                                    else -> "Capture front"
                                },
                                onClick = capture,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(66.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(if (countdown > 0) MaterialTheme.colorScheme.primary else Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (countdown > 0) {
                                Text("$countdown", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                            }
                        }
                    }
                    FilledTonalIconButton(onClick = { useFrontCamera = !useFrontCamera }, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = com.squeeze.app.i18n.tr("Switch camera"))
                    }
                }
                Text(
                    "Analysed and kept on this phone.",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            // The permission prompt lives behind this column, in the space the camera preview
            // would occupy, and this column is tall enough to cover it — so on a device that
            // has not granted the camera there was no way to reach "Allow camera" at all, and
            // the screen offered only an upload. The ask belongs in the same stack as the
            // actions it unlocks.
            if (!hasCameraPermission) {
                if (cameraBlocked) {
                    Text(
                        "Allow the camera in Settings, or pick a photo.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }

            if (!hasCameraPermission) OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, Modifier.size(18.dp))
                Text(
                    text = when (step) {
                        ScanStep.SIDE -> "Upload side photo"
                        ScanStep.BACK -> "Upload back photo"
                        else -> "Upload front photo"
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/**
 * Under the result: the change since the last check in, a gold card when it is the lowest
 * yet, and lean mass, fat mass and FFMI from today's weight.
 */
@Composable
private fun ResultProgress(percent: Double, previous: List<Pair<Long, Double>>, weightKg: Double?, heightCm: Double?) {
    val gold = Color(0xFFF5C55E)
    val green = Color(0xFF34D399)
    val dark = com.squeeze.app.ui.theme.LocalIsDarkTheme.current
    val card = if (dark) com.squeeze.app.ui.theme.Brand.DarkCard else com.squeeze.app.ui.theme.Brand.Card
    val line = if (dark) com.squeeze.app.ui.theme.Brand.DarkLine else com.squeeze.app.ui.theme.Brand.Line
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        previous.maxByOrNull { it.first }?.let { (_, last) ->
            val delta = percent - last
            val down = delta < 0
            Text(
                com.squeeze.app.i18n.tr("{0} since your last check in").replace(
                    "{0}",
                    "⁦" + (if (down) "▼ " else "▲ ") + "%.1f%%".format(kotlin.math.abs(delta)) + "⁩",
                ),
                color = if (down) green else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background((if (down) green else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        if (previous.isNotEmpty() && percent < previous.minOf { it.second }) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2A1F06), card)))
                    .border(1.5.dp, gold, RoundedCornerShape(22.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(gold, Color(0xFF9C6B12)))),
                    contentAlignment = Alignment.Center,
                ) { Icon(com.squeeze.app.ui.components.LineIcons.Award, contentDescription = null, tint = Color(0xFF1A1408), modifier = Modifier.size(20.dp)) }
                Column(Modifier.padding(start = 12.dp)) {
                    Text("NEW RECORD", color = gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                    Text("Your lowest body fat yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        if (weightKg != null && weightKg in 30.0..300.0) {
            val fat = weightKg * percent / 100.0
            val lean = weightKg - fat
            val ffmi = heightCm?.let { lean / ((it / 100.0) * (it / 100.0)) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card).border(1.dp, line, RoundedCornerShape(20.dp)).padding(vertical = 12.dp),
            ) {
                ResultFigure("⁦%.1f kg⁩".format(lean), "lean mass", Modifier.weight(1f))
                ResultFigure("⁦%.1f kg⁩".format(fat), "fat mass", Modifier.weight(1f))
                ffmi?.let { ResultFigure("%.1f".format(it), "FFMI", Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ResultFigure(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The pose header: back, a bar per pose, which pose this is, and the coach doing it. */
@Composable
private fun PoseHeader(step: ScanStep, onClose: () -> Unit, holding: Boolean) {
    val gold = Color(0xFFF5C55E)
    val index = when (step) {
        ScanStep.SIDE -> 1
        ScanStep.BACK -> 2
        else -> 0
    }
    val (name, clip, poster) = when (step) {
        ScanStep.SIDE -> Triple("Side pose", com.squeeze.app.R.raw.coach_pose_side, com.squeeze.app.R.drawable.coach2_side)
        ScanStep.BACK -> Triple("Back pose", com.squeeze.app.R.raw.coach_pose_back_flexed, com.squeeze.app.R.drawable.coach2_back)
        else -> Triple("Front pose", com.squeeze.app.R.raw.coach_pose_front, com.squeeze.app.R.drawable.coach2_front)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassRound(Icons.AutoMirrored.Rounded.ArrowBack, onClose)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) { i ->
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50))
                            .background(if (i <= index) gold else Color.White.copy(alpha = 0.22f)),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.Top) {
            Text(
                com.squeeze.app.i18n.tr("{0} of 3").replace("{0}", "⁦${index + 1}⁩") + " · " + com.squeeze.app.i18n.tr(name),
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x8C07101F)).border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 7.dp),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            // The coach doing this pose, small, so the user copies it from across the room.
            Box(
                Modifier.size(width = 84.dp, height = 112.dp).clip(RoundedCornerShape(18.dp))
                    .border(1.5.dp, if (holding) gold else gold.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
            ) {
                com.squeeze.app.ui.components.CoachClip(clip, Modifier.fillMaxSize(), poster = poster)
            }
        }
    }
}

/** One line of what to do in this pose, and HOLD once the coach has it. */
@Composable
private fun PoseCue(step: ScanStep, holding: Boolean) {
    val gold = Color(0xFFF5C55E)
    val cue = when (step) {
        ScanStep.SIDE -> "Turn to your right side, arms forward"
        ScanStep.BACK -> "Back to the camera, arms a hand away"
        else -> "Face the camera, arms a hand away"
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x9907101F))
            .border(1.dp, if (holding) gold else Color(0x29FFFFFF), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(if (holding) "HOLD" else "POSE", color = gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
        Text(cue, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun StepCard(step: ScanStep) {
    val (number, title, detail) = when (step) {
        ScanStep.SIDE -> Triple(2, "Turn side-on", "Arms forward so your stomach outline is clear.")
        ScanStep.BACK -> Triple(3, "Turn around", "Same pose as the front, back to the camera.")
        else -> Triple(1, "Face the camera", "Head to feet, plain background, soft light.")
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (step == ScanStep.FRONT) "PHOTO 1 · REQUIRED" else "PHOTO $number · OPTIONAL",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { i ->
                    Box(
                        Modifier
                            .size(width = if (i + 1 == number) 22.dp else 8.dp, height = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (i + 1 <= number) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                            ),
                    )
                }
            }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CameraPermissionRequired(onRequest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Camera access", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Use the camera or pick two photos. They stay on this phone.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun InfoCard(body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Text(body, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun FailureCard(failure: DetectionFailure) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Could not measure that photo", style = MaterialTheme.typography.titleSmall)
            Text(
                // Every message names something the user can change. "Detection failed" is
                // useless; "step back so your feet are in frame" is actionable.
                text = when (failure) {
                    DetectionFailure.NoPersonDetected ->
                        "We couldn't find you. Step fully into frame."

                    DetectionFailure.BodyNotFullyVisible ->
                        "Frame from your shoulders to below your navel."

                    DetectionFailure.PoseImplausible ->
                        "Stand upright and square to the camera, arms slightly away from your sides."

                    DetectionFailure.SegmentationFailed ->
                        "Try a plainer background and softer light."

                    DetectionFailure.BodyCropped ->
                        "Frame from your shoulders to below your navel."

                    DetectionFailure.PhotoUnreadable ->
                        "That photo won't open. Try another."

                    DetectionFailure.ScaleUnreliable ->
                        "Try a plainer background."

                    // Carries its own advice: the check knows which way the pose was off,
                    // and "stand square" alone would not say what to correct.
                    is DetectionFailure.NotFacingCamera -> failure.advice
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun AnalysingStep() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text("Measuring", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Running on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * What the part model actually did, in one sentence, appended to a neck failure.
 *
 * **Why this is on a user's screen at all.** The neck is the one measurement that decides
 * whether this app produces a reading or prints a constant, and it has now failed three times
 * for three different reasons that were indistinguishable from the outside: the model refused,
 * the model was overruled by the silhouette, and the model measured the top of a trapezius.
 * Each time the only evidence was a single centimetre figure, and each time a diagnosis was
 * made from it that turned out to be wrong.
 *
 * The ratio to the face settles it in one glance. A neck measures about nine tenths of bare
 * face width — 0.92 and 0.83 on the two readings taken from a real photograph through this
 * pipeline. A figure near or above 1.3 is shoulder. And "no mask" is a different failure from
 * "a mask that found nothing", which no wording of the sentence above could distinguish.
 */
private fun neckProvenance(state: ScanUiState): String {
    val reading = state.neckReading
    return when {
        !state.partMaskRead ->
            " The part model did not run on this photo, so that figure came from your " +
                "outline, which cannot tell a neck from the hair and shoulders around it."

        reading == null ->
            " The part model ran and found no bare neck between your chin and your shoulders."

        else ->
            (
                " The part model read it at %.3f of the frame against a face of %.3f, a " +
                    "ratio of %.2f, where a neck is about 0.9, and %.0f%% of the band was " +
                    "bare skin. Waist: %s of the frame by the outline, %s by the part model."
                )
                .format(
                    reading.widthFraction,
                    reading.faceWidthFraction,
                    if (reading.faceWidthFraction > 0.0) {
                        reading.widthFraction / reading.faceWidthFraction
                    } else {
                        0.0
                    },
                    reading.bandCoverage * 100.0,
                    state.silhouetteWaistFraction?.let { "%.3f".format(it) } ?: "none",
                    reading.waistWidthFraction?.let { "%.3f".format(it) } ?: "none",
                )
    }
}

/** Below this share of bare skin at the midsection, the body is under clothing. */
private const val COVERED_BELOW = 0.25

@Composable
private fun CoveredResult(onRetake: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.Text("👕", fontSize = 56.sp)
        Text(
            "Your body is under clothing",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Text(
            "A body read needs your midsection in view. Shorts, top off or lifted, whole body in frame, arms a hand away from your sides.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Button(
            onClick = onRetake,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        ) { Text("Retake", fontWeight = FontWeight.ExtraBold) }
    }
}

@Composable
private fun ResultStep(
    state: ScanUiState,
    onSave: (Circumferences, Double?, Double?, Double?) -> Unit,
    onRetake: () -> Unit,
) {
    com.squeeze.app.ui.components.SecureScreen()
    val result = state.result ?: return
    // The reading is in: one strong heartbeat, once per result.
    val beatContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(result) {
        com.squeeze.app.audio.GymSounds.play(beatContext, com.squeeze.app.audio.GymSound.HEARTBEAT)
    }
    // A body under clothing gives no number at all. Every method here reads the outline or
    // the skin, and through a hoodie both are the hoodie's: a reading would be a guess dressed
    // as a measurement, so the screen asks for the retake instead of offering to save one.
    if ((state.bareAbdomenFraction ?: 1.0) < COVERED_BELOW) {
        CoveredResult(onRetake)
        return
    }
    // Hoisted above the layout: the fields scroll, but the pinned Save bar reads them too.
    val c = result.circumferences

    // Declared above the headline because the headline depends on it. When the outline
    // lands on its plateau it has no figure of its own to give — it contributes a bound —
    // and what gets printed comes from the body's build, which needs a weight. Prefilled
    // from the last recorded one so the number is right before anything is typed, and
    // recomputed on every keystroke so correcting the weight corrects the answer.
    var weight by remember(c) {
        // The weight set at the start of this scan, else the last one saved.
        mutableStateOf((state.enteredWeightKg ?: state.knownWeightKg)?.let { "%.1f".format(java.util.Locale.ENGLISH, it) }.orEmpty())
    }
    var knownPercent by remember(c) { mutableStateOf("") }
    // A waist measured with a tape at the navel, typed in. It replaces the photo's waist,
    // the largest error a photo scan carries.
    var waistTape by remember(c) { mutableStateOf("") }
    val tapeWaist = waistTape.toCm()?.takeIf { it in 45.0..200.0 }
    val cUsed = tapeWaist?.let { c.copy(waistCm = it) } ?: c
    val female = state.profile?.sex == com.squeeze.core.model.Sex.FEMALE
    // A woman's readings, each named, recomputed when a tape waist is typed in.
    val femaleReadings: List<Pair<String, BodyFatEstimate>> = state.profile?.takeIf { female }?.let { p ->
        listOfNotNull(
            com.squeeze.core.bodycomp.FemaleBodyFat.rfm(p.heightCm, cUsed, measuredDepth = tapeWaist != null || state.abdominalBodyFatPercent != null)
                ?.let { "Waist and height" to it },
            state.abdominalBodyFatPercent?.let {
                "Side photo" to BodyFatEstimate(it, com.squeeze.core.model.EstimationMethod.PHOTO_ABDOMINAL_PROFILE, com.squeeze.core.model.EstimationMethod.PHOTO_ABDOMINAL_PROFILE.standardErrorPercent)
            },
            (if (tapeWaist != null) com.squeeze.core.bodycomp.BodyFatCalculator.navy(p, cUsed)?.copy(standardErrorPercent = 4.0) else state.tape)
                ?.let { "Neck, waist and hips" to it },
            state.shape?.let { "Waist to hip" to com.squeeze.core.bodycomp.FemaleBodyFat.shape(it) },
        )
    }.orEmpty()
    val femaleHeadline = if (female && tapeWaist != null) {
        com.squeeze.core.bodycomp.MethodFusion.combine(femaleReadings.map { it.second })?.combined
    } else {
        state.femaleRead
    }
    var visualPercent by remember(c) { mutableStateOf<Double?>(null) }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Four things, and nothing else.
        //
        // The screen used to show the circumference route in full — seven editable girths, a
        // body-fat figure derived from them, a warning when they disagreed with the weight,
        // and another when they disagreed with the outline. All of that described a
        // measurement the app no longer uses: a contradicted circumference set is dropped
        // from the estimate outright, so showing it invited the user to correct numbers that
        // were not going to be believed either way. Editing a value that feeds nothing is
        // worse than not offering the edit.
        //
        // What is left is what the answer is actually made of: the figure read from the
        // outline, the weight, an optional true value to calibrate against, and the
        // appearance match. The girths are still measured and still saved for history — they
        // are simply no longer presented as something to argue with.

        val shape = state.resolvedShape(weight.toCm())

        // Whether the outline gave up. Computed here rather than inside the headline because
        // it decides the order of this whole screen, not just one card's wording.
        // Whether the outline gave up *and* nothing else in the photograph answered. The
        // second half is new: a trunk-framed scan measures a waist and a neck, so the tape
        // equation runs, and the card was still printing the outline's constant over the
        // words "not resolved by the photo" while a real measurement sat unused beside it.
        val bounded = shape != null &&
            shape.standardErrorPercent >= SilhouetteBodyFat.PLATEAU_ERROR_PERCENT &&
            state.tape == null &&
            femaleHeadline == null

        // The appearance match, as an estimate rather than a number, so it carries its own
        // error alongside it.
        val visual = state.profile?.let { profile ->
            visualPercent?.let { VisualAssessment.estimate(it, profile.sex) }
        }

        // **What the card leads with when the outline could not answer.**
        //
        // A bounded reading is the method's own constant — 11.6% for every man who lands on
        // the plateau — carrying ±9. The appearance match carries ±5 and is measured on the
        // one thing the outline throws away: whether the muscle is visible through the skin.
        // On an unresolved scan it is strictly the better instrument, and it was sitting six
        // cards below the figure it outperforms, under the word "optional".
        //
        // Off the plateau the outline measured this body, so the headline stays the outline's
        // and the match goes back to being a cross-check further down.
        // The tape reading leads whenever the photograph produced one: it is measured from
        // this body's own girths rather than bounded by the method's limits.
        // **The on-device vision-language model**, reading what the outline cannot: whether
        // the muscle shows through the skin. It answers where the outline could only give a
        // floor, below the tape equation (which measured this body's girths) and below a band
        // the user picked on the ladder themselves (which is their own call on their own
        // body). Where the outline did resolve, the outline leads and this does not.
        //
        // It leads every photograph it could read, above the tape equation too. The tape
        // runs on girths converted from pixels through a scale, and on the photographs this
        // was checked against those girths read small: one scan put a man the model read at
        // about 15% on 10.3%. A band the user picks on the ladder still overrides it, because
        // that is their own call on their own body.
        val ai = state.appearanceShown ?: state.appearance
        // A woman's scan leads with every measurement merged (see FemaleBodyFat).
        val headline = visual.takeIf { bounded } ?: ai ?: femaleHeadline ?: state.tape ?: shape
        val fromAi = ai != null && headline === ai

        // The answer first and large; how it was reached is one tap away.
        headline?.let { h ->
            val category = state.profile?.let { p ->
                runCatching {
                    com.squeeze.core.bodycomp.ReferenceBands.bodyFat(
                        h.percent,
                        p.sex,
                        java.time.LocalDate.now().year - p.birthYear,
                    ).label
                }.getOrNull()
            }
            ResultHero(
                estimate = h,
                category = category,
                source = when {
                    h.calibrated -> "Tuned to your lab result"
                    state.abdominalBodyFatPercent != null -> "Front and side photos"
                    else -> "Front photo only"
                },
                photo = state.resultPhoto,
            )
            state.sexMismatch?.let { SexMismatchCard(it) }
            state.profile?.let { p ->
                BandScale(h.percent, p.sex, java.time.LocalDate.now().year - p.birthYear)
            }
            if (female) HowItReads(femaleReadings)
        }

        headline?.let { h ->
            ResultProgress(
                percent = h.percent,
                previous = state.previousReadings,
                weightKg = weight.toCm(),
                heightCm = state.profile?.heightCm,
            )
        }

        // One line of coaching for the next photo, the rest a tap away.
        val tips = listOfNotNull(
            // The two that question this reading come first: it is worth a second photo.
            state.jump?.takeIf { fromAi }?.let {
                "Far from your last scan of %.1f%%. Retake in the same spot and light to confirm.".format(it.lastPercent)
            },
            "Read differently at each angle. Retake facing the light, arms a hand away.".takeIf { fromAi && state.unsteadyRead },
            when {
                com.squeeze.core.scan.PhotoIssue.ARM_RAISED in state.photoIssues ||
                    com.squeeze.core.scan.PhotoIssue.ARM_ACROSS_BODY in state.photoIssues ->
                    "Next time: arms a hand away from your sides"
                com.squeeze.core.scan.PhotoIssue.LEGS_COVERED in state.photoIssues ->
                    "Next time: wear shorts"
                else -> null
            },
            "Shorts instead of loose trousers, so chest and legs are read too."
                .takeIf { com.squeeze.core.scan.PhotoIssue.LEGS_COVERED in state.photoIssues && state.photoIssues.size > 1 },
            state.bareAbdomenFraction?.takeIf { it < BodyPartMap.MIN_BARE_ABDOMEN }?.let { "Bare midriff next time for a true waist." },
            "Get your hips in next time for a sharper read.".takeIf { state.framing == ScanFraming.UPPER_BODY },
            state.poseAdvice,
            state.lightingAdvice,
        ).distinct()
        if (tips.isNotEmpty()) TipLine(tips)

        // What the AI made of each muscle group, read against the user's goal.
        state.physique?.let { PhysiqueCard(it, previous = state.previousPhysique, posture = state.posture) }

        if (state.withheld.isNotEmpty()) NextPhotoTags(state.withheld.keys.toList())

        FineTune(
            summary = weight.takeIf { it.isNotBlank() }?.let { "$it kg" },
            openAtStart = bounded,
        ) {
            MeasurementField("Weight (kg)", weight, { weight = it }, missing = false)
            MeasurementField("Waist by tape at the navel (cm)", waistTape, { waistTape = it }, missing = false)
            state.profile?.let { profile ->
                VisualMatchSection(
                    sex = profile.sex,
                    selected = visualPercent,
                    onSelect = { visualPercent = if (visualPercent == it) null else it },
                    measured = if (bounded) null else shape?.percent,
                    resolving = bounded,
                )
            }
        }

        if (state.abdominalBodyFatPercent == null) SidePhotoChip(onRetake)

        // Calibrating once with a lab result tunes every later scan to this body.
        if (headline?.calibrated != true) KnownBodyFatCard(knownPercent) { knownPercent = it }
    }

    // Save and retake stay in reach while the result scrolls beneath them.
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(androidx.compose.ui.graphics.Color.Transparent, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background),
                ),
            )
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            // A band the user picked wins over the AI's reading: their own call on their body.
            onClick = {
                onSave(
                    cUsed,
                    weight.toCm(),
                    visualPercent ?: state.appearance?.percent,
                    knownPercent.toCm(),
                )
            },
            // Off while the scan is being written, so a second tap cannot store it twice.
            enabled = !state.saving && !state.saved,
            modifier = Modifier.weight(1f).height(54.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        ) {
            Text("Save", fontWeight = FontWeight.ExtraBold)
        }
        OutlinedButton(
            onClick = onRetake,
            modifier = Modifier.height(54.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        ) {
            androidx.compose.material3.Text("↺", fontWeight = FontWeight.ExtraBold)
        }
    }
    }
}

/**
 * Decodes a captured frame in memory.
 *
 * Named to avoid colliding with CameraX's own `ImageProxy.toBitmap()` extension.
 */
/** The pause between the front burst's shots. */
private const val BURST_GAP_MS = 450L

private fun ImageProxy.decodeToBitmap(): Bitmap? {
    val plane = planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
    val decoded = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
        .getOrNull() ?: return null

    // The sensor is mounted sideways in almost every phone, so the JPEG that comes back is
    // in sensor orientation and the upright angle lives in imageInfo.rotationDegrees.
    // Ignoring it handed the pipeline a body lying on its side, which is not a subtle
    // failure: the pose model's ordering check requires chin above shoulders above hips,
    // and a rotated frame satisfies none of it. Every camera capture was being measured
    // sideways or refused outright, while gallery uploads worked because the loader there
    // reads EXIF.
    val degrees = imageInfo.rotationDegrees
    if (degrees == 0) return decoded

    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return runCatching {
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }.getOrDefault(decoded)
}

private val TIMER_OPTIONS = listOf(0, 5, 10, 15)
private const val DEFAULT_TIMER_SECONDS = 10

/**
 * Where down the frame the torso sits when the subject fills the capture guide.
 *
 * Slightly above centre: the guide centres the whole body, so the midsection lands above
 * the middle of the frame rather than on it.
 */
private const val TORSO_METERING_Y = 0.45f

/** Wide, and framed from across a room. See the chip row for why these two. */
private val ZOOM_STEPS = listOf(1f, 2f)

/** How often a preview frame is put through the detector while auto-capture is armed. */
private const val AUTO_DETECT_INTERVAL_MS = 700L

/**
 * Consecutive good frames required before the countdown starts.
 *
 * Three at [AUTO_DETECT_INTERVAL_MS] is a little over two seconds of holding the pose. Raised
 * from two once the countdown learned to abandon a shot: with nothing re-checking the framing
 * afterwards, a low arming threshold was the only thing standing between a half-settled user
 * and a photograph, so it had to be a compromise between firing early and never firing at all.
 * Now that the count can be called off, arming can afford to be slower than it was.
 */
private const val AUTO_DETECT_CONFIRMATIONS = 3

/** Long enough to drop the arm that was holding the phone, short enough not to drift. */
private const val AUTO_DETECT_COUNTDOWN_SECONDS = 3

/** Rotates a preview frame upright, matching what [decodeToBitmap] does for a capture. */
private fun Bitmap.rotated(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return runCatching {
        Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    }.getOrDefault(this)
}

/** Suspends until CameraX hands over the provider, instead of nesting a listener callback. */
private suspend fun ListenableFuture<ProcessCameraProvider>.awaitProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        addListener(
            { runCatching { get() }.fold(continuation::resume) { continuation.cancel(it) } },
            Runnable::run,
        )
    }

/**
 * The decision point after the required photograph.
 *
 * A front view alone is enough to measure. The extras are offered with a plain statement of
 * what each buys, because a user who does not know why a side photo helps will either skip
 * it and wonder why the number is off, or take it and resent the extra step. Neither is
 * necessary when the trade-off fits in a sentence.
 */
/** Seconds the extras step waits before building the report on its own. */
private const val AUTO_REPORT_SECONDS = 8

@Composable
private fun OptionalExtrasStep(
    hasSide: Boolean,
    hasBack: Boolean,
    onMeasureNow: () -> Unit,
    onAddSide: () -> Unit,
    onAddBack: () -> Unit,
) {
    // Four segments: the front photo earns two, a back photo one more, a side photo two.
    val level = (2 + (if (hasBack) 1 else 0) + (if (hasSide) 2 else 0)).coerceAtMost(4)
    val (label, color) = when (level) {
        4 -> "Best" to Color(0xFF16A34A)
        3 -> "Better" to Color(0xFF36A0FF)
        else -> "Good" to Color(0xFFF59E0B)
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF16A34A).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    if (hasSide || hasBack) "Photos added" else "Front photo done",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    if (hasSide) "Ready to measure." else "Good. One more photo makes it sharper.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                )
            }
        }

        BrandCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "SCAN ACCURACY",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = muted,
                    modifier = Modifier.weight(1f),
                )
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = color)
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (i < level) color else MaterialTheme.colorScheme.outline),
                    )
                }
            }
            if (!hasSide) {
                Text(
                    "Add a side photo for the sharpest read.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }

        Text("ADD A PHOTO", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)

        ExtraOption(
            title = "Side photo",
            detail = "Turn 90 degrees, arms forward",
            badge = if (hasSide) "Added" else "Recommended",
            highlighted = !hasSide,
            onClick = onAddSide,
        )
        ExtraOption(
            title = "Back photo",
            detail = "Scores back width, and steadies the trend",
            badge = if (hasBack) "Added" else "Optional",
            highlighted = false,
            onClick = onAddBack,
        )

        // The report builds on its own after a short count, unless another photo is chosen.
        var secondsLeft by remember(hasSide, hasBack) { mutableIntStateOf(AUTO_REPORT_SECONDS) }
        LaunchedEffect(hasSide, hasBack) {
            while (secondsLeft > 0) {
                kotlinx.coroutines.delay(1000)
                secondsLeft--
            }
            onMeasureNow()
        }
        val countdown by androidx.compose.animation.core.animateFloatAsState(
            secondsLeft / AUTO_REPORT_SECONDS.toFloat(),
            androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing),
            label = "auto report",
        )

        Spacer(Modifier.height(8.dp))
        Text(
            "Your report in ⁦$secondsLeft⁩ s",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.outline),
        ) {
            Box(Modifier.fillMaxWidth(countdown).height(4.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
        }
        PrimaryButton(text = "Show my report now", onClick = onMeasureNow, modifier = Modifier.fillMaxWidth())
        if (!hasSide) {
            TextButton(onClick = onAddSide, modifier = Modifier.fillMaxWidth()) {
                Text("Add side photo first", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ExtraOption(
    title: String,
    detail: String,
    badge: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(if (highlighted) 2.dp else 1.dp, if (highlighted) primary else MaterialTheme.colorScheme.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 44.dp, height = 56.dp).clip(RoundedCornerShape(12.dp))
                .background(primary.copy(alpha = if (highlighted) 0.12f else 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            badge,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (highlighted) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (highlighted) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

private fun Double?.toField(): String = this?.let { "%.1f".format(it) } ?: ""

private fun String.toCm(): Double? = trim().replace(',', '.').latinDigits().toDoubleOrNull()

/**
 * Offers a neck worked out from height and weight when the scan could not find one.
 *
 * The neck is the site a silhouette gets wrong most often and the one the Navy equation
 * leans on hardest, so missing it costs the whole estimate. It is also the site that varies
 * least between people of the same size, which is what makes inferring it defensible at all.
 */
/**
 * The sites this photo measured but could not stand behind, and how to get them next time.
 *
 * Shown rather than silently dropped, so a missing chest reads as "your arm was in the way"
 * instead of as the scan failing.
 */
@Composable
private fun WithheldCard(withheld: Map<String, String>, issues: Set<com.squeeze.core.scan.PhotoIssue>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Not judged from this photo", style = MaterialTheme.typography.titleSmall)
            withheld.forEach { (site, reason) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(site, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val tip = when {
                com.squeeze.core.scan.PhotoIssue.ARM_RAISED in issues ||
                    com.squeeze.core.scan.PhotoIssue.ARM_ACROSS_BODY in issues ->
                    "Next time, arms a hand's width from your sides."
                com.squeeze.core.scan.PhotoIssue.LEGS_COVERED in issues ->
                    "Wear shorts to include your legs."
                else -> "A few readings were left out."
            }
            Text(
                tip,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * One editable measurement.
 *
 * A site the scan could not measure is shown empty and labelled, rather than hidden. Hiding
 * it loses the most useful thing on the screen: that the app knows it is missing and the
 * user can supply it in ten seconds with a tape.
 */
@Composable
private fun MeasurementField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    missing: Boolean,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() || ch == '.' || ch == '٫' || ch == ',' }.take(5)) },
        label = { Text(label) },
        supportingText = if (missing) {
            { Text("The scan could not measure this") }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Lets the user place themselves on the appearance ladder.
 *
 * This is the only input on the screen that does not come from a circumference, and that is
 * exactly why it is here. Every other route to a percentage runs through the same waist, so
 * when the scan's scale is off they are all off together and merging them narrows the
 * interval around a number that is confidently wrong. What someone looks like cannot inherit
 * a scale error.
 *
 * Described rather than illustrated. Reference photographs are of particular strangers with
 * particular frames, and a lean-but-narrow person comparing themselves against a muscular
 * ten-per-cent photo reads high every time. The markers below are what an assessor actually
 * checks, they apply to any build, and they cost nothing to ship.
 *
 * Optional throughout. A user who does not want to judge their own appearance skips it and
 * loses nothing they had before.
 */
@Composable
private fun VisualMatchSection(
    sex: Sex,
    selected: Double?,
    onSelect: (Double) -> Unit,
    measured: Double?,
    /**
     * True when the outline landed on its plateau, so this is not a cross-check on an answer
     * — it is the answer. The wording changes with it, because "optional, and it checks the
     * rest" is actively misleading on a screen where there is nothing above it to check.
     */
    resolving: Boolean,
) {
    val bands = VisualAssessment.bandsFor(sex)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (resolving) {
                    "Which describes you? This settles it"
                } else {
                    "Which describes you? Optional"
                },
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = if (resolving) {
                    // Said in the terms the person can act on rather than as an apology.
                    "Pick the line that matches your midsection."
                } else {
                    "What the tape can't see."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            bands.forEach { band ->
                val chosen = selected == band.percent
                Card(
                    onClick = { onSelect(band.percent) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (chosen) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = "${band.label} · about %.0f%%".format(band.percent),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = band.markers,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // The disagreement is the useful part. A scan saying twenty per cent to someone
            // who can see their abs is not a small error to be averaged quietly away - the
            // two disagree about something the user can settle by looking down, and saying
            // so is more honest than blending them and reporting the midpoint.
            if (selected != null && measured != null && kotlin.math.abs(selected - measured) > 6.0) {
                Text(
                    text = ("Your measurements give %.0f%% and what you picked is nearer " +
                        "%.0f%%. That gap is too large to be noise, the scan has most " +
                        "likely mis-measured a site. Both are saved, and the estimate will " +
                        "sit between them, but a tape reading would settle it.")
                        .format(measured, selected),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/**
 * Lets the user tell the app what they actually are, once.
 *
 * Three separate photo-native methods were built and measured against labelled reference
 * charts, and all three failed in the same place: below about twenty per cent, what
 * distinguishes one body from another is abdominal definition, and that is swamped by
 * lighting, pose and camera before it ever reaches a number. A phone photograph analysed
 * on-device cannot resolve the lean range, and no amount of further arithmetic changes that.
 *
 * What it can do is be told once. The app's founding claim is that a method's error is a
 * systematic, person-specific offset — the same size in the same direction every time — and
 * a single honest anchor removes it permanently. Everything after this is corrected, and the
 * trend, which was always the point, was never affected by the offset anyway.
 *
 * This was previously reachable only by adding a separate manual entry, and even then the
 * fit accepted tape measurements alone, so a photo scan could never be calibrated at all.
 * That is why the number stayed wrong however many methods were added to the pool.
 */
@Composable
private fun KnownBodyFatCard(value: String, onValueChange: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Know your real number?", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Have a DEXA or BodPod result? Add it once and every read becomes yours.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(
                value = value,
                onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() || ch == '.' || ch == '٫' }.take(4)) },
                label = { Text("Actual body fat (%)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * The figure the scan actually keeps.
 *
 * Promoted above the measurements because it is what the estimate is built from, not a
 * second opinion on it. Everything below reaches a percentage through
 * `widthCm = widthPixels / bodyHeightPixels × height`, and that division is where a scan
 * goes wrong — one bad mask edge moves every girth together while each stays individually
 * plausible. This number never performs that division, so the failure cannot reach it.
 *
 * It is not presented as precise, and the copy says so. It is presented as the one reading
 * on this screen whose errors are its own.
 */
@Composable
private fun ShapeHeadline(
    estimate: BodyFatEstimate,
    indices: ShapeIndices? = null,
    /**
     * The outline's own bound, when the appearance match has taken over the headline from it.
     *
     * Non-null means [estimate] is no longer the outline's — the outline gave a floor, the
     * user placed themselves on the appearance ladder, and that carries ±5 against the
     * floor's ±9. The bound is still worth printing, because it is a genuine second opinion
     * and because a user who picks a band well under it should be told the two disagree.
     */
    supersededBound: BodyFatEstimate? = null,
    /**
     * True when [estimate] is the tape equation run on the girths this photograph produced,
     * rather than the outline's reading of its border.
     *
     * The card had no way to express this, which is why a scan that measured a waist, a neck
     * and a chest still printed the outline's constant under "not resolved by the photo".
     */
    fromTape: Boolean = false,
    /** True when those girths rest on a stature worked out from the trunk, not measured. */
    scaleInferred: Boolean = false,
    /** True when [estimate] is the on-device vision-language model's reading of the photo. */
    fromAi: Boolean = false,
    /**
     * The specific things this photograph got wrong, in the order they cost accuracy.
     *
     * Passed in rather than left to the cards further down the screen, because on an
     * unresolved reading they are not footnotes — they are the reason there is no reading,
     * and they are the only part of this card the user can act on.
     */
    blockers: List<String> = emptyList(),
) {
    // A reading carrying the plateau's interval is not a measurement of this body's fat — the
    // outline could not separate lean from very lean, and said so by widening to ±9. The card
    // has to say the same thing, because a number in display type reads as certain no matter
    // what is printed under it.
    val bounded = estimate.standardErrorPercent >= SilhouetteBodyFat.PLATEAU_ERROR_PERCENT
    // The outline gave up and the appearance ladder answered in its place.
    val fromAppearance = supersededBound != null && !fromAi
    // The interval starts where the method's knowledge starts. A bounded reading has ruled
    // out everything below its floor — the copy under this number says so in words — so
    // drawing the range down to 3% contradicted the card's own sentence, and made the leanest
    // thing on screen a figure the method had already excluded.
    val low = (estimate.percent - estimate.standardErrorPercent)
        .coerceAtLeast(estimate.floorPercent ?: 3.0)
        // An interval cannot begin above the figure it belongs to, whatever any upstream
        // clamp did to one and not the other.
        .coerceAtMost(estimate.percent)
    val high = estimate.percent + estimate.standardErrorPercent
    val dark = LocalIsDarkTheme.current

    BrandCard(Modifier.fillMaxWidth()) {
        HeroMetric(
            value = "%.1f".format(estimate.percent),
            unit = "%",
            // "Best estimate" was a claim a bounded reading cannot support, and the figure
            // it labelled was worse than imprecise: it came from height and weight through
            // Deurenberg, so three photographs of the same man at 70 kg — soft, mid, and with
            // visible abdominal separation — all returned 17.3%. That substitution is gone;
            // what is left is the outline's own floor, which is a bound and says so.
            label = when {
                fromTape -> "Measured from your waist and neck"
                fromAi -> "Read on your phone from how you look"
                fromAppearance -> "From how you look"
                bounded -> "Leanest your outline can claim"
                else -> "From your shape"
            },
            // Shown for every reading, not only the uncertain ones. Every figure in this app
            // has an interval; hiding it is the core dishonesty of this app category, and a
            // single number to one decimal place claims a precision no method here has.
            interval = "most likely %.0f to %.0f%%".format(low, high),
            // "Read from your photo" used to appear here whenever the abdomen's definition
            // score cleared a threshold. It is gone, and the reason is worth keeping: that
            // score had no zero, so a patch of blank wall cleared the threshold too, and the
            // band was asserting a photographic reading over the plateau's own constant. A
            // false claim of precision is worse than the honest refusal it replaced.
            band = when {
                bounded -> "Not resolved by the photo"
                // Said because it is the thing that was untrue for a long time and is now
                // true: the girths came off this photograph and the figure came off them.
                fromTape -> "Read from your photo"
                fromAi -> "Read from your photo, on your phone"
                fromAppearance -> "Your appearance, not your outline"
                else -> null
            },
        )

        Text(
            text = when {
                // The scan measured this body rather than bounding it. Worth saying what it
                // measured, because "read from your photo" has been claimed before on the
                // strength of something that turned out to be reading the camera's noise.
                fromTape ->
                    "Your waist and your neck were measured off this photograph and put " +
                        "through the tape equation, the same one a fabric tape feeds, on " +
                        "girths the picture supplied instead of your hands. Nothing here " +
                        "is the method's own floor and nothing came from your weight." +
                        if (scaleInferred) {
                            " Your feet were out of frame, so your height in the picture " +
                                "was worked out from your proportions rather than measured. " +
                                "That softens the scale, and the range above is already " +
                                "widened for it."
                        } else {
                            ""
                        }

                // The model read it. Said plainly what it is, what it looked at, what it was
                // tested on and that nothing left the phone — and the outline's floor is
                // printed beside it, because the two are independent and can disagree.
                fromAi ->
                    "A model running on this phone looked at your photo the way a coach " +
                        "would, at whether your abdominal muscles show through the skin, " +
                        "which your outline cannot see, and compared it with descriptions " +
                        "of bodies from stage-lean to overweight. Nothing left your phone. " +
                        (
                            supersededBound?.let {
                                "Your outline on its own only got as far as \"no leaner " +
                                    "than %.1f%%\". ".format(it.floorPercent ?: it.percent)
                            } ?: ""
                            ) +
                        "Pick the line that matches you below."

                // The outline bounded it and the ladder answered. Both numbers are printed,
                // because a user who places himself well under what his own outline would
                // allow has told the app something it should not quietly average away.
                fromAppearance ->
                    "Read from how you look, which is the one thing a silhouette cannot " +
                        "see. Your outline only got as far as \"no leaner than " +
                        "%.1f%%\"".format(
                            supersededBound?.floorPercent ?: supersededBound?.percent ?: 0.0,
                        ) +
                        ", it knows your edge and nothing inside it, and what separates a " +
                        "lean body from a very lean one is entirely inside. This carries " +
                        "five points either side against the outline's nine, so it leads. " +
                        "The saved record combines the two."

                bounded ->
                    "Your outline could not settle this one. What separates a lean body " +
                        "from a very lean one is abdominal definition, and a silhouette " +
                        "throws that away, it knows your edge and nothing inside it. So " +
                        "this is a floor, not a reading of you: you are no leaner than " +
                        "this, and the outline cannot say how much softer, which is why " +
                        "the range above starts here and runs upwards only. The app used " +
                        "to fill the gap from your height and weight, which gave every " +
                        "photo at your weight the same answer whatever your body looked " +
                        "like. It no longer does that. A side photo settles it from a " +
                        "picture, it measures your abdomen front to back, the axis a " +
                        "front view cannot see, and a tape at your navel or your own " +
                        "known figure settle it from a measurement."

                else ->
                    "Read from your shape."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (dark) Brand.DarkMuted else Brand.Muted,
            modifier = Modifier.padding(top = 12.dp),
        )

        // Why this photograph could not answer, inside the card rather than below it.
        //
        // The scan already detects each of these and already says so — in separate cards
        // further down, under a figure in display type. That ordering had the app diagnosing
        // the exact reason it could not read the body and then answering anyway, with the
        // diagnosis out of sight.
        //
        // It is not a cosmetic complaint. Measured on a real scan: on an overexposed
        // photograph the abdomen came back with a standard deviation of 12 grey levels out
        // of 255, against 31 and 33 on two normally-lit bodies. The shading that carries
        // abdominal definition was gone before the file was written, so no amount of work on
        // the estimator recovers it — but "step out of direct light" recovers it entirely,
        // and that sentence was three cards down.
        // Shown on an appearance-led reading too: the outline still failed, the reasons are
        // still the ones the user can act on, and a better photograph next time is what stops
        // this needing a self-assessment at all.
        if ((bounded || fromAppearance) && blockers.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "What stopped it reading you:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                blockers.forEach { blocker ->
                    Text(
                        text = "• $blocker",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (dark) Brand.DarkMuted else Brand.Muted,
                    )
                }
            }
        }

        // What the outline actually measured, shown only when it could not settle the answer.
        //
        // "Not resolved by the photo" is unfalsifiable on its own, and two opposite situations
        // produce it: a genuinely lean body the method has no power to place, and a
        // denominator with an arm in it. The first calls for a side photo or a tape; the
        // second calls for standing differently. Without the ratio there is no way to tell
        // them apart, including for whoever is fixing the app.
        if (bounded && indices != null) {
            Text(
                // Numbers only. An earlier version of this line also said whether the hip had
                // been checked against the hip joints, and that claim was worse than useless:
                // it read "checked" on a photograph where the hip band was measuring a pair of
                // trousers, because the check it names is the one that let those through.
                text = buildString {
                    val hip = indices.waistToHip
                    append("Your outline measured: ")
                    append("waist %.2f× your shoulders".format(indices.waistToShoulder))
                    if (hip != null) append(", waist %.2f× your hips".format(hip))
                    append(
                        ". Anything the outline picked up beside you, trousers at the hip, " +
                            "an arm against your side, your thighs together, makes a " +
                            "denominator wider and the reading leaner, which is why a lean " +
                            "figure from this method is held rather than reported.",
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (dark) Brand.DarkMuted else Brand.Muted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * What this number is and is not.
 *
 * Placed immediately above Save, where it is read at the moment the figure is about to be
 * committed rather than skimmed past on the way in.
 *
 * Written after three photo-native methods were built and measured against labelled
 * reference photographs, and all three failed the same way below twenty per cent: what
 * separates a lean body from a very lean one is abdominal definition, and in an uncontrolled
 * phone photograph that signal sits underneath lighting, pose and camera. So this is not a
 * disclaimer in the legal sense of covering the app — it is the honest description of a
 * measurement whose limits are known and measured, and it names them specifically enough to
 * be acted on rather than hedging in general.
 *
 * The last line is the one that matters. Absolute accuracy is a systematic offset that
 * cancels when you compare yourself against yourself, and the direction of travel survives
 * every error listed above it. Someone who reads only that sentence has taken the right
 * thing from the screen.
 */
@Composable
private fun AccuracyDisclaimer() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Treat this as an estimate",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "What shapes the read:",
                style = MaterialTheme.typography.bodySmall,
            )
            listOf(
                "Light. Soft light from the front.",
                "A sharp photo on a plain background.",
                "Same pose, same clothes, arms clear.",
                "Your build.",
            ).forEach { line ->
                Text(
                    text = "· $line",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Watch the trend. Same conditions every time.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
