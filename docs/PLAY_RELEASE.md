# Releasing Squeeze.fit on Google Play

Everything the Play Console asks for, in the order it asks. The app side is done: target SDK
36, signed AAB from the Release workflow, R8 rules checked on every CI run, privacy policy
and terms live on the website.

## 1. One time setup

### Upload key (no computer needed)

The Release workflow creates the upload key itself. You add one secret from your phone:

1. In a password manager, generate a random password of 32 or more characters and save it
   there as "Squeeze upload key". **If it is lost, the key is lost** (Play can reset an
   upload key, but it takes a support request).
2. github.com/tia8910/Squeeze › Settings › Secrets and variables › Actions › New repository
   secret: name `SIGNING_PASSPHRASE`, value that password.
3. Actions › **Release** › Run workflow › choose this branch › Run.

The first run creates the key, encrypts it with the passphrase and commits only the encrypted
file (`signing/upload.jks.enc`). Every later run decrypts it, so all releases share one key.
The run's "Upload key" step prints the key's SHA-1 for the Google Cloud Android client.

**Required before any release: `PLAY_PUBLIC_KEY`.** Pro is on sale (`PRO_ON_SALE` is
`true`), and a build without the Play licensing key charges buyers while Pro stays locked.
So the Release workflow stops at its first step, and Gradle refuses a signed release, until
the secret is set. Create the app in Play Console first, then copy the key from Play Console ›
Monetise with Play › Monetisation setup › Licensing into a repository secret named
`PLAY_PUBLIC_KEY`.

