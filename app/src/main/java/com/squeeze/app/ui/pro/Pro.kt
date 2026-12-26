package com.squeeze.app.ui.pro

import com.squeeze.app.ui.components.SqueezeShape
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.billing.BillingEntryPoint
import com.squeeze.app.billing.BillingManager
import com.squeeze.app.billing.BillingMessage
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
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class ProViewModel @Inject constructor(
    private val billing: BillingManager,
    private val entitlements: Entitlements,
) : ViewModel() {
    val state: StateFlow<EntitlementState> = entitlements.state
    val plans: StateFlow<List<PlanOption>> = billing.plans
    val message: StateFlow<BillingMessage?> = billing.message

    /** Reconnects to Play: refreshes prices and restores any subscription on this account. */
    fun refresh() = billing.start()

    /** "Restore purchase", with a message saying what Play found. */
    fun restore() = billing.restore()

    fun clearMessage() = billing.clearMessage()

    fun subscribe(activity: Activity, plan: PlanOption) = billing.subscribe(activity, plan)

    /** The offer a code opens; see [BillingManager.codeOffer]. */
    fun codeOffer(code: String, basePlanId: String?) = billing.codeOffer(code, basePlanId)

    fun redeem(code: String): Boolean = entitlements.redeem(code)
}

/** How long the paywalls wait for Google Play's prices before offering a retry. */
private const val PLAY_TIMEOUT_MS = 10_000L

/** Readable on the fixed dark bars of the paywalls (7.2:1 on 07101F). */
private val TermsGrey = Color(0xFF93A0BA)

/** Section labels: light blue on dark, brand blue on light cards. */
@Composable
private fun labelBlue(): Color = if (LocalIsDarkTheme.current) Color(0xFF8DB3FF) else Brand.Blue

/** The plan the paywalls offer first: yearly, or whichever plan Play has. */
internal fun defaultPlan(plans: List<PlanOption>): PlanOption? =
    plans.firstOrNull { it.periodMonths == 12 } ?: plans.firstOrNull()

/**
 * The free trial Play offers this user on the default plan, in days: 0 when they are not
 * eligible, null while Play has not answered.
 */
@Composable
fun rememberOfferTrialDays(): Int? {
    if (LocalInspectionMode.current) return null
    val context = LocalContext.current
    val plans = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, BillingEntryPoint::class.java).billing().plans
    }
    val list by plans.collectAsStateWithLifecycle()
    return defaultPlan(list)?.trialDays
}

/** The way into Pro: the real free trial when Play offers one, otherwise "See Squeeze Pro". */
fun trialCta(trialDays: Int?): String =
    if (trialDays != null && trialDays > 0) {
        com.squeeze.app.i18n.tr("Start {0} days free").replace("{0}", "$trialDays")
    } else {
        com.squeeze.app.i18n.tr("See Squeeze Pro")
    }

/** Waits for Play's prices, and says so once it has waited too long. */
@Composable
private fun rememberPlayTimeout(viewModel: ProViewModel, attempt: Int): Boolean {
    var timedOut by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        timedOut = false
        viewModel.refresh()
        delay(PLAY_TIMEOUT_MS)
        timedOut = viewModel.plans.value.isEmpty()
    }
    return timedOut
}

