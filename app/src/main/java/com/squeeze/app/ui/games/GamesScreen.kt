package com.squeeze.app.ui.games

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.data.GamesStore
import com.squeeze.app.ui.components.Haptics
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.LocalNotice
import com.squeeze.app.ui.components.Mark
import com.squeeze.app.ui.components.Marks
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.games.Game
import com.squeeze.core.games.PlateBowl
import com.squeeze.core.motion.BodyPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** For ages 13 to 17: nothing about body fat or calories. */
private val TeenGames = setOf(Game.PLATES, Game.PUMP, Game.RUN)

/**
 * The games: five that end only when you do, each with your own record to chase, and one small
 * challenge a day. Records stay on the phone and count toward nothing else in the app.
 */
@Composable
fun GamesScreen(teen: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { GamesStore(context) }
    val games = if (teen) TeenGames else Game.entries.toSet()
    var playing by rememberSaveable { mutableStateOf<Game?>(null) }
    var round by rememberSaveable { mutableIntStateOf(0) }
    val game = playing?.takeIf { it in games }
    BackHandler(enabled = game != null) { playing = null }
    if (game == null) {
        Hub(store, games, onBack) {
            round++
            playing = it
        }
    } else {
        key(round) { Round(store, games, game, onExit = { playing = null }, onAgain = { round++ }) }
    }
}

/** One go at a game, and how it ended. */
@Composable
private fun Round(store: GamesStore, games: Set<Game>, game: Game, onExit: () -> Unit, onAgain: () -> Unit) {
    val view = LocalView.current
    val notice = LocalNotice.current
    var end by remember { mutableStateOf<Pair<GameOver, Int>?>(null) }
    val table = remember {
        GameTable(
            onCount = { count, value ->
                if (store.meets(games, game, count, value)) {
                    Haptics.confirm(view)
                    notice.show("Today's challenge is done")
                }
            },
            onOver = { end = it to store.finish(game, it.score) },
        )
    }
    val over = end
    if (over == null) {
        when (game) {
            Game.PLATES -> PlateGame(table, onExit)
            Game.PUMP -> PumpGame(table, onExit)
            Game.WEEKS -> WeekGame(table, onExit)
            Game.FOOD -> FoodGame(table, onExit)
            Game.RUN -> RunGame(table, onExit)
        }
    } else {
        Ended(over.first, over.second, onExit, onAgain)
    }
}

@Composable
private fun Ended(end: GameOver, before: Int, onExit: () -> Unit, onAgain: () -> Unit) {
    val table = remember { GameTable({ _, _ -> }, {}) }
    val record = end.score > before
    GameFrame(table, onExit, controls = { GameButton("Play again", onClick = onAgain) }) {
        Column(
            Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                when {
                    record && before > 0 -> "A new record. You passed ${held(number(before))}"
                    record -> "Your first record. Now beat it"
                    else -> "Points short of a new record: ${held(number(before - end.score + 1))}"
                },
                color = if (record) Color(0xFFF5C55E) else GamePale, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            androidx.compose.material3.Text(
                held(number(end.score)), color = Color.White, fontFamily = Outfit, fontSize = 84.sp, lineHeight = 92.sp, fontWeight = FontWeight.Light, maxLines = 1,
            )
            Text(end.head, color = Color.White, fontSize = 16.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
            Text(
                end.learn, color = Color(0xFFE3ECFF), fontSize = 15.sp, lineHeight = 24.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp).clip(SqueezeShape.Card).background(Color(0x24FFFFFF)).padding(18.dp),
            )
        }
    }
}

private fun number(v: Int): String = "%,d".format(Locale.ENGLISH, v)

@Composable
private fun Hub(store: GamesStore, games: Set<Game>, onBack: () -> Unit, onPlay: (Game) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(GameNavy, Color(0xFF0E3488), GameNavy)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Games", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
                Text(
                    "Close", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(SqueezeShape.Pill).clickable(role = Role.Button, onClick = onBack).padding(horizontal = 10.dp, vertical = 14.dp),
                )
            }
            Today(store, games, onPlay)
            Game.entries.filter { it in games }.forEach { Poster(it, store.best(it), onPlay) }
            Text(
                "Your records stay on this phone", color = GamePale, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun Today(store: GamesStore, games: Set<Game>, onPlay: (Game) -> Unit) {
    val challenge = store.challenge(games)
    val done = store.doneToday
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Sheet).background(GameSun).clickable(role = Role.Button) { onPlay(challenge.game) }.padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Today's challenge", color = Color(0xFF4A3900), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(challenge.title, color = Color(0xFF241A00), fontSize = 22.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold)
            Text(
                when {
                    done -> "Done. A new one tomorrow"
                    store.done > 0 -> "Challenges done so far: ${held(store.done)}"
                    else -> "A new one every day"
                },
                color = Color(0xFF4A3900), fontSize = 13.sp,
            )
        }
        if (done) Mark(Marks.Tick, Color(0xFF241A00), 32.dp)
    }
}

