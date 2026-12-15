# 0004: Timestamped community confirmations

- Date: 2026-12-15
- Status: Accepted
- Implementation: Interactive concept only; Android and server support are planned.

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
