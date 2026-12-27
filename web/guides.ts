import { ACCURACY } from "./content.ts";
import { MORE_GUIDES } from "./guides_more.ts";

/**
 * The free calculators and guides. Written once as blocks, then rendered as a page (pages.ts)
 * and as Markdown for assistants (llms-full.txt), so the two always say the same thing.
 *
 * Text may hold links written [words](/path). Figures about the app come from core; figures
 * from elsewhere name their source on the page.
 */

export type Block =
  | { h: string }
  | { p: string }
  | { list: string[] }
  | { steps: string[] }
  | { table: { head: string[]; rows: string[][] } };

export interface Guide {
  path: string;
  /** Date this guide was added or last changed, when later than the first set. */
  updated?: { iso: string; text: string };
  kind: "tool" | "guide" | "exercise";
  /** Short name for menus, hubs and breadcrumbs. */
  name: string;
  /** Title tag, under about 60 characters. */
  title: string;
  description: string;
  /** One line under the name in lists. */
  blurb: string;
  h1: string;
  /** The answer in a few sentences, first on the page. */
  answer: string;
  tool?: "fat" | "ffmi" | "macros" | "orm" | "change";
  move?: { file: string; clip: boolean };
  body: Block[];
  faq: { q: string; a: string }[];
  sources?: { text: string; url?: string }[];
  /** Screen the app opens from the link at the foot of the page, and what the link says. */
  open: { target: string; text: string };
  related: string[];
}

const NAVY_SOURCE = {
  text:
    "Hodgdon JA, Beckett MB. Prediction of percent body fat for U.S. Navy men and women from body circumferences and height. Naval Health Research Center, reports 84-11 and 84-29, 1984.",
};
const ACE_SOURCE = { text: "American Council on Exercise, body fat percentage categories for men and women." };

const scatter = (start: string) => {
  const row = ACCURACY.find((x) => x.method.startsWith(start));
  if (!row) throw new Error(`no accuracy row for ${start}`);
  return row.repeat;
};
/** Same sum as realChange in static/formulas.js. */
const need = (repeat: number) => (1.96 * Math.SQRT2 * repeat).toFixed(1);

export const CHANGE_METHODS: { name: string; repeat: number }[] = [
  { name: "Photo scan, front and side", repeat: scatter("Photo scan, front and side") },
  { name: "Photo scan, front only", repeat: scatter("Photo scan, front only") },
  { name: "360 turn scan", repeat: scatter("360") },
  { name: "Tape measure", repeat: scatter("Tape") },
  { name: "Skinfold calipers", repeat: scatter("Skinfolds") },
  { name: "DEXA or BodPod", repeat: scatter("DEXA") },
];

