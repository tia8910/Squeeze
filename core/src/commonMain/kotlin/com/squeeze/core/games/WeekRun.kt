package com.squeeze.core.games

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** A choice that comes back two weeks later. */
enum class Later { CRASH, TIRED }

/** One answer to a week's question: what it does to body fat, muscle, energy and drive. */
class WeekOption internal constructor(
    val text: String, val outcome: String,
    internal val fat: Double, internal val muscle: Double, internal val energy: Double, internal val drive: Double,
    internal val later: Later? = null,
)

class WeekCard internal constructor(val question: String, val first: WeekOption, val second: WeekOption)

/** A skill picked every four weeks. They stack, so every run is built another way. */
enum class WeekSkill(val title: String, val line: String) {
    SLEEP("Deep sleep", "You lose less energy every week"),
    FRIENDS("Iron friends", "You lose less drive every week"),
    HANDS("Expert hands", "Muscle gains are half as big again"),
    KITCHEN("Ready kitchen", "Fat comes off a quarter faster"),
    SKIN("Thick skin", "Losses are a third lighter"),
    RECOVERY("Recovery week", "30 energy and 20 drive now"),
    MEMORY("Muscle memory", "8 points of muscle now"),
}

/** Someone to be for one game. */
enum class WeekRole(val title: String, internal val fat: Double, internal val muscle: Double, internal val energy: Double, internal val drive: Double) {
    BUSY("The busy worker", 25.0, 46.0, 46.0, 62.0),
    BACK("Back after a long break", 24.0, 52.0, 64.0, 44.0),
    EAGER("Eager beginner", 23.5, 42.0, 66.0, 82.0),
    STRONG("Strong and loves food", 27.0, 62.0, 60.0, 56.0),
    THIN("Thin and wants muscle", 19.0, 36.0, 62.0, 62.0),
}

/**
 * The week game: a choice every week, a body that follows, and a game that ends when the energy or
 * the drive runs out. The world asks a little more every week, so every game ends, and the fastest
 * way is seldom the one that lasts.
 *
 * @param woman shifts body fat to where a woman's is healthy
 */
class WeekRun(private val woman: Boolean = false, private val random: Random = Random.Default, val role: WeekRole = WeekRole.entries.random(random)) {
    private val shift = if (woman) WOMAN_SHIFT else 0.0
    var fat = role.fat + shift
        private set
    var muscle = role.muscle
        private set
    var energy = role.energy
        private set
    var drive = role.drive
        private set
    var week = 1
        private set
    var score = 0
        private set
    val over: Boolean get() = energy <= 0 || drive <= 0
    val outOfEnergy: Boolean get() = energy <= 0

    private var energyCost = COST
    private var driveCost = COST
    private var muscleGain = 1.0
    private var fatLoss = 1.0
    private var pain = .7
    private var deck = emptyList<WeekCard>()
    private val waiting = ArrayList<Pair<Int, Later>>()

    /** This week's question. Ask once a week. */
    fun ask(): WeekCard {
        waiting.firstOrNull { it.first <= week }?.let { due ->
            waiting.remove(due)
            return if (due.second == Later.CRASH) CRASH else TIRED
        }
        if (deck.isEmpty()) deck = CARDS.shuffled(random)
        return deck.last().also { deck = deck.dropLast(1) }
    }

    fun choose(option: WeekOption) {
        fun felt(v: Double) = if (v < 0) v * pain else v
        fat = max(LEANEST + shift, fat + if (option.fat < 0) option.fat * fatLoss else option.fat)
        muscle = min(100.0, muscle + if (option.muscle > 0) option.muscle * muscleGain else felt(option.muscle))
        val harder = max(0, week - 8) * .22
        energy = min(100.0, energy + felt(option.energy) - max(.5, energyCost) - harder)
        drive = min(100.0, drive + felt(option.drive) - max(.5, driveCost) - harder)
        option.later?.let { waiting += (week + 2) to it }
        if (!over) score += (8 + muscle / 10 + max(0.0, 26 + shift - fat)).roundToInt()
    }

