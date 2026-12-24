package com.squeeze.app.ui.composition

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.app.data.photo.MyPictureStore
import com.squeeze.app.data.photo.MyPictureStore.Slot
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.i18n.tr
import com.squeeze.app.scan.BodyDetector
import com.squeeze.app.scan.PhotoLoader
import com.squeeze.app.scan.SelfCut
import com.squeeze.app.scan.SelfLook
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.OrbitLoader
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.rememberReducedMotion
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val Night = Color(0xFF050B18)
private val Panel = Color(0xFF0A1A3C)
private val Tile = Color(0xFF12295C)
private val Blue = Color(0xFF1768FF)
private val Ice = Color(0xFF9CCBFF)
private val Soft = Color(0xFFC2CFE9)

data class MyPictureState(
    /** The user's picture is there but not read yet, so nobody stands on the home for a moment. */
    val waiting: Boolean = false,
    /** The user on the home; null while the coach stands there. */
    val look: SelfLook? = null,
    val has: Boolean = false,
    val fromScan: Boolean = false,
    val hideFace: Boolean = false,
    /** A new picture on its way: being cut, or cut and waiting for a yes. */
    val cutting: Boolean = false,
    val failed: Boolean = false,
    val next: SelfLook? = null,
    /** For the comparison. */
    val nowLook: SelfLook? = null,
    val first: SelfLook? = null,
    val firstScan: MeasurementEntity? = null,
    val firstFailed: Boolean = false,
)

/**
 * The user's own photo where the coach stands. It is cut out on the phone, kept encrypted on the
 * phone, and when it comes from a scan it follows the latest scan by itself.
 */
@HiltViewModel
class MyPictureViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: MyPictureStore,
    private val photos: ScanPhotoStore,
    private val detector: BodyDetector,
    private val measurements: MeasurementDao,
) : ViewModel() {
    private val _state = MutableStateFlow(MyPictureState(waiting = store.showing && store.has(Slot.NOW)))
    val state: StateFlow<MyPictureState> = _state.asStateFlow()

    /** One change to the files at a time. */
    private val turn = Mutex()
    private var female = false
    private var nextSource: String? = null
    private var asked = 0
    private var drawn: List<Any?>? = null

    private suspend fun scans() = measurements.since(Long.MIN_VALUE).filter { it.photoId != null }.sortedWith(compareBy({ it.epochDay }, { it.id }))

    /** Reads what is kept, and brings a picture from a scan up to the latest one. */
    fun sync(female: Boolean) {
        this.female = female
        viewModelScope.launch(Dispatchers.Default) {
            turn.withLock {
                runCatching {
                    val scans = scans()
                    val ids = scans.mapNotNull { it.photoId }
                    // A scan the user deleted takes its picture with it.
                    if (store.source(Slot.FIRST)?.let { it !in ids } == true) store.delete(Slot.FIRST)
                    val source = store.source(Slot.NOW)
                    if (store.has(Slot.NOW) && source != null && source != ids.lastOrNull()) {
                        val cut = ids.lastOrNull()?.let { id -> photos.load(id)?.let { cut(it) } }
                        if (cut != null) store.save(Slot.NOW, cut, ids.last()) else if (source !in ids) store.delete(Slot.NOW)
                    }
                    publish(scans)
                }
                _state.update { it.copy(waiting = false) }
            }
        }
    }

    private suspend fun cut(photo: Bitmap): SelfCut? = try {
        detector.cutOut(photo)
    } finally {
        photo.recycle()
        // The readers take a lot of memory and the home does not need them again.
        detector.close()
    }

    private fun publish(scans: List<MeasurementEntity>) {
        val has = store.has(Slot.NOW)
        val showing = has && store.showing
        val source = store.source(Slot.NOW)
        // Read again only when it is a different picture, so coming back to the home changes nothing.
        val want = listOf(store.version(Slot.NOW), female, store.hideFace)
        val kept = _state.value.look
        val look = if (!showing) null else if (want == drawn && kept != null) kept else store.load(Slot.NOW)?.look(female, store.hideFace)
        drawn = want
        val first = scans.firstOrNull()?.takeIf { it.photoId != source }
        _state.update {
            it.copy(
                look = look, has = has, fromScan = source != null, hideFace = store.hideFace, firstScan = first,
                first = null, nowLook = null,
            )
        }
    }

    private suspend fun publish() = publish(scans())

    fun fromLastScan() = prepare {
        val id = scans().lastOrNull()?.photoId
        nextSource = id
        id?.let { photos.load(it) }
    }

    fun from(uri: Uri, after: () -> Unit = {}) = prepare {
        nextSource = null
        try {
            PhotoLoader.load(context, uri)
        } finally {
            after()
        }
    }

    private fun prepare(photo: suspend () -> Bitmap?) {
        val mine = ++asked
        _state.update { it.copy(cutting = true, failed = false, next = null) }
        viewModelScope.launch(Dispatchers.Default) {
            val look = turn.withLock { runCatching { photo()?.let { cut(it) }?.look(female, store.hideFace) }.getOrNull() }
            // Closed or asked again meanwhile: this one is not wanted.
            if (mine == asked) _state.update { it.copy(cutting = false, failed = look == null, next = look) }
        }
    }

    fun hideFace(on: Boolean) {
        store.hideFace = on
        viewModelScope.launch(Dispatchers.Default) {
            turn.withLock {
                val next = _state.value.next?.cut?.look(female, on)
                _state.update { if (it.next == null) it.copy(hideFace = on) else it.copy(hideFace = on, next = next ?: it.next) }
                if (next == null) runCatching { publish() }
            }
        }
    }

    /** The cut is right: it stands on the home from now on. */
    fun use(done: () -> Unit) {
        val cut = _state.value.next?.cut ?: return
        viewModelScope.launch(Dispatchers.Default) {
            turn.withLock {
                if (store.save(Slot.NOW, cut, nextSource)) {
                    store.showing = true
                    runCatching { publish() }
                }
            }
            withContext(Dispatchers.Main) { done() }
            _state.update { it.copy(next = null) }
        }
    }

    fun drop() {
        asked++
        _state.update { it.copy(cutting = false, failed = false, next = null) }
    }

    fun show(me: Boolean) {
        store.showing = me
        viewModelScope.launch(Dispatchers.Default) { turn.withLock { runCatching { publish() } } }
    }

    fun delete() {
        viewModelScope.launch(Dispatchers.Default) {
            turn.withLock {
                store.deleteAll()
                runCatching { publish() }
            }
        }
    }

    /** The first scan, cut out once and kept, beside the picture on the home. */
    fun compare() {
        _state.update { it.copy(firstFailed = false) }
        viewModelScope.launch(Dispatchers.Default) {
            turn.withLock {
                runCatching {
                    val id = _state.value.firstScan?.photoId
                    if (id != null && store.source(Slot.FIRST) != id) {
                        val cut = photos.load(id)?.let { cut(it) }
                        if (cut != null) store.save(Slot.FIRST, cut, id) else store.delete(Slot.FIRST)
                    }
                    val first = store.load(Slot.FIRST)?.look(female, store.hideFace)
                    val now = _state.value.look ?: store.load(Slot.NOW)?.look(female, store.hideFace)
                    _state.update { it.copy(first = first, nowLook = now, firstFailed = first == null || now == null) }
                }.onFailure { _state.update { it.copy(firstFailed = true) } }
            }
        }
    }
}

