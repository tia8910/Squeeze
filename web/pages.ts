import { CSS } from "./styles.ts";
import {
  ACCURACY,
  CONTACT_EMAIL,
  FAQ,
  NAME,
  ONE_LINE,
  ORIGIN,
  PACKAGE,
  PLAY_URL,
  REPO,
  UPDATED_TEXT,
} from "./content.ts";

/**
 * Escapes text destined for HTML.
 *
 * Everything rendered here is currently a literal in this file, so nothing is escaped out
 * of necessity today. It exists so that the first piece of dynamic content has an obvious
 * correct thing to reach for rather than being interpolated raw.
 */
export function esc(value: string): string {
  return value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/** JSON for a `<script type="application/ld+json">` block, with `<` escaped so it cannot close the tag. */
function jsonLd(data: unknown): string {
  return `<script type="application/ld+json">${JSON.stringify(data).replace(/</g, "\\u003c")}</script>`;
}

const LINK = `style="color:var(--blue)"`;

function layout(opts: {
  title: string;
  description: string;
  /** Canonical path such as "/privacy"; empty for pages that must not be indexed (404). */
  path: string;
  body: string;
  ogTitle?: string;
  head?: string;
}): string {
  const canonical = opts.path ? ORIGIN + opts.path : "";
  const ogTitle = opts.ogTitle ?? opts.title;
  const indexing = canonical
    ? `<link rel="canonical" href="${canonical}">
<meta property="og:url" content="${canonical}">`
    : `<meta name="robots" content="noindex">`;
  return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(opts.title)}</title>
<meta name="description" content="${esc(opts.description)}">
<meta name="theme-color" content="#081c45">
${indexing}
<meta property="og:site_name" content="${NAME}">
<meta property="og:type" content="website">
<meta property="og:title" content="${esc(ogTitle)}">
<meta property="og:description" content="${esc(opts.description)}">
<meta property="og:image" content="${ORIGIN}/static/og.png">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta property="og:image:alt" content="${NAME}: body fat from a photo, photos stay on your phone">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="${esc(ogTitle)}">
<meta name="twitter:description" content="${esc(opts.description)}">
<meta name="twitter:image" content="${ORIGIN}/static/og.png">
<link rel="icon" href="/static/favicon-48.png" sizes="48x48" type="image/png">
<link rel="apple-touch-icon" href="/static/icon-180.png">
${opts.head ?? ""}
<style>${CSS}</style>
</head>
<body>
<header>
  <div class="wrap bar">
    <a class="brand" href="/">
      <picture>
        <source srcset="/static/logo-dark-68.png" media="(prefers-color-scheme: dark)">
        <img src="/static/logo-68.png" alt="" width="34" height="34">
      </picture>
      <span>squeeze<i>.fit</i></span>
    </a>
    <nav>
      <a class="hide-sm" href="/#features">Features</a>
      <a class="hide-sm" href="/accuracy">Accuracy</a>
      <a href="/privacy">Privacy</a>
      <a href="${PLAY_URL}" rel="noopener">Get the app</a>
    </nav>
  </div>
</header>
${opts.body}
<footer>
  <div class="wrap footrow">
    <div>
      <a href="/">Home</a>
      <a href="/accuracy">Accuracy</a>
      <a href="/privacy">Privacy policy</a>
      <a href="/terms">Terms of use</a>
      <a href="${REPO}" rel="noopener">Source code</a>
      <a href="mailto:${CONTACT_EMAIL}">Contact</a>
    </div>
    <div class="copy">${NAME} for Android · photos stay on your phone.</div>
  </div>
</footer>
</body>
</html>`;
}

/** Feature glyphs, line icons in the brand sheet's style. */
const GLYPHS = {
  scan: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4"/><circle cx="12" cy="12" r="3"/></svg>`,
  physique:
    `<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="5" r="2.5"/><path d="M5 10l7-2 7 2M12 8v7M8 21l4-6 4 6"/></svg>`,
  plan:
    `<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/></svg>`,
  coach:
    `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 17l6-6 4 4 8-9"/><path d="M15 6h6v6"/></svg>`,
  meals:
    `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M7 3v8M5 3v5a2 2 0 004 0V3M7 11v10M17 3c-2 2-3 5-3 8h3v10"/></svg>`,
  privacy:
    `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3l8 4v5c0 5-3.4 8.6-8 9-4.6-.4-8-4-8-9V7l8-4z"/><rect x="9" y="10" width="6" height="5" rx="1"/><path d="M10 10V9a2 2 0 014 0v1"/></svg>`,
};

