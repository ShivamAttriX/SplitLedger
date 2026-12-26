<div align="center">
  <img src="android/app/src/main/res/drawable/brand_logo.png" alt="SplitLedger Logo" width="112" />
  <h1>SplitLedger</h1>
  <p>A free, ad-free Android expense-sharing app for small groups with a sapphire liquid-glass UI.</p>
  <p>
    <a href="https://github.com/ShivamAttriX/SplitLedger">GitHub</a> ·
    <a href="firebase/SETUP.md">Firebase Setup</a> ·
    <a href="firebase/INVITATIONS.md">Invitations Guide</a>
  </p>
</div>

---

## Overview

**SplitLedger** helps friends, roommates, and travel circles (up to **7 members per group**) track shared expenses, split bills accurately, and settle up without subscriptions, ads, or a separate backend server to host. It connects directly to **Firebase Authentication** and **Cloud Firestore** and supports **Android 7.0+ (API 24–35)**.

Built by **Shivam Attri** ([@ShivamAttriX](https://github.com/ShivamAttriX)).

## Features

### Interface & Design
- **Sapphire Liquid-Glass UI**: Custom native Android glass surfaces (`LiquidGlass.java`) with translucent frosted cards, specular highlights, hairline rims, and a subtle drifting aurora backdrop—built with zero extra UI libraries.
- **Light, Dark & System Themes**: Coordinated midnight-navy & sapphire dark mode and ice-pearl light mode with a quick header toggle and WCAG AA-verified contrast (`>= 4.5:1`).
- **Tactile Navigation**: Floating rounded glass bottom dock, crisp 2×2 action grids, accessible `48dp` touch targets, and subtle pressed-glass feedback.

### Expense Splitting & Balances
- **4 Split Methods**: Split **Equally**, by **Exact amounts**, **Percentages**, or **Shares** using integer-cent math with largest-remainder rounding.
- **Live Split Preview**: Instantly see every participant's exact share and inline validation as you type before saving.
- **Fast Entry Tools**: One-tap category presets (`Food`, `Travel`, `Groceries`, `Rent`, `Utilities`, `Fun`), quick-add amount chips, `Select all / Clear all` participant toggle, and a built-in decimal **Calculator** with operator precedence.
- **Smart Debt Simplification**: Automatically computes net balances and suggested minimum payments per group.
- **Partial & Full Settlements**: Record cash or online payments with one-tap **Half** / **Full** amount shortcuts and revision-checked transactions.
- **Copy & Share Summaries**: Share or copy a clean formatted breakdown of group balances and suggested payments in one tap.

### History, Insights & Recovery
- **Group Stats & Charts**: Compact stat tiles (`EXPENSES`, `TOTAL`, `YOUR SHARE`), average expense breakdown, and monthly spending bar charts covering the most recent six months with expenses.
- **Searchable, Filterable History**: Filter by group, entry type (`All` / `Expenses` / `Payments`), and search query with a live filtered total strip.
- **30-Day Deleted Entry Recovery**: Undo banner after deletion plus a **Recently deleted** view where creators or group owners can restore entries for 30 days.
- **CSV Export**: Export active expenses (for a single group or all groups) as an RFC-4180 CSV via Android's share sheet.

### Accounts, Invitations & Alerts
- **Email/Password Auth**: Sign-up, email verification, password reset, and automatic account-specific offline caching for reading.
- **Email-Addressed Invitations**: Generate private invitations with join codes and prewritten email drafts. Members only gain access after verifying their email and accepting an invite addressed to it.
- **Notifications & Reminders**: Optional free local alerts and customizable balance reminders (`android/NOTIFICATIONS.md`).

## Tech Stack

| Layer | Technology |
| --- | --- |
| Mobile App | Android (Java 8, Native Views & Custom Canvas Drawables) |
| Min / Target SDK | Android 7.0 (`minSdk 24`) / Android 15 (`targetSdk 35`) |
| Auth & Database | Firebase Authentication & Cloud Firestore (`firebase-bom:34.10.0`) |
| Background Work | AndroidX WorkManager (`work-runtime:2.10.1`) |
| Unit Testing | JUnit 4 (math, insights, invites, recovery, notifications, contrast) |
| Rules Testing | Firebase Emulator & npm test suite (`firebase/`) |

## Project Structure

```text
SplitLedger/
├── android/
│   ├── app/src/main/java/com/splitledger/app/
│   │   ├── MainActivity.java        # Screens, navigation, forms, CSV export
│   │   ├── LiquidGlass.java         # Aurora backdrop & liquid-glass drawables
│   │   ├── LedgerVisuals.java       # Vector icons, group banner, bar charts
│   │   ├── LedgerHistoryAdapter.java# Recycled glass transaction cards
│   │   ├── LedgerMath.java          # Integer-cent splitting & debt simplification
│   │   ├── LedgerInsights.java      # Totals & monthly chart aggregation
│   │   ├── AmountCalculator.java    # Expression parser & evaluator
│   │   ├── FirebaseApi.java         # Auth, Firestore sync, transactions
│   │   ├── ThemeColors.java         # Light/dark sapphire palette tokens
│   │   ├── UiTheme.java             # Theme persistence & system bar styling
│   │   └── ...                      # Reminders, notifications, invites, recovery
│   ├── app/src/test/                # JVM unit tests
│   └── app/src/main/res/            # Launcher icons, brand logo, styles, strings
├── firebase/
│   ├── SETUP.md                     # Firebase console setup instructions
│   ├── INVITATIONS.md               # Email drafts, join codes & hosting guide
│   └── firestore.rules              # Security rules for groups, expenses & trash
├── app/                             # Earlier Rust + egui desktop prototype (legacy)
└── server/                          # Earlier self-hosted Node backend (legacy)
```

## Getting Started

### 1. Firebase Setup
Follow **[firebase/SETUP.md](firebase/SETUP.md)** to configure your own Firebase project:
1. Enable **Email/Password** authentication.
2. Create the default **Cloud Firestore** database.
3. Publish **[firebase/firestore.rules](firebase/firestore.rules)**.
4. Place your project's `google-services.json` inside `android/app/`.

See **[firebase/INVITATIONS.md](firebase/INVITATIONS.md)** for optional Firebase Hosting setup for public join links, and **[android/NOTIFICATIONS.md](android/NOTIFICATIONS.md)** for balance reminders.

### 2. Build & Run
Open `android/` in **Android Studio** (with JDK 17 and Android SDK 35), or build from the command line:

```powershell
cd android
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

The debug APK is generated at:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

To build and sign a release APK locally, place your keystore in `android/signing/` (ignored by `.gitignore`), set `JAVA_HOME` and `ANDROID_HOME`, and run `android/sign-release.ps1`.

### 3. Tests
- **Android unit tests**:
  ```powershell
  cd android
  .\gradlew.bat testDebugUnitTest
  ```
- **Firestore rules tests**:
  ```powershell
  cd firebase
  npm ci
  npm test
  ```

## Notes & Scope

- Each group uses a single currency so balances are never mixed across currencies.
- Recording a settlement logs a payment you made outside the app; SplitLedger does not transfer money.
- An offline copy is cached per account for reading; saving changes requires an internet connection.
- Receipt OCR/attachments, recurring expenses, push notifications, and live currency conversion are not implemented yet.
- The `app/` (Rust desktop) and `server/` (Node.js) directories are earlier prototypes kept for reference and are not used by the Android app.

## Author

**Shivam Attri** — [@ShivamAttriX](https://github.com/ShivamAttriX)
