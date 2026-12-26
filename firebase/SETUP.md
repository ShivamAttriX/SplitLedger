# Firebase Setup & Self-Hosting Guide

SplitLedger connects directly to **Firebase Authentication** and **Cloud Firestore** with no custom backend required. All authorization is enforced server-side by `firebase/firestore.rules` using **Firebase Auth UIDs** and verified email claims—never by client-side checks alone.

Use this guide either to finish configuring your existing project or when **forking SplitLedger** with your own Firebase project.

---

## Quick Start for Forks (Zero Code Edits)

1. Create a Firebase project in the [Firebase Console](https://console.firebase.google.com/).
2. Register an Android app with package name **`com.splitledger.app`** (or update `applicationId` in `android/app/build.gradle`).
3. Download your project's **`google-services.json`** and place it at:
   ```text
   android/app/google-services.json
   ```
   *(A safe placeholder template is provided at [android/app/google-services.json.example](../android/app/google-services.json.example).)*
4. Copy [firebase/.firebaserc.example](.firebaserc.example) to `firebase/.firebaserc` and replace `YOUR_FIREBASE_PROJECT_ID` with your project ID.
5. *(Optional)* Copy [android/gradle.properties.example](../android/gradle.properties.example) to override `firebaseProjectId`, `inviteHost`, or `enableAppCheck`. By default, `build.gradle` auto-reads `project_id` directly from `google-services.json`.

> **Never commit** `android/signing/`, `*.jks`, `*.keystore`, `store-password.txt`, `serviceAccount*.json`, `*firebase-adminsdk*.json`, or `.env` files. All of these are blocked by `.gitignore`.

---

## 1. Enable Authentication Providers

In **Firebase Console → Authentication → Sign-in method**:

### Email / Password
- Enable **Email/Password** and save.
- Keep **Email enumeration protection** enabled in **Authentication → Settings → User actions** (SplitLedger's UI also merges invalid-credential / unknown-user errors to prevent account enumeration).

### Google Sign-In
1. Enable **Google** and choose your project support email.
2. Add your app's **SHA-1** and **SHA-256** signing fingerprints in **Project Settings → Your apps → Android app**:
   - **Release keystore SHA-1 / SHA-256** (from your local `android/signing/splitledger-release.jks`):
     ```powershell
     keytool -list -v -keystore android/signing/splitledger-release.jks -alias splitledger
     ```
   - **Debug keystore SHA-1** (for local Android Studio testing):
     ```powershell
     keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android
     ```
3. **Re-download `google-services.json`** into `android/app/` (it must include an `oauth_client` entry with `client_type: 3` so Gradle generates `default_web_client_id`).
4. Rebuild the app. The **Continue with Google** button activates automatically without any code changes.

---

## 2. Create Cloud Firestore

Open **Build → Firestore Database**:
1. Create a **Standard edition** database with ID **`(default)`**.
2. Choose your region and start in **Production mode** (locked down by default).

---

## 3. Publish Hardened Firestore Security Rules

1. Open **Firestore Database → Rules**.
2. Copy the entire contents of **[firebase/firestore.rules](firestore.rules)** and click **Publish**.

Or deploy via Firebase CLI (requires Node.js 22+ and JDK 17+):

```powershell
cd firebase
npm ci
npx firebase login
npm run deploy:rules
```

### What the rules enforce
- **UID-first identity**: Ownership, membership, authorship, and deletions always check `request.auth.uid`.
- **Verified email claim**: Every access requires `request.auth != null && request.auth.token.email_verified == true` and a valid string `email` claim.
- **Private user isolation (`/users/{userId}`)**: Users can only read, write, or delete their own `/users/{uid}` document.
- **Strict group isolation (`/groups/{groupId}`)**: Non-members cannot read or list groups, expenses, or trash. Membership can only be added atomically via a valid, unexpired, email-addressed invitation.
- **Own-profile-only updates**: Group members can update **only their own** `memberProfiles.<uid>` display name—never another member's profile, email, UID, currency, or `ownerId`.
- **Conserved expense math & revision locking**: Expenses enforce integer-cent totals, unique group members, valid dates, atomic group revision bumps, and payer-authenticated settlements.
- **Recoverable deletion**: Deletions atomically archive an exact copy to `trash/` for 30 days; only the original creator or group owner can delete or restore.
- **Default deny**: Everything else matches `allow read, write: if false;`.

---

## 4. Enable Firebase App Check (Recommended for Production)

App Check blocks unauthorized scripts and modified clients from hitting your Firebase Auth & Firestore quotas.

1. In **Firebase Console → Build → App Check**, register your Android app with **Play Integrity** using your release keystore's **SHA-256** fingerprint.
2. Build with `-PenableAppCheck=true` (or set `enableAppCheck=true` in `android/gradle.properties`):
   ```powershell
   cd android
   .\gradlew.bat assembleRelease -PenableAppCheck=true
   ```
   *(The first build with `enableAppCheck=true` requires internet access to download `firebase-appcheck-playintegrity` and `firebase-appcheck-debug`.)*
3. For debug builds, copy the debug token printed in Logcat and add it under **App Check → Apps → Manage debug tokens**.
4. Monitor metrics first in App Check, then switch Firestore and Auth to **Enforce**.

---

## 5. Invitations & Hosting (Optional)

See [firebase/INVITATIONS.md](INVITATIONS.md) for optional Firebase Hosting setup enabling clickable `https://<project>.web.app/invite/<code>` join links and APK download hosting.

---

## 6. Security & Unit Tests

Run all checks locally (emulator tests use an isolated `demo-splitledger` project and never touch production data):

```powershell
# Android unit & security tests
cd android
.\gradlew.bat testDebugUnitTest lintDebug

# Firestore Security Rules emulator tests
cd firebase
npm ci
npm test
```

## Notes
- Existing `splitledger-35b74` user accounts, groups, expenses, and invites remain **100% compatible** with zero data migration required.
- In-app **Account → App lock (PIN / Biometrics)** protects access on unlocked phones using Android's system credential prompt (`KeyguardManager`).
- In-app **Account → Delete account** requires recent re-authentication (password or Google) before removing the user's login and private `/users/{uid}` profile.
