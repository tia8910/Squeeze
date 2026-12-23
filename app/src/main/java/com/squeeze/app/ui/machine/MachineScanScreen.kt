package com.squeeze.app.ui.machine

import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.core.text.latinDigits

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import com.squeeze.app.ui.components.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.core.workout.MachineGuide

/** Photograph a gym machine and learn how to use it, for your goal. */
@Composable
fun MachineScanScreen(
    onLog: () -> Unit,
    viewModel: MachineScanViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The full photo, not the camera's thumbnail: the preview contract hands back a few
    // hundred pixels, which the viewfinder showed blown up and blocky.
    val shot = remember {
        java.io.File(context.cacheDir, "camera").apply { mkdirs() }.let { java.io.File(it, "machine.jpg") }
    }
    val shotUri = remember {
        androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", shot)
    }
    // The photo is only needed while the screen is open: it is deleted on the way out.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { runCatching { shot.delete() } } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) viewModel.onPicked(shotUri)
    }
    // Asked on the shutter, not on opening: a gallery photo needs no camera.
    val access = com.squeeze.app.ui.form.rememberCameraAccess(askOnStart = false)
    var denied by remember { androidx.compose.runtime.mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) camera.launch(shotUri) else denied = true
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::onPicked)
    }

    val shoot = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) camera.launch(shotUri) else if (denied && access.blocked) access.openSettings() else permission.launch(Manifest.permission.CAMERA)
    }
    val pick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050B18))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {

        ViewFinder(
            photo = state.photo,
            searching = state.analysing,
            hint = when {
                state.analysing -> "Identifying…"
                state.selected != null && state.confirmed -> "Found it ✓"
                state.match != null -> "Is this it?"
                else -> "Frame the whole machine"
            },
            onClick = shoot,
        )

        // Gallery, shutter, retake: the camera's own layout.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(40.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIcon(com.squeeze.app.ui.training.SportIcons.Gallery, com.squeeze.app.i18n.tr("Pick a photo"), onClick = pick)
            Box(
                Modifier
                    .size(78.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(com.squeeze.app.ui.theme.Brand.BlueLight, com.squeeze.app.ui.theme.Brand.Blue)))
                    .clickable(onClickLabel = com.squeeze.app.i18n.tr("Take a photo"), role = androidx.compose.ui.semantics.Role.Button, onClick = shoot)
                    .semantics { contentDescription = com.squeeze.app.i18n.tr("Take a photo") },
            )
            RoundIcon(com.squeeze.app.ui.components.LineIcons.Camera, com.squeeze.app.i18n.tr("Retake"), onClick = shoot)
        }

        if (denied && !access.allowed) {
            // Without the camera a gallery photo still works; settings brings the camera back.
            com.squeeze.app.ui.form.CameraDenied(access, "The camera is off for Squeeze. You can still pick a photo.", Modifier.fillMaxWidth())
        }

        state.error?.let { Text(it, color = Color(0xFFFFB4B4), style = MaterialTheme.typography.bodySmall) }

        state.match?.let { match ->
            // A guess is asked, never announced: the model picks the nearest gym machine even
            // for an office chair, and a confident how-to for the wrong thing is worse than
            // a question.
            val guess = match.candidates.firstOrNull()
            if (!match.noMachine && guess != null && !state.confirmed) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(SqueezeShape.Card)
                        .background(Color(0xFF0E1628))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), SqueezeShape.Card)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Is this a ${guess.first.name}?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Text(
                        "Best guess, ${(guess.second * 100).toInt()}% sure. Not right? Retake it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFC9D6F0),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Yes, that's it",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .clip(SqueezeShape.Tile)
                                .background(Brush.horizontalGradient(listOf(com.squeeze.app.ui.theme.Brand.Blue, com.squeeze.app.ui.theme.Brand.BlueDeep)))
                                .clickable { viewModel.confirm(guess.first) }
                                .padding(vertical = 13.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Text(
                            "Retake",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(SqueezeShape.Tile)
                                .background(Color.White.copy(alpha = 0.1f))
                                .clickable(onClick = shoot)
                                .padding(vertical = 13.dp, horizontal = 18.dp),
                        )
                    }
                }
            }
            if (match.noMachine) {
                Text(
                    "No machine found. Frame the whole machine, or pick one below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFC9D6F0),
                )
            }
            if (match.candidates.size > 1 || match.noMachine) {
                Text(
                    if (state.confirmed) "Not this one? Pick another." else "Or pick it here:",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF93A3C4),
                )
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    match.candidates.forEach { (guide, _) ->
                        val on = state.selected == guide
                        Text(
                            guide.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(SqueezeShape.Tile)
                                .background(if (on) com.squeeze.app.ui.theme.Brand.Blue else Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), SqueezeShape.Tile)
                                .clickable { viewModel.confirm(guide) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        state.selected?.takeIf { state.confirmed }?.let { guide ->
            val confidence = state.match?.candidates?.firstOrNull { it.first == guide }?.second
            GuideCard(guide, state, confidence)
            WorkoutOnMachine(guide, state, viewModel, onOpenLog = { viewModel.prepareLog(); onLog() })
        }
    }
}

