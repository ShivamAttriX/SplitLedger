# Expense notifications and balance reminders

Install **dist/SplitLedger-1.5.0.apk** over the existing signed app. Each group member needs this update and must allow notifications on their own phone. Notifications need no functions, billing upgrade, or additional server. Version 1.4.0 also introduces recoverable deletion, which requires publishing the updated Firestore rules; see HISTORY-APPEARANCE.md.

## Enable notifications

Open **Account → Notifications & reminders**. Allow notifications when prompted. On Android 13 and later, this includes Android's notification permission. Use **Android notification settings** if notifications or an individual channel were previously blocked.

Tap **Send a test notification** to confirm the phone can display them. To test a one-time reminder a few minutes ahead when your balance is zero, temporarily turn off **Skip reminders when all balances are settled**.

## New expense alerts

The default setting is **New expenses from other members**, with a free background check about every 15 minutes. You can select 30 or 60 minutes or switch expense alerts off.

Updates seen while the app is open can notify immediately after synchronization. With the app closed, Android schedules the background checks. Idle mode, battery restrictions, no internet, a powered-off phone, or force-stopping the app can delay them. These are periodic checks, not instant server push. [Android background work](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)

Existing expenses are treated as history when notifications are first enabled or a group is first discovered. The app notifies about new expenses from other members, excludes your own entries and settlement records, and tracks seen expense IDs to avoid duplicate alerts. Multiple new entries can appear as a summary. Tapping a notification opens the relevant group, subject to the signed-in account's normal access.

To limit reads, the background checker reuses a group's saved ledger whenever its revision has not changed. When a group changes, it refreshes its expenses and balance using the same private Firestore access as the app. This uses the project's existing Firestore allowance.

## Monday at 10 AM

In **Account → Notifications & reminders**, tap **Enable Monday 10:00 AM reminder**. This creates one weekly balance reminder; tapping the preset again updates that reminder rather than adding duplicates.

The summary lists what you owe and what you are owed, separately by currency. Balances from different groups are not netted against each other: owing INR 500 in one group and being owed INR 500 in another still shows both outstanding amounts.

Times use the phone's local time zone. On newer Android versions, **Allow precise reminder times** opens the optional Alarms & reminders setting. Without that permission, the app schedules an approximate reminder around the selected time. Android and manufacturer power settings can still affect delivery. [Android alarms](https://developer.android.com/develop/background-work/services/alarms)

## Custom schedules

Tap **Add custom reminder** and choose:

- Every day, at your chosen time.
- Every week, on a selected weekday.
- Every month, on a selected date. Dates such as the 31st use the last day of shorter months, returning to the requested day in later months.
- Every N days, from a chosen start date.
- One time, on a future date and time.

Each reminder can cover all your groups or one selected group. Reminders can be edited, disabled, or deleted. Up to 20 reminders can be saved on a phone. By default, reminders are skipped when all selected balances are settled; this can be switched off.

Schedules are saved on this phone for the signed-in account. Signing out cancels its jobs, alarms, and visible notifications and clears its saved notification balance. Signing back in restores that account's enabled schedules. Reminder configuration is not synchronized between phones.

## Freshness and privacy

At the scheduled time, a reminder can show the last saved balance with its last-sync time. The app also schedules a network refresh, which updates the same notification quietly. When no saved balance exists, it asks you to open the app instead of inventing an amount. Once refreshed, a settled balance cancels the reminder notification when the skip-settled option is enabled.

Account checks prevent background work from showing another signed-in account's data. Notification content is marked private, with a generic lock-screen version. Android's own notification/lock-screen settings ultimately control visibility.

Reminders are rescheduled after reboot, app updates, and time/time-zone changes. A recently missed reminder after a reboot can be delivered shortly after restart; old missed occurrences are not replayed as a backlog.

Compilation and automated calculations/deduplication tests are recorded in **checks/notifications-validation.md**. Device delivery still needs to be checked using the test notification and a one-time reminder a few minutes ahead.
