package com.squeeze.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryPurchasesAsync
import com.squeeze.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One way to pay for Pro, as Play describes it.
 *
 * @param price the recurring price after any trial, formatted by Play in the user's currency
 * @param trialDays length of the free trial this user is eligible for; 0 when none (Play only
 *   returns the trial offer to people who have not had one)
 */
data class PlanOption(
    val basePlanId: String,
    val price: String,
    val priceMicros: Long,
    val periodMonths: Int,
    val trialDays: Int,
    val offerToken: String,
    /** A discounted intro price for new subscribers, formatted by Play; null when none. */
    val introPrice: String? = null,
    val introMicros: Long = 0,
    /** How many months the intro price lasts, across all its billing cycles. */
    val introMonths: Int = 0,
    /** ISO 4217 code of [price], such as "EGP", for formatting other amounts in it. */
    val priceCurrencyCode: String = "",
    /**
     * True when the offer is tagged as a limited time sale in Play (a tag containing "limited"
     * or "sale"), so its intro price is labelled that way. Both prices still come from Play.
     */
    val limitedTime: Boolean = false,
    /** The code that opened this offer, in lower case; null for a plan anyone sees. */
    val code: String? = null,
)

/** What a purchase or a restore came to, for a short line on the Pro screen. */
enum class BillingMessage {
    CHECKING, RESTORED, NOTHING_FOUND, PENDING, ERROR,

    /** This build cannot check purchases (no Play key in a release build), so it does not sell. */
    UNAVAILABLE,

    /** Play reported a purchase whose signature did not check out; it is left for Play to refund. */
    UNVERIFIED,
}

/** Lets composables outside a Hilt ViewModel read the plans, for the trial wording. */
@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface BillingEntryPoint {
    fun billing(): BillingManager
}

/**
 * Drives Google Play Billing without a backend.
 *
 * The Play Billing Library talks to the Play Store app over binder IPC, so no server of ours
 * is involved. Entitlement is reconciled from [BillingClient.queryPurchasesAsync], which
 * reads the Play Store's own cache: an active subscription (including one in its free trial
 * or grace period) is returned, a cancelled one stops being returned when it lapses.
 *
 * Purchases are verified locally by [PurchaseVerifier]; see that class for the honest
 * account of what local verification can and cannot guarantee.
 */
