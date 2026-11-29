# PR21 — 命令提示与帮助文案对齐（语法单一来源、缺参数说清楚、拼错给建议）

> 状态：merged（[PR #90](https://github.com/OrzMC/RealTime/pull/90) → `493a712`）｜创建：2026-11-27 ｜依赖：无
>
> 证据见文末「证据」表；未合并前状态停在 `locally verified`。

## 目标

玩家打错或漏参数时，看到的是**这条动词该怎么写**，而不是"去看 /rtime help"；帮助页与语法错误共用同一份语法
文本，不会再出现"帮助漏掉 `second`/`nodisplay`、`place` 漏掉 `[x y z]`"这种漂移。

## 背景

对照 0.9.0 的 `CommandSyntax` / `messages.yml` / `plugin.yml` 做了一次命令面审查，确认以下现象（均可在纯解析层复现）：

1. `messages.yml` 的 `command.help.create` 与 `plugin.yml:usage` 都少了 `second` 和 `nodisplay`，`command.help.place`
   少了 `[x y z]`，而 `docs/usage.md` §6 是完整的 → 游戏内看不到能力全貌。
2. 缺参数时提示为"空的"或"死胡同"：
   - `/rtime place lobby` → `command.place.invalid-slot{value=""}` → 屏幕上只有"槽位号无效："。
   - `/rtime create c facing` → 同样输出空的"朝向无效："。
   - `/rtime on` → `command.usage` = "用法：/rtime help"。
   - `/rtime create c at a b c` → "at 后面要跟三个整数"（其实给了三个，只是不是整数；`command.create.invalid-coordinate`
     定义了却从未被渲染）。
3. 提示里把真实钟名写成字面量：`command.place.must-disable` / `command.remove.must-disable` /
   `command.toggle.incomplete` 都是 `… /rtime off <名字>`，玩家要自己回填。
4. 拼错动词被当成钟名：`/rtime creat lobby` → "没有这台钟：creat"，没有任何提示。
5. 已移除的动词仍可当钟名：`/rtime create info` 成功，但 `/rtime info` 永远走 `REMOVED_VERBS` 分支 → 这台钟建完就
   再也没有 `/rtime <名字>` 入口（`RESERVED_NAMES` 只覆盖了当前动词）。
6. 提示与权限无关：只有 `realtime.device.view` 的玩家会看到"执行 /rtime create <名字>"和整套写命令的 hint 行。
7. `plugin.yml` 的权限描述 `realtime.command: "Allows querying the current time and plugin info."` 还停留在已删除的
   `/rtime info`；`usage` 是多行死文本（`onCommand` 恒 `return true`，Bukkit 不会自动打印），只在 `/help rtime` 里出现，
   并且与 `messages.yml` 漂移。
8. 4 条消息定义了但从不渲染：`command.info.global-enabled`、`command.info.command-enabled`（这两条还是**必填**）、
   `command.create.invalid-coordinate`、`command.invalid-id`。

## 不在范围内

- **Tab 补全的缺陷**（`facing` 之后补不出别的选项、坐标输完不给后续选项、子参数不校验权限、`place` 补全已放置的槽位）：
  单独一个契约（PR22）修，附首个 `CommandCompletionTest`。
- **行为变更类**（`/rtime remove` 自动先 `off`、`~` 相对坐标、清理 ID 前缀、`create` 支持控制台、`status` 分档、
  `modules/command.yml → enabled: false` 是否该关掉全部动词、可点击的下一班命令、`/rtime help <动词>`）：需要维护者拍板，先不动。
- 钟名合法性校验（`&` 颜色码 / `{占位符}` 注入）：属于数据校验策略变更，另行讨论。
- `command.info.*` 键改名成 `command.status.*`：会让服主已自定义的文案静默失效，单独评估。

## 依赖

- 平台/上游能力：无（`realtime-core` 不参与）。
- 其他 PR：PR22 会在同一份 `messages.yml` 上追加补全相关文案，需在 PR21 合并后切分支。
- 需要维护者决策的点：无（本 PR 只改提示与语法文本，不改变任何命令的可执行结果）。

## 范围

| 模块 | 改动 |
|---|---|
| `realtime-core` | 无 |
| `realtime-paper` | `CommandSyntax`：语法键表 + 逐动词 usage 错误 + `at`/`facing` 参数缺失分类 + 保留名补上已移除动词 + 拼写建议；`RealTimeCommandHandler`：usage 渲染、`{name}` 回填、按权限拼装 hint、未找到钟名时给动词建议 |
| schema / 配置 | 无 schema 变化。`messages.yml`：新增 `command.syntax.*`（每条动词一份语法，帮助页与错误提示共用）、`command.create.missing-facing`、`command.not-found-hint`、`command.overview.empty-viewer`、`command.device.hint-viewer`、`command.device.hint-{toggle,place,remove}`；删除 `command.invalid-id`；删除必填的 `command.info.global-enabled` / `command.info.command-enabled`（老配置文件里留着也无害）；`command.status.header` 不再渲染（删除）。 |
| 文档 | `docs/usage.md`（「提示与补全」小节、命令表权限口径、钟名保留词）、`CHANGELOG.md`、`tasks/roadmap.md` |

## 约束

- 平台边界：命令行解析仍是纯 Kotlin（`CommandSyntax` 不引入 Bukkit 类型）。
- Folia：只改消息渲染与解析，不新增任何世界/方块访问。
- 兼容性：**不改变任何命令的执行结果**——只改错误提示、帮助文本、hint 行与保留名集合。
  `messages.yml` 新增键全部是"可选键"（缺失时回退内置默认），老配置文件不需要迁移；
  被删掉的 `command.info.global-enabled` / `command.info.command-enabled` 从必填列表移除，因此老文件继续可用。
- 报告状态词：`planned` → `implemented` → `locally verified` → `CI verified`。

## 验收标准

1. [x] 可执行检查：`/rtime on` → `用法：/rtime on|off <钟名>`；`/rtime place lobby` → `用法：/rtime place <钟名> <槽位> [x y z]`；
       `/rtime create c at a b c` → `坐标无效：a b c`。
2. [x] 可执行检查：`/rtime creat lobby` → "没有这台钟：creat" + 建议行给出 `/rtime create <名字> …`。
3. [x] 可执行检查：`/rtime create info` → 拒绝（"是命令关键字"），且 6 个已移除动词都覆盖。
4. [x] 单测：`CommandSyntaxTest` 覆盖 usage 键、缺 facing、坏坐标、保留名、拼写建议；
      `CommandHelpSurfaceTest` 断言帮助页的语法段与 `command.syntax.*` 完全一致（防止再次漂移）；
      `RealTimeCommandHandlerTest` 覆盖 `{name}` 回填与按权限的 hint。
5. [x] 文档：`docs/usage.md` 已更新；`CHANGELOG.md` 的 `## [Unreleased]` 有条目。
6. [x] CHANGELOG：说明"没有行为变化，只有提示/帮助文本"，因此不需要升级动作。

## 证据

| 项 | 结果 | 时间 |
|---|---|---|
| `./gradlew clean check spotlessCheck build` | BUILD SUCCESSFUL；239 个单测全绿（core 58 / paper 181），spotlessCheck 通过 | 2026-11-27 |
| `bash scripts/test-release-scripts.sh` | 元数据用例打印 `Release script tests passed.`；随后 `distribution-check.sh` 因本机缺 `jq` 退出 127（CI 有 `jq`） | 2026-11-27 |
| `bash scripts/validate-release.sh v0.1.0` | exit 0 | 2026-11-27 |
| `bash scripts/extract-release-notes.sh 0.1.0` | exit 0 | 2026-11-27 |
| `./scripts/verify.sh` | **本机跑不通（非本改动引入）**：CRLF 门禁把回车符传给本机 Git Bash 的 `git grep` 时变成空模式，导致列出全部文件；同一命令在父仓库 `OrzMC/OrzMC` 上同样失败 → 环境问题，已逐条跑等价门禁（上表） | 2026-11-27 |
| `bash scripts/distribution-check.sh` | **跳过**：本机没有 `jq`（`line 91: jq: command not found`），CI 会跑 | 2026-11-27 |
| PR CI（[#90](https://github.com/OrzMC/RealTime/pull/90)） | `verify` pass、`validate` pass、`smoke`/`cleanup-smoke`/`placeholderapi-smoke`/`update-smoke`（Paper + Folia）全部 pass，3 个 workflow 全绿 | 2026-11-27 |
| 真机/冒烟 | 不适用（无世界写入/调度路径变化；`smoke-server.sh` 断言的 `/rtime` 概览文案未改） | — |
| 合并提交 | `493a712`（squash，PR #90） | 2026-11-29 |

## 后续

- PR22：Tab 补全修正 + `CommandCompletionTest`。
- `scripts/verify.sh` 的 CRLF 门禁在 Windows Git Bash 下误报，建议换成 `git grep -I -l -P '\r'` 之类的写法，另开小 PR。
- 本机缺 `jq` 时 `distribution-check.sh` 直接报 127，建议脚本先做依赖检查并给安装提示。
- 待维护者决策：`remove` 自动关机、`~` 坐标、短 UUID、`create` 控制台化、`status` 分档、`command.yml enabled` 语义。
