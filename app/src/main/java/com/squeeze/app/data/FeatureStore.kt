package com.squeeze.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.squeeze.core.brain.Feature
import com.squeeze.core.brain.FeatureGuide
import com.squeeze.core.brain.FeatureUse
import com.squeeze.core.pro.ProFeature
import com.squeeze.core.pro.ProPitch
import com.squeeze.core.pro.SellMoment
import java.time.LocalDate

/**
 * Which parts of the app this user has opened, tried behind a lock or put away. Screen names,
 * counts and dates only, kept on the phone: it decides what to recommend and when to be quiet.
 */
object FeatureStore {
    private const val PREFS = "squeeze_features"
    private const val WANTED_FOR_MS = 24 * 60 * 60_000L

    /** Goes up on every change, so a card reading this store redraws. */
    private val version = mutableIntStateOf(0)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toEpochDay()
    private fun day(p: android.content.SharedPreferences, key: String): Long? = p.getLong(key, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }

    /** A screen was opened. Behind a lock it counts as wanted, not as used. */
    fun noteRoute(context: Context, route: String?, pro: Boolean) {
        if (route == null) return
        val p = prefs(context)
        val locked = !pro && ProFeature.of(route) != null
        val edit = p.edit()
        if (locked) {
            edit.putInt("tried_$route", p.getInt("tried_$route", 0) + 1).putString("wanted", route).putLong("wanted_at", System.currentTimeMillis())
        } else {
            edit.putInt("opened_$route", p.getInt("opened_$route", 0) + 1).putLong("last_$route", today()).putInt("shown_$route", 0).remove("rest_$route")
        }
        edit.apply()
        version.intValue++
    }

    // ── Recommendations ──────────────────────────────────────────────────────────────────

    fun uses(context: Context): Map<Feature, FeatureUse> {
        version.intValue
        val p = prefs(context)
        return Feature.entries.associateWith { f ->
            FeatureUse(p.getInt("opened_${f.route}", 0), day(p, "last_${f.route}"), p.getInt("shown_${f.route}", 0), day(p, "rest_${f.route}"))
        }
    }

    /** [features] were on screen today. Seen on enough days without a tap, one rests for a while. */
    fun noteShown(context: Context, features: List<Feature>) {
        val p = prefs(context)
        val edit = p.edit()
        for (f in features) {
            if (day(p, "seen_${f.route}") == today()) continue
            val n = p.getInt("shown_${f.route}", 0) + 1
            edit.putLong("seen_${f.route}", today())
            if (n >= FeatureGuide.SHOWN_ENOUGH) {
                // No redraw is asked for here: it does not vanish from under a finger.
                edit.putInt("shown_${f.route}", 0).putLong("rest_${f.route}", today() + FeatureGuide.REST_DAYS)
            } else {
                edit.putInt("shown_${f.route}", n)
            }
        }
        edit.apply()
    }

    fun putAway(context: Context, f: Feature) {
        prefs(context).edit().putInt("shown_${f.route}", 0).putLong("rest_${f.route}", today() + FeatureGuide.PUT_AWAY_DAYS).apply()
        version.intValue++
    }

    // ── What a free user wanted ──────────────────────────────────────────────────────────

    fun tried(context: Context): Map<ProFeature, Int> {
        version.intValue
        val p = prefs(context)
        return ProFeature.entries.associateWith { p.getInt("tried_${it.route}", 0) }.filterValues { it > 0 }
    }

    /** The locked screen opened last, while it is fresh enough to be what they came for. */
    fun wanted(context: Context): ProFeature? {
        version.intValue
        val p = prefs(context)
        if (System.currentTimeMillis() - p.getLong("wanted_at", 0L) > WANTED_FOR_MS) return null
        return ProFeature.of(p.getString("wanted", null))
    }

    /** Pro screens a member has opened. */
    fun used(context: Context): Set<ProFeature> {
        version.intValue
        val p = prefs(context)
        return ProFeature.entries.filter { p.getInt("opened_${it.route}", 0) > 0 }.toSet()
    }

    fun opened(context: Context, route: String): Boolean = prefs(context).getInt("opened_$route", 0) > 0

    // ── When to offer Pro ────────────────────────────────────────────────────────────────

    /** @param seenBefore the offer was shown by a version that did not keep dates */
    fun mayOffer(context: Context, moment: SellMoment, teen: Boolean, seenBefore: Boolean): Boolean {
        val p = prefs(context)
        if (seenBefore && p.getInt("offers", 0) == 0) {
            // Counted from today, so an update does not bring a second offer at once.
            p.edit().putInt("offers", 1).putLong("offer_day", today()).apply()
            return false
        }
        return ProPitch.mayOffer(moment, p.getInt("offers", 0), day(p, "offer_day"), today(), teen)
    }

    fun noteOffer(context: Context) {
        val p = prefs(context)
        p.edit().putInt("offers", p.getInt("offers", 0) + 1).putLong("offer_day", today()).apply()
    }

    fun mayShowCard(context: Context): Boolean {
        version.intValue
        val p = prefs(context)
        return ProPitch.mayShowCard(p.getInt("card_closed", 0), day(p, "card_day"), today())
    }

    fun closeCard(context: Context) {
        val p = prefs(context)
        p.edit().putInt("card_closed", p.getInt("card_closed", 0) + 1).putLong("card_day", today()).apply()
        version.intValue++
    }
}

/**
 * What a link asked to have ready, until the screen it opened takes it. Only ever filled in for
 * the user to look at; see [com.squeeze.core.link.AppLink].
 */
object LinkInbox {
    var food by mutableStateOf<String?>(null)
    var question by mutableStateOf<String?>(null)
}
