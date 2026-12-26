# Design update validation — 1.5.0

## Android checks

`assembleDebug`, `assembleRelease`, `testDebugUnitTest` and `lintDebug` passed. All **24 JVM tests** passed. New coverage verifies decimal calculator precedence/rounding, invalid and out-of-range amounts, zero division, spending/payment separation, monthly integer-cent aggregation, and action/banner text contrast.

Lint reports **0 errors, 7 warnings**: two dependency-update notices, four English-string localization notices, and a constructor notice for the chart view, which is created programmatically with its dataset rather than inflated from XML.

The app remains minSdk 24 (Android 7.0), target SDK 35, package `com.splitledger.app`, version code 7. Release signing uses the existing local key, verified by apksigner. The prepared Hosting APK is the same binary as the signed release in dist; Hosting has not been published as part of this work.

Raw output: `checks/design-android-build.log` and `checks/design-lint.txt`.

## Data compatibility

No Firebase API, Firestore rules, collection schema, Android permissions or backend dependency changes were introduced. Existing split methods, invitations, settlements, notifications and 30-day recovery use the existing API. The 1.4.0 Firestore recovery rules must already be published for delete/restore to work.

Monthly charts and totals use active expenses from the selected group, preserve integer cents and exclude payment records from expense spending. Recorded payments are displayed as a separate total. Group currencies remain fixed and separate.

## Native device validation

ADB reported **no connected devices**. No native UI test or screenshots were captured. A previous emulator could not boot reliably on this host. Compilation and local tests do not verify keyboard behavior, physical layout, animations or screen-reader behavior on a phone. The device checklist is in `android/DESIGN-1.5.md`.
