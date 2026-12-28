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
4. Run `testParkMateRelaySetup` in the editor and approve the requested Google permissions.
5. Deploy → New deployment → Web app. Execute as **Me**. Set access to **Anyone** (Firebase ID-token validation is performed inside the relay). Copy the Web App URL.
6. Configure the GitHub Actions/Vite build variable `VITE_PARKMATE_EVENT_RELAY_URL` with that URL, then rebuild/deploy the website. The endpoint URL is public configuration; do not add private credentials to GitHub.
7. Keep the existing scheduled GitHub Actions worker enabled. It remains the fallback if the Apps Script relay is temporarily unavailable.

## Limitations
Apps Script is free within Google account quotas but is not a guaranteed real-time delivery service. Cold starts, quotas, token delivery and Android force-stop behavior can delay/prevent notifications. A force-stopped Android app may not receive FCM until it is opened again. Do not promise instant delivery as an SLA.