(A key made on a computer still works: set `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
`KEY_ALIAS` and `KEY_PASSWORD` instead, and those take priority.)

### Build the release

Run the **Release** workflow from the Actions tab (or push a tag such as `v1.0.0`). It produces `squeeze-1.0.0.aab` (upload this) plus a signed APK and the R8 mapping file
in the `squeeze-release` artifact.

### Play App Signing and Google sign in

Upload the first AAB with Play App Signing on (the default). Then:

0. If the production Cloud project still has an Android client for `fit.squeeze.app.debug`
   (the committed, public debug key), delete it. See README "Debug signing key".

1. Play Console › Test and release › App integrity › copy the **App signing key** SHA-1
   (and the upload key SHA-1).
2. Google Cloud, project **Squeeze** (71286678065) › Clients › Create client › Android:
   package `fit.squeeze.app`, the App signing SHA-1. Add a second one with the upload key
   SHA-1 if you will install release builds outside Play.
3. Google Auth Platform › Audience: **Publish app** (move out of Testing) so any Google
   account can sign in. `drive.appdata` is a non sensitive scope, so no verification review
   is needed.

## 2. Store listing

Name, short and full description, and every graphic are in [`store/`](../store/listing.md),
ready to paste and upload. Privacy policy: `https://squeeze.fit/privacy`. Terms:
`https://squeeze.fit/terms`. Contact email: `contact@squeeze.fit`; before submitting, turn on
Cloudflare Email Routing for squeeze.fit and route that address to your inbox (Play shows the
contact email publicly and reviewers may write to it).

## 3. App content declarations

**Privacy policy:** the URL above.

**Ads:** No.

**App access:** Pro is on sale, so choose *Yes, some parts are restricted*. Play reviewers cannot buy or start
free trials, so the app has a reviewer access code (only its hash is in this repository; the
code itself is kept private). Add one instruction set, name "Squeeze Pro", username empty,
password the access code, and this text:

> No account or login is needed. The body scan is free. To unlock all Pro features
> (Training, Nutrition, Log, Form coach, Video check, Physique check, Machine scan, Drive
> backup) without paying: open the You tab, tap Squeeze Pro, tap "Have a code?" at the
> bottom, type the code from the password field and tap Apply. "Pro unlocked on this phone"
> confirms it. Google sign in is optional and only used for backup to the user's own Drive.

Tick "Sign in details in this declaration provide full access to all the features".

**Content rating:** questionnaire category *Reference, News or Educational / Utility*; no
violence, sexual content, gambling or user interaction. Expected rating: Everyone / PEGI 3.

**Target audience:** 13 to 15, 16 to 17, and 18 and over. Users aged 13 to 17 get the teen
program (maintenance or growth calories only, no fat loss or body fat targets, no sets to
failure); under 13 cannot use the app. Not designed for children, so the app is not in the
Families program. Answer "No" to "Could your store listing unintentionally appeal to
children?".

**Health apps declaration:** Health & Fitness, *Activity and fitness* and *Nutrition and
weight management*; not a medical device. The app does not use Health Connect (it was removed
after a minimum scope review), so the Health Connect permissions form is not needed.

**Full screen intent (Policy › App content › Full screen intent):** the app declares
`USE_FULL_SCREEN_INTENT` for the **coach alarm**, an alarm clock the user sets in You › Coach
alarm. Choose *Alarm* as the core use and paste:

> Squeeze Fit has a coach alarm: the user picks a wake up time and the alarm rings at that
> time with a full screen alarm screen over the lock screen (slide to wake, one snooze),
> like a clock app. Full screen intent is used only for that alarm while it rings. If the
> permission is not granted the alarm still rings as a high priority notification.

Attach a short screen recording: set the alarm a minute ahead, lock the phone, show the
alarm screen appearing and Stop.

**Foreground service type (Policy › App content › Foreground service permissions):** the app
declares `FOREGROUND_SERVICE_MEDIA_PLAYBACK` for `CoachAlarmService`. Choose *Media playback*
and paste:

> CoachAlarmService plays the coach alarm sound the user set, from the moment the alarm
> rings until the user taps Stop or Snooze. It is started only by the user's own alarm,
> shows an ongoing notification with Stop while it plays, and stops itself after ten
> minutes. Without it the alarm sound would be cut off by the system.

Attach a video like the one above, with the notification shade open while the alarm plays.

**Exact alarms:** `SCHEDULE_EXACT_ALARM` is for the same user set alarm; it is requested in
the app with an explanation. No declaration form is needed, but the alarm description above
covers it if Play asks.

**Financial features / Government / News:** No.

### Foreground service: workout timer

`WorkoutTimerService` runs the stopwatch and interval timer the user starts. Declare it in
Play Console › App content › Foreground service permissions with type **Health** (Media playback
is the fallback the code uses when the phone refuses Health). Paste:

> WorkoutTimerService runs the stopwatch and interval timer the user starts. It keeps the workout
> clock, round bells and coach cues on time with the screen off, shows an ongoing notification with
> the time and Pause/Stop, and stops when the user stops the session or the intervals end.

Attach a short video: start intervals, lock the phone, show the notification and a round bell.
The service adds the `FOREGROUND_SERVICE_HEALTH`, `HIGH_SAMPLING_RATE_SENSORS` (granted at install,
no prompt), `WAKE_LOCK`, `VIBRATE` and `POST_PROMOTED_NOTIFICATIONS` (the timer as a live update on Android 16,
granted at install) permissions.

### Data safety

| Question | Answer |
|---|---|
| Does the app collect or share user data? | **Yes, collected** (only when the user turns on Google Drive backup, which goes to the user's own Drive, turns on usage stats in Settings › Privacy, or starts a support chat) |
| Is all data encrypted in transit? | Yes |
| Can users request deletion? | Yes (Delete chat in Help and support deletes a support chat from our server at once, and chats are deleted 90 days after the last message; turn usage stats off, which clears them on the phone; sign out and delete hidden app data in Drive; or uninstall) |
| Shared with third parties? | No (Google acts as a service provider for Firebase Analytics and Drive, Cloudflare for the support chat) |

Data types collected for the **Drive backup** (all *optional*, purpose *App functionality*,
processed only to back up to the user's own Drive, not shared):

- Health and fitness: **Health info** (body measurements, body fat), **Fitness info**
  (workouts, training plan)
- App activity: **Other user generated content** (favourite foods, goals, settings)

Data types collected by **Firebase Analytics, only when the user turns on usage stats**
(all *optional*, purpose *Analytics*, not shared, not processed ephemerally):

- App activity: **App interactions** (screen names, sessions, first open, updates)
- Device or other IDs: **Device or other IDs** (the Firebase app instance ID; the advertising
  ID and Android ID are switched off in the manifest)
- Location: **Approximate location** (country, derived by Google from the IP address)

Data types collected by the **support chat, only when a Pro member starts one** (all
*optional*, purpose *App functionality*, and *Developer communications* where the form offers it, not
shared, not processed ephemerally: stored until deleted, at most 90 days after the last message):

- Messages: **Other in-app messages** (what the user writes to the team, and the replies)
- App info and performance: **Diagnostics** and **Crash logs** (app version, phone type, Android
  version and the last error, unless the user switches off Add phone details)

Not collected: name and email (Google sign in shows them on the phone; the backup does not
contain them), photos and videos (analysed and kept only on the device), audio (no
microphone permission), precise location, contacts, financial info and purchase history
(Play handles payment; the purchase status stays on the phone, except the plan's name in a
support chat with phone details on).

**Advertising ID:** Play Console › App content › Advertising ID: answer **No**, the app does
not use an advertising ID. The `AD_ID` permission is removed in the manifest, and Firebase's
advertising ID collection is switched off.

**Firebase console settings to set once** (Analytics › Admin › Data settings):
- Data retention: **2 months**.
- Google signals: **off**. Data sharing settings: all **off**.
- Do not link Google Ads or AdMob.

**Camera permission:** used for the body scan, 360 turn scan, physique check, video check
recording (no sound), the live form coach, gym machine photos and meal photos. Live frames are
not kept, and machine and meal photos only while their screen is open.

## 4. Monetisation: Squeeze Pro subscription

**Status: Pro is on sale.** `proOnSale` in `app/build.gradle.kts` is `true`, so the
subscription below must exist and be active, and `PLAY_PUBLIC_KEY` must be set (§1), before
a release is uploaded. Setting it to `false` makes every feature free and hides Pro.

The app is listed as **Free**. The body scan, body fat trend, history and workout log are
free; the training week, nutrition, the form coach, video and physique checks, machine scan, coaching
and Drive backup are Pro.

Play Console › Monetise with Play › Products › **Subscriptions** › Create subscription:

1. **Product ID:** `squeeze_pro` (exactly; the app looks for this). Name: Squeeze Pro.
2. Add two **base plans**, both *Auto-renewing*:

   | Base plan ID | Billing period | Price |
   |---|---|---|
   | `monthly` | 1 month | $5.00 (or $4.99) |
   | `yearly` | 1 year | $50.00 (or $49.99) |

   Use "Set prices" to let Play convert to local currencies. Activate both plans.
3. On **each** base plan, **Add offer**: ID `free-trial`, eligibility *New customer
   acquisition: never had this subscription*, phase **Free trial, 7 days**. Activate it.

4. For a **code** people type in the app (such as SQUEEZE), **Add offer** on the base plan it is
   for: ID `code-squeeze`, eligibility **Developer determined**, tag `winback-squeeze` (always
   `winback-` and the code in lower case), phase **Free trial, 30 days**. Activate it. Typing the
   code opens the purchase with the free time on it. A new code needs no release. Each phone can
   use a code once; Play sets no limit on how many people use it, so deactivate the offer to end it.

The app reads prices and the trial from Play, so changing a price never needs a new release.
Users manage or cancel in Google Play; the paywall links there.

Payments need a **payments profile** (Play Console › Setup › Payments profile) and to test
purchases add your account under Setup › License testing (test cards are never charged).

## 5. Testing track

New personal developer accounts must run a **closed test with at least 12 testers for 14
days** before production access. Create the closed testing track, upload the AAB, add testers
by email, and share the opt in link.

## Links from the website into the app

`https://squeeze.fit/open/scan` (also log, fuel, train, form, physique, insights, road, ask,
stopwatch) opens that screen in the app. Android trusts these links once the site names the key
Google Play signs the app with:

1. Play Console › Test and release › App integrity › App signing key certificate › copy the
   **SHA-256** fingerprint. It is public, not a secret.
2. Put it in `PLAY_SIGNING_SHA256` in `web/content.ts`, run `deno run --allow-read --allow-write
   web/build.ts` and merge. The site then publishes `/.well-known/assetlinks.json`.
3. Play Console › Grow users › Deep links shows whether the links are verified.

Until then the links lead to the Google Play listing, which is also what people without the app get.

## Search and assistants

- Cloudflare › squeeze.fit › Security › Bots: leave "Block AI bots" off and do not let Cloudflare
  manage robots.txt, or ChatGPT, Claude and Perplexity cannot read the site whatever our own
  robots.txt says.
- Bing Webmaster Tools: import squeeze.fit from Search Console. `.github/workflows/indexnow.yml`
  tells Bing about each change.
- Google Search Console: submit `https://squeeze.fit/sitemap.xml`, then request indexing for
  `/tools` and `/body-fat-calculator`.
