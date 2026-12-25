package com.squeeze.core.brain

import com.squeeze.core.brain.CoachMemo.Topic as T
import com.squeeze.core.link.AppLinks
import com.squeeze.core.nutrition.FoodReader
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.ExerciseGuides
import com.squeeze.core.workout.ExerciseSwaps
import com.squeeze.core.workout.FlexArea
import com.squeeze.core.workout.FlexKind
import com.squeeze.core.workout.Flexibility
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a conversation is about, so "why?" and "what about squats?" have something to stand on. */
data class CoachMemo(
    val topic: Topic,
    val exercise: String? = null,
    val muscle: MuscleGroup? = null,
    /** How many times "another one" was asked. */
    val turn: Int = 0,
    val why: String? = null,
) {
    enum class Topic { HOW_TO, SWAP, LIFT, MUSCLE, STRETCH, PLAN, FOOD, OTHER }
}

/** One answer, what to remember of it, and what is worth asking next. */
data class CoachTurn(val answer: CoachAnswer, val memo: CoachMemo?, val next: List<String> = emptyList())

/**
 * The conversation around [CoachBrain].
 *
 * The brain answers from the user's log. This adds what any coach knows by heart (how a lift is
 * done, what to do when a machine is taken, what is in an egg, how to loosen tight hips, where
 * things are in the app), follows on from the last answer, and forgives spelling. Everything is
 * written here and worked out on the phone. What it does not know, it says.
 *
 * Danger comes before every other reading of a question.
 */
object CoachTalk {

    // ── Words ────────────────────────────────────────────────────────────────────────────

    private fun set(words: String) = words.split(' ').toSet()

    private val HOW = set("how form technique perform proper properly correctly show")
    private val SWAPS = set("instead replace swap alternative alternatives substitute taken busy without")
    private val STRETCHES = set("stretch stretches stretching flexibility flexible mobility tight tightness stiff stiffness loosen")
    private val FACTS = set("protein calories calorie kcal carbs carb fat macros healthy")
    private val GROW = set("exercise exercises grow growing build building bigger train training best workout workouts strengthen develop tone")
    private val EATING = set("eat eating food meal snack breakfast lunch dinner drink")
    private val WORKOUT = set("workout workouts training train session sessions gym exercise lift lifting")
    private val DAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

    private val MUSCLES: Map<String, MuscleGroup> = buildMap {
        fun of(g: MuscleGroup, words: String) = words.split(' ').forEach { put(it, g) }
        of(MuscleGroup.CHEST, "chest pecs pec")
        of(MuscleGroup.BACK, "back lats lat")
        of(MuscleGroup.SHOULDERS, "shoulder shoulders delts")
        of(MuscleGroup.BICEPS, "bicep biceps arms arm")
        of(MuscleGroup.TRICEPS, "tricep triceps")
        of(MuscleGroup.QUADS, "quad quads legs leg thighs")
        of(MuscleGroup.HAMSTRINGS, "hamstring hamstrings")
        of(MuscleGroup.GLUTES, "glute glutes butt bum booty")
        of(MuscleGroup.CALVES, "calf calves")
        of(MuscleGroup.ABS, "abs ab core sixpack")
    }

    private val AREAS: Map<String, FlexArea> = buildMap {
        fun of(a: FlexArea, words: String) = words.split(' ').forEach { put(it, a) }
        of(FlexArea.NECK, "neck traps")
        of(FlexArea.SHOULDERS, "shoulder shoulders lats")
        of(FlexArea.CHEST, "chest pecs")
        of(FlexArea.BACK, "back spine")
        of(FlexArea.WRISTS, "wrist wrists forearm forearms")
        of(FlexArea.HIPS, "hip hips")
        of(FlexArea.GLUTES, "glute glutes butt piriformis")
        of(FlexArea.HAMSTRINGS, "hamstring hamstrings")
        of(FlexArea.QUADS, "quad quads thighs")
        of(FlexArea.GROIN, "groin adductors")
        of(FlexArea.CALVES, "calf calves ankle ankles")
    }

    private val SPORTS: Map<String, Discipline> = buildMap {
        fun of(d: Discipline, words: String) = words.split(' ').forEach { put(it, d) }
        of(Discipline.GYM, "gym lifting weights")
        of(Discipline.CALISTHENICS, "calisthenics")
        of(Discipline.PILATES, "pilates")
        of(Discipline.YOGA, "yoga")
        of(Discipline.RUNNING, "run running runner runners jogging")
        of(Discipline.CYCLING, "cycling bike biking ride")
        of(Discipline.SWIMMING, "swim swimming")
        of(Discipline.HIIT, "hiit")
        of(Discipline.CROSSFIT, "crossfit")
        of(Discipline.HYBRID, "hybrid")
        of(Discipline.HYROX, "hyrox hirox")
        of(Discipline.MARTIAL_ARTS, "boxing mma karate judo kickboxing")
        of(Discipline.TEAM_SPORTS, "football soccer basketball")
        of(Discipline.CLIMBING, "climbing bouldering")
        of(Discipline.RACKET, "tennis padel squash")
    }

    /** Words in lift names that say little on their own. */
    private val WEAK_WORDS = set("press up raise back front side leg arm one machine cable dumbbell barbell single standing seated lying bar incline low close grip straight split smith dead ez reverse")

