# PR27 — 直驱七段红石灯牌（`/rtime board`）

> 状态：implemented · locally verified · real-server verified (Paper/Folia)；待 CI 全绿 + 人工审查合并
> 创建：2026-12-27 ｜ 依赖：PR16（analog 编码）、PR18（展示方块）
>
> 完成后整体移动到 `tasks/completed/` 并把状态改成 `merged`（或 `released`），证据栏填真实命令输出 / 单测名 / CI job。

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

- 最简 `/rtime board` 即可：名字可省略（自动 `board-N`），默认 `minute`，按准星/玩家朝向放置。
- 权限：`realtime.device.edit`；计入 `limits.max-devices`、`limits.allowed-areas`、`edit-cooldown-seconds`。
- 玩家命令（与 `create` 相同，需要游戏内位置/朝向）；`facing` 是观看者面向屏幕的方向，缺省取玩家朝向。
- 锚点（`at` 或准星前的空气格）是**屏幕左下角**；屏幕向观看者右手方向展开，向上 7 格。
- 每位数字 3 格宽、7 格高，段间 1 格空列；一个 `second` 灯牌 = 23×7 格、**102 个段位**，`minute` = 15×7、**68 个**。
  单段点灯表：0=A B C D E F，1=B C，2=A B G E D，3=A B G C D，4=F G B C，5=A F G C D，6=A F G E C D，7=A B C，8=全段，9=A B C D F G。
- 高对比度：亮段 = `redstone_lamp[lit=true]`，暗段 = `black_concrete`；正面左下角放一个仅正面的 `stone_button` 作为朝向标记（背面没有）。
- `off`：所有段位变黑（保留段位与按钮）；`on`：恢复显示；`remove`：清理队列拆除段位与按钮；`place` 明确拒绝灯牌（没有槽位）。
- 灯牌与讲台钟共享名字空间；设备名 `board` 成为命令保留字。

## 验收标准

1. [x] 可执行检查：真实 Paper 26.3-278 + Folia 26.3-31 上通过模拟玩家调用 `/rtime board wall2 at 0 100 0 facing east`
   → 生成 102 盏红石灯并按墙上时钟点亮（Paper/Folia 探针均 `mismatches=0`；Folia 跨 2 区块）；`/rtime off` 后全灭但灯还在；
   `/rtime on` 恢复；`/rtime remove` 后清理队列收敛、灯全部清空（见验收报告）。
2. [x] 单测：`SevenSegmentDisplayTest`、`RedstoneDeviceTest`（灯牌校验）、`YamlDeviceRepositoryTest`（v8 往返 + v7 迁移）、
   `DeviceAdministrationServiceTest`（灯牌冲突/区域/place 拒绝）、`RedstoneDeviceManagerBoardTest`（点亮/熄灭/保留旧灯/
   不覆盖玩家方块/未加载区块/区块加载补写/diff 不重复写/无 physics=true 写入）、命令测试（语法/补全/board 创建/place 拒绝）。
3. [x] 真机/冒烟：一次性 Paper + Folia 实例实测，证据见
   [验收报告](../../docs/operations/seven-segment-board-acceptance-2026-12-27.md)（含 physics=false 回归发现）。
4. [x] 文档：`docs/usage.md`、`docs/development/redstone-devices.md`、`docs/architecture/overview.md`、
   `docs/product/requirements.md`、`README.md` 已更新。
5. [x] CHANGELOG：`## [Unreleased]` 有条目（含升级须知：schema v8 自动迁移、保留字 `board`）。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./scripts/verify.sh` | 全绿（310 tests；Gradle clean check spotlessCheck build + release 脚本自检 + distribution-check） | 2026-12-27 |
| PR CI（job 列表） |  |  |
| 真机/冒烟 | Paper 26.3-278 + Folia 26.3-31：`/rtime board` 创建 102 灯、探针 `mismatches=0`（Folia 跨 2 chunk）、off/on/remove+cleanup 通过；发现并修 `physics=false`；2026-12-28 补充验收（minute + 黑色混凝土暗段 + 正面按钮）Paper 26.3-277 方块探针 + off/on/remove cleanup 全部通过 | 2026-12-28 |
| 合并提交 |  |  |

## 后续

- 若需要日期/星期，另开任务（可复用灯牌直驱框架扩展字符集或增加文字牌）。
- 若需要“讲台信号 + 灯牌一体”，可在后续版本评估。
