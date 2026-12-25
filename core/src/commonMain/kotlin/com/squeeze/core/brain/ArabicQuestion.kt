package com.squeeze.core.brain

import com.squeeze.core.nutrition.FoodFinder.normalise
import com.squeeze.core.text.latinDigits

/**
 * Reads a question typed in Arabic as the English words [CoachTalk] understands.
 *
 * It is not a translation anyone sees: only the words that carry the meaning are turned, whole
 * phrases before single words, with the joined letters of Arabic (و، ب، لـ، الـ، ـي، ـك) taken off
 * when a word is not known as it stands. What it does not know stays as typed, so a food keeps its
 * Arabic name for the food reader.
 */
object ArabicQuestion {

    fun isArabic(text: String): Boolean = text.any { it in '\u0621'..'\u064A' }

    /**
     * @param names what the app calls things in Arabic, with the English behind each: the exercises,
     *   so a name read on the screen is understood when typed
     */
    fun toEnglish(question: String, names: List<Pair<String, String>> = emptyList()): String {
        if (!isArabic(question)) return question
        val words = question.latinDigits().split(Regex("[\\s?؟!.,،؛:\"«»()]+")).filter { it.isNotBlank() }
        // "اليوم" is today and "يوم" is a day: read before the article is folded away.
        var text = words.joinToString(" ", " ", " ") { w -> WHOLE[letters(w)]?.let { "<$it>" } ?: plain(w).ifEmpty { w } }
        val said = names.map { (ar, en) -> ar.split(' ').joinToString(" ", transform = ::plain) to en } + PHRASES
        for ((ar, en) in said.sortedByDescending { it.first.length }) {
            if (ar.length >= 3 && " $ar " in text) text = text.replace(" $ar ", " <${en.replace(' ', '_')}> ")
        }
        return text.split(' ').filter { it.isNotBlank() }.joinToString(" ") { w ->
            if (w.startsWith("<")) w.drop(1).dropLast(1).replace('_', ' ') else word(w) ?: w
        }.replace(Regex(" +"), " ").trim()
    }

    /** One word without its article, also when "to the" is joined to it: للنسخ is نسخ. */
    private fun plain(w: String): String = normalise(w).let { if (it.startsWith("لل") && it.length > 4) it.drop(2) else it }

    /** Letter shapes folded, the article kept. */
    private fun letters(w: String): String = w.map { FOLD[it] ?: it }.filter { it !in '\u064B'..'\u0652' && it != 'ـ' }.joinToString("")

    private val FOLD = mapOf('أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ى' to 'ي', 'ة' to 'ه', 'ؤ' to 'و', 'ئ' to 'ي')

    private fun word(w: String): String? {
        WORDS[w]?.let { return it }
        for (front in FRONTS) {
            if (!w.startsWith(front) || w.length - front.length < 3) continue
            val bare = w.removePrefix(front)
            WORDS[bare]?.let { return it }
            for (end in ENDS) if (bare.endsWith(end) && bare.length - end.length >= 3) {
                val stem = bare.removeSuffix(end)
                (WORDS[stem] ?: WORDS[stem + "ه"] ?: stem.takeIf { it.endsWith("ت") }?.let { WORDS[it.dropLast(1) + "ه"] })?.let { return it }
            }
        }
        return null
    }

    private val FRONTS = listOf("", "ال", "لل", "بال", "وال", "و", "ف", "ب", "ل", "ك")
    private val ENDS = listOf("ي", "ك", "ه", "ها", "نا", "ين", "ان", "ات", "تي", "تك", "ا")

    private val WHOLE = mapOf(
        "اليوم" to "today", "النهارده" to "today", "الاثنين" to "monday", "الاتنين" to "monday", "الثلاثاء" to "tuesday", "الاربعاء" to "wednesday",
        "الخميس" to "thursday", "الجمعه" to "friday", "السبت" to "saturday", "الاحد" to "sunday", "الغدا" to "lunch", "الان" to "now",
    )

