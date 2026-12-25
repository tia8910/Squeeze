package com.squeeze.core.games

enum class Game(val title: String, val line: String) {
    PLATES("Squeeze the plates", "Two equal plates become a heavier one. How heavy can you go?"),
    PUMP("Pump chain", "Draw a chain of muscles. Let one rest and it pays double."),
    WEEKS("Week after week", "Every choice changes the body you see. How many weeks can you last?"),
    FOOD("Champion's plate", "A new plate every time, and the goal gets tighter. Three misses."),
    RUN("Play with your body", "Squat and jump in front of the camera. It keeps getting faster."),
}

/** What a challenge counts in a game. */
enum class Count { BEST, COMBO, LEVEL }

/** One small goal for the day, the same for everyone. */
class DailyChallenge(val game: Game, val title: String, val count: Count, val goal: Int) {
    fun met(game: Game, count: Count, value: Int) = game == this.game && count == this.count && value >= goal

    companion object {
        val ALL = listOf(
            DailyChallenge(Game.PLATES, "Make an 80 kg plate", Count.BEST, 80),
            DailyChallenge(Game.PUMP, "Make a chain of 7 muscles", Count.BEST, 7),
            DailyChallenge(Game.WEEKS, "Reach week 12", Count.BEST, 12),
            DailyChallenge(Game.FOOD, "Serve 5 right plates in one game", Count.BEST, 5),
            DailyChallenge(Game.RUN, "Do 25 clean moves in one game", Count.BEST, 25),
            DailyChallenge(Game.PLATES, "Make 3 merges in a row", Count.COMBO, 3),
            DailyChallenge(Game.PUMP, "Reach level 5", Count.LEVEL, 5),
        )

        /** A challenge only from the games this person has. */
        fun of(epochDay: Long, games: Set<Game> = Game.entries.toSet()): DailyChallenge =
            ALL.filter { it.game in games }.let { it[epochDay.mod(it.size)] }
    }
}