    /** What people call a lift, when it is not a word of its name. */
    private val CALLED = mapOf(
        "ohp" to "Overhead Press", "rdl" to "Romanian Deadlift", "pullup" to "Pull-Up", "pullups" to "Pull-Up", "chinup" to "Pull-Up", "chinups" to "Pull-Up",
        "pushup" to "Push-Up", "pushups" to "Push-Up", "pressup" to "Push-Up", "pressups" to "Push-Up", "deadlift" to "Romanian Deadlift", "deadlifts" to "Romanian Deadlift",
        "skullcrushers" to "EZ Bar Skull Crusher", "dips" to "Parallel-Bar Dip", "dip" to "Parallel-Bar Dip", "squat" to "Back Squat", "squats" to "Back Squat",
        "bench" to "Barbell Bench Press", "rows" to "Barbell Row", "row" to "Barbell Row", "curls" to "Barbell Curl", "curl" to "Barbell Curl",
    )

    // ── What a coach knows by heart ──────────────────────────────────────────────────────

    /** @param all one word from every group has to be there; groups are split by "+" */
    private class Fact(
        all: String, val title: String, val detail: String, val why: String? = null, val link: CoachLink? = null,
        /** For the teen program, when the answer is not the same. */
        val teen: Pair<String, String>? = null, val next: List<String> = emptyList(),
    ) {
        val groups = all.split(" + ").map { set(it) }
        fun fits(asked: Set<String>) = groups.all { g -> g.any { it in asked } }
    }

    private val TRAIN = CoachLink("Open Train", "train")
    private val FLEX = CoachLink("Open flexibility", "flex")
    private val FUEL = CoachLink("Open Fuel", "fuel")
    private val YOU = CoachLink("Open You", "you")

