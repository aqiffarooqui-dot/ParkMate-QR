# ParkMate iOS Companion

Native SwiftUI companion app for iPhone. This is the initial foundation branch, not a feature-complete iOS release.

## Baseline
Target feature parity with the live Android beta `1.2.10-beta.4`, while reusing the existing Firebase project and Firestore data model where compatible.

## Current implementation
- SwiftUI app shell and Tesla-inspired red-accent visual foundation
- Firebase initialization when the iOS Firebase configuration file is present
- Email/password sign-in and account creation through Firebase Authentication
- Auth-state observation and sign-out
- Explicit setup message when the Firebase iOS configuration is missing

## Required Firebase setup
1. In Firebase Console, open project `parkmate-qr`.
2. Add an iOS app with bundle ID `com.parkmate.companion.ios`.
3. Download `GoogleService-Info.plist`.
4. Add the plist to the Xcode project/app target. Do not commit service-account credentials or private signing material.
5. Confirm Email/Password is enabled in Firebase Authentication.

The iOS app is not connected to production data until this configuration is supplied and the Firestore integration is implemented and tested.

## Parity roadmap
- Garage: list/add/edit/delete vehicles with owner-only Firestore access
- Permanent QR and QR Studio: render/share/print vehicle QR stickers and custom text
- Public visitor QR flow, parking alerts and owner chat
- Feedback & Bug Reports and Admin Center inbox
- Notifications and background delivery using APNs/FCM
- AI Guardian, local AI capability assessment, Road Safety, trusted contacts, vehicle care and expense tracking
- Subscription entitlement display and Tesla Day/Night theme parity
- Accessibility, privacy, security-rule and multi-account tests

## Build
Requires macOS with Xcode and XcodeGen:
```sh
brew install xcodegen
cd ios-companion
xcodegen generate
xcodebuild -project ParkMate.xcodeproj -scheme ParkMate -sdk iphonesimulator -configuration Debug CODE_SIGNING_ALLOWED=NO build
```

A TestFlight release additionally requires Apple Developer Program access, an App Store Connect app record, signing credentials and an APNs configuration. None of those credentials belong in this repository.
