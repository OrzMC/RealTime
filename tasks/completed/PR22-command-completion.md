# PR22 — Tab 补全修正（选项推进、按权限过滤、只补未放置槽位、首个补全测试）

> 状态：merged（[PR #91](https://github.com/OrzMC/RealTime/pull/91) → `4e6ef7f`）｜创建：2026-11-27 ｜依赖：PR21
>
> 依赖原因：两者都改 `messages.yml`/`RealTimeCommandHandler`，本分支从 PR21 分支切出；PR21 合并后本 PR 的
> diff 会自然收敛成"只动补全"。

## 目标

Tab 补全始终给出**下一步能用的词**：`facing` 给了值就继续给别的选项、`at` 三个坐标给完就回到选项、
子参数按权限过滤、`place` 优先补还没放好的槽位；并用首个 `CommandCompletionTest` 把这些行为钉死。

## 背景

`CommandCompletion` 此前**没有任何测试**（全仓无 `CommandCompletionTest`）。用探针逐条跑出来的现状：

| 输入（`<TAB>` 处） | 现状 | 问题 |
|---|---|---|
| `/rtime create c facing north <TAB>` | `north,south,east,west` | 永远停在朝向（`previous == "facing"` 恒真），`minute/manual/at` 再也补不出来，还诱导重复参数 |
| `/rtime create c at 1 2 3 <TAB>` | 空 | `isCoordinatePosition` 用 `<= 3`，坐标已齐也不回到选项 |
| `/rtime create c minute <TAB>` | `minute,second,…` | 不排除已用选项，选中即"参数重复" |
| `/rtime place lobby <TAB>`（已放置 0 号槽） | `0..5` | 把已放好的槽位也补出来 |
| `place`/`cleanup retry`/`update` 子参数 | 不受权限限制 | 只读玩家也能补出 `place` 的槽位、清理任务 UUID、`update download`，回车后"你没有权限" |

复现：对 `CommandCompletion.complete(...)` 直接传参即可（不需要服务器）。

## 不在范围内

- 补全列表的排序/分组（Paper 侧行为，另评估）。
- 拼错动词的补全（`/rtime craete <TAB>`）——只在 `resolve` 的提示里给建议（PR21 已做）。
- `place`/`create` 的相对坐标 `~`、短 UUID（需要维护者决策，见 PR21「后续」）。

## 依赖

- 平台/上游能力：无。
- 其他 PR：PR21（同文件 + 文案键）。
- 需要维护者决策的点：无（只让建议更保守/更准确，不改变任何可执行命令）。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` | 无 |
| `realtime-paper` | `CommandCompletion`：`create` 的选项推进（`at` 坐标期间静默、`facing` 给值后回到选项、已用选项不再给）、`place` 只补未放置槽位、所有子参数按 `realtime.*` 权限过滤；`CompletionDevice` 增加 `placedSlots`；handler 传入已放置槽位 |
| schema / 配置 | 无 |
| 文档 | `docs/usage.md` §3.1、`CHANGELOG.md`、`tasks/roadmap.md` |

## 约束

- 平台边界：仍是纯函数（无 Bukkit 类型），可在单测里直接调用。
- Folia：补全只读内存里的设备列表（原有行为），不触世界。
- 兼容性：补全结果变化不影响任何命令的执行结果。

## 验收标准

1. [x] 单测：`CommandCompletionTest` 覆盖首级动词/钟名、权限过滤、`create` 选项与已用选项、`facing` 推进、
       `at` 坐标期间静默、`place` 未放置槽位、`update`/`cleanup` 子参数权限、无意义的尾随位置。
2. [x] 单测：`RealTimeCommandHandlerTest#completion offers verbs, clock names and slot numbers` 仍通过。
3. [x] 文档：`docs/usage.md` §3.1 写明"补全按权限给 + 只给下一步"；`CHANGELOG.md` 有条目。
4. [x] 无行为变更声明：命令语法/权限/执行结果不变。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./gradlew clean check spotlessCheck build` + spotlessCheck | BUILD SUCCESSFUL；249 个单测全绿（core 58 / paper 191），其中新增 `CommandCompletionTest` 10 例 | 2026-11-27 |
| `bash scripts/test-release-scripts.sh` | 元数据用例打印 `Release script tests passed.`；随后 `distribution-check.sh` 因本机缺 `jq` 退出 127（CI 有 `jq`） | 2026-11-27 |
| `./scripts/verify.sh` | 同 PR21：本机 CRLF 门禁误报（环境问题），等价门禁逐条通过 | 2026-11-27 |
| PR CI（[#91](https://github.com/OrzMC/RealTime/pull/91)） | `verify` pass、`validate` pass、`smoke`/`cleanup-smoke`/`placeholderapi-smoke`/`update-smoke`（Paper + Folia）全部 pass，3 个 workflow 全绿 | 2026-11-27 |
| 真机/冒烟 | 不适用（补全是纯函数，无世界访问） | — |
| 合并提交 | `4e6ef7f`（squash，PR #91） | 2026-11-29 |

## 后续

- 补全排序（先动词后钟名）与"钟名过多时截断"。
- `place <钟名> <TAB>` 目前对已放置的槽位（当全部就位时）仍全部给出，用于移动；如果维护者希望严格只补未放置，
  改一行即可。
