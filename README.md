<div align="center">

# Calendar

**Keypad-first system calendar with Agenda, Day, and Month views for compact Android phones.**

[![CI](https://github.com/crowleysimon/calendar/actions/workflows/ci.yml/badge.svg)](https://github.com/crowleysimon/calendar/actions/workflows/ci.yml)
![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)
![Kotlin · Jetpack Compose](https://img.shields.io/badge/Kotlin_%C2%B7_Jetpack_Compose-7F52FF?logo=kotlin&logoColor=white)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

</div>

<p align="center"><img src="docs/screenshots/agenda-light.png" width="240" alt="Calendar Agenda view showing grouped upcoming events with 1 to 9 keycap shortcuts in light theme" />&nbsp;&nbsp;<img src="docs/screenshots/month-dark.png" width="240" alt="Calendar Month view showing the 7-column D-pad grid with event dots and focused day preview in dark theme" /></p>

Checking what is next or adding an appointment on a keypad phone shouldn't mean fighting tiny pinch-to-zoom timelines. Calendar reads and writes Android's system calendar provider (`CalendarContract`) directly so Google Calendar and other synced accounts work through the device's system sync adapter — with no OAuth, no network code, and no `INTERNET` permission. Every view is built for the D-pad, `Call`, `*`, `#`, and `1`–`9` keys on compact portrait handsets while touch works naturally whenever you want it.

## Highlights

- **Tabbed Home (`Agenda | Day | Month`)** — grouped upcoming Agenda with `1`–`9` shortcuts, a single-day schedule with `←`/`→` day stepping, and a 7-column D-pad Month grid with whole-month header stepping, event dots, and a focused-day preview.
- **Full event CRUD** — create, edit, and delete timed, all-day, multi-day, and recurring events with D-pad date/time pickers and confirmation dialogs. Read-only calendars clearly label themselves and hide edit/delete actions.
- **Sync-safe editing** — preserves untouched multi-reminders and custom `RRULE`s on synced events, keeps event time zones intact, handles UTC all-day boundaries cleanly across time zones, and recovers safely from partial provider write failures.
- **Local reminders** — schedules upcoming alerts via `AlarmManager` (`USE_EXACT_ALARM` with inexact fallback), anchors all-day reminders at 09:00 local time, deep-links notifications straight to event Detail, and re-arms on cold start, boot, time, and time-zone changes.
- **Search, Calendars & Settings** — T9-safe search across title, location, and description; per-calendar visibility toggles and default writable calendar selection; DataStore preferences for default view, default reminder, week start day, and hint-bar style; permission status shortcuts and open-source licences.
- **State resilience** — permission, loading, empty, and error states plus process-death navigation, search, and unsaved edit-draft preservation.

### Deliberate v1 scope

- Recurring events are edited or deleted as a whole series rather than per-occurrence exceptions (untouched custom `RRULE`s and multi-reminders are preserved).
- No Room mirror or built-in sync engine: Android's `CalendarContract` provider is the single source of truth.
- No CalDAV client, attendee RSVP management, or custom per-event alarm sounds.

## Keypad controls

| Context | Keys |
|---|---|
| Agenda | Up/Down move (Up from first event → tabs); Left/Right switch tabs; OK or `1`–`9` open event; Call new event; `*` actions; `#` today |
| Day | Up/Down move (Up from row 0 or empty state → tabs); Left/Right step day; OK or `1`–`9` open event; Call new event; `*` actions; `#` today |
| Month | D-pad move days (Up from top row → `< Month Year >` → tabs); Left/Right on header step whole months; OK open Day; Call new event; `*` actions; `#` today |
| Detail | Up/Down scroll; Call edit (if writable); `*` actions (Edit / Delete); Back up |
| Actions | Up/Down move; OK or `1`–`9` choose (Search, Calendars, Jump to date, Settings, Jump to today, or Edit/Delete); Back up |
| Edit | Up/Down move; OK edit text or open date/time picker; Left/Right cycle options; Call save; Back discard with confirmation |
| Search | Field owns typing; Down moves to results even when empty; Up from row 0 returns to field; OK or `1`–`9` open result; Back erases / closes |
| Calendars | Up/Down move; OK / Left / Right / `1`–`9` toggle visibility; `*` set focused writable calendar as default |
| Settings | Up/Down move; Left/Right or OK cycle options; OK on Notifications, Calendar access, or Licences opens the target screen |

Every shortcut has an on-screen equivalent in the pinned `HintBar`, and focus/selection survive push/pop navigation cycles.

## Privacy & permissions

- **No accounts, no analytics, no tracking, and no crash SDKs.**
- **No `INTERNET` permission.** `app/src/main/AndroidManifest.xml` declares only `READ_CALENDAR`, `WRITE_CALENDAR`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, and `USE_EXACT_ALARM`, with `android:allowBackup="false"` and `android:usesCleartextTraffic="false"`.
- **Direct system calendar access.** Events and calendars are read and written directly against Android's `CalendarContract` provider (any account sync configured on the phone is handled by Android's sync adapter, not this app). Preferences and reminder scheduling state stay in app-private DataStore storage.

## Building from source

Requires JDK 21 and Android SDK (`minSdk` 34, `compileSdk` 37.1, `targetSdk` 37).

Clone [`crowleysimon/family-ui`](https://github.com/crowleysimon/family-ui) next to this repository (`../family-ui`), or pass `-PfamilyUiDir=/path/to/family-ui` / set `FAMILY_UI_DIR`:

```sh
git clone https://github.com/crowleysimon/family-ui.git
git clone https://github.com/crowleysimon/calendar.git
cd calendar
```

Create a gitignored `local.properties` with `sdk.dir=/path/to/Android/Sdk` if `ANDROID_HOME` is not set. To enable release APK signing, copy `keystore.properties.example` to `keystore.properties` (gitignored) and point it at your keystore; without `keystore.properties`, `:app:assembleRelease` builds an **unsigned** APK (it does not fall back to debug signing).

Run Android Lint and Robolectric unit tests as **separate** Gradle invocations (co-running K2 FIR lint analysis with test sources can intermittently crash):

```sh
./gradlew :app:lintDebug --console=plain
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:assembleDebug --console=plain
```

### Project layout

```text
app/src/main/java/com/crowleysimon/calendar/
├── CalendarApplication.kt  Hilt application entry point and cold-start reminder scheduling
├── MainActivity.kt         Single activity, edge-to-edge setup, reminder deep links, key dispatch
├── data/                   Calendar models, time/recurrence/month-grid rules, search, CalendarContract repository, licences
├── di/                     Hilt modules (clock, data, reminders, settings)
├── reminders/              AlarmManager scheduler, notification builder, alarm and boot/time receivers
├── settings/               DataStore preferences store (view, reminder, week start, hint bar, calendar filters)
└── ui/                     CalendarRoot, CalendarViewModel, Navigator/AppController, components, theme, and screens
```

## Part of the keypad suite

Built for compact Android keypad phones (such as the Doov R77 Pro and Qin F25) — touch still works when you want it, but every screen is designed to be 100% usable with the physical keypad alone. All thirteen apps share [`family-ui`](https://github.com/crowleysimon/family-ui):

- [Browser](https://github.com/crowleysimon/browser) — WebView browser with host ad-blocking & reader mode
- [Calendar](https://github.com/crowleysimon/calendar) — System calendar with Agenda, Day, and Month views
- [Clock](https://github.com/crowleysimon/clock) — Alarms, timers, and stopwatch
- [Contacts](https://github.com/crowleysimon/contacts) — System address book with T9 search
- [Files](https://github.com/crowleysimon/files) — Local file manager and document picker
- [Gallery](https://github.com/crowleysimon/gallery) — Local photo and video gallery
- [Games](https://github.com/crowleysimon/games) — Offline keypad games shelf (Sudoku, 2048)
- [Launcher](https://github.com/crowleysimon/launcher) — 9-slot home screen launcher
- [Notes](https://github.com/crowleysimon/notes) — Voice-first local notes and checklists
- [Panel](https://github.com/crowleysimon/panel) — Notification & quick-settings panel
- [Podcasts](https://github.com/crowleysimon/podcasts) — Offline-capable podcast player
- [RSS](https://github.com/crowleysimon/rss) — Local RSS/Atom feed reader
- [Weather](https://github.com/crowleysimon/weather) — Local-first forecasts and radar

## License

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for the full text.

- [CONTRIBUTING.md](CONTRIBUTING.md)
- [SECURITY.md](SECURITY.md)
- [THIRD_PARTY.md](THIRD_PARTY.md)
