# 0002: Species determines public visibility

- Date: 2026-12-15
- Status: Accepted
- Implementation: The seven-species catalog is enforced on the client and development server for metadata publishing (ADR 0009).

## Context

The shared map should surface useful wildlife sightings automatically. Users should not need to choose a sharing setting for each observation.

## Decision

Use a fixed public-species list. Sightings of animals on that list always share to the community map; sightings of all other animals remain personal. There is no per-sighting sharing toggle.

The initial agreed public list includes lion, leopard, elephant, buffalo, cheetah, African wild dog, and serval. Rhino is excluded and its sighting location must not be published.

Do not place a prominent sharing notice in the recording form. Visibility follows the selected species, with a quiet community/personal label where useful after saving or in details.

## Consequences

The eventual server must enforce visibility as well as the client. Publishing photos and their embedded location metadata must obey the same policy. The product needs a discoverable explanation of species-based visibility outside the quick recording flow.

## Open questions

ADR 0009 implements the initial public catalog as explicit IDs on both sides, checked against the bundled animal list in tests. ADR 0010 adds a server-owned, cached reference catalogue while retaining this explicit public-list safety limit. Changes to the publishing policy and treatment of previously recorded sightings after such a change remain undecided.
