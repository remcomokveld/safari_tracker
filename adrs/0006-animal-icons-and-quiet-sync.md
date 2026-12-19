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

## Implementation notes — community sync status

The user requested visible sync indicators. The home header now provides a compact community-sync action beside Offline maps, with distinct icons for offline, queued, syncing, synced, retry and access-attention states, plus a badge showing all sightings waiting to share. Tapping it shows pending uploads, the last durable community refresh, and applicable retry/access actions. Running state comes from WorkManager rather than connectivity alone. Manual sync respects offline state, active work and server retry deadlines. Isolated practice keeps this real-community indicator hidden. There are no new recording-form notices, sharing toggles, schema changes, migrations or background schedulers.

## Implementation notes — 2026-12-16

Short home windows combine the park title and compact demo controls into one row. The map consumes safe drawing insets, leaves a separate attribution strip below floating drive actions, and places Fit drive beside a horizontally scrollable filter list. Drive fitting reserves more vertical room for overlays on short maps. The existing full-park minimum zoom and center constraints remain unchanged.

Native verification exposed a marker crash: Mapbox's Compose annotation host was measured before a view-tree lifecycle owner existed. Sighting annotations now supply lifecycle and saved-state owners before attachment, inherit the parent composition, report their measured size, and explicitly dispose their compositions when removed. Labels sit below their coordinates with clearance for the latest-location dot. This is a presentation compatibility fix, with no storage or synchronization interface change.

The home map dims the area outside the Kruger boundary with a 40% black scrim, leaving the park's imagery clear. The inverse boundary fill sits below drive geometry and location layers, so tracks, the latest position, sighting markers, and map controls retain their prominence. This replaces the previous faint fill inside the park. Camera constraints are unchanged.

## Implementation notes — MapLibre evaluation

A separate read-only demo comparison evaluates MapLibre Compose with OpenFreeMap vector tiles based on OpenStreetMap. The normal app continues using Mapbox. This is an experiment, not a renderer replacement decision. It reuses the sample route and animal icon vocabulary, draws the outside-park scrim, recalculates camera fitting on resize, and keeps center-only park constraints after zooming.

The prototype owns a separate durable map-download database and two bounded packs: park overview through zoom 11 and sample-drive detail through zoom 14. Its bundled vector-only Liberty style uses a single font stack to stay within provider download limits. Real sightings and drafts are not accessed. See `work/maplibre-prototype.md` for validation and remaining decisions. AAOS and Android Auto support are not established by this experiment.

The renderer evaluation also includes a separate MapTiler SDK Offline Pack API trial. A bounded satellite pack survives pause/restart/resume and renders through MapTiler's SDK after a cold airplane-mode start. This uses a WebView-backed renderer and SDK-managed local pack server. It is a basemap-only evaluation; normal rendering and agreed home camera behavior remain unchanged. A full renderer replacement is still an open architecture decision.

The evaluation now also verifies MapTiler satellite downloads through MapLibre's own offline storage, retaining the native route and animal overlays. Full glyph downloads exceeded the trial size budget; the satellite runtime limits label scripts to Latin/Greek/Cyrillic through the supported resource-provider API. Cold airplane-mode rendering passed with the bounded pack. This remains an isolated renderer evaluation, not a main renderer migration.

## Implementation notes — accepted MapLibre migration

Following the renderer comparison, the user chose to remove Mapbox. The Android home and sighting-route maps now use native MapLibre Compose. Home uses MapTiler satellite when a client key is configured and OpenFreeMap vector tiles otherwise; the route selector uses vector tiles. Mapbox SDK dependencies, authenticated Maven access, token resource, annotations, and coordinate conversion helpers are removed. The preceding evaluation notes describe historical checkpoints.

The full-park minimum zoom, pan lock at that level, center bounds after zooming, resize fitting, outside-park scrim, full drive track, prominent latest position, filters, and animal details remain. Attribution sits outside floating controls. Native rendering and recovery checks are recorded in `work/remove-mapbox.md`. Stored waypoint fields, database schemas, repositories, and synchronization contracts are unchanged.

Existing bounded native offline packs are reused by the main maps. Satellite label downloads retain the evaluated Latin/Greek/Cyrillic script limit. Arbitrary-area offline download UX, automotive runtime support, and distribution remain separate decisions. The migration is on a feature branch pending coordinated integration.

## Implementation notes — minimal sighting details

The detail sheet now keeps the animal name, one quiet temporal label and an accessible close icon. It omits the redundant personal-sighting label, “Seen” prefix and calendar date. Today's sightings show local HH:mm; the previous local calendar day shows “Yesterday”; older sightings show a pluralized number of days ago. Local calendar comparisons account for midnight and daylight-saving changes. Timestamps and saved observations are unchanged.


## Implementation notes — dense maps and species filtering

The zoomed-out map now uses counted, tappable groups for nearby visible observations rather than dropping overlapping markers. Zooming naturally separates groups; their scrollable sheet retains each observation, including distinct records at an identical location. A group offers an explicit Zoom in action; grouping and filtering never trigger a camera refit. Single-species groups retain an animal icon, and individual observations keep the existing icon/age/detail vocabulary.

A searchable, multi-select species sheet complements the existing observation-time filters. All species clears the selection; no-result state offers Show all sightings. The filter is transient saved UI state, not a visibility/publishing policy or a journal change. The current catalogue supplies choices. No storage, SDK/provider, community protocol or sharing controls change. Implementation and native/preview evidence are recorded in `work/map-clusters-species.md`.


The user refined the species picker to prioritize Big Five, then large cats, then other large mammals; remaining species follow. Each species appears once, with lion/leopard kept in Big Five and both rhino species included there. Search retains the section order and hides empty sections. The Species map control uses opaque theme surfaces/selected colours matching the time controls. This does not change species publishing policy.


The large-mammal picker section now uses a conservative explicit priority list rather than the catalogue's coarse LargeMammal type, which also includes mongooses, hares and other smaller animals. It contains giraffe, hippo, zebra, wildebeest and the larger antelopes; all remaining mammals use the neutral Other mammals section. Unknown/new catalogue IDs default there rather than being promoted by the coarse type. This is presentation ordering, not a new biological size taxonomy or a publishing-policy change.
