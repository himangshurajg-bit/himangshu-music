# RajTune OTA update system

This document explains the full over-the-air (OTA) update system step by step:
how a release is published, how the app discovers it, how policy decides
whether to offer it, how the download verifies and resumes, and how the
install happens. It describes the system as built on branch
`feat/full-ota-update-system`; on-device verification is still pending (see
the checklist at the end).

## 1. What a release contains

Every split release published by `.github/workflows/build-release-apk.yml`
contains six artifacts:

| Artifact | What it is |
|---|---|
| `RajTune-universal-gms-release.apk` | One full APK with every ABI in it. Used by the "Full download" button and by very old app versions. |
| `RajTune-base-gms-release.apk` | Base APK from the bundletool APK set: all code, resources and assets, no native libraries. |
| `RajTune-split-<abi>-gms-release.apk` (×4) | One config split per ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`). Each holds only that ABI's native libraries. |
| `update-manifest.json` | Small JSON describing every artifact and the release policy (below). |

The base and splits come from one AAB via bundletool, so they always share the
same package name, versionCode and signing certificate — that is what lets
Android's `PackageInstaller` merge them into one app, and the workflow fails
the release if any artifact disagrees.

## 2. The manifest (schema v2)

`update-manifest.json` is what the app reads to decide what to download:

```json
{
  "kind": "split",
  "schemaVersion": 2,
  "version": "v1.4.35",
  "versionName": "1.4.35",
  "package": "com.himangshu.rajgogoi.music",
  "versionCode": 196,
  "channel": "stable",
  "rolloutPercent": 100,
  "forceUpdate": false,
  "minVersionCode": 0,
  "publishedAt": "2026-12-12T00:00:00Z",
  "base":     { "name": "...", "url": "https://github.com/.../releases/download/.../...", "size": 83069185,  "sha256": "<64 hex>" },
  "splits":   { "arm64-v8a": { "...": "..." } },
  "fallbackApk": { "...": "..." }
}
```

Parsing (`UpdateManifest.kt`) is strict on purpose, because these URLs are
used to fetch executable APKs:

- every `sha256` must be a full 64-hex-digit digest (normalized to lowercase);
- every URL must be `https` on `github.com` with a `/releases/download/` path;
- sizes must be non-negative; a malformed manifest returns `null` and the app
  falls back to the legacy single-APK flow instead of downloading anything.
- Schema v1 manifests (published before this change) have no policy fields and
  get safe defaults: full rollout (100%), never forced, stable channel.

## 3. Publishing a release (workflow inputs)

`.github/workflows/build-release-apk.yml` is a manual
`workflow_dispatch` with these inputs:

| Input | Meaning |
|---|---|
| `release_tag` | GitHub release tag, e.g. `v1.4.35`. Release notes must exist at `release-notes/<tag>.md`. |
| `channel` | `stable` or `beta`. Baked into the manifest. Beta releases are published with `gh release create --prerelease`, so `/releases/latest` never returns them. |
| `rollout_percent` | `0`–`100`. Percentage of installs offered this update (validated in the manifest step; anything outside `0–100` fails the workflow). |
| `force_update` | Boolean. When true the update cannot be postponed (see §5). |
| `min_version_code` | Integer ≥ 0. Installed builds below this versionCode are forced to update even if `force_update` is false. |

The workflow builds and verifies the universal APK, builds the AAB →
bundletool APK set, checks every artifact (signature, package, versionCode,
base/split contents), then emits `update-manifest.json` with the inputs above
plus `publishedAt` (UTC now) and uploads all six artifacts to the release.

## 4. How the app discovers a new release

Discovery is `checkForUpdate()` in `echomusicupdater.kt`. It runs from three
places, all through the same policy gates:

1. **Startup check** in `MainActivity` (automatic).
2. **Periodic background check**: `OtaCheckWorker` (WorkManager periodic work,
   every 12 hours, network required) calls the same code with
   `manualCheck = false`. It is scheduled when the automatic-check setting is
   on (`scheduleOtaChecks`) and cancelled when it is off.
3. **Manual check** from the update screen — always runs, bypassing throttle,
   skip and snooze.

Mechanics:

- **Channel**: stable users read
  `GET /repos/.../releases/latest`; beta users (beta toggle on) read the
  newest non-draft entry of `GET /releases?per_page=10` that is newer than the
  installed version.
- **Fetches** go through `fetchTextCached()`: manual redirect following
  (GitHub release assets redirect `github.com` →
  `release-assets.githubusercontent.com`, which plain `URL.openStream()`
  never followed — that was a real silent-failure bug), an allow-list of
  hosts (every hop must be HTTPS on a known host), 15-second connect/read
  timeouts, and ETag caching (`If-None-Match` → `304` serves the cached body).
  This keeps the shared GitHub API budget safe on every launch.
- **Automatic throttle**: automatic checks are skipped if the last successful
  check was less than 6 hours ago (`OtaPolicy.AUTO_CHECK_THROTTLE_MS`).
  Manual checks are never throttled.
- The release's `update-manifest.json` is fetched the same way, and its
  `package` must match the installed app's package name; a mismatch is
  logged and the split plan is ignored.
- Cancellation is respected everywhere: `CancellationException` is rethrown,
  never swallowed as an error.

## 5. Policy: whether to offer the update

`OtaPolicy.kt` is a pure, Android-free object so every rule is unit-tested
(`OtaPolicyTest`). `shouldOfferUpdate(...)` applies, in order:

1. **Newer?** Tag ordering (`isNewerVersion`) must say the release is newer.
   For a v2 manifest the `versionCode` must also be strictly greater than the
   installed versionCode — a build that is not ahead is never offered.
2. **Forced?** `forceUpdate = true` in the manifest, or the installed
   versionCode is below `minVersionCode`. Forced updates bypass skip, snooze
   and rollout: the dialog hides "Later", shows a required-update notice and
   no "Skip this version" action.
3. **Skipped?** If the user tapped "Skip this version", that exact tag /
   versionCode is hidden from automatic offers (manual checks still show it).
   The skip can be cleared in Update Settings (§8).
4. **Snoozed?** Dismissing the prompt with "Later" snoozes that same offer
   for 3 days (`SNOOZE_DURATION_MS`); after that it is offered again.
5. **Rollout?** Each install has a stable random UUID (`ota_install_id`).
   The bucket is `SHA-256("$installId:$versionCode:$versionTag") mod 100`
   (0–99). The offer is shown only when `bucket < rolloutPercent`, so raising
   the percentage between releases gradually widens the same population, and
   one install never flips in and out.

Notifications are deduped per offer (same tag + versionCode) so background
checks do not spam the user.

## 6. Choosing what to download

The update dialog offers two independent choices (this preserves the earlier
dual-download feature):

- **Small update** — the split set from the manifest. `planSplitUpdate()`
  compares installed SHA-256 hashes (from `PackageManager` split names,
  normalized like `config.arm64_v8a`) with the manifest:
  - base unchanged + device split unchanged → reinstall the full set (only
    reached when the release is newer but hashes match);
  - base unchanged + split changed/missing → download only that split;
  - **base changed → download base + device split together.** A new base
    carries a new versionCode, so pairing it with a split inherited from the
    previous version in the same install session would mix versionCodes.
    This coherence rule replaced the old "changed base downloads base only"
    behavior — it costs one extra split download on base-changing releases
    and is the safe trade.
  - a legacy universal install (no config splits) downloads the full split
    set once, converting the install to splits.
  - no split for the device ABI → `null`, caller falls back to the universal
    APK.
- **Full download** — the single universal APK (`fallbackApk` in the
  manifest, or the release asset for older releases).

## 7. Download, verification and install

`UpdateDownloadWorker` (WorkManager, expedited-capable) handles both paths:

- **Resume**: downloads go to a `.part` file; a retry sends
  `Range: bytes=<have>-` and appends on `206 Partial Content` (restarts from
  zero on `200`). Stale `.part` files are cleaned by storage cleanup.
- **Redirects**: manual redirect following with the same host allow-list as
  the text fetcher (this is what fixed the original "Download Failed" bug —
  GitHub asset URLs redirect across hosts).
- **Verification before install**: size must match the manifest/release, and
  every artifact's SHA-256 must match the manifest digest — for the split set
  *and* the universal APK (the universal APK previously had no hash check).
  A mismatch fails the job instead of offering a corrupt install.
  `SplitInstaller` re-verifies hashes again right before installing and
  caches the installed hashes for the next plan.
- **Retries**: capped (5 attempts) so a permanently failing download does
  not loop forever.
- **Install**: split installs use a `PackageInstaller` session
  (`MODE_INHERIT_EXISTING` plus only the planned artifacts, with expected
  package name and versionCode passed in); universal installs use the system
  installer intent. The dialog's forced state hides "Later" and shows the
  required-update notice; "Skip this version" records the skip (§5).

## 8. Settings the user controls

Update Settings (`UpdateSettings.kt`) now has real switches wired to the
same preferences the engine reads:

| Toggle | Effect |
|---|---|
| Automatic update check | Schedules/cancels the 12-hour `OtaCheckWorker`. Startup checks also respect it. |
| Update notifications | Background/startup checks post a notification only when on. |
| Beta updates | Switches discovery to the release list (including prereleases) instead of `/releases/latest`. |

Plus a **Skipped version** row (shown only when a version is currently
skipped) with a Clear action that removes the skip so the offer returns.
The "What's New" release notes use the same timed, ETag-cached fetcher as
the update check (15s timeouts, beta-aware endpoint) instead of an unbounded
`URL.openStream()`.

## 9. Tests

- `UpdateManifestTest` — v1 parsing with full 64-hex fixtures, v2 policy
  fields, rollout clamping, rejection of short/non-hex hashes, non-GitHub
  and plain-HTTP URLs, negative sizes, and every split-plan case including
  the coherent changed-base plan.
- `OtaPolicyTest` — rollout bucket determinism/bounds/boundary, forced rules
  (flag and min-versionCode) and their bypass of skip/snooze/rollout, the 6h
  throttle (manual never throttled, clock-skew safe), skip/snooze/manual
  interaction, rollout gating, and the legacy no-versionCode fallback.
- `UpdateVersionComparisonTest` — unchanged tag-ordering behavior.

## 10. Rollout playbook

To ship an update safely:

1. Bump `versionCode`/`versionName`, add `release-notes/<tag>.md`.
2. Dispatch the release workflow with `channel=stable`,
   `rollout_percent=10` (or lower for a risky change), `force_update=false`.
3. Watch for crash/download reports, then re-dispatch or edit the manifest
   rollout... note: rollout is baked into `update-manifest.json` at publish
   time, so widening means publishing a corrected manifest asset on the same
   release (replace `update-manifest.json`) — installs re-read it on their
   next (post-throttle) check and ETag-cache invalidation picks up the new
   body.
4. Use `force_update=true` or a `min_version_code` only for updates that must
   reach everyone (e.g. a broken release or a security fix); forced builds
   ignore skip/snooze/rollout by design.
5. Use `channel=beta` + prerelease for testing a build with beta users
   before any stable dispatch.

## 11. Not yet verified on a device

CI proves the code compiles and the unit tests pass; it does not prove the
phone behavior. Still pending on the Xiaomi 24090RA29I (v1.4.34 checklist):

1. Small update install from inside the app, confirm versionCode advance.
2. Full download install, confirm app opens.
3. Manual split install (base + arm64 split together).
4. Airplane-mode AI recommendations (app stays alive, shows error).
5. Update dialog tap-through without installing (no crash).
6. Background check, skip/snooze, forced dialog and resume-after-interruption
   behavior of this OTA system once a test release exists.

Nothing in this system merges or releases itself: this branch goes through a
pull request and CI first.

## Reconciliation with PR #59 (OTA path fix)

PR #59 ("Updater: fix the OTA update path end to end") landed on `main` while
this system was in review. The two changes were reconciled semantically: the
manifest keeps schema-v2 policy fields plus PR #59's nullable
versionCode/package/variant, the split plan keeps the versionCode-coherence
rule over the installed-ABI lookup, the download worker keeps resumable
verified downloads (attempt cap 5, raised from PR #59's 3 so a resume across
retries is not cut short) with PR #59's error messages, stale-file cleanup and
identity pre-flight, and the release workflow keeps the draft-publish flow
adapted for beta prereleases.
