# Release Process

RealTime uses SemVer tags prefixed with `v`. The release workflow accepts stable tags such as `v0.1.0` and prerelease tags such as `v0.2.0-rc.1`. Build metadata suffixes are intentionally not accepted.

## Prepare a release

1. Update `CHANGELOG.md` with a non-empty section whose heading exactly matches `## [MAJOR.MINOR.PATCH]` or the full prerelease version.
   The section is rendered as the GitHub Release notes, so it must contain a short **升级须知 / upgrade notes** subsection
   whenever a user has to do something manually (migration, behaviour change, a fixed bug that leaves stale state behind).
   Commit lists alone do not tell an operator what to do.
2. Review compatibility, configuration/data migrations, Paper/Folia runtime evidence, and the shaded JAR contents.
3. Merge the release-preparation changes to `main`.
4. Create and push an annotated tag from the verified commit, for example:

   ```bash
   git tag -a v0.1.0 -m "RealTime v0.1.0"
   git push origin v0.1.0
   ```

The tag workflow validates the tag and changelog, builds with `-PprojectVersion` set from the tag, runs the project verification suite, inspects the shaded JAR, and creates a SHA-256 checksum. The artifact and extracted changelog section are retained as workflow artifacts.

## GitHub Release protection

The workflow never runs on `pull_request` events. The build job has `contents: read` and receives no publishing credentials. The GitHub Release job is disabled unless the repository variable `RELEASE_PUBLISH_ENABLED` is explicitly set to `true`.

Before enabling it, a repository administrator must create a GitHub Actions environment named `release` and configure:

- Required reviewers (at least one independent human approval).
- Deployment branches/tags restricted to the release tag pattern `v*`.
- No secrets at repository-wide scope when an environment-scoped secret is sufficient.

Only the gated release job receives `contents: write`. The job waits for the environment's required approval before creating a GitHub Release.

## Hangar and Modrinth

Hangar uses the official PaperMC Gradle publish plugin; Modrinth is called through its v2 API. Both steps run in the
protected `release` job, use the same shaded JAR and the same changelog section as the GitHub Release, and are skipped
(not failed) while their project id or token is missing.

- Hangar: `HANGAR_PROJECT_ID` (repository variable, the project **slug**) + `HANGAR_API_TOKEN` (environment secret,
  `create_version` scope). Stable tags only. The **version description** comes from the release notes: the workflow
  passes `-PhangarChangelogFile=dist/release-notes.md`, and the build script sends it through the publish plugin's
  `changelog` field (cut at the last full line under 2,000 characters; Hangar rejects oversized descriptions).
  Without that property a manual publish falls back to the `CHANGELOG.md` section of the version being published.
- Modrinth: `MODRINTH_PROJECT_ID` (repository variable) + `MODRINTH_TOKEN` (environment secret, `CREATE_VERSION` scope).
  Loaders are `paper` + `folia`, game version `26.3`.

Setup steps, the payload, the dry-run channel and the troubleshooting table live in
[`distribution.md`](distribution.md). Keep distribution credentials inside the protected job only — never in
pull-request workflows, repository files, Gradle properties, or logs.

## First public release readiness

`v0.1.0` was released on 2026-11-24 (see [acceptance report](../operations/acceptance-report-0.1.0.md) §10). The
`release` environment now exists with a required reviewer and a `v*` tag policy, and `RELEASE_PUBLISH_ENABLED`
is `true`. Hangar and Modrinth publishing are intentionally left unconfigured until the release has proven stable
in production; the workflow skips both steps while their project IDs are unset.

Checklist used for the first release (keep for future releases):

1. Confirm the exact `main` commit contains PR11 and all Paper/Folia runtime checks are green.
2. Review `CHANGELOG.md` section `## [0.1.0]` and the generated shaded JAR contents.
3. Create the GitHub Actions `release` environment. Require at least one independent reviewer and restrict deployments to `v*` tags.
4. Configure `HANGAR_PROJECT_ID` and `MODRINTH_PROJECT_ID` as environment variables, and `HANGAR_API_TOKEN` / `MODRINTH_TOKEN` as environment secrets with project-scoped version-create permissions (see [`distribution.md`](distribution.md)).
5. Keep `RELEASE_PUBLISH_ENABLED` unset or `false` until the environment protection and external project identities have been reviewed. Enabling it allows the protected job to create a GitHub Release and publish to whichever external platforms have both project IDs and tokens configured.
6. Only after explicit release approval, create and push the annotated `v0.1.0` tag.

If publishing is not enabled, a tag run only validates/builds the artifact and uploads the JAR, checksum, and release notes as a workflow artifact. It does not create a GitHub Release or publish to Hangar/Modrinth.

## After publishing

Once the protected job finishes, audit the platform pages against
[`../operations/platform-listings.md`](../operations/platform-listings.md):

```bash
MODRINTH_TOKEN="$(cat ~/modrinth.token)" scripts/platform-audit.sh --version 0.13.0
```

