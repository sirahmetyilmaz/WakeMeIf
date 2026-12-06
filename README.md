<p align="center"><img src="docs/logo.svg" width="120" alt="WakeMeIf logo"></p>

# WakeMeIf

[![CI](https://github.com/sirahmetyilmaz/WakeMeIf/actions/workflows/ci.yml/badge.svg)](https://github.com/sirahmetyilmaz/WakeMeIf/actions/workflows/ci.yml)
![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Runtime dependencies](https://img.shields.io/badge/runtime%20dependencies-0-brightgreen)
![Languages](https://img.shields.io/badge/i18n-English%20%7C%20T%C3%BCrk%C3%A7e-informational)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**Wake me if… the recruiter writes. Wake me if… my boss says "urgent".**

WakeMeIf is a small Android app that rings a **real alarm** — even when the phone is on silent or
Do Not Disturb — when an important message arrives in the apps you choose (WhatsApp, Gmail,
Outlook, SMS, Telegram, …). Everything happens on the device: the app has **no internet permission**.

<p align="center">
  <img src="docs/main.png" width="250" alt="Main screen">
  <img src="docs/rule.png" width="250" alt="Rule editor">
  <img src="docs/settings.png" width="250" alt="Settings">
</p>

## Download

Grab the latest APK from [Releases](https://github.com/sirahmetyilmaz/WakeMeIf/releases).

## Features

- **Rules** — each rule has its own apps, keywords, contacts/numbers, time window and weekdays
- Accent- and case-insensitive matching, Turkish-aware (`resume` = `RESUME`, `gorusme` = `Görüşme`)
- Phone numbers match regardless of country code, leading `0` and spaces
- "Keyword **AND** contact" mode
- Optional **excluded keywords** — e.g. `newsletter, promotion` never ring, even if they match
- Alarm: custom sound, volume, gradual volume ramp, vibration, duration
- **Reliable snooze** scheduled with `AlarmManager.setAlarmClock`, so it survives Doze and the app being killed
- **Quick Settings tile** — silence all alarms for 30 min – 4 h (e.g. during a meeting) with one tap
- Full-screen alarm on the lock screen, plus "Stop and open message"
- Never rings twice for the same message
- Alarm history
- **Settings:** language (System / English / Türkçe), theme (System / Light / Dark)
- **Backup:** export rules to a JSON file and import them back — no account, no cloud
- English and Turkish UI; on Android 13+ also selectable from the system's per-app language setting

## How it works

```mermaid
flowchart LR
    N[Incoming notification] --> L[MessageListenerService<br/>NotificationListenerService]
    L -->|only apps used by a rule| E[Extract messages<br/>MessagingStyle / InboxStyle / text]
    E --> M[Matcher<br/>day + time window<br/>keyword / contact match<br/>de-duplication]
    M -->|hit| A[AlarmPlayer<br/>STREAM_ALARM + vibration]
    A --> F[AlarmActivity<br/>full screen on lock screen]
    S[(Store<br/>SharedPreferences)] <--> M
```

| File | Responsibility |
|---|---|
| `MessageListenerService.kt` | Listens to notifications; extracts sender and text from chat and email notifications |
| `Matcher.kt` | Pure Kotlin matching logic — no Android dependencies, fully unit tested |
| `AlarmPlayer.kt` | Alarm sound, volume ramp, vibration, full-screen notification; schedules snoozes |
| `AlarmReceiver.kt` | Fires snoozed and test alarms delivered by `AlarmManager` |
| `PauseTileService.kt` | Quick Settings tile that pauses alarms for a while |
| `Store.kt` / `Rule.kt` | Rules, history and de-duplication, stored on the device as JSON |
| `MainActivity.kt` / `RuleEditActivity.kt` / `SettingsActivity.kt` / `Ui.kt` | UI built in code, without XML layouts |
| `Appearance.kt` / `BaseActivity.kt` | In-app language and theme switching without AndroidX |

### Design decisions

- **No internet permission.** Notification content is sensitive. The manifest simply does not
  request `INTERNET`, so the app *cannot* send anything off the device.
- **Zero runtime dependencies.** No AndroidX, no third-party libraries — just the Android SDK.
  The APK stays tiny and easy to audit. (JUnit is used for tests only.)
- **Getting through silent mode.** The sound is not played through the notification channel but
  through `MediaPlayer` with `USAGE_ALARM`; the alarm volume is raised temporarily and restored afterwards.
- **Testable core.** Matching is separated from Android (`Matcher.findNew` takes a `markFired`
  function and a clock), so the tricky parts — Turkish casing, phone number normalization,
  time windows crossing midnight, de-duplication — run as plain JVM unit tests.

## Privacy

WakeMeIf has **no INTERNET permission**. Notifications are processed only on the phone and are never
sent anywhere. No third-party libraries are used.

## Building

Requirements: Android SDK (compileSdk 36), JDK 17–21.

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease     # R8-shrunk release APK (~150 KB)
```

Signing a release and publishing it from GitHub Actions is described in [docs/RELEASING.md](docs/RELEASING.md).

`local.properties` must point `sdk.dir` to your Android SDK (Android Studio creates it automatically).

## After installing

1. Grant the missing permissions from the **Setup** card (notification access is required).
2. Samsung: Settings → Battery → Background usage limits → Never sleeping apps → WakeMeIf.
3. Open a rule → **Test** to try the alarm.

## Türkçe

WakeMeIf, seçtiğin uygulamalara önemli bir mesaj geldiğinde telefon sessizde olsa bile alarm çalan
bir Android uygulaması. Arayüz telefonun diline göre Türkçe ya da İngilizce açılır; eşleşme Türkçe
karakterlere duyarsızdır (`gorusme` = `Görüşme`). İnternet izni yoktur, tüm veriler telefonda kalır.

## License

[MIT](LICENSE)
