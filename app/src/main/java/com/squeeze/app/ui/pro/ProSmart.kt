package com.squeeze.app.ui.pro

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.FeatureStore
import com.squeeze.app.data.ProPreview
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.animatedBar
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.pro.ProFacts
import com.squeeze.core.pro.ProFeature
import com.squeeze.core.pro.ProOffer
import com.squeeze.core.pro.ProPitch
import com.squeeze.core.pro.ProValue
import com.squeeze.core.pro.TrialCoach

private val Gold = Color(0xFFF5C55E)
private val Night = Color(0xFF0E1A33)
private val NightLine = Color(0xFF22345A)
private val NightSoft = Color(0xFFD3DDF2)

internal fun ProFeature.icon(): ImageVector = when (this) {
    ProFeature.TRAIN -> LineIcons.Train
    ProFeature.FUEL -> LineIcons.Fuel
    ProFeature.FORM -> LineIcons.Mic
    ProFeature.PHYSIQUE -> LineIcons.Person
    ProFeature.ASK -> LineIcons.Bulb
    ProFeature.PROGRESS -> LineIcons.Steps
    ProFeature.MACHINE -> LineIcons.Machine
    ProFeature.MORNING -> LineIcons.Sun
    ProFeature.VIDEO -> LineIcons.Film
}

@Composable
private fun panel(): Modifier {
    val dark = LocalIsDarkTheme.current
    return Modifier.fillMaxWidth().clip(SqueezeShape.Card)
        .background(if (dark) Brand.DarkCard else Brand.Card)
        .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, SqueezeShape.Card)
}

/**
 * Shown in place of a Pro screen for someone without Pro: what it is, and their own plan as far
 * as it is already worked out. Nothing here is a sample; what is not known yet is left out.
 *
 * @param onLog opens the workout log, which is free
 */
