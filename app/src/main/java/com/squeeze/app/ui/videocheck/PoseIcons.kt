package com.squeeze.app.ui.videocheck

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.squeeze.core.physique.VideoCheck

/**
 * Line icons for the video check poses, drawn in the same hand as
 * [com.squeeze.app.ui.components.LineIcons]: white 1.7 strokes on a 24 grid, round caps, so
 * they tint and sit in a [com.squeeze.app.ui.components.PremiumIcon] tile like every other
 * icon. Chosen by step here; the emoji kept on [VideoCheck.Step.icon] in core is not drawn.
 */
internal object PoseIcons {
    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.7f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0"

    private val head = circle(12f, 4.5f, 2f)
    private const val SPINE = "M12 6.5v8"
    private const val LEGS = "M12 14.5l-2.5 6.5M12 14.5l2.5 6.5"
    /** Two short marks for the shoulder blades: the figure faces away. */
    private const val BLADES = "M10.2 10.2l-.7 1.6M13.8 10.2l.7 1.6"

    val FrontRelaxed = icon("pose_front", head, SPINE, "M12 8.5l-3.5 5M12 8.5l3.5 5", LEGS)

    val TurnRight = icon(
        "pose_turn_right",
        circle(8f, 4.5f, 2f), "M8 6.5v8", "M8 8.5l-2.5 5M8 8.5l2.5 5", "M8 14.5l-2 6.5M8 14.5l2 6.5",
        "M15 12h6M18.5 9.5 21 12l-2.5 2.5",
    )

    val TurnLeft = icon(
        "pose_turn_left",
        circle(16f, 4.5f, 2f), "M16 6.5v8", "M16 8.5l-2.5 5M16 8.5l2.5 5", "M16 14.5l-2 6.5M16 14.5l2 6.5",
        "M9 12H3M5.5 9.5 3 12l2.5 2.5",
    )

    val BackRelaxed = icon("pose_back", head, SPINE, "M8 8.5h8M8 8.5v5.5M16 8.5v5.5", BLADES, LEGS)

    val FrontDoubleBiceps = icon("pose_front_double_biceps", head, SPINE, "M12 8.5H6.5V4M12 8.5h5.5V4", LEGS)

    val BackDoubleBiceps = icon("pose_back_double_biceps", head, SPINE, "M12 8.5H6.5V4M12 8.5h5.5V4", BLADES, LEGS)

    val FrontLatSpread = icon("pose_front_lat_spread", head, SPINE, "M12 8.5 7 10l3 3.5M12 8.5l5 1.5-3 3.5", LEGS)

    val BackLatSpread = icon("pose_back_lat_spread", head, SPINE, "M12 8.5 7 10l3 3.5M12 8.5l5 1.5-3 3.5", BLADES, LEGS)

    val SideChest = icon("pose_side_chest", head, SPINE, "M12 9l4 2.2-2.2 2.3M12 9.5l3 3.3", "M12 14.5l-1.5 6.5M12 14.5l2.5 6.5")

    val AbsAndThigh = icon(
        "pose_abs_and_thigh",
        head, SPINE, "M12 8.5 8 7.2l1.6-3.4M12 8.5l4-1.3-1.6-3.4", "M11 10.8h2M11 12.6h2",
        "M12 14.5V21M12 14.5l4.5 6",
    )

    fun of(step: VideoCheck.Step): ImageVector = when (step) {
        VideoCheck.Step.FRONT -> FrontRelaxed
        VideoCheck.Step.RIGHT -> TurnRight
        VideoCheck.Step.BACK -> BackRelaxed
        VideoCheck.Step.LEFT -> TurnLeft
        VideoCheck.Step.FRONT_DOUBLE_BICEPS -> FrontDoubleBiceps
        VideoCheck.Step.FRONT_LAT_SPREAD -> FrontLatSpread
        VideoCheck.Step.SIDE_CHEST -> SideChest
        VideoCheck.Step.BACK_DOUBLE_BICEPS -> BackDoubleBiceps
        VideoCheck.Step.BACK_LAT_SPREAD -> BackLatSpread
        VideoCheck.Step.ABS_AND_THIGH -> AbsAndThigh
    }
}
