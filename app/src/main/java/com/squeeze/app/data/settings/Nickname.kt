package com.squeeze.app.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the coach calls the user: an optional nickname, asked once in onboarding and changed in
 * You. Kept in this phone's preferences only, like every other answer about the user.
 */
object Nickname {
    private const val PREFS = "squeeze_profile_extra"
    private const val KEY = "nickname"
    private val state = MutableStateFlow<String?>(null)
    private var loaded = false

    /** The nickname as a flow, loaded from preferences the first time it is asked for. */
    fun flow(context: Context): StateFlow<String?> {
        if (!loaded) {
            state.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.takeIf { it.isNotBlank() }
            loaded = true
        }
        return state
    }

    /** Saves [name], trimmed and kept short; blank clears it. */
    fun set(context: Context, name: String) {
        val clean = name.trim().take(MAX_LENGTH).takeIf { it.isNotEmpty() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (clean == null) remove(KEY) else putString(KEY, clean)
        }.apply()
        loaded = true
        state.value = clean
    }

    /** Reads the nickname again, after a restore replaced the preferences underneath it. */
    fun reload(context: Context) {
        state.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.takeIf { it.isNotBlank() }
        loaded = true
    }

    const val MAX_LENGTH = 20
}
