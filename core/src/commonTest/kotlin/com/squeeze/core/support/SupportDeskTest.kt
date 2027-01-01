package com.squeeze.core.support

import com.squeeze.core.link.AppLinks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SupportDeskTest {

    private fun expect(vararg said: Pair<String, String>) {
        val wrong = said.mapNotNull { (q, id) -> SupportDesk.reply(q).best?.id.takeIf { it != id }?.let { "$q -> $it, not $id" } ?: if (SupportDesk.reply(q).best == null) "$q -> nothing" else null }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test
    fun englishProblemsFindTheirAnswer() = expect(
        "how do I cancel my subscription" to "cancel",
        "I want my money back, refund please" to "refund",
        "I paid but the plan is still locked" to "locked",
        "the promo code is refused" to "code",
        "the app keeps crashing" to "crash",
        "app freezes when I open it" to "crash",
        "my body fat percentage is wrong" to "scan_wrong",
        "camera is black when I scan" to "scan_camera",
        "backup failed" to "backup",
        "forgot my backup password" to "password",
        "I got no notifications" to "reminders",
        "alarm did not ring this morning" to "alarm",
        "can't hear the coach voice" to "voice",
        "can I use pounds" to "units",
        "move to a new phone, transfer my data" to "new_phone",
        "switch from monthly to yearly" to "plan",
    )

    @Test
    fun arabicProblemsFindTheirAnswer() = expect(
        "عايز الغي الاشتراك" to "cancel",
        "التطبيق بيقفل لوحده" to "crash",
        "التطبيق بيهنج" to "crash",
        "الكود مش شغال" to "code",
        "نسبة الدهون غلط" to "scan_wrong",
        "الكاميرا مش بتفتح" to "scan_camera",
        "مش سامع صوت المدرب" to "voice",
        "الإشعارات مش بتوصل" to "reminders",
        "المنبه مرنش" to "alarm",
        "عايز استرداد فلوسي" to "refund",
        "ازاي اغير اللغة" to "language",
        "نسيت الباسورد" to "password",
    )

    @Test
    fun aSlipOfTheFingerIsForgiven() = expect("refudn" to "refund", "notificatons do not come" to "reminders")

    @Test
    fun whatItDoesNotKnowItSays() {
        for (q in listOf("", "hello", "what is the capital of France", "ازيك", "the dog")) assertNull(SupportDesk.reply(q).best, q)
    }

    @Test
    fun painIsNotATicket() {
        for (q in listOf("my shoulder hurts, cancel my plan", "عندي وجع في كتفي")) {
            val a = assertNotNull(SupportDesk.reply(q).best)
            assertEquals("pain", a.id)
            assertTrue(!a.raise)
        }
    }

    @Test
    fun everyAnswerIsWholeAndItsButtonOpens() {
        assertEquals(SupportDesk.ARTICLES.size, SupportDesk.ARTICLES.map { it.id }.toSet().size)
        for (a in SupportDesk.ARTICLES) {
            assertTrue(a.steps.isNotEmpty() && a.steps.all { it.endsWith('.') || it.endsWith('?') }, a.id)
            val open = a.link?.open ?: continue
            assertTrue(open == SupportDesk.PLAY_SUBSCRIPTIONS || AppLinks.parse(open) != null, a.id)
        }
        for (t in HelpTopic.entries) assertTrue(SupportDesk.of(t).size >= 2, t.name)
    }

    @Test
    fun aTypedListedQuestionFindsItself() {
        val lost = SupportDesk.ARTICLES.filter { SupportDesk.reply(it.question).best?.id != it.id }.map { "${it.id} -> ${SupportDesk.reply(it.question).best?.id}" }
        assertTrue(lost.isEmpty(), lost.joinToString())
    }

    @Test
    fun theLetterSaysWhatWasTriedAndOnlyWhatWasAllowed() {
        val a = SupportDesk.article("backup")
        val n = SupportLetter.number(1_798_829_113_000)
        assertTrue(Regex("SQ-[2-9A-HJKMNP-Z]{6}").matches(n), n)
        assertNotEquals(n, SupportLetter.number(1_798_829_114_000))
        assertEquals("backup failed\nIt stops at the end", SupportLetter.words("backup failed", "It stops at the end"))
        assertEquals("same words", SupportLetter.words("same words", "same words "))
        assertEquals("x", SupportLetter.words(null, " x "))
        assertTrue(SupportLetter.words("a".repeat(5000), "b".repeat(5000)).length <= SupportLetter.MAX_TEXT)
        val details = SupportLetter.details(a, listOf("App: 8.2"))
        assertTrue("(backup)" in details && "App: 8.2" in details, details)
        assertEquals("", SupportLetter.details(null, emptyList()))
    }

    @Test
    fun aReplyIsToldOnceAndClearedWhenRead() {
        val sent = SupportRequest("SQ-ABC234", "t", "w", "d", 100, RequestState.SENT, ChatKey("i", "k"), seen = 1, told = 1)
        fun m(n: Long, team: Boolean) = ChatMessage(n, team, "x", 0)
        // The user's own message is not news.
        assertTrue(!sent.heard(listOf(m(2, false)), false).news)
        val told = sent.heard(listOf(m(2, false), m(3, true)), false)
        assertTrue(told.news && told.told == 3L && told.seen == 1L)
        val read = told.read(listOf(m(2, false), m(3, true)), false)
        assertTrue(!read.news && read.seen == 3L)
        assertTrue(!read.heard(emptyList(), false).news)
        assertEquals(RequestState.SOLVED, read.heard(emptyList(), true).state)
        // A new word opens it again.
        assertEquals(RequestState.SENT, read.heard(emptyList(), true).read(listOf(m(4, false)), false).state)
        assertTrue(sent.watched(114) && !sent.watched(115) && !sent.copy(chat = null).watched(100) && !sent.copy(state = RequestState.SOLVED).watched(100))
    }
}