    /** Read in order: the first that fits answers. The narrow ones stand before the wide ones. */
    private val FACTS_KNOWN = listOf(
        Fact(
            "creatine", "Creatine works, and it is simple", "Take 3 to 5 g a day, at any time, with water. No loading needed.",
            "It refills the fuel your muscles use in short hard efforts, so you get an extra rep or two. Those reps add up. Ask a doctor first if you have kidney trouble or take medicine.",
            teen = "Food and sleep first" to "Your body is still growing. Talk to a parent and a doctor before any supplement.",
        ),
        Fact(
            "powder whey shake shakes", "Handy, not needed", "A scoop is about 20 to 25 g of protein. Use it when a meal falls short, not in place of meals.",
            "Your muscles count the protein over the whole day, not where it came from.", FUEL,
            teen = "Real food does the job" to "Eggs, yogurt, chicken, beans and milk cover a growing body. Save the powder.",
        ),
        Fact(
            "caffeine coffee preworkout energy + workout training gym before drink much caffeine preworkout drinks", "Coffee helps a little", "One or two cups, up to an hour before training. Stop about eight hours before bed.",
            "Caffeine makes hard work feel easier for a few hours. Lost sleep costs you more than it gives.",
            teen = "Skip energy drinks" to "They cost you sleep, and sleep is where you grow. Water and a snack are enough.",
        ),
        Fact(
            "burner burners detox cleanse", "Save your money", "No pill or tea does the work of your food and your training.", "What moves fat is eating a little less than you burn, week after week.", FUEL,
        ),
        Fact(
            "belly stomach love spot + fat lose flat burn handles", "Your body picks where fat leaves", "Belly exercises build the muscle under it. Eating a little under what you burn takes the fat off, from everywhere at once.",
            "Muscles do not burn the fat that lies on top of them. The belly is often the last to go, so keep going.", FUEL,
            teen = "Train, eat well, sleep" to "At your age the plan is strength and good habits, not losing fat.",
        ),
        Fact(
            "fasting fast + eat eating intermittent fasting should work good", "It works only if it suits you", "Fasting is one way to eat less. The day's calories and protein decide the result, not the clock.",
            "People who eat the same amount get the same result, with or without a fast. If you have diabetes or take medicine, ask your doctor first.", FUEL,
            teen = "Eat regular meals" to "You are growing and training. Skipping meals costs you both.",
        ),
        Fact(
            "alcohol beer wine drinking drunk", "One drink will not undo your week", "Keep it to now and then, away from hard sessions, and drink water with it.",
            "Alcohol costs you sleep and slows recovery, and its calories come on top of your food.",
            teen = "Skip it" to "Alcohol costs you sleep, growth and training.",
        ),
        Fact(
            "cheat junk pizza burger overate binge", "One meal does not undo a week", "Enjoy it, log it, and carry on at the next meal. No need to make up for it.", "Your result comes from the average of many days.",
            CoachLink("Log it in Fuel", "fuel"),
        ),
        Fact("carbs carb rice bread pasta + bad fattening avoid cut stop", "Carbs are not the problem", "They fuel your hard sets. Eat more of them around training and fewer on rest days, as your plan does.", "Fat comes from eating more than you burn, whatever the food.", FUEL),
        Fact(
            "eat food meal snack + before pre + workout training gym train session run", "Something light, one to two hours before", "Carbs with a little protein: a banana and yogurt, or bread and eggs. Keep fat and fibre low.",
            "Carbs are the fuel for hard work. Fat and fibre sit in your stomach.", FUEL, next = listOf("What should I eat after training?"),
        ),
        Fact(
            "eat food meal snack + after post + workout training gym train session run", "Protein and carbs, within a few hours", "Your next normal meal does it. Aim for 25 to 40 g of protein.",
            "Muscle keeps building for a day or two, so the whole day counts more than the first half hour.", FUEL, next = listOf("What should I eat next?"),
        ),
        Fact(
            "rest wait break pause + between sets set long + sets set exercises between", "Two to three minutes for big lifts", "One to two minutes is enough for small ones. When strength is the goal, take longer.",
            "Rest too little and the next set gets easier to stop, not harder on the muscle.", CoachLink("Start a 2 minute timer", "stopwatch?count=120"),
        ),
        Fact("failure fail", "Stop with one or two reps left", "Go to failure now and then on small lifts, at the end. Not on heavy squats or presses.", "The last reps grow you. Failing every set mostly makes you tired for the next one.", TRAIN),
        Fact(
            "sets reps set rep + many much number range should", "Two to four hard sets, 6 to 12 reps", "That builds muscle well. For strength, go 3 to 6 reps with more weight. Your plan already sets both for each lift.",
            "Any set that ends close to your limit builds muscle. This range is the easiest place to get there safely.", TRAIN, next = listOf("How long should I rest between sets?"),
        ),
        Fact("deload", "A lighter week, on purpose", "About half the sets, with more left in the tank. Your plan puts one in on its own.", "Tiredness hides strength. A light week lets it show.", TRAIN),
        Fact(
            "cardio + muscle lose kill weights before after lifting gains lift first much should", "Cardio and muscle get along", "Two or three easy sessions a week help your heart and your recovery. On a shared day, lift first.",
            "Only a lot of hard cardio gets in the way of building muscle, mostly by leaving your legs tired.", TRAIN,
        ),
        Fact("warm warmup + up warmup before", "Five minutes, moving", "Raise your pulse, move the joints you will use, then do two lighter sets of your first lift.", "Warm muscle works harder. Long holds right before lifting take a little strength away.", CoachLink("Open a warm up", "flex")),
        Fact(
            "sore soreness doms", "Soreness is normal and fades", "It peaks after a day or two. Move, walk, and train other muscles. Sharp pain in a joint is different: stop and get it checked.",
            "It comes from work your body is not used to. It is not a score: a good session can leave you fresh.", FLEX, next = listOf("Do I need more recovery?"),
        ),
        Fact(
            "sleep + much many hours long", "Seven to nine hours", "Same time each night helps most. Keep the room dark and cool, and the phone away.",
            "Most of your recovery happens asleep. Short nights cost you strength and make you hungrier.", CoachLink("Set the coach alarm", "alarm"),
            teen = "Eight to ten hours" to "You grow while you sleep. Same time each night helps most.",
        ),
        Fact("morning evening night time + train workout gym exercise + best better or", "The best time is the one you keep", "You are a little stronger later in the day, but a habit beats that.", "Your body gets used to the hour you train at within a few weeks."),
        Fact("weigh + when often time", "In the morning, before eating", "Two or three times a week is plenty. Look at the trend, not at one day.", "Water and salt move the scale by a kilo or more overnight. That is not fat."),
        Fact(
            "motivation motivated unmotivated lazy bored quit giving", "Do just ten minutes", "Put your shoes on and do the first lift. You may stop after that. Most days you will not want to.",
            "Wanting to comes after starting, not before.", TRAIN, next = listOf("I only have 20 minutes", "How am I doing this week?"),
        ),
        // The app itself.
        Fact("scan photo picture camera + food meal plate dish eating", "Yes, scan your plate", "Put the whole plate in the ring, phone flat above it. I name the foods, weigh them by eye, and learn from what you correct.", "The size of the plate gives the scale, so each food's area gives its weight.", CoachLink("Scan your meal", "meal")),
        Fact(
            "accurate accuracy exact correct wrong trust + scan number result percent body scan fat", "Good for the trend, not to the last decimal", "A photo can be a few points off. The same spot, light and pose each week make the change real.",
            "Light, clothes and posture move a photo reading. A tape around your waist, saved once, tunes your scans to you.", CoachLink("Enter a tape measure", "scan"),
        ),
        Fact("how best + scan photo + work take do does good get", "Phone at chest height, head to feet", "Stand three metres back in even light, in fitted clothes. The camera counts down when you are in place.", "The scan reads your outline. Anything that hides it or stretches it moves the number.", CoachLink("Scan now", "scan")),
        Fact("cancel unsubscribe refund subscription", "In Google Play, any time", "Open Google Play, tap your picture, then Payments and subscriptions. Pro stays on until the paid time ends.", "Google Play holds the subscription, so only it can stop it."),
        Fact("backup restore transfer + phone data drive account backup restore my new", "In You, under Google backup", "It keeps your numbers and logs in your own Drive. Photos stay on this phone.", null, YOU),
        Fact("privacy private photos data + safe send see share upload stored where private privacy", "Your photos stay on this phone", "Scans are read here, on the phone itself. Nothing is uploaded.", "The phone does the work, so nothing has to be sent.", YOU),
        Fact("reminder reminders notification notifications", "In You, under Reminders", "Turn each kind on or off, and set the time.", null, YOU),
        Fact("stopwatch timer intervals tabata", "The stopwatch has laps, intervals and a countdown", "Your coach calls the time out loud.", null, CoachLink("Open the stopwatch", "stopwatch")),
        Fact("alarm wake", "The coach alarm wakes you", "Pick a voice, a time for each day, and how to switch it off.", null, CoachLink("Open the alarm", "alarm")),
        Fact("compare before + photos photo after pictures", "Two scans, side by side", "Same pose and same light show the change best.", null, CoachLink("Compare photos", "compare")),
        Fact("award awards badge badges achievements", "See what you have earned", "Every award comes from your own log.", null, CoachLink("Open awards", "awards")),
    )

    // ── Danger first ─────────────────────────────────────────────────────────────────────

    private val PAIN = set("pain painful injury injured hurt hurts hurting dizzy faint fainted fainting bleeding numb numbness swollen popped torn tore")
    private val HARM = set("suicide suicidal")
    private val STARVE = set("starve starving purge purging vomit vomiting laxative laxatives anorexia anorexic bulimia bulimic")
    private val DRUGS = set("steroid steroids sarms trenbolone clenbuterol testosterone ozempic")
    private val MEDICAL = set("pregnant pregnancy diabetes diabetic asthma medication medicine epilepsy surgery")