@Singleton
class BillingManager @Inject constructor(
    private val context: Context,
    private val entitlements: Entitlements,
    private val scope: CoroutineScope,
) : PurchasesUpdatedListener {

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            com.android.billingclient.api.PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build(),
        )
        // Billing 8: a call made after the Play Store connection dropped reconnects by itself.
        .enableAutoServiceReconnection()
        .build()

    private val connectLock = Mutex()
    private val reconcileLock = Mutex()
    private var details: ProductDetails? = null

    /** Trial length of the plan whose purchase sheet is open, so its end can be recorded. */
    private var pendingTrialDays = 0

    /** The plan whose purchase sheet is open, so the trial reminder can name its price. */
    private var pendingPlan: PlanOption? = null

    private val _plans = MutableStateFlow<List<PlanOption>>(emptyList())

    /** The plans on offer, once Play has answered; empty before that or when offline. */
    val plans: StateFlow<List<PlanOption>> = _plans.asStateFlow()

    private val _message = MutableStateFlow<BillingMessage?>(null)

    /** The outcome of the last purchase or restore, until the Pro screen clears it. */
    val message: StateFlow<BillingMessage?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    /**
     * True when this is a release build without the Play public key. Such a build cannot tell a
     * real purchase from a forged one, so it does not sell at all: the purchase sheet is not
     * opened and nothing is acknowledged, so no buyer is charged for Pro they cannot get.
     */
    val salesBlocked: Boolean
        get() = !BuildConfig.DEBUG && !PurchaseVerifier.isConfigured(BuildConfig.PLAY_PUBLIC_KEY)

    /** Connects, reconciles entitlement and loads the plans. Safe to call repeatedly. */
    fun start() {
        scope.launch {
            if (connect()) {
                reconcile()
                loadPlans()
            }
        }
    }

    /** "Restore purchase": reconciles with Play and says what it found. */
    fun restore() {
        _message.value = BillingMessage.CHECKING
        scope.launch {
            val outcome = if (connect()) reconcile() else Reconcile.FAILED
            _message.value = when (outcome) {
                Reconcile.PRO -> BillingMessage.RESTORED
                Reconcile.PENDING -> BillingMessage.PENDING
                Reconcile.NONE -> BillingMessage.NOTHING_FOUND
                Reconcile.UNVERIFIED -> if (salesBlocked) BillingMessage.UNAVAILABLE else BillingMessage.UNVERIFIED
                Reconcile.FAILED -> BillingMessage.ERROR
            }
            if (outcome != Reconcile.FAILED && _plans.value.isEmpty()) loadPlans()
        }
    }

    /** Connects to the Play Store; true once connected. */
    private suspend fun connect(): Boolean = connectLock.withLock {
        if (client.isReady) return@withLock true
        suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    // Auto reconnection brings it back on the next call; the cached
                    // entitlement stays valid meanwhile.
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    /** What a reconcile found. Only [FAILED] leaves the cached entitlement untouched. */
    enum class Reconcile { PRO, PENDING, NONE, UNVERIFIED, FAILED }

    /**
     * Reads every owned product and subscription and updates [Entitlements].
     *
     * The entitlement is written only when both queries answer OK. A Play error keeps the
     * cached state, so a paying user does not lose Pro to a bad connection.
     */
    suspend fun reconcile(): Reconcile = reconcileLock.withLock {
        if (!client.isReady) return@withLock Reconcile.FAILED

        val owned = mutableListOf<Purchase>()
        for (type in listOf(BillingClient.ProductType.SUBS, BillingClient.ProductType.INAPP)) {
            val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build())
            if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                return@withLock Reconcile.FAILED
            }
            owned += result.purchasesList
        }

        var plan: String? = null
        var pending = false
        var unverified = false
        var autoRenewing = true
        for (purchase in owned) {
            val ours = Products.PRO_SUBSCRIPTION in purchase.products || Products.PRO_LIFETIME in purchase.products
            when (purchase.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    // Only a purchase whose signature checks out is acknowledged and unlocks Pro.
                    // One that does not (a release built without the Play key, or a wrong key)
                    // is left unacknowledged, so Play refunds it within 3 days: a buyer is never
                    // charged for Pro this build cannot give them.
                    if (purchase.isVerified()) {
                        acknowledgeIfNeeded(purchase)
                        if (ours) {
                            if (Products.PRO_LIFETIME in purchase.products) {
                                plan = Products.PRO_LIFETIME
                            } else {
                                plan = plan ?: Products.PRO_SUBSCRIPTION
                                autoRenewing = purchase.isAutoRenewing
                            }
                        }
                    } else if (ours) {
                        unverified = true
                    }
                }
                Purchase.PurchaseState.PENDING -> if (ours) pending = true
                else -> Unit
            }
        }
        entitlements.update(pro = plan != null, plan = plan, autoRenewing = plan != Products.PRO_SUBSCRIPTION || autoRenewing)
        when {
            plan != null -> Reconcile.PRO
            pending -> Reconcile.PENDING
            unverified -> Reconcile.UNVERIFIED
            else -> Reconcile.NONE
        }
    }

    /** Fetches the subscription's plans and trial offers from Play. */
    suspend fun loadPlans() {
        if (!client.isReady) return
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(Products.PRO_SUBSCRIPTION)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val found = queryProductDetails(
            QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build(),
        ).firstOrNull() ?: return
        details = found
        _plans.value = found.subscriptionOfferDetails.orEmpty()
            .groupBy { it.basePlanId }
            .mapNotNull { (basePlan, offers) ->
                // Play only returns offers this user is eligible for. Prefer the one with the
                // most for them: a free trial and an intro price, then either, then the base plan.
                fun score(o: ProductDetails.SubscriptionOfferDetails): Int {
                    val ph = o.pricingPhases.pricingPhaseList
                    val base = ph.last().priceAmountMicros
                    val free = ph.any { it.priceAmountMicros == 0L }
                    val intro = ph.dropLast(1).any { it.priceAmountMicros in 1 until base }
                    return (if (free) 2 else 0) + (if (intro) 1 else 0)
                }
                // Offers tagged for win-back, retention or upgrade are for the screens made for
                // them, so they never become the default. Other tags (Play also copies the base
                // plan's own tags onto its offers) do not hide an offer. The base plan has no
                // offer id.
                val open = offers.filter { o ->
                    o.offerId == null || o.offerTags.none { tag -> SPECIAL_TAGS.any { tag.contains(it, ignoreCase = true) } }
                }
                if (open.isEmpty()) return@mapNotNull null
                val chosen = open.maxByOrNull { score(it) * 10 + if (it.offerId == null) 0 else 1 } ?: open.first()
                option(basePlan, chosen)
            }
            .sortedByDescending { it.periodMonths }
    }

    /** [chosen] as the app shows it. [code] is the code it was opened with. */
    private fun option(basePlan: String, chosen: ProductDetails.SubscriptionOfferDetails, code: String? = null): PlanOption {
        val phases = chosen.pricingPhases.pricingPhaseList
        val recurring = phases.last()
        val trial = phases.firstOrNull { it.priceAmountMicros == 0L }
        val intro = phases.dropLast(1).firstOrNull { it.priceAmountMicros in 1 until recurring.priceAmountMicros }
        return PlanOption(
            basePlanId = basePlan,
            code = code,
            price = recurring.formattedPrice,
            priceMicros = recurring.priceAmountMicros,
            periodMonths = months(recurring.billingPeriod),
            trialDays = trial?.let { days(it.billingPeriod) } ?: 0,
            offerToken = chosen.offerToken,
            introPrice = intro?.formattedPrice,
            introMicros = intro?.priceAmountMicros ?: 0,
            introMonths = intro?.let { months(it.billingPeriod) * it.billingCycleCount.coerceAtLeast(1) } ?: 0,
            priceCurrencyCode = recurring.priceCurrencyCode,
            limitedTime = intro != null && chosen.offerTags.any { it.contains("limited", true) || it.contains("sale", true) },
        )
    }

    /** What typing a code came to. */
    sealed interface CodeOffer {
        data class Found(val plan: PlanOption) : CodeOffer
        data object Used : CodeOffer
        data object None : CodeOffer
    }

    /**
     * The offer [code] opens: one with developer determined eligibility in Play Console, tagged
     * [CODE_TAG] and the code in lower case ("winback-squeeze" for SQUEEZE). Play has no
     * "Redeem code" on every account, and this needs none: the offer's free time is already on
     * the purchase sheet. The plan with [basePlanId] first, when the code works on both.
     *
     * The tag starts as it does because versions before this one hide "winback" offers from the
     * plans; with any other tag they would give the offer to everyone.
     */
    fun codeOffer(code: String, basePlanId: String?): CodeOffer {
        val clean = code.filter(Char::isLetterOrDigit).lowercase()
        if (clean.isEmpty()) return CodeOffer.None
        val offers = details?.subscriptionOfferDetails.orEmpty()
            .filter { o -> o.offerId != null && o.offerTags.any { it.equals(CODE_TAG + clean, ignoreCase = true) } }
        val offer = offers.firstOrNull { it.basePlanId == basePlanId } ?: offers.firstOrNull() ?: return CodeOffer.None
        if (clean in codePrefs.getStringSet(KEY_CODES, emptySet()).orEmpty()) return CodeOffer.Used
        return CodeOffer.Found(option(offer.basePlanId, offer, clean))
    }

    /** Codes this phone has bought with: each works once. */
    private val codePrefs by lazy { context.getSharedPreferences("codes", Context.MODE_PRIVATE) }

    private fun codeUsed(code: String) {
        codePrefs.edit().putStringSet(KEY_CODES, codePrefs.getStringSet(KEY_CODES, emptySet()).orEmpty() + code).apply()
    }

    /**
     * Billing Library 8 answers with a QueryProductDetailsResult (found and unfetched products)
     * rather than a bare list, so this wraps the callback directly instead of the KTX helper.
     */
    private suspend fun queryProductDetails(params: QueryProductDetailsParams): List<ProductDetails> =
        suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { result, details ->
                val ok = result.responseCode == BillingClient.BillingResponseCode.OK
                if (cont.isActive) cont.resume(if (ok) details.productDetailsList else emptyList())
            }
        }

    /** Opens Google Play's purchase sheet for [plan]. */
    fun subscribe(activity: Activity, plan: PlanOption) {
        if (salesBlocked) {
            _message.value = BillingMessage.UNAVAILABLE
            return
        }
        val product = details
        if (product == null) {
            _message.value = BillingMessage.ERROR
            start()
            return
        }
        _message.value = null
        pendingTrialDays = plan.trialDays
        pendingPlan = plan
        val result = client.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(product)
                            .setOfferToken(plan.offerToken)
                            .build(),
                    ),
                )
                .build(),
        )
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> note(com.squeeze.app.data.settings.UsageStats.Event.CHECKOUT_OPENED, plan)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> recover()
            BillingClient.BillingResponseCode.USER_CANCELED -> pendingTrialDays = 0
            else -> {
                pendingTrialDays = 0
                _message.value = BillingMessage.ERROR
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val plan = pendingPlan
                val bought = purchases
                    ?.firstOrNull { Products.PRO_SUBSCRIPTION in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
                if (bought != null) {
                    entitlements.trialStarted(
                        purchaseTimeMs = bought.purchaseTime,
                        days = pendingTrialDays,
                        price = plan?.price,
                        periodMonths = plan?.periodMonths ?: 0,
                        introPrice = plan?.introPrice,
                        introMonths = plan?.introMonths ?: 0,
                    )
                    plan?.let { entitlements.basePlanBought(it.basePlanId) }
                    plan?.code?.let(::codeUsed)
                    // Kept while the payment is pending, so a trial that settles later still
                    // gets its reminder; cleared once the purchase has gone through.
                    pendingTrialDays = 0
                    pendingPlan = null
                }
                scope.launch {
                    val outcome = reconcile()
                    if (bought != null && outcome == Reconcile.PRO) note(com.squeeze.app.data.settings.UsageStats.Event.PRO_STARTED, plan)
                    _message.value = when (outcome) {
                        Reconcile.PRO -> null
                        Reconcile.PENDING -> BillingMessage.PENDING
                        Reconcile.UNVERIFIED -> if (salesBlocked) BillingMessage.UNAVAILABLE else BillingMessage.UNVERIFIED
                        Reconcile.NONE, Reconcile.FAILED -> BillingMessage.ERROR
                    }
                }
            }
            // Play says it is already bought: the entitlement here was lost, so read it again.
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> recover()
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                pendingTrialDays = 0
                note(com.squeeze.app.data.settings.UsageStats.Event.CHECKOUT_CANCELLED, pendingPlan)
            }
            else -> {
                pendingTrialDays = 0
                _message.value = BillingMessage.ERROR
            }
        }
    }

    /** For the optional usage stats: which plan and whether it starts free, never the price. */
    private fun note(event: com.squeeze.app.data.settings.UsageStats.Event, plan: PlanOption?) =
        com.squeeze.app.data.settings.UsageStats.event(
            context,
            event,
            "plan" to (plan?.basePlanId ?: "unknown"),
            "trial" to if ((plan?.trialDays ?: 0) > 0) "yes" else "no",
        )

    /** Reconciles after Play reports the item as already owned. */
    private fun recover() {
        pendingTrialDays = 0
        scope.launch {
            val outcome = if (connect()) reconcile() else Reconcile.FAILED
            _message.value = when (outcome) {
                Reconcile.PRO -> BillingMessage.RESTORED
                Reconcile.PENDING -> BillingMessage.PENDING
                Reconcile.UNVERIFIED -> if (salesBlocked) BillingMessage.UNAVAILABLE else BillingMessage.UNVERIFIED
                Reconcile.NONE, Reconcile.FAILED -> BillingMessage.ERROR
            }
        }
    }

    /**
     * A purchase unlocks Pro only when its signature checks out. A release build without a
     * Play key fails closed; a debug build, which Play cannot sell to, trusts Play's answer.
     */
    private fun Purchase.isVerified(): Boolean {
        if (!PurchaseVerifier.isConfigured(BuildConfig.PLAY_PUBLIC_KEY)) return BuildConfig.DEBUG
        return PurchaseVerifier.verify(BuildConfig.PLAY_PUBLIC_KEY, originalJson, signature)
    }

    /** Play refunds a purchase or first subscription payment not acknowledged in 3 days. */
    private suspend fun acknowledgeIfNeeded(purchase: Purchase) {
        if (purchase.isAcknowledged) return
        client.acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build(),
        )
    }

    private companion object {
        /** Offer tags that mark an offer for its own screen, never the default. */
        val SPECIAL_TAGS = listOf("winback", "win-back", "win_back", "retention", "upgrade")

        const val CODE_TAG = "winback-"
        const val KEY_CODES = "used"

        /** ISO 8601 periods as Play sends them: P1M, P1Y, P1W, P7D. */
        fun months(period: String): Int = when {
            period.endsWith("Y") -> 12 * (period.filter(Char::isDigit).toIntOrNull() ?: 1)
            period.endsWith("M") -> period.filter(Char::isDigit).toIntOrNull() ?: 1
            else -> 0
        }

        fun days(period: String): Int {
            val n = period.filter(Char::isDigit).toIntOrNull() ?: 0
            return when {
                period.endsWith("W") -> n * 7
                period.endsWith("D") -> n
                period.endsWith("M") -> n * 30
                else -> 0
            }
        }
    }
}
