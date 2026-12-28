# 文档与平台预览媒体（GitHub Release `media-v1`）

> 状态：生效中｜最后更新：2026-12-28
>
> 预览图片/视频**不提交到 git**，统一托管在 GitHub Release
> [`media-v1`](https://github.com/OrzMC/RealTime/releases/tag/media-v1)（pre-release）。
> 文档和平台长描述只引用稳定的 release asset URL，保持仓库轻量。

## 当前素材

| 文件 | 用途 | 尺寸 / 规格 | 大小 | sha256 |
|---|---|---|---:|---|
| `realtime-board.webp` | `/rtime board` 直驱七段灯牌截图（显示 `16:03:58`） | 1708×960，WebP q82 | 143,662 B（约 140 KB） | `a20b50e87ea802801dc7096f4f0655a097de323de9165c3042c39ab3e8ef59c9` |
| `redstone-sign.webp` | `/rtime create` 六讲台比较器信号钟截图 | 1708×960，WebP q82 | 168,458 B（约 164 KB） | `a9e0507ae24ea1a11d0c21975a4e5bcd356b4159bc20201f113c111529d9c094` |
| `realtime-demo.mp4` | 灯牌实时走秒演示 | 11.5 s，1600×1020，60 fps，H.264/yuv420p，CRF 20，faststart，无音轨 | 1,139,379 B（约 1.1 MB） | `005118260ab9df88b28ed45c203860fe41128efc040753d8e1cfd82e994aa3d0` |

稳定访问 URL（`media-v1`）：

- <https://github.com/OrzMC/RealTime/releases/download/media-v1/realtime-board.webp>
- <https://github.com/OrzMC/RealTime/releases/download/media-v1/redstone-sign.webp>
- <https://github.com/OrzMC/RealTime/releases/download/media-v1/realtime-demo.mp4>

引用位置（只维护这一组 URL）：

- `README.md` 的 `## Preview`
- `docs/usage.md` 的 `## 效果预览`
- `docs/operations/platform-listings.md` 的 `platform-body` 顶部 `## Preview`
  （由 `scripts/platform-sync.sh` 同步到 Hangar 主页和 Modrinth 长描述；截图直接引用上面的 asset URL；**视频链接指向
  `releases/tag/media-v1` 页面**而不是 `/releases/download/`——Modrinth 校验禁止在描述里放非图片的下载直链，
  否则 PATCH 会报 `project must have no required validation nags`）
- Modrinth 项目 Gallery：需在网页手动上传同一组截图（平台字段，脚本不同步）

## 源文件与压缩方式

原始素材保留在仓库外（不提交 raw PNG / MOV/QuickTime）。原始规格：

- 截图：`realtime_board.png` 1,833,596 B / 1708×960；`redstone_sign.png` 2,164,269 B / 1708×960。
- 视频：`realtime-video.mov` 14,249,118 B，2156×1374@60 fps，H.264 + AAC；原音轨实测峰值约 -50 dB（静音），故输出直接去掉音轨。

处理步骤：

1. 先用 **OrzTinyPNG** 的本地 `inspect` / `strip`（`metadata.py`）检查并清理 PNG 元数据：两张图报告为空（无 AI 溯源标记、无元数据，`strip` 无需改写）。
2. 截图转 WebP（无损尺寸，仅有损编码，便于网页/平台加载）：

   ```bash
   ffmpeg -i realtime-board.png -c:v libwebp -quality 82 -compression_level 6 realtime-board.webp
   ffmpeg -i redstone-sign.png -c:v libwebp -quality 82 -compression_level 6 redstone-sign.webp
   ```

3. 视频在**保持清晰度**的前提下压缩为通用 H.264 MP4（保留 60 fps、1600×1020、CRF 20，仅去掉静音音轨；从 14.2 MB 降到 1.1 MB）：

   ```bash
   ffmpeg -i realtime-demo.mov \
     -vf "scale=1600:-2:flags=lanczos,fps=60" \
     -c:v libx264 -preset slow -crf 20 -pix_fmt yuv420p \
     -movflags +faststart -an realtime-demo.mp4
   ```

> 说明：当前机器未配置 TinyPNG API key，因此图片压缩实际由 ffmpeg 转 WebP 完成（体积从 1.8/2.2 MB 降到 140/164 KB，且保留完整分辨率）；若之后配置了 OrzTinyPNG/TinyPNG API，也可以先用 `tiny` 压缩 PNG，再按上面的命令转 WebP。**原始 `.mov` / 原始 PNG 不入库。**

## 发布 / 更新媒体 Release

`media-v1` 是 pre-release，且 tag **不以 `v` 开头**：

- `release.yml` 只在 `v*` tag 触发，所以 `media-v1` 不会启动插件发布流程；
- 标为 pre-release，避免抢占 `/releases/latest`（`/rtime update` 的 GitHub fallback 仍取 `v0.13.0` 这类正式版）。

上传命令（示例）：

```bash
gh release create media-v1 --target main --prerelease \
  --title "RealTime media assets (v1)" \
  --notes-file media-notes.md \
  realtime-board.webp redstone-sign.webp realtime-demo.mp4
```

更新素材时创建 **`media-v2`**（同样 `--prerelease` + 非 `v*` 前缀），上传新文件后把
`README.md`、`docs/usage.md`、`docs/operations/platform-listings.md` 中的 URL 统一换为 `media-v2`，
再运行：

```bash
HANGAR_API_TOKEN=... MODRINTH_TOKEN=... scripts/platform-sync.sh
MODRINTH_TOKEN=... scripts/platform-audit.sh --version <当前版本>
```

验证要点：

- `gh api repos/OrzMC/RealTime/releases/latest --jq .tag_name` 仍返回最新的 `vX.Y.Z`；
- 三个 asset URL 返回 HTTP 200；
- 平台正文逐字审计通过。

## 为什么不用仓库 / Git LFS

- Git 历史永久保存二进制对象，视频和截图每次更新都会叠加 clone/fetch 体积；RealTime 仓库 `.git` 约 1.2 MB，原始素材约 18 MB；
- Git LFS 对公开仓库的普通 clone 仍需下载 LFS 对象并受带宽配额限制；
- GitHub Release asset 不进入 git，CDN 公开访问，适合文档截图和短视频；需要更新时用新 `media-vN` 保持旧链接可审计。
