# ParkMate QR

**ParkMate QR** is a privacy-first parking and vehicle companion. It helps vehicle owners share a controlled parking contact page through a QR sticker, receive visitor messages or parking reports, and manage vehicle-related tools from the web dashboard and native Android companion.

> **Release channel: Beta / Early Access.** ParkMate is actively being developed. Features and availability can vary by device, Android version, permissions, account configuration and network conditions. Do not rely on beta notifications or guidance for emergencies or safety-critical decisions.

## Product links

- Web app: https://parkmate-qr.web.app
- Android releases: https://github.com/aqiffarooqui-dot/ParkMate-QR/releases
- Source and issue tracking: https://github.com/aqiffarooqui-dot/ParkMate-QR

## Feature availability

| Area | Current status | What it does |
|---|---|---|
| Account and garage | Available in beta | Firebase account, vehicle add/edit and vehicle selection |
| Vehicle QR | Available in beta | Public QR page with owner-controlled contact actions and printable/shareable sticker |
| Visitor interactions | Available in beta | Visitor chat, parking alerts and abuse reports |
| Owner inbox | Available in beta | Review visitor conversations, reply and manage notifications |
| Privacy | Implemented; keep validating | Public QR projection is separated from private vehicle and parking-history records |
| Parking history | Available in beta | Owner-only saved parking locations |
| Android companion | Beta | Native Android app for account, vehicle and parking companion features |
| Bluetooth parking automation | Device-dependent beta | Paired-device connection/disconnection can trigger a parking-location save |
| Push notification relay | Beta validation | Free Apps Script + Firebase Cloud Messaging relay for supported visitor and owner events |
| AI Vehicle Guardian | Optional beta | On-device AI experience; model download is optional and requires compatible device resources |
| Road safety and vehicle care | Available in beta | Road-safety guidance, vehicle records and reminders |
| Membership and premium controls | Beta | Feature access and membership screens; availability depends on account configuration |

“Available in beta” means the feature is present in the current codebase; it does not imply every device/network scenario has passed production-level validation.

## Important limitations users should know

- **Notifications:** delivery depends on internet access, FCM/device configuration, notification permission and Android background restrictions. Email notifications are still being validated. Do not treat a missing notification as proof that no visitor event occurred.
- **Bluetooth automation:** users must pair the vehicle's Bluetooth device in Android Settings, grant required Bluetooth/location/notification permissions and manually enable monitoring. Some car head units and Android battery managers behave differently.
- **Location:** ParkMate does not continuously track the vehicle. Location is requested for supported parking events and stored in the owner's private vehicle history. GPS/network availability affects accuracy.
- **AI:** local AI is optional, may require a separate model download and device storage/RAM, and can be unavailable on unsupported devices.
- **Beta quality:** crashes, incomplete screens, changed behaviour and temporary service interruptions are possible. Please submit reproducible details through **Settings → Feedback & Bug Reports**.
- **Privacy:** never share passwords, OTPs, payment credentials or private location screenshots in feedback reports.

## User-facing app details

The app Settings screen shows the beta channel, feature availability, important requirements, version/build information, developer attribution, update controls and a feedback route. OTA updates are optional: users choose whether to download an update now or later. No mandatory update is intended for beta builds.

## Android requirements

- Native Android application: `com.parkmate.companion`
- Minimum Android version: Android 8.0 (API 26)
- Internet connection for account sync, visitor events and push notifications
- Bluetooth/location/notification permissions only for the relevant companion features
- Google and email/password sign-in availability depends on Firebase provider configuration

## Privacy and Firestore model

- Private vehicles: `users/{uid}/vehicles/{vehicleId}`
- Private parking history: `users/{uid}/vehicles/{vehicleId}/parkingHistory/{locationId}`
- Public QR projection: `publicVehicles/{randomToken}`
- Visitor parking alerts: `publicVehicles/{randomToken}/reports/{reportId}`
- Abuse reports: `publicAbuseReports/{reportId}`
- Admin authorization: `adminUsers/{uid}` with `active == true`

Public QR records must not expose owner UID, email, GPS history or private notes. Firestore rules are deployed from this repository and must be reviewed whenever the data model changes.

## Free infrastructure policy

ParkMate beta uses Firebase services within the project's currently available free allowances and a Google Apps Script / Firebase Cloud Messaging relay. No paid Cloud Functions, paid VM, Firebase Blaze upgrade or other paid infrastructure should be enabled without explicit project-owner approval. Free-tier quotas and provider policies still apply.

## Development and release process

- Main branch: `main`
- Web validation/deployment: GitHub Actions
- Android beta release: GitHub Actions workflow **Publish ParkMate OTA Release**
- Android release builds are signed and published as GitHub Releases when the required repository secrets are configured.
- Hosting `version.json` advertises the current version, release channel, release notes, APK URL and SHA-256 checksum.
- Beta version names use a `-beta.N` suffix and are published as GitHub pre-releases.
- Never mark a feature stable solely because CI passed; verify it on supported devices and complete end-to-end tests first.

## Developer

**ParkMate Team**  
Project repository: https://github.com/aqiffarooqui-dot/ParkMate-QR

## Reporting a problem

In the signed-in app, open **Settings → Feedback & Bug Reports**. Include the steps to reproduce, expected result, actual result, app version and device/Android version. Do not include credentials or OTPs.
