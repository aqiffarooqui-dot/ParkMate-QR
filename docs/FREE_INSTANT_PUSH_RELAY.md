# ParkMate free instant push relay (Google Apps Script)

This relay is an optional event-driven fast path. GitHub Actions polling remains the recovery path. It does not deploy Firebase Cloud Functions and does not require Firebase Blaze billing.

## Security model
- The browser sends only an event kind, a Firestore document path, and its Firebase ID token.
- The relay validates the Firebase identity with Identity Toolkit, independently reads the Firestore document, checks the sender/owner/admin identity and derives recipients server-side.
- The relay uses the OAuth token of the Google account that deploys the Apps Script web app. No service-account key or long-lived private credential is stored in the project, browser, or repository.
- The endpoint cannot accept an arbitrary recipient or FCM token.
- Public report events require the authenticated anonymous reporter UID to be saved in the report document.

## One-time Google Apps Script setup
1. Create a standalone project at https://script.google.com/. Add `scripts/google-apps-script/Code.gs` as the script source, then enable **Show `appsscript.json` manifest file in editor** in Project Settings and paste the repository's `scripts/google-apps-script/appsscript.json` contents into it.
2. In **Project Settings → Script Properties**, add only:
   - `FIREBASE_WEB_API_KEY`: the existing Firebase Web API key for `parkmate-qr` (it is a public project configuration value, not a private credential).
3. Make sure the Google account that owns the Apps Script project has the Google Cloud IAM roles **Cloud Datastore User** and **Firebase Cloud Messaging API Admin** on the `parkmate-qr` project. The script uses the owner's OAuth token; no service-account JSON or private key is needed.
4. In the Apps Script editor, select `testParkMateRelaySetup` from the function dropdown and click **Run**. Approve the requested Google permissions. The test checks the Firebase Web API key, owner OAuth token, Firestore read permission, and FCM API authorization. Its FCM request uses `validate_only=true`, so it does **not** send a notification. A successful run logs a JSON result with `ok: true`.
5. Deploy → New deployment → Web app. Execute as **Me**. Set access to **Anyone** (Firebase ID-token validation is performed inside the relay). Copy the Web App URL.
6. Configure the GitHub repository Actions variable `VITE_PARKMATE_EVENT_RELAY_URL` with that URL, then rebuild/deploy the website. The endpoint URL is public configuration; do not add private credentials to GitHub. The Apps Script project needs only the `FIREBASE_WEB_API_KEY` Script Property; do not create or paste service-account JSON/private keys.
7. Keep the existing scheduled GitHub Actions worker enabled. It remains the fallback if the Apps Script relay is temporarily unavailable.

## Admin messaging push events
- `ADMIN_DIRECT_MESSAGE` is accepted only for `adminDirectMessages/{recipientUid}/messages/{messageId}` and only when the caller is an active admin who matches the document `senderUid`. FCM tokens are loaded from the target user's private device collection.
- `ADMIN_BROADCAST` is accepted only for `adminBroadcasts/{broadcastId}` and only when the caller is an active admin who matches `senderUid`. Device tokens are enumerated server-side from user device collections; the browser cannot supply recipient UIDs or tokens.
- Both events are delivered as normal ParkMate message notifications, not urgent full-screen vehicle alarms. Tapping opens the app Inbox. The Admin Center UI still needs the new Firestore rules to be deployed before these messages can be written/read successfully.

## Limitations
Apps Script is free within Google account quotas but is not a guaranteed real-time delivery service. Cold starts, quotas, token delivery and Android force-stop behavior can delay/prevent notifications. A force-stopped Android app may not receive FCM until it is opened again. Do not promise instant delivery as an SLA.


## Automated relay updates (one-time setup)
The repository includes `.github/workflows/deploy-apps-script-relay.yml`. Once configured, every change to this Apps Script source on `main` pushes the source and updates the existing Web App deployment automatically. It avoids creating a new deployment URL on every release.

Configure these once in GitHub → Settings → Secrets and variables → Actions:
- Repository secret `CLASPRC_JSON`: the authorized clasp credentials file contents (`~/.clasprc.json`) for the Google account that owns the Apps Script project. Treat this as a password; never commit it or paste it into chat.
- Repository variable `PARKMATE_APPS_SCRIPT_ID`: the Apps Script project Script ID from Project Settings.
- Repository variable `PARKMATE_APPS_SCRIPT_DEPLOYMENT_ID`: the deployment ID of the existing Web App deployment (from Manage deployments; not the Web App URL).

The workflow validates the relay source, runs `clasp push`, and updates that existing deployment ID. The first setup still requires the project owner to authorize clasp once and add these three values. If these are absent, the workflow fails visibly rather than silently leaving the live relay stale.
