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
  UPDATED_ISO,
  SITE_ISO,
  SITE_TEXT,
} from "./content.ts";
import { type Block, CHANGE_METHODS, type Guide, guideMarkdown, GUIDES, HUB } from "./guides.ts";

import { ABOUT_AR, AR_GUIDES, HUB_AR } from "./guides_ar.ts";

/** Words around the content, in the two languages of the site. */
const WORDS = {
  en: {
    dir: "ltr", scan: "Scan", train: "Train", fuel: "Fuel", accuracy: "Accuracy", tools: "Free tools", get: "Get the app", home: "Home",
    hub: "Free tools and guides", about: "About", privacy: "Privacy policy", terms: "Terms of use", code: "Source code", contact: "Contact",
    cookies: "Cookie settings", tag: "photos stay on your phone", for: `${NAME} for Android`, other: "العربية", table: "Table",
    crumbs: "Breadcrumb", play: "Get it on Google Play", open: "Open the app", questions: "Questions", sources: "Sources", next: "Read next",
    free: `${NAME} for Android. The body fat scan is free, and your photos stay on your phone.`,
    by: (date: string) => `Written by the ${NAME} team. Last updated ${date}. General fitness information for adults, not medical advice.`,
  },
  ar: {
    dir: "rtl", scan: "", train: "", fuel: "", accuracy: "الدقة (بالإنجليزية)", tools: "", get: "حمّل التطبيق", home: "الرئيسية",
    hub: "الأدلة", about: "عن التطبيق", privacy: "سياسة الخصوصية (بالإنجليزية)", terms: "الشروط (بالإنجليزية)", code: "الكود المصدري", contact: "تواصل معنا",
    cookies: "إعدادات ملفات الارتباط", tag: "صورك تبقى على هاتفك", for: `${NAME} لأندرويد`, other: "English", table: "جدول",
    crumbs: "مسار الصفحة", play: "حمّله من Google Play", open: "افتح التطبيق", questions: "أسئلة", sources: "المصادر", next: "اقرأ أيضًا",
    free: `${NAME} لأندرويد. مسح دهون الجسم مجاني، وصورك تبقى على هاتفك.`,
    by: (date: string) => `كتبه فريق ${NAME}. آخر تحديث ${date}. معلومات لياقة عامة للبالغين، وليست نصيحة طبية.`,
  },
};
type Lang = keyof typeof WORDS;
const langOf = (path: string): Lang => path === "/ar" || path.startsWith("/ar/") ? "ar" : "en";

/** The Arabic pages. Each is a translation of the English page without /ar in front. */
export const AR_PATHS = [HUB_AR.path, ABOUT_AR.path, ...AR_GUIDES.map((g) => g.path)];

/** The same page in the other language, or null. The two hubs are not translations of each other. */
function twin(path: string): string | null {
  if (path === HUB_AR.path || path === "/") return path === "/" ? HUB_AR.path : "/";
  if (langOf(path) === "ar") return path.slice(3);
  return AR_PATHS.includes(`/ar${path}`) ? `/ar${path}` : null;
}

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
  /** "article" for guides; pages of the site itself stay "website". */
  type?: string;
}): string {
  const canonical = opts.path ? ORIGIN + opts.path : "";
  const ogTitle = opts.ogTitle ?? opts.title;
  const lang = langOf(opts.path);
  const w = WORDS[lang];
  const other = opts.path ? twin(opts.path) : null;
  const [en, ar] = lang === "en" ? [opts.path, other] : [other, opts.path];
  const alternates = other
    ? `
<link rel="alternate" hreflang="en" href="${ORIGIN}${en}">
<link rel="alternate" hreflang="ar" href="${ORIGIN}${ar}">
<link rel="alternate" hreflang="x-default" href="${ORIGIN}${en}">`
    : "";
  const switcher = other ? `<a href="${other}" hreflang="${lang === "en" ? "ar" : "en"}" lang="${lang === "en" ? "ar" : "en"}">${w.other}</a>` : "";
  const indexing = canonical
    ? `<link rel="canonical" href="${canonical}">
<meta name="robots" content="max-image-preview:large, max-snippet:-1, max-video-preview:-1">
<meta property="og:url" content="${canonical}">${alternates}`
    : `<meta name="robots" content="noindex">`;
  return `<!DOCTYPE html>
<html lang="${lang}" dir="${w.dir}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(opts.title)}</title>
<meta name="description" content="${esc(opts.description)}">
<meta name="theme-color" content="#050b18">
<meta name="color-scheme" content="dark">
${indexing}
<meta property="og:site_name" content="${NAME}">
<meta property="og:type" content="${opts.type ?? "website"}">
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
<link rel="preload" href="/static/outfit.woff2" as="font" type="font/woff2" crossorigin>
<script src="/static/consent.js"></script>
<script async src="https://www.googletagmanager.com/gtm.js?id=GTM-TDNZRWN7"></script>
</head>
<body>
<header>
  <div class="wrap bar">
    <a class="brand" href="${lang === "ar" ? HUB_AR.path : "/"}">
      <img src="/static/logo-68.png" alt="" width="40" height="40">
      <span>squeeze<i>.fit</i></span>
    </a>
    <nav>
      <button id="sound" class="sound" type="button" aria-pressed="false" hidden><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 9.5v5h3.5L12 18.500V5.500L7.500 9.500z"/><path class="on" d="M15.500 9a4.200 4.200 0 0 1 0 6M18 6.500a7.800 7.800 0 0 1 0 11"/><path class="off" d="M16 9.500l5 5M21 9.500l-5 5"/></svg><span>Sound</span></button>
      ${
    lang === "ar" ? `<a class="hide" href="${HUB_AR.path}">${w.hub}</a>\n      <a class="hide" href="${ABOUT_AR.path}">${w.about}</a>` : `<a class="hide" href="/#scan">${w.scan}</a>
      <a class="hide" href="/#train">${w.train}</a>
      <a class="hide" href="/#fuel">${w.fuel}</a>
      <a class="hide" href="/accuracy">${w.accuracy}</a>
      <a class="hide" href="/tools">${w.tools}</a>`
  }
      ${switcher}
      <a class="pill" href="${PLAY_URL}" rel="noopener">${w.get}</a>
    </nav>
  </div>
</header>
${opts.body}
<footer>
  <div class="wrap">
    <div>
      <a href="${lang === "ar" ? HUB_AR.path : "/"}">${w.home}</a>
      ${lang === "ar" ? "" : `<a href="/tools">${w.hub}</a>`}
      <a href="${lang === "ar" ? ABOUT_AR.path : "/about"}">${w.about}</a>
      <a href="/accuracy">${w.accuracy}</a>
      <a href="/privacy">${w.privacy}</a>
      <a href="/terms">${w.terms}</a>
      <a href="${REPO}" rel="noopener">${w.code}</a>
      <a href="mailto:${CONTACT_EMAIL}">${w.contact}</a>
      <a href="/privacy#website" id="cookie-settings">${w.cookies}</a>
      ${switcher}
    </div>
    <div>${w.for} · ${w.tag}</div>
  </div>
  <div class="wrap listed">
    <a href="https://findindieapps.com" target="_blank" rel="noopener"><img src="https://findindieapps.com/api/badge/squeeze-fit?theme=dark" alt="Listed on Find Indie Apps" width="180" height="52" /></a>
  </div>
</footer>
</body>
</html>`;
}

