package com.squeeze.app.ui.games

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.squeeze.app.R
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.games.Count
import com.squeeze.core.games.PlateBowl
import kotlin.math.ceil

/** The same colour the page behind the system bars has, so no edge shows. */
internal val GameNavy = Color(0xFF081C45)
internal val GameBlue = Color(0xFF1768FF)
internal val GamePale = Color(0xFFC2D4F7)
internal val GameSun = Color(0xFFFFD84A)
internal val GameGood = Color(0xFF4BE3A0)
internal val GameBad = Color(0xFFFF9A92)

/** A figure that keeps its place in an Arabic line. */
internal fun held(v: Any): String = "\u2066$v\u2069"

/** Three lives, kept left to right. */
internal fun lives(left: Int): String = held("●".repeat(left.coerceIn(0, 3)) + "○".repeat((3 - left).coerceIn(0, 3)))

/** How a game ended: the score, what was reached, and one thing worth taking away. */
internal class GameOver(val score: Int, val head: String, val learn: String)

/** What a game shows around its stage, and what it tells the screen. */
@Stable
internal class GameTable(private val onCount: (Count, Int) -> Unit, private val onOver: (GameOver) -> Unit) {
    var status by mutableStateOf("")
    var ask by mutableStateOf("")
    var askMore by mutableStateOf("")
    var tip by mutableStateOf("")
        private set
    var tipGood by mutableStateOf<Boolean?>(null)
        private set

    fun say(text: String, good: Boolean? = null) {
        tip = text
        tipGood = good
    }

    fun count(count: Count, value: Int) = onCount(count, value)
    fun over(end: GameOver) = onOver(end)
}

/** Every game's page: the way out and the score, the question, the stage, a line of news and the controls. */
@Composable
internal fun GameFrame(
    table: GameTable,
    onExit: () -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
    stage: @Composable BoxScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(GameNavy, Color(0xFF0E3488), GameNavy)))
            .padding(horizontal = 18.dp).padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Leave", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(SqueezeShape.Pill).clickable(role = Role.Button, onClick = onExit).padding(horizontal = 8.dp, vertical = 14.dp),
            )
            Text(table.status, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        if (table.ask.isNotEmpty()) {
            Text(
                table.ask, color = Color.White, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 520.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (table.askMore.isNotEmpty()) {
            Text(table.askMore, color = GamePale, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 520.dp).padding(top = 2.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center, content = stage)
        Text(
            table.tip,
            color = when (table.tipGood) {
                true -> GameGood
                false -> GameBad
                null -> GamePale
            },
            fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 520.dp).heightIn(min = 30.dp).padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = controls)
    }
}

/** A game's wide button. */
@Composable
internal fun GameButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, more: String? = null, quiet: Boolean = false, onClick: () -> Unit) {
    Column(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(SqueezeShape.Panel)
            .background(if (!enabled) Color(0xFF1A2B52) else if (quiet) Color(0xFF123072) else GameBlue)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = if (enabled) Color.White else GamePale, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (more != null) Text(more, color = if (enabled) Color(0xFFE3ECFF) else GamePale, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

/** The gym plates of the merging game, each painted once at the size it is shown. */
internal class Discs(context: Context, private val scale: Float) {
    private val face: Typeface? = runCatching { ResourcesCompat.getFont(context, R.font.outfit) }.getOrNull()
    private val made = arrayOfNulls<ImageBitmap>(PlateBowl.KG.size)

    fun of(kind: Int): ImageBitmap = made[kind] ?: paint(kind).also { made[kind] = it }

    private fun paint(kind: Int): ImageBitmap {
        val r = PlateBowl.RADIUS[kind] * scale
        val side = ceil(r * 2).toInt().coerceAtLeast(2)
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bitmap)
        val m = side / 2f
        val colour = Colours[kind].toArgb()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = colour
        c.drawCircle(m, m, r - 1, p)
        p.shader = RadialGradient(
            m - r * .35f, m - r * .45f, r * 1.55f,
            intArrayOf(0x8CFFFFFF.toInt(), 0x00FFFFFF, 0x00000000, 0x59000000), floatArrayOf(0f, .22f, .62f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawCircle(m, m, r - 1, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        fun ring(at: Float, wide: Float, argb: Int) {
            p.strokeWidth = r * wide
            p.color = argb
            c.drawCircle(m, m, r * at, p)
        }
        ring(.86f, .09f, 0x3D000000)
        ring(.79f, .04f, 0x40FFFFFF)
        if (kind >= 8) ring(.93f, .05f, 0xFFFFF3C4.toInt())
        p.style = Paint.Style.FILL
        val text = PlateBowl.label(kind)
        p.color = if (kind in Bright) 0xFF081C45.toInt() else android.graphics.Color.WHITE
        p.typeface = face
        p.isFakeBoldText = true
        p.textAlign = Paint.Align.CENTER
        p.textSize = r * if (text.length > 3) .62f else if (text.length > 2) .74f else .86f
        c.drawText(text, m, m - (p.ascent() + p.descent()) / 2, p)
        return bitmap.asImageBitmap()
    }

    companion object {
        val Colours = listOf(
            Color(0xFF8A97AD), Color(0xFFB3352C), Color(0xFFDFE6F2), Color(0xFF1F9A5A), GameBlue,
            Color(0xFFFFBF1F), Color(0xFFE0342B), Color(0xFF232B3D), Color(0xFFF0B429), Color.White,
        )
        private val Bright = setOf(2, 5, 8, 9)
    }
}
