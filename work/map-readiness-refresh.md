# Map readiness after download and Back

The user reports intermittent clean-install behavior where Back from completed downloads still leaves home asking to prepare maps. Both screens already collect the same RequiredOfflineMaps state flow; there is no separate saved setup Boolean. The original refresh only copied file health onto previously published pack statuses, and independent asynchronous refresh/publication paths could overwrite one another. The exact intermittent physical-phone failure was not reproduced in the initial native run, so it is not claimed as conclusively diagnosed.

MapPreparationReadiness now serializes refresh publication, rereads native inventory after asynchronous file checks, and invalidates in-flight checks when storage fails/reopens. Download completion explicitly performs a deep refresh before acknowledging its request. A brief file-check failure for eight otherwise usable packs gets two bounded local rechecks. Genuine incomplete packs and damaged/missing dependencies still fail readiness. No DataStore flag, schema change, migration or redownload fallback is introduced.

Validation:

- All 127 feature tests, two foundation tests and 23 server tests pass (152 total, HTTP enabled, no skips); both builds and app lint pass.
- Five regressions cover fresh final status versus a cached partial snapshot, overlapping initial/completion checks, transient final file-check failure without another progress event, permanent damage/missing sections, and storage failure superseding an in-flight successful check.
- API 37 ARM emulator: an intentionally cleared profile downloaded all eight real bounded map sections with the pre-fix APK; preparation reported ready and Back correctly showed Start safari. This initial attempt did not reproduce the user's intermittent report.
- Upgraded to the corrected APK preserving that actual downloaded map store. Removed one required section through the UI and confirmed Back showed Prepare maps. Downloaded that section again; as soon as the screen reported 8/8 ready, Back showed Start safari without a restart, reset or fixture import.
- The post-download process was then terminated and reopened offline, and Start safari remained available. No test sightings or drive were created.

Physical-phone confirmation of the intermittent case remains outstanding. The fix hardens the shared readiness refresh path without weakening preparation checks or replacing saved packs.
