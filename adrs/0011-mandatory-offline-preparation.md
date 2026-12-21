# 0011: Mandatory offline preparation before a real safari

- Date: 2026-12-18
- Status: Accepted
- Implementation: Required normal-app preparation, native pack verification and new-drive gating are integrated into main. Whole-park vector baseline qualified on an emulator; physical-device acceptance remains follow-up. ADR 0013 governs durable expedited download scheduling.

## Context

Dependable low-connectivity use is a core product requirement. A visitor should not discover that essential map content is unavailable only after entering the park. Hiding preparation in an optional download surface does not establish readiness.

## Decision

Make offline preparation a required part of setup before starting a real safari. The first-use and outside-Kruger experience must lead visitors through preparing the required park map content, with understandable coverage, storage requirements, progress and recoverable errors.

Enable starting a real safari only when the required content is locally present and verified ready. A previously completed setup remains ready across app launches and process death; subsequent starts check local readiness without requiring connectivity, a fresh download, or a successful community refresh. An ambient cache of previously viewed tiles is not evidence of complete required coverage.

Browsing and isolated practice remain available while preparing. Request permissions in the context of the action that needs them. Ordinary offline recording continues quietly after preparation.

Persist download progress and recover interrupted preparation. If required content is removed or becomes unusable, return to preparation before the next real safari. Do not interrupt an already active safari or disable saving sightings because map storage becomes unavailable. Preserve the recorded journey and report the map problem in context.

## Consequences

Preparation is part of the first-use milestone and a prerequisite for the usable real-drive beta. The current demo download controls alone do not satisfy it. A visible setup completion flag is insufficient: readiness must reflect the actual durable map content.

This requirement concerns essential locally available content. Community sightings can remain as last downloaded, and updates must not invalidate otherwise usable offline maps solely because the phone has no connection.

Acceptance checks must cover a fresh installation, interrupted and resumed downloads, process death, an offline cold launch after completion, missing content before a new drive, and map loss during an active drive without losing recording or capture.

## Open questions

- Which map layers, park coverage and detail levels form the required baseline, and what additional content is optional?
- What completion/integrity guarantees and update/replacement behavior should the selected provider and storage expose?
- How should storage requirements and missing or damaged content be explained before a visitor leaves connectivity?

Broader arrival/onboarding details remain design work. This ADR records the mandatory preparation requirement without treating those other proposals as accepted.

## Implementation notes — whole-Kruger vector baseline

The first required baseline is `kruger-vector-roads-v1`: eight south-to-north bounding-box sections covering longitude 30.88–32.04 and latitude -25.54–-22.32, through vector zoom 14. The app renders this data up to zoom 16 using the source's supported overzoom. It includes the bundled single-font Liberty style's roads, paths, water, places and POIs. It is not satellite imagery and does not assert perfect OSM feature completeness. Each section remains a separate native download within OpenFreeMap's published per-download limits (3,000 tiles, 50 MB, native default concurrency and identifying User-Agent). The user's later Download all request explicitly starts the listed sections sequentially; individual section controls remain available. Existing preview packs do not qualify as this baseline.

Required packs have a stable versioned identity and a dedicated native map store, separate from experimental caches and from the unchanged normal safari SQLite journal. Readiness is derived from every expected pack's exact definition and precise complete resource status, nonzero resources/tiles and provider budgets, plus local style verification and SQLite integrity at start. No saved setup Boolean, community access, catalogue refresh or live connection establishes readiness. Existing complete downloads are not invalidated or replaced by starting another section. An interrupted section reopens paused and resumes its existing pack. The bundled style can be reconstructed locally if missing or damaged.

Readiness publication rereads current native pack statuses after file checks, serializes overlapping refreshes and ignores checks invalidated by storage failure/reopening. Download completion explicitly refreshes the shared readiness flow before acknowledging the request. A fully downloaded set gets bounded local retries for a brief file-check failure; missing/corrupt files and incomplete packs still cannot qualify. Home and preparation observe the same flow, including when navigating back immediately after the last section completes. See `work/map-readiness-refresh.md`.

Normal home and capture use this vector runtime. Preparation is reachable from the normal landing/header, with progress, pause/resume, confirmed removal, retry and browsable return. Real new-drive start is guarded independently of button visibility; active drives and saving continue when maps are missing. Permission prompting occurs only after a location-dependent start action. Unknown/denied location is distinct from a confirmed outside-park fix. A missing-map notice during an active drive links back to preparation.

Qualification downloaded all eight sections (1,574–1,590 tiles and 24.1–28.8 MB of logical resources each; approximately 204.1 MB combined logical resources, with shared resources occupying a 48.9 MB native database at the captured checkpoint). Cold airplane-mode checks cleared ambient cache and rendered both the shared home renderer and actual capture map at nine locations from Berg-en-Dal to Crooks Corner, including camp-scale zooms 15/16 outside the sample route. Native first-install, interrupted/reopened/resumed download, missing section during a drive, normal save and next-start gating checks passed. See `work/required-offline-preparation.md` for exact evidence, limitations and commit checkpoints.

The subsequent debug source replacement is governed by ADR 0012 on coordinating main: it also exercises this gate and uses the normal journal and publishing rules. Legacy isolated practice remains available in release's existing demo surface; automatic debug development no longer exposes the chooser. No new architecture record is allocated by this implementation.

### Download all follow-up

The user requested one Download all / Resume all action. It explicitly selects all eight listed required sections and uses one application-owned sequential queue, shared with individual downloads. Completed usable packs are skipped and never paused/recreated; existing partial packs resume by their native identity. Progress shows saved sections and the current section. Pause all, cancellation or an error stops advancement and retains progress; removals/reopening and other starts are blocked while the worker or its pause cleanup owns downloads. Navigation does not own or cancel the queue. Process death does not persist an auto-start intent: actual native packs are reopened and the user explicitly chooses Resume all. No provider limits, concurrency settings, region definitions or new-safari readiness checks are relaxed. See `work/download-all-offline.md`.

### Durable scheduling follow-up

[ADR 0013](0013-durable-offline-downloads.md) supersedes only the process-owned continuation described above. An explicit selection is now persisted as unique WorkManager work and can resume after process death. Pause all durably cancels that request; startup alone never creates a new one. Native content/readiness and all coverage/provider limits remain unchanged. See `work/durable-offline-downloads.md` for implementation checks and native acceptance limits.
