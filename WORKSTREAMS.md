# Project coordination

## Current work

The main chat handles priorities, decisions, review and integration. Start new work there unless the user agrees to a separate feature chat. Keep this table limited to current work and update it at handoff.

| Work | Owner | Branch / PR | Status | Next action |
| --- | --- | --- | --- | --- |
| Project coordination | Improve Codex Thread Organization (`01a2a28e-8d8f-7881-92d5-eee2a40ef4cc`) | `main` | Ongoing | Prioritize work and review open PRs |
| Photo import and EXIF | Chat owner unconfirmed | `codex/photo-import-drafts` · [PR 23](https://github.com/remcomokveld/safari_tracker/pull/23) | PR open | Review and decide on integration |
| Shared storage schema hash | Chat owner unconfirmed | `codex/shared-storage-schema-hash` · [PR 29](https://github.com/remcomokveld/safari_tracker/pull/29) | PR open | Review and decide on integration |
| Kotlin build configuration | Assess KMP for Desktop Tests | `codex/kotlin-build-configuration` · [PR 30](https://github.com/remcomokveld/safari_tracker/pull/30) | PR open, CI pending at last chat update | Check CI and review |

PR states checked on 2026-12-23. Open PRs do not imply that their chats are running. The KMP chat most recently worked on PR 30. Its title still describes the original assessment. The sidebar listing did not establish the chat owners for PRs 23 and 29. Confirm ownership before assigning further work.

## Working agreements

- Read `AGENTS.md`, relevant ADRs and this table before starting. Inspect the checkout and branch before editing.
- Use the main chat by default. Create a feature chat only at the user's request or with agreement on independent parallel work. Aim for up to two feature chats alongside the main chat.
- Record each feature chat's title or ID, branch, status and next action here. Use a separate worktree and `codex/` branch for each feature. Avoid overlapping edits and agree on shared interfaces first.
- Update the entry when ownership or status changes. At handoff, include commits, validation, remaining work and integration dependencies. Store detailed evidence in `work/`.
- The main chat owns review and integration. After integration or explicit closure, remove the live entry, record the outcome in `work/` and archive the feature chat. Use titles beginning with `Safari |`.
- Commit small, validated changes. Record consequential decisions in `adrs/` and coordinate ADR numbering. Keep pull requests focused. Push or deploy only when authorized.
- Preserve drive and draft persistence, demo isolation and process-death recovery. The user permits server and Safari Tracker app-data resets on phones and emulators until revoked. Record resets separately from recovery checks.
- Check other chats explicitly when needed. This file does not monitor them automatically.

## Recent outcomes

DataStore JSON schema tracking merged in [PR 24](https://github.com/remcomokveld/safari_tracker/pull/24), Maven resolution and CI heap changes in [PR 26](https://github.com/remcomokveld/safari_tracker/pull/26), single convention plugins in [PR 27](https://github.com/remcomokveld/safari_tracker/pull/27), and Gradle Isolated Projects in [PR 28](https://github.com/remcomokveld/safari_tracker/pull/28). Maven mirror configuration merged in [PR 25](https://github.com/remcomokveld/safari_tracker/pull/25).

The earlier milestone descriptions, validation evidence and product plans are preserved in [coordination history](work/coordination-history.md). ADRs remain the source of product and architecture decisions. Individual reports in `work/` contain validation evidence. Historical branch names in the archive do not indicate current ownership.
