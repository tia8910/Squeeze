package com.squeeze.app.ui.celebration

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.data.ProPreview
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.BackArrow
import com.squeeze.app.ui.components.Chevron
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.Mark
import com.squeeze.app.ui.components.Marks
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.rememberHaptics
import com.squeeze.app.ui.components.rememberReduceMotion
import com.squeeze.app.ui.components.switchRow
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.brain.SavedFacts
import com.squeeze.core.brain.SavedMoment
import kotlinx.coroutines.launch

/**
 * Shown once a measurement lands: the number, the road it is on, and the week it has built, behind
 * steel doors that a plate slides open.
 *
 * What is cheered is movement towards the user's own goal, or having measured at all (see
 * [SavedMoment]). The offer comes after something real: the nearest training day is shown whole
 * before Pro is named, and the price is only ever Google Play's. A Pro member finds the doors open
 * and is sold nothing.
 *
 * It follows the light or dark look the user chose. The photo at the top stays film, dark in both.
 */
@Composable
fun CelebrationScreen(
    words: SavedFacts,
    /** The user's own week and food; null while it is being worked out. */
    preview: ProPreview?,
    bodyFatPercent: Double?,
    entries: Int,
    daysTracked: Long,
    onViewProgress: () -> Unit,
    onTrain: () -> Unit,
    /** The journey's next step. */
    nextStep: com.squeeze.core.coach.JourneyStep? = null,
    onNextStep: () -> Unit = {},
    /** Set for free users. */
    onOpenPro: (() -> Unit)? = null,
) {
    // Back, the arrow and the close all land on the body screen, where the new entry shows.
    androidx.activity.compose.BackHandler(onBack = onViewProgress)
    Saved(words, preview, bodyFatPercent, entries, daysTracked, onViewProgress, onTrain, nextStep, onNextStep, onOpenPro)
}

@Composable
private fun Saved(
    facts: SavedFacts,
    preview: ProPreview?,
    bodyFat: Double?,
    entries: Int,
    daysTracked: Long,
    onHome: () -> Unit,
    onTrain: () -> Unit,
    nextStep: com.squeeze.core.coach.JourneyStep?,
    onNextStep: () -> Unit,
    onOpenPro: (() -> Unit)?,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val still = rememberReduceMotion()
    val pro = onOpenPro == null
    val words = remember(facts) { SavedMoment.words(facts) }
    val road = remember(facts) { SavedMoment.road(facts) }
    val dates = java.time.format.DateTimeFormatter.ofPattern("d MMMM", com.squeeze.app.i18n.Translator.formatLocale())
    val goalDay = facts.deadline?.let { java.time.LocalDate.ofEpochDay(it).format(dates) }

    val scroll = rememberScrollState()
    var opened by rememberSaveable { mutableStateOf(false) }
    val open = pro || opened
    val doors = remember { Doors(open) }
    var opening by remember { mutableStateOf(false) }
    var vaultAt by remember { mutableIntStateOf(0) }
    var barHeight by remember { mutableStateOf(140.dp) }
    val day = preview?.dayOne

    fun openDoors(fromButton: Boolean) {
        if (open || opening) return
        opening = true
        scope.launch {
            // From the button the doors may be off screen: bring them into view first.
            if (fromButton) scroll.animateScrollTo((vaultAt - with(density) { 70.dp.toPx() }).toInt().coerceAtLeast(0), tween(if (still) 0 else 420))
            GymSounds.play(context, GymSound.PLATE_ON)
            haptics.confirm()
            if (still) doors.part.snapTo(1f) else doors.part.animateTo(1f, tween(if (fromButton) 1_300 else 650, easing = FastOutSlowInEasing))
            GymSounds.play(context, GymSound.SCAN_REVEAL)
            opened = true
            opening = false
        }
    }

    Box(Modifier.fillMaxSize().background(SavedGround)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = barHeight + 8.dp)) {
            Hero(facts, words, bodyFat, goalDay, onHome)
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (road != null && goalDay != null) SavedRoadCard(road, goalDay)
                if (day != null) {
                    Box(Modifier.onGloballyPositioned { vaultAt = (it.positionInParent().y + (it.parentLayoutCoordinates?.positionInParent()?.y ?: 0f)).toInt() }) {
                        WeekVault(words, preview, day, facts.teen, pro, open, doors) { openDoors(fromButton = false) }
                    }
                }
                Column {
                    Hairline()
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Fact(daysTracked.toString(), if (daysTracked == 1L) "Day tracked" else "Days tracked", Modifier.weight(1f))
                        Fact(entries.toString(), if (entries == 1) "Entry" else "Entries", Modifier.weight(1f), line = true)
                        Fact(
                            java.time.LocalDate.now().plusDays(7).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale())),
                            if (facts.teen) "Next check in" else "Next photo", Modifier.weight(1f), line = true,
                        )
                    }
                    Hairline()
                }
                Remind()
                nextStep?.let { step ->
                    Row(
                        Modifier.fillMaxWidth().clip(SqueezeShape.Tile).clickable(role = Role.Button, onClick = onNextStep).heightIn(min = 60.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PremiumIcon(if (step.id == com.squeeze.core.coach.StepId.AI_SCAN || step.id == com.squeeze.core.coach.StepId.WEEKLY_CHECK_IN) LineIcons.Scan else if (step.id == com.squeeze.core.coach.StepId.PICK_FOODS) LineIcons.Fuel else LineIcons.Train, size = 44.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text("Next step", color = SavedSoft, fontSize = 13.sp)
                            Text(step.title, color = SavedInk, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Chevron(SavedSoft)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(text = "See progress", onClick = onHome, modifier = Modifier.weight(1f))
                    SecondaryButton(text = "Share", onClick = { shareProgress(context, bodyFat, entries, daysTracked) }, modifier = Modifier.weight(1f))
                }
                TextButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text("Back home", fontWeight = FontWeight.Bold) }
            }
        }

        // The one thing to do, always in reach.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { barHeight = with(density) { it.height.toDp() } }
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.24f to SavedGround, 1f to SavedGround))
                .padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val trialDays = if (pro) null else com.squeeze.app.ui.pro.rememberOfferTrialDays()?.takeIf { it > 0 }
            when {
                pro -> {
                    PrimaryButton(text = if (day?.today == true) tr("Start {0}").replace("{0}", tr(day.title.substringAfter(", "))) else tr("See my week"), onClick = onTrain)
                    if (day?.today == true) Under("Today, ${day.minutes} minutes")
                }
                day != null && !open -> {
                    PrimaryButton(text = "Open my week", onClick = { openDoors(fromButton = true) })
                    Under("Free to look")
                }
                else -> {
                    GoldButton(if (trialDays != null) com.squeeze.app.ui.pro.trialCta(trialDays) else if (day != null) tr("Unlock my full week") else tr("See Squeeze Pro")) { onOpenPro?.invoke() }
                    Under(if (facts.teen) "Ask a parent before you subscribe" else if (trialDays != null) "Nothing to pay today" else "The price is shown by Google Play")
                }
            }
        }
    }
}