@Composable
fun ProLocked(feature: ProFeature, facts: ProFacts, preview: ProPreview?, onUpgrade: () -> Unit, onLog: () -> Unit) {
    val trialDays = rememberOfferTrialDays()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp).padding(bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(260.dp).clip(SqueezeShape.Sheet)) {
            com.squeeze.app.ui.components.CoachClip(
                com.squeeze.app.R.raw.coach_pose_front_flexed,
                Modifier.fillMaxSize(),
                poster = com.squeeze.app.R.drawable.coach2_front,
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color(0xF207101F))))
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PremiumIcon(LineIcons.Crown, size = 28.dp, gold = true)
                    Text("Squeeze Pro", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                }
                Text(feature.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                Text(ProPitch.why(feature, facts), color = Color(0xFFC9D6F0), fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }

        when (feature) {
            ProFeature.TRAIN, ProFeature.PROGRESS -> preview?.sessions?.takeIf { it.isNotEmpty() }?.let {
                Ready("Your week is ready", it, "exercise", "The exercises, loads and reasons open with Pro.", onUpgrade)
            }
            ProFeature.FUEL -> preview?.meals?.takeIf { it.isNotEmpty() }?.let {
                val kcal = preview.calories
                Ready(
                    if (kcal != null) "Your day is worked out: $kcal kcal, ${preview.protein} g protein" else "Your day is worked out",
                    it, "food", "The foods and amounts open with Pro.", onUpgrade,
                )
            }
            else -> Unit
        }

        PrimaryButton(text = trialCta(trialDays), onClick = onUpgrade)
        Text(
            if (trialDays != null && trialDays > 0) "Nothing to pay today. Body scans are always free." else "Body scans are always free.",
            color = Ink.sub, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )

        // Training without a plan is free, so the way to it is right here.
        if (feature == ProFeature.TRAIN || feature == ProFeature.PROGRESS) {
            Row(
                panel().clickable(role = Role.Button, onClick = onLog).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PremiumIcon(LineIcons.Notebook, size = 38.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Log a workout", color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Free, for any sport", color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp)
                }
                com.squeeze.app.ui.components.Chevron()
            }
        }

        // What else comes with it, the parts that fit this user first.
        Text("Also in Pro, picked for you", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        Column(panel().padding(horizontal = 14.dp)) {
            ProPitch.order(facts).filter { it != feature }.take(4).forEachIndexed { i, f ->
                if (i > 0) Hairline()
                Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PremiumIcon(f.icon(), size = 38.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(f.title, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(ProPitch.why(f, facts), color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

/** The user's own plan, row by row, with a lock on what Pro opens. */
@Composable
private fun Ready(title: String, rows: List<ProPreview.Row>, part: String, foot: String, onOpen: () -> Unit) {
    Column(panel().clickable(onClick = onOpen).padding(16.dp)) {
        Text(title, color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp, modifier = Modifier.padding(bottom = 6.dp))
        rows.forEach { r ->
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(r.name, color = Ink.sub, fontSize = 13.sp, maxLines = 1)
                    Text(r.title, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.detail, color = Ink.sub, fontSize = 13.sp, maxLines = 1)
                }
                if (r.parts > 0) {
                    Text("${r.parts} $part" + if (r.parts == 1) "" else "s", color = Ink.sub, fontSize = 13.sp, maxLines = 1)
                    Icon(LineIcons.Lock, contentDescription = null, tint = Ink.gold, modifier = Modifier.padding(start = 8.dp).size(16.dp))
                }
            }
        }
        Hairline()
        Text(foot, color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

/** On the dark Pro page: three reasons in the user's own terms, before the full list. */
@Composable
internal fun ProWhyCard(offer: ProOffer) {
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Brush.linearGradient(listOf(Color(0xFF12306A), Night)))
            .border(1.dp, NightLine, SqueezeShape.Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Why it fits you", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        offer.reasons.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                PremiumIcon(r.feature.icon(), size = 40.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(r.feature.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(r.why, color = NightSoft, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}

/** For a member: what the last 30 days came to, and the way to keep Pro after cancelling it. */
@Composable
internal fun ProValueCard(value: ProValue, renewing: Boolean, onKeep: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Night).border(1.dp, NightLine, SqueezeShape.Card).padding(18.dp),
    ) {
        Text("Your last 30 days", color = NightSoft, fontSize = 14.sp)
        Text(value.line, color = Color.White, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        if (!renewing) {
            Text(
                "You cancelled, so Pro stops at the end of this period. Your log stays on your phone either way.",
                color = NightSoft, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                "Keep Pro", color = Color(0xFF8DB3FF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(role = Role.Button, onClick = onKeep).padding(vertical = 14.dp),
            )
        }
    }
}

/** During a trial: the five parts that matter most to this user, and the next one to try. */
@Composable
fun TrialCard(facts: ProFacts, daysLeft: Int, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val plan = TrialCoach.plan(facts, FeatureStore.used(context), daysLeft)
    Column(
        modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Brush.linearGradient(listOf(Color(0xFF12306A), Color(0xFF081C45))))
            .border(1.dp, Gold.copy(alpha = 0.45f), SqueezeShape.Card).padding(16.dp),
    ) {
        Text("Make the most of your trial", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text("${plan.done} of ${plan.steps.size} tried. ${plan.line}", color = NightSoft, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
        Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(8.dp).clip(SqueezeShape.Pill).background(Color.White.copy(alpha = 0.14f))) {
            Box(Modifier.fillMaxWidth().height(8.dp).animatedBar(plan.done / plan.steps.size.coerceAtLeast(1).toFloat(), Gold))
        }
        plan.steps.forEach { s ->
            val next = s.feature == plan.next
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SqueezeShape.Tile)
                    .background(if (next) Color.White.copy(alpha = 0.1f) else Color.Transparent)
                    .clickable(role = Role.Button) { onOpen(s.feature.route) }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(if (s.done) Brand.Success else Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (s.done) Icons.Rounded.Check else s.feature.icon(), contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.feature.title, color = Color.White.copy(alpha = if (s.done) 0.7f else 1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    if (next) Text(ProPitch.why(s.feature, facts), color = NightSoft, fontSize = 13.sp, lineHeight = 18.sp)
                }
                if (!s.done) com.squeeze.app.ui.components.Chevron(Color.White)
            }
        }
    }
}
