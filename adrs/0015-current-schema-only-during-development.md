# 0015: One current schema during early development

- Date: 2026-12-19
- Status: Superseded by [ADR 0020](0020-development-storage-schema-namespaces.md)
- Implementation: Migration files, legacy identity backfill and compatibility tests removed; current-schema verification retained.

Maintain the current schema only. Early development builds do not promise compatibility with older app databases; an incompatible upgrade may crash and require clearing app data. Server data and phone/emulator app data are disposable under the user's standing authorization. Do not spend development effort on migrations, legacy backfills, compatibility fixtures or automatic repair unless the user changes this decision.

This supersedes the migration/backfill parts of ADR 0014 and earlier implementation notes. New saves still persist public identity links transactionally. Current-schema drive/draft recovery, offline cache reads and interrupted-operation retry remain product requirements and continue to be tested. A deliberate data reset is setup, not proof of recovery.
