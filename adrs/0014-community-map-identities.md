# 0014: Durable community-map identity and offline projection

- Status: Accepted
- Compatibility policy: Superseded by [ADR 0015](0015-current-schema-only-during-development.md). Migration/backfill details below describe historical work that has been removed.
- Date: 2026-12-19
- Implementation: Integrated into the consolidated main baseline through `d6b1f74` with strengthened recovery checks `e0c9526` and independent real-HTTP acceptance `30e6abd`. All 108 feature tests and 23 server tests pass with HTTP tests enabled; debug/release builds and lint pass. Physical two-phone acceptance remains pending.

## Decision

Present the cached public feed alongside personal sightings without a network requirement. Keep the journal and map projection separate. New public-species saves transactionally persist a explicit local INTEGER PRIMARY KEY AUTOINCREMENT/public UUID relation with the personal row and outgoing snapshot. Keep that relation after acknowledgement. Exclude cached rows with a proven local relation; never deduplicate observations by species/time/coordinates. Marker identities survive reopen, and two explicitly separate observations remain separate even with identical values.

Migration preserves all existing rows, copies their old rowids into explicit AUTOINCREMENT local IDs and recreates the unique operation index, then adds the relation table. Before upload acknowledgement or projection, recover a legacy relation only when one unmatched pending outgoing snapshot matches exactly one unmatched local record by typed observation time, species and coordinates, with no other identical pending snapshot. Cached records alone cannot prove authorship; historical acknowledged records without a link may appear twice. Ambiguous records remain intact and are not silently merged or republished.

Resolve species against the current durable catalogue. Skip unknown IDs safely; exclude non-public species from incoming map projection even if an invalid old cache contains them. Personal sightings remain visible locally. Use observation timestamps for existing filters/age labels, never receipt timestamps. Isolated demo state retains its own feed.

Community updates change markers only. Camera fitting depends on existing personal-save/drive/resize controls rather than the combined feed. No server protocol, sync scheduling, photo, confirmation or onboarding change is introduced.

## Validation

Storage reopen, additive migration, rollback, uncertain acknowledgement, distinct same-value observations, unknown catalogue IDs, personal-species exclusion, observation-time filtering and two independent stores/transport must exercise the final projection. Physical two-phone acceptance is separate from automated or emulator checks.


## Implementation evidence

The additive schema version 5 migrates every existing sighting to an explicit AUTOINCREMENT local ID, preserving old rowids as initial IDs and rebuilding the operation-id index. This avoids hidden-rowid renumbering during VACUUM. New public saves commit their local/public relation and outgoing snapshot atomically; acknowledgement removes only the outgoing snapshot. Legacy recovery examines the entire pending set, not the 100-row upload page.

`SafariDataSource.getMapSightings()` returns offline `Sighting` models with nonnull stable map IDs. Personal journal APIs remain separate; unknown catalogue IDs are skipped safely in both. Default real/debug safari state exposes the combined stream while legacy demo state defaults to its own isolated feed. The initial map snapshot uses the same projection as rendered content; personal-only save signals retain camera behavior independently of incoming feed changes.

Full feature tests, debug/release builds and lint pass (107 tests: 106 passed, one opt-in HTTP test skipped). Follow-up targeted tests pass with a gapped local ID/VACUUM case and legacy ambiguity beyond the upload-page boundary; failed outbox writes also leave no ownership link. See `work/two-person-beta.md`. Independent real Ktor HTTP acceptance is owned by the overseeing integration chat and is not claimed by these fake-transport tests.
