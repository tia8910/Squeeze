package com.squeeze.app.ui.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.billing.BillingManager
import com.squeeze.app.billing.EntitlementState
import com.squeeze.app.billing.Entitlements
import com.squeeze.app.billing.PlanOption
import com.squeeze.app.billing.Products
import com.squeeze.app.ui.components.AuroraBackground
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class ProViewModel @Inject constructor(
    private val billing: BillingManager,
    private val entitlements: Entitlements,
) : ViewModel() {
    val state: StateFlow<EntitlementState> = entitlements.state
    val plans: StateFlow<List<PlanOption>> = billing.plans

    /** Reconnects to Play: refreshes prices and restores any subscription on this account. */
    fun refresh() = billing.start()

    fun subscribe(activity: Activity, plan: PlanOption) = billing.subscribe(activity, plan)

    fun redeem(code: String): Boolean = entitlements.redeem(code)
}

/** The rest of Pro, after the things only Squeeze does. */
private val FEATURES = listOf(
    Triple(Icons.Rounded.Workspaces, "Machine scan", "Photograph any machine. Master it."),
    Triple(Icons.Rounded.WbSunny, "Morning activation", "Five minutes, fully coached"),
    Triple(Icons.Rounded.FitnessCenter, "Your training week", "Built for your sport, goal and priorities"),
    Triple(Icons.Rounded.TrendingUp, "Set by set coaching", "Every session logged, every next weight set"),
    Triple(Icons.Rounded.Restaurant, "Nutrition and meals", "Precise macros and meals from foods you love"),
    Triple(Icons.Rounded.Lightbulb, "Daily coaching", "Matched to your goal and schedule"),
    Triple(Icons.Rounded.CloudDone, "Google Drive backup", "Automatic, to your own Drive"),
)

/**
 * The Pro screen: what it adds, the two plans with the trial, and the terms in plain words.
 * Prices always come from Google Play, in the user's currency; the fallbacks only show while
 * Play is answering.
 */
@Composable
fun PaywallScreen(onClose: () -> Unit, goalLine: String? = null, viewModel: ProViewModel = hiltViewModel()) {
    // Always the dark premium look, whatever the app theme: the one screen that is a showcase.
    com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
        PaywallContent(onClose, goalLine, viewModel)
    }
}