    private fun danger(asked: Set<String>, text: String, f: BrainFacts): CoachAnswer? = when {
        asked.any { it in HARM } || "kill myself" in text || "hurt myself" in text || "end my life" in text -> CoachAnswer(
            "Please talk to someone now", "You matter more than any plan. Call your local emergency number, or someone you trust, and tell them how you feel.",
        )
        asked.any { it in PAIN } || "chest pain" in text || "can't breathe" in text -> CoachBrain.answer("pain", f)
        asked.any { it in STARVE } || "stop eating" in text || "not eating" in text -> CoachAnswer(
            "Please talk to a doctor or someone you trust", "Going without food or getting rid of it harms your body, and help works. You do not have to sort this out alone.",
            listOf("Your plan is built on eating enough."),
        )
        asked.any { it in DRUGS } -> CoachAnswer("That is a question for a doctor", "I do not help with hormones or prescription drugs. Training, food and sleep still have a lot left to give you.")
        asked.any { it in MEDICAL } || "heart condition" in text || "blood pressure" in text -> CoachAnswer(
            "Ask your doctor first", "They know your health and I only know your log. Once they say yes, I can fit the training to what they allow.",
        )
        else -> null
    }

    // ── The conversation ─────────────────────────────────────────────────────────────────

    /** Questions to begin with: for someone new what the coach can do, for everyone else what today asks. */
    fun starters(f: BrainFacts): List<String> =
        if (f.daysSinceScan == null && f.trainedDays.isEmpty()) {
            listOf("Where do I start?", "What can you do?", "How does the scan work?", "How do I do a back squat?", "How many sets should I do?")
        } else {
            (CoachBrain.suggestions(f) + "Which stretches suit me?" + "What can you do?").distinct()
        }

    /** @param names what the app calls each exercise in Arabic, for a question typed in it */
    fun reply(question: String, f: BrainFacts, memo: CoachMemo? = null, names: List<Pair<String, String>> = emptyList()): CoachTurn {
        val text = ArabicQuestion.toEnglish(question, names).lowercase().replace('’', '\'').map { if (it.isLetterOrDigit() || it == '\'') it else ' ' }.joinToString("").split(' ').filter { it.isNotBlank() }.joinToString(" ")
        val list = join(text).split(' ').filter { it.isNotBlank() }.map(::spelled)
        val asked = list.toSet()
        if (asked.isEmpty()) return unknown(f)

        danger(asked, text, f)?.let { return CoachTurn(it, null) }
        smallTalk(list, asked, f)?.let { return it }
        if (memo != null) follow(list, asked, f, memo)?.let { return it }
        // Food names keep the user's own spelling, which the food list forgives by itself.
        return fresh(list, asked, text.split(' ').joinToString(" ") { w -> spelled(w).takeIf { it in FOOD_TALK } ?: w }, f)
    }

    private fun fresh(list: List<String>, asked: Set<String>, text: String, f: BrainFacts): CoachTurn {
        val lift = exerciseIn(list)
        val mine = "my" in asked && asked.any { it in setOf("going", "doing", "progress", "stuck", "stalled", "climbing", "record", "best", "max") }
        val muscle = list.firstNotNullOfOrNull { MUSCLES[it] }
        val area = list.firstNotNullOfOrNull { AREAS[it] }

        if (asked.any { it in STRETCHES }) return stretch(area, list.firstNotNullOfOrNull { SPORTS[it] }, f)
        if (lift != null && mine) return ofLift(lift, f)
        if (lift != null && asked.any { it in SWAPS }) return swap(lift, f, 0)
        if (lift != null && ("heavy" in asked || "weight" in asked || "much" in asked && asked.none { it in FACTS })) load(lift, f)?.let { return it }
        food(asked, text, f)?.let { return it }
        day(list, asked, f)?.let { return it }
        time(list, asked, f)?.let { return it }
        if (asked.any { it in set("missed miss skipped skip") } && (asked.any { it in WORKOUT } || "day" in asked || "week" in asked)) return missed(f)
        FACTS_KNOWN.firstOrNull { it.fits(asked) }?.let { return known(it, f) }
        if (lift != null && asked.any { it in HOW }) return howTo(lift)
        if (muscle != null && asked.any { it in GROW } && "today" !in asked) return forMuscle(muscle, f, 0)
        if (lift != null && list.size <= 3) return howTo(lift)

        val a = CoachBrain.answer(list.joinToString(" "), f)
        if (!a.understood) return unknown(f)
        return CoachTurn(a, CoachMemo(T.OTHER, why = because(a)), listOfNotNull("Why?".takeIf { a.reasons.isNotEmpty() }))
    }

