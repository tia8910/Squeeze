package com.squeeze.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import com.squeeze.app.R

/** A recorded gym sound, for one kind of moment. */
enum class GymSound(val res: Int) {
    /** A workout starts: chalked hands clap. */
    CHALK(R.raw.sfx_chalk),

    /** Straight after the chalk, and when the stopwatch starts: the coach's whistle. */
    WHISTLE(R.raw.sfx_whistle),

    /** A set is logged: plates clank onto the bar. */
    PLATE(R.raw.sfx_plate),

    /** An exercise is added to the session: a dumbbell back on the rack. */
    DUMBBELL(R.raw.sfx_dumbbell),

    /** Rest is over, or an interval round changes: one ring of the boxing bell. */
    BELL(R.raw.sfx_bell),

    /** The intervals are done, or the plan is ready: the bell, three times. */
    BELL_THREE(R.raw.sfx_bell3),

    /** A new best, a record, an award: the gym cheers. */
    CHEER(R.raw.sfx_cheer),

    /** The workout is finished: the kettlebell goes down. */
    KETTLEBELL(R.raw.sfx_kettlebell),

    /** A meal is ticked: a shake in the shaker bottle. */
    SHAKER(R.raw.sfx_shaker),

    /** A body reading is ready: a strong heartbeat. */
    HEARTBEAT(R.raw.sfx_heartbeat),

    /** A countdown starts: the gym interval timer. */
    TIMER(R.raw.sfx_timer),

    /** The last three seconds of a rest: three heartbeats, ending on the bell. */
    COUNTDOWN(R.raw.sfx_countdown),

    /** Water is logged: a pour into a glass. */
    POUR(R.raw.sfx_pour),

    /** A new award to see: medals clink. */
    MEDAL(R.raw.sfx_medal),

    /** A scan photo is taken: the shutter. */
    SHUTTER(R.raw.sfx_shutter),

    /** The scan's laser crosses the photo and draws the body in light. */
    SCAN_LASER(R.raw.sfx_scan_laser),

    /** One muscle has been read: a soft lock-on. */
    SCAN_LOCK(R.raw.sfx_scan_lock),

    /** The scan's result lands. */
    SCAN_REVEAL(R.raw.sfx_scan_reveal),

    /** A new record fills the screen with gold. */
    RECORD_HIT(R.raw.sfx_record_hit),

    /** A plate slides onto the drawn bar as the weight goes up. */
    PLATE_ON(R.raw.sfx_plate_on),

    /** Light crosses the whole screen: a workout saved. */
    WHOOSH(R.raw.sfx_whoosh),

    /** The navigation dial opens its fan: a deep damped thock. */
    NAV_OPEN(R.raw.nav_open),

    /** A section is picked on the dial: a short deep thock. */
    NAV_SELECT(R.raw.nav_select),

    /** The fan closes without a pick: a soft damped release. */
    NAV_CLOSE(R.raw.nav_close),
}

/**
 * Plays the app's gym sounds.
 *
 * Sounds belong to moments, not to buttons: a set logged, rest over, a new best. Taps and
 * switches stay silent; the one exception is the navigation dial, which turns and clicks,
 * quietly. Every sound plays on the media channel, so the phone's volume buttons set how loud
 * it is, and it mixes over music instead of stopping it. On the speaker, silent or vibrate
 * mode plays nothing; with earbuds in only you hear them, so they still play.
 *
 * Every sound is loaded once into a sound pool when first asked for, so the next play starts
 * at once; one that is still loading the first time is skipped rather than played late.
 */
object GymSounds {

    private const val VOLUME = 0.85f

    /** The navigation dial is a quiet touch, well under the gym moments. */
    private const val NAV_VOLUME = 0.35f

    /** Sounds that come several in a row sit under the rest. */
    private const val SOFT_VOLUME = 0.45f

    /** One loaded set of sounds, on one audio channel. */
    private class Bank(val pool: SoundPool, val ids: Map<GymSound, Int>, val ready: MutableSet<Int>)

    private var speaker: Bank? = null
    private var ears: Bank? = null
    private val main = Handler(Looper.getMainLooper())

    @Synchronized
    private fun bank(context: Context, inEars: Boolean): Bank? {
        (if (inEars) ears else speaker)?.let { return it }
        val created = runCatching {
            SoundPool.Builder()
                .setMaxStreams(5)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        // The media channel in both cases, so the phone's volume buttons set how
                        // loud the sounds are; silent mode is still respected through mayPlay.
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build()
        }.getOrNull() ?: return null
        val app = context.applicationContext
        val ready = mutableSetOf<Int>()
        created.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(this) { ready += id } }
        val bank = Bank(created, GymSound.entries.associateWith { sound -> created.load(app, sound.res, 1) }, ready)
        if (inEars) ears = bank else speaker = bank
        return bank
    }

    /**
     * Loads every sound ahead of time, for the speaker and for earbuds, so the first moment that
     * needs one is not silent, even after earbuds go in.
     */
    fun warmUp(context: Context) {
        bank(context, inEars = false)
        bank(context, inEars = true)
    }

    /**
     * Plays [sound], after [delayMs], when gym sounds are on in Settings and the phone may play
     * out loud: the ringer is on, or earbuds are in (see [SoundPrefs.mayPlay]).
     */
    fun play(context: Context, sound: GymSound, delayMs: Long = 0L) {
        val level = when {
            sound.name.startsWith("NAV_") -> NAV_VOLUME
            sound == GymSound.SCAN_LOCK || sound == GymSound.PLATE_ON -> SOFT_VOLUME
            else -> VOLUME
        }
        if (!SoundPrefs.gymSounds(context) || !SoundPrefs.mayPlay(context)) return
        val bank = bank(context, SoundPrefs.earbuds(context)) ?: return
        val id = bank.ids[sound] ?: return
        val go = Runnable {
            if (synchronized(this) { id in bank.ready }) runCatching { bank.pool.play(id, level, level, 1, 0, 1f) }
        }
        if (delayMs > 0) main.postDelayed(go, delayMs) else go.run()
    }
}