/**
 * The Google Play badge: black, a light border, and Google's own Play logo and wordmark
 * (vector artwork, the wordmark set white as on the official dark badge).
 */
const BADGE_ART = `<svg viewBox="0 0 512 101" aria-hidden="true"><path fill="#ffffff" d="m502.725 42.462l-9.464 24.101h-.284l-9.874-24.101h-8.927l14.795 33.691l-8.454 18.739h8.675L512 42.462zm-66.878-20h-8.265v55.584h8.265zm-31.105 0h-19.874v55.584h8.328V57.005h11.577a17.635 17.635 0 0 0 18.234-17.256a17.666 17.666 0 0 0-18.265-17.288m.22 26.782h-11.766V30.316h11.798a9.464 9.464 0 0 1 0 18.928zm51.264-7.981a15.58 15.58 0 0 0-14.796 8.517l7.382 3.155a7.82 7.82 0 0 1 7.572-4.038a7.95 7.95 0 0 1 8.706 7.161v.568a18.1 18.1 0 0 0-8.612-2.177c-7.918 0-15.994 4.354-15.994 12.619c0 7.445 6.467 12.24 13.786 12.24a11.55 11.55 0 0 0 10.536-5.426h.316v4.29h8.076V56.784c0-9.874-7.382-15.363-16.91-15.363zm-.978 30.474c-2.713 0-6.499-1.388-6.499-4.732c0-4.29 4.7-5.93 8.802-5.93c2.645-.072 5.26.571 7.57 1.86a10.06 10.06 0 0 1-9.873 8.802m-299.124 7.508c-16.336.054-29.679-13.036-29.938-29.37c.26-16.334 13.602-29.424 29.938-29.37a28.1 28.1 0 0 1 20.221 8.108l-5.71 5.647a20.54 20.54 0 0 0-14.511-5.868c-11.795 0-21.357 9.562-21.357 21.357s9.562 21.357 21.357 21.357a19.72 19.72 0 0 0 14.89-5.9a16.6 16.6 0 0 0 4.385-10.094h-19.275V47.32h27.13c.296 1.655.433 3.334.41 5.016a26.4 26.4 0 0 1-6.972 18.928a27.04 27.04 0 0 1-20.568 7.98m69.497-18.928a18.739 18.739 0 1 1-37.446 0a18.739 18.739 0 1 1 37.446 0m-8.202 0a10.568 10.568 0 1 0-21.042 0a10.568 10.568 0 1 0 21.042 0m50.159 0c0 10.332-8.376 18.707-18.707 18.707s-18.708-8.375-18.708-18.707s8.376-18.707 18.708-18.707s18.707 8.375 18.707 18.707m-8.17 0a10.568 10.568 0 1 0-21.042 0a10.568 10.568 0 1 0 21.041 0m49.117-17.76v33.975c0 13.943-8.297 19.685-18.076 19.685a18.14 18.14 0 0 1-16.846-11.041l7.161-3.155a10.5 10.5 0 0 0 9.464 6.72c6.31 0 10.158-3.88 10.158-11.105v-2.713h-.315a13 13 0 0 1-9.843 4.322c-10.454 0-18.928-8.474-18.928-18.928s8.474-18.928 18.928-18.928a13.2 13.2 0 0 1 9.969 4.227h.315v-3.154h8.013zm-7.35 17.855a10.694 10.694 0 0 0-10.127-11.546a10.98 10.98 0 0 0-10.6 11.546a10.884 10.884 0 0 0 10.6 11.388a10.57 10.57 0 0 0 10.127-11.388m21.956-37.888v55.554h-8.328V22.524zm32.808 44.04l6.499 4.29a18.93 18.93 0 0 1-15.773 8.39a18.33 18.33 0 0 1-18.581-18.927c-.765-8.82 5.21-16.81 13.888-18.57c8.676-1.76 17.292 3.271 20.024 11.693l.852 2.177l-25.237 10.441a9.685 9.685 0 0 0 9.211 5.742a10.85 10.85 0 0 0 9.117-5.237m-19.905-6.815l16.972-7.003a7.38 7.38 0 0 0-7.067-4.007a10.38 10.38 0 0 0-9.905 11.01"/><path fill="#ea4335" d="M42.714 48.203L.38 92.557a11.483 11.483 0 0 0 16.814 6.815l47.635-27.13z"/><path fill="#fbbc04" d="m85.523 40.663l-20.6-11.798l-23.187 20.348l23.281 22.965L85.46 60.506a11.199 11.199 0 0 0 0-19.843z"/><path fill="#4285f4" d="M.379 8.391A11 11 0 0 0 0 11.294v78.361c.003.98.13 1.955.379 2.902L44.165 49.34z"/><path fill="#34a853" d="m43.03 50.474l21.893-21.609L17.35 1.61A11.74 11.74 0 0 0 11.45 0A11.48 11.48 0 0 0 .38 8.36z"/></svg><span>GET IT ON</span>`;
const BADGE = `<a class="gp" href="${PLAY_URL}" rel="noopener" aria-label="Get it on Google Play">${BADGE_ART}</a>`;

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
        "@type": "WebSite",
        "@id": `${ORIGIN}/#site`,
        name: NAME,
        alternateName: "Squeeze.fit",
        url: `${ORIGIN}/`,
        inLanguage: "en",
        publisher: { "@id": `${ORIGIN}/#org` },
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
        sameAs: PLAY_URL,
        inLanguage: ["en", "ar"],
        image: `${ORIGIN}/static/og.png`,
        description: ONE_LINE,
        featureList: [
          "Body fat scan from one photo, with optional side and 360 turn scans",
          "Body fat trend that separates real change from day to day noise",
          "Physique check for shoulders, arms, chest, back, abs and legs",
          "Weekly workout planner for gym, calisthenics, running, hybrid training, HYROX, Pilates, yoga and more",
          "Form coach that counts reps out loud with pace cues, and a video check",
          "Calories, macros and a meal plan from the foods you like",
          "Photos and videos stay on your phone, no ads, usage stats only if you turn them on",
        ],
        offers: [{
          "@type": "Offer",
          name: "Free",
          price: "0",
          priceCurrency: "USD",
          description: "Body fat scan, trend, history, workout log and stopwatch",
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

/** The shaker's sample day: grams of protein, carbs and fat, and what is already eaten. */
const MEALS = [
  { name: "Oats and berries", grams: [28, 65, 12], on: true },
  { name: "Chicken rice bowl", grams: [52, 70, 16], on: true },
  { name: "Greek yoghurt", grams: [24, 18, 6], on: false },
  { name: "Salmon and potatoes", grams: [45, 52, 28], on: false },
];

/** Moves on show: file name, label, and whether there is a clip of it rather than two stills. */
const MOVES: [string, string, boolean][] = [
  ["squat", "Squat", false],
  ["pullup", "Pull up", true],
  ["deadlift", "Deadlift", true],
  ["pushup", "Push up", false],
  ["plank", "Plank", true],
];

export function homePage(): string {
  const check = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12.500l4.500 4.500L19 7.500"/></svg>`;
  const meals = MEALS.map((m) =>
    `<li><button type="button" data-meal="${m.grams.join(",")}" aria-pressed="${m.on}"><b>${esc(m.name)}</b><span>${
      m.grams[0] * 4 + m.grams[1] * 4 + m.grams[2] * 9
    } kcal</span><i>${check}</i></button></li>`
  ).join("\n        ");
  const moves = MOVES.map(([file, name, clip]) => {
    const start = `/static/move-${file}-a.webp`;
    const picture = clip
      ? `<video preload="none" src="/static/train-${file}.mp4" poster="${start}" muted loop playsinline aria-label="${name}"></video>`
      : `<img loading="lazy" src="${start}" alt="${name}, start" width="240" height="340"><img class="b" loading="lazy" src="/static/move-${file}-b.webp" alt="" width="240" height="340">`;
    return `<figure>${picture}<figcaption>${name}</figcaption></figure>`;
  }).join("\n      ");
  // The same figures as the accuracy page, shortest first; the longest fills the row.
  const worst = Math.max(...ACCURACY.map((x) => x.accuracy));
  const rows = [...ACCURACY].sort((x, y) => x.accuracy - y.accuracy).map((x) =>
    `<li class="${/^(Photo|360)/.test(x.method) ? "ours" : ""}"><span>${esc(x.method)}</span><i style="--w:${
      Math.round(x.accuracy / worst * 100)
    }%"></i><b>${x.accuracy.toFixed(1)}</b></li>`
  ).join("\n      ");
  const body = `
<main>
<section class="journey" id="journey">
  <div class="stick"><canvas id="holo" aria-hidden="true"></canvas><img class="cut" src="/static/coach-cut.webp" alt="Your coach, standing for a body scan" width="540" height="968" fetchpriority="high"></div>
  <div class="chapters">
    <div class="chapter first">
      <h1>Body fat from a photo. Your coach does the rest.</h1>
      <p>One photo gives your body fat, muscle by muscle detail, a weekly plan and meals to match. All on your phone.</p>
      <div class="cta">${BADGE}<a class="more" href="#scan">See how it reads you</a></div>
    </div>
    <div class="chapter" id="scan">
      <h2>It finds your joints first</h2>
      <p>Pose and outline come from the photo, on the phone. Your coach talks you into position, and the photo takes itself.</p>
    </div>
    <div class="chapter">
      <h2>Then it measures you</h2>
      <p>Your height turns pixels into centimetres. A side photo or a 360 turn adds real depth.</p>
    </div>
    <div class="chapter">
      <h2>Physique check, muscle by muscle</h2>
      <p>Each group gets its own score, and your arms are compared left against right, so you know what to train next.</p>
    </div>
    <div class="chapter last">
      <h2>One number, with its range</h2>
      <div class="figure">16.4<small>%</small></div>
      <p>Between 11.7 and 21.1 for a single photo. Repeat scans agree within about 0.6 points, so the trend is what you trust. Sample reading.</p>
    </div>
  </div>
</section>

<section class="road">
  <div class="in2">
    <div class="holdroad"><canvas id="roadholo" aria-hidden="true"></canvas></div>
    <div>
      <h2>Slide to your goal</h2>
      <p class="say">Set a target and a date. The app draws the road, splits it into checkpoints and finds a new route when life gets in the way.</p>
      <div class="reading"><div class="figure"><span id="roadfat">16.4</span><small>%</small></div><div id="roaddate">Today</div></div>
      <label class="dial"><span class="sr">Date on the road</span><input id="dial" type="range" min="0" max="1000" value="390"></label>
      <div class="marks"><span>Start, 19.2%</span><span>Goal, 12%</span></div>
      <p class="note">An illustration on the coach, with sample numbers.</p>
    </div>
  </div>
</section>

<section class="train" id="train">
  <canvas id="burst" aria-hidden="true"></canvas>
  <div class="head"><h2>Load the bar</h2><p class="say">The training log picks your next weight from your last session and catches every record. Try it here: go past 80.</p></div>
  <canvas id="bar" role="img" aria-label="A barbell loaded with the chosen weight"></canvas>
  <div class="load">
    <button type="button" id="less" aria-label="Take off 2.5 kilos">\u2212</button>
    <div class="figure"><span id="kg">80</span><small>kg</small></div>
    <button type="button" id="more" aria-label="Add 2.5 kilos">+</button>
  </div>
  <button type="button" id="lift" class="btn">Log the set</button>
  <p id="said" role="status">Your best is 80 kg. Add weight and log it.</p>
</section>

<section class="coachband">
  <video preload="none" src="/static/coach-main.mp4" poster="/static/coach-main.webp" muted loop playsinline aria-label="The coach curling a dumbbell"></video>
  <div class="over">
    <h2>He counts every rep out loud</h2>
    <p>Form coach watches through your camera and fixes one thing at a time. He calls your next exercise, times your rest and talks you through the morning. Pick Quiet, Normal or Hype.</p>
  </div>
</section>

<section class="moves">
  <div class="head"><h2>Workout planner for your days</h2><p class="say">Six training splits, 81 exercises, each with a demo, the steps and the mistakes to avoid.</p></div>
  <div class="reel" tabindex="0" role="group" aria-label="Exercise demos">
      ${moves}
  </div>
</section>

<section class="fuel" id="fuel">
  <div class="in2">
    <div>
      <h2>Fill the shaker</h2>
      <p class="say">Calories, macros and a meal plan built from foods you like, with your carbs around training. Tap what you ate.</p>
      <ul class="meals">
        ${meals}
      </ul>
      <dl><div><dt>Protein</dt><dd id="protein">80 g</dd></div><div><dt>Carbs</dt><dd id="carbs">135 g</dd></div><div><dt>Fat</dt><dd id="fat">28 g</dd></div></dl>
    </div>
    <div class="glass"><canvas id="shaker" role="img" aria-label="A shaker filling with protein, carbs and fat"></canvas></div>
  </div>
</section>

<section class="honest">
  <div class="in2">
    <div>
      <h2>Honest numbers, every method compared</h2>
      <p class="say">How far one reading can sit from a DEXA scan, in body fat points. Shorter is closer. Enter one lab result and the app removes your own offset.</p>
      <p class="note">Photo and 360 figures are the app's working values. They have not yet been measured against lab scans of our users. <a href="/accuracy">How we work them out</a></p>
    </div>
    <ul class="bars arrive">
      ${rows}
    </ul>
  </div>
</section>

<section class="private">
  <canvas id="zero" role="img" aria-label="Zero"></canvas>
  <div><h2>Photos sent anywhere: zero</h2><p class="say">The scan and the coach run inside the app. Photos are encrypted with a key in your phone's secure hardware. It works in airplane mode.</p></div>
</section>

<section class="prosec">
  <div class="in2">
    <div><h2>Squeeze Pro is the full coach</h2><p class="say">A free trial for new subscribers, then monthly or yearly through Google Play.</p><a class="btn" href="${PLAY_URL}" rel="noopener">Start free trial</a></div>
    <ul><li>Physique check, muscle by muscle</li><li>Weekly plan in your favourite split</li><li>Form coach and video check</li><li>Meal plan and nutrient gaps</li><li>Records and next targets</li></ul>
  </div>
</section>
<section class="wrap free">
  <h2>Free tools, no app needed</h2>
  <p class="say">The same formulas the app uses. They run in your browser, and what you type stays there.</p>
  ${linkList(GUIDES.filter((g) => g.kind === "tool"))}
  <p class="note"><a href="/tools">All tools, guides and exercises</a></p>
</section>
${faqSection()}
<section class="final">
  <img src="/static/logo.webp" alt="" width="120" height="120" loading="lazy">
  <h2>Start with one photo</h2>
  <p class="say">The body fat scan is free. Your photos stay on your phone.</p>
  ${BADGE}
</section>
</main>
<script src="/static/motion.js" defer></script>`;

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

/** Links in a guide's text, written [words](/path). Everything else is escaped. */
function rich(text: string): string {
  return esc(text).replace(/\[([^\]]+)\]\((\/[^)\s]*)\)/g, '<a href="$2">$1</a>');
}

function linkList(guides: Guide[]): string {
  return `<ul class="links">${
    guides.map((g) => `<li><a href="${g.path}"><b>${esc(g.name)}</b><span>${esc(g.blurb)}</span></a></li>`)
      .join("")
  }</ul>`;
}

/** The Play listing with the page it came from, so Play Console can show which pages bring installs. */
function playFrom(path: string): string {
  const campaign = path.slice(1).replace(/\//g, "_") || "home";
  return `${PLAY_URL}&amp;referrer=${encodeURIComponent(`utm_source=squeeze.fit&utm_medium=web&utm_campaign=${campaign}`)}`;
}

function block(b: Block, w = WORDS.en as (typeof WORDS)[Lang]): string {
  if ("h" in b) return `<h2>${esc(b.h)}</h2>`;
  if ("p" in b) return `<p>${rich(b.p)}</p>`;
  if ("list" in b) return `<ul>${b.list.map((x) => `<li>${rich(x)}</li>`).join("")}</ul>`;
  if ("steps" in b) return `<ol>${b.steps.map((x) => `<li>${rich(x)}</li>`).join("")}</ol>`;
  const head = b.table.head.map((x) => x ? `<th scope="col">${esc(x)}</th>` : "<td></td>").join("");
  const rows = b.table.rows.map(([first, ...rest]) =>
    `<tr><th scope="row">${esc(first)}</th>${rest.map((x) => `<td>${esc(x)}</td>`).join("")}</tr>`
  ).join("");
  // Two columns fit a phone when the text may wrap; wider tables scroll.
  return `<div class="table${b.table.head.length === 2 ? " pair" : ""}" tabindex="0" role="group" aria-label="${w.table}"><table><thead><tr>${head}</tr></thead><tbody>${rows}</tbody></table></div>`;
}

/* ---- calculator forms: hidden until static/tools.js runs, since they do nothing without it ---- */

function input(name: string, label: string, value: string, unit = "", extra = ""): string {
  const u = unit ? ` <small${unit.includes("|") ? ` data-unit="${unit}"` : ""}>${unit.split("|")[0]}</small>` : "";
  return `<label${extra}><span>${label}${u}</span><input name="${name}" type="number" inputmode="decimal" min="0" step="any" value="${value}"></label>`;
}
function choice(name: string, legend: string, options: [string, string][]): string {
  return `<fieldset><legend>${legend}</legend>${
    options.map(([v, text], i) => `<label><input type="radio" name="${name}" value="${v}"${i ? "" : " checked"}><span>${text}</span></label>`).join("")
  }</fieldset>`;
}
const UNITS = choice("units", "Units", [["metric", "Metric"], ["us", "US"]]);
const SEX = choice("sex", "Sex", [["male", "Man"], ["female", "Woman"]]);
const HEIGHT = input("height", "Height", "180", "cm", " data-metric") + input("feet", "Height", "", "ft", " data-us hidden") +
  input("inches", "and", "", "in", " data-us hidden");

function toolForm(tool: NonNullable<Guide["tool"]>): string {
  const select = (name: string, label: string, options: [string, string][], start = "") =>
    `<label class="long"><span>${label}</span><select name="${name}">${
      options.map(([v, text]) => `<option value="${v}"${v === start ? " selected" : ""}>${esc(text)}</option>`).join("")
    }</select></label>`;
  const fields = {
    fat: `<div class="picks">${SEX}${UNITS}</div>${input("age", "Age", "30")}${HEIGHT}${input("neck", "Neck", "38", "cm|in")}${
      input("waist", "Waist", "85", "cm|in")
    }${input("hip", "Hips", "", "cm|in", " data-female hidden")}`,
    ffmi: `<div class="picks">${SEX}${UNITS}</div>${HEIGHT}${input("weight", "Weight", "80", "kg|lb")}${input("bodyfat", "Body fat", "15", "%")}`,
    orm: `<div class="picks">${UNITS}</div>${input("weight", "Weight lifted", "80", "kg|lb")}${input("reps", "Reps", "8")}`,
    change: `${select("method", "Method", CHANGE_METHODS.map((m) => [String(m.repeat), m.name]))}${input("before", "First reading", "18.4", "%")}${
      input("after", "Latest reading", "17.1", "%")
    }`,
    macros: `<div class="picks">${SEX}${UNITS}</div>${input("age", "Age", "30")}${HEIGHT}${input("weight", "Weight", "80", "kg|lb")}${
      input("bodyfat", "Body fat, if you know it", "", "%")
    }${select("days", "Training days a week", ["0", "1", "2", "3", "4", "5", "6", "7"].map((d) => [d, d]), "3")}${
      select("goal", "Goal", [["lose", "Lose fat"], ["hold", "Hold weight, gain shape"], ["build", "Build muscle"]])
    }`,
  }[tool];
  return `<div class="calc"><form data-tool="${tool}" hidden>${fields}</form><div id="result" aria-live="polite"><p>This calculator needs JavaScript. The formula and an example are below.</p></div></div>
    <p class="note">Worked out in your browser. What you type is not sent or saved.</p>`;
}

function guideJsonLd(g: Guide): string {
  const url = ORIGIN + g.path;
  const lang = langOf(g.path);
  const w = WORDS[lang];
  const org = { "@type": "Organization", "@id": `${ORIGIN}/#org`, name: NAME, url: `${ORIGIN}/`, logo: `${ORIGIN}/static/icon-512.png` };
  const image = g.move ? `${ORIGIN}/static/move-${g.move.file}-a.webp` : `${ORIGIN}/static/og.png`;
  const graph: unknown[] = [
    {
      "@type": "BreadcrumbList",
      itemListElement: (lang === "ar" ? [[HUB_AR.title, ORIGIN + HUB_AR.path], [g.name, url]] : [[w.home, `${ORIGIN}/`], [w.hub, ORIGIN + HUB.path], [g.name, url]]).map(([name, item], i) => ({
        "@type": "ListItem", position: i + 1, name, item,
      })),
    },
    g.tool
      ? {
        "@type": "WebApplication", name: g.name, url, description: g.description, applicationCategory: "HealthApplication",
        operatingSystem: "Any", browserRequirements: "Requires JavaScript", isAccessibleForFree: true,
        offers: { "@type": "Offer", price: "0", priceCurrency: "USD" }, publisher: org, dateModified: g.updated?.iso ?? UPDATED_ISO,
      }
      : {
        "@type": "Article", headline: g.h1, description: g.description, mainEntityOfPage: url, image, inLanguage: lang,
        author: org, publisher: org, datePublished: g.updated?.iso ?? GUIDES_PUBLISHED, dateModified: g.updated?.iso ?? UPDATED_ISO,
        about: { "@id": `${ORIGIN}/#app` },
        ...(g.sources ? { citation: g.sources.map((s) => s.url ? { "@type": "CreativeWork", name: s.text, url: s.url } : s.text) } : {}),
      },
    {
      "@type": "FAQPage",
      mainEntity: g.faq.map((f) => ({ "@type": "Question", name: f.q, acceptedAnswer: { "@type": "Answer", text: f.a } })),
    },
  ];
  if (g.move?.clip) {
    graph.push({
      "@type": "VideoObject", name: `${g.name} demo`, description: g.answer, thumbnailUrl: image,
      contentUrl: `${ORIGIN}/static/train-${g.move.file}.mp4`, uploadDate: `${GUIDES_PUBLISHED}T00:00:00Z`,
    });
  }
  return jsonLd({ "@context": "https://schema.org", "@graph": graph });
}

const GUIDES_PUBLISHED = "2026-12-22";

export function guidePage(g: Guide): string {
  const w = WORDS[langOf(g.path)];
  const arabic = w === WORDS.ar;
  const start = g.move && `/static/move-${g.move.file}-a.webp`;
  const demo = !g.move ? "" : g.move.clip
    ? `<figure class="demo"><video controls muted loop playsinline preload="none" poster="${start}" src="/static/train-${g.move.file}.mp4" width="240" height="340" aria-label="${esc(g.name)} demo"></video></figure>`
    : `<figure class="demo two"><img src="${start}" alt="${esc(g.name)}, start position" width="240" height="340"><img src="/static/move-${g.move.file}-b.webp" alt="${esc(g.name)}, bottom position" width="240" height="340"></figure>`;
  const related = g.related.map((path) => {
    if (path === ABOUT_AR.path) return { path, name: ABOUT_AR.h1 };
    const found = [...GUIDES, ...AR_GUIDES].find((x) => x.path === path);
    return found ? { path, name: found.name } : { path, name: "How accurate is each method" };
  });
  const body = `
<main class="wrap">
  <article class="prose wide">
    <nav class="crumbs" aria-label="${w.crumbs}">${
    arabic ? `<a href="${HUB_AR.path}">${HUB_AR.title}</a>` : `<a href="/">${w.home}</a> <span aria-hidden="true">/</span> <a href="${HUB.path}">${w.hub}</a>`
  }</nav>
    <h1 class="page">${esc(g.h1)}</h1>
    <p class="lead">${rich(g.answer)}</p>
    ${g.tool ? toolForm(g.tool) : ""}
    ${demo}
    ${g.body.map((b) => block(b, w)).join("\n    ")}
    <aside class="next">
      <h2>${esc(g.open.text)}</h2>
      <p>${w.free}</p>
      <div class="cta"><a class="gp" href="${playFrom(g.path)}" rel="noopener" aria-label="${w.play}">${BADGE_ART}</a><a class="more" href="/open/${g.open.target}" rel="nofollow">${w.open}</a></div>
    </aside>
    <h2>${w.questions}</h2>
    <div class="faq">${g.faq.map((f) => `<details><summary>${esc(f.q)}</summary><p>${esc(f.a)}</p></details>`).join("")}</div>
    ${
    g.sources
      ? `<h2>${w.sources}</h2><ul class="src">${
        g.sources.map((s) => `<li>${s.url ? `<a href="${s.url}" rel="noopener">${esc(s.text)}</a>` : esc(s.text)}</li>`).join("")
      }</ul>`
      : ""
  }
    <h2>${w.next}</h2>
    <ul>${related.map((r) => `<li><a href="${r.path}">${esc(r.name)}</a></li>`).join("")}</ul>
    <p class="updated">${w.by(g.updated?.text ?? UPDATED_TEXT)}</p>
  </article>
</main>${g.tool ? '\n<script type="module" src="/static/tools.js"></script>' : ""}`;
  return layout({ title: g.title, description: g.description, path: g.path, body, head: guideJsonLd(g), type: "article" });
}

/** The Arabic front door: what the app is, and the Arabic pages. */
export function arabicHubPage(): string {
  const about = { path: ABOUT_AR.path, name: ABOUT_AR.h1, blurb: "حقائق التطبيق في صفحة واحدة" };
  const body = `
<main class="wrap">
  <section class="prose wide">
    <h1 class="page">${HUB_AR.title}</h1>
    <p class="lead">${esc(ABOUT_AR.lead)}</p>
    <div class="cta">${BADGE}</div>
    <h2>ابدأ من هنا</h2>
    <ul class="links">${[about, ...AR_GUIDES].map((g) => `<li><a href="${g.path}"><b>${esc(g.name)}</b><span>${esc(g.blurb)}</span></a></li>`).join("")}</ul>
    <p>الحاسبات المجانية وأدلة التمارين متاحة <a href="${HUB.path}">بالإنجليزية</a>.</p>
  </section>
</main>`;
  return layout({
    title: `${HUB_AR.title}: قياس دهون الجسم من صورة`,
    description: HUB_AR.description,
    path: HUB_AR.path,
    body,
    head: jsonLd({
      "@context": "https://schema.org",
      "@type": "CollectionPage",
      name: HUB_AR.title,
      url: ORIGIN + HUB_AR.path,
      inLanguage: "ar",
      description: HUB_AR.description,
      about: appNode("تطبيق أندرويد يقدّر دهون الجسم من صورة ويخطط التدريب والوجبات."),
    }),
  });
}

export function arabicAboutPage(): string {
  const a = ABOUT_AR;
  const bullets = (x: string[]) => `<ul>${x.map((t) => `<li>${esc(t)}</li>`).join("")}</ul>`;
  const body = `
<main class="wrap">
  <article class="prose wide">
    <h1 class="page">${esc(a.h1)}</h1>
    <p class="lead">${esc(a.lead)}</p>
    <h2>الحقائق</h2>
    ${block({ table: { head: ["", NAME], rows: a.facts } }, WORDS.ar)}
    <h2>كيف يعمل؟</h2>
    <ol>${a.steps.map((t) => `<li>${esc(t)}</li>`).join("")}</ol>
    <h2>يناسبك إذا كنت</h2>
    ${bullets(a.suits)}
    <h2>لا يناسبك إذا كنت</h2>
    ${bullets(a.not)}
    <h2>من يصنعه؟</h2>
    <p>${NAME} تطبيق مستقل، ويُكتب أيضًا <bdi>Squeeze.fit</bdi>. لا تربطه صلة بنوادٍ أو ملابس أو تطبيقات أخرى تحمل اسمًا مشابهًا، واسم حزمته على Google Play هو <code class="perm" dir="ltr">${PACKAGE}</code>. الكود المصدري <a href="${REPO}" rel="noopener">متاح للجميع</a>، فيمكن التحقق مما يقوله عن الخصوصية. راسلنا على <a href="mailto:${CONTACT_EMAIL}"><bdi>${CONTACT_EMAIL}</bdi></a>.</p>
    <div class="cta">${BADGE}</div>
    <h2>${WORDS.ar.next}</h2>
    <ul>${AR_GUIDES.slice(0, 3).map((g) => `<li><a href="${g.path}">${esc(g.name)}</a></li>`).join("")}</ul>
    <p class="updated">آخر تحديث ${AR_GUIDES[0].updated!.text}.</p>
  </article>
</main>`;
  return layout({
    title: a.title,
    description: a.description,
    path: a.path,
    body,
    head: jsonLd({
      "@context": "https://schema.org",
      "@type": "AboutPage",
      url: ORIGIN + a.path,
      name: a.h1,
      inLanguage: "ar",
      dateModified: SITE_ISO,
      mainEntity: appNode(a.lead),
    }),
  });
}

export function hubPage(): string {
  const part = (title: string, kind: Guide["kind"]) => `<h2>${title}</h2>${linkList(GUIDES.filter((g) => g.kind === kind))}`;
  const body = `
<main class="wrap">
  <section class="prose wide">
    <h1 class="page">${HUB.title}</h1>
    <p class="lead">Quick answers with the working shown. The calculators use the same formulas as the ${NAME} app and run in your browser.</p>
    ${part("Calculators", "tool")}
    ${part("Guides", "guide")}
    ${part("Exercises", "exercise")}
    <p><a href="/accuracy">How accurate is body fat from a photo?</a> · <a href="/about">What is ${NAME}?</a></p>
  </section>
</main>`;
  return layout({
    title: `${HUB.title} · ${NAME}`,
    description: HUB.description,
    path: HUB.path,
    body,
    head: jsonLd({
      "@context": "https://schema.org",
      "@type": "ItemList",
      name: HUB.title,
      itemListElement: GUIDES.map((g, i) => ({ "@type": "ListItem", position: i + 1, name: g.name, url: ORIGIN + g.path })),
    }),
  });
}

/** The app for structured data on pages other than the home page, tied to the full entry there. */
function appNode(description: string) {
  return {
    "@type": "MobileApplication", "@id": `${ORIGIN}/#app`, name: NAME, alternateName: "Squeeze.fit", operatingSystem: "Android",
    applicationCategory: "HealthApplication", identifier: PACKAGE, url: `${ORIGIN}/`, installUrl: PLAY_URL, sameAs: PLAY_URL,
    description, offers: { "@type": "Offer", price: "0", priceCurrency: "USD" },
  };
}

/** The app in plain facts, on one page: what it is, who it suits, what it costs and what it does not do. */
const ABOUT: { facts: [string, string][]; suits: string[]; not: string[] } = {
  facts: [
    ["What it is", "A body fat scanner, training planner, form coach and meal planner in one Android app"],
    ["Platform", "Android phones, through Google Play. No iPhone version"],
    ["Package name", PACKAGE],
    ["Website", "squeeze.fit"],
    ["Languages", "English and Arabic text, English coach voice"],
    ["Free", "Body fat scan, trend, history, workout log and stopwatch"],
    ["Squeeze Pro", "Physique check, workout planner, form coach, video check, meal plan and coaching. Monthly or yearly through Google Play, with a free trial for new subscribers"],
    ["Photos and videos", "Read on the phone, stored there, not uploaded"],
    ["Account", "Not needed"],
    ["Ads", "None"],
    ["Age", "13 and over, with a teen program up to 17"],
    ["Medical device", "No"],
    ["Source code", "Public on GitHub"],
  ],
  suits: [
    "You want to see your body fat and muscle change at home, without a lab visit each time.",
    "You do not want body photos on somebody else's server.",
    "You want one app to go from the number to the training week and the meals.",
    "You train alone and want someone to count your reps and call the fix.",
    "You mix sports, such as lifting and running, or prepare for HYROX.",
  ],
  not: [
    "You use an iPhone.",
    "You need a medical measurement. Ask for a DEXA scan.",
    "You want a photo method with its own published lab study. The photo scan has not been measured against lab scans of its users yet.",
  ],
};

export function aboutPage(): string {
  const body = `
<main class="wrap">
  <article class="prose wide">
    <h1 class="page">What is ${NAME}?</h1>
    <p class="lead">${NAME} is an Android app that estimates body fat from a photo, checks your physique muscle by muscle, plans your training week, counts your reps out loud and builds meals from foods you like. Your photos are read on your phone and stay there.</p>
    <h2>The facts</h2>
    ${block({ table: { head: ["", NAME], rows: ABOUT.facts } })}
    <h2>How it works</h2>
    <ol>
      <li>Take one front photo. Add a side photo or a 360 turn for more depth.</li>
      <li>See your body fat with its range. Repeat scans agree within about 0.6 points, so the trend is what you follow. <a href="/accuracy">Accuracy in full</a>.</li>
      <li>Set a goal and a date, and the app draws the road to it.</li>
      <li>Train the week it plans and log your sets. The next weight is ready for you.</li>
      <li>Scan again, and the plan moves with you.</li>
    </ol>
    <h2>It suits you if</h2>
    <ul>${ABOUT.suits.map((x) => `<li>${esc(x)}</li>`).join("")}</ul>
    <h2>It is not for you if</h2>
    <ul>${ABOUT.not.map((x) => `<li>${esc(x)}</li>`).join("")}</ul>
    <h2>Who makes it</h2>
    <p>${NAME} is an independent app. It is also written Squeeze.fit. It is not connected with gyms, clothes or other apps that have a similar name: the package name on Google Play is <code class="perm">${PACKAGE}</code>. The code is <a href="${REPO}" rel="noopener">public</a>, so what it says about privacy can be checked. Questions go to <a href="mailto:${CONTACT_EMAIL}">${CONTACT_EMAIL}</a>.</p>
    <div class="cta" style="justify-content:flex-start;margin-top:28px">${BADGE}</div>
    <h2>Read next</h2>
    <ul><li><a href="/choose-body-fat-app">How to choose a body fat app</a></li><li><a href="/body-fat-from-photo">Body fat from a photo</a></li><li><a href="/private-fitness-app">Private fitness apps</a></li></ul>
    <p class="updated">Last updated ${SITE_TEXT}.</p>
  </article>
</main>`;
  return layout({
    title: `What is ${NAME}? The app in plain facts`,
    description:
      `${NAME} is an Android app for body fat scans from a photo, training plans, rep counting and meal plans. What is free, what Pro adds, who it suits and who it does not.`,
    path: "/about",
    body,
    head: jsonLd({
      "@context": "https://schema.org",
      "@type": "AboutPage",
      url: `${ORIGIN}/about`,
      name: `What is ${NAME}?`,
      dateModified: SITE_ISO,
      mainEntity: appNode(ONE_LINE),
    }),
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
    <p class="updated">Last updated ${SITE_TEXT}</p>
    <p>
      <strong>Short answer:</strong> a ${NAME} photo scan with a front and a side photo is usually
      within about 5 body fat points of a DEXA scan for a single reading, and repeat readings of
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

    <p>
      In published research on a different photo system, 134 adults were compared with DEXA and the
      average miss was 2.16 points. <a href="/body-fat-from-photo">How a photo becomes a number, with the study</a>.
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
      "A photo body fat scan is usually within about 5 points of DEXA for one reading, and repeat readings agree within about 0.6 points. Every method compared: photo, 360 scan, tape, skinfolds, BMI.",
    path: "/accuracy",
    type: "article",
    head: jsonLd({
      "@context": "https://schema.org",
      "@type": "Article",
      headline: "How accurate is body fat from a photo?",
      mainEntityOfPage: `${ORIGIN}/accuracy`,
      image: `${ORIGIN}/static/og.png`,
      inLanguage: "en",
      author: { "@type": "Organization", "@id": `${ORIGIN}/#org`, name: NAME, url: `${ORIGIN}/` },
      publisher: { "@type": "Organization", "@id": `${ORIGIN}/#org`, name: NAME, url: `${ORIGIN}/` },
      datePublished: GUIDES_PUBLISHED,
      dateModified: SITE_ISO,
      about: { "@id": `${ORIGIN}/#app` },
    }),
    body,
  });
}

export function privacyPage(): string {
  const body = `
<main class="wrap">
  <section class="prose">
    <h1 class="page">Privacy policy</h1>
    <p class="updated">Last updated 1 January 2027</p>

    <p>
      ${NAME} (Squeeze.fit) is a body composition, training and nutrition app for Android. This
      policy describes what the app and this website do with information. The short version:
      your photos and videos stay on your phone, and the app connects only to Google, for the
      optional Drive backup, the optional usage stats and Google Play. The one thing that reaches us is a
      support chat, when you start one.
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
      a video check, use the live form coach, or photograph a gym machine or a meal. The live form
      coach reads camera frames as they arrive and keeps none of them. A photo of a gym machine or a
      meal is read on your phone and kept only while that screen is open. When you correct a food
      the meal scan got wrong, the app remembers how that food looked as a list of numbers, not as a
      picture. Video checks are recorded without sound. You can pick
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

    <h2>Usage statistics (optional, off by default)</h2>
    <p>
      In Settings › Privacy you can turn on <strong>Share anonymous usage stats</strong>. It is
      off until you turn it on. When it is on, the app uses Google Analytics for Firebase to send
      the names of the screens you open and Firebase's standard app events: first open, sessions,
      app updates and app removal. With them Firebase receives the app version, the phone maker and
      device name, the Android version, the language, your approximate country (worked out from the internet
      connection) and a random app instance ID created for this install.
    </p>
    <p>
      It does not send your photos, videos, measurements, body fat, workouts, meals, name, email
      or any text you type. The advertising ID and the Android ID are not collected, and ad
      personalisation is switched off. The data is used only to understand which parts of the
      app are used, so we can improve it; it is not used for ads and not sold. Google processes it
      as described in its privacy policy at
      <a href="https://policies.google.com/privacy" rel="noopener" ${LINK}>policies.google.com/privacy</a>.
      Turning the setting off stops collection and clears the stats Firebase holds on the phone.
    </p>

    <h2 id="support-chat">Support chat (optional, for Pro members)</h2>
    <p>
      Help and support finds its answers on your phone. If they do not solve the problem, you can
      start a chat with our team. Nothing is sent to us before you tap <strong>Start the chat</strong>. Then we receive:
    </p>
    <ul>
      <li>The messages you write, and the answer in the app that did not help, if there was one.</li>
      <li>A request number, the time of each message, and whether you have the chat open.</li>
      <li>Unless you switch off <strong>Add phone details</strong>: the app version, phone type, Android version, language, plan and the last error.</li>
    </ul>
    <p>
      We do not ask for your name or email, and no photos, measurements, workouts or meals are
      attached. The messages travel over an encrypted connection and are stored on our server at
      Cloudflare, our hosting provider, which also sees your IP address to deliver them. Our
      server uses the IP address for a short time to stop floods of messages and does not store it with the chat. Only
      your phone and our support team can open the chat. We use it only to answer you. While a chat is open, the app
      checks for a reply from time to time, and tells you with a notification when there is one.
    </p>
    <p>
      <strong>Delete chat</strong> in the app deletes it from our server at once. Otherwise it is
      deleted 90 days after the last message. If the chat cannot be reached, you can send the same message from your own mail app.
    </p>

    <h2>What leaves your phone</h2>
    <p>
      Only the Drive backup, when you turn it on, the usage stats, when you turn them on, a support
      chat, when you start one, and the purchase, rating and update requests that go to Google
      Play. With both settings off, without a Google sign in and without a support chat, nothing
      else leaves the phone.
    </p>

    <h2>What we do not do</h2>
    <ul>
      <li>No usage stats unless you turn them on, and no automatic crash reporting.</li>
      <li>No advertising and no advertising identifiers.</li>
      <li>No accounts with us, and no server of ours that receives your photos, body data, workouts or meals.</li>
      <li>No selling or sharing of data with anyone.</li>
    </ul>

    <h2>Sharing, when you choose it</h2>
    <p>
      The Share screen makes a card with your progress. You choose what it shows, which can
      include a photo and your weight, and you pick where it goes through Android's share sheet.
      Save writes the card to your phone's Pictures folder, where your gallery app, and any
      photo backup you use, can see it.
    </p>

    <h2 id="website">This website</h2>
    <p>
      This site uses Google Analytics, loaded through Google Tag Manager, to see how the site is
      used. It runs in Google Consent Mode and asks before it uses any cookies. Until you click
      <strong>Accept</strong> on the cookie banner, no analytics cookies are set and Google gets
      only cookieless, anonymous pings: the page you view, how you reached the site, your browser
      and device type, and your approximate location from your connection. Google uses these to
      estimate visits and does not link them to you. If you click <strong>Accept</strong>, Google
      also sets first party cookies (named <code class="perm">_ga</code>) so repeat visits can be
      counted. Advertising storage and ad personalisation stay switched off either way. If you
      click <strong>Decline</strong>, the cookieless pings continue and no cookies are set.
    </p>
    <p>
      Your choice is kept in your browser. To change it, use <strong>Cookie settings</strong> at
      the bottom of any page. Google processes the data as described at
      <a href="https://policies.google.com/privacy" rel="noopener" ${LINK}>policies.google.com/privacy</a>.
      The footer also shows directory badges, such as Find Indie Apps, whose images load from
      those directories' own sites. Our hosting provider, Cloudflare, processes standard request logs, such as IP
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
      above. We hold no copy of it. The one thing we hold is a support chat you started: you can
      read all of it and delete it in the app. We are happy to answer any question about this.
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
      "How Squeeze Fit handles your data: photos and videos stay on your phone, no ads, optional usage stats off by default, optional backup of your numbers to your own Google Drive.",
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
      <li>The body fat scan, trend, history, workout log and stopwatch are free. Squeeze Pro unlocks further features and is sold as a monthly or yearly subscription through Google Play.</li>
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
<main class="wrap hero solo">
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
- Price: body fat scan, trend, history, workout log and stopwatch are free; Squeeze Pro (free trial for new subscribers, then monthly or yearly through Google Play) adds the physique check, workout planner, form coach, video check, meal plan and coaching
- Privacy: photos and videos stay on the phone, photos stored encrypted; the scan works in airplane mode; no ads, no account; anonymous usage stats (Firebase Analytics) only if the user turns them on; optional backup of numbers only to a hidden folder in the user's own Google Drive
- Accuracy: a front and side photo scan is usually within about 5 body fat points of DEXA for one reading; repeat readings agree within about 0.6 points, so trends are reliable. Every reading shows its range. Tape and skinfold methods are included, and one DEXA result can calibrate future readings.
- Languages: English and Arabic text, English coach voice
- Sports: gym, calisthenics, running, cycling, swimming, hybrid training, HYROX, Pilates, yoga and more, alone or combined
- Not available on iPhone
- Ages: 13 and over; users aged 13 to 17 get a teen program with no fat loss targets
- Not a medical device

## Calculators and guides
- [All free tools and guides](${ORIGIN}${HUB.path})
${GUIDES.map((g) => `- [${g.name}](${ORIGIN}${g.path}): ${g.description}`).join("\n")}

## Arabic
- [${HUB_AR.title}](${ORIGIN}${HUB_AR.path}): ${HUB_AR.description}
- [${ABOUT_AR.h1}](${ORIGIN}${ABOUT_AR.path}): ${ABOUT_AR.description}
${AR_GUIDES.map((g) => `- [${g.name}](${ORIGIN}${g.path}): ${g.description}`).join("\n")}

## Pages
- [Home](${ORIGIN}/): features and how a scan works
- [What is ${NAME}?](${ORIGIN}/about): the app in plain facts, who it suits and who it does not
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
- Workout planner: a weekly plan for gym, calisthenics, running, hybrid training, HYROX, Pilates, yoga and more, alone or combined, built for the goal, experience and training days. Gym exercises with demos, a training log, rest timer and next weight to lift. Photograph a gym machine to see how to use it.
- Form coach: point the camera and the coach counts reps out loud, calls the pace and sums up each set. Video check records a set and keeps it on the phone.
- Macros and meal plan: calories and macros from the body and goal, meals from foods the user likes, timed around training, 11 micronutrients tracked. Scan a plate and the app names the foods and estimates the grams, on the phone; the user can correct both.
- Coach: coach voice with Quiet, Normal or Hype levels, coach alarm, stopwatch with laps and intervals, daily tip.

## Who it suits

${ABOUT.suits.map((x) => `- ${x}`).join("\n")}

Not the right pick when:

${ABOUT.not.map((x) => `- ${x}`).join("\n")}

## Accuracy, one standard error in body fat points

| Method | Distance from DEXA, one reading | Repeat readings agree within | What it uses |
|---|---|---|---|
${table}

Tape, skinfold and BMI figures come from published validation of those equations. Photo and 360 scan figures are the app's working values on the same equations and have not yet been measured against lab scans of the app's users.

## Questions

${faq}

## Privacy summary

Photos and videos are analysed on the phone and stay there; photos are encrypted with a key in the phone's secure hardware. The app does not use the microphone. The optional Google Drive backup holds the profile, measurements, training logs and plans, physique check scores and custom foods, in a hidden app folder only the app can see; it holds no photos or videos. Purchases and promo codes go through Google Play. No ads and no trackers; anonymous usage stats only if the user turns them on. Pro members can start a support chat with the team, which holds only their messages and, if they allow it, basic phone details. Contact: ${CONTACT_EMAIL}.

${GUIDES.map((g) => guideMarkdown(g, ORIGIN)).join("\n\n---\n\n")}
`;
}
