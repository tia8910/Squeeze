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
<meta name="theme-color" content="#050b18">
<meta name="color-scheme" content="dark">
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
<script src="/static/consent.js"></script>
<script async src="https://www.googletagmanager.com/gtm.js?id=GTM-TDNZRWN7"></script>
</head>
<body>
<div class="sky" aria-hidden="true"><div class="orb o1"></div><div class="orb o2"></div><div class="orb o3"></div><div class="grain"></div></div>
<header>
  <div class="wrap bar">
    <a class="brand" href="/">
      <img src="/static/logo-68.png" alt="" width="40" height="40">
      <span>squeeze<i>.fit</i></span>
    </a>
    <nav>
      <a class="hide" href="/#features">Features</a>
      <a class="hide" href="/accuracy">Accuracy</a>
      <a class="hide" href="/privacy">Privacy</a>
      <a class="pill" href="${PLAY_URL}" rel="noopener">Get the app</a>
    </nav>
  </div>
</header>
${opts.body}
<footer>
  <div class="wrap">
    <div>
      <a href="/">Home</a>
      <a href="/accuracy">Accuracy</a>
      <a href="/privacy">Privacy policy</a>
      <a href="/terms">Terms of use</a>
      <a href="${REPO}" rel="noopener">Source code</a>
      <a href="mailto:${CONTACT_EMAIL}">Contact</a>
      <a href="/privacy#website" id="cookie-settings">Cookie settings</a>
    </div>
    <div>${NAME} for Android · photos stay on your phone</div>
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
const BADGE = `<a class="gp" href="${PLAY_URL}" rel="noopener" aria-label="Get it on Google Play"><svg viewBox="0 0 512 101" aria-hidden="true"><path fill="#ffffff" d="m502.725 42.462l-9.464 24.101h-.284l-9.874-24.101h-8.927l14.795 33.691l-8.454 18.739h8.675L512 42.462zm-66.878-20h-8.265v55.584h8.265zm-31.105 0h-19.874v55.584h8.328V57.005h11.577a17.635 17.635 0 0 0 18.234-17.256a17.666 17.666 0 0 0-18.265-17.288m.22 26.782h-11.766V30.316h11.798a9.464 9.464 0 0 1 0 18.928zm51.264-7.981a15.58 15.58 0 0 0-14.796 8.517l7.382 3.155a7.82 7.82 0 0 1 7.572-4.038a7.95 7.95 0 0 1 8.706 7.161v.568a18.1 18.1 0 0 0-8.612-2.177c-7.918 0-15.994 4.354-15.994 12.619c0 7.445 6.467 12.24 13.786 12.24a11.55 11.55 0 0 0 10.536-5.426h.316v4.29h8.076V56.784c0-9.874-7.382-15.363-16.91-15.363zm-.978 30.474c-2.713 0-6.499-1.388-6.499-4.732c0-4.29 4.7-5.93 8.802-5.93c2.645-.072 5.26.571 7.57 1.86a10.06 10.06 0 0 1-9.873 8.802m-299.124 7.508c-16.336.054-29.679-13.036-29.938-29.37c.26-16.334 13.602-29.424 29.938-29.37a28.1 28.1 0 0 1 20.221 8.108l-5.71 5.647a20.54 20.54 0 0 0-14.511-5.868c-11.795 0-21.357 9.562-21.357 21.357s9.562 21.357 21.357 21.357a19.72 19.72 0 0 0 14.89-5.9a16.6 16.6 0 0 0 4.385-10.094h-19.275V47.32h27.13c.296 1.655.433 3.334.41 5.016a26.4 26.4 0 0 1-6.972 18.928a27.04 27.04 0 0 1-20.568 7.98m69.497-18.928a18.739 18.739 0 1 1-37.446 0a18.739 18.739 0 1 1 37.446 0m-8.202 0a10.568 10.568 0 1 0-21.042 0a10.568 10.568 0 1 0 21.042 0m50.159 0c0 10.332-8.376 18.707-18.707 18.707s-18.708-8.375-18.708-18.707s8.376-18.707 18.708-18.707s18.707 8.375 18.707 18.707m-8.17 0a10.568 10.568 0 1 0-21.042 0a10.568 10.568 0 1 0 21.041 0m49.117-17.76v33.975c0 13.943-8.297 19.685-18.076 19.685a18.14 18.14 0 0 1-16.846-11.041l7.161-3.155a10.5 10.5 0 0 0 9.464 6.72c6.31 0 10.158-3.88 10.158-11.105v-2.713h-.315a13 13 0 0 1-9.843 4.322c-10.454 0-18.928-8.474-18.928-18.928s8.474-18.928 18.928-18.928a13.2 13.2 0 0 1 9.969 4.227h.315v-3.154h8.013zm-7.35 17.855a10.694 10.694 0 0 0-10.127-11.546a10.98 10.98 0 0 0-10.6 11.546a10.884 10.884 0 0 0 10.6 11.388a10.57 10.57 0 0 0 10.127-11.388m21.956-37.888v55.554h-8.328V22.524zm32.808 44.04l6.499 4.29a18.93 18.93 0 0 1-15.773 8.39a18.33 18.33 0 0 1-18.581-18.927c-.765-8.82 5.21-16.81 13.888-18.57c8.676-1.76 17.292 3.271 20.024 11.693l.852 2.177l-25.237 10.441a9.685 9.685 0 0 0 9.211 5.742a10.85 10.85 0 0 0 9.117-5.237m-19.905-6.815l16.972-7.003a7.38 7.38 0 0 0-7.067-4.007a10.38 10.38 0 0 0-9.905 11.01"/><path fill="#ea4335" d="M42.714 48.203L.38 92.557a11.483 11.483 0 0 0 16.814 6.815l47.635-27.13z"/><path fill="#fbbc04" d="m85.523 40.663l-20.6-11.798l-23.187 20.348l23.281 22.965L85.46 60.506a11.199 11.199 0 0 0 0-19.843z"/><path fill="#4285f4" d="M.379 8.391A11 11 0 0 0 0 11.294v78.361c.003.98.13 1.955.379 2.902L44.165 49.34z"/><path fill="#34a853" d="m43.03 50.474l21.893-21.609L17.35 1.61A11.74 11.74 0 0 0 11.45 0A11.48 11.48 0 0 0 .38 8.36z"/></svg><span>GET IT ON</span></a>`;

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
          "Photos and videos stay on your phone, no ads, usage stats only if you turn them on",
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
  <div>
    <img class="mark" src="/static/logo.webp" alt="${NAME} logo" width="84" height="84" fetchpriority="high">
    <span class="eyebrow"><span class="dot"></span>Runs on your phone</span>
    <h1>Body fat from a photo.<br><span class="shine">Your coach</span> does the rest.</h1>
    <p class="lede">Body fat from one photo. A physique check, a weekly plan, a coach that counts every rep and meals built around your training. All on your phone.</p>
    <div class="cta">
      ${BADGE}
      <a class="btn ghost" href="/accuracy">See how accurate</a>
    </div>
    <div class="trust"><span>Free body fat scan</span><span>Works in airplane mode</span></div>
  </div>

  <div class="stage">
    <div class="halo"></div>
    <div class="phone"><div class="screen video"><video preload="auto" src="/static/intro.mp4" poster="/static/intro-poster.webp" autoplay muted loop playsinline></video><div class="scanline"></div></div></div>
    <div class="chip c1">📷 Front + side<small>Within ~4 pts of DEXA</small></div>
    <div class="chip c2">🔒 Photos stay<small>on your phone</small></div>
    <div class="chip c3 gold">★ New record<small>Bench 100 kg × 5</small></div>
  </div>
