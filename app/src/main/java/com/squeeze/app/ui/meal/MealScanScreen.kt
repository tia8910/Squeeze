package com.squeeze.app.ui.meal

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.scan.CameraLight
import com.squeeze.app.scan.PhoneLean
import com.squeeze.app.ui.components.LightChip
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.repeatPress
import com.squeeze.app.ui.form.CameraDenied
import com.squeeze.app.ui.form.awaitProvider
import com.squeeze.app.ui.form.rememberCameraAccess
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.core.nutrition.PlateCutter
import com.squeeze.core.nutrition.PlateRing
import com.squeeze.core.nutrition.PlateSize
import com.squeeze.core.scan.LightReading
import com.squeeze.core.scan.SteadyLight
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min

private val Night = Color(0xFF050B18)
private val Soft = Color(0xFFC9D6F0)
private val Quiet = Color(0xFF93A3C4)
private val Good = Color(0xFF4ADE80)

/** One colour a food, on the photo and in the list. */
private val Marks = listOf(Color(0xFF36A0FF), Color(0xFF4ADE80), Color(0xFFFDBA74), Color(0xFFF472B6), Color(0xFFA78BFA), Color(0xFF2DD4BF), Color(0xFFFDE68A), Color(0xFFFF9B9B))

/** Photograph a plate and log what is on it. */
@Composable
fun MealScanScreen(onDone: () -> Unit, viewModel: MealScanViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    com.squeeze.app.ui.components.rememberLeaveCheck(
        losing = state.stage == MealStage.RESULT && !state.saved,
        title = "Leave this meal?",
        detail = "It is not in your day yet.",
        leave = "Leave",
        stay = "Stay",
        onLeave = onDone,
    )
    Box(Modifier.fillMaxSize().background(Night)) {
        when (state.stage) {
            MealStage.RESULT -> Result(state, viewModel)
            else -> Shoot(state, viewModel)
        }
    }
}

// ── The camera ───────────────────────────────────────────────────────────────────────────

/** Where the ring stands, as shares of the view: high enough to leave room for the controls. */
private const val RING_ACROSS = 0.44f
private const val RING_DOWN = 0.42f

