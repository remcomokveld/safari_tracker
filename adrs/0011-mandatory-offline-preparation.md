# 0011: Mandatory offline preparation before a real safari

- Date: 2026-12-18
- Status: Accepted
- Implementation: Product requirement agreed; required preparation and drive-start readiness checks are not implemented. Existing bounded map downloads remain evaluation tooling.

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
