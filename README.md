# ParkMate

ParkMate is a privacy-first vehicle QR and parking companion project. It contains:
- A responsive web dashboard for vehicle management and QR stickers
- Public QR pages with owner-controlled contact actions and parking alerts
- Owner-only parking location history
- An Android companion that saves a parking location when a selected paired Bluetooth device disconnects

## Live web app

https://parkmate-qr.web.app

## Web app features

- Firebase email/password authentication
- Add, edit and delete vehicle records
- Random 32-character public QR tokens; owners can disable or regenerate them
- QR visitor page shows only public vehicle details
- Optional Call, SMS and WhatsApp actions, each controlled by owner settings and off by default
- Visitor parking alerts and abuse reports
- Admin-only abuse report review for provisioned admin accounts
- Owner-only GPS parking history with map links
- Windshield-sized 3.5 × 3.5 inch QR sticker preview, print, share and PNG download

## Android Companion

Source: `android-companion/`

Package: `com.parkmate.companion`

Current capabilities:
- Sign in with the same Firebase email/password account used by the web app
- Load vehicles belonging to the signed-in account
- Select a vehicle and an already-paired Bluetooth device
- Start a foreground monitoring service
- On disconnect of the selected Bluetooth device, request a current location and save latitude, longitude, accuracy and timestamp to that vehicle's private `parkingHistory` collection
- Stop monitoring or sign out; sign-out also stops the service
- No continuous GPS tracking; location is requested only after the selected Bluetooth disconnect event

Important limitations:
- The user must pair the car Bluetooth device in Android Settings first.
- The user must grant Bluetooth, location and notification permissions and manually start monitoring.
- Android battery management and device manufacturers may stop background services; users may need to allow unrestricted battery usage for ParkMate Companion.
- Location requires an available GPS/network fix and internet connectivity to sync.
- The companion currently supports email/password authentication, not Google Sign-In.
- The Bluetooth trigger is based on Android's paired-device ACL disconnect broadcast. Vehicle/head-unit behavior varies; validate with the actual car.
- This repository's CI currently produces an installable **debug APK**, not a Play Store production-signed release. A production release requires a persistent signing key and Play Integrity/App Check configuration.

## Firebase setup

### Web
Required GitHub Actions secrets:
- `VITE_FIREBASE_API_KEY`
- `VITE_FIREBASE_AUTH_DOMAIN`
- `VITE_FIREBASE_PROJECT_ID`
- `VITE_FIREBASE_APP_ID`
- `FIREBASE_SERVICE_ACCOUNT`
- `FIREBASE_PROJECT_ID`

Optional web config:
- `VITE_FIREBASE_STORAGE_BUCKET`
- `VITE_FIREBASE_MESSAGING_SENDER_ID`

### Android
1. Register an Android app in the same Firebase project with package name `com.parkmate.companion`.
2. Enable Email/Password authentication in Firebase Authentication.
3. Download that Android app's `google-services.json`.
4. Add it to GitHub Actions as repository secret `GOOGLE_SERVICES_JSON` (raw JSON) or `GOOGLE_SERVICES_JSON_BASE64` (base64-encoded JSON).
5. The Android workflow builds the debug APK on pushes to `android-companion/**` or the Android workflow file.

Never commit Firebase service-account credentials or signing keys. The Android `google-services.json` is injected by CI from a GitHub secret.

## Firestore data model and privacy

- Private vehicles: `users/{uid}/vehicles/{vehicleId}`
- Private parking history: `users/{uid}/vehicles/{vehicleId}/parkingHistory/{locationId}`
- Public QR projection: `publicVehicles/{randomToken}`
- Visitor parking alerts: `publicVehicles/{randomToken}/reports/{reportId}`
- Abuse reports: `publicAbuseReports/{reportId}`
- Admin authorization: `adminUsers/{uid}` with `active == true`, provisioned manually by a trusted project administrator

Firestore rules enforce owner-only vehicle and location-history access, public token-only QR reads, constrained visitor report creation, and admin-only abuse report reads. Public QR documents must never contain owner UID, email, GPS history or private notes.

## Release and verification checklist

Before public production release:
- Test QR disable and re-enable, QR regeneration and old-token invalidation
- Test owner isolation with two separate accounts
- Verify public pages reveal only intended vehicle/contact fields
- Verify visitors cannot read parking history or abuse report records
- Test Bluetooth disconnect capture with the actual car and Android versions in use
- Test permission denial, location unavailable, offline sync, sign-out and service stop
- Configure a persistent release signing key; keep it outside the repository
- Configure Firebase App Check providers and enforce only after all clients have valid tokens
- Build and verify a signed release APK/AAB; run Play Console pre-launch checks if publishing

## Stack

Web: React, TypeScript, Vite, Firebase Authentication, Cloud Firestore, Firebase Hosting.

Android: Kotlin, Jetpack Compose, Firebase Authentication, Cloud Firestore, Google Play Services Location, Android Bluetooth and foreground services.
