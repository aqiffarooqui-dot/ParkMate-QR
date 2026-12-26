# ParkMate Android release signing fingerprints

- Firebase project: `parkmate-qr`
- Android package: `com.parkmate.companion`
- Keystore: production release signing keystore
- Verified: 2026-12-26

| Hash | Fingerprint |
|---|---|
| SHA-1 | `46:D0:E9:34:D4:0F:A3:EE:96:B0:6A:41:08:A9:FF:61:BA:8A:73:1C` |
| SHA-256 | `D2:DD:06:10:D5:65:92:9C:B9:42:80:A0:AA:11:C3:20:B8:E2:19:AE:68:38:C3:5D:D9:E0:63:96:16:6F:4E:9C` |

The SHA-1 matches the Android OAuth certificate hash currently present in
`android-companion/app/google-services.json`. Certificate fingerprints are
identifiers, not private signing keys. Never commit the keystore or passwords.
