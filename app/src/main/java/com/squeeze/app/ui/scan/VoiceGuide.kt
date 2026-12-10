package com.squeeze.app.ui.scan

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Speaks the auto camera's instructions, so a person three metres from the screen can follow
 * them without walking back to read it.
 *
 * Uses the phone's own text to speech, on the device, nothing sent anywhere. It talks only when
 * there is something new to say: the same instruction is repeated at most every few seconds,
 * and a new one replaces whatever is still being said, because the newest position is the one
 * that matters.
 *
 * The voice always speaks the language chosen in the app, never the phone's. Lines with a
 * recorded coach clip (see [VoiceClips]) play the recording in that language; anything without
 * one is read by the phone's own voice in that language. When the phone has no voice for it, the
 * line stays silent rather than switch language: the cue is on the screen either way.
 *
 * It plays through whatever the phone is using for sound: earbuds, a Bluetooth headset, a car's
 * hands-free, or the speaker. While it speaks it asks for a short "duck" of other audio, so a
 * playlist dips for the cue and comes straight back, instead of the cue being lost under it.
 */
class VoiceGuide(context: Context) : TextToSpeech.OnInitListener {

    private val app = context.applicationContext

    /** Resources in the app's language, which may differ from the phone's, for the clips. */
    private val voiceContext: Context = app.createConfigurationContext(
        android.content.res.Configuration(app.resources.configuration).apply {
            setLocale(com.squeeze.app.i18n.Translator.resourceLocale())
        },
    )
    private val englishContext: Context = app.createConfigurationContext(
        android.content.res.Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) },
    )
    private val tts = TextToSpeech(app, this)
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()
    private var ready = false
    private var last: String? = null
    private var lastAt = 0L
    private var count = 0
    private var player: MediaPlayer? = null
    private val clipIds = mutableMapOf<String, Int>()
    private var speaksArabic = false
    private var ttsMatches = true

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val wanted = if (com.squeeze.app.i18n.Translator.arabic) Locale("ar", "EG") else Locale.ENGLISH
        val result = tts.setLanguage(wanted)
        speaksArabic = com.squeeze.app.i18n.Translator.arabic
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            // No voice on this phone for the chosen language: stay silent for unrecorded lines
            // rather than speak the other language.
            ttsMatches = false
        }
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { release() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { release() }
        })
        tts.setSpeechRate(0.95f)
        ready = true
    }

    /**
     * @param force speak even if the same words were just said, for countdowns and confirmations
     * @param ids the clips to play for a line built from parts, such as a next exercise call;
     *   when one is missing the phone's voice reads [text] instead
     */
    fun say(text: String, force: Boolean = false, ids: List<String>? = null) {
        val now = SystemClock.elapsedRealtime()
        if (!force && text == last && now - lastAt < REPEAT_MS) return
        // A different instruction may cut in, but not mid-word every frame.
        if (!force && text != last && speaking() && now - lastAt < MIN_GAP_MS) return
        // The coach words it his own way each time; the screen keeps the main line.
        val words = CoachLines.vary(text)
        val clips = (ids ?: VoiceClips.idsFor(words) ?: VoiceClips.idsFor(text))?.map(::clip)?.takeIf { found -> found.all { it != 0 } }
        if (clips == null && (!ready || !ttsMatches)) return
        last = text
        lastAt = now
        stopPlayer()
        if (ready) tts.stop()
        runCatching { audio?.requestAudioFocus(focus) }
        if (clips != null) {
            play(clips)
        } else {
            tts.speak(if (speaksArabic) com.squeeze.app.i18n.tr(text) else words, TextToSpeech.QUEUE_FLUSH, null, "guide${count++}")
        }
    }

    private fun speaking() = player != null || (ready && tts.isSpeaking)

    /**
     * The raw resource for a clip id, or 0 when that clip has not been recorded in the chosen
     * language. A clip recorded in only one language must not play in the other: an Arabic line
     * counts only when the Arabic file differs from the English one, and an English line only
     * when an English file exists. Files are told apart by where they sit in the package, which
     * holds even when a release build shortens their names.
     */
    private fun clip(id: String): Int = clipIds.getOrPut(id) {
        @Suppress("DiscouragedApi")
        val res = voiceContext.resources.getIdentifier("vo_$id", "raw", app.packageName)
        if (res == 0) return@getOrPut 0
        val english = offset(englishContext, res)
        if (!com.squeeze.app.i18n.Translator.arabic) return@getOrPut if (english != null) res else 0
        val arabic = offset(voiceContext, res) ?: return@getOrPut 0
        if (arabic != english) res else 0
    }

    private fun offset(context: Context, res: Int): Long? = runCatching {
        context.resources.openRawResourceFd(res).use { it.startOffset }
    }.getOrNull()

    /** Plays the clips one after another, then gives the audio focus back. */
    private fun play(clips: List<Int>) {
        val first = clips.firstOrNull()
        if (first == null) {
            player = null
            release()
            return
        }
        val mp = runCatching {
            MediaPlayer.create(voiceContext, first, attributes, audio?.generateAudioSessionId() ?: 0)
        }.getOrNull()
        if (mp == null) {
            play(clips.drop(1))
            return
        }
        player = mp
        mp.setOnCompletionListener {
            it.release()
            if (player === it) play(clips.drop(1))
        }
        mp.start()
    }

    private fun stopPlayer() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }

    private fun release() {
        runCatching { audio?.abandonAudioFocusRequest(focus) }
    }

    fun stop() {
        stopPlayer()
        if (ready) tts.stop()
        release()
        last = null
    }

    fun shutdown() {
        stopPlayer()
        tts.stop()
        release()
        tts.shutdown()
    }

    private companion object {
        const val REPEAT_MS = 6_000L
        const val MIN_GAP_MS = 1_800L
    }
}
