# ParkMate QR

A privacy-first vehicle QR and parking contact web app.

## Phase 1
- Email/password registration and login with Firebase Authentication
- Owner dashboard
- Add, edit and delete vehicle records in Cloud Firestore
- Responsive mobile-first interface
- Firestore rules restrict vehicle data to its authenticated owner

Public QR pages, masked contact relay, parking reports, location history and Bluetooth automation are intentionally not enabled in Phase 1.

## Stack
React, TypeScript, Vite, Firebase Authentication, Cloud Firestore and Firebase Hosting.

## Setup
1. Create a Firebase project at https://console.firebase.google.com/
2. Enable **Authentication → Email/Password**.
3. Create a Cloud Firestore database.
4. Add a Firebase Web App and copy its config.
5. In the repository, create these GitHub Actions secrets:
   - `VITE_FIREBASE_API_KEY`
   - `VITE_FIREBASE_AUTH_DOMAIN`
   - `VITE_FIREBASE_PROJECT_ID`
   - `VITE_FIREBASE_STORAGE_BUCKET`
   - `VITE_FIREBASE_MESSAGING_SENDER_ID`
   - `VITE_FIREBASE_APP_ID`
   - `FIREBASE_SERVICE_ACCOUNT` (Firebase service-account JSON)
   - `FIREBASE_PROJECT_ID` (Firebase project ID)
6. In Firebase Console → Hosting, initialize Firebase Hosting for the same project.
7. Replace `.firebaserc.example` with `.firebaserc` and set your Firebase project ID if deploying locally.
8. Push to `main`; the GitHub Actions workflow builds and deploys the site and Firestore rules.

## Local development
```bash
npm install
cp .env.example .env
# Fill .env with your Firebase Web App config
npm run dev
```

Never put service-account JSON in the frontend or commit secrets. The Firebase web config is public by design; access control is enforced by Authentication and Firestore rules.

## Data model
Vehicle documents are stored at `users/{uid}/vehicles/{vehicleId}`. Each record is readable and writable only by its owner.

## Phase roadmap
- Phase 1: authentication and vehicle dashboard
- Phase 2: opaque QR tokens, public contact page and parking issue reports
- Phase 3: owner-only parking location capture and history
- Phase 4: Android companion for Bluetooth disconnect-triggered GPS capture
