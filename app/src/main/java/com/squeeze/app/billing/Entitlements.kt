package com.squeeze.app.billing

import android.content.Context
import com.squeeze.app.BuildConfig
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Products this app sells. */
object Products {
    /**
     * Squeeze Pro, the subscription. Configured in Play Console with two auto-renewing base
     * plans, [MONTHLY] and [YEARLY], each carrying a 7-day free-trial offer for new
     * subscribers. Prices come from Play at run time, never from this code.
     */
    const val PRO_SUBSCRIPTION = "squeeze_pro"
    const val MONTHLY = "monthly"
    const val YEARLY = "yearly"

    /** Earlier one-time product: still honoured for anyone who bought it. */
    const val PRO_LIFETIME = "squeeze_pro_lifetime"

    /** Pro unlocked with the access code given to Google Play's app reviewers. */
    const val REVIEW_ACCESS = "review_access"
}

/**
 * The access code for Google Play's app reviewers, who cannot buy or start a free trial.
 *
 * Only the SHA-256 of the code is in this public repository; the code itself is given to
 * Play in the App access declaration. It is 16 random characters (80 bits), so it cannot be
 * guessed from the hash. Like the entitlement cache, it guards a sale, not anyone's data.
 */
object ReviewAccess {
    private const val CODE_SHA256 = "4ac2650ab8f0880a9e6219ff296f416c90d4a4b50cbd4d97228e2c413f4f0f29"

    /** Spaces, dashes and case are ignored, so the code can be typed however it was copied. */
    fun matches(code: String): Boolean {
        val normalised = code.uppercase().filter(Char::isLetterOrDigit)
        val digest = MessageDigest.getInstance("SHA-256").digest(normalised.toByteArray())
        return digest.joinToString("") { "%02x".format(it) } == CODE_SHA256
    }
}

/**
 * Whether this user has Pro.
 *
 * Cached in plain preferences on purpose. The threat here is piracy, not disclosure:
 * nothing sensitive is behind this gate, and a user who patches their entitlement has
 * cost a sale, not compromised anyone's data.
 *
 * The cache exists so the app starts instantly and works offline; [BillingManager]
 * reconciles it against the Play Store whenever it can reach it.
 *
 * Debug builds are always Pro: they are not installed from Play, so Play Billing cannot sell
 * them anything, and every feature must stay testable. The paywall still opens from You.
 */
