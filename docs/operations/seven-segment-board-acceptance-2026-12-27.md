# 七段红石灯牌真机验收（一次性 Paper / Folia，2026-12-27）

> 状态：**PASS** · 日期 2026-12-27（Asia/Shanghai）· 被测构建 `0.12.0-SNAPSHOT`（PR27 / 分支 `feat/seven-segment-board`）
> 回答的问题：`/rtime board` 在真实 Paper/Folia 26.3 上建出来的七段红石灯牌，是否真的按墙上时钟点亮/熄灭每一盏灯，
> 以及 `off` / `on` / `remove` / 清理队列在真实服务器上能不能收敛？

## 环境

| 项 | 值 |
|---|---|
| Paper | Paper **26.3-278**（`paper-26.3.jar`，sha256 `4f241ca1…5683a80`） |
| Folia | Folia **26.3-31**（`ver/26.3.x@78a3f62`，2026-12-12，sha256 `c6c4db65…49a086e`） |
| Java | Temurin 25.0.5 |
| 插件 | 真机验收用 `RealTime-0.12.0-SNAPSHOT.jar`（2,417,532 B，sha256 `1529c8f1…7fad671`）；验收后追加了“模块关闭时不向空气新放灯”防护（单测 `a board with the redstone module off is not placed and settles existing lamps dark` 覆盖，未改变真机路径），最终 PR 构建 2,417,638 B sha256 `680f50d9…efee98` |
| 实例 | 一次性实例；端口/RCON/目录隔离，测试后不使用（不触碰任何在用服务器） |
| 验收探针 | 一次性 `BoardProbe`：每秒在对应 region 上读取灯牌 102 盏红石灯的 `RedstoneLamp[lit]`，与当前 `Asia/Shanghai` 墙上时钟按同一套七段码表比对；另一次性 `BoardAccept` 用一个模拟玩家 sender 调用真实 `/rtime board` 命令（RCON 控制台无法提供玩家位置/朝向） |

## 被测布局

- 在空世界、`world` 的 `(0, 100, 0)` 用真实 `/rtime board wall2 at 0 100 0 facing east` 创建 `second` 精度灯牌：
  **6 位 × 17 盏 = 102 盏红石灯**，平面 `x=0`，`z=0..22`，`y=100..106`，横跨 **2 个区块**（chunk `0,0` 与 `0,1`）。
- `forceload add 0 0`、`forceload add 0 16` 保证两个区块加载（与线上一致）。
- 探针每次采样都读取该灯牌的全部 102 盏灯，检查 `air=0`、`other=0`、`unloaded=0`、`mismatches=0`
  （`mismatches` = 与墙上时钟七段码不一致的灯数）。

## 结果

### Paper 26.3-278

```
[03:31:55 INFO]: [BoardProbe] PROBE board t=03:31:55 expected=03:31:55 total=102 lit=70 air=0 other=0 unloaded=0 mismatches=0
[03:31:56 INFO]: [BoardProbe] PROBE board t=03:31:56 expected=03:31:56 total=102 lit=72 air=0 other=0 unloaded=0 mismatches=0
[03:31:57 INFO]: [BoardProbe] PROBE board t=03:31:57 expected=03:31:57 total=102 lit=64 air=0 other=0 unloaded=0 mismatches=0
[03:31:58 INFO]: [BoardProbe] PROBE board t=03:31:58 expected=03:31:58 total=102 lit=74 air=0 other=0 unloaded=0 mismatches=0
[03:31:59 INFO]: [BoardProbe] PROBE board t=03:31:59 expected=03:31:59 total=102 lit=72 air=0 other=0 unloaded=0 mismatches=0
[03:32:00 INFO]: [BoardProbe] PROBE board t=03:32:00 expected=03:32:00 total=102 lit=81 air=0 other=0 unloaded=0 mismatches=0
```

- 8 秒连续采样（每秒一次，跨整分 `03:31:59 → 03:32:00`）全部 `total=102 / air=0 / other=0 / unloaded=0 / mismatches=0`；
  秒个位变化导致 `lit` 在 64–81 之间逐秒变化。
- `/rtime status`：`钟：1 台（开着 1 台）· 槽位：0`、`灯牌：1 台 · 红石灯：102 盏`、
  `变化：204 · 无变化：0 · 非法方块：0 · 写入失败：0`。
- `/rtime off wall2` 后探针：`lit=0`、102 盏灯仍在（`air=0 / other=0`）；`/rtime on wall2` 后恢复 `mismatches=0`。
- `/rtime remove wall2`：提示已自动关机并清理入队；4 秒后 `cleanup` 为空、`devices.yml` 回到
  `devices: [] / cleanup-jobs: []`，探针：`air=102 lit=0`。清理队列收敛。

### Folia 26.3-31