function homeJsonLd(): string {
  return jsonLd({
    "@context": "https://schema.org",
    "@graph": [
      {
        "@type": "Organization",
        "@id": `${ORIGIN}/#org`,
        name: NAME,
        url: `${ORIGIN}/`,
        logo: `${ORIGIN}/static/icon-512.png`,
        email: CONTACT_EMAIL,
        sameAs: [PLAY_URL, REPO],
      },
      {
        "@type": "MobileApplication",
        "@id": `${ORIGIN}/#app`,
        name: NAME,
        alternateName: "Squeeze.fit",
        operatingSystem: "Android",
        applicationCategory: "HealthApplication",
        applicationSubCategory: "Body fat and fitness tracker",
        url: `${ORIGIN}/`,
        downloadUrl: PLAY_URL,
        installUrl: PLAY_URL,
        identifier: PACKAGE,
        image: `${ORIGIN}/static/og.png`,
        description: ONE_LINE,
        featureList: [
          "Body fat scan from one photo, with optional side and 360 turn scans",
          "Body fat trend that separates real change from day to day noise",
          "Physique check for shoulders, arms, chest, back, abs and legs",
          "Weekly workout planner for gym, calisthenics, running, Pilates and yoga",
          "Form coach that counts reps out loud with pace cues, and a video check",
          "Calories, macros and a meal plan from the foods you like",
          "Photos and videos stay on your phone, no ads, no analytics",
        ],
        offers: [{
          "@type": "Offer",
          name: "Free",
          price: "0",
          priceCurrency: "USD",
          description: "Body fat scan, trend and history",
        }],
        publisher: { "@id": `${ORIGIN}/#org` },
      },
      {
        "@type": "FAQPage",
        mainEntity: FAQ.map((f) => ({
          "@type": "Question",
          name: f.q,
          acceptedAnswer: { "@type": "Answer", text: f.a },
        })),
      },
    ],
  });
}

function faqSection(): string {
  return `
  <section class="wrap" id="faq">
    <h2>Questions</h2>
    <div class="faq">
      ${FAQ.map((f) => `<details><summary>${esc(f.q)}</summary><p>${esc(f.a)}</p></details>`).join("\n      ")}
    </div>
  </section>`;
}

