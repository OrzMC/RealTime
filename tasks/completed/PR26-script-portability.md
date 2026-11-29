# PR26 — 开发脚本跨平台：CRLF 门禁、去 jq、SHA-256 与原地编辑的回退

> 状态：merged（[PR #95](https://github.com/OrzMC/RealTime/pull/95) → `bec8d37`）｜创建：2026-11-29 ｜依赖：无

## 目标

`./scripts/verify.sh`（以及它调用的 release 脚本、三个 smoke 脚本）在 **Linux CI、macOS、Windows Git Bash** 上
行为一致：不需要 `jq`，不依赖 GNU 专有参数，CRLF 门禁不再误报。

## 背景（都是本机实测）

| 现象 | 根因 |
|---|---|
| Windows Git Bash 上 `./scripts/verify.sh` 一进门就报"所有文件都有 CR" | 门禁用 `git grep -e $'\\r'`；Git for Windows 会规范化模式，结果匹配每一行 |
| `bash scripts/test-release-scripts.sh` 退出 127（`jq: command not found`） | `distribution-check.sh` 的 payload 预览与 `--remote` 校验用 jq |
| macOS 默认没有 `sha256sum` | 三个 smoke 脚本用 `sha256sum --check` 校验服务端 jar |
| macOS 的 `sed -i` 需要 `-i ''` | `test-release-scripts.sh` 使用 GNU 语法 |
| smoke 脚本用 jq 解析 PaperMC v3 builds | 本机没有 jq 时三个 smoke 脚本直接失败 |

## 不在范围内

- `.github/workflows/release.yml` 里的 jq：跑在 `ubuntu-latest`，jq 预装，改它风险大于收益。
- 用 Python/Node 替换 bash 解析：两者的可用性在 Windows 上更差（本机 `python3` 是 Microsoft Store 的占位程序）。
- CRLF 门禁的自动化自测：需要往工作区写入 CRLF 文件，会给并行任务添麻烦（本 PR 用手工探针验证，见证据）。

## 依赖

- 平台/上游能力：`git ls-files --eol`（git ≥ 2.10，CI 与开发者都满足）。
- 其他 PR：无。
- 需要维护者决策的点：无。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` / `realtime-paper` | 无（不碰产品代码） |
| `scripts/verify.sh` | CRLF 门禁改用 `git ls-files --eol` 的 `w/crlf` / `w/mixed`；排除 `*.bat/*.cmd/*.ps1`；二进制天然不在报告里 |
| `scripts/_common.sh` | 新增 `sha256_file`（`sha256sum` → `shasum -a 256` → `openssl dgst -sha256`）、`sha256_verify`、`json_flatten_records`、`paper_stable_build`、`json_has`、`json_escape` |
| `scripts/distribution-check.sh` | payload 预览改为脚本内转义输出；`--remote` 的 Modrinth 版本/loader 校验改用 `json_has` |
| `scripts/smoke-{server,device-cleanup,update}.sh` | 改为 `source _common.sh`，用 `paper_stable_build` 解析 PaperMC builds、用 `sha256_verify` 校验 jar |
| `scripts/test-release-scripts.sh` | `sed -i` → `replace_in_place`（临时文件替换） |
| schema / 配置 | 无 |
| 文档 | `docs/development/setup.md`（脚本依赖说明）、`CHANGELOG.md`、`tasks/roadmap.md` |

## 约束

- 只改脚本与文档，不改产品行为；`_common.sh` 的新函数都用 POSIX/bash 内建 + `git`/`sed`/`awk`/`grep`。
- 保持 CI 行为不变：Linux 上仍走同一套命令（`sha256sum` 分支）。
- 不引入新依赖；没有 `jq` 也能跑，有 `jq` 的机器也不会因此变差。

## 验收标准

1. [x] Windows Git Bash 上 `./scripts/verify.sh` 全流程通过（此前在 CRLF 门禁和 `distribution-check.sh` 两处失败）。
2. [x] 负向验证：往 index 放一个 CRLF 文件后，`verify.sh` 如实报出该文件（且不再列出全部文件）。
3. [x] `bash scripts/distribution-check.sh --version 0.10.0` 输出合法 JSON 预览并通过。
4. [x] `bash scripts/distribution-check.sh --remote` 通过（`Modrinth knows game version 26.3` / loaders）。
5. [x] `paper_stable_build` 对真实 PaperMC v3 响应的解析结果与 API 一致（`id 265`，sha256 `2c64cbdd…`）。
6. [x] 三个 smoke 脚本 `bash -n` 通过，且不再出现 `jq` / `sha256sum` 调用。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./scripts/verify.sh`（Windows Git Bash） | 通过：`BUILD SUCCESSFUL`、`Release script tests passed.`、`Distribution check tests passed.` | 2026-11-29 |
| CRLF 负向探针 | 放入 `scripts/.crlf-probe.txt`（CRLF）→ 门禁只报这一个文件；删除后通过 | 2026-11-29 |
| `distribution-check.sh --version 0.10.0` | 预览 JSON 合法，`distribution check passed` | 2026-11-29 |
| `distribution-check.sh --remote` | `Modrinth knows game version 26.3`、`loader paper/folia`，`distribution check passed` | 2026-11-29 |
| `paper_stable_build` | 输出 `…/paper-26.3-265.jar 2c64cbdd…` | 2026-11-29 |
| PR CI（[#95](https://github.com/OrzMC/RealTime/pull/95)） | `verify`、`validate` pass；Paper + Folia 的 `smoke`/`cleanup-smoke`/`placeholderapi-smoke`/`update-smoke` 全部 pass（10 个检查全绿） | 2026-11-29 |

## 后续

- 可以给 `verify.sh` 的 CRLF 门禁加自测（在临时 clone 里做），目前用人工探针。
- `release.yml` 若将来希望也在 Windows 上跑，再统一 jq 的替换。
- 建议把 `shellcheck` 接进 CI（需要先处理既有告警），能提前发现这类平台差异。