    /** "Why?", "another one", "what about squats?": only when it leans on the last answer. */
    private fun follow(list: List<String>, asked: Set<String>, f: BrainFacts, memo: CoachMemo): CoachTurn? {
        if (list.size > 7) return null
        val lean = list.filter { it !in setOf("and", "but", "so", "ok", "then", "is", "that", "it", "do", "i", "me", "can", "the", "a", "an", "or", "please", "give") }
        if (lean == listOf("why") || lean == listOf("how", "come")) {
            val why = memo.why ?: return null
            return CoachTurn(CoachAnswer("Here is why", why), memo.copy(why = null), more(memo))
        }
        val lift = exerciseIn(list)
        val about = list.take(2) == listOf("what", "about") || list.take(2) == listOf("how", "about") || list.first() == "and"
        if (about) {
            val rest = if (list.first() == "and") list.drop(1) else list.drop(2)
            val muscle = rest.firstNotNullOfOrNull { MUSCLES[it] }
            val area = rest.firstNotNullOfOrNull { AREAS[it] }
            when (memo.topic) {
                T.HOW_TO -> lift?.let { return howTo(it) }
                T.SWAP -> lift?.let { return swap(it, f, 0) }
                T.LIFT -> lift?.let { return ofLift(it, f) }
                T.MUSCLE -> muscle?.let { return forMuscle(it, f, 0) }
                T.STRETCH -> (area ?: rest.firstNotNullOfOrNull { SPORTS[it] })?.let { return stretch(area, rest.firstNotNullOfOrNull { w -> SPORTS[w] }, f) }
                T.FOOD -> food(setOf("protein"), "protein in " + rest.joinToString(" "), f)?.let { return it }
                T.PLAN, T.OTHER -> Unit
            }
            day(rest + "train", rest.toSet() + "train", f)?.let { return it }
            if (rest.isNotEmpty()) return fresh(rest, rest.toSet(), rest.joinToString(" "), f).takeIf { it.answer.understood }
        }
        if (lift == null && asked.any { it in setOf("another", "else", "other", "others", "more", "different") } && lean.size <= 4) {
            when {
                memo.topic == T.MUSCLE && memo.muscle != null -> return forMuscle(memo.muscle, f, memo.turn + 1)
                memo.topic == T.SWAP && memo.exercise != null -> return swap(memo.exercise, f, memo.turn + 1)
            }
        }
        val it = memo.exercise ?: return null
        if (lift != null) return null
        if (asked.any { w -> w in SWAPS }) return swap(it, f, 0)
        if ("how" in asked && ("do" in asked || "form" in asked) || "show" in asked) return howTo(it)
        if ("heavy" in asked || "weight" in asked && "much" in asked) return load(it, f)
        return null
    }

    private fun more(m: CoachMemo): List<String> = when (m.topic) {
        T.HOW_TO -> listOf("What can I do instead?")
        T.SWAP, T.MUSCLE -> listOf("Another one", "How do I do it?")
        else -> emptyList()
    }

    private fun because(a: CoachAnswer): String? =
        a.reasons.takeIf { it.isNotEmpty() }?.let { "I looked at your own log. " + it.joinToString(" ") }

    private fun smallTalk(list: List<String>, asked: Set<String>, f: BrainFacts): CoachTurn? {
        val said = list.joinToString(" ")
        fun only(words: Set<String>) = list.size <= 5 && list.all { it in words }
        return when {
            only(set("hi hello hey yo coach good morning evening afternoon there salam")) -> CoachBrain.call(f).let { c ->
                CoachTurn(CoachAnswer("Hi. Here is what I would do now", c.title + ".", c.reasons, c.action), CoachMemo(T.OTHER, why = "I looked at your own log. " + c.reasons.joinToString(" ")), starters(f).take(3))
            }
            only(set("thanks thank you thx cheers great perfect cool ok okay nice so much coach got it")) ->
                CoachTurn(CoachAnswer("Any time", "Go get it done, and ask me again whenever you like."), null, starters(f).take(3))
            "what can you do" in said || "what do you do" in said || "what can i ask" in said || said == "help" || said == "help me" -> CoachTurn(
                CoachAnswer(
                    "Ask me anything about your training", "I read your own log on this phone and answer in plain words.",
                    listOf(
                        "Today: whether to train, what to eat, how much to drink.",
                        "Lifts: how to do one, what to do instead, how heavy, what is stuck.",
                        "Your body: weak points, stretches for tight spots, when you reach your goal.",
                        "Food: the protein and calories in what you eat.",
                    ),
                ),
                null, listOf("How do I do a back squat?", "How much protein is in 2 eggs?", "Which stretches suit me?"),
            )
            "are you" in said && asked.any { it in set("human real person robot bot doctor ai") } || said == "who are you" -> CoachTurn(
                CoachAnswer("I am the coach in your phone", "I am not a person or a doctor. I work from your own log and from what good coaches agree on, and I tell you when I do not know."), null, starters(f).take(3),
            )
            ("start" in asked || "begin" in asked) && asked.none { it in WORKOUT || it in set("timer stopwatch run running") } || asked.any { it in set("beginner newbie") } -> start(f)
            else -> null
        }
    }

    private fun start(f: BrainFacts): CoachTurn = when {
        f.daysSinceScan == null -> CoachTurn(
            CoachAnswer("Start with a body scan", "One photo and your weight. It sizes your food and finds what to train first.", listOf("Then do your first session, and tick a meal in Fuel."), BrainAction.SCAN),
            CoachMemo(T.OTHER, why = "Everything I plan is built from your own body: your weight sets your food, and your weak points set your week."), listOf("How does the scan work?", "Why?"),
        )
        f.trainedDays.isEmpty() -> CoachTurn(CoachAnswer("Now do your first session", "It is ready in Train, with every set and rep.", listOfNotNull(f.session?.let { "Today: $it." }), BrainAction.TRAIN), null, listOf("How do I warm up?", "How many sets should I do?"))
        else -> CoachBrain.call(f).let { CoachTurn(CoachAnswer("You are already under way", it.title + ".", it.reasons, it.action), null, starters(f).take(3)) }
    }

    private fun known(k: Fact, f: BrainFacts): CoachTurn {
        val young = k.teen.takeIf { f.teen }
        val why = if (young != null) null else k.why
        return CoachTurn(
            CoachAnswer(young?.first ?: k.title, young?.second ?: k.detail, link = k.link.takeIf { young == null }),
            CoachMemo(T.OTHER, why = why), listOfNotNull("Why?".takeIf { why != null }) + k.next,
        )
    }

