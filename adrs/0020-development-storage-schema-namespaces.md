# 0020: Shared storage schema namespace for development builds

- Status: Accepted
- Implementation: Implemented in the Android application graph and shared storage providers.

## Context

Early development changes to SQLDelight and DataStore schemas can make existing
files incompatible. SQLite does not detect a changed SQLDelight schema when
its database version stays the same. DataStore values and database rows can
also refer to one another.

## Decision

Generate a SHA-256 hash from the DataStore JSON schemas and SQLDelight source
files in the application and the projects on its runtime dependency graph.
Library conventions publish schema manifests as Gradle variants. The
application convention includes its own manifest and, for each Android
variant, selects schema manifests from the projects in that
variant's resolved runtime graph. Test dependencies and unrelated projects do
not contribute. Use the same hash in SQLite and
ordinary DataStore filenames in development builds. The application supplies
the namespace through Metro. Release builds keep their existing filenames.

This supersedes [ADR 0015](0015-current-schema-only-during-development.md) for development file naming. Only the current schemas
are maintained. Migrations and legacy backfills remain outside the development workflow. The existing schema checks remain responsible for detecting
a stale checked in DataStore schema.

Encrypted community credentials keep their existing file and Keystore
identity. Media content and SDK managed storage keep their existing locations.

## Consequences

A changed schema starts a fresh set of development database and DataStore
files. Existing files remain on disk, including when switching branches.
SQLDelight query edits also change the hash because queries share source files
with table definitions. Projects contribute files under `schemas/**/*.json` and
`src/**/*.sq`. Empty manifests do not affect the hash. The scheme can reset unrelated ordinary state when
any schema in the variant's runtime graph changes. Variants with different
schema inputs can have different storage namespaces.

Normal restarts with the same schema continue to reopen the same files.
Process death recovery remains a requirement within a schema generation.

## Open questions

Cleanup of old development files can be added if disk usage becomes a concern.
