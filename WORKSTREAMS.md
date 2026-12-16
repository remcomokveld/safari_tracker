# Project coordination

This repository's ADRs are the shared source of product and architecture decisions. The overseeing chat manages priorities, cross-feature decisions, review, and integration. Feature chats implement bounded milestones in separate worktrees.

## Active milestones

| Workstream | First milestone | Ownership |
| --- | --- | --- |
| Community sightings | A local development server and durable metadata synchronization, with fixed species visibility, idempotent publishing, and incremental downloads | Server, API contract, synchronization, local data and migrations |
| Map and logging UX | Make home and sighting capture comfortable in landscape and compact windows, preserving map framing and durable input | Compose presentation, map interaction, UI resources and previews |

Photos, resumable transfers, confirmations, and personal statistics follow these milestones. They remain recorded in the ADRs; the first community milestone handles sighting metadata only.

## Automotive targets

The product also targets Android Automotive OS (AAOS), with Android Auto under consideration. Landscape and compact-window support is foundational work, not automotive validation. Future presentation milestones must consider car displays and vehicle UX restrictions explicitly.

Coordinate the intended parked/in-motion feature set, supported car-app category and distribution route before selecting the automotive architecture. Android Auto is a projected, host-rendered experience and cannot reuse the Compose activity directly. A shared Car App Library presentation may serve both platforms where the category and flows qualify. These architecture choices remain open; no ADR number is allocated here.

## Working agreements

- Read `AGENTS.md` and relevant ADRs before starting. Inspect the current checkout rather than assuming another chat's state is present.
- Use a separate worktree and `codex/` branch for each feature. Commit small, validated changes. Leave integration to the overseeing chat after review.
- Keep changes within the milestone's ownership. Describe any needed shared interface changes before editing files owned by the other workstream.
- Preserve existing drive data, drafts, demo isolation, and process-death recovery. Never clear application data to make a check pass.
- Record consequential decisions and implementation status in `adrs/`. Coordinate ADR numbering before adding a new numbered record; the community workstream has the next available slot, 0009.
- Finish a milestone with its commit IDs, behavior changes, validation evidence, remaining limitations, and any integration dependencies. Do not deploy or push as part of these milestones.
- Integration includes reviewing the diff, resolving shared decisions, running checks appropriate to the combined changes, and updating this file.

Feature chats are independent user-visible chats. Their progress is checked explicitly from the overseeing chat; this file does not establish unattended monitoring.