// The photo keeps its own colours in both looks.
private val HeroNight = Color(0xFF07101F)
private val HeroSoft = Color(0xFFC9D6F0)

/** The coach, the light that reads the body, and the number. */
@Composable
private fun Hero(facts: SavedFacts, words: com.squeeze.core.brain.SavedWords, bodyFat: Double?, goalDay: String?, onClose: () -> Unit) {
    // Shorter on a small phone, so what comes next is seen to be there.
    val tall = (LocalConfiguration.current.screenHeightDp * 0.47f).dp.coerceIn(300.dp, 420.dp)
    // On a light page the photo ends in a rounded edge; on a dark one it melts into the page.
    val edge = if (com.squeeze.app.ui.theme.LocalIsDarkTheme.current) androidx.compose.ui.graphics.RectangleShape
    else androidx.compose.foundation.shape.RoundedCornerShape(bottomStart = SqueezeShape.SheetRadius, bottomEnd = SqueezeShape.SheetRadius)
    Box(Modifier.fillMaxWidth().heightIn(min = tall).clip(edge)) {
        Image(
            painterResource(R.drawable.pro_hero), contentDescription = null, contentScale = ContentScale.Crop,
            alignment = androidx.compose.ui.BiasAlignment(0f, -0.76f), modifier = Modifier.matchParentSize(),
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color(0x8C050B18), 0.26f to Color.Transparent, 0.48f to Color(0x59081C45), 0.82f to Color(0xF0050B18), 1f to HeroNight,
                ),
            ),
        )
        ScanLight()
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            Glass("Go back", onClose) { BackArrow(Color.White) }
            Spacer(Modifier.weight(1f))
            Glass("Close", onClose) { Mark(Marks.Close, Color.White, 22.dp) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, top = 76.dp, bottom = 16.dp)) {
            // On its own dark ground: on a small phone it lands on the bright part of the photo.
            Row(
                Modifier.clip(CircleShape).background(Color(0xB3050B18)).padding(start = 5.dp, top = 5.dp, end = 12.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Brand.Blue), contentAlignment = Alignment.Center) { Mark(Marks.Tick, Color.White, 15.dp) }
                Text(words.saved, color = Color(0xFFD9ECFF), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
            if (bodyFat != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    CountedNumber(bodyFat)
                    Text("% body fat", color = Color(0xFF8DC6FF), fontSize = 25.sp, fontFamily = Outfit, modifier = Modifier.padding(start = 8.dp, bottom = 13.dp))
                }
            } else {
                Text("Logged", color = Color.White, fontSize = 44.sp, lineHeight = 50.sp, fontFamily = Outfit, fontWeight = FontWeight.Medium, modifier = Modifier.padding(vertical = 6.dp))
            }
            val target = facts.target
            val goal = if (target != null && goalDay != null) "Goal ${if (target % 1.0 == 0.0) "${target.toInt()}" else "%.1f".format(java.util.Locale.ENGLISH, target)}% by $goalDay" else null
            Text(
                words.change ?: goal ?: if (facts.teen) "Skill, strength and enough food to grow." else "Measured, not guessed. That is what works.",
                color = HeroSoft, fontSize = 15.sp, lineHeight = 21.sp,
            )
            words.average?.let { Text(it, color = HeroSoft, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp)) }
        }
    }
}

