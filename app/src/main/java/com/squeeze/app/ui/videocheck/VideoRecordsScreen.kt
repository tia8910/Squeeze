package com.squeeze.app.ui.videocheck

import android.graphics.Bitmap
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.data.videocheck.VideoCheckRecord
import com.squeeze.app.data.videocheck.VideoCheckStore
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.scan.PhysiqueCard
import com.squeeze.core.model.Goal
import com.squeeze.core.physique.VideoCheck
import com.squeeze.core.scan.PhysiqueAnalysis
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class RecordsUi(
    val records: List<VideoCheckRecord> = emptyList(),
    val thumbs: Map<String, Bitmap> = emptyMap(),
    val keep: Int? = VideoCheck.DEFAULT_KEEP,
    val open: VideoCheckRecord? = null,
    val openPhotos: List<Pair<VideoCheck.Step, Bitmap>> = emptyList(),
    val openVideo: File? = null,
)

@HiltViewModel
class VideoRecordsViewModel @Inject constructor(
    private val store: VideoCheckStore,
    private val photos: ScanPhotoStore,
    private val deferred: com.squeeze.app.data.DeferredDeletes,
) : ViewModel() {
    private val _state = MutableStateFlow(RecordsUi())
    val state: StateFlow<RecordsUi> = _state.asStateFlow()

    /** The decrypted copy being played, deleted when the record closes or the screen goes. */
    private var playing: File? = null

    init {
        viewModelScope.launch(Dispatchers.IO) { runCatching { store.sweepPlayback() } }
    }

    fun load() {
        viewModelScope.launch {
            val (records, thumbs) = withContext(Dispatchers.IO) {
                runCatching { store.sealPlainVideos() }
                // A check waiting on Undo after its delete stays out of the list.
                val hidden = deferred.hiddenVideos(deferred.held.value)
                val list = store.list().filter { it.id !in hidden }
                list to list.mapNotNull { r -> r.photos[VideoCheck.Step.FRONT.name]?.let(photos::load)?.let { r.id to it } }.toMap()
            }
            _state.value = _state.value.copy(records = records, thumbs = thumbs, keep = store.keep)
        }
    }

    fun open(record: VideoCheckRecord) {
        viewModelScope.launch {
            val shots = withContext(Dispatchers.IO) {
                VideoCheck.steps.mapNotNull { step -> record.photos[step.name]?.let(photos::load)?.let { step to it } }
            }
            _state.value = _state.value.copy(open = record, openPhotos = shots, openVideo = null)
            if (record.hasVideo) {
                val file = withContext(Dispatchers.IO) { runCatching { store.playable(record.id) }.getOrNull() }
                if (_state.value.open?.id == record.id) {
                    release()
                    playing = file
                    _state.value = _state.value.copy(openVideo = file)
                } else {
                    store.releasePlayable(file)
                }
            }
        }
    }

    fun close() {
        release()
        _state.value = _state.value.copy(open = null, openPhotos = emptyList(), openVideo = null)
    }

    private fun release() {
        val file = playing
        playing = null
        runCatching { store.releasePlayable(file) }
    }

    override fun onCleared() {
        release()
    }

    fun setKeep(keep: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            store.keep = keep
            load()
        }
    }

    /**
     * Deletes a check: it leaves the list now, and its video and photos are held for the Undo
     * window (see DeferredDeletes), then go in [finishDelete], or on the next start.
     */
    fun delete(record: VideoCheckRecord) {
        deferred.hold(setOf(mark(record)))
        close()
        _state.value = _state.value.copy(records = _state.value.records.filter { it.id != record.id })
    }

    /** Undo for [delete]. */
    fun undoDelete(record: VideoCheckRecord) {
        deferred.release(setOf(mark(record)))
        load()
    }

    /** The Undo window closed: the video and photos go now. */
    fun finishDelete(record: VideoCheckRecord) = deferred.commit(setOf(mark(record)))

    private fun mark(record: VideoCheckRecord) = com.squeeze.app.data.DeferredDeletes.VIDEO_KEY + record.id
}

/**
 * Every coached video check on this phone, newest first, each with its video, photos and report.
 */
