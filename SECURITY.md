# Security policy

## Supported versions

Fixes are applied to the `main` branch. There are no maintained release branches.

## Reporting a vulnerability

Please report security issues privately through GitHub's
[security advisories](../../security/advisories/new) for this repository rather than
opening a public issue. Include the app version, device and Android version, and steps
to reproduce.

## Scope

Calendar is local-first with no accounts, no analytics, no crash SDKs, and no
`INTERNET` permission (`android:allowBackup="false"`,
`android:usesCleartextTraffic="false"`). `app/src/main/AndroidManifest.xml` declares
only `READ_CALENDAR`, `WRITE_CALENDAR`, `POST_NOTIFICATIONS`,
`RECEIVE_BOOT_COMPLETED`, and `USE_EXACT_ALARM`, exports only the launcher
`MainActivity`, and keeps its broadcast receivers (`ReminderAlarmReceiver` and
`ReminderRescheduleReceiver`) non-exported.

Areas worth scrutinising include:

- **Calendar provider reads & writes (`SystemCalendarRepository`)**: operations against
  `CalendarContract` must enforce read-only calendar guards, confirm destructive
  deletes (including recurring series), preserve untouched reminders and custom
  `RRULE`s on synced events, and recover cleanly from partial provider batch failures.
- **Local reminders & deep links (`SystemReminderScheduler`, `ReminderNotifier`,
  `MainActivity`)**: `PendingIntent`s must remain immutable (`FLAG_IMMUTABLE`), alarm
  receivers must validate expected actions, and notification deep-link extras must be
  handled safely without exposing private event data beyond the notification itself.
- **App-private preferences (`SettingsStore`)**: view preferences, calendar visibility
  filters, and reminder scheduling state stay in app-private DataStore storage with
  cloud backup disabled.