`release.yml` runs this audit automatically after `scripts/platform-sync.sh`; a mismatch in the canonical summary/body,
project status (Modrinth rejected/withheld/draft; normal review `processing` with `requested_status=approved` is accepted and
defers the hidden version-list check until approval), or latest version (Hangar, plus Modrinth once approved: version/hash/channel/loaders)
fails the release job. Hangar needs no credentials; the Modrinth half needs a token with `READ_PROJECT`.
`docs/operations/platform-listings.md` is the single source of truth — update the two marked blocks and run the sync/audit scripts.

## Release history

| Version | Date | Tag source | Notes |
|---|---|---|---|
| `v0.13.0` | 2026-12-28 | `295ecc9` | `/rtime ` 顶层 Tab 补全收敛为固定动词（不再混入设备名；`on/off/place/remove` 后仍补全钟名，`/rtime` 概览钟名可点击填入 `/rtime <钟名>`，`/rtime <钟名>` 保持兼容）；项目图标更新为像素化表盘+红石信号原创 SVG/PNG；平台发布文案单一事实源（`platform-listings.md`）+ 统一同步脚本 + 发布后强制逐字审计；审计允许 Modrinth 正常审核中（`processing` + `requested_status=approved`），版本列表隐藏时 info 跳过并待 `approved` 后复核。无数据/配置/权限变更。GitHub Release `RealTime-0.13.0.jar` 2,446,057 B sha256 `59b523bf…ab48b8`（本地可复现构建一致）；Hangar `0.13.0`（version id 37500，版本描述 1,158 字符）；Modrinth 上传步骤成功（项目审核中，版本对象待公开后复核）；Release run `52264800391` 全绿（dry-run `52264571869` 先行绿）。 |
| `v0.12.0` | 2026-12-28 | `8338739` | 新增 **`/rtime board` 直驱七段点阵灯牌**：默认 `second`（`HH:MM:SS`、27×7、126 点阵格+4 冒号=130 段），`minute` 可选（`HH:MM`、17×7、84+2=86 段）；名字/坐标/朝向全部可选（自动 `board-N`，默认按准星/朝向）；3×7 点阵字形（0 连续边框、1/4/7 右列通高、8 边框+中横），冒号每 0.5s 闪烁；亮格/冒号=红石灯、暗格/冒号=黑色混凝土，`applyPhysics=false`；同色黑色混凝土背板四周外扩 1 格 padding（旧像素板加载时自动扩充）；`off/on/remove/cleanup` 复用、`place` 拒绝；`data/devices.yml` schema v8（旧 v7 自动迁移，旧段条板可加载，保留字 `board`）。新增 Folia 26.3 物理输出验收报告与 Folia 支持边界文档；维护者在 Paper/Folia 测试服手动验收通过。GitHub Release `RealTime-0.12.0.jar` 2,445,928 B sha256 `48a49e17…b94159e`（与本地可复现构建一致）；Hangar `0.12.0`（version id 37491）+ Modrinth `OZB24NFh` + 两个页面同步均已自动成功。 |
| `v0.11.0` | 2026-11-30 | `a5e8cd4` | Upgrade-smoothness fix from the 0.10.0 rollout: the loader now replaces `messages.yml` keys whose shape no longer matches the code (missing `{usage}`, `{name}`/`{actions}`, `<名字>` templates) with the built-in defaults, so replacing only the jar repairs the half-empty `/rtime <name>` footer, the stale `/rtime help` usage line and the old help page; keys that already have the right shape (including custom text) are kept and the migrated keys are logged at startup. Data stays at schema v7, no config keys added/removed, no double restart. Release tooling: the Hangar version description is now sent from the release notes (`-PhangarChangelogFile`), and `platform-audit.sh` compares the Hangar one-liner verbatim against `platform-listings.md`. GitHub 2,385,499 B sha256 `706479f5…`; Hangar 0.11.0 (first version page **with** a description, 1,306 chars) + Modrinth `8XOupSDM` + both page syncs unattended, audit green. Upgrade drill on Paper `MCSM-716c2f` (0.9.0-shape `messages.yml`: `migrated 15 message key(s)`) and clean start on Folia `MCSM-8A932D`. |
| `v0.10.0` | 2026-11-29 | `e19f89f` | Command-surface polish from a live-feedback review: help and usage errors share one syntax source (`command.syntax.*`), tab completion follows the grammar and the sender's permissions, `remove`/`place` disable a running clock first, `~` relative coordinates, short cleanup-job ids, the teaching display is dropped once a slot is placed by hand (no more re-creating it at the old coordinates on every `on`), `/rtime help <verb>`, permission-filtered help, clickable next-step lines (`suggest_command`), clock-name validation, and portable dev scripts. No schema change (v7). GitHub 2,382,718 B sha256 `81f03b48…`; Hangar + Modrinth + both page syncs unattended, platform audit green. Real-server acceptance on Paper `MCSM-716c2f` / Folia `MCSM-8A932D` (see `HANDOFF.md`). |
| `v0.1.0` | 2026-11-24 | `195fb69` | First public release: BCD redstone clocks, deferred cleanup, diagnostics. GitHub only. |
| `v0.9.0` | 2026-11-27 | `d6c5bbc` | Two read-only PlaceholderAPI placeholders (`%realtime_update_available%`, `%realtime_latest_version%`) plus a documentation resync: the command surface count, the long-gone `/rtime now`, the missing `realtime.update` permission, and a new `SECURITY.md` section describing exactly what the updater does on the network. No behaviour change. GitHub 2,350,085 B sha256 `51379a0d…`. |
| `v0.8.0` | 2026-11-27 | `c630def` | Self-update through the server update folder: `/rtime update` checks Hangar (GitHub fallback), verifies the published checksum and stages the jar in `plugins/update/`, which Paper applies at the next start. No hot swap, no restart. GitHub 2,348,809 B sha256 `d8f69b93…`; Hangar + Modrinth + both page syncs unattended. Real-server acceptance against the real Hangar API is in `docs/operations/acceptance-report-0.8.0.md`. |
| `v0.7.0` | 2026-11-27 | `5e44ffd` | Documentation and release automation only — no gameplay change. Publish job is re-runnable, Hangar main page **and** the Modrinth description/body now sync from `docs/operations/platform-listings.md` on every release, and `platform-audit.sh` audits Hangar keywords too. GitHub 2,183,111 B sha256 `d4f3dae1…b8dc504`; first release where every publish step (GitHub, Hangar, both page syncs, Modrinth) succeeded unattended. |
| `v0.6.0` | 2026-11-26 | `f1607f6` | **Breaking**: BCD encoding removed (decoder delay made the display unreadable), lectern-only output, `second` by default, `off` keeps the lecterns, schema **v7** with legacy BCD entries skipped and reported, command surface rewritten (`/rtime` + `/rtime <name>`, `create`/`on`/`off`/`place`/`remove`, `status`/`cleanup`/`help`/`reload`, keyword options, unique names). GitHub 2,183,111 B sha256 `35d01eb5…acd8239`; the workflow's Hangar step died on a transient Maven Central 403, so Hangar (0.6.0, sha256 matches) and Modrinth (`DXRcGrrw`) were published by hand; the workflow is now re-runnable (PR #79). |
| `v0.5.0` | 2026-11-26 | `d507280` | Five flat commands (`create`/`info`/`on|off`/`remove`) with `device …` kept as a compatibility alias, one-command clock creation with display blocks, per-slot placement for `manual` builds (schema **v6**, `unplaced`), redstone module on by default, module/limit state logged. GitHub 2,156,469 B sha256 `5ed45650…4b1ef0d`; **Hangar published automatically for the first time** (sha256 matches); Modrinth rejected the upload (`missing field dependencies`) and was backfilled by hand, workflow fixed in PR #74. |
| `v0.4.0` | 2026-11-25 | `0fa54cc` | Adds `device cleanup dismiss` for jobs whose remaining entries are all `NEEDS_ATTENTION` (terrain the plugin never placed), the `device.demo.hint` message, and the consolidated [usage guide](../usage.md). No schema change (v5). GitHub only. |
| `v0.3.0` | 2026-11-25 | `9093b76` | Bug-fix release: cleanup queue counts and retries demo display blocks, and the periodic scan indexes them over the stored list (0.2.0 could leave a job stuck). No configuration or store change (schema v5). GitHub only. |
| `v0.2.0` | 2026-11-25 | `e0632f5` | Two encodings (BCD + analog lecterns), in-game device authoring with split permissions, spaced/grouped default layout, `device demo` teaching builds, schema v5. GitHub only; Hangar/Modrinth still unconfigured. |

