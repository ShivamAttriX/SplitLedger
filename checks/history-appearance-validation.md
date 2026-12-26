# History and appearance validation — 1.4.0

## Android checks

`assembleDebug`, `assembleRelease`, `testDebugUnitTest` and `lintDebug` pass. Nineteen JVM tests pass, including theme text contrast, 30-day recovery boundaries, and creator/owner authorization. Lint reports zero errors and five warnings: two newer-dependency notices and three English-string localization notices.

The app keeps minSdk 24 (Android 7.0), targets SDK 35, and uses the existing release signing key with version code 6. Theme changes recreate the Activity and retain its current page. History uses recycled ListView rows, search debounce, preserved scroll positions, and conditional background redraws.

No native device or emulator UI test ran. Check navigation, keyboard, large text, theme switching, dark dialogs and scrolling on a phone.

## Firebase checks

All 15 emulator/page tests pass. Recovery tests cover exact atomic archival, authorized delete and restore, immutable original amounts/author/timestamps, unauthorized members, expired restoration, forged archives, hard-delete bypass, and seven-member allocation recovery. Expected-denial cases print PERMISSION_DENIED logs.

The active expense and recovery copy move together with a group revision bump. Home and notification balance calculations only read active expenses. Restoring an entry retains its ID and timestamp. Recovery reads run separately when History opens.

## Live setup

Firebase CLI `login:list` reports no authorized accounts. Live Firestore rules have **not** been published. Publish the complete `dist/Firebase-rules-COMPLETE.txt` in the Firestore Rules editor before using delete/restore. Upgrade all group members to 1.4.0; older permanent-delete calls are rejected by the new rules. Existing pre-update deletions cannot be recovered.

After publishing, verify on two phones: add an expense, delete it, observe both balances change, Undo, then delete again and restore through Recently deleted. Repeat with an unauthorized group member and verify restoration is unavailable. Local tests do not verify production authentication, mail delivery or physical-device behavior.
