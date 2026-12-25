package com.squeeze.app.data

import android.content.Context
import com.squeeze.core.games.Count
import com.squeeze.core.games.DailyChallenge
import com.squeeze.core.games.Game
import java.time.LocalDate

/** Each game's record and the challenge of the day. Plain preferences on the phone. */
class GamesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun best(game: Game): Int = prefs.getInt("best_${game.name}", 0)

    /** Keeps [score] when it beats the record, and returns the record before it. */
    fun finish(game: Game, score: Int): Int {
        val before = best(game)
        if (score > before) prefs.edit().putInt("best_${game.name}", score).apply()
        return before
    }

    fun challenge(games: Set<Game>): DailyChallenge = DailyChallenge.of(LocalDate.now().toEpochDay(), games)

    val doneToday: Boolean get() = prefs.getLong(DAY, -1) == LocalDate.now().toEpochDay()

    /** Challenges met so far. */
    val done: Int get() = prefs.getInt(DONE, 0)

    /** True the one time this meets today's challenge. */
    fun meets(games: Set<Game>, game: Game, count: Count, value: Int): Boolean {
        if (doneToday || !challenge(games).met(game, count, value)) return false
        prefs.edit().putLong(DAY, LocalDate.now().toEpochDay()).putInt(DONE, done + 1).apply()
        return true
    }

    companion object {
        const val FILE = "squeeze_games"
        private const val DAY = "challenge_day"
        private const val DONE = "challenges"
    }
}
