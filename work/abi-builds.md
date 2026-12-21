# Optional APK ABI selection

The user's updated policy replaces the earlier ARM32/ARM64-only default: ordinary app builds package all native ABIs available from dependencies. `-Psafari.abi=<abi>` selects one ABI. Every requested APK upload must explicitly pass `-Psafari.abi=arm64-v8a` for Pixel 8 and verify the archive contains exactly that native ABI before private Google Drive upload. AGENTS.md and app/README.md record the required command; older milestone notes describe historical packaging.

Implemented on `codex/configurable-abis`, stacked on species-picker checkpoint `987ad3b`. `providers.gradleProperty("safari.abi")` is read during configuration, so both its absence and selected value are tracked inputs. No filter is installed when absent. Accepted values are armeabi-v7a, arm64-v8a, x86 and x86_64; invalid/empty values fail with an actionable configuration error. DefaultConfig applies equally to debug and release. No custom task, environment lookup, application ID, runtime or database change is introduced.

## Verification

All builds ran with `--configuration-cache --configuration-cache-problems=fail`.

- Default debug and release assembly passed; both ZIPs contain arm64-v8a, armeabi-v7a, x86 and x86_64. Repeating the same task set reused the configuration cache. Logs `/private/tmp/safari-maplibre/abi-default-{build,reuse}.log`; archive results `abi-default-archives.json`.
- Debug/release builds with explicit `-Psafari.abi=arm64-v8a` passed; both archives contain only arm64-v8a. Repeated selected-ABI builds reused the cache (`abi-pixel8-{build,reuse,final,final-reuse}.log`).
- Removing the property recalculated configuration because the tracked value changed, restored all four ABIs in both archives, and a subsequent unchanged build reused the cache (`abi-restore-default.log`, `abi-default-restored-reuse.log`). Switching back to arm64-v8a again produced only that ABI. Changing an input is expected to invalidate configuration; it does not promise reusing a previous cache entry with a different ABI value.
- `-Psafari.abi=invalid` was rejected before task execution with the expected Unsupported safari.abi message (`abi-invalid.log`).
- APK ZIP integrity was checked alongside ABI sets. No device data was touched and no APK was uploaded for this build-configuration-only request. No application unit tests were added or rerun: actual packaging/cache behavior directly verifies the change.

No push, PR or main integration performed. Preserve the species-picker branch separately; this stacked branch carries its source plus the ABI policy follow-up. Future upload requests must rebuild with the explicit Pixel 8 argument rather than copying a potentially universal artifact from a prior default build.
