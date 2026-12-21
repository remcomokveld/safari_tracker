# 0004: Timestamped community confirmations

- Date: 2026-12-15
- Status: Accepted
- Implementation: Closed-test Android/server loop implemented on `codex/sighting-confirmations`. Authenticated HTTP, two-store recovery, Compose normal/large-text and native offline/restart/reconnect checks pass. Hosted rollout remains pending the server deployment.

## Context

A sighting marker becomes less useful as time passes. Other visitors should be able to report whether they can still see the animal without implying certainty from a simple vote count.

## Decision

Provide “I can see it” and “I looked but couldn’t find it” actions in sighting details. Store these as timestamped observations associated with the original sighting.

Show when the animal was first observed and last confirmed. A failed search adds uncertainty rather than declaring the animal gone. Neither response deletes the original sighting or anyone's personal record.

Use observation time, not server receipt time, for freshness. An offline confirmation uploaded later must not appear freshly observed. Let older map markers fade and support time-based filtering.

## Consequences

Confirmation records need their own durable synchronization and duplicate handling. The UI must distinguish a user's pending observation from evidence already received by the community.

## Open questions

Confirmation eligibility, abuse prevention, marker expiry/fading rules, movement to a new location, and grouping multiple reports of the same encounter remain undecided.

## First closed-test implementation

Confirmation kinds use their Kotlin enum entry names directly in JSON (`Seen`, `NotFound`), without custom serial-name aliases.

Offer actions only for cached public sightings, including a personal sighting whose public identity has returned from the server. Demo and personal-only species have no confirmation actions. Save each explicit report durably before sharing; a stable UUID makes retrying an uncertain acknowledgement idempotent. Reports are immutable and retain their observation timestamp and distinct server receipt timestamp.

The authenticated tester identity owns retry deduplication on the server; it is not exposed in the public feed. Use the existing per-tester upload/download limits. Reject unknown parent sightings, reports predating the sighting, and observation times more than five minutes in the future. Production eligibility/moderation remains separate from this invite-only policy.

Show original sighting time, latest shared positive confirmation and latest shared unsuccessful search separately. Use typed observation times to summarize, never receipt order or vote totals. A locally queued report is labelled as waiting to share and is not presented as community-received evidence. Negative reports do not remove markers or claim that an animal has gone. Existing map filters and original marker timestamps remain unchanged in this first milestone; expiry/fading and encounter regrouping require later decisions.
