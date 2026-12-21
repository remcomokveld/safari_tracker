# 0017: DataStore for app-owned non-database state

- Status: Accepted
- Implementation: Implemented. Both builds, app lint and 147 HTTP-enabled feature/foundation/server tests pass. Native Android Keystore provisioning, hosted sync, cold offline reopen, map-intent completion and cleared-access persistence pass.

## Context

The user prefers DataStore exclusively for app-owned non-database persisted state. Most settings/drafts/reference state already use the typed DataStoreProvider, but diagnostics used SharedPreferences, map request intent used a custom atomic JSON journal, tester access used a custom encrypted file, and debug provisioning used an existence marker.

## Decision

Use Jetpack DataStore for all small app-owned persisted state outside the application database. Reuse the existing typed JSON DataStoreProvider for diagnostics, map download intent and debug provisioning, alongside its existing draft/demo/catalogue/location consumers. Specs can opt out of backup; diagnostics, map intent and the provisioning marker use noBackupFilesDir. One application-scoped provider owns one DataStore per spec/file.

Keep tester credentials encrypted with the existing Android Keystore AES-GCM key, with serialization/encryption provided through a custom DataStore Serializer. DataStore owns atomic file replacement, coroutine serialization and update completion. Clearing credentials writes an encrypted null value; malformed or tampered ciphertext fails closed. The single application-scoped credential store owns its DataStore, outside backup storage. No plaintext credential file or fallback is introduced.

Use suspending reads/updateData and observable data flows. Do not block callers with runBlocking or substitute Compose memory for persistence. Diagnostics remain debug-only and best effort so a diagnostic storage error cannot fail an otherwise successful sync. Map pause/generation semantics and foreground/background transfer ownership are unchanged.

Map styles, photos, other content files, SDK-managed caches/native databases, the normal SQLite journal and server operator configuration are content/database/configuration concerns, rather than small Android application state. They keep their existing storage.

This refines the storage implementation in ADRs 0009 and 0016. During early development there are no legacy preference imports, custom-file conversions or compatibility readers. A development app-data reset may be required; destructive reset is separate from normal process-death/reopen acceptance.

## Validation

Reopen actual DataStore files after stopping their owning scopes to check diagnostics, provisioning markers, map selection/pause/replacement generations and encrypted credential state. Verify ciphertext does not contain bearer tokens, tampering fails closed, failed updates retain prior access, and device-specific ordinary DataStore specs use no-backup storage. Native acceptance must check real Android Keystore provisioning and cold reopen independently of a deliberate reset.
