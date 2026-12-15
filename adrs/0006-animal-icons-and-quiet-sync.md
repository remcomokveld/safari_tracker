# 0006: Animal icons and quiet background syncing

- Date: 2026-12-15
- Status: Accepted
- Implementation: Animal picker, local sighting markers, time filters, and detail sheets implemented in Android; community synchronization remains planned.

## Context

The map needs to be scannable, and logging should require little effort. Reliable offline behaviour is a product capability that should work quietly rather than dominate the interface.

## Decision

Use distinguishable animal icons for map markers instead of persistent animal-name labels. Keep compact age indicators; tapping a marker reveals names and sighting details.

Frame the full Kruger boundary when no drive is active. Use that size-dependent view as the home map's minimum zoom. At minimum zoom, keep the park centered and disable panning; after zooming in, allow panning while keeping the camera center within the park's geographic bounding box. Recalculate the minimum when the map is resized.

Select an animal using a horizontally scrollable list, with an icon above its name and a clear selected state. Keep the same icon vocabulary across selection and the map.

Avoid routine “save now, share later” reassurance, prominent offline banners, or sharing choices in the recording form. A successful local save is simply “Sighting saved.” Keep map freshness visible and transfer details available through a secondary action; surface failures when the user must act.

## Consequences

Icons need accessible animal names and must remain distinguishable without colour alone. The current Android catalogue uses dedicated icons for featured species and rhinos, with a generic animal icon for species that do not yet have artwork.

## Open questions

The complete icon set, marker clustering, catalogue search for less common animals, and final sync-activity presentation remain undecided.
