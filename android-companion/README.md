# ParkMate Companion — Android Beta

ParkMate Companion is the native Android companion for ParkMate QR. This is an **early-access beta**, not a production-stability guarantee.

## What is included

- Firebase account sign-in (email/password and Google, subject to Firebase provider/OAuth configuration).
- Vehicle list and selected-vehicle context.
- QR-related owner workflows and visitor inbox/notification surfaces supported by the app.
- Parking history and Bluetooth-based automatic parking capture.
- Push notification handling through Firebase Cloud Messaging and the ParkMate event relay.
- Themes, profile options, vehicle care, road-safety guidance, optional local AI, membership screens and beta feedback reporting.
- Manual OTA update checks. The user chooses whether to download an update now or later.

## Requirements and limitations

- Android 8.0 (API 26) or later.
- Internet access for Firebase account, Firestore sync and push delivery.
- Bluetooth automation requires the car/head-unit device to be paired in Android Settings, relevant Bluetooth/location permissions, notification permission and explicit user activation of monitoring.
- Android battery optimisation, vendor background limits, connectivity and FCM delivery conditions can affect notification or Bluetooth event timing.
- Location is requested for supported parking events; ParkMate is not intended to continuously track a vehicle.
- Local AI is optional and requires a compatible device and a separately downloaded model. It may consume significant storage and memory.
- Email notifications remain under validation. A beta notification should never be treated as an emergency channel.
- Vehicle Bluetooth implementations differ; validate automatic parking with the actual vehicle and phone.
- Beta builds can contain bugs, incomplete functionality or unexpected behaviour.

## Beta support

Open **Settings → Feedback & Bug Reports** to submit a bug, crash, login issue, notification issue, QR/parking issue, performance report or suggestion. Reports are routed to the authorised ParkMate Admin Center.

Do not include passwords, OTPs, payment credentials or other sensitive information in a report.

## Build configuration

- Package: `com.parkmate.companion`
- Min SDK: 26
- Compile SDK: 35
- Java/Kotlin target: 17
- Firebase Android configuration is injected by GitHub Actions from repository secrets; do not commit `google-services.json`, service-account credentials or signing keys.
- Release signing credentials remain in GitHub Actions secrets and outside the repository.

## Developer

**ParkMate Team**  
Repository: https://github.com/aqiffarooqui-dot/ParkMate-QR
