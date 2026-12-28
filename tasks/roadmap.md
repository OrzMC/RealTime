undefined | Complete — [PR26 contract](completed/PR26-script-portability.md), PR 95 (`bec8d37`) |undefined | Complete — [PR25 contract](completed/PR25-help-and-clickable.md), PR 94 (`95596c6`) |undefined | Complete — [PR24 contract](completed/PR24-live-feedback.md), PR 93 (`41e65f2`) |undefined | Complete — [PR23 contract](completed/PR23-command-ergonomics.md), PR 92 (`63bcb9e`) |undefined | Complete — [PR22 contract](completed/PR22-command-completion.md), PR 91 (`4e6ef7f`) |undefined | Complete — [PR21 contract](completed/PR21-command-feedback.md), PR 90 (`493a712`) |# RealTime Roadmap

This is a plan, not a claim of implementation. Update statuses only with evidence.

| ID | Scope | Status | Depends on |
|---|---|---|---|
| PR1 | Project scaffold and Agent Native foundation | Complete | — |
| PR2 | Clock-backed RealTime Core | Complete | PR1 |
| PR3 | Commands and modular configuration | Complete | PR2 |
| PR4 | Paper/Folia scheduler adapter and runtime tests | Complete | PR3 |
| PR5 | Device model, lectern outputs, redstone clock | Complete | PR2, PR4 |
| PR6 | Optional PlaceholderAPI integration | Complete | PR2, PR3 |
| PR7 | Hangar/Modrinth release automation | Complete | PR4, PR5, PR6 |
| PR8 | Device administration commands and safe lifecycle | Complete | PR5, PR7 |
| PR9 | Redstone device diagnostics and output observability | Complete | PR5, PR8 |
| PR10 | Persistent deferred cleanup for safely retiring devices (PR10a store, PR10b processor, PR10c runtime/ops) | Complete — PR10a/PR10b/PR10c merged | PR5, PR8, PR9 |
| PR11 | Admin-only disabled-device retirement command | Complete — PR #23 merged and Paper/Folia runtime smoke passed | PR10 |
| PR12 | Second-resolution output (HHmmss) and schema v3 | Complete — PR #26 (`b2fb5dd`) | PR5, PR10, PR11 |
| PR13 | Real power-source outputs (`redstone_block`/air) + resolution-safe enable/disable | Complete — PR #28 (`f31e7ce`) | PR12 |
| PR14 | Tick-level detection, diff-only and chunk-batched output writes | Complete — PR #30 (`dd844f4`) | PR13 |
| PR15 | In-game device authoring (`create`/`set`) + permission split | Complete — PR #33 (`1c81060`) | PR14 |
| PR16 | Analog (lectern) encoding, one digit per slot, schema v4 | Complete — PR #36 (`71c0355`) | PR15 |
| PR17 | Default layout: one-block gaps and four-bit digit groups | Complete — PR #35 (`f2143b1`) | PR16 |
| PR18 | `device demo` teaching builds (schema v5) and safe slot edits | Complete — PR #41 (`ebeee56`), #40 (`27ecc01`) | PR17 |
| PR19 | Redstone module on by default, stated module/limit state in logs, miss-proof warnings | Complete — PR #68 (`8bb951c`), #69 (`bf1558a`) | PR18 |
| PR20 | Command surface v2: flat verbs, one command per clock, per-slot placement, tab completion and help | Complete — #70 (`5e91ab8`), #67 (`024c8c1`), #65 (`26f1cca`) | PR19 |
| PR21 | Command feedback: one syntax source for help and usage errors, concrete missing-argument reports, spelling suggestions, permission-aware hints | Complete — [#90](https://github.com/OrzMC/RealTime/pull/90) (`493a712`), [contract](completed/PR21-command-feedback.md) | PR20 |
| PR22 | Tab completion: fix option/coordinate progression, filter by permission, complete only unplaced slots, first `CommandCompletionTest` | Complete — [#91](https://github.com/OrzMC/RealTime/pull/91) (`4e6ef7f`), [contract](completed/PR22-command-completion.md) | PR21 |
| PR23 | Command ergonomics: `remove` disables first, `~` relative coordinates, short cleanup job references | Complete — [#92](https://github.com/OrzMC/RealTime/pull/92) (`63bcb9e`), [contract](completed/PR23-command-ergonomics.md) | PR22 |
| PR24 | Live feedback: display blocks follow the layout no more, the anchor is the air block you aim into, `place` disables first, `~` completion, drop the `command.yml` switch | Complete — [#93](https://github.com/OrzMC/RealTime/pull/93) (`41e65f2`), [contract](completed/PR24-live-feedback.md) | PR23 |
| PR25 | `/rtime help <verb>`, permission-filtered help page, clickable next-step lines (`suggest_command`), clock-name validation | Complete — [#94](https://github.com/OrzMC/RealTime/pull/94) (`95596c6`), [contract](completed/PR25-help-and-clickable.md) | PR24 |
| PR26 | Portable dev scripts: CRLF gate, jq-free JSON, SHA-256 and in-place edit fallbacks for Windows/macOS/Linux | Complete — [#95](https://github.com/OrzMC/RealTime/pull/95) (`bec8d37`), [contract](completed/PR26-script-portability.md) | — |
| PR27 | Direct-driven seven-segment redstone-lamp board (`/rtime board`) | Complete — [#106](https://github.com/OrzMC/RealTime/pull/106), [contract](completed/PR27-seven-segment-board.md) | PR16 |
| PR28 | Unified platform listing copy (single source), sync and blocking audit gate | Complete — [#109](https://github.com/OrzMC/RealTime/pull/109) (`effaaec`), [contract](completed/PR28-unified-platform-listings.md) | PR27, PR7 |
| PR29 | Project icon refresh (SVG and PNG) | Complete — [#111](https://github.com/OrzMC/RealTime/pull/111) (`c9d8825`), [contract](completed/PR29-icon-refresh.md) | — |
| PR30 | Top-level `/rtime` tab completion lists fixed verbs only | Complete — [#112](https://github.com/OrzMC/RealTime/pull/112) (`7be3e3a`), [contract](completed/PR30-top-level-completion-verbs.md) | — |
| PR31 | Allow Modrinth under-review (processing) projects in the platform audit | Complete — [#114](https://github.com/OrzMC/RealTime/pull/114) (`295ecc9`), [contract](completed/PR31-modrinth-under-review-audit.md) | PR28 |
| PR32 | Reusable preview-media compression and GitHub Release distribution workflow | Complete — [#116](https://github.com/OrzMC/RealTime/pull/116) (`9b5b519`), [contract](completed/PR32-media-workflow.md) | — |

## Milestones

- M1: deterministic timezone-aware core service.
- M2: commands, configuration, permissions, Paper/Folia scheduling.
- M3: persistent region-safe redstone devices.
- M4: optional integrations, compatibility matrix, release automation.
- M5: safe device administration and operational diagnostics.
- M6: crash-safe deferred cleanup and safe device retirement.
- M7: lectern output (one per digit), in-game authoring with split permissions, `manual` per-slot builds.

Every stage above is merged and included in `v0.2.0` … `v0.13.0` (released 2026-11-26/12-28); `main` is on `0.14.0-SNAPSHOT`.
Split new work into small PRs with explicit acceptance criteria.
