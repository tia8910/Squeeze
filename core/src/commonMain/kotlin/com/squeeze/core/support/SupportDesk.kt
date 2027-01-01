package com.squeeze.core.support

import com.squeeze.core.brain.CoachLink
import com.squeeze.core.nutrition.FoodFinder.normalise
import kotlin.math.abs

/** What a problem is about, in the order the help screen shows them. */
enum class HelpTopic(val label: String) {
    BILLING("Plan and payment"),
    SCAN("Scans"),
    TRAINING("Training and timer"),
    FOOD("Food"),
    SOUND("Sound and reminders"),
    DATA("Backup and privacy"),
    APP("The app itself"),
}

/**
 * One known problem and how to fix it.
 *
 * @param id stays the same when the words change, so a request can name it
 * @param strong words that name this problem on their own; [weak] ones only add to them. Written in
 *   triple quotes: they are matched and not shown, so the translation check leaves them out.
 * @param raise false when our team is not the one who can help, as with an injury
 */
class HelpArticle internal constructor(
    val id: String,
    val topic: HelpTopic,
    val question: String,
    val steps: List<String>,
    val link: CoachLink? = null,
    val raise: Boolean = true,
    strong: String,
    weak: String = "",
) {
    internal val strong = strong.split(' ').filter { it.isNotEmpty() }.map(::normalise)
    internal val weak = weak.split(' ').filter { it.isNotEmpty() }.map(::normalise)
}

/** What the desk makes of a typed problem: the [best] answer, or none, and others near it. */
data class HelpReply(val best: HelpArticle?, val others: List<HelpArticle>)

/**
 * Help with the app itself, answered on the phone.
 *
 * Questions in English or Arabic are matched to a written answer by their words. When nothing
 * fits, or the answer did not solve it, the screen offers to write to the team: the desk says it
 * does not know and guesses nothing.
 */
object SupportDesk {

    /** Opens the subscription page of Google Play, which is not one of the app's own screens. */
    const val PLAY_SUBSCRIPTIONS = "play/subscriptions"

    private val PLAY = CoachLink("Open Google Play", PLAY_SUBSCRIPTIONS)
    private val YOU = CoachLink("Open You", "you")
    private val PRO = CoachLink("Open the Pro page", "pro")
    private val SCAN = CoachLink("Scan now", "scan")
    private val TRAIN = CoachLink("Open Train", "train")

