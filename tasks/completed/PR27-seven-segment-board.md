# PR27 — 直驱七段红石灯牌（`/rtime board`）

> 状态：merged — PR #106（maintainer manual acceptance passed，CI 10/10 全绿）
> 创建：2026-12-27 ｜ 依赖：PR16（analog 编码）、PR18（展示方块）

## 目标

一条 `/rtime board` 命令直接在空墙前造出一块**插件直驱的七段红石灯牌**（红石灯七段，不经过比较器/解码器），
按现有 `second` / `minute` 精度持续显示与讲台信号等价的时间，并复用现有的开关、拆除、清理队列与 Folia 安全约束。

## 背景

现有 `/rtime create` 只建讲台信号（比较器输出 `数字 + 1`），玩家要自己造消费设备才能读出时间。
讨论后维护者确定：**(1) 接受插件直接驱动灯；(2) 显示内容先仅限与信号等价的时间（不显示日期/星期）；
(3) 介质选红石灯七段（原版机械感）。**

## 不在范围内

- 日期 / 星期 / 自定义文案（后续可另开任务）。
- 消费比较器模拟信号的红石解码器（玩家仍可自建；灯牌是直驱的独立显示终端）。
- 在讲台钟上追加灯牌；本次灯牌是独立设备（无讲台槽位）。
- 灯光动画、多色/彩色灯、非 `second`/`minute` 的展示格式。

## 依赖

