# Platform audit log (Hangar / Modrinth)

> 状态：生效中｜最后更新：2026-12-28
>
> 历史发布与平台状态记录。**当前权威平台文案与同步/审计规则见 [`platform-listings.md`](platform-listings.md)。**

## 2026-12-28 — v0.13.0

- GitHub Release `v0.13.0`（tag 源 `295ecc9`，运行 `52264800391`）：`RealTime-0.13.0.jar` **2,446,057 B**，sha256 `59b523bf5293b3041d193cf191f2512e31069e916c6c0516bf3f902121ab48b8`（与本地可复现构建逐字节一致）；dry-run `52264571869` 先行通过。
- Hangar：`0.13.0` 发布成功（version id `37500`，频道 `Release`、`PAPER 26.3`、sha256 与 GitHub 一致；版本描述 1,158 字符自动带入；主页与简介同步逐字核对通过；`platform-audit.sh --version 0.13.0` Hangar 全 ok）。
- Modrinth：版本 `0.13.0` 上传步骤成功（项目 `status=processing`、`requested_status=approved` 正常审核中；版本列表接口暂 404，版本对象/文件大小待 `approved` 后复核）；项目简介/正文同步逐字一致。
- **审计口径修正（PR #114 / `295ecc9`）**：`platform-audit.sh` 允许 `processing` + `requested_status=approved`，审核中 versions 404 以 info 跳过；`rejected` / `withheld` / `draft` 仍失败。本地 `platform-audit.sh --version 0.13.0` 实时输出 `platform audit passed`。
- 本周期含：顶层 Tab 补全修复（PR #112）、项目图标更新（PR #111）、平台文案单一事实源 + 强制审计（PR #109、PR #114）。
- 2026-12-28 媒体预览：平台正文与 README/usage 加入两张 WebP 截图与 11.5 秒 MP4 链接（托管在 GitHub Release `media-v1`，不进入 git）；`platform-sync.sh` 推送后 `platform-audit.sh --version 0.13.0` 逐字核对通过。

## 2026-12-28 — v0.12.0

- GitHub Release `v0.12.0`（tag 源 `8338739`）：`RealTime-0.12.0.jar` **2,445,928 B**，sha256 `48a49e17…b94159e`（与本地可复现构建逐字节一致）。
- Hangar：`0.12.0` 发布成功（version id `37491`，频道 `Release`、`PAPER 26.3`、sha256 与 GitHub 一致；版本描述自动带入，主页同步并读回校验）。
- Modrinth：版本 `0.12.0` 上传成功（version id `OZB24NFh`，`status: listed`，`paper`+`folia` / `26.3`）；项目简介/正文同步成功。
- **待处理状态**：核查时 Modrinth 项目 `status` 为 **`rejected`**（`requested_status: approved`、`moderator_message: null`），公开页面返回 404，版本列表对 token 也不可见 → 维护者正在 Modrinth dashboard 处理；在恢复 `approved` 之前 `platform-audit.sh` 会明确失败。
- **2026-12-28 复核**：Hangar Description（无 API）已由维护者改为新的 102 字符权威文案，逐字一致；`platform-audit.sh --version 0.12.0` 对 Hangar 的简介/主页/版本/频道/26.3/sha256/版本描述全部通过。Modrinth 侧 summary/body/categories/license/source/game_versions/loaders 均一致，仍只剩 `status=rejected` 与 versions 404 两项（等待审核处理完成）。
- 本轮同时把平台文案收敛为单一来源、新增 `scripts/platform-listing.py` / `scripts/platform-sync.sh`、增强 `scripts/platform-audit.sh` 逐字审计与发布后强制审计闸门。

## 2026-11-30 — v0.11.0

- Hangar `0.11.0`（频道 Release、PAPER 26.3、2,385,499 B、sha256 `706479f5…`）与 GitHub Release 一致；首个自动带版本描述的版本。
- Modrinth `8XOupSDM` 上传；项目随后进入 Under Review / 后续状态见 2026-12-28 记录。

## 2026-11-29 — v0.10.0

- Hangar `0.10.0`（2,382,718 B，sha256 `81f03b48…`）与 GitHub Release 一致；页面文案 4,555 字符、简介 112 字符同步校验通过。
- Modrinth `0.4.0`–`0.10.0` 版本已上传；项目提交审核（Under Review）。
