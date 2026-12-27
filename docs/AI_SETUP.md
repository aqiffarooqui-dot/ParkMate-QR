# ParkMate AI local mode

ParkMate does not use the Gemini cloud API or another paid cloud inference endpoint.

## Implemented local features
- Web Vehicle Copilot uses deterministic local rules over the selected vehicle's saved document expiry dates and service history, including common English and Hindi prompts.
- Native Android AI Vehicle Guardian screen is available from Settings. It reads the signed-in user's own Firestore vehicle, care-document and service records; its answer logic runs in the app.
- Predictive maintenance uses local calculations over dated, increasing odometer entries and a user-saved next-service target.
- Guardian alerts and Vehicle Life Timeline are generated from saved records.
- Android text-to-speech uses the device's installed speech engine. Speech input on the web remains browser-dependent and may use browser/provider processing; it is not guaranteed offline.
- Community Road Hazard Map shows user-submitted reports. OpenStreetMap tiles follow OpenStreetMap usage policy.

## Damage photo review
The web and Android damage-photo screens provide local photo preview and a manual inspection checklist only. Photos are not uploaded for AI analysis. Automatic scratch/dent classification is not installed and must not be represented as a diagnostic feature.

## Model limitations and next engineering stage
The current Copilot is rule-based local assistance, not a generative language model. A separately packaged open-weight on-device LLM (for example, a quantized Qwen model with an Android inference runtime) has not yet been integrated. It needs a model download/first-run storage flow, memory/performance fallback, model licensing review, and real-device validation before enabling.
A trained on-device vehicle-damage vision model is also not included. A generic object classifier is not a reliable substitute for a vehicle-damage model.

## Privacy
- No Gemini API key or cloud AI callable function is required.
- Local Copilot and damage-photo preview do not send prompts, vehicle records or photos to a generative AI provider.
- Firebase remains used for ParkMate authentication, data synchronization and community features; this does not mean Firebase is used for AI inference.

## Native Android offline LLM (optional)

The Android AI Guardian now includes an opt-in LiteRT-LM integration:
- Runtime: `com.google.ai.edge.litertlm:litertlm-android:0.21.0`.
- Model: `litert-community/Qwen3-0.6B`, artifact `Qwen3-0.6B.litertlm` (Apache-2.0).
- Approximate download: 614 MB. It is not bundled into the APK.
- Download is user-initiated and Wi-Fi-only, stored in app-specific external files, and verified against the published byte size and SHA-256 before loading.
- Inference tries GPU first and falls back to CPU if GPU initialization fails.
- The conversation receives only the selected vehicle's saved document/service summary and the user's question. Those prompts are processed on-device after model download.
- A rule-based saved-record lookup remains available without downloading the model.

Model source: https://huggingface.co/litert-community/Qwen3-0.6B
Runtime guide: https://developers.google.com/edge/litert-lm/android

The model must still pass the Android CI build and real-device inference tests on the target Samsung Galaxy S25 before this integration can be called production-ready. Do not assume benchmark performance on another S25-family model or firmware.