/** The outcome of a purchase or a restore, in one short line. */
@Composable
private fun BillingNote(message: BillingMessage, color: Color, modifier: Modifier = Modifier) {
    Text(
        when (message) {
            BillingMessage.CHECKING -> "Checking Google Play…"
            BillingMessage.RESTORED -> "Pro restored"
            BillingMessage.NOTHING_FOUND -> "No purchase found on this Google account"
            BillingMessage.PENDING -> "Payment pending in Google Play"
            BillingMessage.ERROR -> "Couldn't reach Google Play. Try again."
            BillingMessage.UNAVAILABLE -> "Purchases aren't open in this version yet. You have not been charged."
            BillingMessage.UNVERIFIED -> "Google Play couldn't confirm this purchase. It will be refunded automatically."
        },
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * The Pro screen: what it adds, the plans with the trial Play offers, and the terms in plain
 * words. Prices only ever come from Google Play, in the user's currency.
 */
@Composable
fun PaywallScreen(
    onClose: () -> Unit,
    goalLine: String? = null,
    viewModel: ProViewModel = hiltViewModel(),
    onOpen: (String) -> Unit = {},
    /** A purchase just went through here; the app takes the new member home and welcomes them. */
    onSubscribed: (() -> Unit)? = null,
    /** The offer in this user's own terms. */
    offer: com.squeeze.core.pro.ProOffer? = null,
    /** What a member's last 30 days came to. */
    value: com.squeeze.core.pro.ProValue? = null,
) {
    // Always the dark premium look, whatever the app theme: the one screen that is a showcase.
    com.squeeze.app.ui.theme.SystemBarIcons(darkGround = true)
    com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
        PaywallContent(onClose, goalLine, viewModel, onOpen, onSubscribed, offer, value)
    }
}

@Composable
private fun PaywallContent(
    onClose: () -> Unit,
    goalLine: String?,
    viewModel: ProViewModel,
    onOpen: (String) -> Unit,
    onSubscribed: (() -> Unit)?,
    offer: com.squeeze.core.pro.ProOffer?,
    value: com.squeeze.core.pro.ProValue?,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Pro arriving while this screen is open is a purchase just made: welcome them in.
    val wasPro = remember { state.pro }
    if (state.pro && !wasPro && !state.debugUnlocked) {
        if (onSubscribed != null) {
            LaunchedEffect(Unit) { onSubscribed() }
        } else {
            ProWelcome(onStart = { onClose(); onOpen("form_coach") }, onDone = onClose)
        }
        return
    }
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findActivity()
    var chosen by rememberSaveable { mutableStateOf(Products.YEARLY) }
    var askCode by rememberSaveable { mutableStateOf(false) }
    var attempt by rememberSaveable { mutableStateOf(0) }
    val timedOut = rememberPlayTimeout(viewModel, attempt)
    DisposableEffect(Unit) { onDispose { viewModel.clearMessage() } }

    val yearly = plans.firstOrNull { it.periodMonths == 12 }
    val monthly = plans.firstOrNull { it.periodMonths == 1 }
    // A saving only when both prices came from Play.
    val saving = if (yearly != null && monthly != null && monthly.priceMicros > 0) {
        (100 - yearly.priceMicros * 100 / (monthly.priceMicros * 12)).toInt().takeIf { it > 0 }
    } else {
        null
    }
    // Whichever plan exists when the chosen one is missing in this region.
    val selected = if (chosen == Products.YEARLY) yearly ?: monthly else monthly ?: yearly
    val trialDays = selected?.trialDays ?: 0
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted
    val label = labelBlue()

    // The buy button stays on screen while the reasons scroll past, for anyone not yet Pro.
    val showBar = state.plan != Products.REVIEW_ACCESS && !(state.pro && !state.debugUnlocked)
    val scroll = rememberScrollState()
    // The bar's real height, so the last rows (Restore purchase, Not now) scroll clear of it
    // even when the code field is open.
    val density = androidx.compose.ui.platform.LocalDensity.current
    var barHeight by remember { mutableStateOf(210.dp) }
    AuroraBackground(Modifier.fillMaxSize(), intense = true) {
      Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = if (showBar) barHeight + 12.dp else 0.dp)) {
        ProHero(
            goalLine = goalLine ?: offer?.line,
            headline = offer?.headline,
            status = when {
                state.pro && !state.debugUnlocked && state.trialDaysLeft != null ->
                    com.squeeze.app.ui.settings.trialLine(state.trialDaysLeft!!)
                state.pro && !state.debugUnlocked -> "You're Pro"
                else -> null
            },
            onClose = onClose,
            onTitleLongPress = { askCode = true },
        )
        BuiltInCoachCard(Modifier.padding(start = 22.dp, end = 22.dp, top = 4.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!showBar) message?.let { BillingNote(it, label) }

            if (state.pro && !state.debugUnlocked) {
                value?.takeIf { it.worthSaying }?.let { ProValueCard(it, state.autoRenewing, onKeep = { openSubscriptions(context) }) }
                ProMember(
                    planName = when {
                        state.plan == Products.REVIEW_ACCESS -> "Access code"
                        state.plan == Products.PRO_LIFETIME -> "Lifetime"
                        state.basePlan == Products.YEARLY -> "Yearly"
                        state.basePlan == Products.MONTHLY -> "Monthly"
                        else -> null
                    },
                    trialDaysLeft = state.trialDaysLeft,
                    onOpen = { route -> onClose(); onOpen(route) },
                    onRedeem = viewModel::redeem,
                    onManage = { openSubscriptions(context) },
                    onDone = onClose,
                    showManage = state.plan != Products.REVIEW_ACCESS,
                    details = { ProDetails(scroll) },
                )
                return@Column
            }

            offer?.let { ProWhyCard(it) }
            ProDetails(scroll)

            if (state.plan == Products.REVIEW_ACCESS) {
                Text("Unlocked with an access code.", style = MaterialTheme.typography.bodyMedium, color = muted)
                PrimaryButton(text = "Done", onClick = onClose)
                return@Column
            }

            if (state.pro && !state.debugUnlocked) {
                if (state.trialDaysLeft != null) {
                    Text(
                        "Everything in Pro, free during your trial. Billing starts when it ends.",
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

            if (selected != null && trialDays > 0) TrialTimeline(trialDays, Modifier.entrance(2))

            if (yearly != null) {
                val yearIntro = yearly.introPrice
                PlanCard(
                    title = "Yearly",
                    price = yearIntro ?: yearly.price,
                    was = yearIntro?.let { yearly.price },
                    per = "a year",
                    note = if (yearIntro != null) {
                        introNote(yearly)
                    } else {
                        com.squeeze.app.i18n.tr("about {0} a month").replace("{0}", "⁦${perMonth(yearly)}⁩")
                    },
                    badge = when {
                        yearIntro != null && yearly.limitedTime ->
                            com.squeeze.app.i18n.tr("Limited time") + " · " + com.squeeze.app.i18n.tr("Save {0}%").replace("{0}", "⁦${introSaving(yearly)}⁩")
                        yearIntro != null ->
                            com.squeeze.app.i18n.tr("Intro offer") + " · " + com.squeeze.app.i18n.tr("Save {0}%").replace("{0}", "⁦${introSaving(yearly)}⁩")
                        saving != null ->
                            com.squeeze.app.i18n.tr("Best value") + " · " + com.squeeze.app.i18n.tr("Save {0}%").replace("{0}", "⁦$saving⁩")
                        else -> null
                    },
                    selected = selected == yearly,
                    onClick = { chosen = Products.YEARLY },
                    modifier = Modifier.entrance(2),
                )
            }
            if (monthly != null) {
                val monthIntro = monthly.introPrice
                PlanCard(
                    title = "Monthly",
                    price = monthIntro ?: monthly.price,
                    was = monthIntro?.let { monthly.price },
                    per = "a month",
                    note = if (monthIntro != null) introNote(monthly) else "cancel anytime",
                    badge = monthIntro?.let {
                        if (monthly.limitedTime) {
                            com.squeeze.app.i18n.tr("Limited time") + " · " + com.squeeze.app.i18n.tr("Save {0}%").replace("{0}", "⁦${introSaving(monthly)}⁩")
                        } else {
                            com.squeeze.app.i18n.tr("Intro offer")
                        }
                    },
                    selected = selected == monthly,
                    onClick = { chosen = Products.MONTHLY },
                    modifier = Modifier.entrance(3),
                )
            }
            if (yearly == null && monthly == null) {
                PricesPending(timedOut, onRetry = { attempt++ })
            }

            if (state.debugUnlocked) {
                Text(
                    "Test build: every Pro feature is unlocked.",
                    style = MaterialTheme.typography.labelSmall,
                    color = com.squeeze.app.ui.components.Ink.accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = viewModel::restore) { Text("Restore purchase") }
                TextButton(onClick = onClose) { Text("Not now") }
            }
            if (!showBar) LegalLinks()
            Spacer(Modifier.height(8.dp))
        }
        }
        if (showBar) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { barHeight = with(density) { it.height.toDp() } }
                    // Solid from the first line of text down, so nothing scrolls through it.
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.17f to Color(0xFF07101F), 1f to Color(0xFF07101F)))
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 40.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            message?.let { BillingNote(it, Color(0xFF8DB3FF)) }
            if (selected == null && timedOut) {
                Text(
                    "Couldn't reach Google Play",
                    style = MaterialTheme.typography.bodySmall,
                    color = TermsGrey,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                PrimaryButton(text = "Retry", onClick = { attempt++ })
            } else {
                PrimaryButton(
                    text = when {
                        selected == null -> "Connecting to Google Play…"
                        trialDays > 0 -> trialCta(trialDays)
                        else -> "Subscribe"
                    },
                    enabled = selected != null && activity != null,
                    onClick = { if (selected != null && activity != null) viewModel.subscribe(activity, selected) },
                )
            }
            if (selected != null) {
                Text(
                    termsLine(selected, trialDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = TermsGrey,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LegalLinks()
            HaveACode(
                viewModel::redeem,
                onCode = { viewModel.codeOffer(it, selected?.basePlanId) },
                onSubscribe = if (selected != null && activity != null) ({ plan -> viewModel.subscribe(activity, plan ?: selected) }) else null,
            )
            }
        }
      }
    }

    if (askCode) AccessCodeDialog(onRedeem = viewModel::redeem, onDismiss = { askCode = false })
}

/** Where the plans go while Google Play answers, and the retry when it does not. */
@Composable
private fun PricesPending(timedOut: Boolean, onRetry: () -> Unit) {
    BrandCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (timedOut) "Couldn't reach Google Play" else "Loading prices…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (timedOut) TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

/**
 * "Have a code?": a link that opens a field and an Apply button. The access code unlocks Pro on
 * this phone at once. A code with an offer of its own in Play Console opens the purchase with the
 * free time already on it. Any other custom code only works inside the purchase itself: Play's
 * own redeem page refuses it, so the steps are shown and [onSubscribe] opens the purchase, for the
 * plan that is picked. The random codes, each good for one person, open Play's redeem page.
 */
@Composable
internal fun HaveACode(
    onRedeem: (String) -> Boolean,
    onCode: (String) -> BillingManager.CodeOffer,
    /** Opens the purchase: of the offer a code found, or null for the plan that is picked. */
    onSubscribe: ((PlanOption?) -> Unit)?,
) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var steps by rememberSaveable { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    if (!open) {
        Text(
            "Have a code?",
            color = TermsGrey,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 10.dp),
        )
        return
    }
    Column(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(SqueezeShape.Tile).background(Color(0xFF0B1426))
            .border(1.dp, Color(0xFF233457), SqueezeShape.Tile).padding(12.dp),
    ) {
        Text("Have a code?", color = Color(0xFFA9BAD9), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicTextField(
                value = code,
                onValueChange = { code = it.uppercase().take(32); note = null; steps = false },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFF36A0FF)),
                modifier = Modifier.weight(1f).clip(SqueezeShape.Chip).background(Color(0x0DFFFFFF))
                    .border(1.dp, Color(0xFF36A0FF), SqueezeShape.Chip).padding(horizontal = 14.dp, vertical = 12.dp),
            )
            Text(
                "Apply",
                color = Color(0xFF050B18),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp).clip(SqueezeShape.Chip).background(Color.White)
                    .clickable(enabled = code.isNotBlank()) {
                        val offer = onCode(code)
                        if (onRedeem(code)) {
                            note = "Pro unlocked on this phone"
                        } else if (onSubscribe == null) {
                            // Without Play's answer there is no telling what the code gives.
                            note = "Connecting to Google Play…"
                        } else if (offer is BillingManager.CodeOffer.Found) {
                            focus.clearFocus()
                            note = "Code applied. Check the free time on the Google Play page before you confirm."
                            onSubscribe(offer.plan)
                        } else if (offer is BillingManager.CodeOffer.Used) {
                            note = "You already used this code."
                        } else if (!looksLikePromoCode(code)) {
                            note = "That code didn't work. Check it and try again."
                        } else if (code.count(Char::isLetterOrDigit) <= CUSTOM_CODE_MAX) {
                            // Ready to paste on Play's page.
                            runCatching {
                                context.getSystemService(android.content.ClipboardManager::class.java)
                                    ?.setPrimaryClip(android.content.ClipData.newPlainText("code", code.trim()))
                            }
                            // The keyboard goes, to leave room for the steps.
                            focus.clearFocus()
                            steps = true
                        } else {
                            note = "Opening Google Play to apply your code"
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse("https://play.google.com/redeem?code=" + android.net.Uri.encode(code.trim())),
                                    ),
                                )
                            }
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        note?.let { Text(it, color = if (it == "That code didn't work. Check it and try again." || it == "You already used this code.") Color(0xFFFCA5A5) else Color(0xFF3DDC97), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
    }
    // Over the page, not in the bar: there it pushed the buy button up over the plans.
    if (steps) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { steps = false }) {
            Column(
                Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Color(0xFF0B1426))
                    .border(1.dp, Color(0xFF233457), SqueezeShape.Panel).verticalScroll(rememberScrollState()).padding(18.dp),
            ) {
                Text("Your code is copied. Google Play applies it while you subscribe:", color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                listOf(
                    "1. Tap your payment method on the Google Play page",
                    "2. Tap Redeem code and paste it. If it is not there, Google Play does not take codes on this account",
                    "3. Check that the free time shows before you confirm",
                ).forEach { Text(it, color = Color(0xFFA9BAD9), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                Text("A code is for new subscribers and works on one plan. If it is refused, pick the other plan.", color = TermsGrey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                Text(
                    if (onSubscribe != null) "Open Google Play" else "Connecting to Google Play…",
                    color = Color(0xFF050B18),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(SqueezeShape.Chip).background(Color.White)
                        .clickable(enabled = onSubscribe != null, role = Role.Button) { steps = false; onSubscribe?.invoke(null) }.padding(vertical = 14.dp),
                )
                Text(
                    "Close",
                    color = Color(0xFFA9BAD9),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp).fillMaxWidth().clickable(role = Role.Button) { steps = false }.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** The longest custom code Play Console takes. The random codes are longer. */
private const val CUSTOM_CODE_MAX = 16

/**
 * Play promo codes: either the random kind (about 20 letters and digits) or a custom code made
 * in Play Console, such as WELCOME. Letters and digits only, 3 to 23 of them.
 */
private fun looksLikePromoCode(code: String): Boolean {
    val clean = code.filter(Char::isLetterOrDigit)
    return clean.length in 3..23 && clean == code.trim().filterNot { it == ' ' || it == '-' }
}

/** The privacy policy and terms, opened on the website. */
@Composable
internal fun LegalLinks(modifier: Modifier = Modifier, color: Color = TermsGrey) {
    val context = LocalContext.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Privacy policy",
            color = color,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clickable(role = Role.Button) { openWeb(context, PRIVACY_URL) }.padding(horizontal = 8.dp, vertical = 10.dp),
        )
        Text("·", color = color, style = MaterialTheme.typography.labelMedium)
        Text(
            "Terms",
            color = color,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clickable(role = Role.Button) { openWeb(context, TERMS_URL) }.padding(horizontal = 8.dp, vertical = 10.dp),
        )
    }
}

const val PRIVACY_URL = "https://squeeze.fit/privacy"
const val TERMS_URL = "https://squeeze.fit/terms"

/** Opens a web page in the browser; nothing happens on a phone without one. */
fun openWeb(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
                supportingText = { if (wrong) Text("That code didn't work. Check it and try again.") },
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
    val shape = SqueezeShape.Panel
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
                .clip(SqueezeShape.Pill)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, SqueezeShape.Pill),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            // On its own line: beside the title it runs into a long price.
            badge?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .clip(SqueezeShape.Pill)
                        .background(Brush.linearGradient(listOf(Brand.IconBlueLight, Brand.BlueDeep)))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Text(title, style = MaterialTheme.typography.titleMedium)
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
            // The intro price in gold, dark enough to read on a light card.
            Text(price, style = MaterialTheme.typography.titleMedium, color = if (was != null) com.squeeze.app.ui.components.Ink.gold else Color.Unspecified)
            Text(per, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The one Pro prompt on the free screens: shown where Pro would act on something the user just
 * did, never as a banner on every screen. Free users only.
 */
@Composable
fun ProTeaserCard(
    headline: String,
    detail: String,
    onOpenPro: () -> Unit,
    modifier: Modifier = Modifier,
    /** Puts the card away for a while; longer each time. */
    onClose: (() -> Unit)? = null,
) {
    val trialDays = rememberOfferTrialDays()
    Column(
        modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(Color(0xFF101A2C))
            .border(1.dp, Color(0x73F5C55E), SqueezeShape.Card)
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
            Box(Modifier.size(56.dp).clip(SqueezeShape.Tile).border(1.5.dp, Color.White.copy(alpha = 0.35f), SqueezeShape.Tile)) {
                com.squeeze.app.ui.components.CoachClip(com.squeeze.app.R.raw.coach_pose_front_flexed, Modifier.fillMaxSize(), poster = com.squeeze.app.R.drawable.coach2_front)
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D6F0), modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .padding(start = 10.dp)
                    .clip(SqueezeShape.Pill)
                    .background(Brush.linearGradient(listOf(Brand.IconBlueLight, Brand.IconBlueDeep)))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text(trialCta(trialDays), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
        if (onClose != null) {
            Text(
                "Not now",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFA9BAD9),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClose).padding(vertical = 14.dp),
            )
        }
    }
}

/** "First year, then EGP 499.99 a year" for a plan with an intro price. */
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

/**
 * The plain terms under every buy button: the trial, any intro price, the full price, that it
 * renews automatically until cancelled, and that cancelling is done in Google Play.
 */
private fun termsLine(plan: PlanOption, trialDays: Int): String {
    val tr = com.squeeze.app.i18n.Translator::tr
    val per = if (plan.periodMonths >= 12) tr("a year") else tr("a month")
    val parts = mutableListOf<String>()
    if (trialDays > 0) parts += tr("Free for {0} days").replace("{0}", "⁦$trialDays⁩")
    plan.introPrice?.let { intro ->
        val span = when (plan.introMonths) {
            12 -> tr("for the first year")
            1 -> tr("for the first month")
            else -> tr("for the first {0} months").replace("{0}", "⁦${plan.introMonths}⁩")
        }
        parts += "⁦$intro⁩ $span"
    }
    parts += "⁦${plan.price}⁩ $per"
    val renews = tr("Renews automatically until you cancel.")
    val cancel = if (trialDays > 0) {
        tr("Cancel in Google Play before the trial ends and you won't be charged.")
    } else {
        tr("Cancel anytime in Google Play.")
    }
    return parts.joinToString(", " + tr("then") + " ") + ". " + renews + " " + cancel
}

private val PLAIN_PRICE = Regex("(?<![0-9.,])[0-9]{1,3}(,?[0-9]{3})*\\.[0-9]{2}(?![0-9.,])")

/** A plan's price per month, in its own currency, written the way the app's language writes it. */
private fun perMonth(plan: PlanOption): String {
    val amount = plan.priceMicros / 1_000_000.0 / plan.periodMonths.coerceAtLeast(1)
    // Written as Play writes the plan's own price beside it, when that is plain "EGP 3,099.99".
    PLAIN_PRICE.find(plan.price)?.let { return plan.price.replaceRange(it.range, String.format(java.util.Locale.US, "%,.2f", amount)) }
    val locale = com.squeeze.app.i18n.Translator.formatLocale()
    val currency = runCatching { java.util.Currency.getInstance(plan.priceCurrencyCode) }.getOrNull()
    val format = if (currency != null) {
        java.text.NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            val digits = currency.defaultFractionDigits.coerceAtLeast(0)
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
    } else {
        java.text.NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }
    return format.format(amount)
}

/** Google Play's page for this subscription: payment method, plan changes and cancelling. */
internal fun openSubscriptions(context: Context) {
    val uri = Uri.parse("https://play.google.com/store/account/subscriptions?sku=${Products.PRO_SUBSCRIPTION}&package=${context.packageName}")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The last step of first launch: the plan built from the user's answers, and the free trial
 * when Play offers one.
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
    onFreeScan: () -> Unit = onClose,
    onOpen: (String) -> Unit = { onClose() },
    teen: Boolean = false,
    /** A purchase just went through here; the app takes the new member home and welcomes them. */
    onSubscribed: (() -> Unit)? = null,
    /** The offer in this user's own terms. */
    offer: com.squeeze.core.pro.ProOffer? = null,
) {
    com.squeeze.app.ui.theme.SystemBarIcons(darkGround = true)
    com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
        PlanOfferContent(goal, targetBodyFatPercent, targetEpochDay, onClose, viewModel, onFreeScan, onOpen, teen, onSubscribed, offer)
    }
}

@Composable
private fun PlanOfferContent(
    goal: com.squeeze.core.model.Goal,
    targetBodyFatPercent: Double?,
    targetEpochDay: Long?,
    onClose: () -> Unit,
    viewModel: ProViewModel,
    onFreeScan: () -> Unit,
    onOpen: (String) -> Unit,
    teen: Boolean,
    onSubscribed: (() -> Unit)? = null,
    pitch: com.squeeze.core.pro.ProOffer? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    var attempt by rememberSaveable { mutableStateOf(0) }
    val timedOut = rememberPlayTimeout(viewModel, attempt)
    DisposableEffect(Unit) { onDispose { viewModel.clearMessage() } }
    // A purchase made here lands back on the dashboard, already unlocked.
    val wasPro = remember { state.pro }
    if (state.pro && !wasPro && !state.debugUnlocked) {
        if (onSubscribed != null) {
            LaunchedEffect(Unit) { onSubscribed() }
        } else {
            ProWelcome(onStart = { onOpen("form_coach") }, onDone = onClose)
        }
        return
    }

    // The plan picked here, the yearly one until another is tapped.
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val offer = plans.firstOrNull { it.basePlanId == chosen } ?: defaultPlan(plans)
    val trialDays = offer?.trialDays ?: 0
    val goalName = if (teen) "Teen" else when (goal) {
        com.squeeze.core.model.Goal.CUT -> "Lose fat"
        com.squeeze.core.model.Goal.HYPERTROPHY -> "Build muscle"
        com.squeeze.core.model.Goal.RECOMP -> "Recomposition"
        com.squeeze.core.model.Goal.STRENGTH -> "Get stronger"
        com.squeeze.core.model.Goal.MAKE_WEIGHT -> "Make weight"
    }
    val weeks = targetEpochDay?.let { ((it - java.time.LocalDate.now().toEpochDay()) / 7).toInt() }?.takeIf { it > 0 }
    val goalLine = when {
        !teen && targetBodyFatPercent != null && weeks != null -> "$goalName to ${"%.0f".format(targetBodyFatPercent)}% in $weeks weeks"
        else -> "Your $goalName plan"
    }
    val soft = Color(0xFFD3DDF2)
    val gold = Color(0xFFF5C55E)

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1F4A), Color(0xFF050B18), Color(0xFF050B18))))) {
        // The page scrolls above the offer, not under it, so nothing is ever cut in half by the button.
        Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 36.dp)) {
            CrownOrbit(Modifier.padding(top = 16.dp).fillMaxWidth().height(250.dp))
            Column(Modifier.padding(horizontal = 22.dp)) {
                Text(
                    com.squeeze.app.i18n.tr("Squeeze Pro") + if (trialDays > 0) " · " + com.squeeze.app.i18n.tr("{0} days free").replace("{0}", "⁦$trialDays⁩") else "",
                    color = gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    pitch?.headline ?: "Unlock your whole coach.",
                    color = Color.White,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Light,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Text(goalLine, color = soft, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                Column(Modifier.padding(top = 18.dp)) {
                    // This user's three best reasons, then the rest of it in a line.
                    (pitch?.let { p -> p.reasons.map { com.squeeze.app.i18n.tr(it.feature.title) + ". " + com.squeeze.app.i18n.tr(it.why) } + "Form coach, physique check, machine scan and the rest of Pro" } ?: listOf(
                        "Live form coach that counts every rep",
                        "Physique and video checks, with a judges' card",
                        "Your training week and meals from foods you like",
                        "Machine scan and morning activation",
                    )).forEach { line ->
                        Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = gold, modifier = Modifier.size(18.dp))
                            Text(line, color = Color.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF3DDC97), modifier = Modifier.size(18.dp))
                        Text("Body scan, 360 scan, trend, stopwatch and coach alarm stay free", color = soft, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                val sale = plans.firstOrNull { it.limitedTime && it.introPrice != null }
                if (sale != null) {
                    // The limited time sale, above the two plans.
                    Text(
                        com.squeeze.app.i18n.tr("Limited time") + " · " + com.squeeze.app.i18n.tr("Save {0}%").replace("{0}", "⁦${introSaving(sale)}⁩"),
                        color = Color(0xFF1A1205),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .padding(top = 18.dp)
                            .clip(com.squeeze.app.ui.components.SqueezeShape.Pill)
                            .background(gold)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                if (plans.isNotEmpty()) {
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        plans.sortedByDescending { it.periodMonths }.take(2).forEach { plan ->
                            OfferPlan(plan, plan.basePlanId == offer?.basePlanId, Modifier.weight(1f)) { chosen = plan.basePlanId }
                        }
                    }
                }
                if (offer != null && trialDays > 0) TrialTimeline(trialDays, Modifier.padding(top = 16.dp))
                HaveACode(
                    viewModel::redeem,
                    onCode = { viewModel.codeOffer(it, offer?.basePlanId) },
                    onSubscribe = if (offer != null && activity != null) ({ plan -> viewModel.subscribe(activity, plan ?: offer) }) else null,
                )
                Text(
                    "Restore purchase",
                    color = TermsGrey,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = viewModel::restore).padding(vertical = 14.dp),
                )
                LegalLinks()
            }
        }
        // The page fades into the offer below it: there is more to scroll.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).background(Brush.verticalGradient(listOf(Color(0x00050B18), Color(0xFF050B18)))))
        }

        // The offer and the free path, always in reach at the bottom.
        Column(
            Modifier.fillMaxWidth().background(Color(0xFF050B18))
                .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        ) {
            message?.let { BillingNote(it, Color(0xFF8DB3FF), Modifier.padding(bottom = 8.dp)) }
            if (offer == null && timedOut) {
                Text(
                    "Couldn't reach Google Play",
                    color = TermsGrey,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                )
            }
            Text(
                when {
                    offer == null && timedOut -> "Retry"
                    offer == null -> "Connecting to Google Play…"
                    trialDays > 0 -> trialCta(trialDays)
                    else -> "Subscribe"
                },
                color = Color(0xFF1A1205),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Tile)
                    .background(Brush.verticalGradient(listOf(Color(0xFFF7D27A), Color(0xFFE0A93A))))
                    .clickable(enabled = (offer != null && activity != null) || timedOut, role = Role.Button) {
                        when {
                            offer != null && activity != null -> viewModel.subscribe(activity, offer)
                            offer == null -> attempt++
                            else -> Unit
                        }
                    }
                    .padding(vertical = 16.dp),
            )
            if (offer != null) {
                Text(
                    termsLine(offer, trialDays),
                    color = TermsGrey,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
            Text(
                "Keep using the free scan",
                color = soft,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                // 48dp tall: the free path is as easy to tap as the offer.
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onFreeScan).padding(vertical = 14.dp),
            )
        }
        }
    }
}