private enum class Page { NONE, PICK, CUT, MENU, SELL, COMPARE }

/**
 * The button on the home and everything it opens. Free users are shown what it does; members pick
 * a photo, see it cut out, and stand where the coach stood.
 */
@Composable
internal fun rememberSelfControl(
    measurements: List<MeasurementEntity>,
    female: Boolean,
    pro: Boolean,
    level: Double,
    levelOf: (MeasurementEntity) -> Double?,
    onOpenPro: () -> Unit,
    viewModel: MyPictureViewModel = hiltViewModel(),
): SelfControl {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scanned = remember(measurements) { measurements.mapNotNull { it.photoId } }
    LaunchedEffect(scanned, female, pro) { if (pro) viewModel.sync(female) }
    var page by rememberSaveable { mutableStateOf(Page.NONE) }
    val context = LocalContext.current

    val shot = remember { File(File(context.cacheDir, "camera").apply { mkdirs() }, "me.jpg") }
    val shotUri = remember { androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", shot) }
    fun cutting(start: () -> Unit) {
        start()
        page = Page.CUT
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) cutting { viewModel.from(shotUri) { runCatching { shot.delete() } } } else runCatching { shot.delete() }
    }
    val access = com.squeeze.app.ui.form.rememberCameraAccess(askOnStart = false)
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) camera.launch(shotUri) else denied = true
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { cutting { viewModel.from(it) } } }

    val close = { page = Page.NONE; viewModel.drop() }
    when (page) {
        Page.NONE -> Unit
        Page.PICK -> Sheet(close) {
            Title("You in the coach's place", "Stand facing the phone with your arms a little away from your body.")
            if (scanned.isNotEmpty()) {
                Choice(LineIcons.Scan, "From your last scan", "Follows every new scan by itself", main = true) { cutting(viewModel::fromLastScan) }
            }
            Choice(LineIcons.Camera, "Take a photo", "With your phone's camera", main = scanned.isEmpty()) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (granted) camera.launch(shotUri) else if (denied && access.blocked) access.openSettings() else permission.launch(Manifest.permission.CAMERA)
            }
            Choice(LineIcons.Person, "Choose a photo", "Any clear photo from the front") {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            Text("The photo stays on your phone. You can delete it any time.", color = Soft, fontSize = 14.sp, lineHeight = 20.sp)
            Quiet("Cancel", close)
        }
        Page.MENU -> Sheet(close) {
            Title("Who stands on your home?", "You can switch any time.")
            Choice(LineIcons.Person, "Me", if (state.fromScan) "From your last scan" else "Your own photo", main = state.look != null) {
                if (state.look == null) sweepAgain()
                viewModel.show(true)
                page = Page.NONE
            }
            Choice(LineIcons.Train, "The coach", null, main = state.look == null) {
                if (state.look != null) sweepAgain()
                viewModel.show(false)
                page = Page.NONE
            }
            FaceSwitch(state.hideFace, viewModel::hideFace)
            Choice(LineIcons.Camera, "Change my photo", null) { page = Page.PICK }
            Choice(Icons.Default.Delete, "Delete my photo", "It leaves the phone for good") {
                sweepAgain()
                viewModel.delete()
                page = Page.NONE
            }
            Quiet("Close", close)
        }
        Page.SELL -> Sheet(close) {
            Icon(LineIcons.Crown, null, Modifier.size(34.dp), tint = com.squeeze.app.ui.theme.Brand.Gold)
            Title("Watch your own body change", "Your photo in the coach's place, your strengths on it in colour, and your first scan beside today with one swipe.")
            PrimaryButton("See Pro", onClick = { page = Page.NONE; onOpenPro() })
            Quiet("Not now", close)
        }
        Page.CUT -> Full(close) {
            CutPage(
                state, onFace = viewModel::hideFace,
                onUse = { viewModel.use { sweepAgain(); page = Page.NONE } },
                onOther = { viewModel.drop(); page = Page.PICK },
            )
        }
        Page.COMPARE -> Full(close) { ComparePage(state, state.firstScan?.let(levelOf), level, close) }
    }
    // After the phone took the app away mid way there is nothing to go on with.
    LaunchedEffect(page) {
        val now = viewModel.state.value
        if (page == Page.CUT && !now.cutting && now.next == null && !now.failed) page = Page.PICK
        if (page == Page.COMPARE) viewModel.compare()
    }
    DisposableEffect(Unit) { onDispose { if (page != Page.CUT) runCatching { if (shot.exists() && page == Page.NONE) shot.delete() } } }

    val look = state.look.takeIf { pro }
    val open = { page = if (!pro) Page.SELL else if (state.has) Page.MENU else Page.PICK }
    val waiting = pro && state.waiting
    return remember(look, pro, waiting, state.firstScan, state.has) {
        SelfControl(look, pro, waiting, open, if (look != null && state.firstScan != null) ({ page = Page.COMPARE }) else null)
    }
}