export function homePage(): string {
  const body = `
<main>
  <div class="wrap hero">
    <picture>
      <source srcset="/static/logo-dark.webp" media="(prefers-color-scheme: dark)">
      <img class="mark" src="/static/logo.webp" alt="${NAME} logo" width="132" height="132" fetchpriority="high">
    </picture>
    <h1>Body fat from a photo. <i>Your coach does the rest.</i></h1>
    <p class="lede">
      ${NAME} measures your body fat from one photo, checks your physique, plans your workouts,
      counts your reps and builds your meals. It all runs on your phone, so your photos stay on
      your phone.
    </p>
    <div class="cta">
      <a class="btn primary" href="${PLAY_URL}" rel="noopener">Get it on Google Play</a>
      <a class="btn secondary" href="/accuracy">How accurate is it?</a>
    </div>
  </div>

  <section class="wrap" id="features">
    <h2>Body fat scan, workout planner, form coach and meal plan</h2>
    <p class="sub">One app for Android, from the first photo to the last rep.</p>
    <div class="grid three">
      <div class="card">${GLYPHS.scan}<h3>Body fat scan from photos</h3><p>One front photo, your height and weight. Add a side photo or a 360 turn for more measured depth. Every reading shows its range.</p></div>
      <div class="card">${GLYPHS.physique}<h3>Physique check</h3><p>Shoulders, arms, chest, back, abs and legs, and what to bring up next, matched to your goal.</p></div>
      <div class="card">${GLYPHS.plan}<h3>Workout planner</h3><p>A week built for your goal and your days: gym, calisthenics, running, Pilates, yoga. Gym exercises with demos, a training log and a rest timer.</p></div>
      <div class="card">${GLYPHS.coach}<h3>Form coach and video check</h3><p>Point your camera. The coach counts your reps out loud, calls your pace and sums up each set. Record a video check and keep it on your phone.</p></div>
      <div class="card">${GLYPHS.meals}<h3>Macros and meal plan</h3><p>Calories and macros from your body and goal, meals from foods you like, timed around training. 11 micronutrients tracked.</p></div>
      <div class="card">${GLYPHS.privacy}<h3>Photos stay on your phone</h3><p>Analysed on your phone, photos stored encrypted, works in airplane mode. No ads, no analytics, no account.</p></div>
    </div>
  </section>

  <section class="wrap">
    <h2>A coach on your side</h2>
    <p class="sub">A coach voice that calls your next exercise and your rest, with Quiet, Normal or Hype levels. A coach alarm, a stopwatch with laps and intervals, and a daily tip.</p>
  </section>

  <section class="wrap" id="accuracy">
    <h2>How accurate is body fat from a photo?</h2>
    <div class="grid two">
      <div class="card">
        <h3>About 4 points from DEXA for one reading</h3>
        <p>A front and side photo scan usually lands within about 4 body fat points of a DEXA scan. Most of that gap is a steady personal offset, and one DEXA result entered in the app removes it.</p>
      </div>
      <div class="card">
        <h3>About 0.6 points between repeat readings</h3>
        <p>Repeat scans of the same body agree closely, so the trend shows real change. The app says &ldquo;no confirmed change yet&rdquo; until the movement is bigger than your own scatter.</p>
      </div>
    </div>
    <div class="cta" style="justify-content:flex-start;margin-top:22px">
      <a class="btn secondary" href="/accuracy">Every method compared</a>
    </div>
  </section>

  <section class="wrap">
    <div class="panel">
      <h2>Your photos stay on your phone</h2>
      <p style="color:var(--body);max-width:640px">
        The body scan, the form coach and every calculation run on your phone, inside the app.
        Photos are stored encrypted and videos stay in the app's private storage. The app's
        only connections are an optional backup of your numbers to a hidden folder in your own
        Google Drive, and Google Play for purchases.
      </p>
      <p class="note">No analytics, no ads, no servers of ours receiving your data.</p>
      <div class="cta" style="justify-content:flex-start;margin-top:22px">
        <a class="btn secondary" href="/privacy">Read the privacy policy</a>
      </div>
    </div>
  </section>

  <section class="wrap">
    <h2>How a scan works</h2>
    <p class="sub">All on your phone, in the app's private storage.</p>
    <div class="grid three">
      <div class="card"><h3>1 &middot; Pose and silhouette</h3><p>A pose finder locates your joints and a segmenter separates you from the background. The joints bound the search; the silhouette sets the exact level.</p></div>
      <div class="card"><h3>2 &middot; Real measurements</h3><p>Your height turns pixels into centimetres. Cross sections are treated as ellipses, so a side photo adds real depth.</p></div>
      <div class="card"><h3>3 &middot; Photos kept, encrypted</h3><p>Your scan photo is saved so you can look back at it, encrypted with a key in your phone's secure hardware. Deleting a measurement deletes its photo.</p></div>
    </div>
  </section>
${faqSection()}
</main>`;

  return layout({
    title: `${NAME}: body fat scan from photos, workout planner and meal plan`,
    description:
      "Measure body fat from a photo, check your physique, get a workout plan, a form coach that counts your reps, and macros with a meal plan. Photos stay on your phone. Android.",
    ogTitle: `${NAME}: body fat from a photo, photos stay on your phone`,
    path: "/",
    head: homeJsonLd(),
    body,
  });
}

