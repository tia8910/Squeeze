package com.squeeze.core.brain

import com.squeeze.core.link.AppLinks
import com.squeeze.core.model.Goal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FeatureGuideTest {
    private val facts = BrainFacts(
        today = 1000, hour = 15, goal = Goal.CUT, trainedDays = (0L..9L).map { 999 - it * 2 }.toSet(), proteinTarget = 150,
        bodyFat = 22.0, targetBodyFat = 15.0, weakPoints = listOf("Shoulders"),
        lifts = mapOf("Back Squat" to listOf(980L to 100.0, 985L to 99.0, 990L to 100.0, 995L to 98.0)),
    )

    @Test
    fun `recommends with a reason from the log`() {
        val r = FeatureGuide.recommend(facts, emptyMap(), pro = true, scans = 3)
        assertEquals(listOf(Feature.TYPE_FOOD, Feature.FORM), r.map { it.feature })
        assertTrue("Back Squat" in r[1].why)
    }

    @Test
    fun `without Pro only free places come up`() {
        val r = FeatureGuide.recommend(facts, emptyMap(), pro = false, scans = 3, limit = 9)
        assertTrue(r.isNotEmpty() && r.none { it.feature.pro })
    }

    @Test
    fun `what is used, put away or passed over makes way`() {
        val used = mapOf(Feature.TYPE_FOOD to FeatureUse(3, 995), Feature.FORM to FeatureUse(restUntil = 1040))
        val r = FeatureGuide.recommend(facts, used, true, 3)
        assertTrue(r.none { it.feature == Feature.TYPE_FOOD || it.feature == Feature.FORM })
        val tired = FeatureGuide.recommend(facts, mapOf(Feature.TYPE_FOOD to FeatureUse(shownDays = 3)), true, 3)
        assertTrue(tired.none { it.feature == Feature.TYPE_FOOD })
        // Forgotten for a month, it may come back.
        assertNotNull(FeatureGuide.recommend(facts, mapOf(Feature.TYPE_FOOD to FeatureUse(3, 900)), true, 3, 9).firstOrNull { it.feature == Feature.TYPE_FOOD })
    }

    @Test
    fun `a teen is not sent to body reads`() {
        val r = FeatureGuide.recommend(facts.copy(teen = true), emptyMap(), true, 5, 20).map { it.feature }
        assertTrue(r.none { it in setOf(Feature.PHYSIQUE, Feature.COMPARE, Feature.ROAD) })
    }

    @Test
    fun `every feature leads somewhere`() {
        for (x in Feature.entries) assertNotNull(AppLinks.parse(x.open), x.name)
    }
}
