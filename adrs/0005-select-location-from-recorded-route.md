# 0005: Select sighting time and location from the recorded route

- Date: 2026-12-15
- Status: Accepted
- Implementation: Android picker, route preview, stop navigation, and local saving implemented for the active safari. The home map renders the complete recorded track and provides a fit-drive action.

## Context

A user may notice an animal first and record it later. Selecting a historical location from their journey is easier than manually positioning a map pin.

## Decision

Pair a route map with a time slider. Default the recording picker to the most recent thirty minutes, with “Show earlier” expanding the range by thirty minutes and a shortcut back to the recent range. The home map continues to show the complete current drive. Moving the slider selects an observation time and its corresponding location together. Start a new immediate sighting at the latest recorded position.

Highlight periods spent approximately in one place for at least five minutes. Stops are tappable and support previous/next navigation. A stop suggests a useful location; it is not evidence of an animal.

Show recording gaps explicitly and do not interpolate a precise location across them. Render all recorded segments on the home map as well; frame the whole drive on entry and offer “Fit drive” after browsing. New GPS samples extend the track without repeatedly resetting the user’s camera. For photo import, use the photo's capture time to find the matching point on the track; embedded photo GPS takes precedence when available and the route can assist correction.

## Consequences

Stop detection must tolerate GPS jitter without treating slow movement or missing samples as a long stop. Selected time must remain stable as additional route points arrive.

Current implementation defaults are a 50-metre radius from the stop's first sample and a recording-gap limit of two minutes. These are provisional engineering thresholds, not settled product requirements. Saving requires a known or interpolated location; selection inside a gap is blocked for now.

## Open questions

Tune thresholds using actual park tracks. Historical trips, manual fallback location entry, time ranges for encounters, and GPS accuracy weighting remain undecided.

## Implementation notes — 2026-12-16

The capture form uses separate list items for the route map, timeline/range controls, and location/stop controls. Short windows use a 128 dp route preview and tighter spacing, with Save remaining outside the scrolling content. The route preview refits when its measured size or density changes. Animal, absolute time, and lookback range continue to use the existing durable draft contract; resizing does not select a different draft or reset input.