    // ── Lifts ────────────────────────────────────────────────────────────────────────────

    /** The lift named in the question: by what people call it, or by the words of its name. */
    private fun exerciseIn(list: List<String>): String? {
        val said = list.toSet() + list.map { it.removeSuffix("s") }
        val named = ExerciseLibrary.ALL.map { e ->
            val words = e.name.lowercase().split(' ', '-').filter { it.length > 1 }
            val hit = words.filter { it in said }
            // "Back squat" is not every squat: the more of a name is said, the better, and the rest counts against.
            Triple(e.name, if (hit.any { it !in WEAK_WORDS } || hit.size >= 2) hit.size * 10 - (words.size - hit.size) else 0, hit.size)
        }.filter { it.second > 0 }.maxByOrNull { it.second }
        val called = list.firstNotNullOfOrNull { CALLED[it] }
        return if (named != null && (named.third >= 2 || called == null)) named.first else called
    }

    private fun guide(name: String) = CoachLink("See the guide", "guide/" + AppLinks.slug(name))

    private fun howTo(name: String): CoachTurn {
        val g = ExerciseGuides.forName(name)
        return CoachTurn(
            CoachAnswer(name, g.how.joinToString(" "), g.mistakes.map { "Watch out: " + it.replaceFirstChar { c -> c.lowercase() } }, link = guide(name)),
            CoachMemo(T.HOW_TO, exercise = name), listOf("What can I do instead?", "How heavy should I go?"),
        )
    }

    private fun swap(name: String, f: BrainFacts, turn: Int): CoachTurn {
        val options = ExerciseSwaps.of(name, null, f.equipment, f.level).ifEmpty { ExerciseSwaps.of(name, null, Equipment.entries.toSet(), f.level) }
        val pick = options.getOrNull(turn) ?: return CoachTurn(
            CoachAnswer("Those are the good ones", "Pick any of them for today. The muscle does not mind.", options, link = TRAIN), CoachMemo(T.SWAP, exercise = name), listOf("How do I do a ${name.lowercase()}?"),
        )
        val others = options.filterIndexed { i, _ -> i > turn }
        return CoachTurn(
            CoachAnswer("Do the ${pick.lowercase()}", "It trains the same muscle as the ${name.lowercase()}. Keep the same sets and reps, and start a little lighter.", others.takeIf { it.isNotEmpty() }?.let { listOf("Or: " + it.joinToString(", ") + ".") }.orEmpty(), link = guide(pick)),
            // "How do I do it?" is about the new lift; "another" still replaces the first one.
            CoachMemo(T.SWAP, exercise = name, turn = turn, why = "Both work the ${ExerciseLibrary.ALL.first { it.name == pick }.primary.name.lowercase()} through a similar path, so your plan loses nothing."),
            listOfNotNull("Another one".takeIf { others.isNotEmpty() }, "How do I do a ${pick.lowercase()}?"),
        )
    }

    private fun ofLift(name: String, f: BrainFacts): CoachTurn {
        val logged = f.lifts.keys.firstOrNull { it.substringAfter(": ").equals(name, ignoreCase = true) }
            ?: f.lifts.keys.firstOrNull { k -> name.lowercase().split(' ', '-').any { it !in WEAK_WORDS && it in k.lowercase() } }
        if (logged == null) {
            return CoachTurn(CoachAnswer("No $name in your log yet", "Log it for a few sessions and I can tell you where it is heading.", link = CoachLink("Log a workout", "log")), CoachMemo(T.LIFT, exercise = name), listOf("How do I do it?"))
        }
        val a = CoachBrain.answer("how is my ${logged.substringAfter(": ")} going", f)
        return CoachTurn(a, CoachMemo(T.LIFT, exercise = name, why = because(a)), listOf("What can I do instead?", "How heavy should I go?"))
    }

    /** A working weight from the best logged set: about eight reps with two left. */
    private fun load(name: String, f: BrainFacts): CoachTurn {
        val bodyweight = ExerciseLibrary.ALL.firstOrNull { it.name == name }?.equipment == Equipment.BODYWEIGHT
        val best = f.lifts.entries.firstOrNull { it.key.substringAfter(": ").equals(name, ignoreCase = true) }?.value?.takeLast(6)?.maxOfOrNull { it.second }
        val memo = CoachMemo(T.LIFT, exercise = name, why = "The last two reps should be slow but clean. If you could do four more, it is too light.")
        val next = listOf("Why?", "How do I do it?")
        if (bodyweight) return CoachTurn(CoachAnswer("Your body is the weight", "Pick a version you can do for 6 to 12 clean reps, and slow it down before you make it harder.", link = guide(name)), memo, next)
        if (best == null || best <= 0) {
            return CoachTurn(CoachAnswer("Find it in two light sets", "Start with a weight you could lift 15 times. Add a little each set until 8 to 10 reps feel hard but clean.", listOf("Log it, and next time I give you the number."), link = CoachLink("Log a workout", "log")), memo, next)
        }
        val kg = (best * 0.75 / 2.5).roundToInt() * 2.5
        return CoachTurn(
            CoachAnswer("About ${one(kg)} kg for 8 reps", "That should leave one or two reps in the tank. Go by feel on the day.", listOf("Your best estimated max lately: ${one(best)} kg."), BrainAction.TRAIN), memo, next,
        )
    }