- 同样用真实 `/rtime board wall2 at 0 100 0 facing east` 创建（`ACCEPT_BOARD ok=true`，日志
  `RealTime board 'wall2' ... created ... HHmmss 102 lamps, anchor 0,100,0`）。
- 跨 2 个区块（`z=0..15` 与 `z=16..22`，两个 region）连续采样全部 `mismatches=0`：

```
[03:36:29 INFO]: [BoardProbe] PROBE board t=03:36:29 expected=03:36:29 total=102 lit=83 air=0 other=0 unloaded=0 mismatches=0
[03:36:30 INFO]: [BoardProbe] PROBE board t=03:36:30 expected=03:36:30 total=102 lit=82 air=0 other=0 unloaded=0 mismatches=0
[03:36:31 INFO]: [BoardProbe] PROBE board t=03:36:31 expected=03:36:31 total=102 lit=72 air=0 other=0 unloaded=0 mismatches=0
```

- `/rtime off wall2`：`lit=0`、灯体保留；`/rtime on wall2`：恢复 `mismatches=0`。
- `server.log` 无 `Thread failed main thread check`、无线程归属报错、无异常/ERROR。
- 早先 seeded 灯牌场景还验证了 `rtime remove` 清理把 102 盏灯全部清成空气（`air=102`）且 `cleanup` 队列清空。

## 过程中发现并修掉的真实问题

**红石灯直驱写入必须 `applyPhysics=false`**。第一次验收用 `setBlockData(..., true)` 时，真实服务器上只有约 15 盏灯保持亮：
红石灯在收到邻居更新（相邻灯被放置/切换触发）时会按「有没有红石信号」重新计算 `lit`，而直驱灯牌根本没有红石线，
于是已点亮的灯被邻接更新熄灭。改为 `setBlockData(..., false)` 后 Paper/Folia 均 102/102 精确匹配；
`RedstoneDeviceManagerBoardTest` 增加了“灯牌写入不得带 physics=true”的回归断言。

## 2026-12-28 补充验收：简化命令 + 高对比度 + 正反面标记

根据维护者手动验收反馈（指令过长、白天对比度低、正反面难区分）调整后，在一次性 Paper 26.3-277 上复验：

- 布局：`minute`，锚点 `(16, 100, 0)` facing east；灯位亮段 = `redstone_lamp[lit=true]`，暗段 = `black_concrete`；
  正面左下角（`15 100 0`）= `stone_button[face=wall,facing=west]`。
- 方块探针结果（`execute if block ... run say`，均在 `server.log` 命中）：
  - `MARKER_OK`（正面按钮 blockstate 正确附着）、`ACTIVE_OK`（小时十位亮段是点亮红石灯）、`DARK_OK`（中段暗段是黑色混凝土）
  - `/rtime off wall` 后 `OFF_DARK_OK`（亮段变黑色混凝土）且 `OFF_MARKER_OK`（按钮保留）
  - `/rtime on wall` 后 `ON_ACTIVE_OK`（亮段恢复红石灯）
  - `/rtime remove wall` 后 `/rtime cleanup` 为空，`CLEAN_CELL_OK`、`CLEAN_MARKER_OK`（段位与按钮都清成空气）
- `/rtime status`：`灯牌：1 台 · 段位：68 个`、`展示方块：放置 1`、`非法方块：0`、`写入失败：0`；`server.log` 无异常/ERROR。
- 该次验证 jar sha256 `efa5f4a9…7174b6e`；命令最简形式 `/rtime board`（自动名 `board-1`、默认 `minute`）由单元测试覆盖。

## 2026-12-28 最终版验收：默认按秒 + 闪烁冒号 + 背板

按维护者最终要求调整（默认 `second`、`HH:MM:SS` 形式且 `:` 每 0.5 秒闪烁、去掉按钮改为背面深板岩瓦背板）后，
在一次性 Paper 26.3-277（`paper-26.3-277.jar`）上复验：

- 布局：`minute`（便于手工验证 119 块背板），锚点 `(16, 100, 0)` facing east；显示层 `x=16`（17×7），
  冒号点 `(16,104,8)`/`(16,102,8)`，背板 `x=17` 整面 `deepslate_tiles`（17×7 = 119 块）。
- 方块探针（`execute if block ... run say`，均在 `server.log` 命中）：
  - `ACTIVE_OK`（亮段=点亮红石灯）、`DARK_OK`（暗段=黑色混凝土）、`BACKING_OK`（背面整面深板岩瓦）
  - `/rtime off wall`：`OFF_DARK_OK`（亮段变黑）、`OFF_COLON_OK`（冒号也变黑）、`OFF_BACKING_OK`（背板保留）
  - `/rtime on wall`：`ON_ACTIVE_OK`（恢复红石灯）
  - `/rtime remove wall`：`cleanup` 为空，`CLEAN_CELL_OK`、`CLEAN_BACKING_OK`（段位/冒号与背板均清成空气）
