# PR25 — `/rtime help <动词>`、按权限过滤的帮助页、可点击的"下一步"、钟名校验

> 状态：merged（[PR #94](https://github.com/OrzMC/RealTime/pull/94) → `95596c6`）｜创建：2026-11-29 ｜依赖：PR24
>
> 来源：维护者确认「`/rtime help <动词>` 与可点击命令按推荐做」。可点击按推荐里的**方案 A**（只让"下一步"行带
> click 事件，`suggest_command`，不整体切 Adventure）。

## 目标

1. 想知道一个动词怎么用，不用在 10 行帮助里找：`/rtime help place` 给出写法 + 注意事项。
2. 帮助页只列发送者**真能执行**的动词。
3. "下一步"（未放置的槽位、操作行、清理队列、发现的新版本）点一下就把命令填进聊天栏。
4. 钟名不再能把颜色码/占位符带进聊天输出。

## 背景

- `/rtime help` 是一页 10 行、不按权限过滤；想改一个槽位的人要自己找 `place` 那一行。
- 提示行里已经写着下一步命令（`/rtime place lobby 3`），但玩家要手抄。
- `MessageCatalog` 只产出 legacy `&` 字符串（`ChatColor.translateAlternateColorCodes`），没有 click 事件。
- 钟名直接用 `{name}` 插进 `messages.yml` 模板：名字里的 `&`/`§` 会变成颜色码，`{count}` 会被当成占位符替换
  （旧实现的 fold 是逐占位符替换，注入的 `{count}` 会被后一个占位符吃掉）。

## 不在范围内

- **整体切 Adventure（方案 B）**：`CommandTarget`/`MessageCatalog` 的写消息路径仍以 String 为主，只加了
  Component 重载；全量迁移留到有独立预算时再做（收益：所有消息都能带 hover、且彻底摆脱 legacy 码）。
- `run_command` 点击（本 PR 只用 `suggest_command`：点击不执行、只填空，权限仍在执行时校验）。
- `/rtime help` 的分页（动词只有 10 个，过滤后更少）。

## 依赖

- 平台/上游能力：Paper 自带的 Adventure（`paper-api` 已包含）。
- 其他 PR：PR21（`command.syntax.*`）、PR24（文案与命令行为）。
- 需要维护者决策的点：无（已按推荐处理）。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` | 无 |
| `realtime-paper` | `CommandSyntax`：`HelpVerb`、`help <动词>` 解析、钟名校验；`RealTimeCommandHandler`：按权限过滤的帮助页、单动词帮助 + 注意事项、可点击的下一步；`MessageCatalog`：`component`/`renderComponent`（sentinel 单次替换、click/hover）；`CommandTarget`/`BukkitCommandTarget`：Component 重载 |
| schema / 配置 | 无 schema 变化。新增可选消息键：`command.help.unknown`、`command.help.{create,toggle,place,remove,status,cleanup,update}-note`、`command.create.invalid-name`；`command.device.hint` 改为"操作："前缀（动作片段各自可点击） |
| 文档 | `docs/usage.md`（帮助/点击/钟名规则）、`CHANGELOG.md`、`tasks/roadmap.md` |

## 约束

- 平台边界：组件渲染在 `realtime-paper`（Palette 不引 Bukkit 到 core）；命令线程仍不发包以外的事。
- Folia：只是发送方式变化（`sender.sendMessage(Component)`），线程模型不变。
- 兼容性：`messages.yml` 新键都是可选键；`command.device.hint` 的 `{actions}` 占位符不再需要（旧文件里带着也无害）。
- 点击安全性：`suggest_command` 只填充输入框，不执行；`run_command` 明确不用。

## 验收标准

1. [x] 单测：`CommandSyntaxTest` — `help`/`help <动词>`/大小写/未知动词/多余参数/已移除动词；钟名含 `&`、`§`、`{}`、空格、超长被拒。
2. [x] 单测：`MessageCatalogTest` — 占位符单次替换（值里的 `{count}` 不展开）、click 是 `suggestCommand`、
      可选键、legacy 渲染。
3. [x] 单测：`RealTimeCommandHandlerTest` — 只读玩家的帮助页不含 create/reload；`help place` 带注意事项；
      无权限调 `help reload` 被拒；未知动词报"没有这个动词"；未放置槽位的提示带可点击命令。
4. [x] 文档：`docs/usage.md` §3 命令表 / §3.1 / §6 钟名规则。
5. [x] CHANGELOG：`## [Unreleased]` 有「新增（帮助与可点击）」条目。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./gradlew clean check spotlessCheck build` | BUILD SUCCESSFUL；281 个单测全绿（core 58 / paper 223） | 2026-11-29 |
| PR CI（[#94](https://github.com/OrzMC/RealTime/pull/94)） | `verify`、`validate` pass；Paper + Folia 的 `smoke`/`cleanup-smoke`/`placeholderapi-smoke`/`update-smoke` 全部 pass | 2026-11-29 |
| 真机/冒烟 | 待 CI 的 `smoke` 矩阵（Paper + Folia） | — |
| 合并提交 | `95596c6`（squash，PR #94） | 2026-11-29 |

## 后续

- 方案 B（全量 Adventure）可让所有提示都能带 hover，并彻底去掉 legacy 码；届时 `MessageCatalog.render` 可以下线。
- `/rtime help` 可加"相关命令"一行（例如 `place` → `on`），需要更多文案。