@Composable
fun VideoRecordsScreen(onClose: () -> Unit, onNew: () -> Unit, viewModel: VideoRecordsViewModel = hiltViewModel()) {
    com.squeeze.app.ui.components.SecureScreen()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    Box(Modifier.fillMaxSize().background(Ink)) {
        val open = state.open
        if (open != null) {
            val notice = com.squeeze.app.ui.components.LocalNotice.current
            RecordDetail(open, state.openPhotos, state.openVideo, onBack = viewModel::close, onDelete = {
                viewModel.delete(open)
                notice.show(
                    "Check deleted",
                    "Undo",
                    onAction = { viewModel.undoDelete(open) },
                    onExpire = { viewModel.finishDelete(open) },
                )
            })
        } else {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
                    .padding(top = 56.dp, start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Your records", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text("Every check with its video and photos", color = Muted, fontSize = 12.5.sp)
                if (state.records.isEmpty()) {
                    Text("No video checks yet.", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 20.dp))
                    WhiteButton("Start a video check", onNew)
                }
                state.records.forEachIndexed { i, r ->
                    val previous = state.records.getOrNull(i + 1)?.bodyFat
                    RecordRow(r, state.thumbs[r.id], previous) { viewModel.open(r) }
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Blue.copy(alpha = 0.1f)).padding(14.dp),
                ) {
                    Text("On your phone only", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Everything stays on this phone. Photos and reports are kept; older videos are cleared.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    Text("Keep videos", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp))
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoCheck.keepChoices.forEach { choice ->
                            val on = state.keep == choice
                            Text(
                                choice?.let { "Last $it" } ?: "All",
                                color = if (on) Ink else Color(0xFFC9D6F0),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clip(RoundedCornerShape(99.dp))
                                    .background(if (on) Color.White else Color.White.copy(alpha = 0.08f))
                                    .clickable { viewModel.setKeep(choice) }.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            // Back inside one check goes to the list, not out of the records.
            androidx.activity.compose.BackHandler(enabled = open != null) { viewModel.close() }
            androidx.compose.foundation.layout.Box(
                Modifier.size(48.dp).clickable(onClickLabel = com.squeeze.app.i18n.tr(if (open != null) "Go back" else "Close")) { if (open != null) viewModel.close() else onClose() },
                contentAlignment = Alignment.Center,
            ) {
                if (open != null) com.squeeze.app.ui.components.BackArrow(Color.White) else com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Close, Color.White, 24.dp)
            }
        }
    }
}

@Composable
private fun RecordRow(r: VideoCheckRecord, thumb: Bitmap?, previous: Double?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(70.dp).height(90.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f))) {
            thumb?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (r.hasVideo) {
                val s = r.durationMs / 1000
                androidx.compose.material3.Text(
                    "▶ %d:%02d".format(s / 60, s % 60),
                    color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(99.dp)).background(Ink.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(dayLabel(r.recordedAt), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                listOfNotNull("Video".takeIf { r.hasVideo }, "%d photos".format(r.photos.size), "Report").joinToString(" + "),
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp),
            )
            r.bodyFat?.let { bf ->
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    androidx.compose.material3.Text("%.1f%%".format(bf), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    previous?.let { p ->
                        val d = bf - p
                        androidx.compose.material3.Text(
                            " %+.1f".format(d).replace("-", "−"),
                            color = if (d <= 0) Green else Color(0xFFFDBA74), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordDetail(
    r: VideoCheckRecord,
    photos: List<Pair<VideoCheck.Step, Bitmap>>,
    video: File?,
    onBack: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(top = 56.dp, start = 16.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(dayLabel(r.recordedAt), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        ReportBody(
            bodyFat = r.bodyFat,
            error = r.bodyFatError,
            calibrated = r.calibrated,
            photos = photos,
            video = video?.let { file -> @Composable { VideoPlayer(file) } },
        )
        ChangesCard(r.changes)
        PoseMarksCard(r.marks)
        val goal = runCatching { Goal.valueOf(r.goal) }.getOrDefault(Goal.HYPERTROPHY)
        PhysiqueAnalysis.report(r.scores, goal, bodyFatPercent = r.bodyFat, measuredFromPhoto = true, symmetry = r.symmetry)
            ?.let { PhysiqueCard(it, posture = r.posture) }
        Text(
            "Delete this check",
            color = Color(0xFFF87171),
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .border(1.dp, Color(0x40F87171), RoundedCornerShape(18.dp))
                .clickable(onClick = onDelete).padding(vertical = 13.dp),
        )
    }
}

@Composable
private fun VideoPlayer(file: File) {
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                setMediaController(MediaController(context).also { it.setAnchorView(this) })
                setVideoPath(file.absolutePath)
                setOnPreparedListener { player -> player.isLooping = false; seekTo(1) }
            }
        },
        modifier = Modifier.fillMaxWidth().height(260.dp),
    )
}

private fun dayLabel(millis: Long): String {
    val day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, java.time.LocalDate.now())
    return when (days) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> "%d days ago".format(days)
    }.let { if (days > 30) day.format(DateTimeFormatter.ofPattern("d MMM yyyy")) else it }
}