</div>

<div class="marquee"><div class="track">
  <span><b>±0.6</b>points between repeat scans</span><span><b>~4</b>points from DEXA</span><span><b>81</b>exercises with how to guides</span><span><b>11</b>micronutrients tracked</span><span><b>6</b>training splits</span><span><b>0</b>photos uploaded</span>
  <span><b>±0.6</b>points between repeat scans</span><span><b>~4</b>points from DEXA</span><span><b>81</b>exercises with how to guides</span><span><b>11</b>micronutrients tracked</span><span><b>6</b>training splits</span><span><b>0</b>photos uploaded</span>
</div></div>

<section class="wrap" id="features">
  <div class="kicker">Everything in one app</div>
  <h2>From the first photo<br>to the last rep.</h2>
  <p class="sub">Each number feeds the next. Your scan sets your calories, your training days set your carbs, your sets set next week's weights.</p>
  <div class="bento">
    <div class="tile t-scan" id="scan">
      <h3>Body fat scan and a trend you can trust</h3>
      <p>One photo, your height and weight. The trend separates real change from day to day noise.</p>
      <div class="big">14.8%<small>▼ 0.9 in 4 weeks</small></div>
      <div class="trend"><svg viewBox="0 0 600 220" preserveAspectRatio="none">
        <defs><linearGradient id="ar" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stop-color="#36a0ff" stop-opacity=".35"/><stop offset="1" stop-color="#36a0ff" stop-opacity="0"/></linearGradient></defs>
        <g stroke="rgba(140,170,255,.12)"><line x1="0" x2="600" y1="55" y2="55"/><line x1="0" x2="600" y1="110" y2="110"/><line x1="0" x2="600" y1="165" y2="165"/></g>
        <path class="area" d="M0 60 C80 70 120 50 180 85 S300 95 360 120 S480 150 600 165 L600 220 L0 220Z" fill="url(#ar)"/>
        <path class="path" d="M0 60 C80 70 120 50 180 85 S300 95 360 120 S480 150 600 165" fill="none" stroke="#36a0ff" stroke-width="4" stroke-linecap="round"/>
        <g fill="#9fd0ff"><circle cx="60" cy="58" r="4"/><circle cx="150" cy="70" r="4"/><circle cx="240" cy="92" r="4"/><circle cx="330" cy="108" r="4"/><circle cx="420" cy="130" r="4"/><circle cx="510" cy="150" r="4"/></g>
        <circle cx="600" cy="165" r="7" fill="#fff"/><circle class="pulse" cx="600" cy="165" r="5" fill="none" stroke="#36a0ff" stroke-width="2"/>
      </svg></div>
    </div>

    <div class="tile t-coach">
      <h3>Form coach</h3>
      <p>Point your camera. It counts every rep out loud.</p>
      <div class="reps"><div class="count"><div>1<br>2<br>3<br>4<br>5<br>6<br>7<br>8<br>9<br>10<br>1</div></div><small>REPS</small></div>
      <div class="cue"><span>Slow it down on the way up</span></div>
      <div class="eq"><i></i><i></i><i></i><i></i><i></i><i></i><i></i></div>
    </div>

    <div class="tile t-phys">
      <h3>Physique check</h3>
      <p>Muscle by muscle, matched to your goal.</p>
      <div class="bars">
        <div>Shoulders<em style="--w:82%"></em>82</div>
        <div>Chest<em style="--w:74%"></em>74</div>
        <div>Back<em style="--w:68%"></em>68</div>
        <div>Legs<em style="--w:58%"></em>58</div>
      </div>
    </div>

    <div class="tile t-meal">
      <h3>Macros and meal plan</h3>
      <p>Built from foods you like, timed around training.</p>
      <div class="macros"><div class="mac m1"></div><div class="mac m2"></div><div class="mac m3"></div></div>
      <div class="macl"><span>PROTEIN</span><span>CARBS</span><span>FAT</span></div>
    </div>

    <div class="tile t-rec">
      <span class="spark s1"></span><span class="spark s2"></span><span class="spark s3"></span>
      <div class="kick">★ NEW RECORD</div>
      <div class="lift">100 kg × 5</div>
      <p>Records caught on every set. Next time: 102.5 kg × 4 to 6.</p>
    </div>

    <div class="tile t-priv">
      <div>
        <div class="kicker">Private by design</div>
        <h3 style="font-size:30px;margin-top:10px">Your photos stay on your phone.</h3>
        <p>The scan, the coach and every calculation run inside the app. Photos are encrypted with a key in your phone's secure hardware. It works in airplane mode.</p>
        <div class="zero">0<small>photos sent anywhere.</small></div>
      </div>
      <div class="vault">
        <div class="orbit b"><i></i></div><div class="orbit"><i></i></div>
        <svg class="shield" viewBox="0 0 110 130"><defs><linearGradient id="sh" x1="0" x2="1" y1="0" y2="1"><stop offset="0" stop-color="#36a0ff"/><stop offset="1" stop-color="#1768ff"/></linearGradient></defs>
          <path d="M55 4 L102 22 V60 C102 92 82 116 55 126 C28 116 8 92 8 60 V22Z" fill="url(#sh)" opacity=".9"/>
          <rect x="36" y="58" width="38" height="30" rx="6" fill="#fff"/><path d="M42 58 V48 a13 13 0 0 1 26 0 V58" fill="none" stroke="#fff" stroke-width="6"/>
        </svg>
      </div>
    </div>
  </div>
