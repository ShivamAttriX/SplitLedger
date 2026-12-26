# Firebase integration validation

## App and configuration

- Firebase project: `splitledger-35b74`.
- Android application ID: `com.splitledger.app`.
- Version: `1.1.0`, version code `2`.
- Minimum Android API: `24` (Android 7.0); compile/target API: `35`.
- `android/app/google-services.json` was copied from the supplied configuration. The Google Services Gradle plugin generates the app's Firebase resources.
- Firebase Authentication and Cloud Firestore SDKs replace the self-hosted HTTP adapter. The server-address field and old custom session storage have been removed.
- Sessions are managed by Firebase Auth. Shared state is cached separately for each authenticated UID. Firestore disk caching is disabled; listeners run while the app is visible.
- Main and debug builds require HTTPS. Official ISRG roots remain alongside system certificates for older Android devices.

## Checks

- `assembleDebug`, `assembleRelease`, `testDebugUnitTest`, and `lintDebug` pass.
- Four JVM tests cover integer-cent amounts, equal/exact/percentage/share splits, conservation for large values, invalid inputs and simplified debts.
- Nine tests against an isolated local Firestore emulator pass. They cover verified-member access, private queries, recipient-only invitation acceptance in an atomic transaction, profile/membership protection, decline/resend/cancel/expiry, cent conservation and group revision checks, payer-only settlement recording, deletion permissions, and the seven-member limit.
- Invalid access tests intentionally produce PERMISSION_DENIED messages in the emulator log.
- The pinned Firebase BoM is 34.10.0; lint may report that a newer BoM is available. No Android compatibility errors were reported.
- The release APK is signed with the existing local release key and verified with Android apksigner. It supports installation as an update to the earlier signed release.

## Live setup and remaining limits

The client configuration is integrated, but it is not an administrator credential. No Firebase CLI account was signed in, and the attempt to inspect Firebase Console through the browser tools timed out. Consequently **the live Firestore rules have not been published**, Authentication provider settings have not been inspected, and no live test users or emails were created.

Before use, follow `firebase/SETUP.md`: enable Email/Password, create the default Firestore database if needed, and publish `firebase/firestore.rules`. Group invitations are saved in Firestore; the phone's email app opens a draft for the sender to send. Firebase handles account verification and password-reset mail.

No Android device/emulator UI test was executed for this Firebase build. The earlier Android emulator could not boot reliably on this host, so verification here consists of compilation, Android lint, JVM calculation tests and local Firestore rule tests. Live two-phone signup, verification, invitations and synchronization should be checked after the console setup is complete.

Members can record shared expenses on behalf of their group, as in a shared ledger. Settlement records are authorized for their payer and validated against fresh balances by the app; they do not transfer money or independently prove payment. Expense allocations are checked by Firestore for membership, integer cents and conservation; the mathematical choice of equal/percentage/share allocations is computed by the app.

The earlier `checks/android-validation.md` and backend tests describe the legacy 1.0.0 implementation; this file describes the Firebase release.
