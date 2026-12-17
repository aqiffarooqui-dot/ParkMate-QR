# ParkMate QR — Native iOS

This folder contains the separate SwiftUI iOS client. It does not replace or modify the React web app or Android companion.

## Current foundation
- Native SwiftUI application target generated from `project.yml`
- iOS 17 deployment target
- Initial Garage / QR / Parking / Account navigation shell
- Shared visual foundation for a clean, premium iOS interface

## Existing backend contract to preserve
The current web app uses Firebase Authentication and Cloud Firestore. The iOS client must use the same Firebase project and signed-in user identity.

Important existing paths:
- Vehicles: `users/{uid}/vehicles/{vehicleId}`
- Private parking history: `users/{uid}/vehicles/{vehicleId}/parkingHistory/{locationId}`
- Public QR projection: `publicVehicles/{randomToken}`
- Visitor chats: `publicVehicles/{token}/chats/{threadId}`
- Visitor messages: `publicVehicles/{token}/chats/{threadId}/messages/{messageId}`
- Visitor reports: `publicVehicles/{token}/reports/{reportId}`

Never expose owner UID, email, GPS history or private notes on public QR pages.

## Build locally on a Mac or in cloud CI
Install XcodeGen, then run:
```sh
cd ios
xcodegen generate
xcodebuild -project ParkMateQR.xcodeproj -scheme ParkMateQR -sdk iphonesimulator -configuration Debug CODE_SIGNING_ALLOWED=NO build
```

The first CI build validates the SwiftUI project structure. Firebase SDK integration, authentication, live Firestore data, push notifications, Bluetooth/location capabilities and TestFlight signing are subsequent phases.

## Current status
This is a starter UI scaffold, not a feature-complete iOS release. No Firebase credentials or Apple signing secrets belong in this repository.