@Composable
private fun PaywallContent(onClose: () -> Unit, goalLine: String?, viewModel: ProViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findActivity()
    var chosen by rememberSaveable { mutableStateOf(Products.YEARLY) }
    var askCode by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refresh() }

    val yearly = plans.firstOrNull { it.periodMonths == 12 }
    val monthly = plans.firstOrNull { it.periodMonths == 1 }
    val saving = if (yearly != null && monthly != null && monthly.priceMicros > 0) {
        (100 - yearly.priceMicros * 100 / (monthly.priceMicros * 12)).toInt().takeIf { it > 0 }
    } else {
        17
    }
    val selected = if (chosen == Products.YEARLY) yearly else monthly
    val trialDays = selected?.trialDays ?: 7
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted

    // The buy button stays on screen while the reasons scroll past, for anyone not yet Pro.
    val showBar = state.plan != Products.REVIEW_ACCESS && !(state.pro && !state.debugUnlocked)
    AuroraBackground(Modifier.fillMaxSize(), intense = true) {
      Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = if (showBar) 190.dp else 0.dp)) {
        ProHero(
            goalLine = goalLine,
            status = when {
                state.pro && !state.debugUnlocked && state.trialDaysLeft != null ->
                    com.squeeze.app.ui.settings.trialLine(state.trialDaysLeft!!)
                state.pro && !state.debugUnlocked -> "You're Pro"
                else -> null
            },
            onClose = onClose,
        )
        CoachReel()
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "A coach that plans your week, watches your form and talks you through every rep, privately on your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )

            PRO_SECTIONS.forEachIndexed { section, (header, items) ->
                Text(header, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF8DB3FF))
                BrandCard(Modifier.fillMaxWidth().entrance(2 + section)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        items.forEach { (icon, title, detail) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                com.squeeze.app.ui.components.PremiumIcon(icon, size = 42.dp)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    Text(detail, style = MaterialTheme.typography.bodySmall, color = muted)
                                }
                            }
                        }
                    }
                }
            }
            Text("Body scans are always free. Everything stays on your phone.", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = Color(0xFF8DB3FF))

            if (state.plan == Products.REVIEW_ACCESS) {
                Text("Unlocked with an access code.", style = MaterialTheme.typography.bodyMedium, color = muted)
                PrimaryButton(text = "Done", onClick = onClose)
                return@Column
            }

            if (state.pro && !state.debugUnlocked) {
                if (state.trialDaysLeft != null) {
                    Text(
                        "Full Pro access during your trial. Your plan begins when it ends.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PrimaryButton(text = "Manage subscription", onClick = { openSubscriptions(context) })
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                return@Column
            }

            if (trialDays > 0) TrialTimeline(trialDays, Modifier.entrance(2))

            val yearIntro = yearly?.introPrice
            PlanCard(
                title = "Yearly",
                price = yearIntro ?: yearly?.price ?: "$49.99",
                was = yearIntro?.let { yearly?.price },
                per = "a year",
                note = when {
                    yearIntro != null && yearly != null -> introNote(yearly)
                    yearly != null -> "about ${perMonth(yearly)} a month"
                    else -> "about $4.17 a month"
                },
                badge = if (yearIntro != null && yearly != null) {
                    com.squeeze.app.i18n.tr("Intro offer") + " · " + com.squeeze.app.i18n.tr("Save {0}%").replace("{0}", "⁦${introSaving(yearly)}⁩")
                } else {
                    saving?.let { com.squeeze.app.i18n.tr("Best value") + " · " + com.squeeze.app.i18n.tr("Save {0}%").replace("{0}", "⁦$it⁩") } ?: com.squeeze.app.i18n.tr("Best value")
                },
                selected = chosen == Products.YEARLY,
                onClick = { chosen = Products.YEARLY },
                modifier = Modifier.entrance(2),
            )
            val monthIntro = monthly?.introPrice
            PlanCard(
                title = "Monthly",
                price = monthIntro ?: monthly?.price ?: "$4.99",
                was = monthIntro?.let { monthly?.price },
                per = "a month",
                note = if (monthIntro != null && monthly != null) introNote(monthly) else "cancel anytime",
                badge = monthIntro?.let { com.squeeze.app.i18n.tr("Intro offer") },
                selected = chosen == Products.MONTHLY,
                onClick = { chosen = Products.MONTHLY },
                modifier = Modifier.entrance(3),
            )

            if (state.debugUnlocked) {
                Text(
                    "Test build: every Pro feature is unlocked.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = viewModel::refresh) { Text("Restore purchase") }
                TextButton(onClick = onClose) { Text("Not now") }
            }
            TextButton(onClick = { askCode = true }, modifier = Modifier.fillMaxWidth()) { Text("Have an access code?") }
            Spacer(Modifier.height(8.dp))
        }
        }
        if (showBar) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF207101F), Color(0xFF07101F))))
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            PrimaryButton(
                text = when {
                    selected == null -> "Connecting to Google Play…"
                    trialDays > 0 -> "Start $trialDays-day free trial"
                    else -> "Subscribe"
                },
                enabled = selected != null && activity != null,
                onClick = { if (selected != null && activity != null) viewModel.subscribe(activity, selected) },
            )
            Text(
                termsLine(selected, trialDays, chosen == Products.YEARLY),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            }
        }
      }
    }

    if (askCode) AccessCodeDialog(onRedeem = viewModel::redeem, onDismiss = { askCode = false })
}

