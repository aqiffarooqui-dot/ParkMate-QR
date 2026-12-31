'use strict';

// Static regression contract for the protected ParkMate push pipeline.
// This deliberately requires no credentials, network access, or paid services.
const fs = require('node:fs');
const assert = require('node:assert/strict');

function read(path) {
  assert.ok(fs.existsSync(path), 'Required notification component is missing: ' + path);
  return fs.readFileSync(path, 'utf8');
}
function has(source, pattern, message) {
  assert.match(source, pattern, message);
}

const worker = read('functions/free-push-worker.cjs');
const relay = read('scripts/google-apps-script/Code.gs');
const web = read('src/pushRelay.ts');
const android = read('android-companion/app/src/main/java/com/parkmate/companion/ParkMateMessagingService.kt');
const mainActivity = read('android-companion/app/src/main/java/com/parkmate/companion/MainActivity.kt');
const manifest = read('android-companion/app/src/main/AndroidManifest.xml');
const gradle = read('android-companion/app/build.gradle.kts');
const workflow = read('.github/workflows/free-push-notifications.yml');
const otaRelease = read('.github/workflows/release-android-ota.yml');
const otaApproval = read('scripts/verify-ota-notification-approval.cjs');

// Server-side FCM: background-compatible notification + data, Android high priority.
has(worker, /sendEachForMulticast/, 'Worker must send through Firebase Admin multicast.');
has(worker, /notification:\s*\{\s*title:/, 'Worker must include an FCM notification payload for background delivery.');
has(worker, /priority:\s*'high'/, 'Worker must retain Android high-priority delivery.');
has(worker, /_parkmatePushDispatch/, 'Worker must retain durable per-event dispatch deduplication.');
has(worker, /sentTokens/, 'Worker must retain per-device partial retry tracking.');
has(worker, /registration-token-not-registered/, 'Worker must clean up invalid FCM tokens.');
has(worker, /collectionGroup\('messages'\)/, 'Worker must scan chat messages.');
has(worker, /collectionGroup\('reports'\)/, 'Worker must scan visitor reports.');

// Fast relay: authenticated, event allow-listed, deduplicated, observable result.
has(relay, /verifyFirebaseIdToken_/, 'Relay must verify Firebase identity.');
has(relay, /claimDispatch_/, 'Relay must claim/deduplicate dispatches.');
has(relay, /finishDispatch_/, 'Relay must persist dispatch outcome.');
has(relay, /sendFcm_/, 'Relay must send through FCM HTTP v1.');
has(relay, /ADMIN_DIRECT_MESSAGE/, 'Relay must preserve admin direct-message events.');
has(relay, /CHAT_MESSAGE/, 'Relay must preserve visitor/owner chat events.');

// Web caller: must never claim that opaque no-cors handoff means delivery.
has(web, /no-cors/, 'Existing Apps Script cross-origin handoff is expected.');
has(web, /not that FCM delivered/, 'Web caller must explicitly distinguish handoff from delivery.');

// Android: token refresh, message kinds, channels and runtime permission.
has(android, /override fun onNewToken/, 'Android must handle FCM token rotation.');
has(android, /override fun onMessageReceived/, 'Android must process incoming FCM messages.');
for (const kind of ['CHAT_MESSAGE', 'PARKING_REPORT', 'HIGH_LEVEL_ALERT', 'ADMIN_ALERT']) {
  has(android, new RegExp('"' + kind + '"'), 'Android handler missing event kind ' + kind);
}
has(android, /parkmate_chat_messages_v3/, 'Android chat notification channel is protected.');
has(android, /POST_NOTIFICATIONS/, 'Android 13+ notification permission check is required.');
has(manifest, /com\.google\.firebase\.MESSAGING_EVENT/, 'Manifest must register the Firebase messaging service.');
has(manifest, /\.ParkMateMessagingService/, 'Manifest must retain ParkMate messaging service.');
has(gradle, /firebase-messaging/, 'Android Firebase Messaging dependency is required.');
has(mainActivity, /FirebaseMessaging\.getInstance\(\)\.token/, 'MainActivity must register the signed-in Android device FCM token.');
has(mainActivity, /showBackgroundChatNotification/, 'MainActivity must retain background chat notification handling.');
has(mainActivity, /dispatchParkMateEvent\("ADMIN_CONVERSATION_MESSAGE"/, 'MainActivity must retain admin conversation push dispatch.');
has(mainActivity, /dispatchParkMateEvent\("CHAT_MESSAGE"/, 'MainActivity must retain owner/visitor chat push dispatch.');

// Keep the free fallback worker alive. Its five-minute schedule is a fallback,
// not the instant path; the Apps Script relay remains the event-driven path.
has(workflow, /schedule:[\s\S]*cron:\s*"\*\/5 \* \* \* \*"/, 'Free scheduled fallback must remain enabled.');
has(workflow, /workflow_dispatch/, 'Worker must remain manually runnable.');
has(otaRelease, /node scripts\/notification-core-contract\.test\.cjs/, 'Every signed OTA release must pass the notification core contract before building/publishing.');

has(otaRelease, /node scripts\\/verify-ota-notification-approval\\.cjs/, 'Every signed OTA release must verify explicit notification approval.');
has(otaApproval, /notification-core-approved/, 'OTA approval verifier must require the explicit owner approval label.');
has(otaApproval, /commits\\/.*\\/pulls/, 'OTA approval verifier must associate protected changes with their merged pull request.');

console.log('PASS: ParkMate notification core contract checks passed.');