</section>


<section class="wrap">
  <div class="coach">
    <div class="coachframe"><video preload="metadata" src="/static/coach-main.mp4" poster="/static/coach-main.webp" autoplay muted loop playsinline></video><div class="tag">Your coach<small>Trains with you on every set</small></div></div>
    <div>
      <div class="kicker">Meet your coach</div>
      <h2>A real coach.<br>In every set.</h2>
      <p class="sub">He calls your next exercise, counts your reps, times your rest and talks you through a morning routine. Pick Quiet, Normal or Hype.</p>
      <div class="poses">
        <figure><video preload="metadata" src="/static/train-pullup.mp4" autoplay muted loop playsinline></video><figcaption>Pull up</figcaption></figure>
        <figure><video preload="metadata" src="/static/train-deadlift.mp4" autoplay muted loop playsinline></video><figcaption>Deadlift</figcaption></figure>
        <figure><video preload="metadata" src="/static/train-plank.mp4" autoplay muted loop playsinline></video><figcaption>Plank</figcaption></figure>
        <figure><video preload="metadata" src="/static/train-curl.mp4" autoplay muted loop playsinline></video><figcaption>Curl</figcaption></figure>
      </div>
    </div>
  </div>
</section>

<section>
  <div class="wrap"><div class="kicker">Exercise library</div><h2>See it. Then do it.</h2><p class="sub">Workout planner for your goal and your days. Every move has a demo, the steps to follow and the mistakes to avoid. The log picks your weights and shows next time's target.</p></div>
  <div class="screens"><div class="strip"><figure class="demo"><img loading="lazy" src="/static/move-squat-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-squat-b.webp" alt="" width="240" height="340"><figcaption>Squat</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-pushup-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-pushup-b.webp" alt="" width="240" height="340"><figcaption>Push up</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-pullup-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-pullup-b.webp" alt="" width="240" height="340"><figcaption>Pull up</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-deadlift-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-deadlift-b.webp" alt="" width="240" height="340"><figcaption>Deadlift</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-plank-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-plank-b.webp" alt="" width="240" height="340"><figcaption>Plank</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-squat-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-squat-b.webp" alt="" width="240" height="340"><figcaption>Squat</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-pushup-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-pushup-b.webp" alt="" width="240" height="340"><figcaption>Push up</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-pullup-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-pullup-b.webp" alt="" width="240" height="340"><figcaption>Pull up</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-deadlift-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-deadlift-b.webp" alt="" width="240" height="340"><figcaption>Deadlift</figcaption></figure><figure class="demo"><img loading="lazy" src="/static/move-plank-a.webp" alt="" width="240" height="340"><img class="b" loading="lazy" src="/static/move-plank-b.webp" alt="" width="240" height="340"><figcaption>Plank</figcaption></figure></div></div>
