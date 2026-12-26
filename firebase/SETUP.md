# Finish connecting your Firebase project

The Android app is configured for **splitledger-35b74** and package **com.splitledger.app**. Its configuration is in `android/app/google-services.json`. No custom server address, Resend account, or service-account key is needed. Public invite/download links use Firebase Hosting; see [Invitation setup](INVITATIONS.md).

## 1. Enable account sign-in

In [Firebase Console](https://console.firebase.google.com/project/splitledger-35b74/authentication/providers), open **Authentication → Sign-in method → Email/Password**. Enable **Email/Password** and save. The app uses passwords and Firebase verification links, not passwordless email links or six-digit codes.

## 2. Create Firestore if necessary

Open **Databases and storage → Firestore**. Create a **Standard edition** database with database ID **(default)**, choose your preferred location, and select **Production mode**. The existing Realtime Database is not used by this version.

## 3. Publish the access rules

1. Open **Firestore → Rules** in your Firebase project.
2. Open `firebase/firestore.rules` from this workspace and copy the entire file.
3. Replace the console's rules with that text, then click **Publish**.

The app cannot read or save group data until these rules are published. Keep them as supplied; they require verified email, limit group access to accepted members, check expense totals, and protect membership changes. The project supports up to **seven members per group**, matching this personal app's intended use.

If you prefer the command line, with Node.js 22+ and Firebase CLI installed locally:

```powershell
cd firebase
npm ci
npx firebase login
npm run deploy:rules
```

Only Firestore rules and indexes are deployed by this command. The supplied `google-services.json` identifies the project but does not grant administrator access to publish rules. No authenticated Firebase CLI account was available during this integration, so the live rules have not been published automatically.

## 4. Install and use the updated APK

Install `dist/SplitLedger-1.5.0.apk`. It uses the same package and release signing key as the earlier app, with a higher version code. It can update the previous signed release. A previously installed debug build uses a different key; uninstall that build before installing the signed release if Android reports a signature conflict.

1. Create an account using your name, email, and a password of at least eight characters.
2. Open the verification link in Firebase's email, return to the app, and tap **I've verified my email**. Check spam if the message is missing.
3. Create a group and tap **Invite someone by email**.
4. Enter your friend's address and tap **Create invitation & open email**. The invitation is saved in Firebase; your email app opens a draft that you send yourself. The app does not claim an email was sent automatically.
5. Share the APK with your friend. They sign up with the invited email, verify it, open **Friends**, and accept the invitation.
6. Expenses and invitations refresh automatically while the app is open. **Refresh** is also available. A previously saved copy can be read offline; saving changes requires internet access.

Firebase sends account verification and password-reset emails. Group invitations use your phone's email app, so there is no separate invitation-email provider or Cloud Function to configure.

## What's verified

Firestore access rules are tested against an isolated local demo project, including outsider rejection, invitation acceptance, protection against unauthorized membership changes, expense total checks, settlements, deletion permissions and seven-person allocations. JVM tests exercise integer-cent split calculations. These tests do not create accounts or send emails in your live Firebase project. See `checks/firebase-validation.md` for build results and remaining verification limits.

## Developer checks

```powershell
cd firebase
npm ci
npm test
```

The Firebase 14 CLI used by the local emulator suite runs with JDK 17. Emulator tests use `demo-splitledger` and never the live project. Upgrading Firebase CLI to version 15 or later may require a newer Java runtime.
