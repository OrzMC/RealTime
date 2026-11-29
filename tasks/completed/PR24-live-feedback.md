# PR24 — 线上反馈修复：展示方块不再原地复活、原点落在空中、`place` 自动关机、`~` 补全、去掉 `command.yml` 开关

> 状态：merged（[PR #93](https://github.com/OrzMC/RealTime/pull/93) → `41e65f2`）｜创建：2026-11-29 ｜依赖：PR23
>
> 来源：2026-11 线上玩家反馈（聊天截图）。下面「背景」逐条核对了代码，标出真问题与不是问题。

## 目标

玩家按自己的方式挪讲台时，插件不再"原地复活"一套比较器/灯、不再把空气判成已占用；对着地面建钟落地而不是埋进
地板；`place` 摆位不用先手动关机；坐标位置补全能看到 `~`。

## 背景（反馈逐条核对）

| 反馈 | 结论 | 证据 |
|---|---|---|
| "创建一个后挪走讲台，每次 `on` 就会出现，`off` 又没" | **真问题** | `RedstoneDeviceManager.scheduleDemoBlocks` 看到 `device.enabled` 就在 `device.demoBlocks` 记录的坐标重建比较器/线/灯；`place` 只改槽位，`demoBlocks` 从不更新 |
| "6 个讲台左边的位置显示被占用，其他钟我都 remove 了，明明是空气" | **真问题** | `DeviceAdministrationService.occupiedPositions` 把所有设备的 `demoBlocks` 永久算作占用；`off` 已经把方块清掉，记录却还在 |
| "挪默认是我看的那格方块，我发现高度不对用指令调了坐标" | **真问题** | `BukkitCommandTarget.placement` 用 `getTargetBlockExact` 的**命中方块本身**（通常是地面）；讲台只能放进空气（`buildLectern` 对非空气只记日志），于是提示"讲台已立起"却没立起来 |
| "help 里写的一些东西不能用" | **无法定位具体行** | 已知的文案漂移（`create` 缺 `second`/`nodisplay`、`place` 缺 `[x y z]`）已在 PR21 修；`place` 需要先关机是设计约束，本 PR 改成自动关机；若还有具体行请补充 |
| "`place` 空格后能像 `setblock` 一样提示 `~` 吗" | **缺口** | `CommandCompletion` 在坐标位置返回空列表 |

## 不在范围内

- 时钟整体平移（`/rtime move <名字> <dx> <dy> <dz>`）：反馈里玩家是手工挪的，本 PR 只保证"手工挪完不再被旧坐标拖住"。
- `create` 支持控制台、`status` 玩家/运维分档（维护者已明确不做，见 PR23）。
- 讲台放置失败时的即时回报（`placeSlotNow` 是区域调度，无法同步得知结果）：本 PR 只修原点，让常见情况落在空气上。

## 依赖

- 平台/上游能力：Paper `Player#getTargetBlockFace`。
- 其他 PR：PR21–PR23（同一批命令代码与文案）。
- 需要维护者决策的点：`modules/command.yml → enabled`（结论见下）。

### 决策：`modules/command.yml → enabled` 移除

它的唯一实现效果是"`/rtime` 概览回一句已禁用"，`/rtime <钟名>`、`create`、`status`、`cleanup`、`update` 全部照常
→ 既不能当"关命令"，又不能解释给服主。保留它只能靠再加语义，而"关命令"已有更合适的两个杠杆：

- `config.yml → general.enabled: false`：**只读模式**（本 PR 让它对所有写世界的动词生效，查询/占位符照常）；
- 权限节点：`realtime.command` / `realtime.device.*` / `realtime.update`（决定谁能用哪条命令）。

因此本 PR 删除该键（`modules/command.yml` 只保留 `format`），并在 CHANGELOG 的升级须知写明：老文件里留着
`enabled:` 不会报错，只是不再生效。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` | 无 |
| `realtime-paper` | `BukkitCommandTarget` 原点改为 `placementAnchor`（准星方块外侧空中格 / 站着那格）；`DevicePlacement.clearDisplay` + `RedstoneDeviceManager` 实现；`DeviceAdministrationService.setOutput` 丢弃 `demoBlocks`；`place` 自动关机 + 清理展示并说明；`general.enabled` 统一拦截写动词；删除 `commandEnabled`；坐标位置补全 `~` |
| schema / 配置 | 无 schema 变化。`modules/command.yml` 删除 `enabled`。新增可选消息键 `command.place.auto-disabled`、`command.place.display-cleared`；`command.disabled` 文案改为"处于只读模式…" |
| 文档 | `docs/usage.md`（开关口径表、默认原点规则、`place` 自动关机、展示方块撤销、FAQ、`~` 补全）、`CHANGELOG.md`、`tasks/roadmap.md` |

## 约束

- 平台边界：展示方块的清理仍走区域调度（`scheduler.runRegion`），命令线程不碰方块。
- 不覆盖非自有方块：`applyDemoBlock` 的既有规则不变（类型不符只记日志）。
- 兼容性：`~/~N`、短 UUID、`remove` 自动关机（PR23）继续有效；`general.enabled: false` 从"只影响概览"收紧为
  "拒绝所有写世界的命令"，属于修正而非破坏（此前那种状态下列表显示禁用、命令却照常执行）。

## 验收标准

1. [x] 单测：`PlacementAnchorTest`（地面/墙面/无目标/无 face 四种）、`DeviceAdministrationServiceTest#movingASlotDropsTheTeachingDisplay`。
2. [x] 单测：`RealTimeCommandHandlerTest` — `place` 自动关机（`toggles=[false]`）、清理展示并提示、
       只读模式拒绝 create/place 但 `/rtime` 与 `status` 仍可用。
3. [x] 单测：`CommandCompletionTest` — `place` 与 `create at` 的坐标位置提示 `~`，数字输入时不提示。
4. [x] 文档：`docs/usage.md` 四处更新（开关口径、原点规则、展示方块、FAQ）。
5. [x] CHANGELOG：`## [Unreleased]` 有「修复（线上反馈）」与升级须知（含 `enabled` 移除）。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./gradlew clean check spotlessCheck build` | BUILD SUCCESSFUL；268 个单测全绿（core 58 / paper 210） | 2026-11-29 |
| PR CI（[#93](https://github.com/OrzMC/RealTime/pull/93)） | `verify`、`validate` pass；Paper + Folia 的 `smoke`/`cleanup-smoke`/`placeholderapi-smoke`/`update-smoke` 全部 pass | 2026-11-29 |
| 真机/冒烟 | 待 CI 的 `smoke`/`cleanup-smoke`（Paper + Folia） | — |
| 合并提交 | `41e65f2`（squash，PR #93） | 2026-11-29 |

## 后续

- 若"讲台立不起来"仍难排查：可给 `place` 增加一次"预检"（在玩家 region 线程上读目标方块），失败时直接说
  "那个位置是 STONE，讲台只能放在空气里"。
- 展示方块是否应该"跟随槽位"而不是"被撤销"（本 PR 选择撤销：手工摆位通常意味着自己布线）。维护者若偏好跟随，
  只需把 `setOutput` 里改回 `DeviceDemo.display(axis, updatedOutputs)` 并保留 axis 记录。