    private fun table(text: String): List<Pair<String, String>> = text.trim().lines().flatMap { line ->
        val (en, ar) = line.trim().split(" = ")
        ar.split("، ").map { said -> said.split(' ').joinToString(" ", transform = ::plain) to en }
    }

    private val PHRASES: List<Pair<String, String>> = table(
        """
        kill myself = أقتل نفسي، اقتل نفسي، إنهاء حياتي، أنهي حياتي، أريد أن أموت، عايز اموت
        hurt myself = أؤذي نفسي، إيذاء نفسي
        chest pain = ألم في الصدر، ألم الصدر، ألم في صدري، ألم بالصدر، وجع في صدري
        can't breathe = لا أستطيع التنفس، لا أستطيع أن أتنفس، صعوبة في التنفس، ضيق تنفس، مش قادر اتنفس
        not eating = لا آكل، توقفت عن الأكل، لا أتناول الطعام
        heart condition = مرض في القلب، مرض القلب، مشكلة في القلب، مريض قلب، مشاكل في القلب
        blood pressure = ضغط الدم، الضغط العالي، ضغط دم
        sore soreness = ألم العضلات، ألم في العضلات، ألم عضلي، وجع العضلات، عضلاتي تؤلمني، تكسير العضلات
        what can you do = ماذا يمكنك أن تفعل، ماذا تستطيع أن تفعل، ماذا تفعل، ما الذي يمكنك فعله، بماذا تساعدني، كيف تساعدني، ماذا أسألك
        who are you = من أنت، انت مين
        are you human = هل أنت إنسان، هل أنت حقيقي، هل أنت شخص، هل أنت روبوت، هل أنت طبيب
        where do i start = من أين أبدأ، كيف أبدأ، أبدأ منين، ابدأ ازاي
        good morning = صباح الخير
        good evening = مساء الخير
        hi = السلام عليكم، وعليكم السلام
        thank you = شكرا لك، شكرا جزيلا
        what about = ماذا عن، وماذا عن
        another one = واحد آخر، تمرين آخر، شيء آخر، غيره، بديل آخر
        instead = بدلا من ذلك، بدلا منه، بدلا من، بدل منه
        before training = قبل التمرين، قبل التدريب، قبل النادي
        after training = بعد التمرين، بعد التدريب، بعد النادي
        rest between sets = الراحة بين المجموعات، بين المجموعات، راحة بين المجموعات
        belly fat lose = دهون البطن، دهون بطني، الكرش، حرق البطن، تنحيف البطن
        fat burner = حارق الدهون، حارق دهون، حوارق الدهون
        protein powder = مسحوق البروتين، بودرة البروتين، بروتين باودر، مخفوق البروتين
        energy drinks caffeine training = مشروبات الطاقة، مشروب الطاقة
        warm up = الإحماء قبل، أقوم بالإحماء
        best time train = أفضل وقت للتمرين، أفضل وقت للتدريب، أفضل وقت، أنسب وقت
        when weigh = متى أزن نفسي، أزن نفسي، قياس الوزن
        accurate scan = دقة المسح، المسح دقيق
        scan meal food = مسح الوجبة، تصوير الوجبة، تصوير الطعام، صورة الطعام، مسح الطعام
        backup data = النسخ الاحتياطي، نسخة احتياطية، نسخ احتياطي
        stopwatch = ساعة الإيقاف، ساعة إيقاف
        bench press = ضغط الصدر، ضغط الصدر بالبار، البنش، بنش برس، البنش برس
        overhead press = الضغط فوق الرأس، ضغط الكتف
        romanian deadlift = الرفعة الرومانية، ديدليفت روماني
        deadlift = الرفعة المميتة، الرفعة الميتة، ديدليفت
        back squat = القرفصاء الخلفية، سكوات خلفي
        front squat = القرفصاء الأمامية، سكوات أمامي
        bulgarian split squat = القرفصاء البلغارية
        pushup = تمرين الضغط، تمارين الضغط، البوش اب، بوش اب
        pullup = بول اب، تمرين العقلة
        lat pulldown = السحب العلوي، سحب علوي
        hip thrust = دفع الورك، هيب ثرست
        glute bridge = جسر الأرداف
        calf raise = رفع السمانة
        lateral raise = الرفع الجانبي، رفرفة جانبية، الرفرفة الجانبية
        leg press = ضغط الساقين، ليج برس
        leg curl = ثني الساقين
        leg extension = مد الساقين
        face pull = سحب الحبل نحو الوجه، سحب الوجه
        hamstrings = الفخذ الخلفي، الفخذ الخلفية، العضلة الخلفية
        quads = الفخذ الأمامي، الفخذ الأمامية
        my goal reach when = متى أصل إلى هدفي، متى أحقق هدفي، متى أبلغ هدفي
        what do i focus weak = على ماذا أركز، ما الذي أركز عليه، نقاط ضعفي، نقاط الضعف
        how am i doing this week = كيف أدائي هذا الأسبوع، كيف أبلي هذا الأسبوع، كيف أسبوعي
        eat next = آكل بعد ذلك، آكل الآن، وجبتي التالية، الوجبة التالية
        """,
    ).sortedByDescending { it.first.length }

