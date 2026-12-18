# Project coordination

This repository's ADRs are the shared source of product and architecture decisions. The overseeing chat manages priorities, cross-feature decisions, review, and integration. Feature chats implement bounded milestones in separate worktrees.

## Active milestones

### Durable map downloads

Expedited scheduling follow-up implemented as `2c04969` on `codex/expedited-offline-downloads`, based on the qualified `2b249fe` handoff. New/resumed requests are expedited with regular-work quota fallback; Android 11 gets the required foreground callback before execution. Debug/release builds, lint and 103 feature tests pass (one skipped). The verified ARM-only APK was delivered privately via Google Drive. Use this source checkpoint for subsequent map work/builds; existing queued requests keep their settings until an explicit Pause/Resume.

Reviewed and delivered through `7d56426` on `codex/durable-offline-downloads` (architecture `ff1647e`, implementation `24d38fd`, recovery checks `7d56426`). Debug/release builds, app lint and 102 feature tests pass; one opt-in HTTP test is skipped. Database-reopen tests verify unique persisted requests and durable Pause all, while cold-worker tests reuse saved partial identities. The ARM-only debug APK is verified and delivered privately through Google Drive. Main source integration and physical-device background/quota acceptance remain separate; no push/deployment or journal reset occurred.

The user approved moving the Download all queue to WorkManager after the application-owned queue shipped as `6ba31e5` (qualification notes `d220452`). Continue in the existing map/logging feature chat, from that validated source. WorkManager must persist explicit download requests across process death, retry connectivity interruptions, and retain sequential native-pack reuse and completed-section skipping. Pause all must cancel the durable request without deleting saved progress or silently restarting it. Cold worker startup must initialize map storage independently of the activity. Keep normal drive/draft storage and provider limits unchanged. Reserve ADR 0013 for this architecture; implementation, recovery tests and platform execution limits belong in the feature branch. Return committed changes and verification for overseeing review; APKs remain ARM-only and delivered privately through Google Drive.

| Workstream | Milestone | Ownership |
| --- | --- | --- |
| Durable offline downloads | Implement ADR 0013 on codex/durable-offline-downloads from d220452. Unique WorkManager execution, durable explicit request/Pause, native-store recovery and foreground progress. | Map/offline runtime, preparation UI and worker scheduling; normal journal/community/server unchanged |
| Mandatory offline preparation and development simulation | Implement ADRs 0011/0012 in the existing map/logging feature chat. Qualify a complete Kruger vector baseline for home/capture; add preparation and readiness checks. Replace debug scenario selection with an idle Skukuza location and persistent foreground-service route playback after Start safari. | Map/offline storage, preparation UI, home/start controls, debug location/service and application wiring; no community protocol or hosted-service changes |

Dispatched on 2026-12-18. Whole-park roads/labels and usable observation-location detail must be verified before the baseline is declared ready; the existing sample packs alone are insufficient evidence. Satellite is supplemental for this first iteration. Browsing and isolated practice remain accessible. Active recording and saving are never blocked by map loss. The feature returns commits and verification evidence for overseeing review before integration.

The user's subsequent development-flow request was sent to the same active chat: no demo scenario chooser, Skukuza while idle, and a foreground service simulating a drive rather than consuming actual GPS. The user then explicitly required the normal database: debug simulation exercises preparation, ordinary SQLite recording/drafts and species-based sync, replacing only the location source. No separate debug/demo journal is used for the default flow. Release retains real GPS. See ADR 0012 for recovery and validation requirements.

## Pending review

| Workstream | Current milestone | Ownership |
| --- | --- | --- |
| Minimal sighting details | Review `b6f592c` and `35e6416` on `codex/minimal-sighting-details`: animal, time/day label, close control; no coordinates | Map and logging UX |

## Recommended next milestone

Complete a usable two-person beta: connect cached community sightings to the map; design arrival outside Kruger and contextual learning, including mandatory offline preparation before starting a real safari (ADR 0011). Preparation is a required setup step, not an optional discoverability improvement. Mandatory preparation is now dispatched above; community-map presentation and broader contextual teaching remain follow-ups. Keep the two existing feature chats, coordinate presentation-file ownership, and validate the complete offline/reconnect/restart journey on two devices before expanding scope.

See [the 2026-12-18 project review](work/project-review-2026-12-18.md) for verified status, acceptance criteria, and remaining work. Photos, resumable transfers, confirmations, statistics, and AI remain later milestones.

## Integrated milestones

- 2026-12-18: Native MapLibre migration and the isolated live-GPS demo merged remotely as `331dd33` (PR #3). Includes satellite/vector fallback, bounded offline pack experiments, catalogue-backed map geometry and removal of Mapbox. The overseeing checkout was fast-forwarded to this already merged state during regrouping; a fresh debug build passes with 74 feature tests and 20 server tests passing, and three server socket tests skipped. Railway reports the same commit successfully deployed; direct endpoint health was not verified during this review. Normal-user offline preparation and community-map presentation remain follow-ups. See `work/remove-mapbox.md`, `work/live-gps-demo.md`, and the project review.
- 2026-12-18: Hosted community app wiring integrated through `58fbe25`. Personal debug builds use the Railway testing endpoint and optional user Gradle credentials, preserving existing access and pause/retry state. Debug/release builds pass; 55 feature tests pass with one opt-in socket test skipped. Hosted read-only authentication checks pass, and APK inspection confirms the tester token is absent from release. Device provisioning remains a QA step. See ADR 0009 and `server/README.md`.
- 2026-12-17: Map and logging UX integrated locally into `main` by fast-forward through `80d1a41`. Includes adaptive home/capture layouts, marker lifecycle handling, outside-Kruger scrim, and AAOS/Android Auto planning notes. The debug build and 40 feature tests passed on main. Automotive runtime support remains future work; community synchronization remains a separate active workstream. See `work/map-logging-ux.md`.

## Automotive targets

The product also targets Android Automotive OS (AAOS), with Android Auto under consideration. Landscape and compact-window support is foundational work, not automotive validation. Future presentation milestones must consider car displays and vehicle UX restrictions explicitly.

Coordinate the intended parked/in-motion feature set, supported car-app category and distribution route before selecting the automotive architecture. Android Auto is a projected, host-rendered experience and cannot reuse the Compose activity directly. A shared Car App Library presentation may serve both platforms where the category and flows qualify. These architecture choices remain open; no ADR number is allocated here.

## Working agreements

- Read `AGENTS.md` and relevant ADRs before starting. Inspect the current checkout rather than assuming another chat's state is present.
- Use a separate worktree and `codex/` branch for each feature. Commit small, validated changes. Leave integration to the overseeing chat after review.
- Keep changes within the milestone's ownership. Describe any needed shared interface changes before editing files owned by the other workstream.
- Preserve existing drive data, drafts, demo isolation, and process-death recovery. Never clear application data to make a check pass.
- Record consequential decisions and implementation status in `adrs/`. Coordinate ADR numbering before adding a new numbered record; 0009 covers metadata sync, 0010 the versioned park catalogue, 0011 mandatory offline preparation, and 0012 the default development simulation. Broader release arrival/onboarding details remain design work; no further ADR number is reserved.
- Finish a milestone with its commit IDs, behavior changes, validation evidence, remaining limitations, and any integration dependencies. Do not deploy or push as part of these milestones.
- Integration includes reviewing the diff, resolving shared decisions, running checks appropriate to the combined changes, and updating this file.

Feature chats are independent user-visible chats. Their progress is checked explicitly from the overseeing chat; this file does not establish unattended monitoring.
