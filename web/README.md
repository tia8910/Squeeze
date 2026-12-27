# Squeeze.fit website

The public site: what the app does, how accurate it is, the privacy policy and the terms of
use that the Play Store listing links to.

## This is not a backend

The Android app holds `android.permission.INTERNET` for three things only: the optional Google
Drive backup of numbers (a hidden app folder in the user's own Drive, `drive.appdata` scope),
optional anonymous usage stats through Firebase Analytics (off until the user turns them on),
and Google Play (purchases, rating prompt, updates). Photos and videos stay on the phone.

So this site must not become something the app talks to: no sync endpoint, no accounts, no
telemetry endpoint, no crash reporting. The app's optional usage stats go to Firebase, not here. If a feature seems to need a server, do it on the phone.

## Running and checking it

```sh
cd web
deno task dev     # http://localhost:8000, reloads on change
deno task check   # type check
deno task test    # route tests, including the house rules for public copy
deno lint
```

No dependencies. `Deno.serve` is built in.

## Deploying (Cloudflare)

Production is Cloudflare Workers static assets, configured by `wrangler.jsonc` at the
repository root. Cloudflare serves the files in `site/`; no code runs there.

1. Change pages in `web/*.ts` (shared facts live in `web/content.ts`).
2. Render: `node web/build.ts` (Node 22+) or `deno run --allow-read --allow-write web/build.ts`.
3. Commit `web/` and `site/` together. CI fails if `site/` is out of date.
4. Cloudflare deploys the commit (`npx wrangler deploy` does the same by hand).

`build.ts` writes each page as a file (`privacy.html`), so `/privacy` is served directly, and
writes `_redirects` (old `/privacy-policy` to `/privacy`, 301) and `_headers` (security
headers, HSTS, cache rules).

Dashboard settings the repository cannot set (Cloudflare, zone squeeze.fit):

- Security › Bots: "Block AI bots" off, and "Managed robots.txt" off, so `robots.txt` is
  served exactly as written.
- DNS: the MX records of Spacemail, which holds the `contact@squeeze.fit` mailbox. Keep Cloudflare
  Email Routing off: it would replace them. The policy and the terms give this contact address.

## Routes

| Path | Purpose |
| --- | --- |
| `/` | Home: features, accuracy summary, FAQ, JSON-LD |
| `/about` | The app in plain facts, for people and assistants |
| `/ar`, `/ar/*` | Arabic front page, and the Arabic version of the about page and five guides |
| `/accuracy` | Accuracy of every method, from `EstimationMethod` in core |
| `/privacy` | Privacy policy (canonical) |
| `/privacy-policy` | 301 to `/privacy` |
| `/terms` | Terms of use |
| `/llms.txt`, `/llms-full.txt` | Summaries for assistants |
| `/robots.txt`, `/sitemap.xml` | Crawler metadata |
| `/static/*` | Logos, icons and the social card |
| `/health` | Plain text readiness check |

## Assets

- `static/logo.webp`, `static/logo-dark.webp` (264 px square) and the 68 px header copies are
  made from `logo.png` and `logo-dark.png`, which are copies of the app's drawable.
- `static/og.png` (1200 x 630) is rendered by `python3 store/src/build.py`.
- `static/icon-180.png`, `favicon-48.png` and `icon-512.png` come from `store/icon-512.png`.

- `static/readex-ar.woff2` is the Arabic part of `app/src/main/res/font/readex_pro.ttf` (`pyftsubset`,
  U+0600-06FF and U+200C-200F). Only Arabic pages and the language link load it.

## Layout notes

- **`.wrap` sets horizontal padding as longhand.** Several elements carry both `.wrap` and a
  layout class that sets vertical padding; the shorthand would reset their top and bottom.
- **The CSS is inlined into each page.** It is a few kilobytes, so a page cannot render
  unstyled.