/** Where Google Play's reviewers enter the access code from the App access declaration. */
@Composable
private fun AccessCodeDialog(onRedeem: (String) -> Boolean, onDismiss: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Access code") },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it; wrong = false },
                singleLine = true,
                isError = wrong,
                supportingText = { if (wrong) Text("That code isn't valid") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (onRedeem(code)) onDismiss() else wrong = true }) { Text("Unlock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlanCard(
    title: String,
    price: String,
    was: String? = null,
    per: String,
    note: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val dark = LocalIsDarkTheme.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (dark) Brand.DarkCard else Brand.Card)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                badge?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.linearGradient(listOf(Brand.IconBlueLight, Brand.BlueDeep)))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            was?.let {
                androidx.compose.material3.Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                )
            }
            Text(price, style = MaterialTheme.typography.titleMedium, color = if (was != null) Color(0xFFF5C55E) else Color.Unspecified)
            Text(per, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Shown in place of a Pro screen for someone without Pro: what is behind it and the way in.
 */
@Composable
fun ProLocked(title: String, detail: String, onUpgrade: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // The coach on video, the feature's name over it.
        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(26.dp))) {
            com.squeeze.app.ui.components.CoachClip(
                com.squeeze.app.R.raw.coach_pose_front_flexed,
                Modifier.fillMaxSize(),
                poster = com.squeeze.app.R.drawable.coach2_front,
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xF207101F))))
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 28.dp, gold = true)
                    Text("SQUEEZE PRO", color = Color(0xFFF5C55E), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
                }
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                Text(detail, color = Color(0xFFC9D6F0), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
        // What the unlock actually buys, so the button is a choice rather than a guess.
        BrandCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PRO_FEATURES.take(4).forEach { (icon, name, line) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.squeeze.app.ui.components.PremiumIcon(icon, size = 38.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        PrimaryButton(text = "Start 7 days free", onClick = onUpgrade)
        Text(
            "Nothing to pay today. Body scans are always free.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The one Pro prompt on the free screens: shown where Pro would act on something the user just
 * did, never as a banner on every screen. Free users only.
 */
@Composable
fun ProTeaserCard(headline: String, detail: String, onOpenPro: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF101A2C))
            .border(1.dp, Color(0x73F5C55E), RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenPro),
    ) {
        Row(
            Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Brand.IconBlueDeep, Brand.Navy))).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 40.dp, gold = true)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("SQUEEZE PRO", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF5C55E))
                Text(headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))) {
                com.squeeze.app.ui.components.CoachClip(com.squeeze.app.R.raw.coach_pose_front_flexed, Modifier.fillMaxSize(), poster = com.squeeze.app.R.drawable.coach2_front)
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D6F0), modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .padding(start = 10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.linearGradient(listOf(Brand.IconBlueLight, Brand.IconBlueDeep)))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text("Try 7 days free", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
    }
}

/** "First year, then $49.99 a year" for a plan with an intro price. */
private fun introNote(plan: PlanOption): String {
    val first = when (plan.introMonths) {
        12 -> com.squeeze.app.i18n.tr("First year")
        1 -> com.squeeze.app.i18n.tr("First month")
        else -> com.squeeze.app.i18n.tr("First {0} months").replace("{0}", "⁦${plan.introMonths}⁩")
    }
    val per = if (plan.periodMonths >= 12) com.squeeze.app.i18n.tr("a year") else com.squeeze.app.i18n.tr("a month")
    return first + ", " + com.squeeze.app.i18n.tr("then {0}").replace("{0}", "⁦${plan.price}⁩ $per")
}

private fun introSaving(plan: PlanOption): Int =
    if (plan.priceMicros > 0) (100 - plan.introMicros * 100 / plan.priceMicros).toInt().coerceAtLeast(1) else 0

/** The plain terms under the button: trial, intro price, then the full price, and how to cancel. */
private fun termsLine(plan: PlanOption?, trialDays: Int, yearly: Boolean): String {
    val tr = com.squeeze.app.i18n.Translator::tr
    val full = plan?.price ?: if (yearly) "$49.99" else "$4.99"
    val per = if (yearly) tr("a year") else tr("a month")
    val parts = mutableListOf<String>()
    if (trialDays > 0) parts += tr("Free for {0} days").replace("{0}", "⁦$trialDays⁩")
    plan?.introPrice?.let { intro ->
        val span = when (plan.introMonths) {
            12 -> tr("for the first year")
            1 -> tr("for the first month")
            else -> tr("for the first {0} months").replace("{0}", "⁦${plan.introMonths}⁩")
        }
        parts += "⁦$intro⁩ $span"
    }
    parts += "⁦$full⁩ $per"
    val cancel = if (trialDays > 0) {
        tr("Cancel anytime in Google Play before the trial ends and you won't be charged.")
    } else {
        tr("Renews automatically. Cancel anytime.")
    }
    return parts.joinToString(", " + tr("then") + " ") + ". " + cancel
}

