package com.squeeze.app.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Haptics
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.games.Count
import com.squeeze.core.games.PumpBoard
import com.squeeze.core.games.PumpTile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max

/** Chest, back, arms, shoulders, legs: the board's five muscles. */
internal val MuscleColours = listOf(Color(0xFFFF5A52), Color(0xFF2F93FF), Color(0xFFFFC62E), Color(0xFFA77BFF), Color(0xFF27C987))
private val MuscleNames = listOf("Chest", "Back", "Arms", "Shoulders", "Legs")

/** Where each muscle is in the coach's sheet of muscles. */
private val ZoneColumn = intArrayOf(1, 3, 2, 0, 4)

private val Marks = listOf(
    "M4 20h32M9 12v16M14 9v22M26 9v22M31 12v16",
    "M4 8h32M12 8v8l8 6 8-6V8M20 22v10",
    "M11 29 29 11M7 25l8 8M10 21l9 9M25 7l8 8M21 10l9 9",
    "M14 16c-3-10 15-10 12 0M20 14a10 10 0 1 0 .1 0",
    "M8 10v18h25c1-6-5-7-9-9-4-2-5-6-5-9M8 23h22",
)
private const val STAR = "m20 5 4.6 9.6 10.4 1.4-7.6 7.3 1.9 10.4L20 28.6l-9.3 5.1 1.9-10.4L5 16l10.4-1.4z"

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

/** One muscle's tile, or the star that joins any chain. */
@Composable
internal fun MuscleTile(muscle: Int, modifier: Modifier = Modifier, star: Boolean = false) {
    val mark = remember(muscle, star) { path(if (star) STAR else Marks[muscle]) }
    Canvas(modifier.aspectRatio(1f)) {
        val round = androidx.compose.ui.geometry.CornerRadius(size.width * .28f)
        val base = if (star) Color.White else MuscleColours[muscle]
        drawRoundRect(base, cornerRadius = round)
        drawRoundRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent, Color.Black.copy(alpha = .16f))),
            cornerRadius = round,
        )
        val s = size.width / 40f * .74f
        withTransform({
            translate(size.width * .13f, size.height * .13f)
            scale(s, s, Offset.Zero)
        }) {
            if (star) drawPath(mark, Color(0xFF081C45))
            else drawPath(mark, if (muscle == 2) Color(0xFF241A00) else Color.White, style = Stroke(3.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Draw a chain of one muscle. What just worked pays little, what has rested pays double. */
@Composable
internal fun PumpGame(table: GameTable, onExit: () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val board = remember { PumpBoard() }
    val chain = remember { mutableStateListOf<Int>() }
    var turn by remember { mutableIntStateOf(0) }
    var longest by remember { mutableIntStateOf(0) }
    var over by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        table.status = held(0)
        table.say("Draw over 3 equal muscles or more. Six give you a star that joins anything.")
    }

    fun touched() {
        val worth = board.worth(chain)
        val long = held(chain.size)
        val points = held("+$worth")
        when {
            worth == 0 -> table.say("Join at least 3")
            chain.size >= PumpBoard.STAR_AT -> table.say("$long muscles: $points and a star", true)
            else -> table.say("$long muscles: $points", true)
        }
    }

    fun add(i: Int) {
        if (i < 0) return
        if (chain.size > 1 && i == chain[chain.size - 2]) {
            chain.removeAt(chain.lastIndex)
            touched()
        } else if (board.fits(chain, i)) {
            chain += i
            Haptics.tick(view)
            touched()
        }
    }

    fun finish() {
        val drawn = chain.toList()
        chain.clear()
        if (drawn.isEmpty()) return
        val pay = board.muscle(drawn)?.let(board::multiplier) ?: 2.0
        val move = board.play(drawn) ?: return table.say("Join at least 3")
        longest = max(longest, drawn.size)
        turn++
        table.status = held("%,d".format(java.util.Locale.ENGLISH, board.total))
        table.count(Count.BEST, drawn.size)
        table.count(Count.LEVEL, board.level)
        val got = held("+${move.points}")
        when {
            move.levelUp -> {
                Haptics.confirm(view)
                table.say("Level ${held(board.level)}. ${held(PumpBoard.LEVEL_MOVES)} more moves for you.", true)
            }
            pay > 1 -> table.say("$got · A rested muscle pays double", true)
            pay < 1 -> table.say("$got · Tired muscle, let it rest for two moves", false)
            else -> table.say(got, true)
        }
        if (move.out) {
            over = true
            scope.launch {
                delay(900)
                table.over(
                    GameOver(
                        board.total, "You reached level ${held(board.level)}, with a longest chain of ${held(longest)}.",
                        "Move between muscles. One that rests for two moves pays double, and training works the same way.",
                    ),
                )
            }
        }
    }

    GameFrame(table, onExit, controls = {}) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val top = 176.dp
            val wide = maxWidth
            val side = minOf(maxWidth, maxHeight - top - 12.dp, 520.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.width(maxOf(side, minOf(wide, 320.dp))).height(top), verticalAlignment = Alignment.CenterVertically) {
                    // Read here, so every move redraws him.
                    val rests = remember(turn) { List(PumpBoard.MUSCLES) { board.rested(it) } }
                    Worked(rests, Modifier.fillMaxHeight().aspectRatio(.6f))
                    Standing(board, turn, Modifier.weight(1f).padding(start = 12.dp))
                }
                Box(Modifier.padding(top = 12.dp).size(side)) {
                    // Drawn from the left in Arabic too: the board has no reading direction.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Board(board, turn, chain, enabled = !over, onTouch = ::add, onStart = { chain.clear() }, onLift = ::finish, onCancel = { chain.clear() })
                    }
                }
            }
        }
    }
}