export const GUIDES: Guide[] = [
  {
    path: "/body-fat-calculator",
    blurb: "Your number from a tape measure",
    kind: "tool",
    name: "Body fat calculator",
    title: "Body fat calculator with a tape measure (Navy method)",
    description:
      "Free body fat calculator for men and women using the Navy tape method. Enter height, neck, waist and hips to get your body fat percentage, its range and your category.",
    h1: "Body fat calculator",
    answer:
      "Measure your neck and waist, plus your hips if you are a woman, and enter them with your height. The Navy tape equation turns them into a body fat percentage that is usually within about 4 points of a DEXA scan.",
    tool: "fat",
    body: [
      { h: "How to measure" },
      {
        steps: [
          "Neck: just below the larynx, with the tape sloping slightly down at the front.",
          "Waist, men: level with the navel. Waist, women: at the narrowest point.",
          "Hips, women: around the widest part, feet together.",
          "Breathe out normally, keep the tape snug but not pressing in, and take each one twice.",
        ],
      },
      { h: "The formula" },
      {
        p: "Men: 495 / (1.0324 − 0.19077 × log10(waist − neck) + 0.15456 × log10(height)) − 450. Women: 495 / (1.29579 − 0.35004 × log10(waist + hips − neck) + 0.221 × log10(height)) − 450. Everything is in centimetres.",
      },
      {
        p: "Example: a man 180 cm tall with a 38 cm neck and an 85 cm waist comes out at 16.1%.",
      },
      { h: "What moves the result" },
      {
        p: "One centimetre on that waist moves the answer by about 0.8 points, so measure at the same spot, at the same time of day, before eating. The equation is less certain for very lean and very heavy people.",
      },
    ],
    faq: [
      {
        q: "How accurate is the Navy body fat calculator?",
        a: "One reading is usually within about 4 body fat points of a DEXA scan. Repeat readings agree much more closely, within about half a point, when you measure at the same spots.",
      },
      {
        q: "Why do women need a hip measurement?",
        a: "The equation for women was built on waist plus hips minus neck, because women store more fat at the hips. Without the hips the result would be wrong.",
      },
      {
        q: "Can I get body fat without a tape?",
        a: "Yes. The Squeeze Fit app for Android estimates it from a front photo, your height and your weight, and shows the range around the number. The photo stays on your phone.",
      },
    ],
    sources: [NAVY_SOURCE, ACE_SOURCE],
    open: { target: "scan", text: "Scan with a photo instead" },
    related: ["/body-fat-percentage-chart", "/body-fat-change-calculator", "/how-to-measure-body-fat"],
  },
  {
    path: "/body-fat-change-calculator",
    blurb: "See if two readings really differ",
    kind: "tool",
    name: "Body fat change checker",
    title: "Is my body fat change real? Check two readings",
    description:
      "Enter two body fat readings and the method you used. See whether the change is real or just the scatter of the method, and how long to wait before you measure again.",
    h1: "Is my body fat change real?",
    answer:
      `Two readings of the same body are rarely identical. With a front and side photo they must differ by about ${
        need(scatter("Photo scan, front and side"))
      } points, and with calipers by about ${
        need(scatter("Skinfolds"))
      }, before you can be 95% sure something changed. Enter yours to check.`,
    tool: "change",
    body: [
      { h: "How big a change must be" },
      {
        table: {
          head: ["Method", "Repeat readings scatter by", "Smallest change to trust"],
          rows: CHANGE_METHODS.map((m) => [m.name, `±${m.repeat.toFixed(1)} points`, `${need(m.repeat)} points`]),
        },
      },
      {
        p: "The sum is 1.96 × √2 × the scatter. Both readings carry some error, which is where the √2 comes from, and 1.96 gives 95% confidence. The scatter figures are the ones Squeeze Fit works with. [See how they are worked out](/accuracy).",
      },
      { h: "Accuracy and scatter are two different things" },
      {
        p: "A method can sit three points away from a DEXA scan and still be excellent for tracking, because that gap is mostly the same each time you measure. When you compare yourself with yourself, it cancels out. Only the scatter is left.",
      },
      { h: "How often to measure" },
      {
        p: "Losing 0.5 to 1% of your body weight a week takes roughly 0.4 to 0.8 body fat points off in that week. That is smaller than the scatter of any home method, so two weekly readings compared with each other tell you little. Measure weekly if you like, but judge the trend over three or four weeks.",
      },
    ],
    faq: [
      {
        q: "Why did my body fat go up overnight?",
        a: "Body fat does not change measurably overnight. Water, food, light, posture and where the tape sat do. Wait for the trend over a few weeks.",
      },
      {
        q: "How often should I measure body fat?",
        a: "Once a week or every two weeks, under the same conditions, is plenty. Compare readings three or four weeks apart, or use an app that fits a trend through all of them.",
      },
      {
        q: "Should I switch methods halfway?",
        a: "Better not. Each method has its own steady offset, so a new method can look like a change that did not happen.",
      },
    ],
    open: { target: "insights", text: "See your trend in the app" },
    related: ["/accuracy", "/body-fat-photos", "/body-fat-calculator"],
  },
  {
    path: "/macro-calculator",
    blurb: "Your day in calories, protein, carbs and fat",
    kind: "tool",
    name: "Calorie and macro calculator",
    title: "Calorie and macro calculator for training",
    description:
      "Free calorie and macro calculator. Uses your lean mass when you know your body fat, your training days and your goal, and shows protein, carbs and fat in grams.",
    h1: "Calorie and macro calculator",
    answer:
      "Enter your body, your training days and your goal. If you know your body fat percentage, add it: calories then come from your lean mass, which is what separates two people of the same weight.",
    tool: "macros",
    body: [
      { h: "How it works" },
      {
        list: [
          "Resting burn: Katch McArdle (370 + 21.6 × lean mass in kg) when you enter body fat, otherwise Mifflin St Jeor from height, weight and age.",
          "Daily burn: resting burn × 1.35 for daily life, plus 0.05 for each training day a week.",
          "Fat loss: 0.5 to 0.9% of body weight a week, slower the leaner you are, because lean bodies lose muscle sooner.",
          "Building: about 0.15% of body weight a week, a pace at which most of the gain can be muscle for someone past the beginner stage.",
          "Protein: 2.7 g per kg of lean mass to lose fat, 2.5 g to hold, 2.2 g to build. Fat has a floor, and carbs take the rest.",
        ],
      },
      { h: "What it will not do" },
      {
        p: "It does not go below your resting burn, below 1,500 kcal for men or 1,200 for women, or below what your lean mass needs after training. Under 18 it does not cut calories, and it does not plan a cut for someone already light or very lean.",
      },
      { h: "Treat it as a starting point" },
      {
        p: "Any formula can be off by a few hundred calories for one person. Eat to the number for two weeks and watch your weight trend. If the scale moves faster or slower than planned, change calories by 100 to 300. The Squeeze Fit app makes that correction for you.",
      },
    ],
    faq: [
      {
        q: "Should I enter my body fat percentage?",
        a: "Yes, if you have a fair estimate. Calories and protein then follow your lean mass. Without it the calculator uses height, weight and age. You can get an estimate with the body fat calculator or a photo scan.",
      },
      {
        q: "How much protein do I need to lose fat and keep muscle?",
        a: "This calculator uses 2.7 g per kg of lean mass. For someone at 80 kg and 20% body fat that is 173 g a day.",
      },
      {
        q: "Do I need the same macros every day?",
        a: "No. Weekly totals matter most. Many people eat more carbs on training days and fewer on rest days, and keep protein the same.",
      },
    ],
    sources: [
      {
        text:
          "Mifflin MD, St Jeor ST, et al. A new predictive equation for resting energy expenditure in healthy individuals. Am J Clin Nutr, 1990.",
        url: "https://pubmed.ncbi.nlm.nih.gov/2305711/",
      },
      { text: "McArdle WD, Katch FI, Katch VL. Exercise Physiology: the lean mass equation for resting burn." },
    ],
    open: { target: "fuel", text: "Turn it into meals in the app" },
    related: ["/body-fat-calculator", "/ffmi-calculator", "/one-rep-max-calculator"],
  },
  {
    path: "/ffmi-calculator",
    blurb: "How much muscle your frame carries",
    kind: "tool",
    name: "FFMI calculator",
    title: "FFMI calculator: how much muscle do you carry?",
    description:
      "Free fat free mass index (FFMI) calculator for men and women. See your lean mass, your FFMI, the height adjusted figure and what the number means.",
    h1: "FFMI calculator",
    answer:
      "FFMI is your lean mass in kilograms divided by your height in metres squared. It shows how much muscle a frame carries, which BMI cannot. Most untrained men sit near 18 to 20 and most untrained women near 14 to 16.",
    tool: "ffmi",
    body: [
      { h: "What the number means" },
      {
        table: {
          head: ["", "Men", "Women"],
          rows: [
            ["Below average", "under 18", "under 14"],
            ["Average", "18 to 20", "14 to 16"],
            ["Above average", "20 to 22", "16 to 18"],
            ["Well trained", "22 to 25", "18 to 21"],
            ["Exceptional, check your inputs", "25 and up", "21 and up"],
          ],
        },
      },
      { p: "These are the bands Squeeze Fit uses. They compare you with other people; they do not judge your training." },
      { h: "The formula" },
      {
        p: "Lean mass = weight × (1 − body fat ÷ 100). FFMI = lean mass ÷ height². The adjusted figure adds 6.1 × (1.8 − height in metres), so tall and short people can be compared.",
      },
      { p: "Example: 80 kg, 180 cm and 15% body fat is 68 kg of lean mass and an FFMI of 21.0." },
      { h: "Why body fat matters so much here" },
      {
        p: "A body fat reading that is 4 points too low makes the same 80 kg person look 1 FFMI point more muscular. A surprising FFMI usually means a wrong body fat number, so check that first.",
      },
    ],
    faq: [
      {
        q: "What is a good FFMI?",
        a: "For men, 20 to 22 is above average and 22 to 25 usually takes years of steady training. For women, 16 to 18 is above average and 18 to 21 is well trained.",
      },
      {
        q: "Is 25 the natural limit?",
        a: "A 1995 study of male athletes found that those who did not use steroids topped out near an adjusted FFMI of 25. It is a useful guide and not a hard wall: some people can pass it, and a wrong body fat reading can too.",
      },
      {
        q: "Is FFMI better than BMI?",
        a: "For people who train, yes. BMI counts muscle and fat the same, so a lean, muscular person can look overweight by BMI. FFMI leaves the fat out.",
      },
    ],
    sources: [
      {
        text: "Kouri EM, Pope HG, Katz DL, Oliva P. Fat free mass index in users and nonusers of anabolic androgenic steroids. Clin J Sport Med, 1995.",
        url: "https://pubmed.ncbi.nlm.nih.gov/7496846/",
      },
    ],
    open: { target: "physique", text: "Check your physique muscle by muscle" },
    related: ["/body-fat-calculator", "/body-fat-percentage-chart", "/macro-calculator"],
  },
  {
    path: "/one-rep-max-calculator",
    blurb: "Your max from one hard set",
    kind: "tool",
    name: "One rep max calculator",
    title: "One rep max calculator (Epley formula)",
    description:
      "Free one rep max calculator. Enter the weight and reps of one hard set to estimate your 1RM and the weights to use for sets of 5, 8 and 12.",
    h1: "One rep max calculator",
    answer:
      "Enter the weight and reps of one hard set. The Epley formula, weight × (1 + reps ÷ 30), estimates the most you could lift once, so you do not have to test it.",
    tool: "orm",
    body: [
      { h: "Percentages for each rep range" },
      {
        table: {
          head: ["Reps you can do", "Share of your one rep max", "If your max is 100 kg"],
          rows: [2, 3, 5, 6, 8, 10, 12].map((r) => {
            const p = 100 / (1 + r / 30);
            return [String(r), `${p.toFixed(0)}%`, `${(Math.round(p / 2.5) * 2.5).toFixed(1)} kg`];
          }),
        },
      },
      { h: "Get a better estimate" },
      {
        list: [
          "Use a set of 3 to 8 reps. Past 12 the formula reads too high.",
          "Use a set you took close to failure with good form. Five easy reps say little.",
          "Compare it only with the same exercise done the same way.",
        ],
      },
      { h: "Use it to add weight" },
      {
        p: "The estimate lets you compare 80 kg for 8 with 85 kg for 6: 101 kg against 102 kg, so the second set was slightly stronger. That is how the Squeeze Fit training log spots a record when neither the weight nor the reps alone would show it.",
      },
    ],
    faq: [
      {
        q: "How accurate is a one rep max calculator?",
        a: "It is close for sets of about 3 to 8 hard reps and drifts further off as reps go up. People also differ, so treat it as a guide and leave a margin when you load the bar.",
      },
      {
        q: "Should beginners test a true one rep max?",
        a: "There is no need. An estimate from a set of 5 to 8 gives you the same information with far less risk. The same goes for teenagers.",
      },
    ],
    sources: [{ text: "Epley B. Poundage chart. Boyd Epley Workout, 1985." }],
    open: { target: "log", text: "Log your sets in the app" },
    related: ["/exercises/deadlift", "/macro-calculator", "/exercises/squat"],
  },
  {
    path: "/body-fat-percentage-chart",
    blurb: "Ranges for men and women, and how age shifts them",
    kind: "guide",
    name: "Body fat percentage chart",
    title: "Body fat percentage chart for men and women",
    description:
      "Body fat percentage chart by category for men and women, how it shifts with age, what each range looks like, and how to find your own number.",
    h1: "Body fat percentage chart",
    answer:
      "For men, 14 to 17% is the fitness range and 18 to 24% is average. For women, 21 to 24% is the fitness range and 25 to 31% is average. Women carry more essential fat, so the same number means different things.",
    body: [
      { h: "Categories" },
      {
        table: {
          head: ["Category", "Men", "Women"],
          rows: [
            ["Essential fat", "2 to 5%", "10 to 13%"],
            ["Athletes", "6 to 13%", "14 to 20%"],
            ["Fitness", "14 to 17%", "21 to 24%"],
            ["Average", "18 to 24%", "25 to 31%"],
            ["Above average", "25% and up", "32% and up"],
          ],
        },
      },
      { p: "The categories are the American Council on Exercise ones. They describe adults, and they are not a health verdict on one person." },
      { h: "How age changes it" },
      {
        p: "Body fat tends to rise with age even when habits stay the same. The published table does not change with age, so Squeeze Fit moves the upper edges up by 0.1 points a year from 30, to a limit of 4 points at 70. This is the app's own adjustment. It gives these upper edges:",
      },
      {
        table: {
          head: ["Age", "Men, fitness up to", "Men, average up to", "Women, fitness up to", "Women, average up to"],
          rows: [20, 30, 40, 50, 60, 70].map((age) => {
            const d = Math.max(0, age - 30) * 0.1;
            return [String(age), ...[17, 24, 24, 31].map((v) => `${v + d}%`)];
          }),
        },
      },
      { h: "What you can see at each level" },
      {
        list: [
          "Men under about 12%, women under about 20%: clear abs and muscle separation. Hard to hold all year for most people.",
          "Men 13 to 17%, women 21 to 24%: a flat stomach, some outline of the abs, visible shape in the arms and shoulders.",
          "Men 18 to 24%, women 25 to 31%: a softer outline with little muscle definition.",
        ],
      },
      {
        p: "Muscle changes the picture. Two people at 18% can look very different if one carries 10 kg more lean mass, so guessing from example photos is one of the weaker methods.",
      },
      { h: "How low is too low" },
      {
        p: "Essential fat is what the body needs for hormones, nerves and organs. Squeeze Fit does not set a target under 8% for men or 18% for women, and it says so when a man aims under 10%: that is contest lean, a level to visit and not to live at. Talk to a doctor if you are losing your period, feeling cold or tired all the time, or finding food hard to think about calmly.",
      },
    ],
    faq: [
      {
        q: "What is a healthy body fat percentage?",
        a: "For most adults, roughly 10 to 24% for men and 18 to 31% for women covers the athletic to average ranges. Where the fat sits matters too: keep your waist under half your height.",
      },
      {
        q: "What body fat percentage shows abs?",
        a: "For most men around 10 to 13% and for most women around 18 to 21%. It depends on how thick the abdominal muscles are and where you store fat.",
      },
      {
        q: "Does this chart work for teenagers?",
        a: "No. It is for adults. Teenagers are still growing, and body fat targets are not a good idea at that age.",
      },
    ],
    sources: [ACE_SOURCE],
    open: { target: "scan", text: "Find your number with a photo" },
    related: ["/body-fat-calculator", "/how-to-measure-body-fat", "/ffmi-calculator"],
  },
  {
    path: "/how-to-measure-body-fat",
    blurb: "Photo, tape, calipers, scale, BMI and DEXA compared",
    kind: "guide",
    name: "How to measure body fat",
    title: "How to measure body fat at home: 6 methods compared",
    description:
      "Photo scan, tape, calipers, smart scale, BMI and DEXA compared by accuracy and by how well repeat readings agree, with a simple way to choose.",
    h1: "How to measure body fat at home",
    answer:
      "A tape measure or a photo scan is the easiest place to start: both are cheap, take a minute and repeat well enough to track progress. Calipers can be a little closer in trained hands. DEXA is the closest, and one scan can correct the others.",
    body: [
      { h: "The methods side by side" },
      {
        table: {
          head: ["Method", "Distance from DEXA, one reading", "Repeat readings agree within"],
          rows: ACCURACY.map((r) => [r.method, `±${r.accuracy.toFixed(1)} points`, `±${r.repeat.toFixed(1)} points`]),
        },
      },
      {
        p: "Tape, skinfold and BMI figures come from published validation. Photo and 360 figures are the working values of the Squeeze Fit app and have not yet been measured against lab scans of its users. [More on accuracy](/accuracy).",
      },
      { h: "Which one to pick" },
      {
        list: [
          "You want a number today: use the [body fat calculator](/body-fat-calculator) and a tape.",
          "You want to track progress with little effort: take a photo scan every week or two, in the same place and light.",
          "You have calipers and someone skilled to use them: skinfolds, with the same person each time.",
          "You want the closest single number: book a DEXA scan, then use it to correct your home method.",
        ],
      },
      { h: "What about smart scales?" },
      {
        p: "A smart scale sends a small current through your body and estimates fat from the resistance. Water changes that resistance, so a big glass of water, a salty meal or a hard session can move the number. If you use one, step on it first thing in the morning and look only at the trend.",
      },
      { h: "Can a photo really work?" },
      {
        p: "Studies of other smartphone systems are encouraging. In one, with 134 adults, body fat estimated from phone photos agreed with DEXA without significant bias. That was a different system, so it does not prove how accurate any one app is. Look for an app that shows a range and says how it got it. [How a photo becomes a number](/body-fat-from-photo).",
      },
      { h: "Get readings you can compare" },
      {
        steps: [
          "Pick one method and stay with it.",
          "Measure in the morning, after the bathroom and before food.",
          "Keep clothes, spot, light and posture the same.",
          "Judge the change over three or four weeks, and [check that it is real](/body-fat-change-calculator).",
        ],
      },
    ],
    faq: [
      {
        q: "What is the most accurate way to measure body fat at home?",
        a: "Skinfold calipers in trained hands come closest, at about 3.5 points from DEXA. A tape is near 4.2 and a front and side photo near 4.7, and both are much easier to do the same way each time.",
      },
      {
        q: "Is DEXA always right?",
        a: "It is the usual reference, but it also has error. Two scans can differ by about a point, and more between machines or when your water and food intake differ.",
      },
      {
        q: "Can BMI tell me my body fat?",
        a: "Only roughly. BMI uses height and weight, so it cannot tell muscle from fat. It misjudges people who train and older people who have lost muscle.",
      },
    ],
    sources: [
      {
        text: "Majmudar MD, et al. Smartphone camera based assessment of adiposity: a validation study. npj Digital Medicine, 2022.",
        url: "https://pmc.ncbi.nlm.nih.gov/articles/PMC9243018/",
      },
      NAVY_SOURCE,
    ],
    open: { target: "scan", text: "Try a photo scan" },
    related: ["/body-fat-calculator", "/body-fat-photos", "/body-fat-change-calculator"],
  },
  {
    path: "/body-fat-photos",
    blurb: "Set up once so every photo compares",
    kind: "guide",
    name: "Progress and scan photos",
    title: "How to take progress photos you can compare",
    description:
      "How to take body fat scan and progress photos that compare fairly: phone height, distance, light, clothes and pose, and the mistakes that change how you look.",
    h1: "How to take progress photos you can compare",
    answer:
      "Prop the phone upright at waist height, step back until your whole body fits with space around it, face an even light, and wear fitted clothes. Then repeat the same set up each time. Most fake progress comes from light and camera height.",
    body: [
      { h: "Set up once" },
      {
        steps: [
          "Stand the phone upright and level, at about the height of your waist. Tilting it stretches or shortens your body.",
          "Step back until head and feet both fit with a gap. Two to three metres works for most phones.",
          "Put the light in front of you and keep it even. Light from above or the side draws muscle definition that is not new.",
          "Choose a plain background that contrasts with your clothes.",
          "Mark the floor and the phone's spot so you can repeat it.",
        ],
      },
      { h: "Stand the same way" },
      {
        list: [
          "Front: feet hip width, arms slightly away from your body, looking ahead.",
          "Side: turn fully sideways, with arms forward so the waist is clear.",
          "Relax and breathe out normally. Do not flex, pull in or push out your stomach.",
          "Wear fitted shorts, or shorts and a sports bra. Loose clothes hide the waist, which is what a scan measures.",
        ],
      },
      { h: "Mistakes that look like progress" },
      {
        table: {
          head: ["What changed", "What it does"],
          rows: [
            ["Phone moved lower", "Legs look longer and the waist smaller"],
            ["Light from above", "Abs and shoulders look sharper"],
            ["After training", "Muscles are fuller for an hour or two"],
            ["Standing closer", "The middle of your body looks wider"],
            ["Evening instead of morning", "Food and water make the waist bigger"],
          ],
        },
      },
      { h: "Let the app hold the set up" },
      {
        p: "Squeeze Fit checks the light, the tilt of the phone and your position before a scan. The coach talks you into place, and the photo takes itself, so you do not need a helper. Photos are stored encrypted on your phone and are not uploaded.",
      },
    ],
    faq: [
      {
        q: "How often should I take progress photos?",
        a: "Every two to four weeks shows change best. Weekly is fine if you compare photos a month apart.",
      },
      {
        q: "Are photos better than the scale?",
        a: "They answer a different question. The scale cannot tell muscle from fat. Photos, waist and weight together tell you what changed.",
      },
      {
        q: "Is it safe to use an app for body photos?",
        a: "Check where the photos go. Squeeze Fit reads them on the phone and keeps them there, encrypted. The scan works in airplane mode, so you can test that yourself.",
      },
    ],
    open: { target: "scan", text: "Take a guided scan" },
    related: ["/how-to-measure-body-fat", "/body-fat-change-calculator", "/accuracy"],
  },
  {
    path: "/exercises/squat",
    blurb: "Depth, heels and knees",
    kind: "exercise",
    name: "Bodyweight squat",
    title: "How to do a bodyweight squat: form, depth and mistakes",
    description:
      "Bodyweight squat form step by step, how deep to go, the common mistakes, and what a form coach checks through your phone camera.",
    h1: "How to do a bodyweight squat",
    answer:
      "Stand with your feet shoulder width apart, sit down between your hips with your chest up until your thighs pass parallel, then stand up through your heels. Start with 3 sets of 12 to 20.",
    move: { file: "squat", clip: false },
    body: [
      { h: "Steps" },
      { steps: ["Feet shoulder width, toes slightly out.", "Sit down below parallel, chest up.", "Stand up through the heels."] },
      { h: "Common mistakes" },
      {
        list: [
          "Heels lifting. Slow down, and put a thin plate or book under the heels while your ankles loosen up.",
          "Knees caving in. Push them out in line with your toes.",
          "Dropping fast. Take at least a second on the way down.",
        ],
      },
      { h: "What the form coach checks" },
      {
        p: "Stand side on to the phone, whole body in view. Squeeze Fit reads the angle of your knee: a rep counts when it closes past 120 degrees, and the coach asks for more depth if it does not reach 100. It also says chest up if your torso leans more than 50 degrees, and slow down if a rep is rushed.",
      },
      { h: "Easier and harder" },
      { list: ["Easier: sit back to a box or chair, then stand up.", "Harder: hold a dumbbell at your chest for a goblet squat, then move on to split squats or a barbell."] },
    ],
    faq: [
      {
        q: "Should my knees go past my toes?",
        a: "They can. For most people with healthy knees it is a normal part of a deep squat. Keep your heels down and your knees in line with your toes. If it hurts, stop and get it checked.",
      },
      {
        q: "How deep should I squat?",
        a: "As deep as you can with your heels down and your back flat. Thighs just below parallel is a good goal.",
      },
    ],
    open: { target: "form", text: "Have your reps counted" },
    related: ["/exercises/deadlift", "/exercises/plank", "/one-rep-max-calculator"],
  },
  {
    path: "/exercises/push-up",
    blurb: "From hands on a bench to full reps",
    kind: "exercise",
    name: "Push-up",
    title: "How to do a push-up: form, mistakes and progressions",
    description:
      "Push-up form step by step, how low to go, the common mistakes, easier and harder versions, and what a form coach checks through your phone camera.",
    h1: "How to do a push-up",
    answer:
      "Put your hands under your shoulders and hold your body in one line from head to heels. Lower your chest to a fist above the floor with your elbows angled back, then push until your arms are straight. Aim for 3 sets of 8 to 15.",
    move: { file: "pushup", clip: false },
    body: [
      { h: "Steps" },
      {
        steps: [
          "Hands under your shoulders, body in one straight line from head to heels.",
          "Lower your chest to a fist above the floor, elbows about 45 degrees from your body.",
          "Push the floor away until your arms are straight.",
        ],
      },
      { h: "Common mistakes" },
      {
        list: [
          "Hips sagging or piking up. Squeeze your glutes and brace your abs.",
          "Only going halfway down. Raise your hands on a bench if you cannot reach full depth.",
          "Elbows straight out to the sides. Tuck them in a little.",
        ],
      },
      { h: "What the form coach checks" },
      {
        p: "Put the phone on the floor, side on. Squeeze Fit reads your elbow: a rep counts when it bends past 120 degrees, and the coach asks you to go lower if it does not reach 100. It also watches for hips that sag or pike and for arms that stay bent at the top.",
      },
      { h: "Easier and harder" },
      { list: ["Easier: hands on a bench, then on the floor with your knees down.", "Harder: diamond push-ups, then archer push-ups or dips."] },
    ],
    faq: [
      {
        q: "How many push-ups should I be able to do?",
        a: "It varies a lot with age, sex and body weight. Being able to do 3 sets of 15 clean reps is a good point to move to a harder version.",
      },
      {
        q: "Can I do push-ups every day?",
        a: "You can do easy sets most days, but muscle grows between sessions. Hard sets two to four times a week work well for most people.",
      },
    ],
    open: { target: "form", text: "Have your reps counted" },
    related: ["/exercises/pull-up", "/exercises/plank", "/macro-calculator"],
  },
  {
    path: "/exercises/pull-up",
    blurb: "How to get your first one",
    kind: "exercise",
    name: "Pull-up",
    title: "How to do a pull-up, from your first rep to sets of 10",
    description:
      "Pull-up form step by step, how to get your first pull-up, the common mistakes, and what a form coach checks through your phone camera.",
    h1: "How to do a pull-up",
    answer:
      "Hang with straight arms and your hands just wider than your shoulders. Pull your shoulders down first, then your chest up until your chin clears the bar, and lower all the way under control. No pull-up yet? Lower yourself slowly from the top for sets of 4 to 6.",
    move: { file: "pullup", clip: true },
    body: [
      { h: "Steps" },
      {
        steps: [
          "Hang from the bar, palms away, hands just wider than your shoulders.",
          "Pull your shoulders down first, then your chest toward the bar until your chin clears it.",
          "Lower all the way to straight arms under control.",
        ],
      },
      { h: "Common mistakes" },
      { list: ["Half reps that stop short of straight arms.", "Kicking or swinging the legs to get up.", "Pulling harder with one arm than the other."] },
      { h: "Get your first pull-up" },
      {
        steps: [
          "Australian rows: hang under a low bar with a straight body and pull your chest to it, 8 to 12 reps.",
          "Negatives: step to the top and lower for 4 to 5 seconds, 4 to 6 reps.",
          "Chin-ups with palms facing you, which are a little easier, 6 to 8 reps.",
          "Full pull-ups. Add a rep whenever every set is clean.",
        ],
      },
      { h: "What the form coach checks" },
      {
        p: "Face the phone with the bar in view. Squeeze Fit counts the rep, checks that your chin clears the bar and that you hang with straight arms at the bottom, and tells you if one arm is doing more of the work.",
      },
    ],
    faq: [
      {
        q: "What is the difference between a pull-up and a chin-up?",
        a: "In a pull-up your palms face away, in a chin-up they face you. Both train the back; chin-ups use the biceps more and are usually easier.",
      },
      {
        q: "How long does it take to get a first pull-up?",
        a: "It depends on your strength and body weight. Many people need several weeks to a few months of rows and slow negatives two or three times a week.",
      },
    ],
    open: { target: "form", text: "Have your reps counted" },
    related: ["/exercises/push-up", "/exercises/deadlift", "/ffmi-calculator"],
  },
  {
    path: "/exercises/deadlift",
    blurb: "Set up, pull and add weight",
    kind: "exercise",
    name: "Deadlift",
    title: "How to deadlift: set up, form and common mistakes",
    description:
      "Barbell deadlift form step by step, how to set up, the common mistakes, how to add weight, and what a form coach checks through your phone camera.",
    h1: "How to deadlift",
    answer:
      "Stand with the bar over the middle of your feet, push your hips back, grip the bar and flatten your back. Push the floor away, keep the bar close to your legs, and stand tall. Start light and add weight only while your back stays flat.",
    move: { file: "deadlift", clip: true },
    body: [
      { h: "Steps" },
      {
        steps: [
          "Bar over the middle of your feet, feet about hip width.",
          "Push your hips back and take hold just outside your legs, back flat and chest up.",
          "Take the slack out of the bar, brace, and push the floor away.",
          "Stand tall with hips and knees locked, without leaning back.",
          "Push your hips back and lower the bar close to your legs.",
        ],
      },
      { h: "Common mistakes" },
      {
        list: [
          "Rounding the lower back. Lower the weight and brace before you pull.",
          "Letting the bar drift forward. Keep it touching or nearly touching your legs.",
          "Leaning back at the top. Finish by squeezing your glutes.",
          "Jerking the bar off the floor. Build the tension first.",
        ],
      },
      { h: "What the form coach checks" },
      {
        p: "Film from the side with the whole bar path in view. Squeeze Fit reads the angle of your hip, checks that you stand tall at the top and tells you to slow down when a rep is rushed. It does not judge whether your back is round, so film a set and look at that yourself or ask a trainer.",
      },
      { h: "How to add weight" },
      {
        p: "When every rep of every set is clean, add 2.5 to 5 kg next time. Use the [one rep max calculator](/one-rep-max-calculator) to compare sets with different reps.",
      },
    ],
    faq: [
      {
        q: "Is the deadlift bad for your back?",
        a: "Done with good form and a weight you can control, it is a normal way to strengthen the back and hips. If you have back pain or an injury, talk to a doctor or physiotherapist first.",
      },
      {
        q: "How many reps should I do?",
        a: "Sets of 5 to 8 suit most people. Stop the set when your form changes, not when you cannot lift the bar.",
      },
    ],
    open: { target: "log", text: "Log your deadlifts" },
    related: ["/exercises/squat", "/one-rep-max-calculator", "/exercises/pull-up"],
  },
  {
    path: "/exercises/plank",
    blurb: "How long to hold, and what comes next",
    kind: "exercise",
    name: "Plank",
    title: "How to do a plank: form, time and mistakes",
    description:
      "Plank form step by step, how long to hold, the common mistakes, harder versions, and what a form coach checks through your phone camera.",
    h1: "How to do a plank",
    answer:
      "Rest on your forearms and toes with your body in a straight line. Squeeze your glutes and abs, breathe, and hold for 30 to 60 seconds. Stop when your hips drop: a shorter clean hold beats a long sagging one.",
    move: { file: "plank", clip: true },
    body: [
      { h: "Steps" },
      { steps: ["Forearms down, elbows under your shoulders.", "Body straight from head to heels, glutes and abs tight.", "Breathe and hold."] },
      { h: "Common mistakes" },
      { list: ["Hips sagging, which loads the lower back.", "Hips too high, which takes the work off your abs.", "Holding your breath."] },
      { h: "What the form coach checks" },
      {
        p: "Put the phone on the floor, side on. Squeeze Fit watches the line from your shoulders through your hips to your ankles. It tells you to lift your hips when they sag and lower them when they pike, and the clock counts while you hold the shape.",
      },
      { h: "Harder versions" },
      { list: ["Side plank, 30 to 45 seconds each side.", "Hollow body hold, 20 to 40 seconds.", "Hollow rocks, 10 to 20 reps."] },
    ],
    faq: [
      {
        q: "How long should I hold a plank?",
        a: "30 to 60 seconds with a straight body is enough. Once 60 seconds is easy, a harder version does more for you than extra time.",
      },
      {
        q: "Do planks burn belly fat?",
        a: "No exercise removes fat from one chosen spot. Planks strengthen your core. Losing belly fat comes from eating a little less than you burn over time.",
      },
    ],
    open: { target: "form", text: "Hold a plank with the coach" },
    related: ["/exercises/push-up", "/exercises/squat", "/body-fat-percentage-chart"],
  },
  ...MORE_GUIDES,
];

