package com.squeeze.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class ArabicCountsTest {
    private fun check(from: String, to: String) = assertEquals(to, from.arabicCounts())

    @Test
    fun theWordFollowsItsNumber() {
        check("3 أيام", "3 أيام")
        check("10 حصص", "10 حصص")
        check("11 أيام", "11 يومًا")
        check("45 دقائق", "45 دقيقة")
        check("5 دقيقة", "5 دقائق")
        check("100 أيام", "100 يوم")
        check("103 أيام", "103 أيام")
        check("1,250 نقاط", "1,250 نقطة")
        check("0 حصص", "0 حصص")
    }

    @Test
    fun oneAndTwoAreWords() {
        check("1 أيام", "يوم واحد")
        check("1 حصص هذا الأسبوع", "حصة واحدة هذا الأسبوع")
        check("2 أيام", "يومان")
        check("بقي 2 أسابيع.", "بقي أسبوعين.")
        check("متأخر بـ 1 أيام", "متأخر بيوم واحد")
        // Another noun hangs on it, so the number stays.
        check("1 أيام تدريب", "1 يوم تدريب")
        check("2 حصص قوة", "2 حصص قوة")
    }

    @Test
    fun rangesAndMarksAreRead() {
        check("8 إلى 12 تكرارات", "8 إلى 12 تكرارًا")
        check("من 2 إلى 3 تكرارات", "من 2 إلى 3 تكرارات")
        check("\u206612\u2069 حصص", "\u206612\u2069 حصة")
        check("4 مجموعات · 90 ثوانٍ", "4 مجموعات · 90 ثانية")
    }

    @Test
    fun whatIsNotACountIsLeft() {
        check("2.5 أيام", "2.5 أيام")
        check("10:30 دقائق", "10:30 دقائق")
        check("أيام التدريب", "أيام التدريب")
        check("12 أيامنا", "12 أيامنا")
        check("75 كغ", "75 كغ")
        check("no arabic 3 days", "no arabic 3 days")
    }
}
