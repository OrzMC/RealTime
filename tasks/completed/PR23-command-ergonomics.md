# PR23 — 命令更顺手：`remove` 自动关机、`~` 相对坐标、清理任务短 ID

> 状态：merged（[PR #92](https://github.com/OrzMC/RealTime/pull/92) → `63bcb9e`）｜创建：2026-11-27 ｜依赖：PR21、PR22
>
> 依赖原因：三处都是同一批命令代码/文案，基于 PR22 分支切出，保证回归测试在完整改动上跑。

## 目标

三件"每次都要多做一步"的事变成一步：开着的钟直接 `remove`、坐标可以写 `~`、清理任务 ID 不用抄 36 个字符。

## 背景

维护者决定做这三项（另有 `create` 支持控制台、`status` 玩家/运维分档明确**不做**，见「不在范围内」）：

1. `remove` 要求先 `off`：服务层 `DeviceRetirementService.retire` 会拒绝开着的钟，命令层于是让玩家先跑一条 `off`，
   再跑一次 `remove`，中间还要被报错一次。`setEnabled(false)` 本身不会因"槽位没摆完"失败（那条限制只在开机时生效），
   所以"先关再拆"完全可以由命令层一步完成。
2. 坐标只能写绝对整数：`/rtime place clock 3 100 64 -20` 要自己算，和玩家熟悉的 `~ ~1 ~` 不一致。
3. 清理任务只能写完整 UUID（`UUID.fromString` 严格解析，队列里还是 36 字符），手抄必错、只能复制粘贴。

## 不在范围内

- `create` 支持控制台/命令方块：**不做**。原因：`create` 需要"往哪个世界、往哪个方向长"，只补一个 `at` 仍然要再加
  `world`/`facing` 参数才自洽；而控制台建钟的实际使用场景（批量铺设）更适合直接写 `data/devices.yml` 或后续的
  "模板/克隆"能力。现状的提示已经明确说"要在游戏里执行"，不再承诺"给控制台用"。
- `status` 玩家/运维分档：**不做**。`status` 的计数器是读世界之前的唯一自查手段（`docs/usage.md` §8 的排查路径依赖它），
  拆档会让"为什么不亮"的排查多一步；而 `device.view` 本来就是可授予的权限，服主想让玩家看不到直接不授予即可。
- 相对坐标的"眼睛高度/朝向向量"（`^ ^ ^`）：仍只支持 `~` 轴偏移，`^` 语义与"放置方块"不匹配。
- 补全排序/截断、`/rtime help <动词>`、可点击命令（见 PR21 后续）。

## 依赖

- 平台/上游能力：无。
- 其他 PR：PR21（提示/语法键）、PR22（补全）。
- 需要维护者决策的点：无（三项均已确认要做）。
- **行为变更**：`remove` 对开着的钟不再报错；同一命令的最终状态与手动 `off` → `remove` 一致。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` | 无 |
| `realtime-paper` | `CommandSyntax`：`Axis`（绝对/`~N`）+ `CoordinateInput`、清理引用校验（4–32 位十六进制或规范 UUID）；`RealTimeCommandHandler`：坐标解析（基准 = 准星方块/脚下）、`remove` 先关机再拆除、清理任务前缀解析与短 ID 展示、补全给短 ID |
| schema / 配置 | 无。新增可选消息键：`command.remove.success-auto`、`command.coordinates.relative-requires-player`、`command.cleanup.ambiguous`；`command.cleanup.invalid-id` / `not-found` 文案补充前缀说明 |
| 文档 | `docs/usage.md`（§3 命令表、§3 坐标说明、§5 拆除、§6 `at`、§7 `place` 示例）、`CHANGELOG.md`、`tasks/roadmap.md` |

## 约束

- 平台边界：坐标解析仍是纯 Kotlin；`~` 的解析在 `CommandSyntax`，基准换算在 handler（不碰世界）。
- Folia：`remove` 的额外步骤是 `DeviceAdministrationService.setEnabled`（已有的同步状态修改），不新增调度。
- 兼容性：完整 UUID / 绝对坐标 / 手动 `off` 后 `remove` 全部继续可用；`messages.yml` 新键仍是可选键。

## 验收标准

1. [x] 单测：`CommandSyntaxTest` — `~`/`~5`/`~-3`/混合、`~x` 非法、清理引用 4 位起、3 位/非十六进制被拒。
2. [x] 单测：`RealTimeCommandHandlerTest` — `remove` 对开着的钟先 `setEnabled(false)` 再 retire 且提示"已先关机"；
       已关的钟不再 toggle；`create`/`place` 的 `~` 按准星方块换算；控制台用 `~` 报错；短 ID 操作成功并以短 ID 回报；
       短 ID 撞车报"多写几位"；未知短 ID 报"没有这个清理任务"；补全给短 ID。
3. [x] 文档：`docs/usage.md` 三处已更新；`CHANGELOG.md` 有「变更」条目与升级须知。
4. [x] 无需真机：改动都在命令层，无世界写入规则变化（`remove` 的方块清理仍走原清理队列）。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./gradlew clean check spotlessCheck build` | BUILD SUCCESSFUL；260 个单测全绿（core 58 / paper 202） | 2026-11-27 |
| `./scripts/verify.sh` | 同 PR21/PR22：本机 CRLF 门禁误报（环境问题），等价门禁逐条通过 | 2026-11-27 |
| PR CI（[#92](https://github.com/OrzMC/RealTime/pull/92)） | `verify`、`validate` pass；运行冒烟 matrix 首次失败是 Maven Central 返回 **HTTP 429**（`paper-api` 拉不下来，非代码问题），`gh run rerun --failed` 后 Paper + Folia 的 `smoke`/`cleanup-smoke`/`placeholderapi-smoke`/`update-smoke` 全部 pass | 2026-11-29 |
| 真机/冒烟 | `cleanup-smoke`（Paper + Folia）覆盖"建→关→拆→清理队列"，短 ID 与自动关机路径在真服上通过 | 2026-11-29 |
| 合并提交 | `63bcb9e`（squash，PR #92） | 2026-11-29 |

## 后续

- 若维护者改主意想要"控制台建钟"，最小自洽形态是 `at <world> x y z` + `facing`，需要新的参数语法与权限评估。
- 清理队列的短 ID 若撞车频繁（同一秒批量拆除），可以考虑队列里显示 12 位。
