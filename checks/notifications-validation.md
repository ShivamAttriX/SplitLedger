# Notifications and reminders validation — 1.3.0

## Implemented scope

The user chose free periodic expense checks instead of server push that would require a billing-enabled backend. This release uses WorkManager for authenticated background reads and local notifications. It adds a Monday 10 AM balance preset, daily/weekly/monthly/custom N-day/one-time reminder rules, account-specific settings, optional exact-alarm access, Android notification permission handling, notification channels and a test-notification action.

No FCM server credentials, Cloud Functions or billing changes were introduced. Firestore rules and data schemas are unchanged. Group access remains enforced by the existing rules. Background queries avoid re-reading unchanged group ledgers by checking their revisions.

## Automated checks

- Android debug and release compilation, unit tests and lint pass.
- Sixteen JVM tests pass: four existing financial split tests, four invitation tests, five recurrence tests and three notification policy tests.
- Recurrence cases include Monday 10 AM, exact-occurrence boundaries, leap years, shorter-month clamping without drift, daily/N-day schedules across daylight-saving changes, one-time expiry and invalid dates.
- Notification policy tests cover separate debt/receivable totals across groups and currencies, group-scoped settled balances, first-group history suppression, own-entry/payment exclusion and duplicate IDs.
- Android lint reports no errors. It can report pinned dependency-version and English-only UI string warnings. New OS APIs are guarded for the retained minSdk 24 (Android 7.0).
- Release signing is verified with apksigner and uses the existing local release key, version code 5.

## Reviewed lifecycle behavior

- Shared notification state is consumed under one process lock; known IDs are recorded before posting alerts. Newer group revisions are preserved if foreground/background reads complete out of order.
- Jobs, alarm intents, caches and notification tags are scoped to Firebase UID. Sign-out cancels the old account's work/alarms and notifications. Receivers/workers verify account identity before displaying data.
- Alarm receivers are not exported. Pending intents are immutable and contain only local routing identifiers. Notification taps recheck the signed-in account against fresh authorized group state.
- Balance reminders use a saved snapshot with a last-sync label and request an online refresh. Exact scheduling is conditional on Android permission; otherwise inexact alarms are used. Reboot and time-zone changes restore schedules.

## Limits of verification

No physical phone or Android emulator notification/alarm delivery test was executed on this host. Permission dialogs, notification channels, background execution on different vendors, reboot restoration and exact/inexact alarm timing have been checked in code and Android lint, not measured on a device. Use **Send a test notification**, then a one-time reminder a few minutes ahead, to validate the installed phone.

Periodic delivery is not immediate push and may be delayed by Android, connectivity, power settings or force-stop. Alarm precision requires the appropriate Android setting on newer releases. No test accounts or notifications were sent to other people during development.