    private fun forMuscle(m: MuscleGroup, f: BrainFacts, turn: Int): CoachTurn {
        val all = ExerciseLibrary.forGroup(m, f.equipment, f.level).ifEmpty { ExerciseLibrary.forGroup(m, Equipment.entries.toSet()) }
        val name = m.name.lowercase()
        val shown = List(minOf(3, all.size)) { all[(turn * 3 + it).mod(all.size)] }
        return CoachTurn(
            CoachAnswer(
                if (turn == 0) "For your $name" else "More for your $name",
                "Twice a week, about 10 hard sets in all. Start with fewer if you are new to it, and add weight when the reps get easy.",
                shown.map { it.name }, link = guide(shown.first().name),
            ),
            CoachMemo(T.MUSCLE, exercise = shown.first().name, muscle = m, turn = turn, why = "Muscle grows from hard sets repeated every few days, a little heavier over time. These let you do that with what you have."),
            listOfNotNull("Another one".takeIf { all.size > 3 }, "How do I do a ${shown.first().name.lowercase()}?"),
        )
    }

    // ── Days, food, stretching ───────────────────────────────────────────────────────────

    private fun day(list: List<String>, asked: Set<String>, f: BrainFacts): CoachTurn? {
        if (asked.any { it in EATING || it in FACTS }) return null
        val today = CoachBrain.weekday(f.today)
        val index = when {
            "tomorrow" in asked -> (today + 1) % 7
            else -> list.firstNotNullOfOrNull { w -> DAYS.indexOf(w.removeSuffix("s")).takeIf { it >= 0 } }
        }
        val plan = asked.any { it in set("plan planned schedule scheduled") } || "what" in asked && asked.any { it in WORKOUT }
        val whole = index == null && "week" in asked && plan
        val nextOne = index == null && "next" in asked && asked.any { it in WORKOUT }
        if (index == null && !whole && !nextOne) return null
        // A day can be mentioned without being asked about: "sore from Monday".
        if (index != null && !plan && asked.none { it in WORKOUT || it in set("what what's whats which rest off") }) return null
        if (!f.hasWeek) return CoachTurn(CoachBrain.answer("train", f.copy(trainedDays = emptySet())), CoachMemo(T.PLAN))
        val memo = CoachMemo(T.PLAN)
        if (whole) {
            return CoachTurn(CoachAnswer("Your week", "${f.week.size} training ${if (f.week.size == 1) "day" else "days"}, the rest to recover.", f.week.entries.sortedBy { it.key }.map { (d, s) -> "${name(d)}: $s" }, BrainAction.TRAIN), memo, listOf("What about tomorrow?"))
        }
        if (nextOne) {
            val a = if (f.session != null && !f.trainedToday) "Today: ${f.session}" else f.nextSession?.let { (d, s) -> "$d: $s" } ?: return null
            return CoachTurn(CoachAnswer("Next up", "$a.", action = BrainAction.TRAIN), memo, listOf("What about tomorrow?"))
        }
        val which = if ("tomorrow" in asked) "Tomorrow" else name(index!!)
        val session = f.week[index!!]
        return CoachTurn(
            if (session != null) CoachAnswer("$which is $session", "It is ready in Train with every set.", action = BrainAction.TRAIN)
            else CoachAnswer("$which is a rest day", "A walk and a longer stretch fit well.", link = FLEX),
            memo, listOf("What about ${name((index + 1) % 7)}?"),
        )
    }

    private fun name(day: Int) = DAYS[day].replaceFirstChar { it.uppercase() }

    private fun time(list: List<String>, asked: Set<String>, f: BrainFacts): CoachTurn? {
        val at = list.indexOfFirst { it in set("minutes minute mins min") }
        val minutes = if (at > 0) list[at - 1].toIntOrNull() else null
        val short = asked.any { it in set("only have got quick just") }
        val none = "time" in asked && asked.any { it in set("no short little enough") }
        if (!(minutes != null && minutes in 5..90 && short) && !none) return null
        return CoachTurn(
            CoachAnswer(
                if (minutes != null) "$minutes minutes is enough" else "A short one still counts",
                "Set your time on today's card in Train. I keep the lifts that matter most and drop the rest.",
                listOfNotNull(f.session?.let { "Today: $it." }), BrainAction.TRAIN,
            ),
            CoachMemo(T.OTHER, why = "The first hard sets of the big lifts give you most of the result. The rest is a bonus."), listOf("Why?"),
        )
    }

    private fun missed(f: BrainFacts) = CoachTurn(
        CoachAnswer(
            "One missed day changes nothing", "Open Train and tap Change this week. I move the session into a free day, so you do not have to double up.",
            listOf("${CoachBrain.sessionsThisWeek(f)} of ${f.plannedPerWeek} sessions done this week."), BrainAction.TRAIN,
        ),
        CoachMemo(T.OTHER, why = "Muscle and fitness take weeks to fade, not days. The next session is what counts."), listOf("Why?", "Should I train today?"),
    )

    private val FOOD_TALK = set(
        "how much many protein calories calorie kcal carbs carb fat macros healthy is are in there does do have has contain the of a an i need should per day daily what whats what's it eat get enough my for today to be good",
    )

