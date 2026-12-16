# 0001: Local-first recording with a server-backed community map

- Date: 2026-12-15
- Status: Accepted
- Implementation: Local saving exists for active safaris; saved sightings remain visible on the map after a safari ends. Development metadata server, durable outgoing queue and incremental offline cache are implemented in ADR 0009; community-map presentation integration remains planned.

## Context

Safari Tracker is intended for eventual Play Store release. Recording sightings and sharing them with others are the primary use cases. National parks often have poor connectivity, so recording must remain dependable without a server connection.

## Decision

Save sightings durably on the device before attempting synchronization. A server distributes public sightings to other users' maps. Phones cache downloaded sightings for use without connectivity and synchronize pending changes when connectivity returns.

Publish sighting metadata independently of photo transfer. A large or interrupted photo upload must not delay the animal, observation time, and location reaching the community map.

A recorded drive is useful context for a sighting, rather than the long-term product's prerequisite for logging one. The current implementation still requires an active safari.

## Consequences

We need persistent outgoing work, safe retries without duplicate public sightings, and a way to fetch community changes incrementally. The community map can be stale offline; observation time and last refresh time must remain distinguishable.

Cached sighting data and offline base maps are separate capabilities. Supporting the former does not establish support for the latter.

## Open questions

ADR 0009 defines development-server technology and immutable metadata retry behavior. Production technology, authentication, editable-record conflict resolution, base-map downloads, and retention remain undecided. Personal summaries and species statistics should eventually work from locally available records.
