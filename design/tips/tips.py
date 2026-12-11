# Daily tips, English and Egyptian Arabic side by side. Generates DailyTips.kt and the ar.json entries.
import json
from collections import OrderedDict
I = lambda n: '⁦' + n + '⁩'
B = {
    'morning': ("Start the morning routine", "ابدأ تمارين الصبح"),
    'fuel': ("See your meals", "شوف وجباتك"),
    'train': ("Open today's session", "افتح تمرين النهارده"),
    'scan': ("Start body analysis", "ابدأ تحليل الجسم"),
    'form': ("Start the form coach", "ابدأ مع كوتش الأداء"),
    'physique': ("Start the physique check", "ابدأ فحص العضلات"),
    'alarm': ("Set the coach alarm", "اظبط منبه الكوتش"),
    'story': ("See your week", "شوف أسبوعك"),
}
# (open, hook, teaser, title, [3 points], how) each as (en, ar)
T = [
 ('morning', ("Doing the vacuum every morning?", "بتعمل فاكيوم كل يوم الصبح ولا لا؟"),
  ("Here's what it does for you.", "تعالا اقولك فايدته ايه"),
  ("The morning vacuum", "فاكيوم الصبح"),
  [("Trains the deep core muscle that holds your belly in", "بيقوّي العضلة العميقة اللي بتشد بطنك لجوه"),
   ("A flatter waist over the weeks", "وسط أنحف مع الأسابيع"),
   ("Better posture and a steadier lower back", "وقفة أحسن وضهر أثبت")],
  ("On an empty stomach, breathe all the air out, pull your navel to your spine and hold 20 seconds. Three times.",
   "على معدة فاضية، طلّع كل النفس، اسحب سرتك لضهرك واثبت "+I("20")+" ثانية. "+I("3")+" مرات.")),
 ('fuel', ("How much protein is in your breakfast?", "فطارك فيه بروتين قد ايه؟"),
  ("Under 25 g? Here is what you are missing.", "أقل من "+I("25")+" جرام؟ تعالا اقولك بتخسر ايه"),
  ("Protein first thing", "البروتين من أول اليوم"),
  [("Keeps you full until lunch", "بيشبعك لحد الغدا"), ("Feeds your muscles after the night's fast", "بيغذي عضلك بعد صيام الليل"), ("Fewer cravings in the evening", "نفسك تقل على الأكل بالليل")],
  ("Eggs, Greek yogurt, or foul with an egg. Aim for 25 to 40 g.", "بيض، زبادي يوناني، أو فول ببيضة. خلّيها من "+I("25")+" لـ "+I("40")+" جرام.")),
 (None, ("Had water since you woke up?", "شربت مية من ساعة ما صحيت؟"),
  ("One glass now changes your whole morning.", "كوباية دلوقتي تفرق في يومك كله"),
  ("Water before coffee", "المية قبل القهوة"),
  [("You wake up a little dehydrated", "بتصحى وجسمك ناشف شوية"), ("Sharper focus and more energy", "تركيز أعلى وطاقة أكتر"), ("Easier to tell hunger from thirst", "تفرق بين الجوع والعطش")],
  ("A big glass as soon as you wake, then one with every meal.", "كوباية كبيرة أول ما تصحى، وواحدة مع كل وجبة.")),
 (None, ("How many hours did you sleep?", "نمت كام ساعة امبارح؟"),
  ("Under 7? Your fat loss feels it.", "أقل من "+I("7")+"؟ حرق الدهون بيتأثر"),
  ("Sleep is training too", "النوم تمرين برضه"),
  [("Short sleep raises hunger the next day", "قلة النوم بتجوّعك تاني يوم"), ("Your muscles repair while you sleep", "عضلك بيتصلح وانت نايم"), ("More strength in your next session", "قوة أكتر في التمرين الجاي")],
  ("The same bedtime every night, and the phone away 30 minutes before.", "نفس ميعاد النوم كل يوم، وسيب الموبايل قبلها بـ "+I("30")+" دقيقة.")),
 (None, ("Did you walk today?", "اتمشيت النهارده؟"),
  ("Steps can do more than an extra workout.", "المشي ممكن يعمل أكتر من تمرين زيادة"),
  ("Steps burn more than you think", "الخطوات بتحرق أكتر ما انت فاكر"),
  [("Burns fat without raising hunger much", "بتحرق دهون من غير ما تجوّعك"), ("Helps you recover between sessions", "بتساعدك ترتاح بين التمارين"), ("Lowers stress", "بتقلل التوتر")],
  ("A 10 minute walk after every meal.", "تمشية "+I("10")+" دقايق بعد كل وجبة.")),
 ('train', ("Did you lift more than last week?", "شلت أكتر من الأسبوع اللي فات؟"),
  ("This one rule builds muscle.", "القاعدة دي هي اللي بتبني العضل"),
  ("A little more every week", "زوّد حاجة بسيطة كل أسبوع"),
  [("Muscle grows when the work gets harder", "العضل بيكبر لما الشغل يصعب"), ("One more rep counts as progress", "عدّة زيادة تتحسب تقدم"), ("Your coach suggests the next weight", "الكوتش بيقولك الوزن الجاي")],
  ("Beat last week by one rep or a small plate.", "اكسر الأسبوع اللي فات بعدّة أو بطارة صغيرة.")),
 ('scan', ("Same time for every body analysis?", "بتحلل جسمك في نفس الميعاد كل مرة؟"),
  ("That is what makes your progress real.", "ده اللي بيخلي تقدمك حقيقي"),
  ("Same spot, same light", "نفس المكان ونفس النور"),
  [("Food and water change how you look through the day", "الأكل والمية بيغيروا شكلك طول اليوم"), ("A fair comparison shows the real change", "المقارنة العادلة بتبين التغيير الحقيقي"), ("Morning before eating is best", "الصبح قبل الأكل أحسن وقت")],
  ("Same day, same time, same place, same clothes.", "نفس اليوم، نفس الساعة، نفس المكان، نفس اللبس.")),
 ('train', ("Rushing your rest between sets?", "بتستعجل الراحة بين المجموعات؟"),
  ("Longer rest can build more muscle.", "الراحة الأطول ممكن تبني عضل أكتر"),
  ("Rest to grow", "ارتاح عشان تكبر"),
  [("More strength on the next set", "قوة أكتر في المجموعة الجاية"), ("More total work in the session", "شغل أكتر في التمرين كله"), ("Two to three minutes on the big lifts", "دقيقتين لـ "+I("3")+" في التمارين الكبيرة")],
  ("Let the rest ring finish before your next set.", "سيب دايرة الراحة تخلص قبل المجموعة الجاية.")),
 ('fuel', ("Vegetables with lunch today?", "فيه خضار مع غدا النهارده؟"),
  ("They keep you full for fewer calories.", "بيشبعوك بسعرات أقل"),
  ("Half the plate green", "نص الطبق خضار"),
  [("More food for fewer calories", "أكل أكتر بسعرات أقل"), ("Better digestion", "هضم أحسن"), ("Steadier energy all afternoon", "طاقة ثابتة طول بعد الضهر")],
  ("Fill half your plate with salad or cooked vegetables.", "املا نص طبقك سلطة أو خضار مطبوخ.")),
 ('form', ("Is your squat deep enough?", "الـ Squat بتاعك نازل كفاية؟"),
  ("Let the coach check it in 30 seconds.", "خلي الكوتش يشوفه في "+I("30")+" ثانية"),
  ("Form before weight", "الأداء قبل الوزن"),
  [("Fewer injuries", "إصابات أقل"), ("The right muscles do the work", "العضلات الصح هي اللي بتشتغل"), ("Your lifts climb faster", "أوزانك بتطلع أسرع")],
  ("Prop your phone up and do ten squats with the form coach.", "سند الموبايل واعمل "+I("10")+" Squats مع كوتش الأداء.")),
 (None, ("Stretching before or after training?", "بتعمل إطالة قبل التمرين ولا بعده؟"),
  ("The answer changes how strong you feel.", "الإجابة بتفرق في قوتك"),
  ("Move before, stretch after", "حركة قبل، وإطالة بعد"),
  [("Moving warm up gets your joints ready", "الإحماء المتحرك بيجهز مفاصلك"), ("Long holds before lifting can sap strength", "الثبات الطويل قبل الحديد ممكن يقلل قوتك"), ("Stretching after helps you relax", "الإطالة بعد التمرين بتريّحك")],
  ("Five minutes of leg swings, arm circles and light sets first. Hold stretches after.", "خمس دقايق مرجحة رجل ولف دراع ومجموعات خفيفة الأول. والإطالة بعد.")),
 ('fuel', ("Eating enough on rest days?", "بتاكل كفاية في أيام الراحة؟"),
  ("Your muscles grow on those days.", "عضلك بيكبر في الأيام دي"),
  ("Rest days build muscle", "أيام الراحة بتبني العضل"),
  [("Repair happens between sessions", "التصليح بيحصل بين التمارين"), ("Protein matters every day", "البروتين مهم كل يوم"), ("Fewer carbs, same protein", "كربوهيدرات أقل، ونفس البروتين")],
  ("Keep protein the same on rest days and trim the carbs a little.", "خلي البروتين زي ما هو في أيام الراحة وقلل الكربوهيدرات شوية.")),
 (None, ("Feeling sore today?", "عضلك واجعك النهارده؟"),
  ("Here is how to bounce back faster.", "تعالا اقولك ترجع أسرع ازاي"),
  ("Move through the soreness", "اتحرك مع الوجع"),
  [("Light movement brings blood to the muscle", "الحركة الخفيفة بتجيب دم للعضلة"), ("Soreness fades faster than with full rest", "الوجع بيروح أسرع من الراحة الكاملة"), ("Sore does not mean you trained better", "الوجع مش معناه إنك اتمرنت أحسن")],
  ("A 20 minute walk or an easy bike ride, then good sleep.", "تمشية "+I("20")+" دقيقة أو عجلة خفيفة، وبعدها نوم كويس.")),
 ('fuel', ("Snacking at night?", "بتاكل حاجات بالليل؟"),
  ("A small change stops it.", "تغيير صغير يوقفها"),
  ("Beat the night cravings", "اغلب جوع الليل"),
  [("Enough protein in the day cuts cravings", "البروتين الكفاية بالنهار بيقلل الرغبة"), ("A planned snack beats a random one", "سناك متخطط أحسن من سناك عشوائي"), ("Sleep early, eat less", "نام بدري، تاكل أقل")],
  ("Plan a protein snack after dinner: yogurt or a handful of nuts.", "خطط لسناك بروتين بعد العشا: زبادي أو حفنة مكسرات.")),
 ('train', ("Training to failure every set?", "بتوصل لآخرك في كل مجموعة؟"),
  ("You might be holding yourself back.", "يمكن ده بيأخرك"),
  ("Leave a rep or two in the tank", "سيب عدّة أو اتنين في الخزان"),
  [("Faster recovery between sessions", "راحة أسرع بين التمارين"), ("Better form on every rep", "أداء أحسن في كل عدّة"), ("Same muscle growth with less fatigue", "نفس نمو العضل بتعب أقل")],
  ("Stop most sets when one or two good reps are left.", "وقّف أغلب المجموعات وانت لسه قادر على عدّة أو اتنين.")),
 (None, ("Breathing right when you lift?", "بتتنفس صح وانت بتشيل؟"),
  ("It makes every lift stronger and safer.", "بيخلي كل رفعة أقوى وآمن"),
  ("Brace before you lift", "اشد بطنك قبل ما تشيل"),
  [("A tight core protects your back", "البطن المشدودة بتحمي ضهرك"), ("More power on the big lifts", "قوة أكتر في التمارين الكبيرة"), ("Steadier reps", "عدّات أثبت")],
  ("Breathe in, tighten your belly like before a punch, lift, then breathe out at the top.", "خد نفس، اشد بطنك كإنك مستني لكمة، ارفع، وطلّع النفس فوق.")),
 ('fuel', ("Coffee before training?", "بتشرب قهوة قبل التمرين؟"),
  ("Timing it right gives you more.", "لو ظبطت ميعادها هتديك أكتر"),
  ("Coffee at the right time", "القهوة في ميعادها"),
  [("More focus and power in the session", "تركيز وقوة أكتر في التمرين"), ("Feels easier to push hard", "الضغط بيبقى أسهل"), ("Too late can ruin your sleep", "لو متأخرة ممكن تبوظ نومك")],
  ("A cup 30 to 45 minutes before training, and none after 3 pm.", "فنجان قبل التمرين بـ "+I("30")+" لـ "+I("45")+" دقيقة، ومفيش بعد "+I("3")+" العصر.")),
 ('scan', ("Watching the scale every day?", "بتوزن نفسك كل يوم؟"),
  ("Here is a calmer way to read it.", "تعالا اقولك تقرأه ازاي من غير قلق"),
  ("Trust the trend, not the day", "صدّق الاتجاه مش اليوم"),
  [("Water moves your weight up and down", "المية بتطلّع وتنزّل وزنك"), ("The weekly trend is the truth", "اتجاه الأسبوع هو الحقيقة"), ("Body analysis shows fat and muscle", "تحليل الجسم بيبين الدهون والعضل")],
  ("Weigh in the morning, then look at the week, not the day.", "اوزن الصبح، وبص على الأسبوع مش اليوم.")),
 (None, ("Sitting all day?", "قاعد طول اليوم؟"),
  ("Your hips and back pay for it.", "وسطك وضهرك بيدفعوا التمن"),
  ("Get up every hour", "قوم كل ساعة"),
  [("Opens tight hips", "بيفك الوسط المشدود"), ("Eases a stiff lower back", "بيريّح الضهر المتخشب"), ("Adds easy steps to your day", "بيزود خطوات في يومك")],
  ("Stand up every hour, walk two minutes and do five squats.", "قوم كل ساعة، اتمشى دقيقتين واعمل "+I("5")+" Squats.")),
 ('fuel', ("Eating protein after training?", "بتاكل بروتين بعد التمرين؟"),
  ("The meal after counts.", "الوجبة اللي بعده بتفرق"),
  ("Feed the work you did", "غذّي الشغل اللي عملته"),
  [("Starts the muscle repair", "بتبدأ تصليح العضل"), ("Refills your energy", "بترجع طاقتك"), ("Less hunger later", "جوع أقل بعدين")],
  ("Protein and carbs within two hours: chicken and rice, or eggs and bread.", "بروتين وكربوهيدرات في خلال ساعتين: فراخ ورز، أو بيض وعيش.")),
 ('physique', ("Do you know your weakest muscle?", "عارف أضعف عضلة عندك؟"),
  ("The physique check finds it in one minute.", "فحص العضلات بيلاقيها في دقيقة"),
  ("Train your weak point first", "مرّن نقطة ضعفك الأول"),
  [("A more balanced body", "جسم متوازن أكتر"), ("Fresh energy goes where it is needed", "طاقتك وهي فايقة بتروح للمكان الصح"), ("Your plan puts it first", "خطتك بتحطها الأول")],
  ("Do a physique check and your week puts the weak muscle first.", "اعمل فحص العضلات وأسبوعك هيحط العضلة الضعيفة الأول.")),
 (None, ("Drinking your calories?", "بتشرب سعراتك؟"),
  ("Juice and soda add up fast.", "العصير والكولا بيتجمعوا بسرعة"),
  ("Eat your calories, don't drink them", "كُل سعراتك ماتشربهاش"),
  [("Drinks do not fill you up", "المشروبات مابتشبعش"), ("Easy to cut without feeling hungry", "سهل تقللها من غير جوع"), ("Steadier energy", "طاقة أثبت")],
  ("Swap juice and soda for water, tea or coffee without sugar.", "بدّل العصير والكولا بمية أو شاي أو قهوة من غير سكر.")),
 ('train', ("Same workout for months?", "نفس التمرين من شهور؟"),
  ("Your body stops changing.", "جسمك بيبطل يتغير"),
  ("Change the challenge, not everything", "غيّر الصعوبة مش كل حاجة"),
  [("Progress needs a new challenge", "التقدم محتاج تحدي جديد"), ("Keep the main lifts, change the details", "خلي التمارين الأساسية وغيّر التفاصيل"), ("Your coach rotates moves for you", "الكوتش بيبدّل التمارين ليك")],
  ("Keep your main lifts and change reps, tempo or one exercise every few weeks.", "خلي تمارينك الأساسية وغيّر العدّات أو السرعة أو تمرين واحد كل كام أسبوع.")),
 (None, ("Warming up before training?", "بتسخن قبل التمرين؟"),
  ("Five minutes saves weeks of injury.", "خمس دقايق بتوفر أسابيع إصابة"),
  ("Never skip the warm up", "ماتفوّتش الإحماء"),
  [("Warmer muscles lift more", "العضلة السخنة بتشيل أكتر"), ("Joints move freely", "المفاصل بتتحرك بسهولة"), ("Lower injury risk", "خطر إصابة أقل")],
  ("Five minutes of easy cardio, then two light sets of your first lift.", "خمس دقايق كارديو خفيف، وبعدها مجموعتين خفاف من أول تمرين.")),
 ('fuel', ("Counting every calorie?", "بتعد كل سعر حراري؟"),
  ("There is an easier way.", "فيه طريقة أسهل"),
  ("Use your hand", "استخدم إيدك"),
  [("A palm of protein each meal", "كف بروتين في كل وجبة"), ("A fist of carbs", "قبضة كربوهيدرات"), ("A thumb of fat", "صباع دهون")],
  ("Build each plate by hand: palm of protein, fist of carbs, two fists of vegetables, a thumb of fat.", "ابني كل طبق بإيدك: كف بروتين، قبضة كربوهيدرات، قبضتين خضار، وصباع دهون.")),
 ('alarm', ("Hard to wake up early?", "صعب تصحى بدري؟"),
  ("Let the coach wake you.", "خلي الكوتش يصحيك"),
  ("Wake up with a plan", "اصحى وعندك خطة"),
  [("A set wake time fixes your sleep", "ميعاد صحيان ثابت بيظبط نومك"), ("Morning movement wakes your body", "الحركة الصبح بتصحي جسمك"), ("A strong start to the day", "بداية قوية لليوم")],
  ("Set the coach alarm and start with five minutes of movement.", "اظبط منبه الكوتش وابدأ بخمس دقايق حركة.")),
 (None, ("Lifting with your back?", "بتشيل بضهرك؟"),
  ("Your legs are stronger.", "رجلك أقوى"),
  ("Hinge at the hips", "انزل من وسطك"),
  [("Protects your lower back", "بتحمي أسفل ضهرك"), ("Uses your strongest muscles", "بتستخدم أقوى عضلاتك"), ("Safer at home and in the gym", "أأمن في البيت والجيم")],
  ("Push your hips back, keep your back flat, and stand up with your legs.", "رجّع وسطك لورا، خلي ضهرك مفرود، وقوم برجلك.")),
 ('fuel', ("Getting enough fiber?", "بتاخد ألياف كفاية؟"),
  ("It does more than help digestion.", "بتعمل أكتر من إنها تساعد الهضم"),
  ("Fiber keeps you full", "الألياف بتشبعك"),
  [("Slower digestion, longer fullness", "هضم أبطأ وشبع أطول"), ("Steadier blood sugar", "سكر دم أثبت"), ("A healthier gut", "معدة أصح")],
  ("Beans, oats, fruit and vegetables every day.", "بقوليات وشوفان وفاكهة وخضار كل يوم.")),
 (None, ("Stressed this week?", "متوتر الأسبوع ده؟"),
  ("It shows up in your hunger and your sleep.", "التوتر بيمسك في دهون البطن"),
  ("Calm the stress", "هدّي التوتر"),
  [("High stress raises hunger", "التوتر العالي بيزود الجوع"), ("It hurts your sleep", "بيبوظ نومك"), ("Training clears your head", "التمرين بيصفّي دماغك")],
  ("Ten slow breaths, a short walk, or an easy session today.", "عشر أنفاس بطيئة، تمشية قصيرة، أو تمرين خفيف النهارده.")),
 ('train', ("Skipping leg day?", "بتفوّت يوم الرجل؟"),
  ("Your biggest muscles are waiting.", "رجلك بتحرق أكتر حاجة"),
  ("Never skip legs", "ماتفوّتش الرجل"),
  [("The biggest muscles burn the most calories", "أكبر عضلات بتحرق أكتر سعرات"), ("A balanced, stronger body", "جسم متوازن وأقوى"), ("Better athletic power", "قوة رياضية أحسن")],
  ("Squats, lunges and hip hinges at least twice a week.", "Squats و Lunges و Hip hinges مرتين في الأسبوع على الأقل.")),
 ('fuel', ("Eating in a rush?", "بتاكل بسرعة؟"),
  ("Slowing down helps you eat less.", "لو بطّأت هتاكل أقل"),
  ("Eat slower", "كُل أبطأ"),
  [("Fullness takes about 20 minutes to arrive", "الشبع بياخد حوالي "+I("20")+" دقيقة يوصل"), ("You enjoy the food more", "بتستمتع بالأكل أكتر"), ("Better digestion", "هضم أحسن")],
  ("Put the spoon down between bites and make the meal last 15 minutes.", "سيب المعلقة بين كل لقمة وخلي الوجبة تاخد "+I("15")+" دقيقة.")),
 ('story', ("Looked back at your week?", "بصيت على أسبوعك؟"),
  ("Small wins add up.", "المكاسب الصغيرة بتتجمع"),
  ("See how far you came", "شوف وصلت لفين"),
  [("Progress is easy to miss day by day", "التقدم صعب تشوفه يوم بيوم"), ("Wins keep you going", "المكاسب بتخليك تكمل"), ("Spot what to fix next week", "تعرف تصلح ايه الأسبوع الجاي")],
  ("Open your week every Sunday and pick one thing to do better.", "افتح أسبوعك كل حد واختار حاجة واحدة تعملها أحسن.")),
 (None, ("Training through pain?", "بتتمرن وانت عندك ألم؟"),
  ("Know when to stop.", "اعرف امتى توقف"),
  ("Sore is fine, pain is not", "الوجع العادي ماشي، الألم لأ"),
  [("Sharp or joint pain means stop", "الألم الحاد أو في المفصل معناه وقّف"), ("Swap the move, keep training", "بدّل التمرين وكمّل"), ("See a doctor if it lasts", "روح لدكتور لو استمر")],
  ("Stop the set, choose a pain free move for that muscle, and rest the joint.", "وقّف المجموعة، اختار تمرين ما يوجعش لنفس العضلة، وريّح المفصل.")),
 ('fuel', ("Planning your meals ahead?", "بتخطط وجباتك قبلها؟"),
  ("The simplest habit there is.", "دي أسهل حيلة في الدايت"),
  ("Plan it, then eat it", "خطط وبعدين كُل"),
  [("Fewer random choices", "اختيارات عشوائية أقل"), ("Your protein is already there", "البروتين جاهز"), ("Saves time and money", "بيوفر وقت وفلوس")],
  ("Look at tomorrow's meals tonight and get the protein ready.", "بص على وجبات بكرة النهارده بالليل وجهّز البروتين.")),
 ('form', ("Doing push ups right?", "بتعمل Push-ups صح؟"),
  ("Small fixes make them work much harder.", "تعديلات صغيرة بتخليه أقوى بكتير"),
  ("The perfect push up", "الـ Push-up المظبوط"),
  [("A straight body from head to heels", "جسمك مستقيم من راسك لكعبك"), ("Elbows at about 45 degrees", "الكوع على حوالي "+I("45")+" درجة"), ("Chest all the way down", "صدرك ينزل لتحت خالص")],
  ("Let the form coach count your push ups and call your form.", "خلي كوتش الأداء يعد الـ Push-ups ويقولك على أداءك.")),
 (None, ("Eating enough to train hard?", "بتاكل كفاية عشان تتمرن جامد؟"),
  ("Too little food stalls your progress.", "الأكل القليل بيوقف تقدمك"),
  ("Eat enough to grow", "ماتقللش أكلك أوي"),
  [("Strength drops on very low calories", "القوة بتقل مع السعرات القليلة أوي"), ("Muscle is lost faster", "العضل بيضيع أسرع"), ("Hunger gets harder to manage", "الجوع بيصعب تتحكم فيه")],
  ("Lose slowly: about half a kilo a week is plenty.", "انزل براحة: حوالي نص كيلو في الأسبوع كفاية.")),
 ('scan', ("Taking a side photo too?", "بتصوّر صورة جنب كمان؟"),
  ("It makes your body analysis much sharper.", "بتخلي تحليل الجسم أدق بكتير"),
  ("Add the side photo", "زوّد صورة الجنب"),
  [("Belly depth only shows from the side", "عمق البطن بيبان من الجنب بس"), ("Sharper body fat reading", "قراية دهون أدق"), ("Takes ten more seconds", "بتاخد عشر ثواني زيادة")],
  ("After the front photo, turn side on and take one more.", "بعد الصورة الأمامية، لف جنب وخد واحدة كمان.")),
 (None, ("Getting morning sunlight?", "بتشوف شمس الصبح؟"),
  ("Ten minutes helps your sleep tonight.", "عشر دقايق بتساعد نومك بالليل"),
  ("Morning light", "نور الصبح"),
  [("Sets your body clock", "بيظبط ساعة جسمك"), ("Easier to fall asleep at night", "تنام بسهولة بالليل"), ("A better mood", "مزاج أحسن")],
  ("Ten minutes outside in the first hour after waking.", "عشر دقايق برا في أول ساعة بعد ما تصحى.")),
 ('fuel', ("Fruit or sweets after dinner?", "فاكهة ولا حلويات بعد العشا؟"),
  ("You can have something sweet and stay on plan.", "ممكن تاكل حاجة حلوة وتفضل على الخطة"),
  ("Smart sweets", "حلو بذكاء"),
  [("Fruit fills you with fewer calories", "الفاكهة بتشبع بسعرات أقل"), ("Planned treats stop binges", "الحلو المتخطط بيمنع الأكل الكتير"), ("Pair it with protein", "كُله مع بروتين")],
  ("Choose fruit with yogurt, or a small planned treat, not a whole box.", "اختار فاكهة مع زبادي، أو حاجة حلوة صغيرة متخططة، مش علبة كاملة.")),
 ('train', ("Training at the same time every day?", "بتتمرن في نفس الميعاد كل يوم؟"),
  ("A fixed time makes it automatic.", "الميعاد الثابت بيخليها عادة"),
  ("Make it a habit", "خليها عادة"),
  [("Less thinking, more doing", "تفكير أقل وشغل أكتر"), ("Easier to stay consistent", "أسهل تستمر"), ("Your body gets ready at that hour", "جسمك بيجهز في الساعة دي")],
  ("Pick one time, put it in your reminders and protect it.", "اختار ميعاد واحد، حطه في التنبيهات وحافظ عليه.")),
]

