# Platform listings (Hangar / Modrinth)

> 状态：生效中｜最后更新：2026-11-29
>
> 本文保存 **Hangar** 与 **Modrinth** 项目页的权威文案与元数据。改文案先改这里，再同步到平台页面，
> 避免两个平台各写一版、与 `docs/usage.md` 漂移。发布流程见 [`../release/process.md`](../release/process.md)，
> 平台凭据与排错见 [`../release/distribution.md`](../release/distribution.md)。

## 两个平台的元数据（应保持一致）

| 项 | 值 |
|---|---|
| 名称 | `RealTime` |
| 一句话简介 | Real-world wall-clock time as redstone: one lectern per digit, comparator level = digit + 1, on Paper and Folia. |
| 分类 | Hangar：`gameplay`（Hangar 没有 "management"，见下方分类枚举）；Modrinth：`management` + `technology` + `utility`（最多 3 个） |
| 关键词（Hangar）| `redstone, time, clock, utility, folia` |
| 许可证 | MIT |
| 源码 | <https://github.com/OrzMC/RealTime> |
| 问题追踪 | <https://github.com/OrzMC/RealTime/issues> |
| 文档 | <https://github.com/OrzMC/RealTime/blob/main/docs/usage.md> |
| 更新方式 | `/rtime update` 检查新版本，`/rtime update download` 下载到 `plugins/update/`，重启生效（校验 sha256/sha512，不热替换、不自动重启）|
| 服务端 | Paper 26.3+ / Folia 26.3+，`folia-supported: true` |
| 依赖 | 无（PlaceholderAPI 可选） |
| 发布时自动同步 | `scripts/hangar-page.sh`（Hangar 主页）+ `scripts/modrinth-page.sh`（Modrinth 一句话简介 + 长描述） |
| 只能网页改 | Hangar：名称、简介、分类、关键词、链接；Modrinth：名称、slug、图标、画廊、审核状态 |

> **同步机制**：粗体长描述与一句话简介都以本文件为准，`release.yml` 在每次正式发布后自动推送
> （`continue-on-error`，失败不影响发版；本地可手动执行两个脚本）。Hangar 的 `PATCH /api/v1/pages/editmain/{project}`
> 需要 `edit_page`；Modrinth 的 `PATCH /v2/project/{id}` 需要 `WRITE_PROJECT`，并且**字段名是 `description`**
> （项目模型里的一句话简介），`summary` 会被静默忽略。
>
> Hangar 的项目信息（名称/简介/分类/关键词/链接）没有 API：`PATCH/PUT /api/v1/projects/{slug}` 都是 405，
> `/projects/{slug}/settings` 也不存在（404），只能网页改。

### 网页字段的核对记录

2026-11-29 复核完成（`scripts/platform-audit.sh` 全部 `ok`）：

| 平台 | 字段 | 结果 |
|---|---|---|
| Hangar | Description / Category / Keywords | ✅ 一句话 112 字符、与本文逐字一致（2026-11-29 维护者手动改好；`platform-audit.sh` 现在也逐字比对）、`Gameplay`、`redstone, time, clock, utility, folia` |
| Hangar | 主页（长描述）| `scripts/hangar-page.sh` 推送并读回校验，与本文逐字一致（正文 4,555 字符，页面接口回读 4,567 字符） |
| Hangar | 版本描述 | **`0.5.0`–`0.10.0` 是空的（`*No description provided*`）**，`0.4.0` 仍是 `MVP Version`：这些版本发布时构建脚本还没设置 `changelog`。现已自动化（见「版本页文案」），新版本会带上发布说明；**历史版本不再补（维护者决定 2026-11-29，且 API 无编辑端点）** |
| Modrinth | `description` / `body` | `scripts/modrinth-page.sh` 推送，读回验证一致（112 / 4,555 字符）|
| Modrinth | 版本列表 | `0.4.0`–`0.10.0` 共 7 个版本均已在 API 侧创建；项目仍 `processing`（Under Review），匿名读不到版本对象 |
| Modrinth | 截图 `gallery` | `[]`，建议补 1–2 张 |

`scripts/platform-audit.sh` 现在会核对 Hangar 分类与**关键词**、主页长度、每个版本的频道/游戏版本/sha256，
以及 Modrinth 的简介、长描述、分类、许可证、链接、游戏版本与 loader；发版后跑一次即可确认两端没有漂移。

## 长描述（两个平台共用，Markdown）

````markdown
**RealTime** turns the real world clock into redstone. Give it a timezone and it keeps a set of blocks powered so that
your circuits know what time it is — no mob-clock, no daylight sensor drift, no manual resetting.

Built for **Paper and Folia** (Folia-safe: every block write goes through the region scheduler), written in Kotlin,
MIT licensed.

