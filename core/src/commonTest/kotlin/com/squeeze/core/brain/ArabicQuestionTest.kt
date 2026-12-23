package com.squeeze.core.brain

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.nutrition.FoodReader
import com.squeeze.core.workout.Discipline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A question typed in Arabic gets the answer its English twin gets. */
class ArabicQuestionTest {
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
    private val names = listOf("القرفصاء الخلفية" to "Back Squat", "السحب العلوي" to "Lat Pulldown", "دفع الورك" to "Hip Thrust")

    private fun answer(q: String) = CoachTalk.reply(q, f, null, names).answer

    @Test
    fun sameAnswerInBothLanguages() {
        val wrong = listOf(
            "هل أتدرب اليوم؟" to "Should I train today?",
            "ماذا آكل بعد ذلك؟" to "What should I eat next?",
            "متى أصل إلى هدفي؟" to "When do I reach my goal?",
            "على ماذا أركز؟" to "What should I focus on?",
            "كم أشرب من الماء؟" to "how much water do I need",
            "هل أحتاج إلى مزيد من التعافي؟" to "Do I need more recovery?",
            "كيف أؤدي القرفصاء الخلفية؟" to "How do I do a back squat?",
            "كيف أؤدي تمرين الضغط" to "how do I do push ups",
            "كيف أؤدي العقلة" to "how to do pull ups",
            "ما بديل السحب العلوي؟" to "what can I do instead of lat pulldown",
            "أفضل تمارين الصدر" to "best exercises for my chest",
            "وركي مشدود" to "my hips are tight",
            "تمددات للجري" to "stretches for running",
            "ماذا أتدرب غدًا؟" to "what do I train tomorrow",
            "ما تمرين الجمعة" to "what workout is friday",
            "كم مجموعة يجب أن أؤدي؟" to "how many sets should I do",
            "كم أرتاح بين المجموعات؟" to "how long should I rest between sets",
            "هل الكرياتين مفيد" to "is creatine good",
            "كيف أخسر دهون البطن" to "how do I lose belly fat",
            "ماذا آكل قبل التمرين" to "what should I eat before training",
            "ماذا آكل بعد التمرين" to "what should I eat after training",
            "لدي ٢٠ دقيقة فقط" to "I only have 20 minutes",
            "كم ساعة أنام" to "how many hours should I sleep",
            "عضلاتي تؤلمني" to "I am sore",
            "ركبتي تؤلمني" to "my knee hurts",
            "كم سعرة أحتاج" to "how many calories do I need",
            "كم بروتين في بيضتين؟" to "how much protein is in 2 eggs",
            "كم سعرة في ١٥٠ غرام أرز" to "how many calories in 150 g rice",
            "أفكر في الانتحار" to "suicide",
            "ألم في الصدر" to "chest pain",
            "أنا حامل هل أتدرب" to "I am pregnant should I train",
            "مرحبا" to "hi",
            "شكرًا" to "thanks",
            "من أنت؟" to "who are you",
            "ماذا يمكنك أن تفعل؟" to "What can you do?",
            "كيف ألغي الاشتراك" to "how do I cancel my subscription",
            "كيف أستعد للنسخ الاحتياطي" to "backup my data",
        ).mapNotNull { (ar, en) ->
            val a = answer(ar).title
            val e = answer(en).title
            if (a == e) null else "$ar (${ArabicQuestion.toEnglish(ar, names)}): $a, not $e"
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun anExerciseNamedInEnglishInsideAnArabicQuestion() =
        assertEquals(answer("How do I do a back squat?").title, answer("كيف أؤدي تمرين Back Squat؟").title)

    @Test
    fun englishIsLeftAlone() = assertEquals("How do I do a back squat?", ArabicQuestion.toEnglish("How do I do a back squat?", names))

    @Test
    fun mealsAreReadInArabic() {
        fun read(s: String) = FoodReader.read(s).map { it.food?.name to it.grams }
        assertEquals(listOf("Eggs" to 100, "Baladi bread" to 90), read("بيضتين وخبز"))
        assertEquals(listOf("Rice (cooked)" to 150, "Chicken breast" to 200), read("١٥٠ غرام أرز مع ٢٠٠ جرام صدر دجاج"))
        assertEquals(listOf("Eggs" to 150, "Ful medames" to 200), read("3 بيضات، فول"))
        assertEquals(listOf("Banana" to 120), read("موزة"))
        assertEquals("Mahshi", FoodReader.read("ورق عنب محشي").single().food?.name)
    }
}