@Composable
private fun Glass(label: String, onClick: () -> Unit, mark: @Composable () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color(0x99050B18)).clickable(role = Role.Button, onClickLabel = tr(label), onClick = onClick)
            .semantics { contentDescription = tr(label) },
        contentAlignment = Alignment.Center,
    ) { mark() }
}

@Composable
private fun Fact(value: String, label: String, modifier: Modifier, line: Boolean = false) {
    Row(modifier) {
        if (line) Box(Modifier.width(1.dp).fillMaxHeight().background(com.squeeze.app.ui.components.Ink.line))
        Column(Modifier.padding(start = if (line) 12.dp else 2.dp, top = 12.dp, bottom = 12.dp)) {
            Text(value, color = SavedInk, fontSize = 21.sp, fontFamily = Outfit, fontWeight = FontWeight.Medium)
            Text(label, color = SavedSoft, fontSize = 13.sp)
        }
    }
}

/** The weekly check-in reminder, switched here where it makes the most sense. */
@Composable
private fun Remind() {
    val context = LocalContext.current
    var remind by remember {
        mutableStateOf(
            com.squeeze.app.notify.Reminders.enabled(context) &&
                com.squeeze.app.notify.Reminders.enabled(context, com.squeeze.app.notify.ReminderKind.SCAN),
        )
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).switchRow(remind) { on ->
            remind = on
            if (on) com.squeeze.app.notify.Reminders.setEnabled(context, true)
            com.squeeze.app.notify.Reminders.setEnabled(context, com.squeeze.app.notify.ReminderKind.SCAN, on)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(LineIcons.Bell, size = 44.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Remind me next week", color = SavedInk, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            Text(
                java.time.LocalDate.now().plusDays(7).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", com.squeeze.app.i18n.Translator.formatLocale())),
                color = SavedSoft, fontSize = 13.sp,
            )
        }
        Switch(checked = remind, onCheckedChange = null)
    }
}

@Composable
private fun Under(text: String) {
    Text(text, color = SavedSoft, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
}

/** Gold is Pro's own colour, so the button that opens Pro wears it. */
@Composable
private fun GoldButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(SqueezeShape.Tile)
            .background(Brush.linearGradient(listOf(Color(0xFFFFF0B8), Brand.Gold, Color(0xFFD99A2C))))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color(0xFF241803), fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center) }
}

/**
 * Hands a plain-text summary to the system share sheet.
 *
 * This is the only way anything leaves the app, and it stays consistent with the app holding
 * no INTERNET permission: the text is passed to whichever app the user picks, by the user, in
 * an explicit gesture. Nothing is transmitted by Squeeze itself, and nothing is attached
 * beyond the three figures shown on this screen — no photographs, no measurement history.
 */
private fun shareProgress(
    context: Context,
    bodyFatPercent: Double?,
    entries: Int,
    daysTracked: Long,
) {
    val summary = buildString {
        append("My Squeeze.fit progress\n\n")
        bodyFatPercent?.let { append("Body fat: %.1f%%\n".format(it)) }
        append("Entries: $entries\n")
        append("Days tracked: $daysTracked\n\nhttps://squeeze.fit")
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, summary)
    }

    context.startActivity(Intent.createChooser(intent, "Share progress"))
}