## One lectern per digit

| What it drives | Slots for `HHmm` / `HHmmss` |
|---|---|
| One lectern per digit, comparator level = digit + 1 | 4 / 6 |

A comparator reads a lectern's page in a single int write, so `HHmmss` needs six lectern lines — no bit decoding, no
decoder delay, and a display that actually matches the clock. (An earlier BCD mode with 16/24 parallel bit lines was
dropped for exactly that reason.)

## Features

- Real-world time with an explicit `ZoneId` (default `Asia/Shanghai`); `/rtime` and `/rtime reload`.
- Minute **or second** resolution (seconds by default), tick-level change detection, diff-only chunk-batched writes.
- Two commands to read: `/rtime` (time + every clock) and `/rtime <name>` (one clock in detail). Five to write:
  `create`, `on`, `off`, `place`, `remove` — plus `status`, `cleanup`, `update`, `help` and `reload` for operators.
- In-game authoring: `/rtime create clock` builds in the **air block in front of the face you aim at** (or the block you
  stand in when nothing is targeted), grows the slots in the direction you face, places the comparator / dust / lamp row
  per digit and starts enabled. `manual` skips the display and leaves every slot unpositioned; `nodisplay` keeps the
  slots but skips the decoration. `/rtime place clock 3` then **puts the lectern there immediately**, facing you, so the
  layout is reviewable instead of a silent coordinate change — and an already running clock is switched off first.
- Coordinates can be absolute or relative (`/rtime place clock 3 ~ ~1 ~`), and moving a clock's slots by hand drops the
  teaching display instead of rebuilding it at the old coordinates on the next `on`.
- Durable lifecycle: turning a clock off keeps its lecterns and drops the book (comparator reads 0), `remove` queues a
  crash-safe cleanup job (again switching a running clock off first), `retry` and `dismiss` let an operator finish a
  cleanup without editing YAML. Cleanup jobs also accept a unique short id such as `3f2a`.
- Never overwrites blocks it did not place: anything foreign is reported as `NEEDS_ATTENTION`, never silently stolen.
- Diagnostics behind `/rtime status`; optional PlaceholderAPI placeholders.
- Help that fits the player: `/rtime help` lists only the verbs the sender may run and `/rtime help <verb>` explains one
  verb with its gotchas. Suggested next steps in the chat are clickable — the command is **filled in**, never run for you.
- Folia supported (`folia-supported: true`), no dependencies except optional PlaceholderAPI.

## Quick start

```
/rtime                                   # current time + every clock
/rtime create clock                      # look at the spot, face the way it should extend
/rtime clock                             # that clock: slots, state, next steps
/rtime off clock                         # book removed, comparator reads 0, lecterns stay
/rtime create machine manual             # no lecterns yet; position every slot by hand
/rtime place machine 0                   # put the lectern of digit 0 where you look
/rtime place machine 1 ~ ~1 ~            # …or at a relative offset
/rtime on machine                        # only once every slot has a position
/rtime remove clock                      # disables if needed, queues cleanup of the blocks it placed
/rtime cleanup                           # what is left to clean up
/rtime cleanup dismiss 3f2a              # a unique prefix of the job id is enough
```

