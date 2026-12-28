# PR28 — 平台发布文案单一事实源与一致性闸门

> 状态：merged — PR #109（squash `effaaec`，CI 10/10 全绿）
>
> 契约归档：`tasks/completed/`，证据见下文。

## 目标

Hangar 与 Modrinth 的一句话简介、长描述只维护**一份**权威内容，并由同一套脚本同步；发布工作流在发布后逐字核对页面内容与最新版本状态，不一致就让发布任务失败，避免反复手工对齐。

## 背景

- 0.12.0 已发布，但两个平台的页面仍停留在旧描述（只讲讲台钟、未提 `/rtime board`、仍写 "Five to write"），说明文案源本身会随产品迭代漂移。
- Hangar 与 Modrinth 的页面同步各自实现解析，且 `modrinth-page.sh` 读回不一致只打印 warn 不失败；`platform-audit.sh` 只检查长度非空/短简介精确匹配，不核对长描述正文、不检查 Modrinth 项目状态（当前实测为 `rejected`）与最新版本状态；`continue-on-error` 让页面同步失败仍显示绿色发布。
- 目标不是再造文档，而是**唯一来源 + 自动同步 + 失败可见**。

## 不在范围内

- 不处理 Modrinth 人工审核/申诉本身（平台侧 `rejected` 需要维护者在 dashboard 重新提交；本任务只让审计显式失败并提示）。
- 不改变平台发布格式/加载器/游戏版本策略。

## 依赖

- 平台能力：Hangar main page PATCH（`edit_page`）、Modrinth project PATCH（`WRITE_PROJECT`）、公开版本/项目 API。
- 需要维护者操作：Hangar 项目 Description 等没有 API 的字段需按权威文案手工改一次；Modrinth 被拒项目需在网页重新提交审核。

## 范围

| 模块 | 改动 |
|---|---|
| 文档 `docs/operations/` | 重写 `platform-listings.md` 为唯一权威文案（摘要 + 长描述，带明确标记）+ 元数据/同步说明；历史审计移到 `platform-audit-log.md` |
| 脚本 `scripts/` | 新增 `platform-listing.py` 统一解析；`hangar-page.sh`/`modrinth-page.sh` 改用统一解析、失败退出非 0；新增 `platform-sync.sh`（可重试同步两平台）；增强 `platform-audit.sh`（逐字比对摘要/正文、检查项目状态与最新版本/校验和） |
| CI / 发布流程 | `release.yml` 发布后统一同步 + 强制审计；`distribution-check.sh` 增加离线一致性检查（权威文案存在且覆盖所有 `/rtime` 命令词） |
| 文档 `docs/release/` | 更新 `distribution.md`、`process.md` 说明新流程与失败处理 |

## 约束

- 不引入新依赖；脚本跨平台（Windows Git Bash / macOS / Linux，python3 仅用于 JSON/文本解析，与现有脚本一致）。
- 凭据仍只在 `release` 环境；脚本不打印 token。
- 不过度阻断：发布产物/版本上传照常先行；页面同步支持重试，最终审计失败必须让 release job 变红（不能再静默绿色）。
- 不覆盖非自己的版本记录；历史版本描述策略不变。

## 验收标准

1. [x] 离线：`platform-listings.md` 只有一组权威 summary/body；两个同步脚本和审计脚本用同一 `platform-listing.py` 解析。
2. [x] 离线：`scripts/verify.sh` 通过；`distribution-check.sh` 在权威文案缺少某个 `CommandSyntax` 命令词时失败（负向测试）。
3. [x] 同步：`platform-sync.sh` 本地可推送（或在无凭据时明确 skip）；读回不一致时非 0。
4. [x] 审计：`platform-audit.sh --version X.Y.Z` 逐字核对 Hangar/Modrinth 摘要与正文；检查 Hangar 最新版本为预期版本/Release/26.3/sha 与 GitHub 一致；检查 Modrinth 项目状态为 approved 且最新版本可对齐（当前 rejected 会明确失败）；本地测试证明漂移会失败。
5. [x] 发布流程：`release.yml` 在发布版本后调用 `platform-sync.sh` + `platform-audit.sh --version`，同步/审计失败不再被 `continue-on-error` 吞掉；`distribution-check.sh` 检查接线。
6. [x] 文档/CHANGELOG 更新；PR 合并后把契约移入 `tasks/completed/` 并记录证据。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./scripts/verify.sh` | 全绿（321 tests；含 `distribution-check` / `test-release-scripts` 新负向用例） | 2026-12-28 |
| PR CI（job 列表） | PR #109 10/10 全绿：validate, verify, smoke (paper), smoke (folia), cleanup-smoke (paper), cleanup-smoke (folia), update-smoke (paper), update-smoke (folia), placeholderapi-smoke (paper), placeholderapi-smoke (folia) | 2026-12-28 |
| 实时平台同步/审计 | 本地已推送：Hangar 主页与 Modrinth description 102 / body 4,028 读回一致。维护者已手工修正 Hangar Description（102 字符，与权威源逐字一致），`platform-audit.sh --version 0.12.0` 对 Hangar 全部通过（简介、主页正文、9 个版本、最新 0.12.0/Release/26.3/sha256/版本描述 1,815 字符）；Modrinth summary/body/categories/license/source/game_versions/loaders 均通过，项目 `status=rejected` 处理中，故审计只剩 status rejected 与 versions 404 两项失败 | 2026-12-28 |
| 合并提交 | `effaaec` feat(platform): 统一 Hangar/Modrinth 发布文案源并加发布后强制审计 (#109) | 2026-12-28 |

## 后续

- Hangar Description 已修复并纳入审计通过。
- Modrinth 项目 `status=rejected` 由维护者处理中；恢复 `approved` 后重跑 `MODRINTH_TOKEN=... scripts/platform-audit.sh --version 0.12.0`，应全绿（届时版本列表也可读，需确认最新版本为 0.12.0 且文件大小一致）。
