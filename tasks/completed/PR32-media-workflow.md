# PR32 — 可复用的预览媒体压缩与 GitHub Release 分发工作流

> 状态：merged — PR #116（squash `9b5b519`，CI 10/10 全绿） ｜ 创建：2026-12-28 ｜ 依赖：无

## 目标

把「截图/视频压缩到清晰可读且体积小 → 用 pre-release `media-vN` 分发 → 同步并审计平台文案」的流程沉淀为仓库内脚本和项目知识，下次迭代只需三条命令即可复用，不再手工摸索 ffmpeg 参数/Release 上传/平台限制。

## 背景

本次把两张 1.8/2.2 MB PNG 截图和 14.2 MB MOV 演示视频压缩到 141/165 KB WebP 与 1.1 MB MP4，并托管到 GitHub Release `media-v1`。过程中确认的知识点：

- 原始二进制提交进 git 会永久膨胀 clone/fetch；GitHub Release pre-release 资产可直接被 Markdown 图片/链接引用且不进 git；
- `media-v1` tag 不能以 `v` 开头（否则触发 `release.yml`），且必须 `--prerelease`（否则抢占 `/releases/latest` 影响 `/rtime update`）；
- Modrinth 校验禁止项目描述内出现非图片的 `/releases/download/` 直链（否则 PATCH 报 validation nag），视频链接应指向 `releases/tag/media-vN` 页面；
- 截图 WebP q82 可无损分辨率降到 ~8%；视频 H.264 CRF20 / 1600w / 60fps 可保留清晰度；静音音轨自动去掉可减小体积。

## 不在范围内

- 不改变 README/平台当前引用的 `media-v1` 资产本身；
- 不自动修改平台 Gallery（仍需网页手动上传截图）；
- 不引入 TinyPNG API key 依赖（OrzTinyPNG 仅作为可选元数据检查步骤）。

## 范围

| 模块 | 改动 |
|---|---|
| `scripts/prepare-media.sh` | 一条命令批量处理图片/视频：图片→全尺寸 WebP q82；视频→H.264 CRF20/≤1600w/60fps/faststart，静音音轨（max ≤ -45dB）自动去掉、非静音保留 AAC；归一化输出文件名并生成 `SHA256SUMS`；支持环境变量调整质量/宽度/帧率 |
| `scripts/publish-media.sh` | 发布到 `media-vN` pre-release：强制 tag 正则、拒绝重复 release、`--prerelease`、`--dry-run`、按资产列表生成 release notes、验证 `/releases/latest` 仍为 `v*` 且各资产 URL 200 |
| 文档 | `docs/operations/media.md` 增加快速流程；`AGENTS.md` 必读入口、`docs/development/setup.md` 依赖说明、`CHANGELOG [Unreleased]` |
| 测试 | `scripts/test-release-scripts.sh` 覆盖 publish-media `--dry-run` 与非法 tag 拒绝、prepare-media `--help` |

## 验收标准

1. [x] `scripts/prepare-media.sh` 用原始素材重现与 `media-v1` 完全一致的 3 个资产 sha256（141/165 KB WebP + 1.1 MB MP4）。
2. [x] `scripts/publish-media.sh --dry-run media-v2 <dir>` 列出资产和 URL 且不调用网络；`v*` tag 被拒绝。
3. [x] `./scripts/verify.sh` 全绿（含新增 media 脚本测试）。
4. [x] 文档/AGENTS/setup/CHANGELOG 更新，下次更新按 `docs/operations/media.md` 快速流程执行。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| 复现压缩 | `/tmp/rt-media-prepared`: `realtime-board.webp` 143,662 B `a20b50e8…f59c9`, `redstone-sign.webp` 168,458 B `a9e0507a…c094`, `realtime-demo.mp4` 1,139,379 B `00511826…3d0` — 与 `media-v1` 资产 sha256 完全相同 | 2026-12-28 |
| `./scripts/verify.sh` | BUILD SUCCESSFUL（323 tests；Release script tests + Distribution check tests 含新增 media 脚本用例通过）；`bash -n` 三个脚本通过 | 2026-12-28 |
| PR CI（job 列表） | PR #116 10/10 全绿：validate, verify, smoke (paper), smoke (folia), cleanup-smoke (paper), cleanup-smoke (folia), update-smoke (paper), update-smoke (folia), placeholderapi-smoke (paper), placeholderapi-smoke (folia) | 2026-12-28 |
| 合并提交 | `9b5b519` docs(media): 添加效果预览并由 GitHub Release media-v1 托管媒体 (#116) | 2026-12-28 |

## 后续

- 合并后与 PR #116（效果预览）一起作为媒体工作流的首次落地；以后更新素材按 `docs/operations/media.md` 快速流程递增 `media-vN`。
