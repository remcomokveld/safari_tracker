# Project coordination

This repository's ADRs are the shared source of product and architecture decisions. The overseeing chat manages priorities, cross-feature decisions, review, and integration. Feature chats implement bounded milestones in separate worktrees.

## APK ABI selection

The user superseded the earlier ARM32/ARM64-only default. Normal app builds now include all available native ABIs; `-Psafari.abi=<abi>` optionally selects one through a configuration-cache-tracked Gradle property. Every requested upload must explicitly build with `-Psafari.abi=arm64-v8a` for Pixel 8, verify that exact ABI set, and use the private Google Drive workflow. See `app/README.md` and `work/abi-builds.md`. Historical artifact notes describe their original packaging.

## Map display follow-up

Dense-map groups, species filters and the whole-group zoom fix merged as PR #11 (`480eb9e`). The presentation follow-up started on `codex/species-picker-groups` from that main checkpoint: opaque Species control and exclusive Big Five → Large cats → Other large mammals → Other species picker sections. The size-priority correction is on stacked `codex/species-size-priority`: a conservative explicit large-mammal list replaces the overly broad catalogue type, with remaining animals under Other mammals. Search and multi-select remain. No database/sync/provider change; see `work/map-clusters-species.md`.

## Current checkpoint: community-map beta

Shared build conventions are restored on `codex/build-conventions` from main `5136b48` under ADR 0019. App/library/feature/server modules declare roles, dependencies and small identity metadata. Both ARM64 app variants, 171 HTTP-enabled integration tests, four functional convention tests and real-build configuration-cache reuse pass. Standalone server tests/packaging need no Android SDK. See `work/build-conventions.md` for validation and Docker details.

The Still there? confirmation loop (ADR 0004) is implemented on `codex/sighting-confirmations` from main `46910d3`: authenticated immutable events, durable local outgoing/cached state and timestamped detail actions. All 143 feature and 27 server tests pass with HTTP enabled, as do both ARM64 builds and app lint. Normal/large-text previews and native offline/restart/reconnect/shared-cache checks pass. See `work/sighting-confirmations.md`. Deploy the server before distributing the new-schema phone build; clear app data rather than adding migrations. Marker expiry/freshness filtering and photos remain later work.

Map readiness refresh is hardened on `codex/map-readiness-refresh`: returning home rereads current native statuses, refresh publication is serialized and completion explicitly refreshes readiness. Both builds, app lint and 152 feature/foundation/server tests pass. Actual native download/removal/redownload/Back and offline cold reopen pass; the original intermittent phone failure remains unconfirmed. See `work/map-readiness-refresh.md`.

ADR 0017 adopts DataStore for all app-owned non-database state. Implemented on `codex/datastore-state`, stacked on the foreground-transfer work: diagnostics, map intent and provisioning use the existing typed provider; credentials use an encrypted DataStore serializer with Android Keystore. Both builds, app lint and 147 feature/foundation/server tests pass. Native provisioning/hosted sync, offline reopen and cleared-access persistence pass. See `work/datastore-state.md`. Use an intentional app-data reset for this development build; do not add legacy preference/file imports.

The user confirmed hosted sync eventually succeeded on the phone. ADR 0016 is implemented on `codex/foreground-transfers`: foreground community/map transfers start directly, while WorkManager provides background entry points to the same coordinator. Both builds, app lint, 120 feature tests and 23 server tests pass with HTTP enabled. Native hosted reconnect, completed-map request recovery without a map worker and paused-request reopen pass. See `work/foreground-transfers.md` for evidence and remaining physical/background-transfer limits.

Hosted Android HTTPS first-refresh correction: the shared Ktor client now uses OkHttp with platform hostname-aware certificate validation. Fresh API 37 emulator hosted sync and offline cold reopen pass; both builds, app lint and all 133 HTTP-enabled feature/server tests pass. See `work/hosted-https-sync.md`. Physical-phone confirmation remains outstanding.

Visible community sync status is implemented through `02c5e8f`: home-header icons, a full pending-outbox badge and tap-to-open freshness/retry/access details. 110 HTTP-enabled feature tests, both builds and lint pass; Compose normal/compact/large-text renders and a native offline/pending/cold-reopen check passed. See `work/community-sync-status.md`.

Early development uses one current database schema (ADR 0015). Migration files, legacy identity backfills and compatibility tests are removed. Incompatible upgrades may require clearing app data; do not implement compatibility or automatic recovery for schema changes unless the user requests it. Test ordinary process-death/retry behavior against the current schema.

Current-schema follow-up `8012eb5` passes 104 feature tests, both builds and lint. Two ARM emulator installations also passed offline recording, SIGKILL/unfinished-draft recovery, actual WorkManager/local-server sharing, cold offline cached reads and notification Finish/Keep recording. See `work/native-smoke-2026-12-19.md`. Physical-device/hosted/background map-transfer acceptance remains separate.

