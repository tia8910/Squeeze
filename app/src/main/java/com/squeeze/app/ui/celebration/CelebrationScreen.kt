package com.squeeze.app.ui.celebration

import com.squeeze.app.ui.components.switchRow
import com.squeeze.app.ui.components.SqueezeShape
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.squeeze.app.audio.LocalSoundEngine
import com.squeeze.core.audio.Cue
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.components.Sparkline
import com.squeeze.app.ui.components.StatRow
import com.squeeze.app.ui.components.StatTile
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme

/**
 * Shown once a measurement lands.
 *
 * The thing being celebrated is consistency, not a number going down. That is deliberate:
 * body fat can rise during a deliberate gaining phase, and an app that only cheers when the
 * number falls teaches the user that one direction is failure. What is always worth
 * reinforcing is that they measured at all, because measurement frequency is the input the
 * trend engine actually needs.
 */
@Composable
fun CelebrationScreen(
    bodyFatPercent: Double?,
    entries: Int,
    daysTracked: Long,
    trend: List<Double>,
    onViewProgress: () -> Unit,
    /** The journey's next step; when there is one, it is the main button. */
    nextStep: com.squeeze.core.coach.JourneyStep? = null,
    onNextStep: () -> Unit = {},
    /** Set for free users: Pro becomes the main next step after a saved scan. */
    onOpenPro: (() -> Unit)? = null,
    /** The user's target body fat, for the plan line on the Pro card. */
    targetBodyFat: Double? = null,
) {
    val context = LocalContext.current
    val sound = LocalSoundEngine.current
    val contentAlpha = remember { Animatable(0f) }
    val markScale = remember { Animatable(0.7f) }

    LaunchedEffect(Unit) {
        // Fired alongside the mark's entrance rather than on a delay, so the arpeggio and
        // the squeeze land together and read as one event.
        // Quiet on purpose: the saved screen speaks with its mark, not a chime.
    }

    LaunchedEffect(Unit) {
        // The mark lands first, then the copy arrives behind it — the same order as the
        // landing screen, so the entrance reads as the app's signature rather than as an
        // effect that happens to be on two screens.
        markScale.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        contentAlpha.animateTo(1f, tween(420))
    }

    // Back, the arrow and the close all land on the body screen, where the new scan shows.
    androidx.activity.compose.BackHandler(onBack = onViewProgress)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 22.dp)
            .padding(top = 8.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, "Back", onViewProgress)
            Spacer(Modifier.weight(1f))
            RoundIcon(androidx.compose.material.icons.Icons.Rounded.Close, "Close", onViewProgress)
        }

        SavedRing(progress = contentAlpha.value, modifier = Modifier.scale(markScale.value))

        Column(
            modifier = Modifier.alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Logged",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 10.dp),
            )
            val next = java.time.LocalDate.now().plusDays(7)
            Text(
                text = (if (entries <= 1) "Your starting point is set. " else "Another check in on the record. ") +
                    "Next photo " +
                    next.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", com.squeeze.app.i18n.Translator.formatLocale())) + ".",
                style = MaterialTheme.typography.bodyMedium,
                color = if (LocalIsDarkTheme.current) Brand.DarkSub else Brand.Sub,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(4.dp))

        StatRow(Modifier.alpha(contentAlpha.value)) {
            StatTile(
                value = daysTracked.toString(),
                label = if (daysTracked == 1L) "Day tracked" else "Days tracked",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = entries.toString(),
                label = if (entries == 1) "Entry" else "Entries",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = bodyFatPercent?.let { "%.1f%%".format(it) } ?: "·",
                label = "Body fat",
                modifier = Modifier.weight(1f),
            )
        }

        // The weekly check-in reminder, switched here where it makes the most sense.
        var remind by remember {
            mutableStateOf(
                com.squeeze.app.notify.Reminders.enabled(context) &&
                    com.squeeze.app.notify.Reminders.enabled(context, com.squeeze.app.notify.ReminderKind.SCAN),
            )
        }
        BrandCard(Modifier.fillMaxWidth().alpha(contentAlpha.value)) {
            Row(
                Modifier.fillMaxWidth().switchRow(remind) { on ->
                    remind = on
                    if (on) com.squeeze.app.notify.Reminders.setEnabled(context, true)
                    com.squeeze.app.notify.Reminders.setEnabled(context, com.squeeze.app.notify.ReminderKind.SCAN, on)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Bell, Modifier.padding(end = 12.dp), size = 36.dp)
                Text("Remind me next week", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = remind, onCheckedChange = null)
            }
        }

        if (trend.size >= 2) {
            BrandCard(Modifier.fillMaxWidth().alpha(contentAlpha.value)) {
                Sparkline(values = trend)
            }
        }

        Spacer(Modifier.height(6.dp))

        Column(
            modifier = Modifier.fillMaxWidth().alpha(contentAlpha.value),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (onOpenPro != null) {
                // Free users: the scan is saved, and Pro is what turns it into a plan.
                // The moment of value: their own number, and the plan that moves it.
                ValueOffer(bodyFatPercent, targetBodyFat, onOpenPro)
            } else if (nextStep != null) {
                // The domino: finishing one step hands straight to the next.
                NextStepCard(nextStep.title, onNextStep)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(text = "See progress", onClick = onViewProgress, modifier = Modifier.weight(1f))
                SecondaryButton(
                    text = "Share",
                    onClick = { shareProgress(context, bodyFatPercent, entries, daysTracked) },
                    modifier = Modifier.weight(1f),
                )
            }
            androidx.compose.material3.TextButton(onClick = onViewProgress, modifier = Modifier.fillMaxWidth()) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text("Back home", fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** A round glass button for the top row. */
@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val dark = LocalIsDarkTheme.current
    Box(
        Modifier
            .size(48.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (dark) Color(0xFF101A2C) else Color(0xFFEFF3FA))
            .border(1.dp, if (dark) Color(0xFF22304A) else Color(0xFFD9E1EE), androidx.compose.foundation.shape.CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = com.squeeze.app.i18n.tr(label), tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
    }
}

/** Pro offered with the user's own result on it, right after the analysis saves. */
@Composable
private fun ValueOffer(now: Double?, target: Double?, onOpenPro: () -> Unit) {
    val gold = Color(0xFFF5C55E)
    val shape = com.squeeze.app.ui.components.SqueezeShape.Card
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF1768FF), Color(0xFF0B2A6B), Color(0xFF081C45))))
            .border(1.5.dp, gold.copy(alpha = 0.75f), shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 32.dp, gold = true)
            // A paler gold: the brand gold is under 4:1 on the bright blue corner it sits on.
            Text("SQUEEZE PRO", color = Color(0xFFFFE3A3), style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
        }
        Text(
            if (now != null && target != null && now > target) {
                com.squeeze.app.i18n.tr("Your plan from {0}% to {1}%").replace("{0}", "⁦%.1f⁩".format(now)).replace("{1}", "⁦%.0f⁩".format(target))
            } else {
                com.squeeze.app.i18n.tr("Turn this result into your plan")
            },
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
        )
        Text("Your training week and meals, built on this result, with your coach every rep.", color = Color(0xFFC9D6F0), style = MaterialTheme.typography.bodyMedium)
        // The trial Play really offers this user; none for someone who has had one.
        val trialDays = com.squeeze.app.ui.pro.rememberOfferTrialDays()
        com.squeeze.app.ui.components.PrimaryButton(text = com.squeeze.app.ui.pro.trialCta(trialDays), onClick = onOpenPro, modifier = Modifier.padding(top = 4.dp))
        if (trialDays != null && trialDays > 0) {
            Text("Nothing to pay today.", color = Color(0xFFC9D6F0), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** The journey's next step as a card, so the main buttons stay progress and share. */
@Composable
private fun NextStepCard(title: String, onClick: () -> Unit) {
    val shape = com.squeeze.app.ui.components.SqueezeShape.Card
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x401F5BFF), Color(0x0D1F5BFF))))
            .border(1.dp, Color(0x408DB3FF), shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("NEXT STEP", style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
        }
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(22.dp))
    }
}

/** A filled blue circle with a soft glow and a check, landing as the screen arrives. */
@Composable
private fun SavedRing(progress: Float, modifier: Modifier = Modifier) {
    val blue = Color(0xFF1768FF)
    Box(modifier.size(170.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(170.dp)) {
            drawCircle(
                androidx.compose.ui.graphics.Brush.radialGradient(listOf(blue.copy(alpha = 0.35f * progress), Color.Transparent)),
            )
            drawCircle(
                androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF0757EA))),
                radius = 54.dp.toPx(),
            )
        }
        Text("✓", color = Color.White, fontSize = 52.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
    }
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