- `/rtime status`：`灯牌：1 台 · 段位：70 个`、`展示方块：放置 119`、`非法方块：0`、`写入失败：0`；`server.log` 无异常/ERROR。
- 冒号 0.5 秒闪烁由 `RedstoneDeviceManagerBoardTest > colon dots blink every half second without disturbing the digits` 单测断言
  （模拟时钟推进 500ms 只切换两个冒号点，移动段位不变）；另 `变化` 计数在运行期间以 2 个冒号/500ms 递增。
- 本次验证 jar sha256 `4bd581a0…f9442b`（最终 PR 构建同源）。

## 2026-12-28 字形修复验收：3×7 点阵 + 黑色背板

根据维护者反馈（0/1/4/7 等数字断开/显小、背板与暗格不同材质）修改后，在一次性 Paper 26.3-277 上复验：

- 新板改为完整 **3×7 点阵字形**（21 格/位）：0 边框连续、1/4/7 右列通高、所有数字满 7 行；
  冒号仍为 0.5 秒闪烁；背板改为与暗格相同的 `black_concrete`。
- minute 布局（锚点 `(16, 100, 0)` facing east）：84 点阵格 + 2 冒号 = 86 段，背板 17×7 = 119 块 `black_concrete`。
- 方块探针均命中：`PIXEL_LIT_OK`（0 的左上点阵格为红石灯）、`PIXEL_DARK_OK`（0 的中心暗格为黑色混凝土）、
  `BACKING_OK`（背后背板为黑色混凝土）；`/rtime off wall` 后 `OFF_OK`（亮格变黑混凝土），`/rtime on wall` 后 `ON_OK`；
  `/rtime remove wall` 后 `cleanup` 为空，`CLEAN_OK`、`CLEAN_BACKING_OK`（点阵格与背板均清成空气）。
- `/rtime status`：`灯牌：1 台 · 段位：86 个`、`展示方块：放置 119`、`非法方块：0`、`写入失败：0`；`server.log` 无异常/ERROR。
- 旧版段条灯牌（`lamps:` 而非 `pixels:`）仍可加载，不报配置错误；重建后获得新点阵字形与黑色背板。
- 本次验证 jar sha256 `dd836a99…8f80d56`。

## 2026-12-28 补充：修复 8 的点阵字形

真机验收发现 `8` 被写成了全亮 3×7 实心块（所有 21 格全亮），看起来像一块亮板而不是数字 8。
字形表已改为边框 + 中横（`111/101/101/111/101/101/111`），上下两个内圈保持黑色，与 0/6/9 风格一致；
新增单测断言 8 的中心列在第 1/2/4/5 行必须为暗。验证 jar sha256 `f55c3f82…534e020`，
`./scripts/verify.sh` 全绿（319 tests）。

## 2026-12-28 补充：背板四周 1 格黑色边框（padding）

根据反馈在背板上/下/左/右各外扩 1 格黑色混凝土：显示层不变，背板面积变为 `(宽+2) × 9`
（`second` 29×9 = 261 块，`minute` 19×9 = 171 块）；像素板加载时由 `inferBoard` 从像素坐标恢复锚点/朝向并
自动重建带边框背板，旧的窄背板数据无需重建。

一次性 Paper 26.3-277 复验（seed 一个 pixel minute 板 + 旧 17×7 无边框背板数据，锚点 `(16, 200, 0)` facing east）：
- `/rtime status`：`灯牌：1 台 · 段位：86 个`、`展示方块：放置 171`、`非法方块：0`、`写入失败：0`。
- 边界探针命中：`CORNER_BL_OK`（`17,199,-1` 左下 padding 角）、`CORNER_TR_OK`（`17,207,17` 右上 padding 角）、
  `BACKING_OK`（中心背板），证明旧数据被自动扩为带边框背板。
- `/rtime remove wall` 后 `cleanup` 为空，`CLEAN_MARGIN_OK`、`CLEAN_CENTER_OK`（边框与中心背板均清成空气）；无 ERROR。
- 验证 jar sha256 `fa8eaf04…f6a29fe`；`./scripts/verify.sh` 全绿（321 tests）。

## 备注

- **维护者手动验收通过（2026-12-28）**：在 Paper 与 Folia 核心的本地测试服（MCSM `MCSM-716c2f` / `MCSM-8A932D`）上完成
  最终版（默认按秒、3×7 点阵、闪烁冒号、黑色混凝土暗格 + 背板四周 1 格黑色边框）验收，确认通过。
- 灯牌是插件直驱的，不依赖比较器/解码器/红石传播；在 Folia 上跨区块（region）仍能正确刷新，每个区块独立调度。
- 结论仅针对 26.3 本轮构建；上游红石/方块 API 行为变化后应重跑本验收。
