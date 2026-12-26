# Loading feedback update 1.2.1

## Behavior

- Foreground requests immediately show a native animated spinner and an operation-specific message for account creation, sign-in, verification/reset emails, groups, invitations, expense saves/deletes, payments and manual refresh.
- Action and navigation buttons are disabled and dimmed while a foreground operation is pending. Duplicate submissions are ignored while the progress dialog is visible.
- After eight seconds, the dialog explains that the request is taking longer than usual. It uses an indeterminate animation rather than an invented completion percentage.
- Mutation-to-refresh chains keep loading feedback visible until the updated state is available. Errors dismiss the spinner before displaying the error and re-enable controls.
- Background synchronization shows a small animated progress bar without blocking navigation. A user action tapped during background synchronization is acknowledged immediately and queued once instead of being dropped.
- Loading windows and timers are removed when the activity stops or is destroyed. An ongoing foreground request can restore its loading dialog on return, and errors that arrive while the activity is stopped are displayed on return.
- The indicator is visual feedback for asynchronous Firebase work; no artificial request delays or Firebase configuration changes were added.

## Checks and limits

Debug/release builds, the eight existing JVM tests, and Android lint pass. Lint reports zero errors and a newer-version warning for the pinned Firebase BoM. Release signatures are verified with Android apksigner; minSdk remains 24 (Android 7.0).

The update is signed with the existing release key and version code 4. It can be installed over the existing signed release. The prepared Firebase Hosting download is updated to the same APK; publishing it remains a separate Hosting deployment.

No new tests were added solely to mirror this reversible UI change. Phone/emulator animation and interaction checks were not executed on this host; lifecycle, callback cleanup, duplicate handling and background/foreground transitions were reviewed in code. Existing financial/invitation tests check regressions in the surrounding app logic.