@Composable
private fun Shoot(state: MealScanState, viewModel: MealScanViewModel) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val access = rememberCameraAccess()
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(viewModel::onPicked) }
    val pick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val preview = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // What is on screen can be read back, so the ring and the photo are one picture.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val light = remember { CameraLight() }
    val lean = remember { PhoneLean(context) }
    var reading by remember { mutableStateOf<LightReading?>(null) }
    var off by remember { mutableDoubleStateOf(90.0) }
    val busy = state.stage == MealStage.READING

    DisposableEffect(Unit) { lean.start(); onDispose { lean.stop() } }
    if (access.allowed) {
        com.squeeze.app.ui.components.KeepScreenOn()
        val turned = androidx.compose.ui.platform.LocalConfiguration.current.orientation
        LaunchedEffect(turned) {
            val provider = awaitProvider(context)
            val live = light.listenTo(Preview.Builder()).build().also { it.setSurfaceProvider(preview.surfaceProvider) }
            provider.unbindAll()
            runCatching { provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, live) }
        }
        LaunchedEffect(Unit) {
            val steady = SteadyLight()
            var tick = 0
            while (true) {
                delay(250)
                // Screen up and level is 90 degrees back from upright.
                lean.tilt?.let { off = abs(90 - it) }
                if (tick++ % 5 == 0) preview.bitmap?.let { b -> reading = steady.next(CameraLight.read(b, null, light.ev)); b.recycle() }
            }
        }
    }
    val flat = off < 18
    val shoot = {
        preview.bitmap?.let { b -> viewModel.onPhoto(b, PlateRing(b.width / 2.0, b.height * RING_DOWN.toDouble(), min(b.width.toFloat(), b.height * 0.62f) * RING_ACROSS.toDouble())) }
        Unit
    }

    Box(Modifier.fillMaxSize()) {
        if (access.allowed) {
            AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val r = min(size.width, size.height * 0.62f) * RING_ACROSS
                val c = Offset(size.width / 2, size.height * RING_DOWN)
                val dim = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                    addOval(androidx.compose.ui.geometry.Rect(c, r))
                }
                drawPath(dim, Night.copy(alpha = 0.62f))
                drawCircle(if (flat) Good else Color.White, r, c, style = Stroke(3.dp.toPx()))
                if (busy) drawArc(Brand.BlueLight, -90f, 360f * state.progress, false, Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
            }
        } else {
            CameraDenied(access, "The camera is off for Squeeze. You can still pick a photo.", Modifier.align(Alignment.Center))
        }

        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                state.error ?: when {
                    busy -> "Reading your plate…"
                    !flat && access.allowed -> "Hold the phone flat above the plate"
                    else -> "Fit the whole plate in the ring"
                },
                color = if (state.error != null) Color(0xFFFFB4B4) else Color.White,
                fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                modifier = Modifier.clip(SqueezeShape.Pill).background(Night.copy(alpha = 0.75f)).padding(horizontal = 16.dp, vertical = 9.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (access.allowed && !busy) LightChip(reading)
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Night.copy(alpha = 0.78f)).padding(top = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlatePicker(state.plate, viewModel::setPlate)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Gallery", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 96.dp).clip(SqueezeShape.Pill).background(Color.White.copy(alpha = 0.1f)).clickable(enabled = !busy, role = Role.Button, onClick = pick).padding(horizontal = 14.dp, vertical = 15.dp),
                )
                val label = com.squeeze.app.i18n.tr("Scan the plate")
                Box(
                    Modifier.size(76.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                        .background(if (busy || !access.allowed) Color.White.copy(alpha = 0.3f) else Brand.Blue)
                        .clickable(enabled = !busy && access.allowed, role = Role.Button, onClick = shoot).semantics { contentDescription = label },
                )
                Box(Modifier.widthIn(min = 96.dp))
            }
            Text("Read on this phone. The photo is not kept.", color = Quiet, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun PlatePicker(plate: PlateSize, onPick: (PlateSize) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        PlateSize.entries.forEach { p ->
            val on = p == plate
            Column(
                Modifier.clip(SqueezeShape.Tile).background(if (on) Brand.Blue else Color.White.copy(alpha = 0.08f))
                    .selectable(selected = on, role = Role.RadioButton) { onPick(p) }.heightIn(min = 48.dp).padding(horizontal = 13.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(p.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text("${p.cm.toInt()} cm", color = if (on) Color.White else Quiet, fontSize = 11.5.sp)
            }
        }
    }
}

// ── The meal ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun Result(state: MealScanState, viewModel: MealScanViewModel) {
    val total = state.total
    val notice = com.squeeze.app.ui.components.LocalNotice.current
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    var adding by rememberSaveable { mutableStateOf("") }
    var unknown by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.look?.let { PlatePhoto(state, it.picture) }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${total.calories} kcal", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::retake) { Text("Retake", color = Brand.BlueLight, fontWeight = FontWeight.Bold) }
            }
            Text("${total.proteinG} g protein, ${total.carbsG} g carbs, ${total.fatG} g fat", color = Soft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            state.warning?.let {
                Text(
                    it, color = Color(0xFFFDBA74), fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Color(0x1AF97316)).border(1.dp, Color(0x40F97316), SqueezeShape.Tile).padding(12.dp),
                )
            }
            state.items.forEachIndexed { i, item ->
                androidx.compose.runtime.key(item.id) {
                    ItemCard(item, Marks[i % Marks.size], viewModel) {
                        haptics.reject()
                        viewModel.remove(item.id)
                        notice.show("${item.food.name} removed", "Undo", onAction = { viewModel.restore(item) })
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Color.White.copy(alpha = 0.05f)).padding(14.dp)) {
                Text("Anything the photo can't show?", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                Text("Oil, sauce, or the drink beside it.", color = Quiet, fontSize = 13.sp)
                FoodField(adding, "1 spoon olive oil", { adding = it.take(120); unknown = false }) {
                    if (adding.isNotBlank()) { if (viewModel.add(adding)) { haptics.confirm(); adding = "" } else unknown = true }
                }
                if (unknown) Text("I don't know that food yet. Try another word.", color = Color(0xFFFDBA74), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
            Text("Plate size", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            PlatePicker(state.plate, viewModel::setPlate)
            Text("An estimate from one photo. Set the grams when you know them, and I learn from it.", color = Quiet, fontSize = 12.5.sp, lineHeight = 18.sp)
            Text("Learnt with Nutrition5k by Google Research, CC BY 4.0.", color = Quiet, fontSize = 11.5.sp)
        }
        PrimaryButton(
            text = if (state.items.isEmpty()) "Nothing to add" else "Add ${total.calories} kcal to today",
            enabled = state.items.isNotEmpty() && !state.saving,
            onClick = { haptics.confirm(); viewModel.save() },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

/** The plate with each food outlined in its colour. */
@Composable
private fun PlatePhoto(state: MealScanState, picture: Bitmap) {
    val cut = state.look?.cut ?: return
    val outlines = remember(state.items.map { it.id to it.patches }, cut) { outline(state.items, cut.patches.map { it.mask }) }
    val words = com.squeeze.app.i18n.tr("Your plate, with each food outlined")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 320.dp).fillMaxWidth(0.82f).aspectRatio(picture.width.toFloat() / picture.height).clip(SqueezeShape.Sheet).semantics { contentDescription = words }) {
            Image(picture.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            outlines?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High, modifier = Modifier.fillMaxSize()) }
        }
    }
}

private fun outline(items: List<MealItem>, masks: List<BooleanArray>): Bitmap? {
    val size = masks.firstOrNull()?.size ?: return null
    val w = PlateCutter.WIDTH
    val h = size / w
    val out = IntArray(size)
    items.forEachIndexed { i, item ->
        val c = Marks[i % Marks.size]
        val line = android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
        val fill = (line and 0x00FFFFFF) or (0x38 shl 24)
        item.patches.forEach { p ->
            val m = masks.getOrNull(p) ?: return@forEach
            for (y in 0 until h) for (x in 0 until w) if (m[y * w + x]) {
                val edge = x == 0 || y == 0 || x == w - 1 || y == h - 1 || !m[y * w + x - 1] || !m[y * w + x + 1] || !m[(y - 1) * w + x] || !m[(y + 1) * w + x]
                out[y * w + x] = if (edge) line else fill
            }
        }
    }
    return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
}

@Composable
private fun ItemCard(item: MealItem, mark: Color, viewModel: MealScanViewModel, onRemove: () -> Unit) {
    var changing by rememberSaveable(item.id) { mutableStateOf(false) }
    var typed by rememberSaveable(item.id) { mutableStateOf("") }
    var unknown by remember { mutableStateOf(false) }
    val m = item.macros
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, if (item.sure) Color.White.copy(alpha = 0.1f) else Color(0xFFFDBA74).copy(alpha = 0.6f), SqueezeShape.Panel).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.patches.isNotEmpty()) Box(Modifier.padding(end = 10.dp).size(12.dp).clip(CircleShape).background(mark))
            Column(Modifier.weight(1f)) {
                Text(if (item.sure) item.food.name else "${item.food.name}?", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text("${m.calories} kcal, ${m.proteinG} g protein", color = Soft, fontSize = 13.sp)
            }
            TextButton(onClick = onRemove) { Text("Remove", color = Quiet, fontSize = 13.sp) }
        }
        if (item.poured) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Small" to 0.65, "Medium" to 1.0, "Large" to 1.4).forEach { (label, k) ->
                    val g = ((item.food.portion * k / 10).toInt() * 10).coerceAtLeast(10)
                    Choice(label, item.grams == g) { viewModel.setGrams(item.id, g) }
                }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val step = if (item.grams >= 100) 10 else 5
            Nudge("−", com.squeeze.app.i18n.tr("Less {0}").replace("{0}", item.food.name)) { viewModel.setGrams(item.id, item.grams - step) }
            Text("${item.grams} g", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 84.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Nudge("+", com.squeeze.app.i18n.tr("More {0}").replace("{0}", item.food.name)) { viewModel.setGrams(item.id, item.grams + step) }
            Box(Modifier.weight(1f))
            if (item.sure) TextButton(onClick = { changing = !changing }) { Text(if (changing) "Close" else "Not this?", color = Brand.BlueLight, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        if (!item.sure || changing) {
            if (!item.sure) Text("Is it ${item.food.name.lowercase()}, or one of these?", color = Color(0xFFFDBA74), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!item.sure) Choice("Yes", false) { viewModel.confirm(item.id) }
                item.options.forEach { o -> Choice(o, false) { viewModel.rename(item.id, o); changing = false } }
            }
            if (item.patches.isNotEmpty()) FoodField(typed, "Or type it", { typed = it.take(60); unknown = false }) {
                if (typed.isNotBlank()) { if (viewModel.renameTyped(item.id, typed)) { typed = ""; changing = false } else unknown = true }
            }
            if (unknown) Text("I don't know that food yet. Try another word, or add it in Your foods.", color = Color(0xFFFDBA74), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(SqueezeShape.Pill).background(if (on) Brand.Blue else Color.White.copy(alpha = 0.1f))
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 15.dp),
    )
}

@Composable
private fun Nudge(sign: String, words: String, onStep: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).repeatPress(words, onStep), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(sign, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FoodField(value: String, hint: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, shape = SqueezeShape.Tile,
        placeholder = { Text(hint, color = Quiet) },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Brand.BlueLight,
            focusedBorderColor = Brand.BlueLight, unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = { if (value.isNotBlank()) TextButton(onClick = onDone) { Text("Add", color = Brand.BlueLight, fontWeight = FontWeight.Bold) } },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    )
}