@Composable
private fun Full(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false, securePolicy = SecureFlagPolicy.SecureOn),
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0A2154), Night)))) { content() }
    }
}

@Composable
private fun Sheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClose() } }.statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Panel)
                    // A tap on the sheet itself does not close it.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { content() }
        }
    }
}

@Composable
private fun Title(title: String, line: String) {
    Text(title, color = Color.White, fontSize = 23.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
    Text(line, color = Soft, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun Choice(icon: ImageVector, title: String, line: String?, main: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (main) Blue else Tile)
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (main) Color.White else Ice)
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
            if (line != null) Text(line, color = if (main) Color(0xFFE3EDFF) else Soft, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun Quiet(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Soft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FaceSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tile)
            .toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Hide my face", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = null)
    }
}

/** Where a standing picture goes in the space it has: whole, in the middle, against the top. */
private fun DrawScope.standing(image: ImageBitmap, room: Float, alpha: Float = 1f) {
    val k = min(room / image.height, size.width / image.width)
    val w = image.width * k
    drawImage(
        image, dstOffset = IntOffset(((size.width - w) / 2).toInt(), 0), dstSize = IntSize(w.toInt(), (image.height * k).toInt()),
        alpha = alpha, filterQuality = FilterQuality.Medium,
    )
}

/** The photo, then a line of light that takes away what is behind the user, then the question. */
@Composable
private fun CutPage(state: MyPictureState, onFace: (Boolean) -> Unit, onUse: () -> Unit, onOther: () -> Unit) {
    val still = rememberReducedMotion()
    val before = state.next?.cut?.before
    val line = remember(before) { Animatable(0f) }
    LaunchedEffect(before) {
        if (before != null) if (still) line.snapTo(1f) else line.animateTo(1f, tween(2_400, easing = FastOutSlowInEasing))
    }
    var saving by remember(before) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val next = state.next
            if (next != null && before != null) {
                val photo = remember(before) { before.asImageBitmap() }
                val figure = remember(next) { next.figure.asImageBitmap() }
                Canvas(Modifier.fillMaxSize().semantics { contentDescription = tr("Your photo") }) {
                    val tall = min(size.height, size.width * photo.height / photo.width)
                    val y = tall * line.value
                    if (y > 0f) clipRect(bottom = if (line.value >= 1f) size.height else y) { standing(figure, size.height) }
                    if (line.value < 1f) {
                        clipRect(top = y) { standing(photo, size.height) }
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x9936A0FF)), startY = y - 70.dp.toPx(), endY = y), Offset(0f, y - 70.dp.toPx()), Size(size.width, 70.dp.toPx()))
                        drawRect(Color.White, Offset(0f, y - 1.dp.toPx()), Size(size.width, 2.5.dp.toPx()))
                    }
                }
            } else if (state.cutting) {
                OrbitLoader(size = 56.dp)
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                state.failed -> {
                    Title("We could not find you in this photo", "Use a photo from the front with your shoulders and hips in it, and nobody else.")
                    PrimaryButton("Try another photo", onClick = onOther)
                }
                state.next == null || line.value < 1f -> Title("Taking you out of the background", "This happens on your phone.")
                else -> {
                    Title("Does the outline look right?", "This is how you will stand on your home.")
                    FaceSwitch(state.hideFace, onFace)
                    PrimaryButton("Use this photo", onClick = { saving = true; onUse() }, enabled = !saving)
                    Quiet("Another photo", onOther)
                }
            }
        }
    }
}

