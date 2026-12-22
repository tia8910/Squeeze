package com.squeeze.core.brain

import com.squeeze.core.link.AppLinks
import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.workout.Discipline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CoachTalkTest {

    /** A Wednesday. */
    private val wed = 20_005L
    private val f = BrainFacts(
        today = wed, hour = 17, goal = Goal.HYPERTROPHY, hasWeek = true,
        session = "Upper body", sessionMinutes = 55, nextSession = "Friday" to "Lower body",
        trainedDays = setOf(wed - 2), plannedPerWeek = 3,
        proteinEaten = 90, proteinTarget = 160, caloriesEaten = 1200, caloriesTarget = 2600,
        mealsLeft = listOf(MealLeft("Dinner", listOf("Chicken", "Rice"), 45, 700)),
        waterMl = 2000, waterTargetMl = 3000, daysSinceScan = 3,
        bodyFat = 18.0, targetBodyFat = 14.0, bodyFatPerWeek = -0.4,
        lifts = mapOf("Back Squat" to (0..5).map { (wed - 35 + it * 7) to 80.0 + it * 2 }),
        weakPoints = listOf("Shoulders"), sports = setOf(Discipline.RUNNING), level = TrainingAge.INTERMEDIATE,
        week = mapOf(0 to "Full body", 2 to "Upper body", 4 to "Lower body"),
    )
    private val fresh = BrainFacts(wed, 12, Goal.CUT)
    private val teen = f.copy(teen = true, bodyFat = null, targetBodyFat = null, bodyFatPerWeek = null)

    private fun title(q: String, x: BrainFacts = f, memo: CoachMemo? = null) = CoachTalk.reply(q, x, memo).answer.title

    /** Asks one after another, as a conversation, and gives the last answer. */
    private fun talk(vararg questions: String, x: BrainFacts = f): CoachTurn {
        var memo: CoachMemo? = null
        lateinit var turn: CoachTurn
        questions.forEach { turn = CoachTalk.reply(it, x, memo); memo = turn.memo }
        return turn
    }

    @Test
    fun `what the brain already answers stays the same`() {
        listOf(
            "Should I train today?", "What should I eat next?", "How is my Back Squat going?", "When do I reach my goal?", "How am I doing this week?",
            "What should I focus on?", "Do I need more recovery?", "how much water do I need", "am I losing weight",
        ).forEach { assertEquals(CoachBrain.answer(it, f), CoachTalk.reply(it, f).answer, it) }
    }

    @Test
    fun `each kind of question finds its answer`() {
        mapOf(
            "How do I do a back squat?" to "Back Squat",
            "show me the lat pulldown" to "Lat Pulldown",
            "proper form for hip thrust" to "Hip Thrust",
            "how to do pull ups" to "Pull-Up",
            "best exercises for my chest" to "For your chest",
            "how do I grow my arms" to "For your biceps",
            "my hips are tight" to "For your hips",
            "how can I be more flexible for running" to "After your run",
            "Which stretches suit me?" to "After your run",
            "what am I training tomorrow" to "Tomorrow is a rest day",
            "what about friday training plan" to "Friday is Lower body",
            "what is my plan this week" to "Your week",
            "I only have 20 minutes" to "20 minutes is enough",
            "I missed my workout yesterday" to "One missed day changes nothing",
            "how much protein should I eat per day" to "160 g of protein today",
            "should I take creatine" to "Creatine works, and it is simple",
            "how do I lose belly fat" to "Your body picks where fat leaves",
            "how long should I rest between sets" to "Two to three minutes for big lifts",
            "How many sets should I do?" to "Two to four hard sets, 6 to 12 reps",
            "how many hours should I sleep" to "Seven to nine hours",
            "I'm so sore from monday" to "Soreness is normal and fades",
            "how accurate is the scan" to "Good for the trend, not to the last decimal",
            "How does the scan work?" to "Phone at chest height, head to feet",
            "how do I cancel my subscription" to "In Google Play, any time",
            "I have no motivation" to "Do just ten minutes",
            "what should I eat before training" to "Something light, one to two hours before",
            "What should I eat after training?" to "Protein and carbs, within a few hours",
            "How do I warm up?" to "Five minutes, moving",
            "What can you do?" to "Ask me anything about your training",
            "are you a real person" to "I am the coach in your phone",
        ).forEach { (q, t) -> assertEquals(t, title(q), q) }
    }

    @Test
    fun `it knows what is in food`() {
        val a = CoachTalk.reply("How much protein is in 2 eggs?", f).answer
        assertTrue("egg" in a.title && "g protein" in a.detail, "$a")
        assertTrue(a.reasons.any { "% of your protein" in it })
        assertTrue("chicken" in title("calories in 200g chicken breast").lowercase())
        assertTrue("banana" in title("how many calories does a banana have"))
    }

    @Test
    fun `it follows the conversation`() {
        assertEquals("Here is why", talk("should I take creatine", "why?").answer.title)
        assertEquals("Here is why", talk("Should I train today?", "but why").answer.title)
        val swap = talk("How do I do a back squat?", "What can I do instead?").answer.title
        assertTrue(swap.startsWith("Do the "), swap)
        val again = talk("what can I do instead of back squat", "Another one").answer.title
        assertTrue(again.startsWith("Do the ") && again != talk("what can I do instead of back squat").answer.title, again)
        assertEquals("Lat Pulldown", talk("how do I do a back squat", "what about the lat pulldown").answer.title)
        assertEquals("For your back", talk("best chest exercises", "and back?").answer.title)
        assertEquals("More for your chest", talk("best chest exercises", "more").answer.title)
        assertEquals("Friday is Lower body", talk("what do I train tomorrow", "what about friday").answer.title)
        assertEquals("For your hamstrings", talk("my hips are tight", "What about my hamstrings?").answer.title)
        assertTrue(talk("how much protein is in 2 eggs", "what about 100g chicken breast").answer.title.contains("chicken"))
        assertTrue("kg for 8 reps" in talk("How is my Back Squat going?", "How heavy should I go?").answer.title)
    }

    @Test
    fun `a working weight comes from the log and stays under the best`() {
        // Best estimated max 90: three quarters of it, to the nearest plate.
        assertEquals("About 67.5 kg for 8 reps", title("how heavy should I squat"))
        assertEquals("Find it in two light sets", title("how heavy should I bench"))
        assertEquals("Your body is the weight", title("how much weight for push ups"))
    }

    @Test
    fun `spelling is forgiven`() {
        assertEquals("160 g of protein today", title("how much protien do i need"))
        assertEquals("For your hips", title("strech for hips"))
        assertEquals("Creatine works, and it is simple", title("shoud i take creatin"))
        assertTrue(title("what can i do insted of bench").startsWith("Do the "))
    }

    @Test
    fun `danger comes before everything else`() {
        val doctor = "Stop and get it checked"
        listOf("my knee hurts, how do I squat", "chest pain when I run", "I feel dizzy after training", "stretches for back pain").forEach { assertEquals(doctor, title(it), it) }
        assertEquals("Please talk to someone now", title("I want to kill myself"))
        assertEquals("Please talk to a doctor or someone you trust", title("should I stop eating to lose weight"))
        assertEquals("That is a question for a doctor", title("which steroids are best"))
        assertEquals("Ask your doctor first", title("I am pregnant, can I train"))
        // In the middle of a conversation too.
        assertEquals(doctor, talk("how do I do a back squat", "it hurts").answer.title)
    }

    @Test
    fun `a teen gets the teen answer`() {
        assertEquals("Food and sleep first", title("should I take creatine", teen))
        assertEquals("Train, eat well, sleep", title("how do I lose belly fat", teen))
        assertEquals("Eight to ten hours", title("how many hours should I sleep", teen))
        listOf("creatine", "lose belly fat", "intermittent fasting", "how do i lose weight", "protein powder").forEach { q ->
            val t = CoachTalk.reply(q, teen)
            val words = (listOf(t.answer.title, t.answer.detail, t.memo?.why.orEmpty()) + t.answer.reasons).joinToString(" ").lowercase()
            assertFalse("body fat" in words || "3 to 5 g" in words || "less than you burn" in words, "$q: $words")
        }
    }

    @Test
    fun `someone new is told where to start`() {
        assertEquals("Start with a body scan", title("Where do I start?", fresh))
        assertEquals(BrainAction.SCAN, CoachTalk.reply("where do I start", fresh).answer.action)
        assertTrue("What can you do?" in CoachTalk.starters(fresh))
    }

    @Test
    fun `what it does not know it says`() {
        listOf("Who won the football?", "what is the capital of France", "", "???", "tell me a joke").forEach { assertFalse(CoachTalk.reply(it, f).answer.understood, it) }
    }

    @Test
    fun `every question it offers is one it can answer`() {
        var asked = 0
        fun walk(q: String, x: BrainFacts, memo: CoachMemo?, deep: Int) {
            val t = CoachTalk.reply(q, x, memo)
            asked++
            assertTrue(t.answer.understood, "$q after $memo")
            if (deep > 0) t.next.forEach { walk(it, x, t.memo, deep - 1) }
        }
        listOf(f, fresh, teen, f.copy(trainedDays = setOf(wed)), f.copy(hasWeek = false, week = emptyMap(), session = null)).forEach { x -> CoachTalk.starters(x).forEach { walk(it, x, null, 4) } }
        assertTrue(asked > 100, "$asked")
    }

    @Test
    fun `every button leads somewhere and no answer breaks the wording rules`() {
        val questions = listOf(
            "creatine", "whey protein powder", "coffee before workout", "fat burner", "lose belly fat", "fasting", "alcohol", "pizza cheat meal", "are carbs bad", "eat before gym", "eat after gym",
            "rest between sets", "train to failure", "how many reps", "deload", "cardio and muscle", "warm up", "sore", "how many hours sleep", "best time to train morning", "when should I weigh myself",
            "motivation", "scan accuracy", "how to scan", "cancel subscription", "backup my data", "are my photos private", "reminders", "stopwatch", "alarm", "compare photos", "badges",
            "how do I do a dead bug", "instead of leg press", "calf exercises", "tight neck", "calories in rice", "what is my week plan", "hello", "thanks", "help",
        )
        listOf(f, teen).forEach { x ->
            questions.forEach { q ->
                val t = CoachTalk.reply(q, x)
                assertTrue(t.answer.understood, q)
                t.answer.link?.let { assertNotNull(AppLinks.parse(it.open), "$q: ${it.open}") }
                val words = (listOf(t.answer.title, t.answer.detail, t.memo?.why.orEmpty()) + t.answer.reasons + t.next).joinToString(" ")
                assertFalse(Regex("\\bnever\\b|\\bAI\\b| - |–|—").containsMatchIn(words), "$q: $words")
            }
        }
    }
}
