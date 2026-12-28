# PR30 — `/rtime` 顶层补全只保留固定动词

> 状态：merged — PR #112（squash `7be3e3a`，CI 10/10 全绿）

## 目标

`/rtime ` 的 Tab 补全只列出固定动词，不再把玩家创建的钟/灯牌名混进顶层列表；钟名仍在真正接受它的动词后补全，`/rtime <钟名>` 兼容不变，概览里的钟名可点击填入该命令。

## 背景

- 新增 `/rtime board` 后，玩家实际观察到在聊天框输入 `/rtime `（空格）时，补全列表出现 `board-1`（新建灯牌名）与前缀相同的 `board` 动词混排。
- 根因：`CommandCompletion.complete` 在顶层分支把 `deviceNames()` 与 `create/board/place/...` 一起加入候选列表；`max-devices` 上限 50，设备越多列表越长，且设备名属于动态数据，不应污染命令语法命名空间。
- 已有 `/rtime <钟名>` 是手动可用的读命令快捷形式；从它移除补全不改变命令解析。

## 不在范围内

- 不新增 `/rtime show <钟名>` 子命令；不新增保留字（避免已有名为 `show` 的设备失效）。
- 不改变 `/rtime on/off/place/remove` 后面的钟名补全、槽位/清理任务 ID 补全。
- 不改变 `/rtime` 概览的输出格式（仅让每行设备名可点击填入命令）。
- 不增删设备、schema、配置、权限节点。

## 依赖

- 平台/上游能力：无（纯命令补全与消息交互）。
- 其他 PR：PR28（平台文案/发布闸门）已在 main；本任务独立。
- 需要维护者决策的点：已按建议选择「不加 `show` 动词、只收敛顶层补全 + 概览可点击」。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` | 无 |
| `realtime-paper` | `CommandCompletion.kt` 顶层候选不再加入 `deviceNames()`；`RealTimeCommandHandler.kt` 概览设备行改为 `sendClickable(..., suggest = "/rtime <name>")`；补全/帮助文案同步 |
| schema / 配置 | 无变化（`messages.yml` 的 `command.help.footer` 默认文案更新，但已有服务器旧文案保持可用） |
| 文档 | `docs/usage.md` §3.1 说明顶层仅补全动词、钟名在 `on/off/place/remove` 后补全、概览可点击 |
| 测试 | `CommandCompletionTest`：顶层固定动词、50 台设备时不增长；`RealTimeCommandHandlerTest`：概览点击填入 `/rtime <name>`，`on/off/place/remove` 仍补全钟名 |

## 约束

- 平台边界：不触碰 `realtime-core`，不引入依赖。
- 兼容性：`/rtime <钟名>` 解析不变；已有配置/设备无需迁移；不新增保留字。
- 补全永远按权限过滤，顶层仍只显示调用者可执行的动词。

## 验收标准

1. [x] 单测：`CommandCompletionTest` 顶层补全仅返回权限过滤后的动词；即使 50 台设备也不含钟名。
2. [x] 单测：`on/off/place/remove` 后的钟名补全仍正常；`/rtime <钟名>` 仍可解析并由 handler 展示。
3. [x] 单测/交互：`/rtime` 概览每条设备行带 `suggestCommand("/rtime <name>")`。
4. [x] `./scripts/verify.sh` 全绿。
5. [x] 文档与 CHANGELOG `[Unreleased]` 更新（发布时归入 0.13.0）。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./scripts/verify.sh` | BUILD SUCCESSFUL（323 tests，0 failures/errors/skipped；spotlessCheck + build + Release/Distribution script tests 通过） | 2026-12-28 |
| PR CI（job 列表） | PR #112 10/10 全绿：validate, verify, smoke (paper), smoke (folia), cleanup-smoke (paper), cleanup-smoke (folia), update-smoke (paper), update-smoke (folia), placeholderapi-smoke (paper), placeholderapi-smoke (folia) | 2026-12-28 |
| 真机/冒烟 | 补全为纯函数单测覆盖；发布后可由维护者开服复核（本任务无世界/方块行为改动） | 2026-12-28 |
| 合并提交 | `7be3e3a` fix(command): 顶层 Tab 补全只保留固定动词，不再混入设备名 (#112) | 2026-12-28 |

## 后续

- 若未来设备数量继续增长，`on/off/place/remove` 后的名字补全会保留完整列表（受 `max-devices` 约束）；如需要可另立契约做前缀/分页补全。
