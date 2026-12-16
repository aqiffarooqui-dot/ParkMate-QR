#!/usr/bin/env bash
set -euo pipefail

ALIAS="parkmate-release"
KEYSTORE="parkmate-release.jks"

if ! command -v keytool >/dev/null 2>&1; then
  echo "Java keytool is not installed in this Codespace." >&2
  exit 1
fi

if [[ -e "$KEYSTORE" ]]; then
  echo "Refusing to overwrite $KEYSTORE. Preserve the original signing key." >&2
  exit 1
fi

echo "Create the permanent ParkMate release signing key."
echo "Choose a strong keystore password. Keytool will prompt securely."
keytool -genkeypair -v \
  -keystore "$KEYSTORE" \
  -alias "$ALIAS" \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000

echo
echo "Key created. Keep $KEYSTORE and both passwords in a secure backup."
echo "Copy the complete Base64 string below into GitHub secret ANDROID_KEYSTORE_BASE64."
echo "Do not paste it into chat or commit it to this repository."
echo
base64 -w 0 "$KEYSTORE"
echo
echo
echo "Alias: $ALIAS"
echo "Now add ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, and ANDROID_KEY_PASSWORD as repository secrets."