/** Every Pro tool, with where it opens. */
private val PRO_TOOLS = listOf(
    Triple(com.squeeze.app.ui.components.LineIcons.Mic, "Form coach", "form_coach"),
    Triple(com.squeeze.app.ui.components.LineIcons.Person, "Physique check", "physique_check"),
    Triple(com.squeeze.app.ui.components.LineIcons.Film, "Video check", "video_check"),
    Triple(com.squeeze.app.ui.components.LineIcons.Machine, "Machine scan", "machine"),
    Triple(com.squeeze.app.ui.components.LineIcons.Sun, "Morning", "morning_routine"),
)

/** The nickname, if the user gave one, for the coach's lines. */
@Composable
private fun rememberNick(): String? {
    val context = LocalContext.current
    return com.squeeze.app.data.settings.Nickname.flow(context).collectAsStateWithLifecycle().value
}

/**
 * The welcome a new member sees over their home page, in the dark Pro look whatever the app
 * theme. Back closes it like Done.
 */
@Composable
fun ProWelcomeScreen(onStart: () -> Unit, onDone: () -> Unit, startLabel: String = "Start your first coached workout") {
    androidx.activity.compose.BackHandler(onBack = onDone)
    com.squeeze.app.ui.theme.SystemBarIcons(darkGround = true)
    com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
        ProWelcome(onStart = onStart, onDone = onDone, startLabel = startLabel)
    }
}

