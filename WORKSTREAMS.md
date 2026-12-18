# Project coordination

This repository's ADRs are the shared source of product and architecture decisions. The overseeing chat manages priorities, cross-feature decisions, review, and integration. Feature chats implement bounded milestones in separate worktrees.

## Active milestones

| Workstream | First milestone | Ownership |
| --- | --- | --- |
| Map renderer migration | Replace Mapbox with native MapLibre, MapTiler satellite and vector fallback; bounded offline packs, isolated live-GPS demo and native phone verification (review pending) | Compose presentation, map interaction, map assets; no journal or sync changes |
| Community sightings | Local Ktor server, durable metadata sync and versioned offline park/species catalogue | Server, API contract, synchronization, local data and migrations |

Photos, resumable transfers, confirmations, and personal statistics follow these milestones. They remain recorded in the ADRs; the first community milestone handles sighting metadata only.

## Integrated milestones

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
- Record consequential decisions and implementation status in `adrs/`. Coordinate ADR numbering before adding a new numbered record; the community workstream uses 0009 for metadata sync and 0010 for the approved versioned park catalogue.
- Finish a milestone with its commit IDs, behavior changes, validation evidence, remaining limitations, and any integration dependencies. Do not deploy or push as part of these milestones.
- Integration includes reviewing the diff, resolving shared decisions, running checks appropriate to the combined changes, and updating this file.

Feature chats are independent user-visible chats. Their progress is checked explicitly from the overseeing chat; this file does not establish unattended monitoring.
