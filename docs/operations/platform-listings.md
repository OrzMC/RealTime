# Platform listing (Hangar & Modrinth) — single source of truth

> 状态：生效中｜最后更新：2026-12-28
>
> **这是 Hangar 与 Modrinth 平台页面文案的唯一权威来源。** 一句话简介与长描述各只有下面这一份；
> 不要在 README、`docs/usage.md`、平台设置页或发布脚本里再复制一份不同的平台文案。
> 改平台文案只改下面两个标记区块，然后运行 `scripts/platform-sync.sh` 推送、`scripts/platform-audit.sh --version <版本>` 核对。
> 发布工作流在发布后自动同步并强制审计（不一致会让发布任务失败）。
>
> 平台操作手册见 [`../release/distribution.md`](../release/distribution.md)，发布流程见
> [`../release/process.md`](../release/process.md)，历史审计记录见 [`platform-audit-log.md`](platform-audit-log.md)。

## 权威文案（唯一来源）

### 一句话简介（Hangar Description + Modrinth description 共用）

<!-- platform-summary:start -->
Real-world time on Paper and Folia: lectern signal clocks and direct-driven seven-segment lamp boards.
<!-- platform-summary:end -->

> Hangar 的 Description 没有 API，必须按上面这一行在网页同步（`scripts/platform-audit.sh` 会逐字核对，不一致直接失败）。
> Modrinth 的 `description` 由 `scripts/modrinth-page.sh` 自动推送。

### 长描述（Hangar 主页 + Modrinth body 共用）

<!-- platform-body:start -->
**RealTime** turns the real-world wall clock into redstone for **Paper and Folia**. Set a timezone and RealTime
keeps lectern signal clocks and/or direct-driven redstone-lamp displays in sync with local time — no Minecraft
day/night drift, no manual resetting.

Built in Kotlin (JDK 25, Paper API 26.3 line), MIT licensed. Every block write is region-scheduled, so it is Folia-safe.

## Preview

