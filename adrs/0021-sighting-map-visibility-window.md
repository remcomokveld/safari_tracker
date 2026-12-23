# 0021: Rolling 48 hour sighting map visibility

- Date: 2026-12-23
- Status: Accepted
- Implementation: The community feed and client map apply the rolling window using observation time.

## Context

Older sightings crowd the map and can be mistaken for current animal locations. The journal and synchronization records also serve as a durable history.

## Decision

Show sightings observed within the past 48 hours, including the boundary, on the map. Apply the same window to the server's sighting feed and to the client map, including offline cached and personal sightings. Use the original observation time; confirmations do not extend visibility. Future observations are not visible, and the server rejects new sightings dated after its clock.

## Consequences

The map expires markers as time passes, even without a network connection. The personal journal and stored synchronization data remain intact. The map's widest time filter is the last 48 hours.

## Open questions

None.
