package com.squeeze.core.brain

import com.squeeze.core.model.Goal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoachBrainTest {

    /** A Wednesday. */
    private val wed = 20_005L

    private fun facts(hour: Int = 17) = BrainFacts(
        today = wed, hour = hour, goal = Goal.HYPERTROPHY, hasWeek = true,
        session = "Upper body", sessionMinutes = 55, nextSession = "Friday" to "Lower body",
        trainedDays = setOf(wed - 2), plannedPerWeek = 3,
        proteinEaten = 90, proteinTarget = 160, caloriesEaten = 1200, caloriesTarget = 2600,
        mealsLeft = listOf(MealLeft("Dinner", listOf("Chicken", "Rice", "Salad"), 45, 700)),
        waterMl = 2000, waterTargetMl = 3000, daysSinceScan = 3,
        bodyFat = 18.0, targetBodyFat = 14.0, bodyFatPerWeek = -0.4,
    )

    private fun climbing(from: Double = 80.0) = (0..5).map { (wed - 35 + it * 7) to from + it * 2.0 }
    private fun flat() = listOf(100.0, 104.0, 103.0, 102.0, 103.0).mapIndexed { i, v -> (wed - 28 + i * 7) to v }

    @Test
    fun theTestDayIsAWednesday() = assertEquals(2, CoachBrain.weekday(wed))

    @Test
    fun aPlannedSessionIsTheCall() {
        val c = CoachBrain.call(facts())
        assertEquals(CallKind.TRAIN, c.kind)
        assertEquals("Train: Upper body", c.title)
        assertTrue(c.reasons.isNotEmpty())
    }

    @Test
    fun onceTrainedTheCallMovesToProtein() {
        val c = CoachBrain.call(facts(19).copy(trainedDays = setOf(wed - 2, wed)))
        assertEquals(CallKind.PROTEIN, c.kind)
        assertEquals("Eat 70 g more protein", c.title)
        assertTrue(c.reasons.any { "dinner" in it })
    }

    @Test
    fun aRestDayIsNotCalledASession() {
        val c = CoachBrain.call(facts(13).copy(session = null, proteinEaten = 160))
        assertEquals(CallKind.REST, c.kind)
        assertTrue(c.reasons.any { "Lower body on Friday" in it })
    }

    @Test
    fun tiredMakesItLighterNotSkipped() {
        val c = CoachBrain.call(facts().copy(feel = Feel.TIRED))
        assertEquals(CallKind.EASY, c.kind)
    }

    @Test
    fun noScanComesBeforeEverything() =
        assertEquals(CallKind.SCAN, CoachBrain.call(facts().copy(daysSinceScan = null)).kind)

    @Test
    fun aDueScanWinsInTheMorningAndWaitsBehindTrainingLater() {
        assertEquals(CallKind.SCAN, CoachBrain.call(facts(8).copy(daysSinceScan = 8)).kind)
        assertEquals(CallKind.TRAIN, CoachBrain.call(facts(17).copy(daysSinceScan = 8)).kind)
    }

    @Test
    fun aWeekdayOftenMissedIsNamedOnlyWithEnoughWeeks() {
        val mondays = (0..8).map { wed - 2 - it * 7L }.toSet()
        assertEquals(0 to 8, CoachBrain.weekdayHabit(facts().copy(trainedDays = mondays)))
        assertTrue(CoachBrain.call(facts().copy(trainedDays = mondays)).reasons.any { "Wednesday" in it })
        assertNull(CoachBrain.weekdayHabit(facts()))
    }

    @Test
    fun aSteadyLiftGetsTheNextRoundNumber() {
        val l = assertNotNull(CoachBrain.liftForecast("Bench Press", climbing(), wed))
        assertEquals(95, l.milestone)
        assertEquals(2.0, l.perWeek, 0.01)
        assertTrue(l.inDays in 16..20)
    }

    @Test
    fun noForecastFromThreeSessionsOrAFlatLine() {
        assertNull(CoachBrain.liftForecast("Bench Press", climbing().take(3), wed))
        assertNull(CoachBrain.liftForecast("Bench Press", flat(), wed))
    }

    @Test
    fun questionsReachTheRightAnswer() {
        val f = facts().copy(lifts = mapOf("Barbell Bench Press" to flat(), "Back Squat" to climbing()), weakPoints = listOf("Shoulders"))
        assertEquals("Yes, train today", CoachBrain.answer("Should I train today?", f).title)
        assertEquals("Next is dinner", CoachBrain.answer("What should I eat next?", f).title)
        assertEquals("Barbell Bench Press has stalled", CoachBrain.answer("why is my bench stuck", f).title)
        assertEquals("Back Squat is climbing", CoachBrain.answer("How is my squat going?", f).title)
        assertEquals("You get there in about 2 months", CoachBrain.answer("When do I reach my goal?", f).title)
        assertEquals("1 of 3 sessions done", CoachBrain.answer("How am I doing this week?", f).title)
        assertEquals("Focus on your shoulders", CoachBrain.answer("What should I focus on?", f).title)
        assertEquals("1 litre to go", CoachBrain.answer("how much water do I need", f).title)
    }

    @Test
    fun everySuggestionIsUnderstood() {
        val f = facts().copy(lifts = mapOf("Barbell Bench Press" to flat(), "Back Squat" to climbing()), weakPoints = listOf("Shoulders"))
        listOf(f, f.copy(lifts = mapOf("Back Squat" to climbing())), f.copy(teen = true), BrainFacts(wed, 9, Goal.CUT)).forEach { x ->
            CoachBrain.suggestions(x).forEach { q -> assertTrue(CoachBrain.answer(q, x).understood, q) }
        }
    }

    @Test
    fun painIsSentToADoctorWhateverElseIsAsked() {
        val a = CoachBrain.answer("My knee hurts, should I train today and squat?", facts().copy(lifts = mapOf("Back Squat" to climbing())))
        assertEquals("Stop and get it checked", a.title)
    }

    @Test
    fun anUnknownQuestionIsSaidToBeOne() {
        assertFalse(CoachBrain.answer("Who won the football?", facts()).understood)
        assertFalse(CoachBrain.answer("  ", facts()).understood)
    }

    @Test
    fun noDateWithoutAPaceAndNoneWhenMovingAway() {
        assertEquals("Too early to put a date on it", CoachBrain.answer("when do i reach my goal", facts().copy(bodyFatPerWeek = null)).title)
        assertEquals("Not at this pace", CoachBrain.answer("when do i reach my goal", facts().copy(bodyFatPerWeek = 0.3)).title)
    }

    @Test
    fun aTeenHearsNothingAboutBodyFatOrTheScale() {
        val f = facts().copy(teen = true)
        listOf("when do i reach my goal", "how do i lose weight", "how am i doing", "am i losing fat").forEach { q ->
            val a = CoachBrain.answer(q, f)
            assertFalse((listOf(a.title, a.detail) + a.reasons).any { "body fat" in it.lowercase() || "kg a week" in it }, q)
        }
    }

    @Test
    fun anEmptyLogStillGetsAnswers() {
        val f = BrainFacts(wed, 12, Goal.CUT)
        listOf("train", "eat", "water", "goal", "stuck", "weak", "scan", "sleep", "progress", "weight").forEach { assertTrue(CoachBrain.answer(it, f).title.isNotBlank()) }
        assertEquals(BrainAction.SCAN, CoachBrain.call(f).action)
    }

    @Test
    fun daysAwayTurnIntoAShortWayBack() {
        val away = facts().copy(trainedDays = setOf(wed - 6, wed - 8))
        assertEquals(CallKind.COMEBACK, CoachBrain.call(away).kind)
        // On a rest day too, and not for someone who trains once a week or feels worn out.
        assertEquals(CallKind.COMEBACK, CoachBrain.call(away.copy(session = null)).kind)
        assertEquals(CallKind.TRAIN, CoachBrain.call(away.copy(plannedPerWeek = 1)).kind)
        assertEquals(CallKind.EASY, CoachBrain.call(away.copy(feel = Feel.TIRED)).kind)
        assertEquals("Yes, a short one", CoachBrain.answer("should i train today", away).title)
    }
}