export function accuracyPage(): string {
  const rows = ACCURACY.map((r) =>
    `<tr><th scope="row">${esc(r.method)}</th><td>&plusmn;${r.accuracy.toFixed(1)}</td><td>&plusmn;${
      r.repeat.toFixed(1)
    }</td><td>${esc(r.note)}</td></tr>`
  ).join("\n        ");
  const body = `
<main class="wrap">
  <section class="prose wide">
    <h1 class="page">How accurate is body fat from a photo?</h1>
    <p class="updated">Last updated ${UPDATED_TEXT}</p>
    <p>
      <strong>Short answer:</strong> a ${NAME} photo scan with a front and a side photo is usually
      within about 4 body fat points of a DEXA scan for a single reading, and repeat readings of
      the same body agree within about 0.6 points. So one reading is an estimate with a range, and
      the trend over weeks is reliable.
    </p>

    <h2>Every method in the app</h2>
    <p>Figures are one standard error, in body fat percentage points.</p>
    <div class="table">
      <table>
        <thead><tr><th scope="col">Method</th><th scope="col">Distance from DEXA, one reading</th><th scope="col">Repeat readings agree within</th><th scope="col">What it uses</th></tr></thead>
        <tbody>
        ${rows}
        </tbody>
      </table>
    </div>
    <p>
      Tape, skinfold and BMI figures come from published validation of those equations. Photo
      and 360 scan figures are the app's working values, built on the same equations; they have
      not yet been measured against lab scans of ${NAME} users.
    </p>

    <h2>Accuracy and repeatability are different</h2>
    <p>
      How far an estimate sits from DEXA is mostly a steady offset for each person. It barely
      moves between readings, so when you compare yourself with yourself it cancels out.
      Scatter between readings is what hides a real change, so the trend weighs every reading by
      its repeatability, not by its distance from a lab result.
    </p>

    <h2>Calibrate with one lab scan</h2>
    <p>
      If you have a DEXA or BodPod result, enter it once. The app works out your personal offset
      and applies it to later readings, which brings photo readings close to the lab scan.
    </p>

    <h2>What every reading shows</h2>
    <ul>
      <li>The estimate with its range, so you see how sure the reading is.</li>
      <li>&ldquo;No confirmed change yet&rdquo; until a change is bigger than your own scatter.</li>
      <li>Several methods combined when you use more than one, such as a photo and a tape.</li>
    </ul>

    <h2>Limits</h2>
    <ul>
      <li>Light, clothing, posture and camera height all move a photo reading. The app guides each of them during the scan.</li>
      <li>The equations were developed in adults. For users aged 13 to 17 the app shows no fat loss targets.</li>
      <li>${NAME} is a fitness tool, not a medical device.</li>
    </ul>
    <div class="cta" style="justify-content:flex-start;margin-top:28px">
      <a class="btn primary" href="${PLAY_URL}" rel="noopener">Get it on Google Play</a>
    </div>
  </section>
</main>`;

  return layout({
    title: `How accurate is body fat from a photo? · ${NAME}`,
    description:
      "A photo body fat scan is usually within about 4 points of DEXA for one reading, and repeat readings agree within about 0.6 points. Every method compared: photo, 360 scan, tape, skinfolds, BMI.",
    path: "/accuracy",
    body,
  });
}

