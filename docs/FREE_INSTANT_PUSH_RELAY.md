# ParkMate free instant push relay (Google Apps Script)

This relay is an optional event-driven fast path. GitHub Actions polling remains the recovery path. It does not deploy Firebase Cloud Functions and does not require Firebase Blaze billing.

## Security model
- The browser sends only an event kind, a Firestore document path, and its Firebase ID token.
- The relay validates the Firebase identity with Identity Toolkit, independently reads the Firestore document, checks the sender/owner/admin identity and derives recipients server-side.
- FCM credentials and the service-account private key stay in Apps Script Script Properties; never add them to GitHub, Vite variables, or the Android app.
- The endpoint cannot accept an arbitrary recipient or FCM token.
- Public report events require the authenticated anonymous reporter UID to be saved in the report document.

## One-time Google Apps Script setup
1. Create a standalone project at https://script.google.com/ and add the contents of `scripts/google-apps-script/Code.gs`.
2. In **Project Settings → Script Properties**, add:
   - `PARKMATE_SERVICE_ACCOUNT_JSON`: the complete JSON key for a dedicated service account in the `parkmate-qr` Google Cloud project. Grant only the Firestore data access and Firebase Cloud Messaging permissions required to read ParkMate documents and send messages. Keep this value private.
   - `FIREBASE_WEB_API_KEY`: the existing Firebase Web API key for `parkmate-qr` (this is a project identifier, not a private credential).
3. Run `testParkMateRelaySetup` in the editor and approve Google permissions.
4. Deploy → New deployment → Web app. Execute as **Me**. Set access to **Anyone** (Firebase ID-token validation is performed inside the relay). Copy the Web App URL.
5. Configure the GitHub Actions/Vite build variable `VITE_PARKMATE_EVENT_RELAY_URL` with that URL, then rebuild/deploy the website. Do not paste service-account JSON into GitHub.
6. Keep the existing scheduled GitHub Actions worker enabled. It remains the fallback if the Apps Script relay is temporarily unavailable.

## Limitations
Apps Script is free within Google account quotas but is not a guaranteed real-time delivery service. Cold starts, quotas, token delivery and Android force-stop behavior can delay/prevent notifications. A force-stopped Android app may not receive FCM until it is opened again. Do not promise instant delivery as an SLA.
