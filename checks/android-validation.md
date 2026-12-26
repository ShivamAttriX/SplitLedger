# Android validation

## Delivered application

- Native Android application ID: `com.splitledger.app`, version `1.0.0`.
- Minimum SDK: **24 (Android 7.0)**. Compile/target SDK: 35.
- Signed release: `dist/SplitLedger-1.0.0.apk`.
- Local HTTP testing build: `dist/SplitLedger-1.0.0-debug.apk`.
- Release uses HTTPS only. Both builds use normal certificate validation, system trust anchors, and the official ISRG Root X1/X2 certificates for older Android devices.
- Release APK signature verified with Android `apksigner`; v2 signatures support Android 7.0. Signing material stays in the ignored `android/signing/` directory.

## Build and static compatibility checks

JDK 17, Gradle 8.11.1, Android Gradle Plugin 8.9.2, Android SDK/build tools 35.

`assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`, and `lintDebug` pass. The final debug lint report has **zero errors and one intentional warning**: HTTP is permitted in the debug build for local testing. The release network configuration forbids HTTP. The compiler notes use of deprecated platform APIs; these APIs support the requested older Android versions.

## Backend behavior

`node --test server/test/*.test.mjs` passes all three tests. The integration test exercises verified signup and one-use codes, email-delivery failure, invitation acceptance and decline, outsider rejection, shared expense balances, invalid dates and participants, partial settlements, overpayment rejection, delete permissions, persistence after restart, and logout. Split tests verify cent conservation over thousands of distributions.

Email is simulated privately inside tests. No real email was sent. Live delivery requires a configured Resend account and verified sending domain. No backend has been deployed to a public host.

## Runtime verification limit

An Android 7.0 emulator image and compiled instrumentation smoke test were prepared. This host has no Android acceleration driver. The emulator failed to boot reliably in software mode, including an initial disk-space failure. **The instrumentation test did not execute, and device/UI behavior is not verified.** Temporary emulator files were removed after the attempt.

The reproducible smoke test is in `android/app/src/androidTest/java/com/splitledger/app/SmokeTest.java`. It checks launch, a fixture account's shared groups, invitation acceptance, balance screens, activity and account information. It must run against the isolated server started by `node checks/mobile-fixture.mjs`; that script writes its temporary session to `.tools/mobile-fixture.json` and listens on port 8099. Pass that session as instrumentation argument `token`. Never use a real account for this fixture.

## Scope

This delivers the core Android sharing flow. The original Rust desktop prototype is retained. Android features such as receipt scanning/attachments, recurring expenses, push notifications, charts, migration and currency conversion remain outside this implementation. Settlement records do not initiate bank payments.
