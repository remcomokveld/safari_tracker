# 0014: Durable community-map identity and offline projection

- Status: Accepted
- Date: 2026-12-19
- Implementation: In progress on codex/community-map.

## Decision

Present the cached public feed alongside personal sightings without a network requirement. Keep the journal and map projection separate. New public-species saves transactionally persist a explicit local INTEGER PRIMARY KEY AUTOINCREMENT/public UUID relation with the personal row and outgoing snapshot. Keep that relation after acknowledgement. Exclude cached rows with a proven local relation; never deduplicate observations by species/time/coordinates. Marker identities survive reopen, and two explicitly separate observations remain separate even with identical values.

Migration preserves all existing rows, copies their old rowids into explicit AUTOINCREMENT local IDs and recreates the unique operation index, then adds the relation table. Before upload acknowledgement or projection, recover a legacy relation only when one unmatched pending outgoing snapshot matches exactly one unmatched local record by typed observation time, species and coordinates, with no other identical pending snapshot. Cached records alone cannot prove authorship; historical acknowledged records without a link may appear twice. Ambiguous records remain intact and are not silently merged or republished.

Resolve species against the current durable catalogue. Skip unknown IDs safely; exclude non-public species from incoming map projection even if an invalid old cache contains them. Personal sightings remain visible locally. Use observation timestamps for existing filters/age labels, never receipt timestamps. Isolated demo state retains its own feed.

Community updates change markers only. Camera fitting depends on existing personal-save/drive/resize controls rather than the combined feed. No server protocol, sync scheduling, photo, confirmation or onboarding change is introduced.

## Validation

Storage reopen, additive migration, rollback, uncertain acknowledgement, distinct same-value observations, unknown catalogue IDs, personal-species exclusion, observation-time filtering and two independent stores/transport must exercise the final projection. Physical two-phone acceptance is separate from automated or emulator checks.