</section>

<section class="wrap">
  <div class="kicker">How a scan works</div>
  <div class="turn"><div><h2>Three steps.<br>All on your phone.</h2>
  <p class="sub">One photo, and every muscle is mapped. Add a side photo or a 360 turn for more depth. All of it on your phone, in the app's private storage.</p></div>
  <video preload="metadata" src="/static/scan-statue.mp4" autoplay muted loop playsinline></video></div>
  <div class="steps">
    <div class="step"><div class="n">1</div><h3>Pose and silhouette</h3><p>Your joints and outline are found in the photo, on the phone.</p></div>
    <div class="step"><div class="n">2</div><h3>Real measurements</h3><p>Your height turns pixels into centimetres. A side photo adds real depth.</p></div>
    <div class="step"><div class="n">3</div><h3>Your number, with its range</h3><p>Body fat, lean mass and the trend, saved encrypted.</p></div>
  </div>
</section>

<section class="wrap">
  <div class="acc">
    <div>
      <div class="kicker">Accuracy, in the open</div>
      <h2>Honest numbers.<br>Every method compared.</h2>
      <p class="sub">Distance from a DEXA scan for one reading, in body fat points. Shorter is closer. Enter one lab result and the app removes your personal offset.</p>
      <div class="stat"><div><b>~4</b><span>points from DEXA, front and side photo</span></div><div><b>±0.6</b><span>points between repeat scans</span></div></div>
    </div>
    <div class="chart">
      <div class="row">DEXA you enter<em style="--w:19%"></em><b>1.5</b></div>
      <div class="row">Tape measure<em style="--w:44%"></em><b>3.5</b></div>
      <div class="row you">Photo, front + side<em style="--w:50%"></em><b>4.0</b></div>
      <div class="row you">360 turn scan<em style="--w:50%"></em><b>4.0</b></div>
      <div class="row">BMI estimate<em style="--w:56%"></em><b>4.5</b></div>
      <div class="row">Photo, front only<em style="--w:69%"></em><b>5.5</b></div>
    </div>
  </div>