/** The framed photo area: corner brackets, a sweeping line while it looks, the hint on top. */
@Composable
private fun ViewFinder(photo: android.graphics.Bitmap?, searching: Boolean, hint: String, onClick: () -> Unit) {
    val sweep = androidx.compose.animation.core.rememberInfiniteTransition(label = "sweep")
    val y by sweep.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.88f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1800),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "y",
    )
    val viewer = com.squeeze.app.ui.components.rememberPhotoViewer()
    Box(
        Modifier
            .fillMaxWidth()
            .height(380.dp)
            .clip(SqueezeShape.Sheet)
            .background(Brush.linearGradient(listOf(com.squeeze.app.ui.theme.Brand.Navy, com.squeeze.app.ui.theme.Brand.DarkGround)))
            .border(1.dp, Color.White.copy(alpha = 0.12f), SqueezeShape.Sheet)
            .clickable { if (photo != null) viewer.open = photo else onClick() },
    ) {
        if (photo != null) {
            val image = remember(photo) { photo.asImageBitmap() }
            Image(
                image,
                contentDescription = com.squeeze.app.i18n.tr("The machine photographed"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Machine, Modifier.align(Alignment.Center), size = 96.dp)
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(22.dp)) {
            val l = 44.dp.toPx()
            val w = 4.dp.toPx()
            val c = Color.White
            val cap = androidx.compose.ui.graphics.StrokeCap.Round
            // Four corners.
            drawLine(c, Offset(0f, 0f), Offset(l, 0f), w, cap); drawLine(c, Offset(0f, 0f), Offset(0f, l), w, cap)
            drawLine(c, Offset(size.width, 0f), Offset(size.width - l, 0f), w, cap); drawLine(c, Offset(size.width, 0f), Offset(size.width, l), w, cap)
            drawLine(c, Offset(0f, size.height), Offset(l, size.height), w, cap); drawLine(c, Offset(0f, size.height), Offset(0f, size.height - l), w, cap)
            drawLine(c, Offset(size.width, size.height), Offset(size.width - l, size.height), w, cap); drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - l), w, cap)
            if (searching || photo == null) {
                val yy = size.height * y
                drawLine(
                    Brush.horizontalGradient(listOf(Color.Transparent, com.squeeze.app.ui.theme.Brand.BlueLight, Color.Transparent)),
                    Offset(size.width * 0.05f, yy),
                    Offset(size.width * 0.95f, yy),
                    2.dp.toPx(),
                )
            }
        }
        Text(
            hint,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
                .clip(SqueezeShape.Pill)
                .background(Color(0x99050B18))
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(SqueezeShape.Tile)
            .background(Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun GuideCard(guide: MachineGuide, state: MachineScanUiState, confidence: Double?) {
    var mistakes by androidx.compose.runtime.saveable.rememberSaveable(guide.id) { androidx.compose.runtime.mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Sheet)
            .background(Color(0xFF0E1628))
            .border(1.dp, Color.White.copy(alpha = 0.12f), SqueezeShape.Sheet)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.components.PremiumIcon(
                if (guide.cardio) com.squeeze.app.ui.training.SportIcons.Bike else com.squeeze.app.ui.components.LineIcons.Train,
                size = 52.dp,
            )
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(guide.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(guide.muscles, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D6F0))
            }
            confidence?.let {
                Text(
                    "${(it * 100).toInt()}% match",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFB9D3FF),
                    modifier = Modifier.clip(SqueezeShape.Pill).background(Color(0x291768FF)).padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }
        if (state.weakPoint) {
            Text(
                "A priority for you. One extra set included.",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF8DB3FF),
            )
        }
        state.prescription?.let { p ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MachineStat("${p.sets} × ${p.reps.first} " + com.squeeze.app.i18n.tr("to") + " ${p.reps.last}", "for your goal", Modifier.weight(1f))
                MachineStat("${p.restSeconds}s", "rest", Modifier.weight(1f))
            }
        }
        Text(guide.setup, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D6F0))
        guide.steps.forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(22.dp).clip(SqueezeShape.Small).background(Color(0x3336A0FF)),
                    contentAlignment = Alignment.Center,
                ) { androidx.compose.material3.Text("${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF8DB3FF)) }
                Text(step, style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.padding(start = 10.dp))
            }
        }
        if (guide.mistakes.isNotEmpty()) {
            Text(
                if (mistakes) "Hide mistakes" else "Mistakes to avoid",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF8DB3FF),
                modifier = Modifier.clip(SqueezeShape.Pill).clickable { mistakes = !mistakes }.padding(vertical = 4.dp),
            )
            if (mistakes) guide.mistakes.forEach { Text("✗ $it", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFB4B4)) }
        }
    }
}

