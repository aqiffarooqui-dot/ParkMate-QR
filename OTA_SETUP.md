# ParkMate OTA setup

ParkMate checks `https://parkmate-qr.web.app/version.json` when the Android app starts. If a newer compatible version exists, it downloads the APK, verifies its SHA-256 checksum, and opens Android's installer. Android always requires the user to approve the installation.

## One-time setup

### 1. Generate the permanent signing key using GitHub Codespaces (no Termux)

The repository includes a Codespaces environment with Java 17 and a key-generation script.

1. Open the repository on GitHub in your phone browser.
2. Select **Code → Codespaces → Create codespace on feature/ota-reliability-setup**.
3. Wait for the browser-based VS Code workspace to open.
4. Open **Terminal → New Terminal**.
5. Run:

   ```sh
   bash scripts/generate-android-signing-key.sh
   ```

6. Follow the prompts. Set a strong keystore password and key password. Keep both private and safe.
7. The script creates `parkmate-release.jks` and prints its Base64 value. Copy the complete Base64 output and keep a secure backup of the JKS file using the Codespaces file explorer download option.

**Cost warning:** Codespaces has usage quotas and can become billable if you exceed the included allowance. Before creating it, check GitHub **Settings → Billing and licensing → Usage** and ensure spending is disabled/limited to ₹0 or $0. If no free quota is available, stop rather than enabling paid usage.

Security rules:
- Use alias `parkmate-release`.
- Never regenerate or replace this keystore after the first signed release. Every future OTA APK must use the same key.
- Keep at least one secure offline backup of `parkmate-release.jks`. Anyone with this file and its passwords can sign app updates.
- Do not commit the JKS file or paste its Base64/passwords into chat.

### 2. Add Android signing secrets in GitHub

Open the repository in the phone browser:
**Settings → Secrets and variables → Actions → New repository secret**

Create these four secrets:

| Secret name | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Complete Base64 output from the script |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | `parkmate-release` |
| `ANDROID_KEY_PASSWORD` | Key password |

Do not paste any secret values into ChatGPT or commit them to Git.

### 3. Add Firebase Hosting deployment credential

Create or use a Google Cloud service account for Firebase project `parkmate-qr`. Grant it Firebase Hosting Admin access (and Service Usage Consumer if the project requires it). Create a JSON key and add its entire JSON content as this GitHub Actions repository secret:

- `FIREBASE_SERVICE_ACCOUNT`

Treat the downloaded JSON key as a password. Do not commit it or send it in chat. The project ID is already configured in the workflow; no project-ID secret is needed.

## Publishing a future OTA release

1. Merge the Android changes into `main`.
2. Open **Actions → Publish ParkMate OTA Release → Run workflow**.
3. Enter a new semantic version (for example `1.0.1`) and a version code greater than the current `public/version.json` value.
4. The workflow builds and verifies the APK signature, publishes `ParkMate-Companion.apk` to a GitHub Release, generates the manifest with the real SHA-256, and deploys `version.json` to Firebase Hosting.
5. Open the app on the phone. It checks for the update, downloads it, verifies the checksum, and asks Android to install it.

## Important first-install note

The currently installed debug APK is signed with Android's debug key. The first permanent release APK will use the new private release key, so Android cannot install it as an in-place update over the debug APK. A one-time uninstall of the debug build and fresh install of the first release APK is required. Firebase account/vehicle data stored in the cloud is not deleted by uninstalling, but local-only app settings may be lost. After that first release-signed install, future OTA APKs can update in place using the same permanent key.

## Current state

- OTA startup check, resumable download handling, SHA-256 verification, and installer handoff are in the Android source.
- GitHub Release and Firebase Hosting publish workflow is in `.github/workflows/release-android-ota.yml`.
- The current `public/version.json` is a placeholder for version code 1; no production signed release has been published yet.
- Do not run the release workflow until all five GitHub secrets are configured and the permanent keystore is backed up.