    val ARTICLES: List<HelpArticle> = listOf(
        HelpArticle(
            "pain", HelpTopic.TRAINING, "I have pain or an injury",
            listOf("Stop the exercise now.", "See a doctor or a physiotherapist. This desk only helps with the app.", "For chest pain, fainting or trouble breathing, call emergency services."),
            raise = false,
            strong = """pain injury injured hurts hurting faint fainted وجع الم اصابه اصبت بيوجعني يوجعني""",
        ),

        HelpArticle(
            "cancel", HelpTopic.BILLING, "How do I cancel Pro?",
            listOf("Open Google Play and tap your picture.", "Choose Payments and subscriptions, then Subscriptions.", "Pick Squeeze Fit and tap Cancel. Pro stays on until the paid time ends."),
            PLAY, strong = """cancel unsubscribe الغاء الغي الغيه""", weak = """subscription subscribe pro plan اشتراك stop""",
        ),
        HelpArticle(
            "refund", HelpTopic.BILLING, "I want a refund",
            listOf("Google Play took the payment, so Google handles the refund.", "Open play.google.com on the same Google account and go to your order history.", "Find the order and tap Report a problem."),
            PLAY, strong = """refund استرداد استرجاع""", weak = """money back charged paid payment فلوس فلوسي مبلغ ترجيع""",
        ),
        HelpArticle(
            "locked", HelpTopic.BILLING, "I paid and something is still locked",
            listOf("Check that Google Play uses the account you paid with.", "Open the Pro page and tap Restore purchase.", "Close the app, open it again and wait a few seconds online."),
            PRO, strong = """locked purchase unlock مقفول مقفل شراء""", weak = """paid pay pro restore charged دفعت مدفوع اشتركت اشتراك برو""",
        ),
        HelpArticle(
            "charged", HelpTopic.BILLING, "The price or the charge looks wrong",
            listOf("The price you pay is the one Google Play shows before you confirm.", "Open Google Play to see your plan, the next date and the amount.", "An offer covers only the time written next to it. After that the normal price returns."),
            PLAY, strong = """price charge charged expensive bill invoice سعر اسعار خصم فاتوره اتخصم""", weak = """twice wrong paid money offer trial فلوس عرض مرتين زياده""",
        ),
        HelpArticle(
            "plan", HelpTopic.BILLING, "Change between monthly and yearly",
            listOf("Open the Pro page and choose the other plan.", "Google Play shows what you pay today before you confirm."),
            PRO, strong = """monthly yearly annual شهري سنوي""", weak = """change switch plan subscription تغيير اشتراك باقه""",
        ),
        HelpArticle(
            "code", HelpTopic.BILLING, "My promo code does not work",
            listOf("Codes are for new subscribers, and each works once.", "Open the Pro page and tap Have a code?", "If one plan refuses it, try the other plan."),
            PRO, strong = """code promo coupon voucher كود كوبون قسيمه""", weak = """redeem discount offer خصم عرض""",
        ),

        HelpArticle(
            "scan_wrong", HelpTopic.SCAN, "My body fat number looks wrong",
            listOf("Scan in fitted clothes, in even light, with the phone at chest height.", "Add the side photo too. It reads the waist better.", "Enter your waist from a tape measure once. Later scans use it.", "A photo can be a few points off. Follow the change from week to week."),
            SCAN, strong = """inaccurate accuracy accurate percent percentage دقيق دقه نسبه""", weak = """scan body fat number wrong result waist مسح دهون رقم غلط نتيجه خصر سكان""",
        ),
        HelpArticle(
            "scan_camera", HelpTopic.SCAN, "The scan does not take or read my photo",
            listOf("Allow the camera for Squeeze Fit in your phone's settings.", "Stand about three metres back, head to feet in the picture, on a plain background.", "Keep your arms a hand away from your body.", "Or tap the gallery button and pick photos you already have."),
            SCAN, strong = """camera photo photos picture كاميرا صوره صور""", weak = """scan read take open black dark allow permission مسح تقرا تلقط سودا سكان""",
        ),
        HelpArticle(
            "form", HelpTopic.SCAN, "Form coach or video check misses my reps",
            listOf("Put the phone on something steady, from the side, with your whole body in view.", "Use good light and keep other people out of the picture.", "Wear clothes that do not blend into the background."),
            CoachLink("Open the form coach", "form"), strong = """form video reps rep فيديو تكرار تكرارات عدات""", weak = """count coach check miss missed camera مدرب اداء يحسب عد""",
        ),

        HelpArticle(
            "split", HelpTopic.TRAINING, "Change my training days or my split",
            listOf("Open Train.", "Tap Change split.", "Pick your split and your days. The week is built again."),
            TRAIN, strong = """split schedule جدول تقسيم تقسيمه""", weak = """days change plan program week training edit ايام تغيير خطه برنامج تمرين اسبوع""",
        ),
        HelpArticle(
            "exercise", HelpTopic.TRAINING, "I can't find an exercise",
            listOf("Search by its English name, or by part of it.", "Look under the muscle it trains.", "Still missing? Type its name and tap Add."),
            CoachLink("Log a workout", "log"), strong = """exercise exercises search تمرين تمارين بحث""", weak = """find missing add found الاقي لاقي موجود اضيف ناقص""",
        ),
        HelpArticle(
            "timer", HelpTopic.TRAINING, "The stopwatch stops or stays silent",
            listOf("Allow notifications for Squeeze Fit. The timer uses one to keep running.", "Turn off battery saving for Squeeze Fit in your phone's settings.", "On the speaker, silent mode keeps the coach silent. With earbuds you hear the coach."),
            CoachLink("Open the stopwatch", "stopwatch"), strong = """stopwatch timer interval intervals countdown مؤقت ستوب تايمر""", weak = """stops stopped silent sound screen ساعه ايقاف بتقف صوت""",
        ),

        HelpArticle(
            "meal", HelpTopic.FOOD, "The meal scan got my food wrong",
            listOf("Put the whole plate inside the ring and hold the phone flat above it.", "Tap Not this? to change a food, and plus or minus to set its weight. Corrections are remembered.", "Sauces and oil do not show in a photo, so add them by hand."),
            CoachLink("Scan your meal", "meal"), strong = """meal plate food طبق وجبه اكل طعام""", weak = """scan wrong calories weight مسح غلط سعرات وزن""",
        ),
        HelpArticle(
            "calories", HelpTopic.FOOD, "My calories or protein target looks wrong",
            listOf("Open You and check your height, year of birth and sex.", "Check your goal and your target date.", "Save a new weight or scan. The plan follows your latest numbers."),
            YOU, strong = """calories calorie protein macros سعرات سعره بروتين""", weak = """target wrong plan high low هدف غلط خطه كتير قليل""",
        ),

        HelpArticle(
            "voice", HelpTopic.SOUND, "I can't hear the coach",
            listOf("Turn the media volume up while the coach talks.", "Open You, then Sound, and choose how much the coach talks.", "On the speaker, silent mode keeps the coach silent. With earbuds you hear the coach."),
            YOU, strong = """voice sound hear audio volume mute صوت اسمع سماعه""", weak = """coach silent quiet talk loud مدرب كوتش ساكت""",
        ),
        HelpArticle(
            "reminders", HelpTopic.SOUND, "Reminders do not arrive",
            listOf("Allow notifications for Squeeze Fit in your phone's settings.", "Open You, then Reminders, and check the time and the quiet hours.", "Tap Send me one now to test.", "Turn off battery saving for Squeeze Fit if they come late."),
            YOU, strong = """reminder reminders notification notifications notify اشعار اشعارات تذكير تنبيه""", weak = """late arrive time تيجي توصل وقت""",
        ),
        HelpArticle(
            "alarm", HelpTopic.SOUND, "The coach alarm did not ring",
            listOf("Open the alarm and check that it is on for that day.", "Allow alarms, notifications and full screen alerts for Squeeze Fit.", "Turn off battery saving for Squeeze Fit in your phone's settings."),
            CoachLink("Open the alarm", "alarm"), strong = """alarm wake منبه يصحيني""", weak = """ring rang morning رن صحاني الصبح""",
        ),

        HelpArticle(
            "backup", HelpTopic.DATA, "Google backup does not work",
            listOf("Open You, then Google backup.", "Tap Reconnect and allow Google Drive.", "Tap Back up now and stay online until it finishes.", "Check that your Google Drive has free space."),
            YOU, strong = """backup drive sync باكاب احتياطي احتياطيه درايف""", weak = """google fail failed save connect جوجل نسخه نسخ حفظ""",
        ),
        HelpArticle(
            "new_phone", HelpTopic.DATA, "Move my data to a new phone",
            listOf("On the old phone: You, Google backup, Back up now.", "On the new phone, sign in with the same Google account and choose Restore.", "Numbers and logs move. Photos stay on the old phone."),
            YOU, strong = """transfer migrate نقل انقل""", weak = """new phone data restore move lost device موبايل تليفون هاتف جديد بيانات بياناتي استرجاع""",
        ),
        HelpArticle(
            "password", HelpTopic.DATA, "I forgot my backup password",
            listOf("The password is known only to you, so nobody can open that backup without it.", "If you still have the old phone, open Google backup there and change the password.", "Then tap Back up now to save a copy with the new one."),
            YOU, strong = """password باسورد سر مرور""", weak = """forgot backup lost نسيت كلمه نسخه""",
        ),
        HelpArticle(
            "delete", HelpTopic.DATA, "Delete my data",
            listOf("You can delete single measurements and video checks inside the app.", "To delete everything on this phone, clear the app's storage in your phone's settings.", "Your backup is in your own Google Drive. In Drive settings, open Manage apps and delete Squeeze Fit's hidden data.", "Deleting does not cancel Pro. Cancel it in Google Play."),
            strong = """delete erase remove حذف امسح مسحها احذف""", weak = """data account everything photos بيانات بياناتي حساب كل""",
        ),
        HelpArticle(
            "screenshots", HelpTopic.DATA, "Screenshots are blocked",
            listOf("Open You, then Privacy.", "Turn on Allow screenshots."),
            YOU, strong = """screenshot screenshots سكرين لقطه سكرينشوت""", weak = """screen blocked capture شاشه ممنوع""",
        ),
        HelpArticle(
            "lock", HelpTopic.DATA, "Lock the app with my fingerprint",
            listOf("Set a screen lock on your phone first.", "Open You, then Privacy.", "Turn on Lock with your fingerprint."),
            YOU, strong = """fingerprint biometric face بصمه بصمتي""", weak = """lock app open قفل تطبيق""",
        ),

        HelpArticle(
            "crash", HelpTopic.APP, "The app closes or freezes",
            listOf("Update Squeeze Fit in Google Play.", "Restart your phone.", "Free some space if your phone is nearly full."),
            strong = """crash crashes crashed crashing freeze freezes frozen keeps يقفل بيقفل بيقف يعلق بيعلق يهنج بيهنج""", weak = """app close closes closed stops slow stuck open تطبيق بطيء لوحده فجاه""",
        ),
        HelpArticle(
            "language", HelpTopic.APP, "Change the app's language",
            listOf("Open You, then Language.", "Choose English or Arabic. Exercise names and the coach's voice stay in English."),
            YOU, strong = """language arabic english لغه عربي انجليزي""", weak = """change translate تغيير ترجمه""",
        ),
        HelpArticle(
            "units", HelpTopic.APP, "Use pounds, feet or inches",
            listOf("Squeeze Fit works in kg and cm for now.", "Want pounds? Tap Not solved and send it. Requests decide what we build next."),
            strong = """pounds lb lbs inches feet units رطل بوصه قدم وحدات""", weak = """kg cm change كيلو""",
        ),
        HelpArticle(
            "profile", HelpTopic.APP, "Change my goal, height or age",
            listOf("Open You. Your goal is at the top.", "Your height, year of birth and sex are on the plate under it. Tap one to change it."),
            YOU, strong = """height age goal profile طول عمر سن هدف هدفي""", weak = """change edit wrong تغيير اغير تعديل""",
        ),
    )

