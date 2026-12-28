# Platform audit log (Hangar / Modrinth)

> 状态：生效中｜最后更新：2026-12-28
>
> 历史发布与平台状态记录。**当前权威平台文案与同步/审计规则见 [`platform-listings.md`](platform-listings.md)。**

## 2026-12-28 — v0.12.0

- GitHub Release `v0.12.0`（tag 源 `8338739`）：`RealTime-0.12.0.jar` **2,445,928 B**，sha256 `48a49e17…b94159e`（与本地可复现构建逐字节一致）。
- Hangar：`0.12.0` 发布成功（version id `37491`，频道 `Release`、`PAPER 26.3`、sha256 与 GitHub 一致；版本描述自动带入，主页同步并读回校验）。
- Modrinth：版本 `0.12.0` 上传成功（version id `OZB24NFh`，`status: listed`，`paper`+`folia` / `26.3`）；项目简介/正文同步成功。
- **待处理状态**：核查时 Modrinth 项目 `status` 为 **`rejected`**（`requested_status: approved`、`moderator_message: null`），公开页面返回 404，版本列表对 token 也不可见 → 需要维护者在 Modrinth dashboard 重新提交审核/处理拒绝；在恢复 `approved` 之前 `platform-audit.sh` 会明确失败。Hangar 的 Description（无 API）需按新权威文案手工同步。
- 本轮同时把平台文案收敛为单一来源、新增 `scripts/platform-listing.py` / `scripts/platform-sync.sh`、增强 `scripts/platform-audit.sh` 逐字审计与发布后强制审计闸门。

## 2026-11-30 — v0.11.0

- Hangar `0.11.0`（频道 Release、PAPER 26.3、2,385,499 B、sha256 `706479f5…`）与 GitHub Release 一致；首个自动带版本描述的版本。
- Modrinth `8XOupSDM` 上传；项目随后进入 Under Review / 后续状态见 2026-12-28 记录。

## 2026-11-29 — v0.10.0

- Hangar `0.10.0`（2,382,718 B，sha256 `81f03b48…`）与 GitHub Release 一致；页面文案 4,555 字符、简介 112 字符同步校验通过。
- Modrinth `0.4.0`–`0.10.0` 版本已上传；项目提交审核（Under Review）。
