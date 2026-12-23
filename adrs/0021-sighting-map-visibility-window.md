# 0021: Rolling 48 hour sighting map visibility

- Date: 2026-12-23
- Status: Accepted
- Implementation: The community response supplies the visibility window, which the client stores and applies to map markers.

## Context

Older sightings crowd the map and can be mistaken for current animal locations. The journal and synchronization records also serve as a durable history.

## Decision

The server defines a rolling visibility window, initially 48 hours, and includes it as a duration in every community page. Show sightings observed within that window, including the boundary, on the map. Apply the same window to the server's sighting feed and to the client map, including offline cached and personal sightings. Use the original observation time; confirmations do not extend visibility. Future observations are not visible, and the server rejects new sightings dated after its clock.

## Consequences

The client persists the window for offline use and calculates marker visibility locally. Before the first successful sync, the map asks the user to connect to obtain the window. When the window changes, the client restarts the sighting feed from the beginning to include any newly visible records. The personal journal and stored synchronization data remain intact.

## Open questions

None.