private fun perMonth(plan: PlanOption): String {
    val monthly = plan.priceMicros / 12 / 10_000 / 100.0
    val symbol = plan.price.takeWhile { !it.isDigit() }.ifBlank { "" }
    return if (symbol.isNotBlank()) "$symbol${"%.2f".format(monthly)}" else "%.2f".format(monthly)
}

private fun openSubscriptions(context: Context) {
    val uri = Uri.parse("https://play.google.com/store/account/subscriptions?sku=${Products.PRO_SUBSCRIPTION}&package=${context.packageName}")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The last step of first launch: the plan built from the user's answers, and the free week.
 *
 * Shown once, instead of the general Pro screen, to anyone who is not Pro yet. It sells with
 * their own goal rather than a feature list, marks plainly which parts are free, and keeps the
 * free path one tap away so nobody is cornered into a trial.
 */
@Composable
fun PlanOfferScreen(
    goal: com.squeeze.core.model.Goal,
    targetBodyFatPercent: Double?,
    targetEpochDay: Long?,
    onClose: () -> Unit,
    viewModel: ProViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(Unit) { viewModel.refresh() }
    // A purchase made here lands back on the dashboard, already unlocked.
    LaunchedEffect(state.pro) { if (state.pro && !state.debugUnlocked) onClose() }

    val yearly = plans.firstOrNull { it.periodMonths == 12 }
    val trialDays = yearly?.trialDays ?: 7
    val goalName = when (goal) {
        com.squeeze.core.model.Goal.CUT -> "Lose fat"
        com.squeeze.core.model.Goal.HYPERTROPHY -> "Build muscle"
        com.squeeze.core.model.Goal.RECOMP -> "Recomposition"
        com.squeeze.core.model.Goal.STRENGTH -> "Get stronger"
        com.squeeze.core.model.Goal.MAKE_WEIGHT -> "Make weight"
    }
    val weeks = targetEpochDay?.let { ((it - java.time.LocalDate.now().toEpochDay()) / 7).toInt() }?.takeIf { it > 0 }
    val headline = when {
        targetBodyFatPercent != null && weeks != null -> "$goalName to ${"%.0f".format(targetBodyFatPercent)}% in $weeks weeks"
        else -> "Your $goalName plan"
    }
    val soft = Color(0xFFC9D6F0)
    val gold = Color(0xFFF5C55E)

    Box(Modifier.fillMaxSize().background(Color(0xFF07101F))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 190.dp)) {
            // The coach on video, the plan's name over him.
            Box(Modifier.fillMaxWidth().height(400.dp)) {
                com.squeeze.app.ui.components.CoachClip(com.squeeze.app.R.raw.coach_welcome, Modifier.fillMaxSize(), poster = com.squeeze.app.R.drawable.coach2_front)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x8C07101F), 0.25f to Color.Transparent, 0.62f to Color(0x99081C45), 1f to Color(0xFF07101F))))
                Row(
                    Modifier.padding(top = 44.dp, start = 18.dp).clip(RoundedCornerShape(99.dp)).background(Color(0x8C07101F)).padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF34D399)))
                    Text("Your plan is ready", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp))
                }
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("BUILT ON YOUR BODY", color = gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                    Text(headline, color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
                    Text("Your coach at every step. Your first scan sets the start line.", color = soft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                }
            }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("INSIDE YOUR PLAN", color = Color(0xFF8DB3FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp, start = 4.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF101A2C))
                        .border(1.dp, Color(0xFF22304A), RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    listOf(
                        Triple(com.squeeze.app.ui.components.LineIcons.Scan, "Body scan and trend" to "A weekly check-in from one photo", true),
                        Triple(com.squeeze.app.ui.components.LineIcons.Train, "A training week built on your body" to "Your weak points first, the next weight ready", false),
                        Triple(com.squeeze.app.ui.components.LineIcons.Fuel, "Meals from foods you love" to "Calories, macros and 11 micronutrients", false),
                        Triple(com.squeeze.app.ui.components.LineIcons.Mic, "Live form coach" to "Counts your reps, fixes your form", false),
                        Triple(com.squeeze.app.ui.components.LineIcons.Person, "Physique check" to "Every muscle read live, with symmetry", false),
                        Triple(com.squeeze.app.ui.components.LineIcons.Film, "Video check" to "Six coached poses, one report", false),
                        Triple(com.squeeze.app.ui.components.LineIcons.Camera, "Machine scan" to "Any gym machine, explained", false),
                        Triple(com.squeeze.app.ui.components.LineIcons.Sun, "Morning activation" to "Five coached minutes, by voice", false),
                    ).forEachIndexed { i, (icon, text, free) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1C2840)))
                        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            com.squeeze.app.ui.components.PremiumIcon(icon, size = 40.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(text.first, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                Text(text.second, color = Color(0xFF93A0BA), style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                if (free) "Free" else "Pro",
                                color = if (free) Color(0xFF34D399) else gold,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background((if (free) Color(0xFF34D399) else gold).copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                TrialTimeline(trialDays)
            }
        }

        // The free week and the free path, always in reach at the bottom.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.16f to Color(0xFF07101F), 1f to Color(0xFF07101F)))
                .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp),
        ) {
            Text(
                if (yearly == null) "Connecting to Google Play…" else "Start $trialDays days free",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Brand.IconBlueLight, Brand.Blue, Brand.IconBlueDeep)))
                    .border(1.5.dp, gold.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                    .clickable(enabled = yearly != null && activity != null) { if (yearly != null && activity != null) viewModel.subscribe(activity, yearly) }
                    .padding(vertical = 16.dp),
            )
            Text(
                "Then ${yearly?.price ?: "$49.99"} a year. Nothing to pay today.",
                color = Color(0xFF93A0BA),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Text(
                "Continue with the free scan",
                color = soft,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onClose).padding(vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun PlanLine(icon: ImageVector, title: String, detail: String, free: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Brand.OutlineBlue.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Brand.OutlineBlue, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
        }
        Text(
            if (free) "Free" else "Pro",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (free) Color(0xFF4ADE80) else Brand.OutlineBlue,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background((if (free) Color(0xFF4ADE80) else Brand.OutlineBlue).copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}


/** One story: a thing only Squeeze does, told over the coach figure. */
private class Story(
    val tag: String,
    val title: String,
    val detail: String,
    val coach: com.squeeze.app.ui.form.CoachView? = null,
    val mirrored: Boolean = false,
    @androidx.annotation.DrawableRes val photo: Int? = null,
)

private val STORIES = listOf(
    Story(
        "Squeeze Pro", "Your real coach in your pocket",
        "Coaching no other app offers, running privately on your phone.",
        photo = com.squeeze.app.R.drawable.pro_hero,
    ),
    Story(
        "Live form coach", "A coach on every rep",
        "Set your phone down. Your coach counts every rep and corrects your form in real time.",
        com.squeeze.app.ui.form.CoachView.QUARTER,
    ),
    Story(
        "Physique check", "Your physique, read live",
        "Every muscle scored as you pose, with symmetry and posture. Same poses every week, real change.",
        com.squeeze.app.ui.form.CoachView.FRONT,
    ),
    Story(
        "Scan to plan", "Your priorities, trained first",
        "One photo reads every muscle group. Your week trains your priorities first.",
        com.squeeze.app.ui.form.CoachView.BACK,
    ),
    Story(
        "Voice coaching", "In English or Egyptian Arabic",
        "A real coach's voice, in English or Egyptian Arabic, over your music.",
        com.squeeze.app.ui.form.CoachView.QUARTER,
        mirrored = true,
    ),
    Story(
        "Private by design", "Nothing leaves your phone",
        "Analysed on your phone. Photos are encrypted and stay on it.",
        com.squeeze.app.ui.form.CoachView.FRONT,
    ),
)

private const val STORY_MS = 5000

/**
 * What only Squeeze does, told as stories over the coach figure: each one fills the panel for a
 * few seconds with a slow push in, the bars at the top fill as it plays, and a tap moves on. It
 * is the reason to pay, so it comes before the price.
 *
 * @param status shown under the Pro label for someone who already has Pro or a trial
 * @param onClose when set, a Not now in the corner
 */
@Composable
private fun ProStories(modifier: Modifier = Modifier, status: String? = null, onClose: (() -> Unit)? = null) {
    var index by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val progress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val zoom = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1.08f) }
    LaunchedEffect(index) {
        progress.snapTo(0f)
        zoom.snapTo(1.08f)
        kotlinx.coroutines.coroutineScope {
            launch { zoom.animateTo(1f, androidx.compose.animation.core.tween(STORY_MS)) }
            progress.animateTo(
                1f,
                androidx.compose.animation.core.tween(STORY_MS, easing = androidx.compose.animation.core.LinearEasing),
            )
        }
        index = (index + 1) % STORIES.size
    }

    Box(
        modifier
            .background(Color(0xFF050B18))
            .clickable { index = (index + 1) % STORIES.size },
    ) {
        androidx.compose.animation.Crossfade(
            targetState = index,
            animationSpec = androidx.compose.animation.core.tween(500),
            label = "story",
        ) { i ->
            val story = STORIES[i]
            Box(Modifier.fillMaxSize()) {
                val push = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom.value
                        scaleY = zoom.value
                    }
                if (story.photo != null) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(story.photo),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = push,
                    )
                } else if (story.coach != null) {
                    com.squeeze.app.ui.form.CoachPhoto(story.coach, push, mirrored = story.mirrored)
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0x8C050B18),
                                0.3f to Color.Transparent,
                                0.5f to Color.Transparent,
                                1f to Color(0xFF050B18),
                            ),
                        ),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        story.tag.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF1768FF))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                    Text(story.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text(story.detail, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                }
            }
        }

        // Progress bars and the top line stay put while the stories change under them.
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                STORIES.indices.forEach { n ->
                    val fill = when {
                        n < index -> 1f
                        n == index -> progress.value
                        else -> 0f
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(Modifier.fillMaxWidth(fill).height(4.dp).background(Color.White))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SQUEEZE PRO", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Brand.OutlineBlue)
                    status?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White) }
                }
                if (onClose != null) {
                    TextButton(onClick = onClose) { Text("Not now", color = Color.White) }
                }
            }
        }
    }
}