- 平台能力：Paper API 26.3 `redstone_lamp` + `Lightable`。Folia 下灯是独立方块，逐区块区域调度即可（无需同 region 红石传播）。
- 维护者决策：已确认（2026-12-27）。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` | `SevenSegment` / `DisplayLamp` / `SevenSegmentDisplay`（3×7 七段几何与 0–9 点亮表）；`DeviceKind`；`RedstoneDevice` 支持灯牌（`outputs` 为空 + `lamps` 非空）；灯牌与讲台钟互斥校验 |
| `realtime-paper` | 命令语法/补全/帮助/消息：`/rtime board <名字> [second|minute] [at x y z] [facing north|south|east|west]`；`DeviceAdministrationService` 冲突/区域/槽位保护；`RedstoneDeviceManager` 直驱灯（diff-only、区块加载补写、off 熄灭但保留灯、非法方块不覆盖）；`DeviceCleanupJob` 清理灯；仓库持久化 |
| schema / 配置 | `data/devices.yml` **schema v7 → v8**：设备/清理任务增加 `kind`（缺省 `lectern`），灯牌增加 `lamps`；v7 自动迁移，旧设备不变。**无新增配置项** |
| 文档 | `docs/usage.md`（board 用法 + 七段布局图 + off/on/remove 语义 + Folia 注记）、`docs/development/redstone-devices.md`（schema v8 + 几何/校验）、`docs/architecture/overview.md`、`README.md`、`CHANGELOG.md`（含升级须知：设备名不能叫 `board`） |

## 约束

- 平台边界：`realtime-core` 不引入 Paper/Bukkit/Folia/PlaceholderAPI。
- Folia：命令线程不碰 World/Block；墙体可能跨 chunk/region，逐区块区域调度；未加载区块跳过并在加载事件补写。
- 不覆盖非插件自有方块：灯位只接受 AIR 或 REDSTONE_LAMP，冲突报 `NEEDS_ATTENTION` / invalid 计数，绝不静默覆盖。
- 兼容性：已有讲台钟、清理队列、字段全部继续工作；v7 存储自动写回 v8。
- 显示内容仅时间：`HHmmss`（second，6 位）或 `HHmm`（minute，4 位），时区沿用配置；关闭时全部熄灭但保留灯体。

## 命令与布局

```
/rtime board [名字] [second|minute] [at x y z] [facing north|south|east|west]
```

- 最简 `/rtime board` 即可：名字可省略（自动 `board-N`），默认 `second`（`HH:MM:SS`），按准星/玩家朝向放置；`minute` 可得到更小的 `HH:MM`。
- 权限：`realtime.device.edit`；计入 `limits.max-devices`、`limits.allowed-areas`、`edit-cooldown-seconds`。
- 玩家命令（与 `create` 相同，需要游戏内位置/朝向）；`facing` 是观看者面向屏幕的方向，缺省取玩家朝向。
- 锚点（`at` 或准星前的空气格）是**屏幕左下角**；屏幕向观看者右手方向展开，向上 7 格。
- 每位数字 3 格宽、7 格高，同组两位间隔 1 列，两组之间 3 列冒号区（空列/冒号列/空列），显示格式 `HH:MM:SS` / `HH:MM`；
  新板用完整 **3×7 点阵字形**（21 格/位，笔画连贯：0 边框连续、1/4/7 右列通高），`second` = 6 位 + 2 冒号 = **126 + 4 = 130 段**（27×7），
  `minute` = 4 位 + 1 冒号 = **84 + 2 = 86 段**（17×7）；旧版 7 段条数据仍可加载（重建后获得新字形）。冒号上下两点在 7 行网格的第 2/4 行，每 0.5 秒整体亮/灭闪烁。
- 高对比度：亮格/亮冒号 = `redstone_lamp[lit=true]`，暗格/暗冒号 = `black_concrete`；显示层后一整层同色 `black_concrete` 背板并在上/下/左/右各外扩 1 格形成黑色边框（padding），正反面一眼区分；贴墙时既有墙方块保留不覆盖；像素板加载时由 `inferBoard` 自动重建带边框的背板。
- `off`：所有格子/冒号变黑（保留格子与背板）；`on`：恢复显示与闪烁；`remove`：清理队列拆除格子/冒号/背板（贴墙方块保留）；`place` 明确拒绝灯牌（没有槽位）。
- 灯牌与讲台钟共享名字空间；设备名 `board` 成为命令保留字。

## 验收标准

1. [x] 可执行检查：真实 Paper 26.3-278 + Folia 26.3-31 上通过模拟玩家调用 `/rtime board` 建灯牌并逐秒匹配
   （Paper/Folia 探针均 `mismatches=0`；Folia 跨 2 区块）；最终形态为 3×7 点阵 + 闪烁冒号 + 黑色混凝土背板外扩 1 格黑色边框
   （`second` 130 段 / `minute` 86 段），`off` 变黑保留格子/背板、`on` 恢复、`remove` 清理队列收敛且清空点阵/冒号/背板（见验收报告）。
2. [x] 单测：`SevenSegmentDisplayTest`（字形/像素/inferBoard/背板边框）、`RedstoneDeviceTest`、`YamlDeviceRepositoryTest`（v8 往返 + v7 迁移 + 旧背板自动扩边）、
   `DeviceAdministrationServiceTest`、`RedstoneDeviceManagerBoardTest`（点阵/冒号闪烁/背板/不覆盖/未加载区块/无 physics=true/模块关闭）、命令测试。
3. [x] 真机/冒烟：一次性 Paper + Folia 实例实测，证据见
   [验收报告](../../docs/operations/seven-segment-board-acceptance-2026-12-27.md)（含 physics=false 回归发现）。
4. [x] 文档：`docs/usage.md`、`docs/development/redstone-devices.md`、`docs/architecture/overview.md`、
   `docs/product/requirements.md`、`README.md` 已更新。
5. [x] CHANGELOG：`## [Unreleased]` 有条目（含升级须知：schema v8 自动迁移、保留字 `board`）。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./scripts/verify.sh` | 全绿（321 tests；Gradle clean check spotlessCheck build + release 脚本自检 + distribution-check） | 2026-12-28 |
| PR CI（job 列表） | 10/10 全绿：validate、verify、smoke (paper/folia)、cleanup-smoke (paper/folia)、update-smoke (paper/folia)、placeholderapi-smoke (paper/folia) | 2026-12-28 |
| 真机/冒烟 | Paper 26.3-278 + Folia 26.3-31 初始验收；Paper 26.3-277 逐轮复验：黑色混凝土/背板、默认 second+闪烁冒号、3×7 点阵修复 0/1/4/7/8、背板改黑色混凝土、四周外扩 1 格黑色边框（171/261 块）自动升级旧像素板；off/on/remove 清理全通过，无 ERROR；报告见 [acceptance](../../docs/operations/seven-segment-board-acceptance-2026-12-27.md)；维护者手动验收通过 | 2026-12-28 |
| 合并提交 | PR [#106](https://github.com/OrzMC/RealTime/pull/106)（squash） | 2026-12-28 |

## 后续

- 若需要日期/星期，另开任务（可复用灯牌直驱框架扩展字符集或增加文字牌）。
- 若需要“讲台信号 + 灯牌一体”，可在后续版本评估。
