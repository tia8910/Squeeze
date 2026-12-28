/**
 * Facts the site states in more than one place (pages, JSON-LD, llms.txt), kept here so they
 * cannot drift apart. Numbers come from core: EstimationMethod in
 * core/src/commonMain/kotlin/com/squeeze/core/model/Measurement.kt.
 */

export const ORIGIN = "https://squeeze.fit";
export const NAME = "Squeeze Fit";
export const PACKAGE = "fit.squeeze.app";
export const PLAY_URL = `https://play.google.com/store/apps/details?id=${PACKAGE}`;
export const REPO = "https://github.com/tia8910/Squeeze";

/**
 * Privacy and support contact. The address needs Cloudflare Email Routing (or any mailbox)
 * set up for squeeze.fit before the site is deployed; see docs/PLAY_RELEASE.md.
 */
export const CONTACT_EMAIL = "contact@squeeze.fit";

/**
 * SHA-256 of the key Google Play signs the app with (Play Console, App integrity, App signing
 * key certificate), as AA:BB:… pairs. Once it is here the site publishes assetlinks.json and
 * squeeze.fit/open/… links open the app straight away. Until then they lead to Google Play.
 */
export const PLAY_SIGNING_SHA256 = "1A:79:7A:38:DD:FE:7B:AD:7F:0E:15:86:D9:20:91:10:A2:2C:01:27:6A:EB:0A:0E:42:59:8A:0C:D4:7F:8F:89";

/** IndexNow key: public by design, it only proves that whoever pings search engines runs this site. */
export const INDEXNOW_KEY = "cd5a0a34fc775d64004d90f4451f5576";

/** Date of the last content change, for the sitemap and the policy pages. */
export const UPDATED_ISO = "2026-12-22";
export const UPDATED_TEXT = "22 December 2026";

/** The same for the privacy policy, which changes on its own. */
export const PRIVACY_ISO = "2026-12-28";
export const PRIVACY_TEXT = "28 December 2026";

/** The same for the pages about the app itself: home, about, accuracy and the tools hub. */
export const SITE_ISO = "2026-12-27";
export const SITE_TEXT = "27 December 2026";

export const ONE_LINE =
  "Measure body fat from a photo, check your physique, get a workout plan, a form coach that counts your reps, and macros with a meal plan. Photos stay on your phone.";

/** Accuracy (standard error against DEXA) and repeatability, in body fat points. */
export const ACCURACY: { method: string; accuracy: number; repeat: number; note: string }[] = [
  { method: "Photo scan, front and side", accuracy: 4.7, repeat: 0.6, note: "Girths measured from two photos" },
  { method: "Photo scan, front only", accuracy: 5.5, repeat: 0.7, note: "Depth taken from typical body ratios" },
  { method: "360 turn scan", accuracy: 4.5, repeat: 1.2, note: "Girths measured all the way round" },
  { method: "Tape measure (Navy equation)", accuracy: 4.2, repeat: 0.5, note: "Neck, waist and hips with a tape" },
  { method: "Skinfolds (Jackson Pollock 3 site)", accuracy: 3.5, repeat: 0.8, note: "Calipers at three sites" },
  { method: "BMI estimate", accuracy: 4.5, repeat: 0.2, note: "Height and weight only" },
  { method: "Visual match", accuracy: 5.0, repeat: 1.8, note: "You pick the closest appearance band" },
  { method: "DEXA or BodPod result you enter", accuracy: 1.5, repeat: 1.0, note: "Lab scan, used to calibrate" },
];

export const FAQ: { q: string; a: string }[] = [
  {
    q: "Can an app measure body fat from a photo?",
    a: "Yes, as an estimate. Squeeze Fit reads your silhouette from a front photo, uses your height to turn pixels into centimetres and estimates your body fat percentage. A single reading is usually within about 5 points of a DEXA scan, and repeat readings agree within about 0.6 points, so it tracks change well.",
  },
  {
    q: "Are my photos uploaded?",
    a: "No. Photos and videos are analysed on your phone and stay on your phone. Photos are stored encrypted. The scan works in airplane mode. The only optional connection is a backup of your numbers to a hidden folder in your own Google Drive.",
  },
  {
    q: "What does Squeeze Fit do besides body fat?",
    a: "A physique check muscle by muscle, a weekly workout planner, a form coach that counts your reps out loud, a video check, a training log with rest timer, a coach alarm and stopwatch, and calories, macros and a meal plan built from foods you like.",
  },
  {
    q: "Is it free?",
    a: "The body fat scan, trend, history, workout log and stopwatch are free. Squeeze Pro adds the physique check, workout planner, form coach, video check, meal plan and coaching, with a free trial for new subscribers, then monthly or yearly through Google Play.",
  },
  {
    q: "Can teenagers use it?",
    a: "Yes, from age 13. Users aged 13 to 17 get a teen program: calories for maintenance or growth only, no fat loss targets, and training that leaves reps in the tank with technique first. The app is not for children under 13.",
  },
  {
    q: "Which sports can it plan?",
    a: "Gym, calisthenics, running, cycling, swimming, Pilates, yoga, boxing, climbing, football, hybrid training, HYROX and more, alone or combined in one week.",
  },
  {
    q: "Is the app in Arabic?",
    a: "Yes. The text of the app is in English and Arabic. Exercise names and the coach's voice are in English.",
  },
  {
    q: "Is it available on iPhone?",
    a: "Squeeze Fit is on Android, through Google Play.",
  },
];
