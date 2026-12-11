# Squeeze

An Android body composition and training app that keeps every measurement on the device
that took it.

## What it does

Tracks body composition from tape measurements, skinfolds or reference scans, separates
real change from measurement noise, and generates training blocks that adapt to what the
composition trend actually shows.

## What it claims about accuracy

Body fat cannot be measured accurately by a phone, and this app does not pretend otherwise.

| Method | Accuracy vs DEXA | Repeatability |
|---|---|---|
| Tape (Navy / Hodgdon-Beckett) | ±3.5 pts | ±0.5 pts |
| Skinfolds (Jackson-Pollock 3-site) | ±3.5 pts | ±0.8 pts |
| Photo scan, front and side | ±4.0 pts | ±0.6 pts |
| Photo scan, front only | ±5.5 pts | ±0.7 pts |
| 360 turn scan | ±4.0 pts | ±1.2 pts |
| Visual match | ±5.0 pts | ±1.8 pts |
| BMI estimate (fallback only) | ±4.5 pts | ±0.2 pts |
| DEXA / BodPod (reference) | ±1.5 pts | ±1.0 pts |

Values are `EstimationMethod` in `core/.../model/Measurement.kt`; the website's
[accuracy page](https://squeeze.fit/accuracy) shows the same table. The distinction between
those two columns is the entire design.

**Accuracy** is dominated by a systematic, person-specific offset — an equation fitted to a
population sits some fixed distance from the truth for any individual. **Repeatability** is
random scatter between two measurements of an unchanged body.

Because the offset is roughly constant, it cancels out when you compare a person against
themselves. So:

- **For absolute numbers**, accuracy governs — and the app shows a confidence interval
  next to every estimate rather than a bare figure.
- **For change over time**, only repeatability matters — and repeatability is five to seven
  times better than accuracy for every method here.

That gap is what makes a phone useful for tracking a cut even though it cannot tell you
your body fat to the point. Conflating the two is the standard mistake in this category:
feeding accuracy into a trend filter makes a real 0.3 %/week cut statistically invisible
for three months, even though the user can see it in the mirror.

A single DEXA or BodPod result removes most of the systematic offset —
`PersonalCalibration` fits a personal correction and collapses absolute error toward the
reference method's own precision.

## Architecture

```
core/    Pure Kotlin/JVM. No Android dependencies.
         Body fat equations, personal calibration, Kalman trend filter,
         repeatability scoring, programme generation, composition feedback,
         and the body-scan geometry.
         98 unit tests, runnable on any machine without an SDK or emulator.

app/     Android. Compose UI, encrypted Room storage, on-device vision, billing.
```

Keeping the maths in a plain JVM module is what makes it testable. Everything that decides
a number a user might act on lives in `core/` and is covered by tests.

### Data protection

- **SQLCipher whole-file encryption.** The metadata is as revealing as the values — that
  someone measured daily for six months says plenty without the numbers.
- **Envelope-encrypted key.** A random passphrase, wrapped by a hardware-backed Android
  Keystore AES-GCM key. Only the wrapped blob is stored.
  (`androidx.security:security-crypto` is deprecated and deliberately not used.)
- **`FLAG_SECURE` available as a one-tap setting** (Settings → Block screenshots): blocks
  screenshots, screen recording and the recent-apps thumbnail. Off by default, because the
  flag is all-or-nothing — leaving it on would stop users capturing their own progress and
  make store listing screenshots impossible to produce. Screens rendering a captured body
  photo should set it unconditionally regardless of the preference.
- **Network only for opt-in Google Drive backup.** `INTERNET` is declared for one feature:
  after the user signs in with Google, their data (JSON from `BackupCodec`: profile,
  measurements, training logs and plans, physique scores, custom foods; no photos, videos,
  nickname or settings) is written to the hidden app-data folder of their own Drive
  (`drive.appdata` scope only). Without sign-in the app opens no connection of its own.
  Body scanning uses vision files packaged in the APK; Play Billing reaches the Play Store
  over binder IPC, and "Have a code?" hands promo codes to the Play Store app.
- **No microphone.** No `RECORD_AUDIO`; video checks record without sound. The silent-mode
  rule for sounds reads only the connected audio output type.
- **Optional biometric gate** on launch and on every return to the foreground.
- **Android system backup and device transfer disabled.** Android's own cloud backup would
  copy the encrypted database and its keys somewhere the user did not choose. The route to a
  backup is the opt-in Google Drive backup below.

### Google Drive backup setup

Sign in with Google appears in onboarding (a returning user restores everything there) and in
Settings › Google Drive backup. Once signed in, the app backs up when it goes to the
background, at most hourly. It needs a Google Cloud project you own:

1. **APIs & Services › Library:** enable the **Google Drive API**.
2. **OAuth consent screen:** External; add the scope `.../auth/drive.appdata`. While the app
   is in *Testing*, add every Google account that will sign in as a **test user**.
3. **Credentials › Create OAuth client ID › Android**, once per package:
   - release: package `fit.squeeze.app`, SHA-1 of the release key, or Play's app-signing key
     from Play Console › App integrity.
   - debug: **not in this project.** See "Debug signing key" below.
4. **Web client ID:** the build uses Squeeze's Web client
   (`71286678065-4occld8qvre6itvgecp2mmrdeoqka9qe.apps.googleusercontent.com`, set as
   `googleWebClientId` in `app/build.gradle.kts`; override with `GOOGLE_WEB_CLIENT_ID`). So
   the Android clients in step 3 must be created **in that same project** (71286678065).
   It is not a secret. Google's consent screen shows that project's app name.

With the ID blank, the Google button explains that sign-in is not set up in that build.

### Debug signing key

`app/debug.keystore` is committed with the public password `android` (SHA-1
`F8:42:9D:48:DF:EA:00:D7:01:A3:E9:45:1D:DC:3D:03:93:A3:2A:1A`), so anyone can sign an APK
with it. Rules that follow from that:

- **Release builds do not use it.** The release build type signs only with the release key
  (or stays unsigned), Gradle refuses a `KEYSTORE_FILE` that points at a debug key, and
  `release.yml` fails if the APK or AAB carries the Android Debug certificate.
- **Nothing that guards user data may trust it.** If an Android OAuth client for
  `fit.squeeze.app.debug` with that SHA-1 exists in the production Cloud project
  (71286678065), anyone could build an app that passes Google's consent screen as Squeeze
  and reads the Drive backup. Delete that client from the production project.
- **To keep Drive sign-in in debug builds**, use a private debug key and a separate Cloud
  project:
  1. `keytool -genkeypair -keystore debug-private.jks -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Squeeze debug"`
  2. Create a second Cloud project ("Squeeze debug") with the Drive API, a Web client and an
     Android client for `fit.squeeze.app.debug` with the new SHA-1.
  3. Locally, in `keystore.properties`: `DEBUG_KEYSTORE_FILE`, `DEBUG_KEYSTORE_PASSWORD`
     (and `DEBUG_KEY_ALIAS`, `DEBUG_KEY_PASSWORD` if they differ) plus
     `GOOGLE_WEB_CLIENT_ID` for the debug project. In CI, the secrets
     `DEBUG_KEYSTORE_BASE64` (`base64 -w0 debug-private.jks`) and `DEBUG_KEYSTORE_PASSWORD`.
  4. Once CI uses the private key, delete `app/debug.keystore` and its `.gitignore`
     exception. Pull requests from forks then fall back to Android's per-machine debug key.

### Monetisation

Squeeze Pro is a Play subscription (`squeeze_pro`, monthly and yearly base plans with a free
trial offer); older one-time Pro purchases are still honoured. The body scan, trend and
history are free. Setup is in [docs/PLAY_RELEASE.md](docs/PLAY_RELEASE.md). Entitlement
resolves from the Play Store's local cache, so it works offline.

Purchases are verified on-device against the Play Console key. This does not survive a
patched APK — see `PurchaseVerifier` for why that exposure is accepted rather than fought.

## Building

```bash
./gradlew :core:test          # measurement and programming logic, no SDK needed
./gradlew :app:assembleDebug  # requires the Android SDK
```

A fresh clone builds and runs without any credentials. Debug builds may have a blank Play
licensing key. A **signed** release build fails without one while `PRO_ON_SALE` is true,
because a release with a blank key charges buyers and keeps Pro locked.

### Local release builds

Create `keystore.properties` at the repository root (gitignored):

```properties
KEYSTORE_FILE=/absolute/path/to/release.jks
KEYSTORE_PASSWORD=...
KEY_ALIAS=...
KEY_PASSWORD=...
PLAY_PUBLIC_KEY=...
```

Without it, `:app:assembleRelease` still succeeds and produces an **unsigned** APK, which
is useful for checking that R8 and resource shrinking behave. With `KEYSTORE_FILE` set,
`PLAY_PUBLIC_KEY` is required.

## Releasing

`.github/workflows/release.yml` builds a signed AAB for Play and a signed APK for direct
install. Push a version tag:

```bash
git tag v0.2.0 && git push origin v0.2.0
```

That runs the `:core` tests, builds both artifacts, **verifies the signatures**
(`apksigner` for the APK, `jarsigner` for the AAB — an unsigned artifact is otherwise a
silent build success that only fails at Play upload), and opens a **draft** GitHub release
with them attached.

`workflow_dispatch` runs the same build as a dry run without publishing anything.

### Required repository secrets

| Secret | Notes |
|---|---|
| `SIGNING_PASSPHRASE` | Creates and unlocks `signing/upload.jks.enc` (see docs/PLAY_RELEASE.md) |
| `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` | Instead of the passphrase, a key made on a computer |
| `PLAY_PUBLIC_KEY` | **Required.** Play Console → Monetisation setup → licensing key. The workflow stops without it |

Signing secrets reach only the "Upload key" and "Build" steps, the decrypted keystore is
deleted when Gradle ends, Python packages install by hash (`.github/requirements/clip.txt`)
before the key exists, and actions are pinned by commit.

`versionCode` comes from the workflow run number, which is monotonic — re-running a tag
produces a higher code rather than one Play will reject as a duplicate. `versionName`
comes from the tag.

`mapping.txt` is kept as a build artifact but deliberately **not** attached to the release:
it belongs in Play Console for deobfuscating crash reports, not on a public page where it
hands anyone a map of the obfuscated build.

## Status

Working: body scan from photos (front, side, 360 turn), tape, skinfold and visual methods,
the trend with confidence bands, physique check, weekly planner and training log, form coach
and video check, meal plan and micronutrients, coach voice, alarm and stopwatch, optional
Drive backup, and the Squeeze Pro subscription.

## Licence

GPL-3.0. The source is public so the privacy claims can be audited rather than trusted.
