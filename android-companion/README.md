# ParkMate Companion (Android)

Native Android companion for Phase 4. It signs in with the same Firebase Email/Password account as ParkMate QR, lets the owner select a vehicle and an already-paired car Bluetooth device, then arms a foreground service that listens for the selected device's Bluetooth connect and disconnect transitions. After the selected car connects, its disconnect triggers a fresh GPS location request and writes it to the existing private path:

`users/{uid}/vehicles/{vehicleId}/parkingHistory/{locationId}`

The existing Firestore rules allow only the signed-in owner to read/create these entries. The public QR page does not read this collection.

## One-time Firebase setup

1. Open Firebase Console → Project settings → Your apps → Add app → Android.
2. Android package name: `com.parkmate.companion`.
3. Download `google-services.json`.
4. In GitHub → ParkMate-QR → Settings → Secrets and variables → Actions, create a repository secret named `GOOGLE_SERVICES_JSON`.
5. Open the downloaded `google-services.json` file in a text viewer and paste its complete JSON content as the secret value. Do not commit this file to the repository or paste it into chat.
6. Open Actions → Build ParkMate Android Companion → Run workflow. Download the `ParkMate-Companion-debug` artifact.

**Important:** A workflow run that started before the secret was saved cannot use the newly added secret. Run the Android workflow again after saving it.

The workflow also supports the older `GOOGLE_SERVICES_JSON_BASE64` secret if you already created it.

## Device requirements and limitations

- Android 8.0+; Bluetooth must be paired in Android Settings first.
- Grant Nearby devices/Bluetooth, precise location and notifications permissions.
- One-time setup: select the vehicle and paired car Bluetooth, then tap **Enable automatic parking** while the app is visible. This arms the foreground service; after the selected car connects, ParkMate marks the session active and saves GPS when that same car disconnects. Keep the ongoing notification enabled.
- Android may stop background work under aggressive battery restrictions; add ParkMate Companion to the phone's unrestricted battery list if disconnect events are missed.
- This build monitors one selected paired device. It ignores a disconnect until it has observed that device connect during the armed session, then saves GPS on disconnect. It does not run continuous tracking.
- Sign-in currently uses Firebase Email/Password, matching the ParkMate web app. Google sign-in is not included in this companion prototype.
