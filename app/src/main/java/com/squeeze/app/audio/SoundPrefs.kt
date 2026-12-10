package com.squeeze.app.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/** How much the coach talks while you train. */
enum class CoachTalk(val label: String) {
    /** Only a new best and the end of a rest. */
    QUIET("Quiet"),

    /** A new best, the last set of an exercise, the end of a rest and a word on every second set. */
    NORMAL("Normal"),

    /** A word on every set, and a cheer every ten seconds on the stopwatch. */
    HYPE("Hype"),
}

/**
 * The app's sound choices, kept on the phone, and the rule for when sound may play out loud.
 */
object SoundPrefs {
    private const val SOUND_PREFS = "sound"

    private fun store(context: Context) = context.applicationContext.getSharedPreferences(SOUND_PREFS, Context.MODE_PRIVATE)

    fun gymSounds(context: Context): Boolean = store(context).getBoolean("gym", true)

    fun setGymSounds(context: Context, on: Boolean) = store(context).edit().putBoolean("gym", on).apply()

    fun talk(context: Context): CoachTalk =
        runCatching { CoachTalk.valueOf(store(context).getString("talk", null) ?: CoachTalk.NORMAL.name) }.getOrDefault(CoachTalk.NORMAL)

    fun setTalk(context: Context, talk: CoachTalk) = store(context).edit().putString("talk", talk.name).apply()

    /**
     * Sound may play when the phone's ringer is on, or whenever earbuds or a headset are
     * connected: then only you hear it, so silent mode does not hold it back.
     */
    fun mayPlay(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        return audio.ringerMode == AudioManager.RINGER_MODE_NORMAL || headphones(audio)
    }

    private val PERSONAL = buildSet {
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        if (android.os.Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

    private fun headphones(audio: AudioManager): Boolean = runCatching {
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in PERSONAL }
    }.getOrDefault(false)
}
