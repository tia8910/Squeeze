package com.squeeze.core.story

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YourStoryTest {

    private val start = 20_000L

    private fun input(teen: Boolean = false) = StoryInput(
        today = start + 75,
        scans = listOf(
            StoryScan(start, "p0"),
            StoryScan(start + 14),
            StoryScan(start + 28, "p1"),
            StoryScan(start + 56, "p2"),
            StoryScan(start + 70),
        ),
        bodyFat = listOf(start to 24.0, start + 14 to 23.4, start + 28 to 22.8, start + 56 to 21.7, start + 70 to 21.9),
        weight = listOf(start to 82.0, start + 28 to 80.5, start + 70 to 79.6),
        lean = listOf(start to 62.3, start + 28 to 62.1, start + 70 to 62.2),
        workoutDays = (0 until 12).map { start + 2 + it * 5L },
        records = listOf(StoryRecord(start + 20, "Bench press"), StoryRecord(start + 40, "Squat")),
        streakWeeks = 3,
        targetBodyFat = 18.0,
        targetEpochDay = start + 75 + 70,
        teen = teen,
    )

    @Test
    fun `no scans means an empty story`() {
        val story = YourStory.build(StoryInput(today = start, scans = emptyList(), workoutDays = listOf(start)))
        assertTrue(story.empty)
        assertEquals(1, story.workouts)
    }

    @Test
    fun `chapters run oldest first from day one to the goal`() {
        val story = YourStory.build(input())
        val kinds = story.chapters.map { it.kind }
        assertEquals(ChapterKind.DAY_ONE, kinds.first())
        assertEquals(ChapterKind.AHEAD, kinds.last())
        assertTrue(story.chapters.zipWithNext().all { (a, b) -> a.epochDay <= b.epochDay })
        assertTrue(ChapterKind.FIRST_WORKOUT in kinds)
        assertTrue(ChapterKind.TODAY in kinds)
        assertTrue(ChapterKind.STREAK in kinds)
    }

    @Test
    fun `day one carries the first numbers and photo`() {
        val day = YourStory.build(input()).chapters.first()
        assertEquals(start, day.epochDay)
        assertEquals("p0", day.photoId)
        assertEquals(listOf("Body fat", "Weight", "Lean mass"), day.stats.map { it.label })
        assertEquals("24.0%", day.stats[0].text)
    }

    @Test
    fun `a month chapter for each full month with a photo pair`() {
        val months = YourStory.build(input()).chapters.filter { it.kind == ChapterKind.MONTH }
        assertEquals(listOf("Month 1", "Month 2"), months.map { it.title })
        val first = months[0]
        assertEquals(start + 28, first.epochDay)
        assertEquals("p0", first.beforePhotoId)
        assertEquals("p1", first.photoId)
        assertEquals("\u22121.2%", first.stats[0].deltaText)
        assertTrue(first.stats[0].improved)
    }

    @Test
    fun `each whole point lost gets a milestone and the lowest is a record`() {
        val story = YourStory.build(input())
        val fat = story.chapters.filter { it.kind == ChapterKind.FAT_MILESTONE }
        assertEquals(listOf("1% body fat down", "2% body fat down"), fat.map { it.title })
        assertEquals(start + 28, fat[0].epochDay)
        val lowest = story.chapters.single { it.kind == ChapterKind.LOWEST }
        assertEquals(start + 56, lowest.epochDay)
        assertTrue(lowest.record)
    }

    @Test
    fun `workout milestones and records`() {
        val story = YourStory.build(input())
        val ten = story.chapters.single { it.kind == ChapterKind.WORKOUT_MILESTONE }
        assertEquals("10 workouts", ten.title)
        assertEquals(start + 2 + 9 * 5L, ten.epochDay)
        val recs = story.chapters.filter { it.kind == ChapterKind.RECORD }
        assertEquals(listOf("First record", "New record"), recs.map { it.title })
        assertTrue(recs.all { it.record })
    }

    @Test
    fun `the goal ahead counts weeks and projects a line`() {
        val story = YourStory.build(input())
        val ahead = story.chapters.last()
        assertEquals(10, ahead.weeksLeft)
        assertEquals(2, story.projection.size)
        assertEquals(18.0, story.projection.last().second)
        assertTrue(ahead.coachLine.contains("10 weeks"))
    }

    @Test
    fun `the subtitle is built from the numbers`() {
        assertEquals("From 24.0% to 21.9% body fat, 12 workouts, 2 records", YourStory.build(input()).subtitle)
        assertEquals("Starting at 20.0% body fat, 1 workout", YourStory.subtitle(false, 20.0, 20.0, 1, 1, 0))
        assertEquals("Starting at 20.0% body fat", YourStory.subtitle(false, 20.0, 20.0, 1, 0, 0))
    }

    @Test
    fun `a teen story has no body fat, weight or goal`() {
        val story = YourStory.build(input(teen = true))
        val kinds = story.chapters.map { it.kind }
        assertFalse(ChapterKind.AHEAD in kinds)
        assertFalse(ChapterKind.FAT_MILESTONE in kinds)
        assertFalse(ChapterKind.LOWEST in kinds)
        assertTrue(story.chapters.all { ch -> ch.stats.none { it.label == "Body fat" || it.label == "Weight" } })
        assertNull(story.nowBodyFat)
        assertTrue(story.projection.isEmpty())
        assertEquals("5 check-ins, 12 workouts, 2 records", story.subtitle)
    }

    @Test
    fun `records are new bests by estimated one rep max`() {
        val records = YourStory.records(
            listOf(
                StorySet(1, "Squat", 100.0, 5),
                StorySet(3, "Squat", 100.0, 5),
                StorySet(5, "Squat", 105.0, 5),
                StorySet(2, "Bench", 60.0, 8),
                StorySet(6, "Bench", 60.0, 10),
            ),
        )
        assertEquals(listOf(StoryRecord(5, "Squat"), StoryRecord(6, "Bench")), records)
    }

    @Test
    fun `signed uses a true minus and no sign for zero`() {
        assertEquals("+1.5", YourStory.signed(1.5, 1))
        assertEquals("\u22120.4", YourStory.signed(-0.4, 1))
        assertEquals("0.0", YourStory.signed(-0.01, 1))
    }
}
