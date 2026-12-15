# 0003: Photo metadata and resumable uploads

- Date: 2026-12-15
- Status: Accepted
- Implementation: Planned; photo import and upload are not implemented in Android.

## Context

Users may log sightings after taking photos, including after leaving the location. Weak connections make restarting a photo upload from zero wasteful.

## Decision

Use embedded GPS and capture time as suggestions for the sighting's location and observation time. Allow review and correction. Missing metadata must not silently become the phone's current location or the import time.

Support durable partial uploads and resumption after network failures or app restarts. Track photo transfer separately from metadata synchronization, as established in ADR 0001.

## Consequences

Both the app and upload service need resumable-transfer support, persisted progress, and safe completion/retry behaviour. Photo storage and lifecycle must allow a queued upload to continue after the app closes.

On-device animal identification may later suggest a species from a photo. It remains an optional experiment, with user confirmation and correction required if adopted.

## Open questions

Upload protocol, storage provider, EXIF timezone handling, multiple-photo encounter grouping, and fallback location entry remain undecided.
