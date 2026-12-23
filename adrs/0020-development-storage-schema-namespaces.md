# 0020: Shared storage schema namespace for development builds

- Status: Accepted
- Implementation: Implemented in the Android application graph and shared storage providers.

## Context

Early development changes to SQLDelight and DataStore schemas can make existing
files incompatible. SQLite does not detect a changed SQLDelight schema when
its database version stays the same. DataStore values and database rows can
also refer to one another.

## Decision

Generate one SHA-256 hash from the checked in DataStore JSON schema and the
SQLDelight source files in the Safari feature. Use the same hash in SQLite and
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
with table definitions. The scheme can reset unrelated ordinary state when
any included schema changes.

Normal restarts with the same schema continue to reopen the same files.
Process death recovery remains a requirement within a schema generation.

## Open questions

Cleanup of old development files can be added if disk usage becomes a concern.
