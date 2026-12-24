package com.squeeze.core

import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.MoveNames
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoveNamesTest {
    @Test
    fun exercise_names_are_known_in_any_capitals_and_in_the_plural() {
        listOf("Back Squat", "back squat", "Pull-ups", "Romanian Deadlift", "Cat and cow", "Planche", "Box jump", "Weighted pull-up", "Hollow body hold").forEach { assertTrue(MoveNames.isName(it), it) }
    }

    @Test
    fun a_sport_or_an_ordinary_word_is_not_an_exercise() {
        (Discipline.entries.map { it.label } + listOf("Warm-up", "Back", "Rest", "Balance", "Legs", "Core", "Push", "Pull", "Other", "Hold", "Any exercise", "Swimming")).forEach { assertFalse(MoveNames.isName(it), it) }
    }
}
