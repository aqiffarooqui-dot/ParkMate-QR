'use strict';

// Refuse OTA publication when protected notification files changed outside an
// explicitly approved, merged pull request since the last published ParkMate OTA.
const { execFileSync } = require('node:child_process');

function run(command, args) {
  return execFileSync(command, args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
}

const repository = process.env.GITHUB_REPOSITORY;
const head = process.env.GITHUB_SHA;
if (!repository || !head || !process.env.GH_TOKEN) {
  throw new Error('GITHUB_REPOSITORY, GITHUB_SHA and GH_TOKEN are required for OTA approval verification.');
}

run('git', ['fetch', '--force', '--tags']);
const tags = run('git', ['tag', '--list', 'parkmate-v*', '--sort=-version:refname']).split(/\r?\n/).filter(Boolean);
const latestTag = tags[0];
if (!latestTag) {
  console.log('No previous ParkMate OTA tag exists; approval-history check skipped for the first release.');
  process.exit(0);
}

const protectedPaths = [
  /^functions\/free-push-worker\.cjs$/,
  /^functions\/package(-lock)?\.json$/,
  /^scripts\/google-apps-script\//,
  /^scripts\/notification-core-contract\.test\.cjs$/,
  /^scripts\/verify-ota-notification-approval\.cjs$/,
  /^src\/pushRelay\.ts$/,
  /^android-companion\/app\/src\/main\/java\/com\/parkmate\/companion\/(ParkMateMessagingService|MainActivity)\.kt$/,
  /^android-companion\/app\/src\/main\/AndroidManifest\.xml$/,
  /^android-companion\/app\/build\.gradle\.kts$/,
  /^\.github\/workflows\/(free-push-notifications|notification-core-guard|validate-web|release-android-ota)\.yml$/,
  /^\.github\/CODEOWNERS$/,
];

const commits = run('git', ['rev-list', `${latestTag}..${head}`]).split(/\r?\n/).filter(Boolean);
for (const commit of commits) {
  const changed = run('git', ['diff-tree', '--no-commit-id', '--name-only', '-r', '-m', commit])
    .split(/\r?\n/)
    .filter(Boolean);
  if (!changed.some(path => protectedPaths.some(pattern => pattern.test(path)))) continue;

  const associatedPullRequests = JSON.parse(run('gh', [
    'api',
    `repos/${repository}/commits/${commit}/pulls`,
  ]));
  const explicitlyApproved = associatedPullRequests.some(pr =>
    Boolean(pr.merged_at) &&
    Array.isArray(pr.labels) &&
    pr.labels.some(label => label.name === 'notification-core-approved')
  );

  if (!explicitlyApproved) {
    throw new Error(
      `OTA blocked: protected notification code changed in ${commit} without an associated merged PR carrying the notification-core-approved label.`
    );
  }
  console.log(`Approved notification-core change verified: ${commit}`);
}

console.log(`PASS: no unapproved notification-core changes since ${latestTag}.`);