`/rtime help` lists the whole surface (only what you may run); `/rtime help place` explains one verb and its gotchas.
`/rtime place clock 3` repositions a single slot and switches a running clock off first. Full command reference,
permissions, wiring diagrams, the cleanup queue and an
FAQ live in the [usage guide](https://github.com/OrzMC/RealTime/blob/main/docs/usage.md).

## Requirements

- Paper **26.3+** or Folia 26.3+ (API line 26.3)
- Java 25
- Optional: PlaceholderAPI

## Links

- Source: [github.com/OrzMC/RealTime](https://github.com/OrzMC/RealTime)
- Documentation: [usage guide](https://github.com/OrzMC/RealTime/blob/main/docs/usage.md)
- Changelog: [CHANGELOG.md](https://github.com/OrzMC/RealTime/blob/main/CHANGELOG.md)
````

## 每个平台的填写位置

### Modrinth（`pRGtDpaD` / slug `realtimesignal`）

| 字段 | 值 | 状态 |
|---|---|---|
| Title | `RealTime` | ✅ 已通过 `PATCH /v2/project/{id}` 写入 |
| Summary | 上表的一句话简介（112 字符） | ✅ |
| Description | 上面的长描述 | ✅ |
| Categories | `management` `technology` `utility` | ✅ |
| Source / Issues / Wiki | 上表三个链接 | ✅ |
| License | MIT | 已有 |
| Project type | `plugin`（API v2 显示成 `mod` 属正常） | 已有 |
| Loaders / Game versions | `paper` + `folia` / `26.3` | 已有 |

> 注意：Modrinth 的新项目**上传第一个版本后必须点 `Submit for review`**，否则一直停在 draft、对外 404。
> 提交后状态为 **Under Review**（API `status: processing`），审核期间版本上传照常工作；通过后匿名 API 才返回 200。
> 2026-11-29 现状：`0.4.0`–`0.10.0` 均已上传，项目仍是 Under Review（`status: processing`、`requested_status: approved`，2026-11-23 提交）。

### Hangar（`OrzMC/RealTime`）

网页：<https://hangar.papermc.io/OrzMC/RealTime/settings>。

**分类与许可证没有 API**（v1 的 `/projects` 只有 GET，`PATCH`/`PUT` 返回 405），只能在网页改。分类是固定枚举，
没有 "management"：

`Admin Tools` · `Chat` · `Developer Tools` · `Economy` · `Gameplay` · `Games` · `Protection` · `Role Playing` · `World Management` · `Miscellaneous`

RealTime 是红石/技术类工具而不是管理后台，**选 `Gameplay`**（`misc` 只是默认值）。

**主页（长描述）可以通过 API 设置**：`PATCH /api/v1/pages/editmain/{project}`，body `{"content": "<markdown>"}`，
需要项目级 `edit_page` 权限；`GET /api/v1/pages/main/{project}` 可回读核对。仓库里用脚本执行：

```bash
HANGAR_API_TOKEN=… scripts/hangar-page.sh      # 从本文档的 markdown 块推送并核对
```

发布工作流在 Hangar 发布之后会自动跑这一步（失败不影响发版），所以主页内容始终与本仓库一致。

| 字段 | 值 |
|---|---|
| Category | `gameplay`（✅ 已在网页改好） |
| License | `MIT` |
| Description | `Real-world wall-clock time as redstone: one lectern per digit, comparator level = digit + 1, on Paper and Folia.` |
| Main page content | 上面的长描述 —— **可用 `scripts/hangar-page.sh` 自动写入**（已写入，4,555 字符） |
| Links | Source / Issue tracker / Wiki 填上表三个链接 |
| Tags | `redstone`、`time`、`utility`、`folia`（按平台可选清单挑最接近的） |
| Platform | `PAPER`，平台版本 `26.3`（已配置） |

> Hangar 只有 `PAPER` / `WATERFALL` / `VELOCITY` 三个平台标签，**Folia 不是独立平台**：体现在 `plugin.yml` 的
> `folia-supported: true` 与本页描述里那句 "Built for Paper and Folia"，不要在平台标签上找 Folia。

## 核对方法（每次发版后跑一次）

```bash
MODRINTH_TOKEN="$(cat ~/modrinth.token)" scripts/platform-audit.sh
```

它逐项比对"应该是的值"和平台上的实际值：

| 检查项 | Hangar | Modrinth |
|---|---|---|
| 名称 / id | ✅ 公开 API | 需要 `READ_PROJECT` |
| 分类 | `management` | 至少一个分类 |
| 许可证 | `MIT` | `mit` |
| 简介 / 长描述非空 | ✅ | ✅ |
| 链接 | ≥1 组 | `source_url` |
| 平台 / 游戏版本 | 声明 `26.3` | 含 `26.3` |
| loader | （Hangar 只有 PAPER） | 含 `paper` + `folia` |
| 每版本资产 | 频道、`26.3`、**sha256** | — |

Hangar 部分不需要任何凭据（公开 API 就能读）；Modrinth 的项目在 draft / 审核中时，令牌没有 `READ_PROJECT` 就读不到，
脚本会如实报 `cannot read the project` 而不是假装通过 —— 这时要么临时勾上 `READ_PROJECT` 再跑，要么以项目页截图为准。

**2026-12-28 发布/审计结果**（对应 `v0.12.0`）：
- GitHub Release `v0.12.0`（tag 源 `8338739`）：资产 `RealTime-0.12.0.jar` **2,445,928 B**，sha256 `48a49e17…b94159e`（与本地可复现构建逐字节一致）。
- Hangar `0.12.0`（version id `37491`）：频道 `Release`、`PAPER 26.3`、sha256 与 GitHub 一致；版本描述使用 GitHub Release 说明自动写入；主页同步 4,555 字符并验证。
- Modrinth：版本 `0.12.0` 上传成功（version id `OZB24NFh`，`status: listed`，`paper`+`folia` / `26.3`）；项目仍处 Under Review，匿名 `/v2/version/OZB24NFh` 仍返回 404；项目简介 112 字符与正文 4,555 字符已同步并验证。
- 发布工作流 `Release` run `52213102344` 全绿（dry-run run `52212928899` 先行通过）。

**上一轮（2026-11-30，对应 `v0.11.0`）**：`platform-audit.sh` 全绿，
Hangar `0.11.0` 的频道/`26.3`/sha256 与 GitHub Release 一致；审计还覆盖 0.5.0–0.10.0 的 sha256。

上一轮（2026-11-29，对应 `v0.10.0`）：

Modrinth（`status: processing` / `requested_status: approved`，2026-11-23 提交审核、至今未公开）：

| 项 | 实际 | 结论 |
|---|---|---|
| id / slug / 标题 | `pRGtDpaD` / `realtimesignal` / `RealTime` | ✅ |
| 项目类型 | `plugin`（v2 显示 `mod` 属正常） | ✅ |
| 简介 / 长描述 | 112 字符 / 4,555 字符 | ✅ |
| 版本 | `0.4.0`–`0.10.0` 已创建（审核期间匿名/令牌都读不到版本对象） | ⏳ |
| 分类 | `management`、`technology`、`utility` | ✅ |
| 许可证 | `MIT` | ✅ |
| loader / 游戏版本 | `paper` + `folia` / `26.3` | ✅ |
| 链接 | source / issues / wiki | ✅ |
| 图标 | 已上传（96px webp） | ✅ |
| 截图 `gallery` | `[]` | ⚠️ 可选，建议后续补 1–2 张 |
| 版本 `0.10.0` | GitHub 资产 2,382,718 B / sha256 `81f03b48…`，Hangar 同值（见下） | ✅ |

> 审核期间 Modrinth 把版本对象也藏起来（`/v2/version/<id>` 与 `/v2/project/<id>/version` 都是 404，即使令牌有
> `READ_PROJECT`）。所以"上传的 jar 是否与 GitHub Release 一致"要等公开后再跑一次审计 —— Hangar 那份已经确认
> sha256 `8531becc…` 逐字节一致。

Hangar：

| 项 | Hangar 实际 | 结论 |
|---|---|---|
| 名称 / 许可证 / 链接 / 平台 / 关键词 | `RealTime` / `MIT` / Source+Issues+Wiki / `PAPER` / `redstone,time,clock,utility,folia` | ✅ |
| 分类 | `gameplay` | ✅（2026-11-26 改好） |
| 一句话简介 | 112 字符，与本文逐字一致 | ✅ |
| 长描述（`mainPageContent`） | 4,555 字符（`scripts/hangar-page.sh` 写入并已核对） | ✅ |
| `0.10.0` 资产 | 频道 `Release`、`PAPER 26.3`、2,382,718 B、sha256 `81f03b48…`（与 GitHub Release 一致） | ✅ |
| `0.11.0` 资产 | 频道 `Release`、`PAPER 26.3`、2,385,499 B、sha256 `706479f5…`（与 GitHub Release 一致） | ✅ |
| `0.12.0` 资产 | 频道 `Release`、`PAPER 26.3`、2,445,928 B、sha256 `48a49e17…b94159e`（与 GitHub Release 一致） | ✅ |
| 版本描述 | 从 `0.11.0` 起自动带上（`0.11.0` 1,306 字符；`0.12.0` 使用 GitHub Release 说明）；`0.4.0` = `MVP Version`、`0.5.0`–`0.10.0` 空（按维护者决定不再补） | ✅（见「版本页文案」） |

Modrinth 项目此时仍在 Under Review：令牌能读项目本体（简介/长描述/分类/链接/loader），
但版本对象对它也是 404，所以"上传的 jar 是否与 GitHub Release 一致"要等项目公开后再跑一次审计。

## 版本页文案（Hangar 的 version description）

**新版本自动带上**（2026-11-29 起）：`hangar-publish-plugin` 的 publication 有 `changelog` 字段，构建脚本现在把它
设成发布说明——发布工作流用 `-PhangarChangelogFile=dist/release-notes.md` 传入与 GitHub Release 相同的文本
（超过 2,000 字符按整行截断；手动发布时回退到 `CHANGELOG.md` 对应版本段）。
`./gradlew :realtime-paper:printHangarChangelog -PprojectVersion=X.Y.Z` 可以预览实际会发送的内容。

**已发布的 `0.4.0`–`0.10.0` 保持为空 —— 维护者 2026-11-29 决定不补**：这些版本发布时构建脚本还没设置
`changelog`，而 Hangar v1 API 没有"编辑已存在版本"的端点（`PATCH/POST/PUT
/api/v1/projects/{slug}/versions/{version}` 实测 405，`/edit`、`/description` 子路径 404），
补写只能网页逐版手工做，收益不值得。新版本从下一次发布起自动带说明。