Both releases used the protected `release` environment (required reviewer, `v*` tag policy) with
`RELEASE_PUBLISH_ENABLED=true`, and both artifacts were verified against a local reproducible build
(`v0.2.0`: 2,132,970 B, sha256 `f818b9a7…96dc1e`; `v0.3.0`: 2,133,550 B, sha256 `bf8c713b…5727ce`; `v0.4.0`: 2,136,461 B, sha256 `8531becc…4ae77bbc`).

## Dry runs

The workflow also accepts `workflow_dispatch` with `ref`, `version` and `dry_run` inputs:

```bash
gh workflow run release.yml -f ref=main -f version=0.5.0 -f dry_run=true
```

A dry run resolves the version, checks the distribution metadata, builds and inspects the shaded JAR, runs the
distribution preflight against the public APIs, and writes a summary — but creates no GitHub Release and uploads
nothing. Its `publish` job uses the unprotected `release-dry-run` environment, so it needs no approval and never sees
the publishing tokens (the `release` environment stays restricted to `v*` tags). Use it to verify Hangar/Modrinth
wiring without burning a version number or pushing a tag.

## Reproducibility and artifact integrity

Gradle archive tasks disable preserved file timestamps and use reproducible file ordering. Each release artifact is named `RealTime-VERSION.jar` and is accompanied by a `.sha256` file. Verify it after download with:

```bash
sha256sum --check RealTime-VERSION.jar.sha256
```

The GitHub Release is not published by this task itself; the repository owner must configure the protected environment and explicitly enable publishing.