    private val WORDS: Map<String, String> = table(
        """
        how do = كيف، ازاي، إزاي
        how much = كم، قد إيه، كام
        when = متى، إمتى
        why = لماذا، ليه
        what = ماذا، ما، ايه، إيه، أي، أيّ
        which = أيهما
        where = أين، فين
        is = هل
        should = يجب، ينبغي
        need = أحتاج، احتاج، محتاج
        in = في
        i = أنا
        my have = لدي، عندي
        and = و
        then = ثم
        only = فقط، بس
        do = أؤدي، أعمل، أفعل، ألعب، أنفذ، أداء، طريقة
        show form = أرني، اشرح، شرح، وضح، ورّيني
        my going = يسير، تسير، يتقدم، تتقدم، تقدمي، ماشي
        stuck = ثابت، ثابتة، عالق، عالقة، متوقف، متوقفة، توقف، واقف
        progress = تقدم، تطور، نتائج
        doing progress = أبلي، حالي
        train = أتدرب، أتمرن، تدريب، تمرن، تدرب، أتمرّن
        exercise = تمرين
        exercises = تمارين
        session = حصة، حصص
        gym = جيم، نادي
        day = يوم، أيام
        tomorrow = غدا، غدًا، بكرة
        week = أسبوع، أسابيع
        plan = خطة، جدول، برنامج
        next = التالي، القادم، تالي، قادم، قادمة، تالية
        missed = فاتني، فاتتني، فوّت، فوت، ضاع
        minutes = دقيقة، دقائق
        time = وقت
        eat food = آكل، أكل، أتناول، طعام، غذاء
        meal = وجبة، وجبات
        breakfast = فطور، إفطار، فطار
        lunch = غداء
        dinner = عشاء
        snack = سناك
        protein = بروتين
        calories = سعرات، سعرة، كالوري
        carbs = كربوهيدرات، كارب، نشويات
        fat = دهون
        healthy = صحي، صحية
        water = ماء، مياه، ميه
        drink = أشرب، شرب
        goal = هدف
        reach = أصل، أبلغ، أحقق
        weight = وزن
        lose = أخسر، خسارة، أنزل، إنقاص، أنحف، تنحيف
        gain = زيادة، أزيد، تضخيم
        cut = تنشيف
        weak = ضعف، ضعيفة، ضعيف
        focus = أركز، تركيز
        recovery = تعاف، تعافي، استشفاء، أتعافى
        rest = راحة، أرتاح، أستريح
        tired = متعب، متعبة، تعبان، إرهاق، مرهق
        sleep = نوم، أنام
        pain = ألم، آلام، يؤلمني، تؤلمني، وجع، موجوع
        injury = إصابة، مصاب، تمزق
        dizzy = دوخة، دوار، إغماء
        swollen = تورم، متورم
        bleeding = نزيف
        numb = خدر، تنميل
        scan = مسح
        photo = صورة
        photos = صور
        camera = كاميرا
        accurate = دقيق، دقيقا، دقة
        work = يعمل، تعمل، يشتغل
        instead = بديل، بدائل، أستبدل، بدل، بدلا
        busy = مشغول، مشغولة
        stretch = تمدد، تمددات، إطالة، إطالات، مرونة، أتمدد
        tight = مشدود، مشدودة، متيبس، متيبسة، تيبس
        chest = صدر
        back = ظهر، ضهر
        shoulders = كتف، أكتاف، كتفين، كتفان
        biceps = بايسبس، باي
        arms = ذراع، ذراعين، أذرع
        triceps = ترايسبس، تراي
        legs = ساق، ساقين، أرجل، رجل
        thighs = فخذ، أفخاذ
        glutes = أرداف، مؤخرة
        calves = سمانة، سمانات
        abs = بطن
        core = جذع
        neck = رقبة
        wrists = معصم، معصمين، رسغ
        hips = ورك، وركين، حوض
        ankles = كاحل
        squat = قرفصاء، سكوات
        pullup = عقلة
        pushup = ضغط
        dips = متوازي، ديبس
        row = تجديف
        plank = بلانك
        crunch = كرنش
        lunge = طعن، لانجز
        build = أبني، بناء، أكبّر، تكبير، أقوي، تقوية، أنمي
        muscle = عضلات، عضلة، عضل
        heavy = ثقيل، ثقيلا، أثقل
        best = أفضل، أحسن
        creatine = كرياتين
        whey powder = واي
        caffeine = كافيين
        coffee = قهوة
        detox = ديتوكس
        fasting eat = صيام، أصوم
        alcohol = كحول، خمر، بيرة
        cheat = غش
        junk = جنك
        bread = خبز، عيش
        rice = أرز، رز
        bad = مضر، سيئ، سيئة
        fattening = تسمن، يسمن
        before = قبل
        after = بعد
        between = بين
        sets = مجموعة، مجموعات
        reps = تكرار، تكرارات، عدات
        failure = فشل
        deload = ديلود
        cardio = كارديو
        warmup before = إحماء، تسخين
        hours = ساعة، ساعات
        morning = صباح، صباحا
        evening = مساء، ليل، ليلا
        motivation = حافز، تحفيز، دافع
        lazy = كسول، كسلان، ملل
        cancel = إلغاء، ألغي
        subscription = اشتراك
        restore phone = استعادة
        privacy = خصوصية
        reminders = تذكير، تذكيرات
        notifications = إشعارات، إشعار
        alarm = منبه
        compare photos = مقارنة، أقارن
        awards = جوائز، جائزة، أوسمة
        start = أبدأ، البداية، بداية
        beginner = مبتدئ، مبتدئة
        hi = مرحبا، أهلا، سلام، هاي
        thanks = شكرا، متشكر، ممتاز، رائع
        help = مساعدة، ساعدني
        another = آخر، أخرى، غير
        running = جري، ركض، الركض، أركض
        cycling = دراجة، دراجات
        swimming = سباحة
        yoga = يوغا، يوجا
        pilates = بيلاتس
        calisthenics = كاليسثنكس
        hybrid = هايبرد، هجين، الهجين
        hyrox = هايروكس، هيروكس
        football = كرة
        tennis = تنس، بادل
        boxing = ملاكمة
        climbing = تسلق
        suicide = انتحار، أنتحر، الانتحار
        vomit = تقيؤ، أتقيأ، استفراغ
        starve = تجويع، أجوع نفسي
        laxatives = ملينات، ملين
        steroids = ستيرويد، ستيرويدات، منشطات، هرمونات، هرمون
        testosterone = تستوستيرون
        pregnant = حامل، حمل
        diabetes = سكري
        asthma = ربو
        medicine = دواء، أدوية
        epilepsy = صرع
        surgery = جراحة، عملية
        """,
    ).toMap()
}
