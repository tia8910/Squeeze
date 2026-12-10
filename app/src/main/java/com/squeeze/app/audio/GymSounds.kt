package com.squeeze.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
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
}

/**
 * Plays the app's gym sounds.
 *
 * Sounds belong to moments, not to buttons: a set logged, rest over, a new best. Taps and
 * switches stay silent. The sounds follow the phone: on silent or vibrate nothing plays,
 * and otherwise they use the notification-style sound channel, so they sit over music
 * instead of stopping it.
 *
 * Every sound is loaded once into a sound pool when first asked for, so the next play starts
 * at once; one that is still loading the first time is skipped rather than played late.
 */
object GymSounds {

    private const val VOLUME = 0.85f

    private var pool: SoundPool? = null
    private val ids = mutableMapOf<GymSound, Int>()
    private val ready = mutableSetOf<Int>()
    private val main = Handler(Looper.getMainLooper())

    @Synchronized
    private fun pool(context: Context): SoundPool? {
        pool?.let { return it }
        val created = runCatching {
            SoundPool.Builder()
                .setMaxStreams(3)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build()
        }.getOrNull() ?: return null
        created.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(this) { ready += id } }
        val app = context.applicationContext
        GymSound.entries.forEach { sound -> ids[sound] = created.load(app, sound.res, 1) }
        pool = created
        return created
    }

    /** Loads every sound ahead of time, so the first moment that needs one is not silent. */
    fun warmUp(context: Context) {
        pool(context)
    }

    /**
     * Plays [sound], after [delayMs], when gym sounds are on in Settings and the phone may play
     * out loud: the ringer is on, or earbuds are in (see [SoundPrefs.mayPlay]).
     */
    fun play(context: Context, sound: GymSound, delayMs: Long = 0L) {
        if (!SoundPrefs.gymSounds(context) || !SoundPrefs.mayPlay(context)) return
        val p = pool(context) ?: return
        val id = ids[sound] ?: return
        val go = Runnable {
            if (synchronized(this) { id in ready }) runCatching { p.play(id, VOLUME, VOLUME, 1, 0, 1f) }
        }
        if (delayMs > 0) main.postDelayed(go, delayMs) else go.run()
    }
}