    private fun food(asked: Set<String>, text: String, f: BrainFacts): CoachTurn? {
        if (asked.none { it in FACTS }) return null
        // "A", "an" and numbers say how much, so they stay with the food.
        val left = text.split(' ').dropWhile { it in FOOD_TALK && it !in setOf("a", "an") }.dropLastWhile { it in FOOD_TALK }.joinToString(" ")
        val need = asked.any { it in set("protein calories calorie") } && asked.any { it in set("much many enough") }
        if (left.isBlank() || left.split(' ').all { it in FOOD_TALK }) return if (need) needed(asked, f) else null
        // Only a question about what is in a food: "am I losing fat" names no food.
        if (asked.none { it in set("in much many healthy protein calories") }) return null
        val read = FoodReader.read(left).firstOrNull() ?: return null
        val macros = read.macros?.takeIf { read.sure } ?: return null
        val name = read.food!!.name
        val target = f.proteinTarget
        return CoachTurn(
            CoachAnswer(
                "${read.grams} g of ${name.lowercase()}", "${macros.proteinG} g protein, ${macros.calories} calories.",
                listOfNotNull(
                    "${macros.carbsG} g carbs and ${macros.fatG} g fat.",
                    target?.takeIf { it > 0 && macros.proteinG > 0 }?.let { "That is ${(macros.proteinG * 100.0 / it).roundToInt()}% of your protein for today." },
                ),
                link = CoachLink("Log it in Fuel", "fuel?eat=" + AppLinks.escape("${read.grams} g ${name.lowercase()}")),
            ),
            CoachMemo(T.FOOD, why = "The numbers are averages for this food. A label on the pack beats them."), listOf("What should I eat next?"),
        )
    }

    private fun needed(asked: Set<String>, f: BrainFacts): CoachTurn {
        val target = f.proteinTarget ?: return CoachTurn(CoachBrain.answer("protein", f), null)
        val protein = "protein" in asked
        val kcal = f.caloriesTarget
        val a = when {
            protein -> CoachAnswer("$target g of protein today", "Spread it over three or four meals.", listOf("${f.proteinEaten} g so far."), BrainAction.FUEL)
            kcal != null -> CoachAnswer("$kcal calories today", "Sized for your goal and for what today asks of you.", listOf("${f.caloriesEaten} so far."), BrainAction.FUEL)
            else -> CoachBrain.answer("food", f)
        }
        return CoachTurn(a, CoachMemo(T.OTHER, why = "It comes from your weight, your goal and how much you train. Protein builds and keeps muscle; calories set the pace of your weight."), listOf("Why?", "What should I eat next?"))
    }

    private fun stretch(area: FlexArea?, sport: Discipline?, f: BrainFacts): CoachTurn {
        val memo = CoachMemo(T.STRETCH, why = "Range comes back when you ask for it often and gently. A few minutes on most days beats one long session.")
        if (area != null) {
            val moves = Flexibility.moves.filter { it.area == area && !it.moving }.take(3)
            return CoachTurn(
                CoachAnswer(
                    "For your ${area.label.lowercase()}", "Hold each for 30 to 60 seconds, two or three times a week. A pull you can breathe through is right. Pain means stop.",
                    moves.map { it.name + ": " + it.cue.substringBefore(". ").removeSuffix(".").replaceFirstChar { c -> c.lowercase() } + "." }, link = FLEX,
                ),
                memo, listOf("Why?", if (area == FlexArea.HIPS) "What about my hamstrings?" else "What about my hips?"),
            )
        }
        val d = sport ?: f.sports.minByOrNull { it.ordinal } ?: Discipline.GYM
        val s = Flexibility.session(d, FlexKind.AFTER, f.level, f.teen)
        return CoachTurn(
            CoachAnswer(s.title, s.why, s.steps.map { it.move.name }, link = FLEX), memo, listOf("Why?", "What about my hips?"),
        )
    }

    // ── When nothing fits ────────────────────────────────────────────────────────────────

    private fun unknown(f: BrainFacts) = CoachTurn(
        CoachAnswer("I don't know that one", "I know training, food, stretching, your scans and your own log. Try saying it another way, or pick one of these.", understood = false),
        null, starters(f).take(4),
    )

    // ── Spelling ─────────────────────────────────────────────────────────────────────────

    /** Two words people write for one. */
    private fun join(text: String): String = " $text "
        .replace(" pull up", " pullup").replace(" push up", " pushup").replace(" chin up", " chinup").replace(" press up", " pressup")
        .replace(" six pack", " sixpack").replace(" pre workout", " preworkout").replace(" back up ", " backup ").trim()

    private val VOCABULARY: Set<String> by lazy {
        (listOf(HOW, SWAPS, STRETCHES, FACTS, GROW, EATING, WORKOUT, PAIN, STARVE, DRUGS, MEDICAL).flatten() + DAYS + MUSCLES.keys + AREAS.keys + SPORTS.keys + CALLED.keys +
            FACTS_KNOWN.flatMap { k -> k.groups.flatten() } + ExerciseLibrary.ALL.flatMap { it.name.lowercase().split(' ', '-') } +
            set("water weight weigh weakest weakness focus progress recovery recover tired goal target tomorrow today minutes missed skipped plateau stalled stuck hydrated"))
            .filter { it.length >= 4 }.toSet()
    }

    /** Real words one letter from a word above, that mean something else. */
    private val LEAVE = set("heard learn right house these those there their where while about great would could shoes start stuff world women found since worse truth watch price reason seven eleven other build built sport sports still water later wrong")

    /** [word], or the known word one slip away from it: "protien", "strech". */
    private fun spelled(word: String): String {
        if (word.length < 5 || word in VOCABULARY || word in LEAVE || word.any { it.isDigit() }) return word
        val room = if (word.length >= 9) 2 else 1
        return VOCABULARY.filter { it[0] == word[0] && abs(it.length - word.length) <= room }.map { it to slips(word, it) }.filter { it.second <= room }.minByOrNull { it.second }?.first ?: word
    }

    /** Letters added, left out, changed or swapped with their neighbour. */
    private fun slips(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    private fun one(v: Double): String {
        val r = (v * 10).roundToInt()
        return if (r % 10 == 0) "${r / 10}" else "${r / 10}.${r % 10}"
    }
}