kt_items = []
ar = OrderedDict()
def q(s): return json.dumps(s, ensure_ascii=False)
for (open_, hook, teaser, title, points, how) in T:
    btn = B.get(open_) if open_ else None
    for en, a in [hook, teaser, title, how] + points + ([btn] if btn else []):
        ar[en] = a
    kt_items.append(f'''        DailyTip(
            hook = {q(hook[0])},
            teaser = {q(teaser[0])},
            title = {q(title[0])},
            points = listOf({", ".join(q(p[0]) for p in points)}),
            how = {q(how[0])},
            open = {q(open_) if open_ else "null"},
            button = {q(btn[0]) if btn else "null"},
        ),''')

kt = '''package com.squeeze.core.coach

/**
 * One tip a day: a question in the notification, then the tip itself in the app.
 *
 * @param hook the notification's title, a question
 * @param teaser the notification's line under it
 * @param points what it does for you, one line each
 * @param how how to do it
 * @param open where the tip's button goes, as a notification target, or null for none
 * @param button the button's label, when there is somewhere to go
 */
data class DailyTip(
    val hook: String,
    val teaser: String,
    val title: String,
    val points: List<String>,
    val how: String,
    val open: String?,
    val button: String? = null,
)

/** Generated from design/tips/tips.py: edit there, English and Arabic side by side. */
object DailyTips {

    val all = listOf(
''' + "\n".join(kt_items) + '''
    )

    /** The tip for a given day: the notification and the screen show the same one. */
    fun forDay(epochDay: Long): DailyTip {
        val n = all.size.toLong()
        return all[(((epochDay % n) + n) % n).toInt()]
    }
}
'''
R='/home/user/Squeeze/'
open(R+'core/src/commonMain/kotlin/com/squeeze/core/coach/DailyTips.kt','w').write(kt)
p=R+'app/src/main/assets/i18n/ar.json'
d=json.load(open(p),object_pairs_hook=OrderedDict)
for k,v in ar.items(): d[k]=v
open(p,'w').write(json.dumps(d,indent=1,ensure_ascii=False)+"\n")
print(len(T),'tips', len(ar),'strings')