</section>

<section class="wrap">
  <div class="pro">
    <div>
      <span class="badge">SQUEEZE PRO</span>
      <h2 style="margin-top:18px">Your full coach,<br>every day.</h2>
      <p class="sub" style="margin-bottom:24px">Free trial for new subscribers, then monthly or yearly through Google Play.</p>
      <a class="btn gold" href="${PLAY_URL}" rel="noopener">Start free trial</a>
    </div>
    <ul>
      <li>Physique check, muscle by muscle</li>
      <li>Weekly plan in your favourite split</li>
      <li>Form coach and video check</li>
      <li>Meal plan and nutrient gaps</li>
      <li>Personal records and next targets</li>
    </ul>
  </div>
</section>

<section class="wrap final">
  <img class="mark" src="/static/logo.webp" alt="" width="110" height="110" loading="lazy">
  <div class="kicker">${NAME} for Android</div>
  <h2>Start with one photo.</h2>
  <p class="sub" style="margin:0 auto 30px">The body fat scan is free. Your photos stay on your phone.</p>
  ${BADGE}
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

    <h2>What leaves your phone</h2>
    <p>
      Only the Drive backup, when you turn it on, the usage stats, when you turn them on, and the
      purchase, rating and update requests that go to Google Play. With both settings off and
      without a Google sign in, nothing else leaves the phone.
    </p>

    <h2>What we do not do</h2>
    <ul>
      <li>No usage stats unless you turn them on, and no crash reporting.</li>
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
- Price: body fat scan, trend and history are free; Squeeze Pro (free trial for new subscribers, then monthly or yearly through Google Play) adds the physique check, workout planner, form coach, video check, meal plan and coaching
- Privacy: photos and videos stay on the phone, photos stored encrypted; the scan works in airplane mode; no ads, no account; anonymous usage stats (Firebase Analytics) only if the user turns them on; optional backup of numbers only to a hidden folder in the user's own Google Drive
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
