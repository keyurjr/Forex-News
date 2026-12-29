# Forex News

A fast, modern Android app that mirrors **Forex Factory**'s economic calendar and news,
plus a universal news-source connector. Built with Kotlin + Jetpack Compose (Material 3).

> Personal project. Forex Factory data is fetched from their public weekly export and
> public pages. Not affiliated with Forex Factory.

---

## Features

### 📅 Economic Calendar (default tab)
- Weekly view (Sunday → Saturday) with day chips and per-day event counts.
- **Filters**: impact (High / Medium / Low / Holiday), currency, free-text search.
- Each event shows time (in your timezone), currency flag, impact colour, forecast,
  previous and volatility.
- Event detail sheet with all values and a deep link to Forex Factory.
- **Pull-to-refresh** reloads everything instantly.
- Jump to any date with the calendar picker (days outside the current week are read
  from the Forex Factory day page).
- Timezone selector (device default, New York, London, IST, Tokyo, …).

### 📰 News
- Forex Factory news feed with impact colour, source, relative time, summary and image.
- **Pull-to-refresh**.
- Tap to read in a Chrome Custom Tab.

### 🔌 Feeds (universal connector)
Paste **any** URL and it is normalised into a feed:
- RSS / Atom feeds (auto-discovered from a website's `<link rel="alternate">`).
- **Telegram** public channels (`t.me/channel`).
- **Instagram** profiles (best effort — Instagram often requires login; an RSS bridge
  URL works reliably).
- Any news website — article links are extracted heuristically.
- Per-source enable/disable, delete, refresh-all, and a combined "Latest" feed.
- **Pull-to-refresh** updates every enabled source.

### 🔔 Notifications (built to never miss)
- Exact, wake-up alarms (`AlarmManager.setExactAndAllowWhileIdle`) for every event.
- **Customisable lead times**: e.g. 60 min and 5 min before (add/remove any values).
- **Impact filter**: red-folder (High) only, or High + Medium, etc.
- **Currency filter**: e.g. USD only.
- **Daily red-folder briefing** at a time you choose, listing all of today's High-impact events.
- Test notification button.
- **Safety net**: a 15-minute WorkManager worker re-arms missing alarms and posts any
  alert whose window arrived but was never shown.
- **Boot receiver** restores all alarms after reboot or app update.
- Requests notification permission, exact-alarm permission and battery-optimisation
  exemption.

### ⚙️ Settings
- Theme: System / Light / Dark + pure-black AMOLED.
- Default tab, display timezone, refresh-on-open.
- Full notification customisation (above).
- Clear cache.
- GitHub repo field + **in-app update check** against GitHub Releases.

---

## Build

Current version: **1.0.1** (versionCode 2).

Requires Android Studio (Hedgehog or newer) with the Android SDK.

1. Open the `Forex-News` folder in Android Studio.
2. Let Gradle sync.
3. Run on a device/emulator (min Android 8.0 / API 26).

No annotation processors or codegen — plain Kotlin, Compose, OkHttp, Jsoup, Coil,
DataStore and WorkManager.

### GitHub Actions (automatic APKs)

`.github/workflows/build.yml` builds the debug APK on every push to `main`, uploads it
as a workflow artifact, and **attaches it to the GitHub Release** whenever you publish
one — so the in-app updater always has a fresh build to offer. No local build needed.

To additionally publish a **signed release** APK, set these repository secrets
(Settings → Secrets and variables → Actions):

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | `base64 -w0 forexnews.jks` |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key password |

### Signing a release locally

Copy `keystore.properties.example` to `keystore.properties` (gitignored), fill in
your keystore, then:

```bash
./gradlew :app:assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

> Signing note: Android only updates an app in place when the application ID and
> signing certificate match. CI debug APKs are intended for a fresh install or testing;
> if they were built with a different debug key, uninstall the previous build first.
> For reliable updates, sign every build with the same release keystore (the CI secrets
> above), and use that same keystore for locally signed builds.

---

## Data sources & reliability

| Data | Source | Notes |
| --- | --- | --- |
| Calendar (primary) | `https://nfs.faireconomy.media/ff_calendar_thisweek.json` | Official Forex Factory weekly export. No bot check, 60 s cache. Used for the UI **and** for scheduling alerts. |
| Calendar day pages | `forexfactory.com/calendar?day=…` | Used for days outside the current week. May be behind a bot check; a hidden Chromium WebView is used as fallback. |
| News | `forexfactory.com/news` | Server-rendered HTML, parsed with Jsoup; WebView fallback. |
| Custom feeds | Any RSS/Atom/Telegram/Instagram/website | Direct fetch; WebView fallback is not used for arbitrary feeds. |

### Why alerts are reliable
1. The calendar comes from a Cloudflare-free host, so the scheduler always has data.
2. Exact wake-up alarms fire even in Doze.
3. A 15-minute WorkManager worker double-checks and posts anything missed.
4. Reboot/update receivers re-arm everything.
5. `USE_EXACT_ALARM` + `SCHEDULE_EXACT_ALARM` are both declared; if the OEM blocks
   exact alarms, the app falls back to inexact alarms and the worker covers the gap.

---

## In-app updates

The app defaults to `keyurjr/Forex-News`. Open **Settings → About** and tap
**Check for updates**; it compares the latest GitHub Release tag with its own
version and opens the release page when a newer build is available. You can point it
at any `owner/repo` there.

Publishing a release is enough to produce the APK — the GitHub Actions workflow builds
and attaches it automatically.

---

## Project layout

```
app/src/main/java/com/forexnews/app/
├── ForexNewsApp.kt          # Application: channels, worker, activity tracking
├── MainActivity.kt
├── di/ServiceLocator.kt     # tiny hand-rolled DI
├── domain/Models.kt          # CalEvent, NewsItem, Feed, Settings
├── data/
│   ├── remote/               # ForexFactoryApi, parsers, FeedFetcher, WebViewFetcher
│   ├── repo/                 # Calendar / News / Feed repositories
│   └── store/                # SettingsStore (DataStore) + ContentStore (JSON cache)
├── notify/                   # Notifier, AlertScheduler, receivers, safety-net worker
└── ui/                       # theme, nav, calendar, news, feeds, settings
```
