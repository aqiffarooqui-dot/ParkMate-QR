# ParkMate AI setup

ParkMate AI uses Firebase callable functions. The browser and Android client never receive the provider API key.

## One-time administrator setup

1. Create a Gemini API key in Google AI Studio and review Google's current pricing, free-tier quota, data-use and regional terms. Free quota is limited and can change; do not assume unlimited usage.
2. From the repository root, run: `firebase functions:secrets:set GEMINI_API_KEY` and enter the key in the interactive prompt. Never commit the key or paste it into Vite environment variables.
3. Deploy the callable functions: `firebase deploy --only functions:parkMateVehicleCopilot,functions:parkMateDamageInspector`.
4. Verify the Firebase project selected by the CLI is the ParkMate production project before deploying.
5. Test with a non-sensitive vehicle profile first. The callable functions enforce sign-in, disabled-account checks and a server-side limit of 20 AI requests per account per UTC day.

## Privacy and limitations

- The user must explicitly tick the AI consent checkbox before sending a Copilot question and selected vehicle records, or before uploading a damage photo.
- Damage photos are sent only after the user presses Analyse; ParkMate does not store the photo in Firestore or Storage.
- The AI may be wrong. Damage inspection is limited to visible observations and is not a roadworthiness or structural inspection.
- The Gemini API key is held in Firebase Secret Manager. Never expose it in the web bundle, Android resources, GitHub, logs or client configuration.
- Google AI free quotas, availability, model access, data handling and pricing may change. If no free quota is available, AI requests can fail; ParkMate must not silently charge the user.