export const HUB = {
  path: "/tools",
  title: "Free fitness calculators and guides",
  description:
    "Free body fat, macro, FFMI and one rep max calculators, a body fat chart, hybrid and HYROX plans, and form guides for five exercises.",
};

/** One guide as Markdown, with full links, for llms-full.txt. */
export function guideMarkdown(g: Guide, origin: string): string {
  const linked = (t: string) => t.replace(/\]\(\//g, `](${origin}/`);
  const parts = [`# ${g.h1}`, `${origin}${g.path}`, linked(g.answer)];
  for (const b of g.body) {
    if ("h" in b) parts.push(`## ${b.h}`);
    else if ("p" in b) parts.push(linked(b.p));
    else if ("list" in b) parts.push(b.list.map((x) => `- ${linked(x)}`).join("\n"));
    else if ("steps" in b) parts.push(b.steps.map((x, i) => `${i + 1}. ${linked(x)}`).join("\n"));
    else {
      const row = (c: string[]) => `| ${c.join(" | ")} |`;
      parts.push([row(b.table.head), row(b.table.head.map(() => "---")), ...b.table.rows.map(row)].join("\n"));
    }
  }
  for (const f of g.faq) parts.push(`**${f.q}** ${f.a}`);
  if (g.sources) parts.push("Sources:\n" + g.sources.map((s) => `- ${s.text}${s.url ? ` ${s.url}` : ""}`).join("\n"));
  return parts.join("\n\n");
}