/** The first scan on the left and today on the right, with a line between them to drag. */
@Composable
private fun ComparePage(state: MyPictureState, before: Double?, now: Double, onClose: () -> Unit) {
    var split by remember { mutableFloatStateOf(0.5f) }
    val still = rememberReducedMotion()
    val opening = remember { Animatable(if (still) 0f else 0.35f) }
    val first = state.first
    val today = state.nowLook
    LaunchedEffect(first != null) { if (first != null) opening.animateTo(0f, tween(1_400, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 16.dp)) {
        // Time reads from the left here in both languages, as on the photo comparison.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Level("First scan", before, Alignment.Start, Modifier.weight(1f))
                Level("Now", now, Alignment.End, Modifier.weight(1f))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (first != null && today != null) {
                    val a = remember(first) { first.figure.asImageBitmap() }
                    val b = remember(today) { today.figure.asImageBitmap() }
                    val says = tr("Compare your first scan with now")
                    Canvas(
                        Modifier.fillMaxSize()
                            .semantics {
                                contentDescription = says
                                progressBarRangeInfo = ProgressBarRangeInfo(split, 0f..1f)
                                setProgress { split = it.coerceIn(0f, 1f); true }
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, by ->
                                    change.consume()
                                    split = (split + by / size.width).coerceIn(0.04f, 0.96f)
                                }
                            },
                    ) {
                        val x = size.width * (split + opening.value).coerceIn(0.04f, 0.96f)
                        clipRect(right = x) { standing(a, size.height) }
                        clipRect(left = x) { standing(b, size.height) }
                        drawRect(Color(0xFFDFF0FF), Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
                        val hub = Offset(x, size.height * 0.5f)
                        drawCircle(Color(0xFFEAF1FF), 21.dp.toPx(), hub)
                        for (s in listOf(-1f, 1f)) {
                            val tip = hub + Offset(s * 11.dp.toPx(), 0f)
                            for (v in listOf(-1f, 1f)) drawLine(Color(0xFF081C45), tip, tip + Offset(-s * 5.dp.toPx(), v * 5.dp.toPx()), 2.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                    }
                } else if (state.firstFailed) {
                    Text("Your first scan photo could not be cut out.", color = Soft, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(32.dp))
                } else {
                    OrbitLoader(size = 56.dp)
                }
            }
        }
        Box(Modifier.padding(horizontal = 20.dp)) { PrimaryButton("Done", onClick = onClose) }
    }
}

@Composable
private fun Level(label: String, percent: Double?, side: Alignment.Horizontal, modifier: Modifier) {
    Column(modifier, horizontalAlignment = side) {
        Text(label, color = Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (percent != null) {
            androidx.compose.material3.Text(
                "\u2066%.1f%%\u2069".format(java.util.Locale.ENGLISH, percent), color = Color.White, fontSize = 28.sp, lineHeight = 34.sp,
                fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
