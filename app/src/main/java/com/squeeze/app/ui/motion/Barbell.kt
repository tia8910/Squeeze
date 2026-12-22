package com.squeeze.app.ui.motion

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.core.motion.BarLoad
import kotlin.math.abs
import kotlin.math.sin

/** One pair of plates on the drawn bar. [out] is how far off its place it still is, 0 on it. */
private class Plate(val kg: Double, var out: Float) {
    var speed = 0f
    var leaving = false
}

/** Height as a share of the drawing, width in dp, and light, middle and dark of its face. */
private class PlateLook(val tall: Float, val wide: Float, val face: List<Color>)

private val DeepBlue = listOf(Color(0xFF6DB7FF), Color(0xFF1768FF), Color(0xFF0A3AA8))
private val NavyFace = listOf(Color(0xFF5A78B8), Color(0xFF1B3B80), Color(0xFF0B1E47))
private val SteelFace = listOf(Color(0xFFDFE5EE), Color(0xFF9AA4B4), Color(0xFF4D576A))

private fun look(kg: Double) = when {
    kg >= 25 -> PlateLook(0.96f, 21f, NavyFace)
    kg >= 20 -> PlateLook(0.96f, 18f, DeepBlue)
    kg >= 15 -> PlateLook(0.82f, 16f, NavyFace)
    kg >= 10 -> PlateLook(0.68f, 14f, SteelFace)
    kg >= 5 -> PlateLook(0.5f, 12f, SteelFace)
    kg >= 2.5 -> PlateLook(0.38f, 9f, SteelFace)
    else -> PlateLook(0.3f, 7f, SteelFace)
}

/**
 * A barbell loaded with the plates that make [totalKg]: they slide on as the weight goes up and
 * off as it comes down, and the bar shakes when a set is logged ([sets] goes up). It draws
 * frames only while something on it is moving.
 */
@Composable
fun Barbell(totalKg: Double, sets: Int, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion()
    val context = LocalContext.current
    val side = remember(totalKg) { BarLoad.side(totalKg) }
    val plates = remember { ArrayList<Plate>().apply { side.forEach { add(Plate(it, 0f)) } } }
    val shake = remember { floatArrayOf(0f, 0f) }
    var frame by remember { mutableLongStateOf(0L) }
    val first = remember { booleanArrayOf(true) }
    val lastSets = remember { intArrayOf(sets) }

    LaunchedEffect(side, sets) {
        if (sets > lastSets[0]) shake[0] = 1f
        lastSets[0] = sets
        // Plates that stay, stay; from the first that differs outward, the old go and the new come.
        val on = plates.filter { !it.leaving }
        var same = 0
        while (same < on.size && same < side.size && on[same].kg == side[same]) same++
        on.drop(same).forEach { it.leaving = true }
        side.drop(same).forEachIndexed { i, kg -> plates += Plate(kg, 1f + i * 0.16f) }
        val arrived = side.size - same
        if (still) {
            plates.removeAll { it.leaving }
            plates.forEach { it.out = 0f }
            shake[0] = 0f
            frame++
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        val start = last
        var clanked = first[0] || arrived == 0
        first[0] = false
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.033f)
            last = now
            for (p in plates) {
                if (p.leaving) {
                    p.speed += 9f * dt
                } else {
                    p.speed += (-p.out * 190f - p.speed * 15f) * dt
                }
                p.out += p.speed * dt
            }
            // The sound lands with the plate, once however many go on together.
            if (!clanked && plates.any { !it.leaving && it.out < 0.12f && it.speed < -0.5f }) {
                clanked = true
                GymSounds.play(context, GymSound.PLATE_ON)
            }
            plates.removeAll { it.leaving && it.out > 1.4f }
            shake[0] *= (1f - 4.5f * dt)
            shake[1] = (now - start) / 1_000_000_000f
            frame++
            if (shake[0] < 0.02f && plates.none { it.leaving || abs(it.out) > 0.004f || abs(it.speed) > 0.02f }) break
        }
        plates.forEach { it.out = 0f; it.speed = 0f }
        shake[0] = 0f
        frame++
    }

    val words = com.squeeze.app.i18n.tr("A barbell loaded to {0} kg").replace("{0}", if (totalKg % 1.0 == 0.0) "${totalKg.toInt()}" else "$totalKg")
    Canvas(modifier.semantics { contentDescription = words }) {
        if (frame < 0) return@Canvas
        val mid = size.height / 2 + shake[0] * sin(shake[1] * 27f) * 7.dp.toPx()
        val sleeve = size.width * 0.33f
        bar(mid, sleeve)
        // From the collar out: each plate sits against the one before it.
        var at = sleeve - 9.dp.toPx()
        for (p in plates) {
            val l = look(p.kg)
            val w = l.wide.dp.toPx()
            val h = size.height * l.tall
            val off = p.out * size.width * 0.4f
            val alpha = (1.25f - p.out).coerceIn(0f, 1f)
            val x = at - w - off
            for (left in listOf(x, size.width - x - w)) {
                drawRoundRect(
                    Brush.verticalGradient(l.face, mid - h / 2, mid + h / 2),
                    Offset(left, mid - h / 2), Size(w - 1.5.dp.toPx(), h), CornerRadius(4.dp.toPx()), alpha = alpha,
                )
                drawRect(Color.White.copy(alpha = 0.26f * alpha), Offset(left + 2.dp.toPx(), mid - h / 2 + 5.dp.toPx()), Size(1.5.dp.toPx(), h - 10.dp.toPx()))
            }
            at -= w
        }
    }
}

private fun DrawScope.bar(mid: Float, sleeve: Float) {
    val steel = listOf(Color(0xFFEEF2F8), Color(0xFF9AA4B4), Color(0xFF5E687A))
    val thin = 7.dp.toPx()
    val thick = 13.dp.toPx()
    val edge = 4.dp.toPx()
    val brush = Brush.verticalGradient(steel, mid - thick / 2, mid + thick / 2)
    drawRect(brush, Offset(edge, mid - thin / 2), Size(size.width - edge * 2, thin))
    drawRect(brush, Offset(edge, mid - thick / 2), Size(sleeve - edge, thick))
    drawRect(brush, Offset(size.width - sleeve, mid - thick / 2), Size(sleeve - edge, thick))
    val collar = Size(6.dp.toPx(), 25.dp.toPx())
    drawRect(Color(0xFF7D8798), Offset(sleeve - 8.dp.toPx(), mid - collar.height / 2), collar)
    drawRect(Color(0xFF7D8798), Offset(size.width - sleeve + 2.dp.toPx(), mid - collar.height / 2), collar)
}
