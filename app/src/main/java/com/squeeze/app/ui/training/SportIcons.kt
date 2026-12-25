package com.squeeze.app.ui.training

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.core.coach.TrainingTime
import com.squeeze.core.workout.Discipline

/**
 * Line glyphs for sports, times of day and a few tools, in the same hand as [LineIcons]: one
 * stroke weight and rounded caps, so they sit in a [com.squeeze.app.ui.components.PremiumIcon]
 * tile or tint like any other icon. They take the place of emoji, which look different on every
 * phone and cannot be tinted.
 */
object SportIcons {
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

    val Run = icon("run", circle(14.5f, 4.5f, 1.8f), "M8 21l3-5.5 3 2v4.5", "M11 15.5l1.5-5.5 4 3h3", "M12.5 10 8.5 9l-2.5 3")
    val Bike = icon("bike", circle(6f, 16.5f, 3.5f), circle(18f, 16.5f, 3.5f), "M6 16.5l4-7h6l2 7M10 9.5l3 7h-3M14.5 6.5h2.5")
    val Swim = icon("swim", circle(16f, 6f, 1.8f), "M5 11.5l5-3 3 3.5", "M3 16c1.5 1.3 3 1.3 4.5 0s3-1.3 4.5 0 3 1.3 4.5 0 3-1.3 4.5 0", "M3 20c1.5 1.3 3 1.3 4.5 0s3-1.3 4.5 0 3 1.3 4.5 0 3-1.3 4.5 0")
    val Stretch = icon("stretch", circle(12f, 5f, 1.8f), "M12 8v6M5 9.5l7 1.5 7-1.5M8 20.5l4-6.5 4 6.5")
    val Bar = icon("bar", "M3.5 4.5h17", circle(12f, 9.5f, 1.8f), "M8.5 4.5 10 11.5h4l1.5-7M10.5 11.5 10 20.5M13.5 11.5l.5 9")
    val Kettlebell = icon("kettlebell", "M9 8.5a3 3 0 0 1 6 0", "M8 9h8l1.5 3a6 6 0 1 1-11 0z")
    val Glove = icon("glove", "M7 20.5v-4l-2-3V8a4 4 0 0 1 4-4h5a4 4 0 0 1 4 4v6.5l-2 2v4z", "M7 20.5h9M9 9.5h5")
    val Ball = icon("ball", circle(12f, 12f, 8.5f), "M12 7.5l3.5 2.5-1.3 4h-4.4L8.5 10z", "M12 3.5v4M15.5 10l4.5-1.5M14.2 14l2.8 4.5M9.8 14 7 18.5M8.5 10 4 8.5")
    val Climb = icon("climb", "M3 20.5 9.5 9l3.5 5 2.5-3.5 5.5 10z", "M9.5 9l2-3.5 1.5 2")
    val Racket = icon("racket", circle(14.5f, 9.5f, 6f), "M10.3 13.7 4 20", circle(5f, 7f, 1.5f))
    /** A runner carrying a barbell overhead. */
    val Hybrid = icon("hybrid", "M4 4v5M7 3v7M17 3v7M20 4v5M7 6.5h10", circle(12f, 11f, 1.7f), "M9 6.5v3.5l3 4 3-4V6.5", "M12 14v2.5l-3.5 4.5M12 16.5l3 1.5v3")
    /** A loaded sled on its runners. */
    val Sled = icon("sled", "M3 20h15a3 3 0 0 0 3-3", "M6 20v-3.5h10V20", "M8 16.5v-5h6v5M9 11.5v-4h4v4", "M6 16.5V6.5L3.5 4.5")
    val Sunrise = icon("sunrise", "M6 16.5a6 6 0 0 1 12 0", "M3 19.5h18M12 3.5v3M4.5 9l2 1.5M19.5 9l-2 1.5")
    val Sunset = icon("sunset", "M6 16.5a6 6 0 0 1 12 0", "M3 19.5h18M12 3.5v4l-2-2M12 7.5l2-2")
    val Gallery = icon("gallery", "M4 5.5h16v13H4z", "M4 16l5-5 4 4 2.5-2.5L20 16", circle(15.5f, 9f, 1.5f))

    /** The glyph for a sport. */
    fun of(discipline: Discipline): ImageVector = when (discipline) {
        Discipline.GYM -> LineIcons.Train
        Discipline.CALISTHENICS -> Bar
        Discipline.PILATES -> Stretch
        Discipline.YOGA -> Stretch
        Discipline.RUNNING -> Run
        Discipline.CYCLING -> Bike
        Discipline.SWIMMING -> Swim
        Discipline.HIIT -> LineIcons.Bolt
        Discipline.CROSSFIT -> Kettlebell
        Discipline.MARTIAL_ARTS -> Glove
        Discipline.TEAM_SPORTS -> Ball
        Discipline.CLIMBING -> Climb
        Discipline.RACKET -> Racket
        Discipline.HYBRID -> Hybrid
        Discipline.HYROX -> Sled
    }

    /** The glyph for a time of day. */
    fun of(time: TrainingTime): ImageVector = when (time) {
        TrainingTime.EARLY_MORNING -> Sunrise
        TrainingTime.MORNING -> LineIcons.Sun
        TrainingTime.AFTERNOON -> LineIcons.Sun
        TrainingTime.EVENING -> Sunset
        TrainingTime.NIGHT -> LineIcons.Moon
    }
}