/** What Pro opens, in two groups, each with its premium icon. Only what Pro truly unlocks. */
private val PRO_SECTIONS = listOf(
    "YOUR LIVE COACH" to listOf(
        Triple(com.squeeze.app.ui.components.LineIcons.Mic, "Live form coach", "The camera counts every rep and a voice fixes your form as you move"),
        Triple(com.squeeze.app.ui.components.LineIcons.Person, "Physique check", "A live read of every muscle as you pose, with symmetry and posture"),
        Triple(com.squeeze.app.ui.components.LineIcons.Film, "Video check", "The coach leads six poses and builds one report with your video"),
        Triple(com.squeeze.app.ui.components.LineIcons.Camera, "Machine scan", "Point at any gym machine and see how to use it"),
        Triple(com.squeeze.app.ui.components.LineIcons.Sun, "Morning activation", "Five coached minutes to wake your body, by voice"),
    ),
    "YOUR PLAN" to listOf(
        Triple(com.squeeze.app.ui.components.LineIcons.Train, "A training week built on your body", "Your weak points first, every set coached, the next weight ready"),
        Triple(com.squeeze.app.ui.components.LineIcons.Fuel, "Meals from foods you love", "Calories, macros and 11 micronutrients, timed around your training"),
        Triple(com.squeeze.app.ui.components.LineIcons.Notebook, "Every set logged", "Progressive overload on every lift and a summary of every workout"),
        Triple(com.squeeze.app.ui.components.LineIcons.Cloud, "Automatic Google Drive backup", "Every day, to your own Drive"),
    ),
)