@Composable
private fun MachineStat(value: String, label: String, modifier: Modifier) {
    Column(
        modifier.clip(SqueezeShape.Tile).background(Color.White.copy(alpha = 0.07f)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
        ) {
            androidx.compose.material3.Text(value, fontSize = 22.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light, color = Color.White)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF93A3C4))
    }
}

/**
 * The workout itself, on the scanner screen: pick which exercise, then log it set by set with
 * the coach's call before each set; cardio machines log as a session.
 */
@Composable
private fun WorkoutOnMachine(
    guide: MachineGuide,
    state: MachineScanUiState,
    viewModel: MachineScanViewModel,
    onOpenLog: () -> Unit,
) {
    com.squeeze.app.ui.components.BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Your workout", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            if (guide.cardio) {
                var minutes by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("20") }
                var intensity by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(com.squeeze.core.workout.Intensity.MODERATE) }
                Text(guide.steps.getOrNull(1) ?: "", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.OutlinedTextField(
                    value = minutes,
                    onValueChange = { t -> minutes = t.filter(Char::isDigit).take(3) },
                    label = { Text("Minutes") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.squeeze.core.workout.Intensity.entries.forEach { i ->
                        FilterChip(selected = intensity == i, onClick = { intensity = i }, label = { Text(i.label) })
                    }
                }
                com.squeeze.app.ui.components.PrimaryButton(text = "Save ${guide.name.lowercase()} session", onClick = { viewModel.finish(minutes.latinDigits().toIntOrNull() ?: 20, intensity) })
            } else {
                if (state.workouts.size > 1) {
                    Text("Exercises on this machine", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(
                        modifier = Modifier,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        state.workouts.forEach { ex ->
                            FilterChip(
                                selected = state.exercise == ex,
                                onClick = { viewModel.chooseExercise(ex) },
                                label = { Text(ex.name) },
                            )
                        }
                    }
                }
                state.exercise?.let { ex ->
                    if (ex.name != guide.exercise) Text(ex.cue, style = MaterialTheme.typography.bodySmall)
                    state.prescription?.let { p ->
                        com.squeeze.app.ui.progress.SetLogger(
                            exercise = ex.name,
                            prescription = p,
                            suggestion = state.suggestion,
                            lastSets = state.lastSets,
                            todaysSets = state.todaysSets,
                            compound = ex.compound,
                            // A dumbbell leg move steps like a dumbbell: its weight is one dumbbell.
                            lowerBody = com.squeeze.core.workout.Coaching.usesLowerBodySteps(ex.lowerBody, ex.name),
                            onLog = viewModel::logSet,
                            onDelete = viewModel::deleteSet,
                        )
                    }
                }
                if (state.todaysSets.isNotEmpty()) {
                    var minutes by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("45") }
                    androidx.compose.material3.OutlinedTextField(
                        value = minutes,
                        onValueChange = { t -> minutes = t.filter(Char::isDigit).take(3) },
                        label = { Text("Session length (min)") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    com.squeeze.app.ui.components.SecondaryButton(text = "Finish workout", onClick = { viewModel.finish(minutes.latinDigits().toIntOrNull() ?: 45) })
                }
            }
            state.saved?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            androidx.compose.material3.TextButton(onClick = onOpenLog, modifier = Modifier.fillMaxWidth()) {
                Text("Open the full workout log"); com.squeeze.app.ui.components.Chevron()
            }
        }
    }
    state.summary?.let { com.squeeze.app.ui.progress.WorkoutSummaryCard(it) }
}
