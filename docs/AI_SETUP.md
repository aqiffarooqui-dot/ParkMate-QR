# ParkMate AI local mode

ParkMate does not use the Gemini cloud API or another paid cloud inference endpoint for AI inference.

## Implemented features in the AI feature branch

- Web Vehicle Copilot uses deterministic local rules over the selected vehicle's saved document expiry dates and service history, including common English and Hindi prompts.
- Native Android AI Vehicle Guardian reads the signed-in user's own Firestore vehicle, care-document and service records.
- Predictive maintenance estimates usage from dated, increasing odometer entries and a user-saved next-service target. It is an estimate, not manufacturer advice.
- Guardian alerts and Vehicle Life Timeline are generated from saved records.
- Android text-to-speech uses the device's installed speech engine. Web speech input/output depends on browser support and may use browser/provider processing; it is not guaranteed to be offline.
- Community Road Hazard Map shows user-submitted reports. OpenStreetMap tiles follow OpenStreetMap usage policy.

## Native Android offline LLM (optional; code integrated, validation pending)

- Runtime: `com.google.ai.edge.litertlm:litertlm-android:0.21.0`.
- Model: `litert-community/Qwen3-0.6B`, artifact `Qwen3-0.6B.litertlm` (Apache-2.0).
- Approximate download: 614 MB. It is not bundled into the APK.
- Download is user-initiated and Wi-Fi-only, stored in app-specific external files, and verified against the published byte size and SHA-256 before loading.
- Inference tries GPU first and falls back to CPU if GPU initialization fails.
- The conversation receives only the selected vehicle's saved document/service summary and the user's question. Prompts are processed on-device after model download.
- A rule-based saved-record lookup remains available without downloading the model.
- Android CI and real-device download/inference, memory, battery/thermal and lifecycle tests are still required. Do not describe this as production-validated until those tests pass.

Model source: https://huggingface.co/litert-community/Qwen3-0.6B
Runtime guide: https://developers.google.com/edge/litert-lm/android

## Damage photo review — not yet AI-powered

The web and Android screens currently provide a private local photo preview and manual inspection checklist only. Photos are not uploaded for AI analysis. Automatic scratch/dent classification is not installed and must not be represented as a diagnostic feature.

A candidate community Android project advertises a MobileNetV2/TFLite model, but its own documentation says it is trained on the CarDD dataset, whose terms restrict the dataset to non-commercial research/educational use. The repository describes a training/export workflow rather than providing a verified, production-ready model artifact with clearly established commercial redistribution rights. It is therefore not bundled into ParkMate. A separate candidate on Hugging Face lists proprietary weights. ParkMate needs a model with explicit commercial-use and redistribution rights, reproducible exported artifact, verified preprocessing/class mapping, and validation on representative Indian vehicle photos before integration.

Damage-model candidate references:
- https://github.com/joeltadeu/car-damage-detector
- https://huggingface.co/Naiscorp/car-damage-detection

Until a suitable model passes licensing and quality review, the feature remains a photo review checklist, not AI diagnosis. Even after integration, results must be labelled as assistive and uncertain; they cannot replace a mechanic or insurance inspection.

## Privacy and cost

- No Gemini API key or cloud AI callable function is required.
- Local Copilot and damage-photo preview do not send prompts, vehicle records or photos to a generative AI provider.
- Firebase remains used for ParkMate authentication, data synchronization and community features; it is not used for AI inference.
- Community hazard reports are shared user submissions, not private AI context.