/** The coach, with the muscles that just worked still lit. */
@Composable
private fun Worked(rests: List<Int>, modifier: Modifier) {
    val woman = LocalFemaleCoach.current
    val body = ImageBitmap.imageResource(if (woman) R.drawable.coach_f_scan_line_still else R.drawable.coach_scan_line_still)
    val zones = ImageBitmap.imageResource(if (woman) R.drawable.game_f_zones else R.drawable.game_zones)
    val lit = rests.mapIndexed { m, r -> animateFloatAsState(if (r == 0) .95f else if (r == 1) .45f else 0f, tween(350), label = "muscle$m") }
    Canvas(modifier) {
        val to = IntSize(size.width.toInt(), size.height.toInt())
        // The same piece of the picture the muscles were cut from.
        val top = if (woman) 10 else 60
        drawImage(body, IntOffset(body.width * 60 / 720, body.height * top / 1280), IntSize(body.width * 600 / 720, body.height * 1000 / 1280), IntOffset.Zero, to)
        val wide = zones.width / 5
        lit.forEachIndexed { m, a ->
            if (a.value > .01f) {
                drawImage(
                    zones, IntOffset(ZoneColumn[m] * wide, 0), IntSize(wide, zones.height), IntOffset.Zero, to,
                    alpha = a.value, colorFilter = ColorFilter.tint(MuscleColours[m], BlendMode.Modulate),
                )
            }
        }
    }
}