/** Right after subscribing: the crown, everything that just opened, and where to start. */
@Composable
private fun ProWelcome(onStart: () -> Unit, onDone: () -> Unit, startLabel: String = "Start your first coached workout") {
    val gold = Color(0xFFF5C55E)
    val nick = rememberNick()
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1F4A), Color(0xFF050B18), Color(0xFF050B18))))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp)) {
            CrownOrbit(Modifier.padding(top = 12.dp).fillMaxWidth().height(230.dp))
            Text("WELCOME TO SQUEEZE PRO", color = gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                com.squeeze.app.i18n.tr("You're Pro") + (nick?.let { ", " + it } ?: "") + ".",
                color = Color.White,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Light,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Text("Your whole coach is unlocked. Cancel anytime in Google Play.", color = Color(0xFFD3DDF2), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (PRO_TOOLS.map { it.first to it.second } + listOf(
                    com.squeeze.app.ui.components.LineIcons.Train to "Your training week",
                    com.squeeze.app.ui.components.LineIcons.Fuel to "Your meals",
                )).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (icon, name) ->
                            Row(
                                Modifier.weight(1f).clip(SqueezeShape.Tile).background(Color(0xFF0B1426)).border(1.dp, Color(0xFF233457), SqueezeShape.Tile).padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(icon, contentDescription = null, tint = gold, modifier = Modifier.size(18.dp))
                                Text(name, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF3DDC97), modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
            Text(
                startLabel,
                color = Color(0xFF1A1205),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp).fillMaxWidth().clip(SqueezeShape.Tile)
                    .background(Brush.verticalGradient(listOf(Color(0xFFF7D27A), Color(0xFFE0A93A)))).clickable(onClick = onStart).padding(vertical = 16.dp),
            )
            Text(
                "Done",
                color = Color(0xFFD3DDF2),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDone).padding(vertical = 14.dp),
            )
        }
    }
}