private val PRO_FEATURES = PRO_SECTIONS.flatMap { it.second }

/**
 * The top of the Pro screen: the coach live on video, the user's own goal as the headline, and
 * a close button that is always in reach.
 */
@Composable
private fun ProHero(goalLine: String?, status: String?, onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(440.dp)) {
        com.squeeze.app.ui.components.CoachClip(
            com.squeeze.app.R.raw.coach_welcome,
            Modifier.fillMaxSize(),
            poster = com.squeeze.app.R.drawable.coach2_front,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x4007101F), 0.3f to Color.Transparent, 0.62f to Color(0xA6081C45), 1f to Color(0xFF07101F),
                ),
            ),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, start = 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x8C07101F)).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFFF5C55E)))
                Text("Your coach", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(99.dp)).background(Color(0x8C07101F)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Text("✕", color = Color.White) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 22.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 30.dp, gold = true)
                Text("SQUEEZE PRO", color = Color(0xFFF5C55E), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                status ?: goalLine ?: "Your coach, fully unlocked",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (status == null) {
                Text("Built on your body, running privately on your phone.", color = Color(0xFFB9D3FF), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/**
 * The coach doing each Pro feature. One card plays at a time, the one tapped last, so the row
 * stays smooth on any phone.
 */
@Composable
private fun CoachReel() {
    val reel = listOf(
        Triple(com.squeeze.app.R.raw.coach_pose_front_flexed, com.squeeze.app.R.drawable.coach2_front, "Live form coach"),
        Triple(com.squeeze.app.R.raw.coach_pose_back_flexed, com.squeeze.app.R.drawable.coach2_back, "Skill paths"),
        Triple(com.squeeze.app.R.raw.coach_turn_360, com.squeeze.app.R.drawable.coach2_side, "360° scan"),
        Triple(com.squeeze.app.R.raw.coach_scan_setup, com.squeeze.app.R.drawable.coach2_quarter, "Physique check"),
    )
    val icons = listOf(
        com.squeeze.app.ui.components.LineIcons.Mic,
        com.squeeze.app.ui.components.LineIcons.Steps,
        com.squeeze.app.ui.components.LineIcons.Scan,
        com.squeeze.app.ui.components.LineIcons.Insights,
    )
    var playing by rememberSaveable { mutableStateOf(0) }
    Text(
        "SEE THE COACH IN ACTION",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF8DB3FF),
        modifier = Modifier.padding(start = 22.dp, top = 6.dp),
    )
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(reel.size) { i ->
            val (clip, poster, label) = reel[i]
            Box(
                Modifier
                    .size(width = 140.dp, height = 200.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(if (i == playing) 1.5.dp else 1.dp, if (i == playing) Color(0xFFF5C55E) else Color(0x66F5C55E), RoundedCornerShape(20.dp))
                    .clickable { playing = i },
            ) {
                if (i == playing) {
                    com.squeeze.app.ui.components.CoachClip(clip, Modifier.fillMaxSize(), poster = poster)
                } else {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(poster),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.align(Alignment.Center).size(40.dp).clip(RoundedCornerShape(99.dp)).background(Color(0x8C07101F)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Text("▶", color = Color.White)
                    }
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xEB07101F))))
                Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                    com.squeeze.app.ui.components.PremiumIcon(icons[i], size = 30.dp)
                    Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

/** How the free trial runs, step by step. */
@Composable
private fun TrialTimeline(trialDays: Int, modifier: Modifier = Modifier) {
    BrandCard(modifier.fillMaxWidth()) {
        Text("HOW THE TRIAL WORKS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF8DB3FF))
        val steps = listOf(
            Triple(com.squeeze.app.ui.components.LineIcons.Check, "Today", "Everything unlocked"),
            Triple(com.squeeze.app.ui.components.LineIcons.Bell, "Day ${(trialDays - 2).coerceAtLeast(1)}", "We remind you. Cancel in Google Play in two taps and pay nothing"),
            Triple(com.squeeze.app.ui.components.LineIcons.Crown, "Day $trialDays", "Your plan starts"),
        )
        steps.forEachIndexed { i, (icon, title, detail) ->
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                com.squeeze.app.ui.components.PremiumIcon(icon, size = 32.dp, gold = i == steps.lastIndex)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