export function privacyPage(): string {
  const body = `
<main class="wrap">
  <section class="prose">
    <h1 class="page">Privacy policy</h1>
    <p class="updated">Last updated ${UPDATED_TEXT}</p>

    <p>
      ${NAME} (Squeeze.fit) is a body composition, training and nutrition app for Android. This
      policy describes what the app and this website do with information. The short version:
      your photos and videos stay on your phone, we run no servers that receive your data, and
      the app connects only to Google, for the optional Drive backup and for Google Play.
    </p>

    <h2>What the app keeps on your phone</h2>
    <ul>
      <li><strong>Your profile:</strong> height, year of birth, sex, goal, experience, sports, training days and time, favourite foods, and a nickname if you give one.</li>
      <li><strong>Your measurements:</strong> weights, circumferences, skinfolds, body fat estimates and any lab results you enter.</li>
      <li><strong>Your training:</strong> training plans, logged sets and sessions, physique check scores, achievements and streaks.</li>
      <li><strong>Your nutrition:</strong> meal logs, foods you added and water.</li>
      <li><strong>Your photos:</strong> scan, physique check and 360 scan photos, encrypted.</li>
      <li><strong>Your video checks:</strong> the recordings you keep and their reports.</li>
      <li><strong>Your reminders and coach alarm:</strong> the times you set.</li>
      <li><strong>Your settings:</strong> theme, sound and coach voice level, reminders, screenshot and fingerprint lock preferences.</li>
    </ul>
    <p>
      All of it is kept in the app's private storage, which other apps cannot read. Deleting the
      app deletes this data from the phone.
    </p>

    <h2>Photos and videos</h2>
    <p>
      Scan photos, physique check photos, 360 scans and video check recordings are analysed on
      your phone by the app itself. Photos you keep are encrypted with a key held in your phone's
      secure hardware. Video check recordings are kept in the app's private storage; you choose
      how many to keep and can delete any of them. Photos and videos do not appear in your
      gallery. <strong>Photos and videos stay on your phone</strong>, including when Google Drive
      backup is on. Deleting a measurement or a video check deletes its photos or video.
    </p>

    <h2>Camera</h2>
    <p>
      The camera is used while you take a body scan, a 360 turn scan or a physique check, record
      a video check, use the live form coach, or photograph a gym machine. The live form coach
      reads camera frames as they arrive and keeps none of them. A gym machine photo is kept only
      while the app identifies the machine. Video checks are recorded without sound. You can pick
      an existing photo for a scan instead of taking one.
    </p>

    <h2>Sound, earbuds and the microphone</h2>
    <p>
      The app does not ask for the microphone and records no audio. Coach voice clips and sounds
      play from files inside the app. To decide whether a sound may play while your phone is on
      silent, the app checks only the type of audio output connected, such as wired or Bluetooth
      earbuds. It reads no sound and no other information about the device.
    </p>

    <h2>Notifications and the coach alarm</h2>
    <p>
      Reminders and the coach alarm are scheduled on your phone. The alarm permissions let the
      coach alarm ring on time and show over the lock screen. Notification texts carry no body
      measurements.
    </p>

    <h2>Fingerprint lock (optional)</h2>
    <p>
      If you turn on the lock, Android checks your fingerprint or face. The app learns only
      whether the check succeeded, and receives no biometric data.
    </p>

    <h2>Health Connect (optional)</h2>
    <p>
      If you connect Health Connect, Android's on-phone hub for health data, you choose on
      Android's own screen which of these the app may use. You can change or remove each one at
      any time in the app under You, Health apps, or in Health Connect.
    </p>
    <ul>
      <li><strong>Read:</strong> weight and body fat (for example from a smart scale), exercise sessions with their distance and active calories (for example from a watch), and steps. They are saved in the app as measurements and workouts, used for your trends and plans, and shown to you.</li>
      <li><strong>Write:</strong> the weight, body fat, lean mass and height you record, your strength days and logged sessions, and the meals you tick, so your other health apps can use them.</li>
      <li>This data moves between the app and Health Connect on your phone only. It is not sent to us or to anyone else, and it is not used for advertising.</li>
      <li>If you allow it, the app reads Health Connect in the background about once an hour, so readings from your scale or watch arrive without opening the app.</li>
      <li>Disconnect in the app to stop syncing and hand back every permission. What other apps can see of the data written to Health Connect is decided by your Health Connect settings.</li>
    </ul>

    <h2>Google sign in and Drive backup (optional)</h2>
    <p>You can sign in with your Google account to back up your data. If you do:</p>
    <ul>
      <li>The app receives your Google account's name and email address, to show which account is signed in. They are not part of the backup.</li>
      <li>It asks Google for the <code class="perm">drive.appdata</code> permission only. This lets the app read and write a hidden folder in your own Google Drive that only ${NAME} can see. It gives no access to any other file in your Drive.</li>
      <li>The backup contains your profile, measurements, training logs and plans, physique check scores and the foods you added. It does not contain photos, videos, your nickname or your settings.</li>
      <li>The backup is sent directly from your phone to Google over an encrypted connection and stored in your Google account, subject to <a href="https://policies.google.com/privacy" rel="noopener" ${LINK}>Google's privacy policy</a>. We do not receive a copy and cannot access it.</li>
    </ul>
    <p>
      To stop backing up, choose Sign out in the app. To delete the backup, open Google Drive, go
      to Settings, then Manage apps, find ${NAME} and choose Delete hidden app data. You can also
      remove the app's access at <a href="https://myaccount.google.com/permissions" rel="noopener" ${LINK}>myaccount.google.com/permissions</a>.
    </p>

    <h2>Google Play: purchases, promo codes and updates</h2>
    <p>
      Squeeze Pro subscriptions, free trials and promo codes are handled by Google Play. The app
      receives confirmation of a purchase and its status from Google Play, not your payment
      details. &ldquo;Have a code?&rdquo; checks an access code on your phone; any other code opens
      Google Play to apply it as a promo code. Google Play may also show a rating prompt and offer
      app updates. These are Google Play features, covered by Google's privacy policy.
    </p>

    <h2>What leaves your phone</h2>
    <p>
      Only the Drive backup, when you turn it on, and the purchase, rating and update requests
      that go to Google Play. Without a Google sign in, nothing else leaves the phone. Health
      Connect, when you connect it, is on your phone too.
    </p>

    <h2>What we do not do</h2>
    <ul>
      <li>No analytics, telemetry, crash reporting or usage tracking.</li>
      <li>No advertising and no advertising identifiers.</li>
      <li>No servers of our own that receive your data, and no accounts with us.</li>
      <li>No selling or sharing of data with anyone.</li>
    </ul>

    <h2>Sharing, when you choose it</h2>
    <p>
      The Share screen makes a card with your progress. You choose what it shows, which can
      include a photo and your weight, and you pick where it goes through Android's share sheet.
      Save writes the card to your phone's Pictures folder, where your gallery app, and any
      photo backup you use, can see it.
    </p>

    <h2>This website</h2>
    <p>
      This site serves static pages. It sets no cookies, runs no analytics and embeds no third
      party scripts. Our hosting provider, Cloudflare, processes standard request logs, such as IP
      address and user agent, to serve pages and prevent abuse.
    </p>

    <h2>Children and teens</h2>
    <p>
      ${NAME} is for people aged 13 and over; children under 13 cannot use it. Users aged 13 to
      17 get a teen program: calories for maintenance or growth only, no fat loss or body fat
      targets, and training that leaves reps in the tank. A parent or guardian with a question
      can write to us at the address below.
    </p>

    <h2>Your rights and deleting your data</h2>
    <p>
      Your data lives on your phone and, if you choose, in your own Google Drive. You can delete
      single measurements and video checks in the app, delete everything on the phone by clearing
      the app's storage in Android settings or uninstalling it, and delete the backup as described
      above. We hold no copy to disclose, correct or delete, and we are happy to answer any
      question about this.
    </p>

    <h2>Changes</h2>
    <p>
      If this policy changes, the revised version will be published here with a new date, and
      material changes will be noted in the app's release notes.
    </p>

    <h2>Contact</h2>
    <p>
      Email <a href="mailto:${CONTACT_EMAIL}" ${LINK}>${CONTACT_EMAIL}</a>.
    </p>
  </section>
</main>`;

  return layout({
    title: `Privacy policy · ${NAME}`,
    description:
      "How Squeeze Fit handles your data: photos and videos stay on your phone, no ads or analytics, optional backup of your numbers to your own Google Drive.",
    path: "/privacy",
    body,
  });
}