    fun article(id: String): HelpArticle? = ARTICLES.firstOrNull { it.id == id }

    /** The first questions offered under [topic]. */
    fun of(topic: HelpTopic): List<HelpArticle> = ARTICLES.filter { it.topic == topic && it.raise }

    /** Finds the answer to a problem typed in English or Arabic. */
    fun reply(text: String): HelpReply {
        val words = normalise(text).split(' ').filter { it.isNotEmpty() }
        // Pain is answered before anything else the words may mean.
        ARTICLES.filter { !it.raise }.firstOrNull { a -> words.any { w -> a.strong.any { same(w, it) } } }?.let { return HelpReply(it, emptyList()) }
        val scored = ARTICLES.filter { it.raise }.map { a ->
            a to a.strong.count { k -> words.any { same(it, k) } } * STRONG + a.weak.count { k -> words.any { same(it, k) } }
        }.filter { it.second >= ENOUGH }.sortedByDescending { it.second }
        // One clear word is an answer. Weak words alone only suggest.
        val best = scored.firstOrNull { it.second >= STRONG }
        return HelpReply(best?.first, scored.filter { it != best }.take(3).map { it.first })
    }

    /** Whether a typed [word] is the known one: as it is, with Arabic letters joined to it, or one slip away. */
    private fun same(word: String, known: String): Boolean {
        if (word == known) return true
        if (known.length < 4) return FRONTS.any { word == it + known }
        if (FRONTS.any { word == it + known }) return true
        val arabic = known[0] in '\u0621'..'\u064A'
        if (arabic) return FRONTS.any { f -> word.startsWith(f + known.removeSuffix("ه")) && word.length <= f.length + known.length + 2 }
        return known.length >= 6 && word[0] == known[0] && abs(word.length - known.length) <= 1 && oneSlip(word, known)
    }

    /** One letter added, left out, changed, or swapped with its neighbour. */
    private fun oneSlip(a: String, b: String): Boolean {
        val head = a.zip(b).takeWhile { (x, y) -> x == y }.size
        val x = a.drop(head)
        val y = b.drop(head)
        return x.drop(1) == y || y.drop(1) == x || x.drop(1) == y.drop(1) ||
            (x.length >= 2 && y.length >= 2 && x[0] == y[1] && x[1] == y[0] && x.drop(2) == y.drop(2))
    }

    private val FRONTS = listOf("ال", "و", "ب", "لل", "ل", "ف", "بال", "وال")
    private const val STRONG = 3
    private const val ENOUGH = 2
}