/** The level, the moves left and what each muscle pays now. */
@Composable
private fun Standing(board: PumpBoard, turn: Int, modifier: Modifier) {
    val now = remember(turn) { Triple(board.level, board.moves, board.points / board.need.toFloat()) }
    val pays = remember(turn) { List(PumpBoard.MUSCLES) { board.multiplier(it) } }
    val filled by animateFloatAsState(now.third.coerceIn(0f, 1f), tween(350), label = "level")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Level ${held(now.first)}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().height(8.dp).clip(SqueezeShape.Pill).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(filled).clip(SqueezeShape.Pill).background(Color(0xFF6CB8FF)))
        }
        Text("Moves left: ${held(now.second)}", color = if (now.second < 4) GameBad else GamePale, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pays.forEachIndexed { m, pay ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    MuscleTile(m, Modifier.fillMaxWidth().graphicsLayer { alpha = if (pay < 1) .4f else 1f })
                    val shown = held("×" + if (pay % 1.0 == 0.0) pay.toInt() else pay)
                    val name = tr(MuscleNames[m])
                    Text(
                        shown, color = if (pay > 1) GameGood else if (pay < 1) GamePale else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, modifier = Modifier.clearAndSetSemantics { contentDescription = "$name $shown" },
                    )
                }
            }
        }
    }
}

@Composable
private fun Board(
    board: PumpBoard, turn: Int, chain: List<Int>, enabled: Boolean,
    onTouch: (Int) -> Unit, onStart: () -> Unit, onLift: () -> Unit, onCancel: () -> Unit,
) {
    val n = PumpBoard.SIDE
    val tiles = remember(turn) { board.tiles }
    val muscle = if (chain.isEmpty()) null else board.muscle(chain)
    val describe = tr("The board of muscles")
    BoxWithConstraints(
        Modifier.fillMaxSize().clip(SqueezeShape.Card).background(Color(0x66050B18))
            .clearAndSetSemantics { contentDescription = describe }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                fun at(p: Offset): Int {
                    val x = p.x / size.width * n
                    val y = p.y / size.height * n
                    if (x < 0 || y < 0 || x >= n || y >= n) return -1
                    // The corners of a square belong to nobody, so a slanting finger does not catch the ones beside it.
                    return if (hypot(x - floor(x) - .5f, y - floor(y) - .5f) < .44f) floor(y).toInt() * n + floor(x).toInt() else -1
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    onStart()
                    onTouch(at(down.position))
                    while (true) {
                        val finger = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture onCancel()
                        // A quick finger skips squares between two frames; the way it took is walked.
                        val from = finger.previousPosition
                        val way = finger.position - from
                        val steps = (max(abs(way.x), abs(way.y)) / (size.width / n / 4f)).toInt() + 1
                        for (k in 1..steps) onTouch(at(from + way * (k / steps.toFloat())))
                        finger.consume()
                        if (!finger.pressed) break
                    }
                    onLift()
                }
            },
    ) {
        val cell = maxWidth / n
        tiles.forEachIndexed { i, tile ->
            key(tile.id) {
                Falling(tile, i, n, picked = i in chain, dim = chain.isNotEmpty() && i !in chain && !tile.star && muscle != null && tile.muscle != muscle, Modifier.size(cell).padding(cell * .06f), cell.value)
            }
        }
        Canvas(Modifier.fillMaxSize()) { line(chain, n) }
    }
}

private fun DrawScope.line(chain: List<Int>, n: Int) {
    val c = size.width / n
    fun at(i: Int) = Offset((i % n + .5f) * c, (i / n + .5f) * c)
    for (k in 1 until chain.size) drawLine(Color.White.copy(alpha = .85f), at(chain[k - 1]), at(chain[k]), c * .13f, StrokeCap.Round)
}

/** One tile, which falls to its square when what was under it goes. */
@Composable
private fun Falling(tile: PumpTile, at: Int, n: Int, picked: Boolean, dim: Boolean, modifier: Modifier, cell: Float) {
    val row = at / n
    val y = remember { Animatable(row - 1.4f) }
    LaunchedEffect(row) { y.animateTo(row.toFloat(), tween(260)) }
    val grown by animateFloatAsState(if (picked) 1.08f else 1f, tween(90), label = "picked")
    MuscleTile(
        tile.muscle,
        modifier.graphicsLayer {
            translationX = (at % n) * cell * density
            translationY = y.value * cell * density
            scaleX = grown
            scaleY = grown
            alpha = if (dim) .38f else 1f
        },
        star = tile.star,
    )
}