export function termsPage(): string {
  const body = `
<main class="wrap">
  <section class="prose">
    <h1 class="page">Terms of use</h1>
    <p class="updated">Last updated ${UPDATED_TEXT}</p>

    <p>
      These terms cover the ${NAME} app for Android and this website. By using the app you
      agree to them. Our <a href="/privacy" ${LINK}>privacy policy</a> explains how your data is
      handled.
    </p>

    <h2>Who can use the app</h2>
    <p>
      ${NAME} is for people aged 13 and over. Children under 13 cannot use it. Users aged 13 to
      17 get a teen program with no fat loss targets and gentler training, and should use the app
      with a parent's or guardian's agreement where the law where they live requires it.
    </p>

    <h2>A fitness tool, not medical advice</h2>
    <p>
      Body fat readings are estimates with a range, and plans, meals and coaching are general
      fitness guidance. ${NAME} is not a medical device and does not diagnose or treat any
      condition. Talk to a doctor before you start a new diet or training plan, especially if you
      are pregnant, injured or have a health condition.
    </p>

    <h2>Train safely</h2>
    <p>
      You are responsible for how you train. Warm up, use weights you can control, use a spotter
      or safety bars for heavy lifts, and stop if you feel pain, dizziness or shortness of breath.
      The form coach counts reps and gives cues from what the camera sees; it does not watch over
      your safety.
    </p>

    <h2>Squeeze Pro</h2>
    <ul>
      <li>The body fat scan, trend and history are free. Squeeze Pro unlocks further features and is sold as a monthly or yearly subscription through Google Play.</li>
      <li>Prices are shown in the app before you buy, in your currency, as set by Google Play.</li>
      <li>New subscribers may get a free trial. If you do not cancel before the trial ends, the subscription starts and you are charged.</li>
      <li>Subscriptions renew automatically at the end of each period until you cancel. You can cancel at any time in Google Play, under Payments and subscriptions; Pro stays on until the end of the period you paid for.</li>
      <li>Refunds follow Google Play's refund policy. Promo codes are applied by Google Play.</li>
      <li>Access codes we give out are personal, cannot be sold, and may be withdrawn.</li>
    </ul>

    <h2>Acceptable use</h2>
    <p>
      Use the app for your own fitness. Do not use it to photograph or record other people
      without their consent, and do not try to get around Squeeze Pro or misuse access codes.
    </p>

    <h2>Source code, name and logo</h2>
    <p>
      The app's source code is published under the
      <a href="https://www.gnu.org/licenses/gpl-3.0.html" rel="noopener" ${LINK}>GNU General Public License, version 3</a>.
      The ${NAME} and Squeeze.fit names and the logo are not part of that license.
    </p>

    <h2>Changes and availability</h2>
    <p>
      We improve the app over time, and features can change. If these terms change, the new
      version will be published here with a new date. Continuing to use the app after a change
      means you accept the new terms.
    </p>

    <h2>Liability</h2>
    <p>
      The app is provided as it is. To the extent the law allows, we are not liable for indirect
      loss, or for injury or harm from training or diet choices made with the app. Nothing in
      these terms limits rights you have under consumer law where you live.
    </p>

    <h2>Contact</h2>
    <p>
      Email <a href="mailto:${CONTACT_EMAIL}" ${LINK}>${CONTACT_EMAIL}</a>.
    </p>
  </section>
</main>`;

  return layout({
    title: `Terms of use · ${NAME}`,
    description:
      "The terms for using Squeeze Fit: who can use it, Squeeze Pro subscriptions through Google Play, safe training and acceptable use.",
    path: "/terms",
    body,
  });
}

