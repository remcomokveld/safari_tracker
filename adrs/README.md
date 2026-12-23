# Architecture and design decisions

This directory records the product, UX, and technical decisions for Safari Tracker.
An **Accepted** decision describes the intended direction; it does not mean the feature is implemented. Each record states its implementation status separately.

| ADR | Decision | Status |
| --- | --- | --- |
| [0001](0001-local-first-community-sightings.md) | Local-first recording with a server-backed community map | Accepted |
| [0002](0002-species-determines-public-visibility.md) | Species determines public visibility | Accepted |
| [0003](0003-photo-metadata-and-resumable-uploads.md) | Photo metadata and resumable uploads | Accepted |
| [0004](0004-timestamped-sighting-confirmations.md) | Timestamped community confirmations | Accepted |
| [0005](0005-select-location-from-recorded-route.md) | Select sighting time and location from the recorded route | Accepted |
| [0006](0006-animal-icons-and-quiet-sync.md) | Animal icons and quiet background syncing | Accepted |
| [0007](0007-isolated-on-device-demo-mode.md) | Isolated on-device demo mode | Accepted |
| [0008](0008-durable-drive-and-draft-recovery.md) | Durable drive and draft recovery | Accepted |
| [0009](0009-community-metadata-sync.md) | Development metadata server and durable community sync | Accepted |
| [0010](0010-versioned-park-catalogue.md) | Versioned park catalogue with offline caching | Accepted |
| [0011](0011-mandatory-offline-preparation.md) | Mandatory offline preparation before a real safari | Accepted |
| [0012](0012-default-development-drive-simulation.md) | Default Skukuza development location and foreground drive simulation | Accepted |
| [0013](0013-durable-offline-downloads.md) | Durable user-requested offline map downloads with WorkManager | Accepted |
| [0014](0014-community-map-identities.md) | Durable community-map identity and offline projection | Accepted |
| [0015](0015-current-schema-only-during-development.md) | One current schema during early development | Superseded by 0020 |
| [0016](0016-foreground-transfer-execution.md) | Foreground transfers independent of WorkManager entry points | Accepted |
| [0017](0017-datastore-for-non-database-state.md) | DataStore for app-owned non-database state | Accepted |
| [0018](0018-incremental-multiplatform-adoption.md) | Incremental multiplatform adoption | Accepted |
| [0019](0019-shared-build-conventions.md) | Shared build conventions and declarative modules | Accepted |
| [0020](0020-development-storage-schema-namespaces.md) | Shared storage schema namespace for development builds | Accepted |
| [0021](0021-sighting-map-visibility-window.md) | Rolling 48 hour sighting map visibility | Accepted |

## Keeping these records current

- Add an ADR when we agree on a consequential architecture, data, or UX decision. Routine implementation details do not need one.
- Copy [template.md](template.md), use the next four-digit number and a descriptive filename, and add it to this index.
- Use **Proposed** while a choice is being explored and **Accepted** once agreed. Mark an abandoned proposal **Rejected**.
- If an accepted decision changes, write a new ADR and link both records; mark the old one **Superseded by ADR NNNN**. Preserve why the original decision was made.
- Keep implementation status and open questions current without rewriting the original rationale.

On-device animal identification remains a possible future experiment, not an accepted implementation commitment. It should have its own ADR if we decide to pursue it.
