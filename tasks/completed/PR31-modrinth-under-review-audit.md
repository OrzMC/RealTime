# PR31 — 平台审计允许 Modrinth 正常审核中项目

> 状态：merged — PR #114（squash `295ecc9`，CI 10/10 全绿） ｜ 创建：2026-12-28 ｜ 依赖：PR28

## 目标

`platform-audit.sh` 不再把 Modrinth 正常审核中（`status=processing` 且 `requested_status=approved`）误判为发布失败；审核期间仍核对项目文案/元数据，版本列表因项目未公开而 404 时以 info 跳过，待 `approved` 后重跑审计核对版本/文件大小。

## 背景

- 复现：PR #109 引入 `platform-audit.sh` 要求 Modrinth `status=approved`。维护者重新提交审核后项目状态为 `processing` / `requested_status=approved`，本地审计（`MODRINTH_TOKEN=... scripts/platform-audit.sh --version 0.12.0`）报 `FAIL project status is processing (expected approved)`。
- 既有文档（`docs/release/distribution.md` §4.1.1）明确：Under Review（API `status: processing`）期间可以继续上传版本，新版本会跟随项目一起审核，不报错；0.12.0 发布时就是在 Under Review 上传成功的。
- 因此把 `approved` 作为唯一允许状态是审计策略过严，会阻塞正常发布；真正需要失败的是 `rejected` / `withheld` / `draft` 或 `processing` 但 `requested_status != approved`。

## 不在范围内

- 不修改 Modrinth 平台侧审核/上传逻辑或 `release.yml` 的版本上传 payload。
- 不改变 Hangar 审计、简介/正文逐字比对、GitHub Release 资产校验。
- 不尝试绕过项目被拒/下架状态。

## 依赖

- Modrinth API v2 `GET /v2/project/{id}` 返回 `status` / `requested_status`（需 `READ_PROJECT`，与现有审计一致）。
- 审核通过后版本列表接口恢复 200 时，现有完整版本/文件大小校验继续生效。

## 范围

| 模块 | 改动 |
|---|---|
| `scripts/platform-audit.sh` | 接受 `approved` 或 `processing + requested_status=approved`；仅正常审核中允许 versions 404 以 info 跳过；rejected/withheld/draft 等仍失败；approved 但 versions 读不到仍失败 |
| 文档 | `docs/operations/platform-listings.md`、`docs/release/distribution.md`、`docs/release/process.md` 同步状态口径 |
| CHANGELOG | `[0.13.0]` 内部变更补记（本次随 0.13.0 发布） |

## 约束

- 不降低其他任何审计项（文案逐字、Hangar 版本、GitHub 资产、token 必需）。
- `approved` 时必须完整校验 Modrinth 最新版本/类型/loaders/26.3/文件大小/changelog。

## 验收标准

1. [x] `processing` + `requested_status=approved` 时本地审计对 Modrinth 项目状态/文案/元数据通过，versions 404 打印 info 不失败。
2. [x] `rejected` / `withheld` / `draft` 仍明确失败（代码分支保留）。
3. [x] `bash -n scripts/platform-audit.sh` 与 `./scripts/verify.sh` 通过。
4. [x] 文档与 CHANGELOG 更新；PR CI 全绿。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| 本地实时审计 | `MODRINTH_TOKEN=... MODRINTH_PROJECT_ID=pRGtDpaD HANGAR_PROJECT_ID=RealTime bash scripts/platform-audit.sh --version 0.12.0` → **platform audit passed**（Modrinth status=processing 通过，versions 404 以 info 跳过；Hangar 全 ok） | 2026-12-28 |
| `./scripts/verify.sh` | BUILD SUCCESSFUL（323 tests；Release/Distribution script tests 通过）；`bash -n scripts/platform-audit.sh` 通过 | 2026-12-28 |
| PR CI（job 列表） | PR #114 10/10 全绿：validate, verify, smoke (paper), smoke (folia), cleanup-smoke (paper), cleanup-smoke (folia), update-smoke (paper), update-smoke (folia), placeholderapi-smoke (paper), placeholderapi-smoke (folia) | 2026-12-28 |
| 合并提交 | `295ecc9` fix(release): 平台审计允许 Modrinth 正常审核中项目 (#114) | 2026-12-28 |

## 后续

- Modrinth 项目恢复 `approved` 后，重新运行 `platform-audit.sh --version 0.13.0` 核对版本列表、version_type/loaders/26.3/changelog/文件大小。