export function notFoundPage(): string {
  const body = `
<main class="wrap hero">
  <h1 style="font-size:64px;margin-bottom:0">404</h1>
  <p class="lede">That page does not exist.</p>
  <div class="cta"><a class="btn primary" href="/">Back to the start</a></div>
</main>`;

  return layout({
    title: `Not found · ${NAME}`,
    description: "That page does not exist.",
    path: "",
    body,
  });
}

/** https://llmstxt.org: a short Markdown summary for assistants and agent tools. */
export function llmsTxt(): string {
  return `# ${NAME}

> ${NAME} (squeeze.fit) is an Android app that measures body fat from a photo, checks your
> physique muscle by muscle, plans your workouts, coaches your form by counting reps out loud,
> and builds calories, macros and a meal plan. Photos and videos are analysed on the phone and
> stay on the phone.

Key facts:
- Platform: Android, Google Play package ${PACKAGE}
- Category: Health and Fitness
- Price: body fat scan, trend and history are free; Squeeze Pro (free trial for new subscribers, then monthly or yearly through Google Play) adds the physique check, workout planner, form coach, video check, meal plan and coaching
- Privacy: photos and videos stay on the phone, photos stored encrypted; the scan works in airplane mode; no ads, no analytics, no account; optional backup of numbers only to a hidden folder in the user's own Google Drive
- Accuracy: a front and side photo scan is usually within about 4 body fat points of DEXA for one reading; repeat readings agree within about 0.6 points, so trends are reliable. Every reading shows its range. Tape and skinfold methods are included, and one DEXA result can calibrate future readings.
- Ages: 13 and over; users aged 13 to 17 get a teen program with no fat loss targets
- Not a medical device

## Pages
- [Home](${ORIGIN}/): features and how a scan works
- [Accuracy](${ORIGIN}/accuracy): how accurate body fat from a photo is, compared with DEXA, tape and skinfolds
- [Privacy policy](${ORIGIN}/privacy): what is stored, where, and what leaves the phone
- [Terms of use](${ORIGIN}/terms): subscriptions, safe training, acceptable use
- [Google Play](${PLAY_URL})
- [Full text for assistants](${ORIGIN}/llms-full.txt)

## Optional
- [Source code](${REPO})
`;
}

