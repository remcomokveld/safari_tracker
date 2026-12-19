# Two-person beta integration

The overseeing branch consolidates previously validated source through `2c04969` with current coordination history as merge checkpoint `3988682`. Local `main` was fast-forwarded to this checkpoint. The fetched remote main is `b766144` and is an ancestor; no push or deployment occurred.

The resulting app source matches the previously delivered expedited-download APK; differences from that feature checkpoint are workflow/coordination notes. Conflicts retain the tested map-render-gated splash, current required-preparation implementation, complete artwork notes and private Google Drive delivery rule.

Consolidated baseline checks pass: debug build, app lint, 103 feature tests (one opt-in HTTP test skipped), and 20 server tests (three opt-in socket tests skipped). The check log is `/private/tmp/safari-beta-baseline.log`. These checks do not establish physical-device background behavior or two-phone acceptance.

The existing map/logging feature chat owns `codex/community-map`, based on `3988682`, including durable sighting identity, cached public-feed projection, map presentation, migration tests and ADR 0014. The overseeing branch owns a separate two-client HTTP acceptance test, integration review and final ARM-only APK delivery. Shared read API: `SafariDataSource.getMapSightings(): Flow<List<Sighting>>`, with a durable `Sighting.id`; personal journal streams remain separate for camera behavior.

Physical two-phone acceptance remains a follow-up requiring two available devices. Automated independent stores and a loopback Ktor server verify storage/protocol/presentation data flow, not real Android scheduling, Keystore provisioning, GPS or radio transitions.
