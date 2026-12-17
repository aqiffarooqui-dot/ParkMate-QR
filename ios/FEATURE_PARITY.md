# ParkMate QR iOS feature parity tracker

The iOS client is a separate native SwiftUI application. It must use the same Firebase project, user IDs, Firestore paths and public QR tokens as the Android companion and web app. Do not replace the existing web or Android clients.

## Implemented in the current iOS branch
- Native SwiftUI app shell and tab navigation
- Firebase email/password sign-in, account creation and password reset
- Google Sign-In SDK integration
- User profile synchronization to `userProfiles/{uid}`
- Live Firestore Garage vehicle list
- Add, edit and delete vehicles
- Permanent 32-character QR token creation, QR preview and share link
- QR enable/disable and regenerate, with old public token invalidation
- Per-action visitor contact settings for call, SMS and WhatsApp
- Manual current-location save to the existing private `parkingHistory` path
- Parking history list, map handoff and delete

## Remaining Android parity work
- QR sticker designer, exact-size print/share and image export
- Visitor alert inbox and high-priority alert flow
- Owner chat inbox, live messages, reply and delete controls
- APNs/FCM push registration and notification routing
- Admin authorization, abuse reports, premium grants and admin alerts
- Premium plans, requests, entitlements and feature flags
- Vehicle care documents, service records and reminders
- Trusted contacts and vehicle security screens
- QR analytics
- Themes, preferences and automation settings
- Bluetooth-assisted parking automation, subject to iOS platform capabilities

## Platform differences that must be handled honestly
- iOS does not provide Android's general paired-classic-Bluetooth ACL connect/disconnect broadcasts to third-party apps. CoreBluetooth can monitor supported BLE peripherals, but most car head units use classic Bluetooth audio. Do not promise identical automatic car-disconnect detection on every iPhone/car. Provide reliable manual parking capture and evaluate supported BLE/CarPlay/location alternatives.
- iOS does not permit arbitrary Android-style full-screen activity launches for every push. Use standard notification banners/sounds; time-sensitive or critical alerts require the relevant Apple entitlement, user permission and App Review approval.
- Background execution and location updates are system-controlled; no continuous hidden tracking.
- The app requires an iOS Firebase app registration for bundle ID `com.parkmate.ios`, a `GoogleService-Info.plist`, Google OAuth URL scheme setup, Apple signing, APNs credentials and a TestFlight provisioning profile before device distribution.
- If selling digital premium features inside the iOS app, review Apple's current App Store payment rules before reusing the Android UPI flow.

## Build and release
GitHub Actions builds on a hosted macOS runner. Simulator builds do not require a personal Mac, but signing and TestFlight upload require Apple Developer credentials and App Store Connect setup. Keep all signing credentials and Firebase configuration in GitHub Actions secrets; never commit private keys.
