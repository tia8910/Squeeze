import { ACCURACY } from "./content.ts";
import type { Guide } from "./guides.ts";

/**
 * Guides that answer the questions people ask an assistant before they pick an app: can a photo
 * work, how to choose, is it private, and how to train for a mixed sport. Same rules as
 * guides.ts: figures about the app come from core, figures from elsewhere name their source.
 */

const DATE = { iso: "2026-12-27", text: "27 December 2026" };
const row = (start: string) => {
  const found = ACCURACY.find((x) => x.method.startsWith(start));
  if (!found) throw new Error(`no accuracy row for ${start}`);
  return found;
};
const SIDE = row("Photo scan, front and side");
const FRONT = row("Photo scan, front only");
const TURN = row("360");

const MAJMUDAR = {
  text: "Majmudar MD, et al. Smartphone camera based assessment of adiposity: a validation study. npj Digital Medicine, 2022.",
  url: "https://pmc.ncbi.nlm.nih.gov/articles/PMC9243018/",
};
const CONCURRENT = {
  text:
    "Schumann M, et al. Compatibility of concurrent aerobic and strength training for skeletal muscle size and function: an updated systematic review and meta-analysis. Sports Medicine, 2022.",
  url: "https://pmc.ncbi.nlm.nih.gov/articles/PMC8891239/",
};
const HYROX_RACE = { text: "HYROX, The Fitness Race: format, stations and divisions.", url: "https://hyrox.com/the-fitness-race/" };

