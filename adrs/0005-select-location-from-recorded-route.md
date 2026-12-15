# 0005: Select sighting time and location from the recorded route

- Date: 2026-12-15
- Status: Accepted
- Implementation: Android picker, route preview, stop navigation, and local saving implemented for the active safari.

## Context

A user may notice an animal first and record it later. Selecting a historical location from their journey is easier than manually positioning a map pin.

## Decision

Pair a route map with a time slider. Moving the slider selects an observation time and its corresponding location together. Start a new immediate sighting at the latest recorded position.

Highlight periods spent approximately in one place for at least five minutes. Stops are tappable and support previous/next navigation. A stop suggests a useful location; it is not evidence of an animal.

Show recording gaps explicitly and do not interpolate a precise location across them. For photo import, use the photo's capture time to find the matching point on the track; embedded photo GPS takes precedence when available and the route can assist correction.

## Consequences

Stop detection must tolerate GPS jitter without treating slow movement or missing samples as a long stop. Selected time must remain stable as additional route points arrive.

Current implementation defaults are a 50-metre radius from the stop's first sample and a recording-gap limit of two minutes. These are provisional engineering thresholds, not settled product requirements. Saving requires a known or interpolated location; selection inside a gap is blocked for now.

## Open questions

Tune thresholds using actual park tracks. Historical trips, manual fallback location entry, time ranges for encounters, and GPS accuracy weighting remain undecided.
