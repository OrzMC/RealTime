# RealTime 使用指南

面向服主与建筑/红石作者的完整用法说明。技术实现（数据结构、调度、比较器读数公式）见
[redstone devices](development/redstone-devices.md)，产品需求见 [requirements](product/requirements.md)。

> 版本口径：本文对应 `0.13.0`（`main` 在 `0.14.0-SNAPSHOT`）。命令、权限与行为都在 CI 与真机验收中覆盖过。

## 效果预览

![直驱七段红石灯牌，显示 16:03:58](https://github.com/OrzMC/RealTime/releases/download/media-v1/realtime-board.webp)

*`/rtime board` 直驱七段灯牌：`HH:MM:SS`，冒号每 0.5 秒闪烁；亮格为红石灯，暗格与背板/边框为黑色混凝土。*

![六个讲台组成的比较器信号钟](https://github.com/OrzMC/RealTime/releases/download/media-v1/redstone-sign.webp)

*`/rtime create` 讲台信号钟：每个数字一个讲台，比较器读到 `数字 + 1`。*

▶ **[观看 11 秒演示视频（MP4）](https://github.com/OrzMC/RealTime/releases/download/media-v1/realtime-demo.mp4)** — 灯牌在 Minecraft 26.3 中实时走秒。

## 1. 这个插件能做什么

- **真实世界时间**：可查询、可占位符化，时区显式配置（默认 `Asia/Shanghai`），跟随配置的 `ZoneId` 而不是服务器机器时区。
- **把时间变成红石信号**：一台"钟"把 `HHmm` / `HHmmss` 拆成数字，每个数字用一个**讲台**表示：
  书页索引 = 数字，讲台后面的比较器读到的强度 = **数字 + 1**（0 读 1、9 读 10）。
- 一台钟要么显示 `HHmm`（4 个讲台），要么显示 `HHmmss`（6 个讲台）。**默认按秒**。

为什么只有讲台：`6` 根线就能表达 `HHmmss`，红石机器里省下大量空间；而且读数不需要任何译码电路——
比较器直接给出模拟强度。（早期版本的 BCD 位输出已移除：多位并联的译码器延迟不可控，显示效果无法保证。）

## 2. 安装

| 项 | 要求 |
|---|---|
| Java | 25 |
| 服务端 | Paper 或 Folia **26.3+**（`api-version: 26.3`） |
| 安装 | 把 `RealTime-<版本>.jar` 放进 `plugins/` 后启动 |

**Folia 支持边界**：Folia 上插件同样可用，物理输出也已实测（Folia 26.3-31：讲台 → 比较器 → 红石线 →
红石灯，492/492 采样逐秒匹配，见 [Folia 物理输出验收](operations/folia-physical-output-acceptance-2026-12-27.md)）。
在 Folia 上部署时注意：

- **设备与下游电路要在同一个 region**（Folia 没有跨 region 的红石/方块交互）；一台钟 4–6 个讲台跨度很小，
  正常摆放下会落在同一个 region。
- **不要用命令方块**做触发或观察方：命令方块在 Folia 上被平台禁用（`/rtime` 这类插件命令正常）。
- **槽位所在区块要保持加载**（`forceload` / 常驻区块 / 玩家附近）：未加载区块会被跳过，区块加载后自动补写。

首次启动会生成 `plugins/RealTime/`：`config.yml`、`messages.yml`、`modules/command.yml`、
`modules/redstone.yml`、`modules/updates.yml`、`data/devices.yml`、`data/updates.yml`。**红石模块默认开启**（`enabled: true`）。没有钟时它不产生任何写入和开销；
不想让插件碰世界就改成 `false`，此时 `/rtime`、`/rtime status` 与占位符仍然可用。

开关口径（0.10.0 起只有两个，含义互不重叠）：

| 开关 | 位置 | 关掉以后 |
|---|---|---|
| `enabled` | `modules/redstone.yml` | 只读：任何命令都不写世界（建/开关/摆位/拆除都不碰方块），查询与占位符照常 |
| `general.enabled` | `config.yml` | 整个插件只读：写世界的命令直接回"处于只读模式"，时间/诊断/占位符仍可用 |

`modules/command.yml` **只剩 `format`**（时间显示格式）：原来那个只隐藏 `/rtime` 概览、却管不住其他动词的
`enabled` 已在 0.10.0 移除。想控制谁能用命令请用权限节点（见 §3）。

**升级提示**：`messages.yml` 不需要手动替换。插件只补缺失键、不覆盖已有键，所以从 0.9.0 升级时，加载器会把
"形状已经不匹配"的条目替换成默认值（`command.usage`/`command.help.*` 缺 `{usage}`、`command.device.hint` 还带
`{name}`/`{actions}`、关机类提示还写 `<名字>`），并在启动日志里列出被迁移的键；自定义且形状正确的条目会保留。

> ⚠️ 模块关闭时**命令全部照常工作，但世界里什么都不会出现**：`/rtime create` 会成功返回，
> 讲台、比较器、灯都不会放置，看起来就像"插件不工作"。自查三处：
>
> 1. `/rtime status` 的 `红石输出模块：` 必须是 `true`
> 2. 建钟/摆位/开机时若模块是关的，命令会额外提示一行"红石输出模块未启用"
> 3. `/rtime status` 里 `变化`/`讲台：放置` 一直是 0，而 `钟：` 正常增长

```yaml
# modules/redstone.yml
enabled: true
limits:
  max-devices: 50            # 钟的数量上限
  edit-cooldown-seconds: 3   # 每人执行建钟/摆位命令的冷却
  allowed-areas: []          # 空 = 允许全图放置；填了就只允许这些矩形区域
  # - { world: world, min-x: 39000, max-x: 41000, min-z: -200, max-z: 200 }
```

`allowed-areas` 为空是**合法配置**（全图放置），启动日志里会以 `info` 说明一次；填了区域则只允许在范围内建/改钟。

### 自动更新（`modules/updates.yml`，默认只提示）

插件会每 6 小时问一次 Hangar（失败再问 GitHub Releases）有没有新版本，**只会把新 jar 放进
`plugins/update/`，不会热替换自己、也不会重启服务器**——重启由你决定：

```yaml
enabled: true
mode: notify        # notify = 只提示；download = 发现就自动下载到 plugins/update/
channel: release    # release = 只要正式版；any = 连 -SNAPSHOT 一起
```

- 看到提示后执行 `/rtime update download`（或直接把 `mode` 改成 `download` 让它自己下）。
- 下载会**先校验平台公布的 sha256/sha512**，再落盘成 `plugins/update/RealTime-<新版本>.jar`；
  校验不通过会删掉下载并说明原因，不会留下任何文件。
- 重启后 Paper 会把 `plugins/update/` 里的 jar 覆盖到当前 jar，并把文件名改成新版本（见
  [开发文档](development/updates.md)），所以更新后 `plugins/` 里只有一个 RealTime。
- 开发构建（`0.8.0-SNAPSHOT` 之类）默认不检查（`safety.skip-dev-builds: true`）。

## 3. 命令

**两读 + 六写 + 五个运维命令**（`status` / `cleanup` / `update` / `help` / `reload`），
名字、槽位号和清理任务 ID 都能在对应位置 Tab 补全（顶层只补全动词，不会混入设备名）：

| 命令 | 权限 | 默认 | 作用 |
|---|---|---|---|
| `/rtime` | `realtime.command` | 所有人 | 现在几点 + 所有钟（状态、精度、槽位数、未放置数量） |
| `/rtime <钟名>` | `realtime.device.view` | 所有人 | 这台钟的详情：槽位坐标、未放置的槽位、你能执行的操作 |
| `/rtime create <名字> [选项…]` | `realtime.device.edit` | OP | 在你面前建一台讲台信号钟（详见 §6） |
| `/rtime board [名字] [选项…]` | `realtime.device.edit` | OP | 在你面前建一块直驱七段红石灯牌（不写名字自动起名，默认 `second`，详见 §6.1） |
| `/rtime on <钟名>` / `/rtime off <钟名>` | `realtime.device.toggle` | OP | 开机 / 关机 |
| `/rtime place <钟名> <槽位> [x y z]` | `realtime.device.edit` | OP | 把一个槽位摆到你看着的位置，**讲台立刻立起来** |
| `/rtime remove <钟名>` | `realtime.device.retire` | OP | 拆掉并清理方块（开着的钟会**先自动关机**） |
| `/rtime status` | `realtime.device.view` | 所有人 | 版本/时区/模块状态 + 输出诊断计数器 |
| `/rtime cleanup [retry\|dismiss <任务ID>]` | `view`（retry / dismiss 要 `retire`） | OP | 拆钟后的清理队列（不带参数＝查看队列；**任务 ID 可以只写前几位**） |
| `/rtime update [check\|download]` | `realtime.update` | OP | 检查新版本 / 下载到 `plugins/update/`（重启后生效） |
| `/rtime help [动词]` | `realtime.command` | 所有人 | 一页帮助（只列你有权限的动词）；`help <动词>` 只看一条，附带注意事项 |
| `/rtime reload` | `realtime.admin` | OP | 重载配置 |

- `realtime.admin` 包含上面全部权限。`/rtime` 命令本身由 `realtime.command` 控制；读一台钟、看诊断、改钟分别是
  `realtime.device.view` / `toggle` / `edit` / `retire`，**两者都要满足**（前者是 Bukkit 的命令门）。
- 旧的 `/rtime info`、`/rtime list`、`/rtime device …`、`/rtime demo`、`/rtime set`、`/rtime now` **不再存在**，
  输入时会得到一行"已移除，改用 …"的提示。
- 站得远、够不到目标方块时用显式坐标：`/rtime place clock 3 100 64 -20`。
- 坐标可以写绝对数，也可以写 `~` 相对位置（和你平时用的 MC 命令一样）：`/rtime place clock 3 ~ ~1 ~`、
  `/rtime create clock at ~ ~2 ~`。`~` 的基准是**准星所指的方块**，没对着方块时是**你脚下那格**（与不带坐标时的默认原点一致）。

### 3.1 提示与补全

- **写错就告诉你该怎么写**：漏参数（`/rtime on`、`/rtime place lobby`）会直接给出该动词的完整写法，而不是让你
  自己再翻 `/rtime help`；`at`/`facing` 后面的问题会区分"少给了"和"给错了"。
  `command.usage` 与 `command.help.*` 渲染的是同一份语法（`messages.yml` 的 `command.syntax.*`），改一处即可。
- **拼错动词会猜**：`/rtime creat` → "没有这台钟：creat" + 一行"如果是要执行命令：/rtime create <名字> …"
  （直接给出完整写法）。
  钟名照常匹配，猜错了也不会执行任何东西。
- **补全按权限给**：没权限的动词和子参数（`place` 的槽位、`cleanup retry` 的任务 ID、`update download`）都不会
  出现在 Tab 列表里；`/rtime ` 顶层**只列固定动词**（不会把所有钟/灯牌名混进来），钟名在 `on` / `off` / `place` /
  `remove` 后补全；`/rtime <钟名>` 仍可直接手动输入，`/rtime` 概览里的钟名也可点击填入该命令。
  `/rtime <钟名>` 末尾的"操作"只列你能真正执行的命令，只读玩家看到的是"需要哪些权限"。
- **帮助只看一条**：`/rtime help place` 给出该动词的完整写法 + 注意事项（先关机、坐标可写 `~`、手工摆位后没有展示方块…），
  不用在 10 行里找；不认识的动词会直接说"没有这个动词"。整页帮助会按权限过滤，看不到自己用不了的命令。
- **下一步能点**：未放置的槽位、`/rtime <钟名>` 末尾的操作行、清理队列条目、可用的新版本——这些行**点击后只会把命令
  填进聊天栏**（不会替你执行），回车由你自己按，权限在真正执行时才检查。
- **补全只给下一步**：`create` 里 `at` 后面的三个坐标没输完时只提示 `~`（和 `setblock` 一样，空格后能看到
  `~` 的灰色提示），`facing` 给了方向后才回到 `minute/second/manual/nodisplay/at`；已经写在行上的选项
  （含 `minute`/`second` 这对互斥项）不会重复给出。`place` 摆完槽位后同样提示 `~`；
  槽位优先补还没放好的，全部就位后才会给出全部槽位（用于挪位置）。

## 4. 五分钟上手

```
/rtime create lobby-clock        # 看着要建的那块地（或者站在要建的位置），面向钟延伸的方向
```

**默认原点规则**：你准星对着方块时，钟建在**这个方块朝向你的那一面外侧的空中那格**（就是手放方块会落下的位置）；
什么都没对着时，用**你站着的那格**。所以对着地面就能建在地面上，不会埋进地板。

你会得到：6 个讲台（间隔 1 格）＋ 每个讲台后面的比较器 + 红石线 + 红石灯，**已经开机并在走秒**。

想改精度或不要装饰：

```
/rtime create wall-clock minute        # 4 个讲台，只显示 HHmm
/rtime create wall-clock nodisplay     # 只放讲台，比较器/灯自己接
```

读表：比较器强度 = 数字 + 1（0 读 1 … 9 读 10）。比较器输出接到译码/驱动电路即可。

## 5. 关机、开机与拆除

```
/rtime off lobby-clock     # 书取走 → 比较器读数归 0；讲台留在原地，位置不丢
/rtime on lobby-clock      # 重新装书 → 立刻显示当前时间
/rtime remove lobby-clock  # 开着的钟会先自动关机；讲台进清理队列，跑完自动消失
```

关机**保留讲台**（只把书取走），所以你能随时看到钟的布局；`remove` 才会真正拆掉它们。
七段灯牌同理：`off` 把所有段位/冒号变成暗色（黑色混凝土，位置保留），`on` 恢复亮灯，`remove` 才会拆掉段位、冒号和背板。
开着钟直接 `remove` 也行：插件会先关一次机（取书、输出归零）再拆除，和你手动 `off` → `remove` 的顺序一样，
只是少一条报错。想先确认布局再拆，就自己先 `off` 看一眼。

`place` 同理：开着的钟会先自动关机，再改槽位位置。

## 6. `/rtime create` 的选项

```
/rtime create <名字> [second|minute] [manual] [nodisplay] [at <x> <y> <z>] [facing <north|south|east|west>]
```

| 选项 | 作用 |
|---|---|
| `second` / `minute` | 精度，**默认 `second`**（6 个讲台 / 4 个讲台） |
| `manual` | **不铺任何讲台**，所有槽位处于"未放置"，建完是禁用状态；用 `place` 一个一个摆 |
| `nodisplay` | 铺讲台，但不放比较器/红石线/灯 |
| `at <x> <y> <z>` | 显式原点；每个轴都可以写 `~`/`~N` 相对位置。不给 `at` 时按上面的"默认原点规则"（准星方块的外侧空中格，没对着方块就是站着那格） |
| `facing <朝向>` | 钟延伸的方向（默认你面朝的方向；`north` = 朝 −z，`east` = 朝 +x …） |

钟名最长 24 个字符，不能含 `&`、`§`、`{`、`}` 或空格（它们会被当成颜色码/占位符，或让 Tab 补全失去意义）。

选项顺序随意、互不冲突。钟名不能和命令关键字重名（`create`、`board`、`place` …），**也不能用已移除的旧动词**
（`info`、`list`、`device`、`demo`、`set`、`now`）——那些词仍会被当成命令解释，用它们当名字建出来的钟将没有
`/rtime <钟名>` 入口。钟名也不能与已有的钟/灯牌重名（两者共用名字空间）。

### 6.1 七段红石灯牌（直驱）

不想自己搭比较器译码器，可以用一条命令建一块**插件直接驱动的七段红石灯牌**：它不经过讲台信号，也不消费比较器输出，而是直接开关每个段位/冒号的方块；显示内容与信号等价——只有当前时区的 `HH:MM:SS`（6 位）或 `HH:MM`（4 位），不显示日期。

最简写法：站在屏幕前看着空墙/空地，直接输入：

```
/rtime board
```

- 自动起名 `board-1`、`board-2`…（提示里会告诉你名字，之后 `on`/`off`/`remove` 用它）；
- 默认 `second`（6 位，`HH:MM:SS`，27×7，130 段含闪烁冒号）；想要更小的纯分钟钟再加 `minute`；
- 朝向和锚点默认按你当前的位置/朝向。

完整语法（全部可选）：

```
/rtime board [名字] [second|minute] [at <x> <y> <z>] [facing <north|south|east|west>]
```

| 选项 | 作用 |
|---|---|
| `名字` | 可选；不写自动 `board-N`；与讲台钟共用名字空间 |
| `second` / `minute` | 精度，**默认 `second`**：6 位 130 段（27×7：126 个点阵格 + 4 个闪烁冒号点）；`minute` 4 位 86 段（17×7：84 + 2） |
| `at <x> <y> <z>` | 显式左下角锚点；可写 `~` 相对位置；默认按准星规则 |
| `facing <朝向>` | **观看者面向屏幕的方向**（默认你面朝的方向）；灯牌建在你面前的垂直平面上，数字向你的右手方向排开 |

布局与显示：

- 每位是完整的 **3×7 点阵**（21 个格子，亮=红石灯、暗=黑色混凝土），不再是会断开的 7 段条；笔画连贯：`0` 是一整圈边框（中间只暗中心一格）、`1` 是通高右列、`4`/`7` 右列也是通高，所有数字高度一致。字形如下（`#` 亮、`.` 暗）：

```
0     1     2     3     4     5     6     7     8     9
###   ..#   ###   ###   #.#   ###   ###   ###   ###   ###
#.#   ..#   ..#   ..#   #.#   #..   #..   ..#   #.#   #.#
#.#   ..#   ..#   ..#   #.#   #..   #..   ..#   #.#   #.#
#.#   ..#   ###   ###   ###   ###   ###   ..#   ###   ###
#.#   ..#   #..   ..#   ..#   ..#   #.#   ..#   #.#   ..#
#.#   ..#   #..   ..#   ..#   ..#   #.#   ..#   #.#   ..#
###   ..#   ###   ###   ..#   ###   ###   ..#   ###   ###
```

- 同组两位（`HH` / `MM` / `SS`）之间空 1 列；两组之间是 3 列冒号区（空列 + 冒号列 + 空列），整串读作 `HH:MM:SS` / `HH:MM`：

```
###   ###       ###   ###       ###   ###
#.#   #.#   :   #.#   #.#   :   #.#   #.#
#.#   #.#       #.#   #.#       #.#   #.#
#.#   #.#       #.#   #.#       #.#   #.#
#.#   #.#   :   #.#   #.#   :   #.#   #.#
#.#   #.#       #.#   #.#       #.#   #.#
###   ###       ###   ###       ###   ###
```

- **高对比度**：亮格/亮冒号是点亮的**红石灯**（`lit=true`），暗格/暗冒号是**黑色混凝土**，白天也能清楚分辨数字。
- **闪烁冒号**：`:` 的上下两个点每 **0.5 秒**亮/灭交替（`second` 有两个冒号，`minute` 有一个），和常见数字钟一致。
- **背面背板**：紧贴显示层后面有一层完整 **(宽+2)×9** 的**黑色混凝土背板**（与暗格同材质），在显示区上/下/左/右各外扩 1 格形成黑色边框（padding）；从背面看是一整面黑色板，挡住所有灯背，正反面一眼就能区分；正面四周也能看到这圈黑边。如果灯牌贴在已有墙上，背板位置已有墙方块则保留不动。
- **高对比度/字形**：**旧版**（早期构建创建的灯牌数据）仍能加载，但保留旧七段条外观；想要新点阵字形与背板，`remove` 后重建即可。
- 锚点是**屏幕左下角**，向上 7 格、向右展开；灯位只接受空气或灯牌自己的方块（红石灯/黑色混凝土），碰到别人的方块不覆盖并在 `/rtime status` 计入「非法方块」+ 日志警告。建之前先清空墙面。
- `off` 把所有点阵格/冒号变黑（保留黑色混凝土与背板）；`on` 恢复当前时间；`place` 会被拒绝（灯牌没有讲台槽位）；`remove` 进清理队列拆除全部点阵格、冒号和背板（贴墙时墙上的方块不会被拆）。
- 灯位也计入 `max-devices` / `allowed-areas` / 位置占用；灯牌和讲台钟共用命名空间，因此 `board` 也是保留字。
- 七段灯牌是插件直驱的：每个段位都是独立方块，按区块调度即可，不要求整块灯牌在同一个 region；但每个灯位所在区块都需要加载，未加载区块会跳过并在加载后补写（`forceload` / 常驻区块）。

## 7. 逐位摆放（位置被占、或要装进现成的机器）

红色机械里通常没有 2 格一格的空位，所以：

```
/rtime create machine manual      # 0 个讲台；所有槽位"未放置"
/rtime machine                    # 每个槽位显示「未放置（/rtime place machine <槽位> 立讲台）」
/rtime place machine 0            # 对准第一个数字要放的位置执行 → 讲台立刻出现
/rtime place machine 1            # 依次摆，坐标完全由你定；旧位置的讲台会被清掉
/rtime place machine 2 ~ ~1 ~    # 也可以相对你看着的方块摆（~ 和 ~N 都支持）
...
/rtime machine                    # 检查：6 个槽位都有坐标了
/rtime on machine                 # 全部就位后才能开机
```

- **摆一个就立一个讲台**：能立刻看到位置对不对、正面朝向对不对（讲台朝向你），不用先开机再猜。
- 还有槽位没摆就 `on`，会被拒绝并告诉你还差几个。
- 关机状态下讲台是"空白"的（没有书、读数 0），开机后才开始走时。
- 开着的钟 `place` 会先自动关机（避免改到一半还在写旧槽位），提示里会说明。
- **一旦手工 `place` 过，这台钟就不再带展示方块**：比较器/红石线/灯属于 `create` 铺的那套"教学布局"，
  手工摆位说明你要自己布线，插件会把它们撤掉并忘掉那批坐标（否则每次 `on` 都会在原位置重新长出来，
  还会把这些位置算成"已占用"）。想要展示就用 `create` 新建一台不带 `manual` 的钟。

## 8. 诊断

```
/rtime status
```

| 字段 | 含义 |
|---|---|
| `钟：N 台（开着 M 台）· 槽位：K` | 配置了多少、其中多少在走 |
| `灯牌：N 台 · 段位：K 个` | 有灯牌时才显示 |
| `输出检查` | 本轮检查了多少个槽位 |
| `未加载区块跳过` | 槽位所在区块没加载 → 跳过（区块加载后自动补写） |
| `变化` / `无变化` | 真正写了几个 / 已经一致 |
| `非法方块` | 槽位里是别的方块（有人盖了东西）→ **不覆盖**，日志警告一次 |
| `写入失败` | 调度或写入异常 |
| `讲台：放置 / 书页写入` | 讲台放置数、书的安装/移除数 |
| `旧版 BCD 钟已忽略` | 数据里还有 BCD 编码的旧钟（本版本已移除 BCD），需要手工删掉 |
| `更新：…` | 更新检查状态：已是最新 / `X` 可用 / 已下载待重启 / 检查失败 / 开发构建不检查 |

`非法方块` 增长说明钟的位置被别的建筑占了：`/rtime machine` 看清是哪个槽位，`/rtime off` → `place` 换个位置，或 `remove` 后重建。

## 9. PlaceholderAPI（可选）

已安装 PlaceholderAPI 时自动注册：

| 占位符 | 含义 |
|---|---|
| `%realtime_time%` | 按 `modules/command.yml` 的 `format` 格式化 |
| `%realtime_date%` | `uuuu-MM-dd` |
| `%realtime_time_24h%` / `%realtime_time_12h%` | `HH:mm:ss` / `hh:mm:ss a` |
| `%realtime_hour%` `%realtime_minute%` `%realtime_second%` | 两位数字 |
| `%realtime_day%` `%realtime_month%` `%realtime_year%` | 日期分量 |
| `%realtime_weekday%` / `%realtime_weekday_short%` | 星期几 |
| `%realtime_timezone%` `%realtime_offset%` `%realtime_iso%` | 时区 / 偏移 / ISO 时间 |
| `%realtime_timestamp%` `%realtime_timestamp_millis%` | Unix 时间 |
| `%realtime_redstone_enabled%` | 红石模块是否开启 |
| `%realtime_device_count%` | 正在走时的钟数量 |
| `%realtime_update_available%` | `true`/`false`：是否有新版本（含已下载待重启）|
| `%realtime_latest_version%` | 重启后会装上的版本号，已是最新则为空字符串 |

旧版本的 `%realtime_bcd%` / `%realtime_bcd_bits%` 随 BCD 编码一起移除。

## 10. 常见问题

**建钟成功但世界里什么都没有？**
`/rtime status` 看 `红石输出模块：` 是否为 `true`；不是就把 `modules/redstone.yml` 改成 `enabled: true` 再 `/rtime reload`。

**讲台立起来了但比较器没反应？**
比较器要贴着讲台、并且 `facing` 指向讲台（比较器的 `facing` 是**输入端**）。用 `create` 自动生成的
比较器行已经接好；自己接线时注意这点。读数 = 数字 + 1，所以"0 点 0 分"读到的是 1 和 1，不是 0。

**开机被拒绝，说还有槽位没有位置？**
`manual` 建出来的钟要先用 `/rtime place <名字> <槽位>` 把每个槽位摆好（`/rtime <名字>` 能看到还差哪几个）。

**摆位时报"这个位置已经被占用"？**
同一个钟的两个槽位不能在同一格，也不能和清理队列里的方块重叠。换个位置即可。

**把讲台挪走以后，每次 `on` 原来的位置又长出一套比较器/灯？**
那些是 `create` 铺的"展示方块"，坐标记在设备里，所以 `on` 会在原处重建、`off` 再清掉。用 `place` 改过槽位后
插件会把展示方块撤掉并忘记那批坐标（见 §7），原位置也就不再被占用。想一开始就不要展示，用
`/rtime create <名字> nodisplay`。

**关机后讲台还在，是不是没关？**
这是预期行为：关机只取走书，比较器读数归 0，讲台保留方便你继续调整。要真正拆掉用 `/rtime remove`。

**`/rtime update` 说"没有下载：…"？**
最常见的是已经有更新的版本在等重启（`plugins/update/` 里那份）、或者已经是最新。真要看原因就把
`modules/updates.yml` 的 `enabled` 打开、检查服务器能否出网（Hangar/GitHub 的 443）。

**更新下载好了，但版本没变？**
更新目录里的 jar 要**重启**才生效，插件不会热替换自己。重启后 `plugins/` 里的文件名会变成新版本。

**能同时显示日期吗？**
不能。钟只表达时间；日期用占位符（`%realtime_date%`）放到告示牌/计分板上。

**能把钟建在 Folia 上吗？**
可以。插件按 Folia 的 global / region / entity 调度器归属写方块与书页，讲台 → 比较器 → 红石线 → 红石灯
在 Folia 26.3-31 上实测通过。注意先在 Folia 上满足「同一 region + 不用命令方块 + 区块加载」，
详见 §2 的「Folia 支持边界」与 [验收报告](operations/folia-physical-output-acceptance-2026-12-27.md)。

**七段灯牌里有些段位没出现/位置被占了？**
灯牌段位只接受空气或自己的红石灯/黑色混凝土；如果那里原本是石头/别的东西，插件不会覆盖，会在 `/rtime status`
的「非法方块」和日志里警告。先把墙面清空再 `board`；已经建了的话，清掉占用方块后下一次全量检查（≤30 秒）或
`/rtime reload` 会补上。

**钟能建多大？**
`second` 精度 6 个槽位、间隔 1 格 → 跨度 11 格；`minute` 4 个槽位 → 7 格。展示行在轴线的垂直方向再延伸 3 格。
