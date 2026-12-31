'use strict';
const fs = require('node:fs');
const path = require('node:path');

const source = fs.readFileSync(path.join(__dirname, 'Code.gs'), 'utf8');
const requiredFunctions = [
  'doPost', 'dispatchEvent_', 'verifyFirebaseIdToken_', 'findVehicleOwner_',
  'listTokens_', 'listAllUserTokens_', 'listActiveAdminTokens_', 'getDocument_', 'firestoreRequest_', 'accessToken_',
  'sendFcm_', 'claimDispatch_', 'finishDispatch_', 'testParkMateRelaySetup',
  'string_', 'bool_', 'sha256_', 'json_'
];
const declared = new Set(
  [...source.matchAll(/^function\s+([A-Za-z_$][\w$]*)\s*\(/gm)].map(match => match[1])
);
const missing = requiredFunctions.filter(name => !declared.has(name));
if (missing.length) {
  process.stderr.write('Missing Apps Script functions: ' + missing.join(', ') + '\n');
  process.exit(1);
}
if (!source.includes("getProperty('FIREBASE_WEB_API_KEY')")) {
  throw new Error('Firebase Web API key Script Property lookup is missing');
}
if (!source.includes('ScriptApp.getOAuthToken()')) {
  throw new Error('Apps Script owner OAuth authentication is missing');
}
if (source.includes('PARKMATE_SERVICE_ACCOUNT_JSON')) {
  throw new Error('Obsolete service-account JSON configuration must not be present');
}
const requiredRelayContracts = [
  ["direct-message event", "ADMIN_DIRECT_MESSAGE"],
  ["broadcast event", "ADMIN_BROADCAST"],
  ["support conversation event", "ADMIN_CONVERSATION_MESSAGE"],
  ["vehicle chat event", "CHAT_MESSAGE"],
  ["active-admin authorization", "adminUsers/' + caller"],
  ["direct recipient device routing", "users/' + p[1] + '/devices"],
  ["broadcast device pagination", "listAllUserTokens_()"],
  ["disabled-account broadcast exclusion", "accountAccess/"],
  ["high-priority FCM delivery", "priority: 'HIGH'"],
  ["FCM retry state", "partial_failed"]
];
for (const [label, marker] of requiredRelayContracts) {
  if (!source.includes(marker)) throw new Error("Missing Apps Script relay contract: " + label);
}
process.stdout.write('Apps Script source validation passed (' + declared.size + ' functions and relay contracts).\n');
