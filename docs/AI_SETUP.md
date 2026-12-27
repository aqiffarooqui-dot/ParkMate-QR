# ParkMate AI local mode

ParkMate AI currently runs without Gemini or another cloud AI provider.

## What works locally
- Vehicle Copilot uses deterministic on-device rules to answer from the selected vehicle's saved document expiry dates and service history.
- Predictive maintenance estimates and Guardian alerts use local calculations over saved records.
- Vehicle timeline is assembled from saved records.
- Voice input/output uses browser/device speech features where supported. Speech recognition availability and processing are controlled by the device/browser.

## Photo review limitation
The damage-photo screen is a local preview and checklist only. No photo is uploaded, and no automatic damage recognition is claimed. A genuine offline vision model must be integrated and tested in the native Android app before enabling AI damage detection.

## Privacy
- No Gemini API key or cloud AI callable function is required.
- No vehicle records or photos are sent to a generative AI provider by the local Copilot or photo preview.
- Firebase remains used for ParkMate account and vehicle-data synchronization; this change only removes external generative-AI processing.