Consolidation and the community-map implementation are complete locally. Main includes the expedited-download baseline plus the reviewed identity/projection and map wiring through `d6b1f74`, strengthened regressions `e0c9526`, and independent HTTP acceptance `30e6abd`. Both builds, lint, 108 feature tests and 23 server tests pass with HTTP tests enabled and no skips. Read `work/two-person-beta-integration.md` and `work/two-person-beta.md` for evidence and the historical ownership limitation. Use main as the base for subsequent work; the feature chat milestone is finished. No push/deployment is included.

Remaining acceptance is physical two-phone offline/reconnect/relaunch and background scheduling/notification behavior. No physical Android devices were attached during this work. Do not infer these results from JVM storage/HTTP tests or isolated Compose marker previews.

## Milestone scope and ownership

The user approved consolidating the validated app source into main, then completing the cached community-map loop. The overseeing chat owns integration/review and the existing map/logging feature chat owns the bounded implementation. Use the consolidated baseline, including expedited map downloads `2c04969`, for all subsequent work. No push, deployment or data reset is requested.

Community-map scope: present cached public observations alongside personal sightings through existing animal icons and observation-time filters; preserve durable identities so the author's upload/download round trip yields one marker. An incoming feed update must not move the camera. Demo/practice data remains isolated, personal species including rhino never enter the shared map, and saving/reading remains available offline. Preserve quiet sharing and existing detail presentation. ADR 0014 records durable map identity and projection.

Acceptance: two independent local stores/server clients exchange an offline-created public sighting after reconnect, with one marker per observation on both sides after storage reopen and offline reads; uncertain upload acknowledgement and retries must not duplicate records. Validate personal species exclusion, same-time nearby observations retaining distinct identities, unknown catalogue IDs, time filters and migration/recovery of existing records. Physical two-phone/background/quota acceptance must be reported separately from automated/native-emulator evidence.

## Consolidated milestones

- Required full-Kruger offline preparation, new-drive readiness gating and default debug Skukuza/foreground simulated drives using the normal journal (ADRs 0011/0012).
- Minimal sighting details, animal/time presentation and quiet coordinates (already merged remotely as PR #4).
- Elephant app icon, native map-ready splash with bounded fallback, and session-bound notification Finish confirmation.
- Download all/Resume all/Pause all using unique durable WorkManager requests, native partial-pack reuse, connected-network retries and expedited scheduling with regular-work quota fallback (ADR 0013, through `2c04969`).
- Existing Ktor metadata client/server, durable outbox/cache, fixed seven-species publishing policy, catalogue cache and invite-only hosted-debug access remain in place. This does not establish physical two-device acceptance or production readiness.

The integration baseline retains both histories and the latest accepted implementation. Previous verification evidence is in `work/required-offline-preparation.md`, `work/full-map-splash.md`, `work/confirmed-safari-notification.md`, `work/download-all-offline.md` and `work/durable-offline-downloads.md`. Integration checks and community-map evidence will be recorded in `work/two-person-beta.md`.

## Photo import and local storage

The photo import milestone adds one local photo per sighting, EXIF suggestions
with explicit confirmation, and recovery of interrupted imports and drafts.
ADR 0003 tracks the remaining upload and multiple photo decisions. Photo
content stays private and is excluded from community synchronization.

## Following milestones

After the community-map loop and two-phone acceptance, add the Still there? confirmation loop, then photo import/EXIF with resumable uploads. Personal statistics and local animal recognition follow a dependable phone experience. Broader arrival/onboarding remains design work; no implementation is implied by this milestone.

## Automotive targets

The product also targets Android Automotive OS (AAOS), with Android Auto under consideration. Landscape and compact-window support is foundational work, not automotive validation. Future presentation milestones must consider car displays and vehicle UX restrictions explicitly.

Coordinate the intended parked/in-motion feature set, supported car-app category and distribution route before selecting the automotive architecture. Android Auto is a projected, host-rendered experience and cannot reuse the Compose activity directly. A shared Car App Library presentation may serve both platforms where the category and flows qualify. These architecture choices remain open; no ADR number is allocated here.

## Working agreements

- Read `AGENTS.md` and relevant ADRs before starting. Inspect the current checkout rather than assuming another chat's state is present.
- Use a separate worktree and `codex/` branch for each feature. Commit small, validated changes. Leave integration to the overseeing chat after review.
- Keep changes within the milestone's ownership. Describe any needed shared interface changes before editing files owned by the other workstream.
- Maintain drive/draft persistence, demo isolation and process-death recovery in normal operation. The user permits server and Safari Tracker phone/emulator app-data resets, including requiring a wipe for development builds, until revoked. Record intentional resets separately from recovery checks; wiping data does not verify recovery.
- Record consequential decisions and implementation status in `adrs/`. Coordinate ADR numbering before adding a new numbered record; 0009 covers metadata sync, 0010 the versioned park catalogue, 0011 mandatory offline preparation, and 0012 the default development simulation. Broader release arrival/onboarding details remain design work; no further ADR number is reserved.
- Finish a milestone with its commit IDs, behavior changes, validation evidence, remaining limitations, and any integration dependencies. Do not deploy or push as part of these milestones.
- Integration includes reviewing the diff, resolving shared decisions, running checks appropriate to the combined changes, and updating this file.

Feature chats are independent user-visible chats. Their progress is checked explicitly from the overseeing chat; this file does not establish unattended monitoring.