/** The Pro page for a member: their plan, every tool one tap away, code and management. */
@Composable
private fun ProMember(
    planName: String?,
    trialDaysLeft: Int?,
    onOpen: (String) -> Unit,
    onRedeem: (String) -> Boolean,
    onManage: () -> Unit,
    onDone: () -> Unit,
    showManage: Boolean,
    details: @Composable () -> Unit = {},
) {
    val gold = Color(0xFFF5C55E)
    val nick = rememberNick()
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card)
            .background(Brush.linearGradient(listOf(gold.copy(alpha = 0.22f), Color(0xE60E1A34))))
            .border(1.dp, gold.copy(alpha = 0.55f), SqueezeShape.Card).padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFF7D27A), Color(0xFFB7861F)))), contentAlignment = Alignment.Center) {
                Icon(com.squeeze.app.ui.components.LineIcons.Crown, contentDescription = null, tint = Color(0xFF1A1205), modifier = Modifier.size(20.dp))
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text(com.squeeze.app.i18n.tr("You're Pro") + (nick?.let { ", " + it } ?: ""), color = gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text(
                    "Squeeze Pro" + (planName?.let { " · " + com.squeeze.app.i18n.tr(it) } ?: ""),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        trialDaysLeft?.let {
            Text(com.squeeze.app.ui.settings.trialLine(it), color = Color(0xFFD3DDF2), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
        }
    }
    com.squeeze.app.ui.components.Eyebrow("Your Pro tools", Modifier.padding(top = 6.dp))
    PRO_TOOLS.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (icon, name, route) ->
                Column(
                    Modifier.weight(1f).clip(SqueezeShape.Tile).background(Color(0xFF0B1426)).border(1.dp, Color(0xFF233457), SqueezeShape.Tile)
                        .clickable { onOpen(route) }.padding(12.dp),
                ) {
                    Box(Modifier.size(34.dp).clip(SqueezeShape.Chip).background(Color(0x331768FF)), contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = Color(0xFF7CC8FF), modifier = Modifier.size(18.dp))
                    }
                    Text(name, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
    details()
    if (showManage) PrimaryButton(text = "Manage in Google Play", onClick = onManage)
    TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    LegalLinks()
}

/** A gold crown with the Pro features turning around it on a dashed ring. */
@Composable
private fun CrownOrbit(modifier: Modifier = Modifier) {
    val gold = Color(0xFFF5C55E)
    // The ring turns a little as the screen opens, then rests; still with animations off.
    val reduce = com.squeeze.app.ui.components.rememberReduceMotion()
    val spin = remember { androidx.compose.animation.core.Animatable(if (reduce) 60f else 0f) }
    LaunchedEffect(reduce) {
        if (!reduce) spin.animateTo(60f, androidx.compose.animation.core.tween(6000, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val turn = spin.value
    val icons = listOf(
        com.squeeze.app.ui.components.LineIcons.Mic,
        com.squeeze.app.ui.components.LineIcons.Film,
        com.squeeze.app.ui.components.LineIcons.Person,
        com.squeeze.app.ui.components.LineIcons.Fuel,
        com.squeeze.app.ui.components.LineIcons.Camera,
        com.squeeze.app.ui.components.LineIcons.Sun,
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(230.dp)) {
            drawCircle(gold.copy(alpha = 0.3f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawCircle(
                gold.copy(alpha = 0.5f),
                radius = size.minDimension * 0.37f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))),
            )
        }
        icons.forEachIndexed { i, icon ->
            val angle = Math.toRadians((turn + i * 60.0))
            Box(
                Modifier
                    .graphicsLayer {
                        translationX = (115.dp.toPx() * kotlin.math.cos(angle)).toFloat()
                        translationY = (115.dp.toPx() * kotlin.math.sin(angle)).toFloat()
                    }
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0E1A34))
                    .border(1.dp, gold.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = gold, modifier = Modifier.size(18.dp)) }
        }
        Box(
            Modifier.size(116.dp).shadow(30.dp, CircleShape, ambientColor = gold, spotColor = gold).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFFF7D27A), Color(0xFFB7861F)))),
            contentAlignment = Alignment.Center,
        ) { Icon(com.squeeze.app.ui.components.LineIcons.Crown, contentDescription = null, tint = Color(0xFF1A1205), modifier = Modifier.size(46.dp)) }
    }
}