@Singleton
class Entitlements @Inject constructor(
    context: Context,
) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(load())
    val state: StateFlow<EntitlementState> = _state.asStateFlow()

    /** Called by [BillingManager] after reconciling with the Play Store. */
    fun update(pro: Boolean, plan: String?, autoRenewing: Boolean = true) {
        val edit = prefs.edit().putBoolean(KEY_PRO, pro).putString(KEY_PLAN, plan)
            .putBoolean(KEY_AUTO_RENEWING, autoRenewing)
        // A lapsed subscription takes its trial with it, so a later one starts clean.
        if (!pro) {
            edit.remove(KEY_TRIAL_ENDS).remove(KEY_TRIAL_DAYS).remove(KEY_TRIAL_PRICE).remove(KEY_TRIAL_PERIOD)
                .remove(KEY_TRIAL_INTRO_PRICE).remove(KEY_TRIAL_INTRO_MONTHS)
                .remove(KEY_BASE_PLAN)
        }
        edit.apply()
        _state.value = load()
    }

    /**
     * Remembers which base plan ([Products.MONTHLY] or [Products.YEARLY]) was bought in this app,
     * so the member card can name it. Play's purchase does not say, so a restore shows plain Pro.
     */
    fun basePlanBought(basePlanId: String) {
        prefs.edit().putString(KEY_BASE_PLAN, basePlanId).apply()
        _state.value = load()
    }

    /**
     * Records the end of a free trial bought through this app, from the purchase time Play
     * reports. Play does not say which offer a purchase used, so this is only ever set by the
     * purchase flow that started the trial; a restore on a new phone shows plain Pro.
     *
     * @param price the recurring price, as Play formatted it, for the reminder
     * @param periodMonths how often [price] is charged: 12 for a year, 1 for a month
     * @param introPrice the lower price charged first when the trial ends; null when none
     * @param introMonths how many months [introPrice] lasts
     */
    fun trialStarted(
        purchaseTimeMs: Long,
        days: Int,
        price: String? = null,
        periodMonths: Int = 0,
        introPrice: String? = null,
        introMonths: Int = 0,
    ) {
        if (days <= 0) return
        prefs.edit()
            .putLong(KEY_TRIAL_ENDS, purchaseTimeMs + days * DAY_MS)
            .putInt(KEY_TRIAL_DAYS, days)
            .putString(KEY_TRIAL_PRICE, price)
            .putInt(KEY_TRIAL_PERIOD, periodMonths)
            .putString(KEY_TRIAL_INTRO_PRICE, introPrice)
            .putInt(KEY_TRIAL_INTRO_MONTHS, introMonths)
            .commit()
        _state.value = load()
        // Books the reminder two days before the trial ends.
        runCatching { com.squeeze.app.notify.Reminders.schedule(appContext) }
    }

    /** Unlocks Pro on this device when [code] is the reviewer access code. */
    fun redeem(code: String): Boolean {
        if (!ReviewAccess.matches(code)) return false
        prefs.edit().putBoolean(KEY_REVIEW, true).apply()
        _state.value = load()
        return true
    }

    private fun load(): EntitlementState {
        val paid = prefs.getBoolean(KEY_PRO, false)
        val review = prefs.getBoolean(KEY_REVIEW, false)
        // A test build can be told to act as a free user, to see the screens a free user sees. In a
        // release build DEBUG is false and none of this exists.
        val unlocked = BuildConfig.DEBUG && !prefs.getBoolean(KEY_ACT_FREE, false)
        return EntitlementState(
            pro = paid || review || unlocked || !BuildConfig.PRO_ON_SALE,
            plan = if (paid) prefs.getString(KEY_PLAN, null) else if (review) Products.REVIEW_ACCESS else null,
            debugUnlocked = unlocked && !paid && !review,
            onSale = BuildConfig.PRO_ON_SALE,
            trialDaysLeft = if (paid) trialDaysLeft() else null,
            basePlan = if (paid) prefs.getString(KEY_BASE_PLAN, null) else null,
            autoRenewing = !paid || prefs.getBoolean(KEY_AUTO_RENEWING, true),
        )
    }

    /** Whole days left in the trial, 0 on its last day; null when there is no trial running. */
    private fun trialDaysLeft(): Int? {
        val ends = prefs.getLong(KEY_TRIAL_ENDS, 0L)
        val left = ends - System.currentTimeMillis()
        return if (ends == 0L || left <= 0) null else (left / DAY_MS).toInt()
    }

    private companion object {
        const val PREFS = "squeeze_entitlements"
        const val KEY_ACT_FREE = "act_free"
        const val KEY_PRO = "pro"
        const val KEY_PLAN = "plan"
        const val KEY_REVIEW = "review_access"
        // Read by notify.Reminders by these names, for the trial reminder.
        const val KEY_TRIAL_ENDS = "trial_ends_at"
        const val KEY_TRIAL_DAYS = "trial_days"
        const val KEY_TRIAL_PRICE = "trial_price"
        const val KEY_TRIAL_PERIOD = "trial_period_months"
        const val KEY_TRIAL_INTRO_PRICE = "trial_intro_price"
        const val KEY_TRIAL_INTRO_MONTHS = "trial_intro_months"
        const val KEY_BASE_PLAN = "base_plan"
        // Also read by notify.Reminders: false once a subscription was cancelled and is running out.
        const val KEY_AUTO_RENEWING = "auto_renewing"
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}

/**
 * @param plan [Products.PRO_SUBSCRIPTION], [Products.PRO_LIFETIME] or [Products.REVIEW_ACCESS];
 *   null when not Pro
 * @param debugUnlocked Pro only because this is a debug build
 * @param onSale whether Pro is sold yet; while false every feature is free and nothing
 *   about Pro is shown
 * @param trialDaysLeft days left in a free trial started in this app, 0 on the last day;
 *   null when no trial is running
 * @param basePlan [Products.MONTHLY] or [Products.YEARLY] when bought in this app; null otherwise
 * @param autoRenewing false when a paid subscription was cancelled and runs out at the period end
 */
data class EntitlementState(
    val pro: Boolean = false,
    val plan: String? = null,
    val debugUnlocked: Boolean = false,
    val onSale: Boolean = true,
    val trialDaysLeft: Int? = null,
    val basePlan: String? = null,
    val autoRenewing: Boolean = true,
)
