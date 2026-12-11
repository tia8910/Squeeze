package com.squeeze.app.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock

/** How much the coach talks while you train. */
enum class CoachTalk(val label: String) {
    /** Only a new best and the end of a rest (an interval round starting counts). */
    QUIET("Quiet"),

    /** A new best, the last set of an exercise, the end of a rest, the minutes and laps, and a word on every second set. */
    NORMAL("Normal"),

    /** A word on every set, the ten second call, and a cheer every ten seconds on the stopwatch. */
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
     * Sound may play when the phone's ringer is on, or whenever earbuds or headphones are
     * connected: then only you hear it, so silent mode does not hold it back. A Bluetooth
     * speaker or a car counts as out loud, so on silent it stays quiet (see [earbuds]).
     */
    fun mayPlay(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        return audio.ringerMode == AudioManager.RINGER_MODE_NORMAL || headphones(audio)
    }

    /**
     * Whether sound goes to something only the user hears: wired or USB headphones, a hearing
     * aid, a Bluetooth LE headset, or Bluetooth audio whose name says earbuds or headphones.
     * Any other Bluetooth device (a speaker, a car, a name that says nothing) counts as a
     * speaker, because a wrong guess there plays out loud on a silent phone.
     */
    fun earbuds(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return headphones(audio)
    }

    /** Device types that only ever play into the user's ears. */
    private val PRIVATE = buildSet {
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        if (Build.VERSION.SDK_INT >= 28) add(AudioDeviceInfo.TYPE_HEARING_AID)
        if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

    /** Bluetooth types that can be earbuds, a speaker or a car: judged by the device's name. */
    private val BLUETOOTH = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO)

    /** Words in a Bluetooth device's name that say it sits on or in the ears. */
    private val EAR_WORDS = listOf(
        "buds", "airpods", "pods", "headphone", "headset", "earphone", "earbud", "in-ear", "inear",
        "wh-1000", "wf-1000", "wh-ch", "wf-c", "quietcomfort", "qc35", "qc45", "freebuds", "liberty",
        "powerbeats", "studio3", "solo3", "solo4", "momentum", "shokz", "aftershokz", "openrun", "elite",
    )

    /** Words that say a Bluetooth device plays out loud: a speaker, a car, a home system. */
    private val LOUD_WORDS = listOf(
        "speaker", "soundbar", "boom", "pill", "flip", "charge", "xtreme", "soundlink", "sonos",
        "echo", "home", "party", "car", "auto", "sync", "uconnect", "carplay", "handsfree",
        "hands-free", "kit", "media", "radio", "stereo", "toyota", "honda", "ford", "bmw", "audi", "mercedes",
        "volkswagen", "kia", "hyundai", "nissan", "mazda", "tesla", "volvo", "lexus", "chevrolet",
        "peugeot", "renault", "skoda", "seat", "jeep", "subaru", "mitsubishi", "suzuki", "opel", "fiat",
    )

    private fun inEars(device: AudioDeviceInfo): Boolean {
        if (device.type in PRIVATE) return true
        if (device.type !in BLUETOOTH) return false
        val name = device.productName?.toString()?.lowercase().orEmpty()
        if (name.isBlank()) return false
        return EAR_WORDS.any { it in name } && LOUD_WORDS.none { it in name }
    }

    @Volatile private var checkedAt = 0L

    @Volatile private var lastAnswer = false

    /** Asked often (every voice line), so the answer is kept for a second. */
    private fun headphones(audio: AudioManager): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (checkedAt != 0L && now - checkedAt < 1_000L) return lastAnswer
        val outputs = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        // Earbuds count only when nothing loud is connected next to them: the phone may route to either.
        val loudBluetooth = outputs.any { it.type in BLUETOOTH && !inEars(it) }
        val answer = !loudBluetooth && outputs.any(::inEars)
        lastAnswer = answer
        checkedAt = now
        return answer
    }
}