@Composable
private fun Poster(game: Game, best: Int, onPlay: (Game) -> Unit) {
    val (ground, ink) = when (game) {
        Game.PLATES -> Color(0xFFDDE7FA) to Color(0xFF081C45)
        Game.PUMP -> Color(0xFF123072) to Color.White
        Game.WEEKS -> Color(0xFF1768FF) to Color.White
        Game.FOOD -> Color(0xFF0C5A3C) to Color.White
        Game.RUN -> Color(0xFF2A1A66) to Color.White
    }
    Box(Modifier.fillMaxWidth().clip(SqueezeShape.Sheet).background(ground).clickable(role = Role.Button) { onPlay(game) }) {
        Column(Modifier.fillMaxWidth().heightIn(min = 156.dp).padding(end = 132.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(game.title, color = ink, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
            Text(game.line, color = ink, fontSize = 14.sp, lineHeight = 21.sp)
            if (best > 0) {
                Text(
                    "Your record: ${held(number(best))}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(SqueezeShape.Pill).background(Color(0xFF050B18)).padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
        // As tall as the words are, whatever the picture.
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.width(132.dp).fillMaxHeight().clipToBounds().clearAndSetSemantics {}, contentAlignment = Alignment.Center) { Art(game) }
        }
    }
}

@Composable
private fun Art(game: Game) {
    val context = LocalContext.current
    val woman = LocalFemaleCoach.current
    when (game) {
        Game.PLATES -> {
            val discs = remember { Discs(context, 2f) }
            Canvas(Modifier.size(120.dp, 140.dp)) {
                val s = size.width / 210f
                for ((kind, x, y) in listOf(Triple(3, 40f, 212f), Triple(5, 140f, 196f), Triple(4, 62f, 136f), Triple(2, 130f, 116f), Triple(1, 84f, 72f))) {
                    val r = PlateBowl.RADIUS[kind] * s
                    drawImage(discs.of(kind), dstOffset = IntOffset((x * s - r).toInt(), (y * s - r).toInt()), dstSize = IntSize((r * 2).toInt(), (r * 2).toInt()))
                }
            }
        }
        Game.PUMP -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(listOf(0, 2, 1), listOf(4, 0, 3), listOf(2, 0, 0)).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { line.forEach { MuscleTile(it, Modifier.size(34.dp)) } }
            }
        }
        Game.WEEKS -> {
            val picture by produceState<ImageBitmap?>(null, woman) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.resources.openRawResource(if (woman) R.raw.stage_woman else R.raw.stage_man).use { it.readBytes() }
                        val pack = BodyPack(bytes)
                        val (from, long) = pack.place(pack.nearest(if (woman) 32f else 24f))
                        BitmapFactory.decodeByteArray(bytes, from, long, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
                    }.getOrNull()
                }
            }
            picture?.let {
                Image(it, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize().padding(top = 8.dp))
            }
        }
        Game.FOOD -> Canvas(Modifier.size(112.dp)) {
            val s = size.width / 220f
            drawCircle(Color.White, 100 * s)
            drawCircle(Color(0xFFEAF1FF), 74 * s)
            drawOval(Color(0xFFE59A4E), Offset(54 * s, 58 * s), Size(84 * s, 58 * s))
            for (k in 0..2) drawLine(Color(0xFFA65F1F), Offset((70 + k * 20) * s, 100 * s), Offset((84 + k * 20) * s, 74 * s), 6 * s, StrokeCap.Round)
            drawCircle(Color.White, 27 * s, Offset(140 * s, 132 * s))
            drawCircle(Color(0xFFFFC533), 12 * s, Offset(140 * s, 132 * s))
            drawArc(Color(0xFF2C9A5B), 200f, 140f, false, Offset(66 * s, 124 * s), Size(34 * s, 30 * s), style = Stroke(9 * s, cap = StrokeCap.Round))
            drawArc(Color(0xFF2C9A5B), 200f, 140f, false, Offset(84 * s, 136 * s), Size(34 * s, 30 * s), style = Stroke(9 * s, cap = StrokeCap.Round))
        }
        Game.RUN -> if (woman) {
            val discs = remember { Discs(context, 3f) }
            Image(discs.of(5), contentDescription = null, modifier = Modifier.size(104.dp))
        } else {
            val sheet = ImageBitmap.imageResource(R.drawable.game_run)
            Canvas(Modifier.fillMaxHeight().aspectRatio(160f / 230f, matchHeightConstraintsFirst = true)) {
                val cell = sheet.width / 9
                drawImage(sheet, IntOffset(cell * 2, 0), IntSize(cell, sheet.height), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()))
            }
        }
    }
}