/** The same facts in full, with the FAQ and the accuracy table, in one plain file. */
export function llmsFullTxt(): string {
  const table = ACCURACY.map((r) =>
    `| ${r.method} | ±${r.accuracy.toFixed(1)} | ±${r.repeat.toFixed(1)} | ${r.note} |`
  ).join("\n");
  const faq = FAQ.map((f) => `### ${f.q}\n\n${f.a}`).join("\n\n");
  return `${llmsTxt()}
## Features

- Body fat scan from photos: one front photo, your height and weight. Add a side photo or a 360 turn scan for more measured depth. Every reading shows its range.
- Body fat trend: separates real change from day to day noise and says "no confirmed change yet" until a change is bigger than the user's own scatter.
- Physique check: shoulders, arms, chest, back, abs and legs, and what to bring up next, matched to the goal. Weak points feed the training plan.
- Workout planner: a weekly plan for gym, calisthenics, running, Pilates and yoga, alone or combined, built for the goal, experience and training days. Gym exercises with demos, a training log, rest timer and next weight to lift. Photograph a gym machine to see how to use it.
- Form coach: point the camera and the coach counts reps out loud, calls the pace and sums up each set. Video check records a set and keeps it on the phone.
- Macros and meal plan: calories and macros from the body and goal, meals from foods the user likes, timed around training, 11 micronutrients tracked.
- Coach: coach voice with Quiet, Normal or Hype levels, coach alarm, stopwatch with laps and intervals, daily tip.

## Accuracy, one standard error in body fat points

| Method | Distance from DEXA, one reading | Repeat readings agree within | What it uses |
|---|---|---|---|
${table}

Tape, skinfold and BMI figures come from published validation of those equations. Photo and 360 scan figures are the app's working values on the same equations and have not yet been measured against lab scans of the app's users.

## Questions

${faq}

## Privacy summary

Photos and videos are analysed on the phone and stay there; photos are encrypted with a key in the phone's secure hardware. The app does not use the microphone. The optional Google Drive backup holds the profile, measurements, training logs and plans, physique check scores and custom foods, in a hidden app folder only the app can see; it holds no photos or videos. Purchases and promo codes go through Google Play. No ads, analytics or trackers. Contact: ${CONTACT_EMAIL}.
`;
}
