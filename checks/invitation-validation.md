# Invitation update 1.2.0

## Changes

- The invitation email is filled with recipient, subject, full message, app-opening route, and a 32-character invitation code. Subject/body are encoded in the mailto URI and supplied as Android extras for email-client compatibility.
- The sender still reviews the draft and taps Send. The app does not send mail in the background or claim delivery.
- Custom invitation links are registered in the manifest. Firebase Hosting HTTPS links use Android App Links with an association generated from the actual release signing certificate.
- Incoming links survive sign-in and email verification, open Friends, and highlight the corresponding invitation. They never accept membership automatically. Firestore still enforces the invited email.
- Friends includes paste-link/code and copy-code actions. Unrelated hosts, malformed IDs, userinfo, unsupported schemes, and unexpected query/fragment data are rejected by the app's parser.
- The app checks the fixed Hosting readiness endpoint before including public web links in an email. Before deployment it includes an app link and copyable code, with no broken public download URL.
- The static page and signed APK download are staged under firebase/public. The page exposes no private group data and does not query Firestore.

## Checks

- Debug and release compilation and Android lint pass. Lint reports zero errors; the pinned Firebase BoM has a newer-version warning.
- Eight JVM tests pass: four existing financial calculation tests and four invitation parsing/email-content tests.
- Three Node tests pass for valid/invalid landing-page paths, code copying, and Hosting configuration.
- The signed APK is verified with apksigner. Staging verifies its signing certificate and generates assetlinks.json, copies the APK download, and creates the readiness configuration.
- Firestore rules are unchanged from the nine passing privacy/accounting tests for 1.1.0. No rules republish is required for this update.

## Remaining setup and verification

Firebase CLI has no signed-in account in this workspace, so Hosting is prepared but not deployed. firebase/INVITATIONS.md provides the two commands to sign in and deploy. No live invitation emails were sent, and no Google account or app-user credentials were created during this work.

The email UI, Android link dispatch and public Hosting deployment have not been exercised on a physical phone here. Some email apps do not link custom schemes; the code fallback works independently of auto-linking. Publishing Hosting enables the normal HTTPS join/download links. Android may first open the web page until its app-link association is verified; the page's explicit Open invitation button is also provided.
