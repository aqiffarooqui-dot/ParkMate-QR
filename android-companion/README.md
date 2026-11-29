# ParkMate Companion (Android)

Native Android companion for Phase 4. It signs in with the same Firebase Email/Password account as ParkMate QR, lets the owner select a vehicle and an already-paired car Bluetooth device, then listens for that device's disconnect while its foreground service is running. On disconnect it requests a fresh GPS location and writes it to the existing private path:

`users/{uid}/vehicles/{vehicleId}/parkingHistory/{locationId}`

The existing Firestore rules allow only the signed-in owner to read/create these entries. The public QR page does not read this collection.

## One-time Firebase setup

1. Open Firebase Console → Project settings → Your apps → Add app → Android.
2. Android package name: `com.parkmate.companion`.
3. Download `google-services.json`.
4. Base64-encode the file (do not commit the JSON):
   - Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("google-services.json"))`
   - macOS/Linux: `base64 -i google-services.json | tr -d '\n'`
5. In GitHub → ParkMate-QR → Settings → Secrets and variables → Actions, add repository secret:
   `GOOGLE_SERVICES_JSON_BASE64` with the encoded value.
6. Open Actions → Build ParkMate Android Companion → Run workflow. Download the `ParkMate-Companion-debug` artifact.

## Device requirements and limitations

- Android 8.0+; Bluetooth must be paired in Android Settings first.
- Grant Nearby devices/Bluetooth, precise location and notifications permissions.
- Start monitoring while the app is visible. Keep the ongoing notification enabled.
- Android may stop background work under aggressive battery restrictions; add ParkMate Companion to the phone's unrestricted battery list if disconnect events are missed.
- This initial build monitors one selected paired device and saves GPS only on disconnect. It does not run continuous tracking.
- Sign-in currently uses Firebase Email/Password, matching the ParkMate web app. Google sign-in is not included in this companion prototype.