    /** On to the next week. True when a skill is due first; see [skills]. */
    fun next(): Boolean {
        week++
        return (week - 1) % 4 == 0
    }

    fun skills(): List<WeekSkill> = WeekSkill.entries.shuffled(random).take(3)

    fun learn(skill: WeekSkill) {
        when (skill) {
            WeekSkill.SLEEP -> energyCost -= 1.4
            WeekSkill.FRIENDS -> driveCost -= 1.8
            WeekSkill.HANDS -> muscleGain *= 1.5
            WeekSkill.KITCHEN -> fatLoss *= 1.25
            WeekSkill.SKIN -> pain *= .67
            WeekSkill.RECOVERY -> {
                energy = min(100.0, energy + 30)
                drive = min(100.0, drive + 20)
            }
            WeekSkill.MEMORY -> muscle = min(100.0, muscle + 8)
        }
    }

    companion object {
        const val WOMAN_SHIFT = 8.0
        const val LEANEST = 12.0
        private const val COST = 4.5

        internal val CRASH =
        WeekCard(
            "An old choice is back: always hungry, and weaker since you cut your food.",
            WeekOption("Eat a little more", "A small deficit you can live with beats a big one you run from.", -0.3, 3.0, 20.0, 6.0),
            WeekOption("Bear it and carry on", "Fat came off, and what you worked to build came off with it.", -0.7, -8.0, -24.0, -12.0),
        )

        internal val TIRED =
        WeekCard(
            "An old choice is back: tiredness has piled up, and your pulse is higher than usual.",
            WeekOption("A light week", "One step back, then you return stronger.", -0.3, 2.0, 26.0, 4.0),
            WeekOption("Double coffee and carry on", "Coffee hid the tiredness and did not fix it.", -0.4, -4.0, -22.0, -4.0),
        )

        internal val CARDS = listOf(
            WeekCard(
                "A big dinner tonight, with all your favourite food.",
                WeekOption("Go, and start with the protein", "You enjoyed it and the week is fine. One meal neither builds a body nor breaks one.", -0.3, 0.0, 2.0, 8.0),
                WeekOption("Say no and stay home", "A little more fat lost, and a night with friends lost too. Going without has a price.", -0.6, 0.0, 0.0, -16.0),
            ),
            WeekCard(
                "You slept 4 hours, and today is the hardest session of the week.",
                WeekOption("Swap it for a light one", "You kept the habit and let your body catch up.", -0.5, 1.0, 8.0, 0.0),
                WeekOption("Go all out", "Little sleep took your strength, and the session took more than it gave.", -0.5, -2.0, -22.0, -2.0, later = Later.TIRED),
            ),
            WeekCard(
                "The scale has not moved for a whole week.",
                WeekOption("Wait and read the average", "Weight goes up and down every day. The average of two weeks is the judge.", -0.6, 0.0, 2.0, 2.0),
                WeekOption("Cut 800 more calories", "The scale dropped fast, and part of what dropped was muscle.", -1.0, -6.0, -18.0, -8.0, later = Later.CRASH),
            ),
            WeekCard(
                "A friend dares you: train 7 days without rest.",
                WeekOption("4 days, with rest between", "Muscle grows on the rest day, not in the session.", -0.5, 5.0, 4.0, 0.0),
                WeekOption("Take the dare", "You began on fire and ended the week dragging your feet.", -0.7, -3.0, -24.0, 3.0, later = Later.TIRED),
            ),
            WeekCard(
                "It is 11 at night, and you are 40 g short on protein.",
                WeekOption("Yogurt and a can of tuna", "The total of the day matters more than the hour of the meal.", -0.5, 4.0, 2.0, 0.0),
                WeekOption("Make it up tomorrow", "One day does no harm, but tomorrow becomes a habit.", -0.4, -3.0, 0.0, 0.0),
            ),
            WeekCard(
                "A sharp pain in your shoulder during Bench Press.",
                WeekOption("Stop it and pick a move without pain", "You trained around the pain, not through it. If it stays, have it seen.", -0.5, -1.0, 0.0, 2.0),
                WeekOption("Carry on, pain is weakness", "One set cost you two weeks of pressing.", -0.4, -6.0, -8.0, -10.0),
            ),
            WeekCard(
                "5 days away, and no gym in the hotel.",
                WeekOption("Push Up and Squat in the room", "You kept your streak and your strength, and paid with some energy.", -0.6, 4.0, -16.0, 5.0),
                WeekOption("Rest completely", "A week of rest breaks nothing, and your energy came back.", 0.0, -1.0, 24.0, 4.0),
            ),
            WeekCard(
                "You are 2 kg heavier overnight.",
                WeekOption("Drink water and carry on as usual", "It was a salty dinner. That is water, not fat.", -0.5, 0.0, 2.0, 5.0),
                WeekOption("Fast for two days", "You treated a problem that was not there and paid with muscle.", -0.5, -5.0, -20.0, -8.0, later = Later.CRASH),
            ),
            WeekCard(
                "You are bored with your programme.",
                WeekOption("Change two exercises only", "New enough to enjoy, steady enough to progress.", -0.5, 3.0, 0.0, 14.0),
                WeekOption("Start a whole new programme", "The spark is back, but your numbers start from zero.", -0.4, -2.0, -4.0, 10.0),
            ),
            WeekCard(
                "An ad: pills that burn fat while you sleep, for the price of a week of food.",
                WeekOption("Buy good food with it", "The best supplement is in the kitchen.", -0.6, 3.0, 8.0, 0.0),
                WeekOption("Try them", "Nothing burned but the money.", -0.3, 0.0, -6.0, -6.0),
            ),
            WeekCard(
                "Every set was easy this week.",
                WeekOption("Add 2.5 kg", "A small step each time. That is how muscle is built.", -0.4, 6.0, -14.0, 0.0),
                WeekOption("Add 15 kg", "Your form broke on the first rep, and you did not finish.", -0.4, -2.0, -14.0, -6.0),
            ),
            WeekCard(
                "You want to burn more.",
                WeekOption("8 thousand steps every day", "Walking burns, and takes far less from your training.", -0.8, 0.0, -8.0, 2.0),
                WeekOption("An hour of cardio every day", "You burned more and reached the weights with nothing left.", -1.0, -4.0, -22.0, -5.0, later = Later.TIRED),
            ),
            WeekCard(
                "Today is your birthday.",
                WeekOption("A slice of cake, and tomorrow is a normal day", "This is the balance that lasts for years.", -0.3, 0.0, 2.0, 12.0),
                WeekOption("A free week", "You enjoyed it, and the week undid two weeks of work.", 0.9, 0.0, 8.0, 8.0),
            ),
            WeekCard(
                "You have a free hour on Friday.",
                WeekOption("A fifth session this week", "It built muscle and charged your energy for it. Good when you are fresh.", -0.6, 5.0, -22.0, 2.0),
                WeekOption("Sleep and a nap", "You are charged again. Good when you are tired, a lost week when you are not.", -0.1, 1.0, 22.0, 3.0),
            ),
            WeekCard(
                "The coach gives you two options this week.",
                WeekOption("A harder cut", "Fat came off fast, and your energy and drive went with it.", -1.1, -1.0, -20.0, -12.0),
                WeekOption("A week of enough food", "Hardly any fat lost, but you can carry on again.", -0.1, 3.0, 18.0, 12.0),
            ),
            WeekCard(
                "Your friends have a friendly match tonight.",
                WeekOption("Play with them", "Cardio that does not feel like cardio. Your legs will remind you tomorrow.", -0.5, 0.0, -18.0, 18.0),
                WeekOption("Cheer and rest", "You saved your legs for the next session.", -0.2, 0.0, 14.0, -2.0),
            ),
        )
    }
}
