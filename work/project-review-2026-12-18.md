# Project review — 2026-12-18

## Verified checkpoint

Reviewed repository state, the latest feature-chat results, merged Git history, and Railway deployment status. The local main checkout was clean but behind the already merged remote main; fast-forwarded it from `ac460dc` to `331dd33`. No feature branch was merged, pushed, or deployed during this review.

On merged main, the debug APK builds. The feature suite reports 74 passing tests; the server suite reports 20 passing tests and three skipped opt-in socket tests. The feature HTTP integration test ran with `COMMUNITY_HTTP_TEST=1`; the server task retained its earlier skipped socket-test results. This checkpoint does not establish end-to-end two-phone behavior, production readiness, or new native/device validation.

Railway reports deployment `14af3cbc-7e07-4ae6-a8c6-19e533fc71d5` successful from `331dd33`, using the existing private-testing service. A direct health probe was not completed: elevated command approval review timed out, the browser fetch could not access the endpoint, and the sandbox curl fallback could not resolve its hostname. Deployment status is verified; live HTTP health was not independently verified in this review.

## Implemented and merged

- Local sighting capture, horizontal animal picker, recent 30-minute route selection with Show earlier, full active-drive track, and durable drive/draft recovery.
- Adaptive portrait/landscape/compact presentation, prominent current location, constrained full-park overview, outside-park visual scrim, and isolated recorded-drive demos.
- Native MapLibre replacement, optional MapTiler satellite and vector fallback, bounded offline-map experiments, and an isolated live-GPS demo that offsets real movement into Kruger. Native/offline/recovery evidence is recorded in the map workstream notes; this review did not repeat those device checks.
- Ktor metadata server and client, transactional outgoing queue, idempotent publishing, incremental offline cache, and fixed public-species policy enforced on client and server.
- Shared versioned park/species catalogue with a durable last-good cache, plus invite-only testing access and hosted debug configuration. Release synchronization remains disabled.

## Ready for review, not merged

`codex/minimal-sighting-details` is two commits ahead of remote main: `b6f592c` and `35e6416`. The detail sheet retains the animal, a quiet time/day label, and close control; it removes calendar dates and coordinates. Today shows local HH:mm, yesterday shows Yesterday, and older sightings show N days ago. The feature chat reports a passing build, 75 passing feature tests with one skipped, and inspected Compose previews. Native verification of this small follow-up was unavailable. Review and integrate this separately from broader work.

## Important product gaps

- The main map still consumes personal/demo sightings only. Community data can synchronize into the cache but is not presented there. This is the largest remaining gap against the original sharing goal.
- Outside the park, the current controls present an outside-park message and Wishlist; without permission they present an Enable location prompt. A deliberate first-use, exploration, and learning flow is not implemented. An unknown location must remain distinct from a confirmed outside-park location.
- Offline download controls live in secondary demo/map-preview surfaces and use bounded evaluation regions. Proven cold-offline rendering of those packs is not a complete normal-user download/preparation experience or full-park detail coverage.
- Android Keystore/provisioning, background scheduling, and two-device hosted exchange still need coordinated device acceptance checks. Automated persistence tests and demo recovery checks cover important parts, not the whole journey.
- Photos/EXIF, resumable photo transfer, timestamped confirmations, personal statistics, and local animal recognition remain later work. AAOS is an intended target; automotive architecture/runtime validation remains open.

## Recommended next milestone: a usable two-person beta

1. **Complete the community-map loop.** Display cached community observations through the existing map and time filters. Keep stable identities and a durable relationship to an author's local observation so an upload/download round trip does not create two markers. Preserve personal sightings, demo isolation, and observation-time freshness. New arrivals should not interrupt map browsing. Acceptance: one tester logs offline, reconnects, another tester sees one marker, and both retain appropriate records after restart/offline use. Rhino/personal observations stay off the shared map.
2. **Make arrival and learning useful.** Open to an explorable Kruger map whether inside, outside, or location-unknown. Offer a clearly isolated practice drive and brief, contextual teaching around choosing an animal, adjusting its observation location/time, and saving. Request location when starting a real drive calls for it. Retain the park eligibility rule for real drive recording unless explicitly changed. Existing recorded-route demo state is a good basis for practice; live-GPS developer tooling is not required for a first-use lesson. Avoid a mandatory tutorial carousel or repeated blocking prompts.
3. **Require offline preparation before a real safari.** Updated by the user after the review: preparation must be a required setup step, not merely discoverable. Include understandable coverage, storage, progress, interruption/resume, and removal in the first-use flow. Starting a real safari requires verified local readiness; subsequent starts work offline without requiring a fresh download. Browsing and practice remain available during setup. Map loss must not interrupt an active drive or saving sightings. Decide the required coverage/detail/provider limits before promising readiness; keep routine offline recording silent. See ADR 0011.

Treat these as bounded follow-ups, with community feed presentation and onboarding in the two existing feature chats. Agree file ownership before both touch home/map presentation. ADR 0011 records mandatory offline preparation; broader arrival/onboarding details remain design work. ADRs 0009/0010 remain the metadata/catalogue decisions. Do not launch another chat just to duplicate the coordination role.

After the above, add the Still there? confirmation loop, then photo import/EXIF and resumable uploads as a distinct milestone. Personal statistics can follow from the durable journal. Keep AI recognition and automotive implementation behind a dependable phone experience.
