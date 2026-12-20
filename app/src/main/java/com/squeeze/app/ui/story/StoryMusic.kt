package com.squeeze.app.ui.story

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.squeeze.app.R
import kotlinx.coroutines.delay

/**
 * The music under the story: one track each time the story opens, Rise one time and Epic the
 * next, looped for as long as the story runs. Faded in when it opens, held while it is paused
 * and let go when it closes. The mute choice is remembered.
 */
object StoryMusic {
    private const val PREFS = "story"
    private const val KEY_ON = "music_on"
    private const val KEY_NEXT = "music_next"
    private val TRACKS = intArrayOf(R.raw.story_music_rise, R.raw.story_music_epic)
    private const val VOLUME = 0.55f
    private const val FADE_MS = 900L

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, true)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
    }

    /** This opening's track, and the other one saved for the next. */
    private fun takeTrack(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val i = prefs.getInt(KEY_NEXT, 0).mod(TRACKS.size)
        prefs.edit().putInt(KEY_NEXT, (i + 1) % TRACKS.size).apply()
        return TRACKS[i]
    }

    /** One player for the story's life; [playing] starts, holds and resumes it. */
    private class Deck(private val context: Context) {
        private var player: MediaPlayer? = null
        private val track = takeTrack(context)
        var volume = 0f
            set(v) {
                field = v.coerceIn(0f, 1f)
                runCatching { player?.setVolume(field, field) }
            }

        private fun open(): MediaPlayer? = runCatching {
            MediaPlayer.create(
                context,
                track,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                0,
            )?.apply {
                setVolume(volume, volume)
                isLooping = true
            }
        }.getOrNull()

        fun play() {
            if (player == null) player = open()
            runCatching { if (player?.isPlaying == false) player?.start() }
        }

        fun pause() {
            runCatching { if (player?.isPlaying == true) player?.pause() }
        }

        fun release() {
            runCatching { player?.release() }
            player = null
        }
    }

    /** Plays while [playing]; fades and stops when not, and lets go when the story closes. */
    @Composable
    fun Play(playing: Boolean) {
        val context = LocalContext.current.applicationContext
        val deck = remember { Deck(context) }
        LaunchedEffect(playing) {
            val steps = 15
            if (playing) {
                deck.play()
                val from = deck.volume
                for (i in 1..steps) {
                    deck.volume = from + (VOLUME - from) * i / steps
                    delay(FADE_MS / steps)
                }
            } else {
                val from = deck.volume
                for (i in 1..steps) {
                    deck.volume = from * (1f - i.toFloat() / steps)
                    delay(FADE_MS / steps / 2)
                }
                deck.pause()
            }
        }
        DisposableEffect(Unit) { onDispose { deck.release() } }
    }
}