![Seven-segment redstone-lamp board showing 16:03:58](https://github.com/OrzMC/RealTime/releases/download/media-v1/realtime-board.webp)

*Direct-driven seven-segment lamp board (`/rtime board`) — `HH:MM:SS` with blinking colons, redstone-lamp digits and a black-concrete backing panel with border.*

![Six-lectern comparator signal clock](https://github.com/OrzMC/RealTime/releases/download/media-v1/redstone-sign.webp)

*Lectern signal clock (`/rtime create`) — one lectern per digit; a comparator reads `digit + 1`.*

▶ **[Watch the 11-second demo (MP4)](https://github.com/OrzMC/RealTime/releases/tag/media-v1)** — the board ticking live in Minecraft 26.3 (video in the `media-v1` release assets).

## Two ways to show the time

- **Lectern signal clocks** (`/rtime create`): one lectern per digit, holding a 15-page book. A comparator reads
  `digit + 1` (levels 1–10), so `HHmm` needs four lecterns and `HHmmss` six — no decoder, no bit lines. Ideal when
  your own redstone circuit reads the time.
- **Direct-driven seven-segment board** (`/rtime board`): one command builds a complete 3×7 pixel redstone-lamp
  display — default `second` (`HH:MM:SS`, 27×7, 130 cells including blinking `:` separators) or `minute` (`HH:MM`,
  17×7, 86 cells). Lit cells are glowing redstone lamps and dark cells are black concrete for strong daylight
  contrast; a matching black-concrete backing panel with a one-block border sits behind the display and keeps the
  back flat. Name, coordinates and facing are optional (auto-named `board-N`, placed where you look).

## Features

- Real-world time with an explicit `ZoneId` (default `Asia/Shanghai`); `/rtime` and `/rtime <name>` read time and
  devices, `/rtime reload` reloads configuration, optional PlaceholderAPI placeholders.
- Minute or second resolution (seconds by default), tick-level change detection, diff-only chunk-batched writes;
  no chunk force-loading.
- In-game authoring and lifecycle: `/rtime create`, `/rtime board`, `/rtime on`, `/rtime off`, `/rtime place`,
  `/rtime remove`; plus `/rtime status`, `/rtime cleanup`, `/rtime update`, `/rtime help`, `/rtime reload` for
  operators. Coordinates accept `~` relative offsets; cleanup jobs accept short IDs, retry and dismiss.
- Safe lifecycle: `off` turns outputs dark while keeping structures; `remove` queues a crash-safe cleanup job.
  Foreign blocks are reported as `NEEDS_ATTENTION` and never overwritten.
- Folia support (`folia-supported: true`): lectern redstone works within one region; direct-drive boards are
  independent blocks and can span regions. Keep chunks loaded and avoid command blocks on Folia.
- Diagnostics behind `/rtime status`; `/rtime update` verifies SHA-256/SHA-512 checksums and stages new builds in
  `plugins/update/` (restart required, no hot swap).
- Permission-filtered help; `/rtime help <verb>` explains one verb with gotchas; clickable next steps only fill
  the chat bar, never run commands for the player.

## Quick start

```
/rtime                                    # current time + every clock/board
/rtime create clock                       # lectern signal clock at your aim
/rtime board                              # direct-driven 3×7 lamp board (HH:MM:SS)
/rtime board minute                       # smaller HH:MM board
/rtime clock                              # inspect slots/state/next steps
/rtime off clock                          # dark output, structures stay
/rtime on clock                           # resume
/rtime place clock 3 ~ ~1 ~               # move one lectern slot (clock disabled first)
/rtime remove clock                       # queues crash-safe cleanup
/rtime cleanup                            # inspect/resume/dismiss cleanup jobs
```

Full command reference, permissions, wiring, cleanup queue, Folia notes and FAQ:
[usage guide](https://github.com/OrzMC/RealTime/blob/main/docs/usage.md).

## Requirements

- Paper **26.3+** or Folia **26.3+** (`api-version: 26.3`)
- Java 25
- Optional: PlaceholderAPI

## Links

- Source: [github.com/OrzMC/RealTime](https://github.com/OrzMC/RealTime)
- Documentation: [usage guide](https://github.com/OrzMC/RealTime/blob/main/docs/usage.md)
- Changelog: [CHANGELOG.md](https://github.com/OrzMC/RealTime/blob/main/CHANGELOG.md)
- Releases: [github.com/OrzMC/RealTime/releases](https://github.com/OrzMC/RealTime/releases)
<!-- platform-body:end -->

## 两个平台共用的元数据

| 项 | 值 |
|---|---|
| 名称 | `RealTime` |
| 分类 | Hangar：`gameplay`（Hangar 没有 "management"）；Modrinth：`management` + `technology` + `utility`（最多 3 个） |
| 关键词（Hangar） | `redstone, time, clock, utility, folia` |
| 许可证 | MIT |
| 源码 | <https://github.com/OrzMC/RealTime> |
| 问题追踪 | <https://github.com/OrzMC/RealTime/issues> |
| 文档 | <https://github.com/OrzMC/RealTime/blob/main/docs/usage.md> |
| 更新方式 | `/rtime update` 检查新版本，`/rtime update download` 下载到 `plugins/update/`，重启生效（校验 sha256/sha512，不热替换、不自动重启） |
| 服务端 | Paper 26.3+ / Folia 26.3+，`folia-supported: true` |
| 依赖 | 无（PlaceholderAPI 可选） |
| 自动化 | `scripts/platform-listing.py` 解析本文件；`scripts/platform-sync.sh` 推送两平台；`scripts/platform-audit.sh --version X.Y.Z` 逐字审计 |

## 平台字段与可自动化范围

| 平台 | 自动写入（脚本） | 只能网页/控制台改 |
|---|---|---|
| Hangar（`OrzMC/RealTime`） | 主页长描述（`PATCH /api/v1/pages/editmain/RealTime`，需 `edit_page`）；版本描述随发布自动带入 | 名称、**Description（必须逐字复制上面的「一句话简介」）**、分类 `gameplay`、关键词、链接、平台 `PAPER` |
| Modrinth（`pRGtDpaD` / `realtimesignal`） | 一句话简介 `description` + 长描述 `body`（`PATCH /v2/project/{id}`，需 `WRITE_PROJECT`）；每次发布创建版本并在 `changelog` 写入发布说明 | 名称、slug、图标、画廊、项目分类/链接、**项目审核状态（`approved` 或 `processing` 且 `requested_status=approved` 可发布；`rejected` / `withheld` / `draft` 时页面不公开，需要维护者在 dashboard 处理）** |

> - Hangar 的 `PATCH/PUT /api/v1/projects/{slug}` 返回 405，所以 Description 等字段没有 API；`platform-audit.sh` 会逐字核对，改完权威文案后请在 Hangar 设置页把 Description 改成同一行。
> - Hangar 只有 `PAPER` 平台标签，Folia 支持体现在 `plugin.yml` 的 `folia-supported: true` 和描述里，不要找 Folia 平台标签。
> - Modrinth 的简介字段名是 `description`（传 `summary` 会被静默忽略）；审核中的项目偶尔会保留旧文案，所以推送后必须读回逐字核对，不一致即失败。
> - **状态也属于对齐的一部分**：`platform-audit.sh` 允许 Modrinth 项目为 `approved` 或 `processing`（`requested_status=approved`，即正常审核中；审核期间上传版本照常成功）。`approved` 时校验最新版本等于期望版本（Release 类型、`paper`+`folia`、`26.3`、文件大小/哈希与 GitHub Release 一致）；`processing` 时版本列表对令牌仍可能 404，审计以 info 跳过版本校验并提示审核通过后再复核；`rejected` / `withheld` / `draft` 会失败。Hangar 最新版本必须是期望版本、Release 频道、`26.3`、sha256 与 GitHub Release 一致、版本描述非空。
> - **预览媒体不存入 git**：正文与 README 引用的 2 张 WebP 和 11.5 秒 MP4 托管在 GitHub Release `media-v1`（pre-release；tag 不以 `v` 开头，不触发发布工作流）。维护/更新方式见 [`media.md`](media.md)；Modrinth 项目 Gallery 需在网页手动上传图片。

## 同步与审计（统一入口）

```bash
# 本地有凭据时推送两个平台页面（缺哪个平台的凭据就跳过哪个并提示）
HANGAR_API_TOKEN=... MODRINTH_TOKEN=... scripts/platform-sync.sh

# 审计（Hangar 不需要令牌；Modrinth 需要 MODRINTH_TOKEN 才能读项目状态与公开版本列表）
MODRINTH_TOKEN=... scripts/platform-audit.sh --version 0.13.0
```

- `scripts/platform-sync.sh` 依次调用 `scripts/hangar-page.sh`、`scripts/modrinth-page.sh`（失败会重试），任一平台推送/读回失败即非 0；不再使用 `continue-on-error` 吞掉失败。
- `scripts/platform-audit.sh --version X.Y.Z` 是**逐字**审计：Hangar/Modrinth 的一句话简介与长描述必须与上面两个标记区块完全一致；同时核对平台项目状态、最新版本号/频道/加载器/游戏版本/文件哈希与 GitHub Release。任一项不符都会让审计失败。
- 离线门禁：`scripts/distribution-check.sh`（`./scripts/verify.sh` 会跑）用 `scripts/platform-listing.py` 解析本文件，并要求长描述覆盖 `CommandSyntax` 里的每一个 `/rtime` 动词——新加动词但没更新平台文案会直接在本地门禁失败。
- 本文件的变化在正式发布时由 `release.yml` 自动同步到两个平台；也可以本地执行 `platform-sync.sh` 立即同步（需要对应 token）。
- 历史发布/审计结果见 [`platform-audit-log.md`](platform-audit-log.md)。