export const MORE_GUIDES: Guide[] = [
  {
    path: "/body-fat-from-photo",
    updated: DATE,
    blurb: "How a picture becomes a percentage",
    kind: "guide",
    name: "Body fat from a photo",
    title: "Can you measure body fat from a photo? How it works",
    description:
      "How an app turns a photo into a body fat percentage, step by step, how close it gets to a DEXA scan, what published research found, and what makes a reading go wrong.",
    h1: "Can you measure body fat from a photo?",
    answer:
      `Yes, as an estimate. An app finds your outline, uses your height to turn pixels into centimetres, works out your neck, waist and hips, and puts them in a body fat equation. With a front and a side photo, Squeeze Fit works to about ${SIDE.accuracy} points from a DEXA scan for one reading and about ${SIDE.repeat} points between repeat readings.`,
    body: [
      { h: "From picture to number, step by step" },
      {
        steps: [
          "The app finds your joints and separates your body from the background.",
          "Your height sets the scale: if 180 cm of you covers 1,800 pixels, each pixel is 0.1 cm.",
          "It reads your width at the neck, waist and hips.",
          "It needs depth too. A side photo or a 360 turn measures it. With a front photo only, depth is taken from typical body ratios.",
          "Width and depth give the distance around you at each level, as a tape would.",
          "Those girths and your height go into a body fat equation, and the result is shown with its range.",
        ],
      },
      { h: "How close is it?" },
      {
        table: {
          head: ["Squeeze Fit scan", "Distance from DEXA, one reading", "Repeat readings agree within"],
          rows: [FRONT, SIDE, TURN].map((r) => [r.method, `±${r.accuracy.toFixed(1)} points`, `±${r.repeat.toFixed(1)} points`]),
        },
      },
      {
        p: "These are one standard error, and they are the app's working values. They have not yet been measured against lab scans of its users. [See every method compared](/accuracy).",
      },
      { h: "What research found" },
      {
        p: "A study in npj Digital Medicine compared phone photos with DEXA in 134 healthy adults aged 21 to 76. The average miss was 2.16 body fat points, with 95% of readings between 5.5 points under and 4.7 points over. It tested a different system from Squeeze Fit, so it shows that the idea works, not how accurate any one app is.",
      },
      { h: "What makes a reading go wrong" },
      {
        list: [
          "Loose clothes. They hide the waist, which matters most.",
          "A tilted phone, or a phone held too high or too low.",
          "Standing too close, so the lens stretches the middle of the picture.",
          "A wrong height. It sets the scale for everything else.",
          "A background the same colour as your clothes.",
        ],
      },
      { p: "The [photo guide](/body-fat-photos) shows how to set up once and get readings you can compare." },
      { h: "When to use something else" },
      {
        p: "If you need one number as close as possible, book a DEXA scan. If you are pregnant, or a doctor is following your weight, ask them and not an app. For week to week progress, a photo taken the same way each time is enough.",
      },
    ],
    faq: [
      {
        q: "Is one photo enough to measure body fat?",
        a: `One front photo gives an estimate, at about ${FRONT.accuracy} points from DEXA in Squeeze Fit. Adding a side photo brings it to about ${SIDE.accuracy}, because the app can measure depth and does not have to assume it.`,
      },
      {
        q: "Can ChatGPT or another chat assistant tell my body fat from a photo?",
        a: "It can guess from how you look. It does not measure your outline against your height, so two photos of the same body can get different answers. A measuring app or a tape is better for tracking.",
      },
      {
        q: "Do I need to upload my photo?",
        a: "Not with every app. Squeeze Fit reads the photo on the phone, and the scan works in airplane mode. Some other apps send photos to a server, so check before you use one.",
      },
    ],
    sources: [MAJMUDAR],
    open: { target: "scan", text: "Try it with one photo" },
    related: ["/choose-body-fat-app", "/body-fat-photos", "/how-to-measure-body-fat"],
  },
  {
    path: "/choose-body-fat-app",
    updated: DATE,
    blurb: "Eight checks before you install one",
    kind: "guide",
    name: "How to choose a body fat app",
    title: "How to choose a body fat scanner app on Android: 8 checks",
    description:
      "Eight checks for picking a body fat scanner app on Android: range, method, repeat readings, where photos go, price, tracking, safety for teens and honest claims.",
    h1: "How to choose a body fat scanner app on Android",
    answer:
      "Pick one that shows a range and not only a number, says which method it uses, gives nearly the same answer twice in a row, and tells you where your photos go. Test it yourself: scan twice in five minutes, then try it in airplane mode.",
    body: [
      { p: "We make Squeeze Fit, one of the apps you could choose, so we are not neutral. The checks below work on any app, and we answer each one for ours, including where it falls short." },
      { h: "The eight checks" },
      {
        table: {
          head: ["Check", "What good looks like", "Squeeze Fit"],
          rows: [
            ["Shows a range", "16% with a low and a high", "Yes, on every reading"],
            ["Names its method", "Says what it measures and which equation", "Yes, for every method"],
            ["Repeats well", "Two scans in a row within a point", `About ${SIDE.repeat} points, front and side photo`],
            ["Tested against a lab", "Published results for that app", "Not yet for the photo scan"],
            ["Photos stay with you", "Works in airplane mode", "Yes, read on the phone"],
            ["Price is clear", "You see what is free before you pay", "Scan, trend and history are free"],
            ["Tracks change", "Tells real change from noise", "Yes, with a trend"],
            ["Careful with teens", "No fat loss targets under 18", "Yes, a teen program from 13"],
          ],
        },
      },
      { h: "Test any app in ten minutes" },
      {
        steps: [
          "Scan twice in five minutes, same clothes, same spot. The two answers should be within a point or so.",
          "Turn on airplane mode and scan again. If it stops working, your photo is probably processed somewhere else.",
          "Measure your waist and neck with a tape and use a [free calculator](/body-fat-calculator). If the app is far outside its own range, be careful with it.",
          "Look for the price before you scan, not after.",
          "Open Data safety on its Google Play page and read what it collects.",
        ],
      },
      { h: "Warning signs" },
      {
        list: [
          "A claim to match DEXA with no study behind it.",
          "One number with a decimal and no range.",
          "The result is hidden until you subscribe.",
          "Before and after pictures as the only evidence.",
        ],
      },
      { h: "When Squeeze Fit is not the right pick" },
      {
        p: "It is on Android only, so it will not help on an iPhone. If you want an app with its own published lab study, it does not have one yet. If you want only a calculator, the [free one on this site](/body-fat-calculator) needs no app at all.",
      },
      { h: "When it is" },
      {
        p: "It fits if you want to scan at home, keep your photos on your phone, and have the number lead somewhere: the same app plans your training week, counts your reps out loud and builds meals from foods you like. [What Squeeze Fit is, in one page](/about).",
      },
    ],
    faq: [
      {
        q: "Which body fat app is the most accurate?",
        a: "There is no independent test that ranks them all, so be careful with any page that names a winner. Check that the app shows a range, names its method and gives the same answer twice.",
      },
      {
        q: "Is there a free body fat scanner app for Android?",
        a: "Yes. In Squeeze Fit the body fat scan, trend, history, workout log and stopwatch are free. The physique check, planner, form coach and meal plan are part of Squeeze Pro.",
      },
      {
        q: "Are body fat apps better than smart scales?",
        a: "They measure different things. A scale reads electrical resistance, which moves with water. A photo app reads your shape, which moves with clothes and pose. Pick one, keep the conditions the same and follow the trend.",
      },
    ],
    open: { target: "scan", text: "Run the checks on Squeeze Fit" },
    related: ["/body-fat-from-photo", "/private-fitness-app", "/how-to-measure-body-fat"],
  },
  {
    path: "/private-fitness-app",
    updated: DATE,
    blurb: "Check where your photos really go",
    kind: "guide",
    name: "Private fitness apps",
    title: "Fitness apps that keep your photos on your phone: how to check",
    description:
      "How to check whether a fitness app uploads your body photos: the airplane mode test, Google Play Data safety, permissions and backups, with Squeeze Fit as the example.",
    h1: "Fitness apps that keep your photos on your phone",
    answer:
      "The quickest check is airplane mode: turn it on, take a scan, and see if you still get a result. If you do, the photo was read on the phone. Then read Data safety on the Google Play page, and look at what the backup holds.",
    body: [
      { h: "Four checks that take five minutes" },
      {
        steps: [
          "Airplane mode. Turn off all connections and scan. A result means the work happens on the phone. An app could still send something later, so do the other checks too.",
          "Data safety. On the app's Google Play page, see whether Photos and videos is listed as collected or shared.",
          "Account. If you must sign up before you can scan, ask what the account is for.",
          "Backup. Find out whether the backup holds photos or only numbers, and whose cloud it is in.",
        ],
      },
      { h: "How Squeeze Fit answers" },
      {
        table: {
          head: ["Question", "Squeeze Fit"],
          rows: [
            ["Where are photos and videos read?", "On your phone. The scan works in airplane mode"],
            ["How are photos stored?", "Encrypted, in the app's private storage, not in your gallery"],
            ["Do I need an account?", "No"],
            ["What does the backup hold?", "Numbers, plans and logs. No photos or videos. It is optional and goes to a hidden folder in your own Google Drive"],
            ["Ads?", "None"],
            ["Usage stats?", "Off until you turn them on"],
            ["Microphone?", "Not used"],
            ["Can I check the code?", "Yes, the source code is public"],
          ],
        },
      },
      { p: "The app does have internet permission. It uses it for Google Play, the optional backup and the optional usage stats. The [privacy policy](/privacy) lists everything that can leave the phone." },
      { h: "If an app does upload photos" },
      {
        list: [
          "Look for how long they are kept and how to delete them.",
          "Look for whether they are used for training or shared with others.",
          "Crop out your face and anything in the room that says who you are.",
        ],
      },
    ],
    faq: [
      {
        q: "Does Squeeze Fit upload my body photos?",
        a: "No. Photos and videos are read on your phone and stay there. The optional Google Drive backup holds numbers, plans and logs, and no photos.",
      },
      {
        q: "Can I use a body scan app without an account?",
        a: "Yes. Squeeze Fit needs no account. You sign in with Google only if you want the optional backup.",
      },
      {
        q: "What happens to my photos if I delete the app?",
        a: "Deleting Squeeze Fit deletes its photos and data from the phone. A backup you turned on stays in your own Google Drive until you delete it there.",
      },
    ],
    open: { target: "scan", text: "Try the airplane mode test" },
    related: ["/choose-body-fat-app", "/body-fat-from-photo", "/body-fat-photos"],
  },
  {
    path: "/hybrid-training",
    updated: DATE,
    blurb: "Lift and run in one week",
    kind: "guide",
    name: "Hybrid training plan",
    title: "Hybrid training plan: lift and run in the same week",
    description:
      "How to combine lifting and endurance in one week, with sample weeks for 3 to 6 days, how to order hard sessions, and what research says about losing muscle to cardio.",
    h1: "Hybrid training: lift and run in the same week",
    answer:
      "Hybrid training means getting stronger and fitter in the same week. Start with four days: two lifting and two easy endurance. Add one mixed session when you have a fifth day, and keep hard runs off the day after leg day.",
    body: [
      { h: "Sample weeks" },
      {
        table: {
          head: ["Days a week", "Lifting", "Endurance", "Both together"],
          rows: [["3", "1", "2", "0"], ["4", "2", "2", "0"], ["5", "2", "2", "1"], ["6", "2", "3", "1"]],
        },
      },
      { p: "This is the balanced split in Squeeze Fit. If strength leads, move one endurance day to lifting. If speed leads, do the opposite and keep one or two short, heavy lifting days." },
      { h: "Five rules that make it work" },
      {
        list: [
          "Keep most endurance easy: a pace where you can talk in full sentences.",
          "Do the thing you care about most first, when you are fresh.",
          "Leave a day between leg day and a hard run.",
          "Lift with few sets, done well. Around 15 working sets a session is plenty when you also run.",
          "Take an easier week every fourth week.",
        ],
      },
      { h: "A mixed session to try" },
      {
        steps: [
          "Warm up for 8 minutes, then one round of the moves with no weight.",
          "Run 400 m at a strong pace you can repeat.",
          "12 goblet squats, 10 push-ups, 12 bent-over rows. Pick weights you could lift 5 more times.",
          "Rest 90 seconds. Do 3 rounds, and make the last one match the first.",
        ],
      },
      { p: "Over the weeks the run grows to 600 m and then 800 m." },
      { h: "Will cardio cost you muscle?" },
      {
        p: "Not much, for most people. A 2022 review of 43 studies found that adding endurance work did not hold back muscle size or maximal strength. Explosive strength did suffer, mostly when both were done in the same session. So if you jump or sprint, keep the two apart. Eat enough too: a hard week with too little food costs muscle on its own. The [macro calculator](/macro-calculator) gives you a start.",
      },
    ],
    faq: [
      {
        q: "How many days a week is hybrid training?",
        a: "Three works, four or five is comfortable. With four days, do two lifting and two easy endurance sessions.",
      },
      {
        q: "Should I run before or after lifting?",
        a: "Do first what matters most to you. If you can, put them on different days, or leave several hours between them.",
      },
      {
        q: "Is there an app that plans hybrid training?",
        a: "Yes. Squeeze Fit for Android has a hybrid program for running, cycling or swimming with lifting. It shares the week by your goal and what holds you back, and keeps hard runs away from leg day. The planner is part of Squeeze Pro.",
      },
    ],
    sources: [CONCURRENT],
    open: { target: "train", text: "Build your hybrid week" },
    related: ["/hyrox-training-plan", "/one-rep-max-calculator", "/macro-calculator"],
  },
  {
    path: "/hyrox-training-plan",
    updated: DATE,
    blurb: "The eight stations and how to prepare",
    kind: "guide",
    name: "HYROX training plan",
    title: "HYROX training plan for beginners: stations, weeks, gym swaps",
    description:
      "HYROX race order and distances, how many weeks to prepare, a weekly plan for 3 to 6 days, and what to do in a normal gym without sleds or a SkiErg.",
    h1: "HYROX training plan for beginners",
    answer:
      "A HYROX race is eight 1 km runs with a workout station after each. A new athlete does well with about 12 weeks: run most days easily, lift once or twice a week, and practise stations on tired legs once a week.",
    body: [
      { h: "The race, in order" },
      {
        table: {
          head: ["After run", "Station", "Distance or reps"],
          rows: [
            ["1", "SkiErg", "1,000 m"],
            ["2", "Sled push", "50 m"],
            ["3", "Sled pull", "50 m"],
            ["4", "Burpee broad jumps", "80 m"],
            ["5", "Rowing", "1,000 m"],
            ["6", "Farmers carry", "200 m"],
            ["7", "Sandbag lunges", "100 m"],
            ["8", "Wall balls", "100 reps"],
          ],
        },
      },
      { p: "The running is 1 km each time in every division. Weights change by division, so check the current rulebook for yours." },
      { h: "Your week" },
      {
        table: {
          head: ["Days a week", "Lifting", "Running", "Stations and runs"],
          rows: [["3", "1", "1", "1"], ["4", "1", "2", "1"], ["5", "2", "2", "1"], ["6", "2", "3", "1"]],
        },
      },
      { h: "The weeks before the race" },
      {
        list: [
          "Base: easy running, lifting with more reps, and learning each station slowly.",
          "Build, about 4 weeks: heavier lifting and longer rounds of run and station.",
          "Sharpen, 3 weeks: race pace running and up to half the race in one session.",
          "Taper, the last week before race week: half the lifting sets at the same weights, and shorter runs.",
        ],
      },
      { p: "These are the phases Squeeze Fit uses. For a first race it asks for at least 12 weeks from a new athlete, 8 with some training behind you and 6 for an experienced one." },
      { h: "No sleds in your gym?" },
      {
        list: [
          "Sled push: heavy walking lunges, or a leg press for many reps.",
          "Sled pull: seated cable rows, or rope pulls on a cable machine.",
          "SkiErg: straight arm cable pulldowns done fast, or the rower.",
          "Farmers carry: walk with two heavy dumbbells.",
          "Sandbag lunges: lunges with a dumbbell or a plate held at the chest.",
          "Wall balls: light dumbbell thrusters.",
        ],
      },
      { h: "Mistakes that cost time" },
      {
        list: [
          "Starting the first run too fast. Half of the race is running, and the last runs decide your time.",
          "Training stations only when fresh.",
          "Leaving wall balls out of training because they come last.",
        ],
      },
      { p: "HYROX is a trademark of its owner. Squeeze Fit is an independent app and is not connected with HYROX." },
    ],
    faq: [
      {
        q: "How long does it take to train for a first HYROX?",
        a: "About 12 weeks if you are new to training, 8 if you already train and 6 if you are experienced. More time makes it more comfortable.",
      },
      {
        q: "Can I train for HYROX in a normal gym?",
        a: "Yes. Running is a big part of the race, and every station has a close swap with cables, dumbbells or a leg press. Try the real sled at least once before race day if you can.",
      },
      {
        q: "Is there an Android app with a HYROX training plan?",
        a: "Yes. Squeeze Fit has a HYROX program that counts back from your race date, uses the weights of your division and swaps stations for what your gym has. The planner is part of Squeeze Pro.",
      },
    ],
    sources: [HYROX_RACE],
    open: { target: "train", text: "Set your race date" },
    related: ["/hybrid-training", "/exercises/squat", "/exercises/deadlift"],
  },
];
