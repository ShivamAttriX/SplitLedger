# Email invitations and join links

Install **dist/SplitLedger-1.5.0.apk**. The new version fills the recipient, subject and full email message using both the mailto URI and Android extras for email-client compatibility. You still tap **Send** in your email app.

## Send an invitation

1. Open a group and tap **Invite someone by email**.
2. Enter your friend's email and tap **Create invitation & open email**.
3. Your email app opens a complete draft. Review it and tap **Send**.

The invitation is stored privately in Firebase before the draft opens. Closing the email without sending does not send a message. You can open the draft again from **Friends → Invitations you created → Share invitation again**. If there is no email app, the Android share sheet opens; if sharing is unavailable, the message is copied to your clipboard.

Every message includes an invitation code and an app-opening link. Your friend installs the updated APK, signs in or creates an account with the invited email, verifies it, and accepts the invitation. **Friends → Paste invitation link or code** can open a copied code. Clicking a link never accepts a group invitation automatically.

## Activate normal web links and APK downloads

The Firebase Hosting page is prepared locally, with the signed APK download and the Android link-association file. It has not been published because Firebase CLI is not signed in to an administrator account here. No new database rules are needed for this update.

In PowerShell, run:

```powershell
cd "D:\Vibe Coding\SplitApp\firebase"
npx.cmd firebase login
npm.cmd run deploy:hosting
```

Sign in to the Google account that owns **splitledger-35b74**. The deployment command creates the project's Hosting site if necessary, then publishes the prepared page, app association, and APK download. It deploys only Hosting, leaving the database rules as published. See [Firebase Hosting instructions](https://firebase.google.com/docs/hosting/quickstart).

After deployment, invitation emails automatically use normal links:

```text
https://splitledger-35b74.web.app/invite/INVITATION_CODE
```

The app checks whether its invitation page has been published before putting web links in a draft. Until then, messages use the invitation code and a `splitledger://invite/...` app link. Some email apps do not make custom-scheme links clickable; the copy/paste code always remains available. Share the APK manually during this initial setup.

With Hosting live, friends who have the app can open the group invitation directly. Others see a page with **Download Android app**, **Open invitation in SplitLedger**, and a copyable code. If Android has not verified the app association yet, the page's **Open invitation** button still opens the app. The page does not display private group names, email addresses, expenses, or account information.

## Updating the hosted APK later

After building and signing a new release, set JAVA_HOME and ANDROID_HOME and run `firebase/prepare-hosting.ps1`. This copies the signed APK into the public download directory, generates the link-association fingerprint from its signing certificate, and writes the readiness configuration. Then deploy Hosting again. Keep the existing release signing key so installed apps can update.

No automatic outbound invitation mail is configured. Firebase sends account verification and password-reset mail; invitation messages are sent through your own email app. This setup does not require a custom mail server or a Cloud Function.