/** One plan to pick: its name, Play's price, and the price a month for longer plans. */
@Composable
private fun OfferPlan(plan: PlanOption, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val gold = Color(0xFFF5C55E)
    val name = when (plan.periodMonths) {
        12 -> "Yearly"
        1 -> "Monthly"
        else -> com.squeeze.app.i18n.tr("{0} months").replace("{0}", "⁦${plan.periodMonths}⁩")
    }
    // The monthly figure is worked out from the regular price, so it waits while an intro runs.
    val monthly = if (plan.introPrice == null && plan.periodMonths > 1 && plan.priceCurrencyCode.isNotEmpty()) {
        runCatching { perMonth(plan) }.getOrNull()
    } else {
        null
    }
    Column(
        modifier.clip(SqueezeShape.Tile)
            .background(if (selected) gold.copy(alpha = 0.10f) else Color(0xFF0B1426))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) gold else Color(0xFF233457), SqueezeShape.Tile)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Text(name, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        // An intro price shows with Play's regular price crossed out above it.
        plan.introPrice?.let { _ ->
            val was = plan.price
            androidx.compose.material3.Text(
                "⁦$was⁩",
                color = Color(0xFF9FB0D3),
                style = MaterialTheme.typography.bodySmall,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        androidx.compose.material3.Text("⁦${plan.introPrice ?: plan.price}⁩", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = if (plan.introPrice != null) 0.dp else 4.dp))
        Text(
            when {
                // How long the lower price lasts, on the card itself.
                plan.introPrice != null -> when (plan.introMonths) {
                    12 -> "for the first year"
                    1 -> "for the first month"
                    else -> com.squeeze.app.i18n.tr("for the first {0} months").replace("{0}", "⁦${plan.introMonths}⁩")
                }
                monthly != null -> "⁦$monthly⁩ " + com.squeeze.app.i18n.tr("a month")
                plan.periodMonths == 1 -> "a month"
                else -> ""
            },
            color = Color(0xFFD3DDF2),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/**
 * The top of the Pro screen: the coach live on video, the user's own goal as the headline, and
 * a close button that is always in reach.
 */
@Composable
private fun ProHero(goalLine: String?, headline: String?, status: String?, onClose: () -> Unit, onTitleLongPress: () -> Unit) {
    // Shorter on a small phone, so the title stands clear of the button bar.
    val tall = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    Box(Modifier.fillMaxWidth().height((tall * 0.56f).dp.coerceIn(300.dp, 440.dp))) {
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
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0x8C07101F)),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = com.squeeze.app.i18n.tr("Close"), tint = Color.White)
            }
        }
        // A long press on the title opens the access code for Google Play's reviewers.
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .pointerInput(onTitleLongPress) { detectTapGestures(onLongPress = { onTitleLongPress() }) }
                .padding(horizontal = 22.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 30.dp, gold = true)
                Text("SQUEEZE PRO", color = Color(0xFFF5C55E), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                status ?: headline ?: "Your whole plan, coached",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                if (status == null) {
                    goalLine ?: "Training, meals and camera coaching, built on your body and your goal."
                } else {
                    "Everything below is open. Here is what each part does."
                },
                color = Color(0xFFB9D3FF),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Says plainly who the coach is: part of the app, on the phone. */
@Composable
private fun BuiltInCoachCard(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Color(0xFF0F2550))
            .border(1.dp, Color(0xFF2B4D8F), SqueezeShape.Panel).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Mic, size = 38.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("Your coach is built into Squeeze", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(
                "He talks to you out loud and watches your form through your camera. It all runs on your phone, any time you train.",
                color = Color(0xFFD3DDF2),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** One area of Pro: an icon, a name, a line under it, and what it does, point by point. */
private class ProArea(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val line: String,
    val chip: String,
    val items: List<Pair<String, String>>,
    val photos: List<Pair<Int, String>> = emptyList(),
)

private val PRO_AREAS = listOf(
    ProArea(
        com.squeeze.app.ui.components.LineIcons.Train, "Training", "A full week, planned and coached set by set", "Training",
        listOf(
            "A week built on your body" to "Your scan finds weak points, and the week trains them first. Gym, running, yoga or a mix, on the days you picked.",
            "Every set coached" to "The weight and reps for each set are ready. A rest timer, and the coach talks you through it every 10 seconds.",
            "Next weight, worked out" to "Each lift moves up when you earn it, and backs off when you need it.",
            "Every sport, its own plan" to "Gym, calisthenics, running, cycling, swimming, combat, team and racket sports, each coached the way that sport trains.",
            "Training log and recap" to "Every set saved, with a recap after each workout.",
        ),
    ),
    ProArea(
        com.squeeze.app.ui.components.LineIcons.Fuel, "Nutrition", "Every day's food, matched to your training", "Nutrition",
        listOf(
            "Calories for today" to "A target for training days and one for rest days, from your body fat, weight and goal.",
            "Protein, carbs and fat" to "Grams for each meal, timed before and after your training.",
            "Meals from foods you like" to "A week of meals built from your favourite foods. Add your own food any time.",
            "11 vitamins and minerals" to "Iron, calcium, vitamin D and more, with what to eat to fill a gap.",
            "Meal log and shopping list" to "Tick what you ate and see what is left. The week's list is ready for the shop.",
        ),
    ),
    ProArea(
        com.squeeze.app.ui.components.LineIcons.Camera, "Camera coach", "Your camera sees it, the coach says it", "Camera coach",
        listOf(
            "Live form coach" to "Squats, presses, pull ups, rows, curls, planks, burpees and more, plus any move in your plan. Prop your phone up and train: your camera counts every rep or times your hold, and the coach tells you out loud how to fix your form.",
            "Physique check" to "Pose in front of the camera for a live read of each muscle, with symmetry and posture.",
            "Video check" to "The coach leads you through ten poses and builds one report from your video.",
            "Machine scan" to "Point your camera at a gym machine to see how to set it up and use it.",
            "Stays on your phone" to "Your camera, photos and videos stay on your phone.",
        ),
        photos = listOf(
            com.squeeze.app.R.drawable.pose_m_front_double_biceps to "Form coach",
            com.squeeze.app.R.drawable.coach2_quarter to "Physique check",
            com.squeeze.app.R.drawable.coach2_back to "Video check",
        ),
    ),
    ProArea(
        com.squeeze.app.ui.components.LineIcons.Sun, "Daily coaching", "The coach checks in, so you keep going", "Daily",
        listOf(
            "Morning activation" to "Five minutes each morning to wake your body, led by voice, with a picture for each move.",
            "Today's tips on home" to "What to eat, how to train and what to fix today, from your own numbers.",
            "Coach reminders" to "When to train, when to eat and when to scan, at the times you choose.",
        ),
    ),
    ProArea(
        com.squeeze.app.ui.components.LineIcons.Insights, "Progress and safety", "See it working, keep it safe", "Progress",
        listOf(
            "Insights" to "How fast you are losing fat or adding muscle, and whether you are on pace for your date.",
            "Goal pace" to "Your target body fat and weight with a date, and how far you have come.",
            "Google Drive backup" to "Saved every day to your own Google Drive, ready on a new phone.",
        ),
    ),
)

/** Free and Pro side by side. The body scan stays free. */
private val FREE_VS_PRO = listOf(
    "Body scan and body fat" to true,
    "Weight and lean mass trend" to true,
    "Compare photos" to true,
    "Stopwatch and intervals" to true,
    "Training week and log" to false,
    "Meals and macros" to false,
    "Live form coach" to false,
    "Physique and video check" to false,
    "Morning activation" to false,
    "Full insights and goal pace" to false,
    "Google Drive backup" to false,
)

private val PRO_QUESTIONS = listOf(
    "Is the coach a real person?" to "No. The coach is built into Squeeze. He speaks through your phone and watches your form through your camera, any time you train. Nobody will call or message you.",
    "Do my photos or videos leave my phone?" to "Scans, photos and videos stay on your phone. Only two things can leave it, each only if you turn it on: the backup of your numbers to your own Google Drive, and anonymous usage stats to Google Firebase.",
    "What stays free?" to "The body scan, your body fat, weight and lean mass trend, compare photos and the stopwatch.",
    "How do I cancel?" to "In Google Play under Subscriptions, or in You under Pro account and billing. Pro stays on until the end of the period you paid for.",
)

/**
 * Everything Pro does, area by area, then free against Pro and the common questions. The chips
 * at the top scroll the page to each area.
 */
@Composable
private fun ProDetails(scroll: androidx.compose.foundation.ScrollState) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val spots = remember { mutableMapOf<Int, androidx.compose.ui.layout.LayoutCoordinates>() }
    val soft = Color(0xFFD3DDF2)
    val line = Color(0xFF22345A)
    val chips = PRO_AREAS.map { it.chip } + "Free vs Pro"
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(chips.size) { i ->
            Text(
                chips[i],
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(SqueezeShape.Pill).border(1.dp, line, SqueezeShape.Pill)
                    .clickable {
                        val at = spots[i] ?: return@clickable
                        val top = with(density) { 24.dp.toPx() }
                        val target = (scroll.value + at.positionInRoot().y - top).toInt().coerceAtLeast(0)
                        scope.launch { scroll.animateScrollTo(target) }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
    PRO_AREAS.forEachIndexed { i, area ->
        Column(
            Modifier.fillMaxWidth().entrance(2 + i)
                .onGloballyPositioned { spots[i] = it },
        ) {
            Row(Modifier.padding(top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                com.squeeze.app.ui.components.PremiumIcon(area.icon, size = 44.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(area.title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    Text(area.line, color = Color(0xFF93A6C8), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (area.photos.isNotEmpty()) {
                Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    area.photos.forEach { (photo, name) ->
                        Box(Modifier.weight(1f).height(150.dp).clip(SqueezeShape.Tile).border(1.dp, line, SqueezeShape.Tile)) {
                            androidx.compose.foundation.Image(
                                androidx.compose.ui.res.painterResource(photo),
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xC7000000))))
                            Text(name, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
                        }
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Color(0xFF0E1A33)).border(1.dp, line, SqueezeShape.Card),
            ) {
                area.items.forEachIndexed { n, (title, detail) ->
                    if (n > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1A2A4A)))
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
                        Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(Color(0xFF36A0FF)))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text(detail, color = soft, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().onGloballyPositioned { spots[PRO_AREAS.size] = it }) {
        Row(Modifier.padding(top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Check, size = 44.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Free vs Pro", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Text("The body scan stays free", color = Color(0xFF93A6C8), style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Color(0xFF0E1A33)).border(1.dp, line, SqueezeShape.Card).padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Row(Modifier.padding(vertical = 8.dp)) {
                Spacer(Modifier.weight(1f))
                Text("Free", color = Color(0xFF93A6C8), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
                Text("Pro", color = Color(0xFFF5C55E), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
            }
            FREE_VS_PRO.forEach { (name, free) ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1A2A4A)))
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                        if (free) {
                            Icon(com.squeeze.app.ui.components.LineIcons.Check, contentDescription = com.squeeze.app.i18n.tr("Free"), tint = Color(0xFF36A0FF), modifier = Modifier.size(18.dp))
                        } else {
                            Box(Modifier.width(10.dp).height(2.dp).background(Color(0xFF4B5D80)))
                        }
                    }
                    Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                        Icon(com.squeeze.app.ui.components.LineIcons.Check, contentDescription = com.squeeze.app.i18n.tr("Pro"), tint = Color(0xFFF5C55E), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    Text("Questions", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp))
    PRO_QUESTIONS.forEachIndexed { i, (question, answer) ->
        var open by rememberSaveable { mutableStateOf(i == 0) }
        Column(
            Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Color(0xFF0E1A33)).border(1.dp, line, SqueezeShape.Tile)
                .clickable { open = !open }.padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(question, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                androidx.compose.material3.Text(if (open) "−" else "+", color = Color(0xFF36A0FF), fontSize = 20.sp)
            }
            if (open) Text(answer, color = soft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/**
 * How the free trial runs, step by step, for the trial Play really offers. Only shown when
 * [trialDays] is above 0. The reminder day matches the one notify.Reminders books.
 */
@Composable
private fun TrialTimeline(trialDays: Int, modifier: Modifier = Modifier) {
    fun day(n: Int) = com.squeeze.app.i18n.tr("Day {0}").replace("{0}", "⁦$n⁩")
    BrandCard(modifier.fillMaxWidth()) {
        Text("HOW THE TRIAL WORKS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = labelBlue())
        val remindOn = if (trialDays >= 2) day((trialDays - 2).coerceAtLeast(1)) else com.squeeze.app.i18n.tr("Before it ends")
        val steps = listOf(
            Triple(com.squeeze.app.ui.components.LineIcons.Check, "Today", "Everything unlocked"),
            Triple(com.squeeze.app.ui.components.LineIcons.Bell, remindOn, "We'll remind you. Cancel in Google Play before the trial ends and pay nothing."),
            Triple(com.squeeze.app.ui.components.LineIcons.Crown, day(trialDays), "Billing starts"),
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
