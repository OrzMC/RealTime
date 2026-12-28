# Changelog

All notable changes to RealTime are documented here. Release automation requires a non-empty section matching the exact version tag.

## [Unreleased]

### 文档

- **效果预览**：README、`docs/usage.md` 与 Hangar/Modrinth 平台长描述顶部加入七段灯牌、讲台信号钟截图及 11.5 秒演示视频链接；媒体托管在 GitHub Release `media-v1`（2 张 WebP 约 310 KB + MP4 1.1 MB），不提交二进制到 git；维护方式见 `docs/operations/media.md`。
- **可复用媒体工作流**：新增 `scripts/prepare-media.sh`（截图→全尺寸 WebP / 视频→H.264 CRF20 清晰度设置 + 静音音轨检测 + `SHA256SUMS`）与 `scripts/publish-media.sh`（`media-vN` pre-release 上传、防 `v*` 误触发、校验 `/releases/latest` 与资产 HTTP 200，支持 `--dry-run`）；流程沉淀在 `docs/operations/media.md` 并在 `AGENTS.md`/`docs/development/setup.md` 登记入口。

## [0.13.0]

### 升级须知

- 无数据格式（schema v8）、配置键或权限节点变更，无需迁移；已有钟/灯牌与 `/rtime <钟名>` 继续可用。
- `/rtime ` 顶层 Tab 补全只列固定动词，不再把设备名混进命令列表；钟名仍在 `on` / `off` / `place` / `remove` 后补全，
  `/rtime` 概览里的钟名可点击填入 `/rtime <钟名>`。

### 修复

- **`/rtime ` 顶层 Tab 补全不再混入设备名**：顶层只补全固定动词（按权限过滤），钟名只在 `on` / `off` / `place` / `remove`
  后补全；`/rtime <钟名>` 仍可直接输入，`/rtime` 概览里的钟名改为可点击填入 `/rtime <钟名>`。设备数增多时顶层补全
  列表保持固定长度。

### 内部（发布与文档，不影响服内行为）

- **项目图标更新**：采用像素化表盘与红石信号的简洁原创标志，SVG 源和 512 × 512 PNG 同步更新；不影响插件行为。
- **平台发布文案单一事实源 + 强制审计**：`docs/operations/platform-listings.md` 收敛为 Hangar/Modrinth 共用的唯一摘要与长描述（带明确标记区），历史审计移到 `platform-audit-log.md`；
  新增 `scripts/platform-listing.py` 统一解析、`scripts/platform-sync.sh` 统一重试推送；`hangar-page.sh`/`modrinth-page.sh` 改用同一解析且读回不一致直接失败；
  `platform-audit.sh` 改为逐字比对两平台摘要/正文、检查项目状态与最新版本/资产哈希（Modrinth rejected/draft/processing 会明确失败）；
  `release.yml` 在发布后统一同步并强制审计（不再 `continue-on-error` 吞掉失败）；`distribution-check.sh` 增加离线检查：平台长描述必须覆盖 `CommandSyntax` 全部 `/rtime` 动词。
- 平台文案同步 0.12.0 现状：补入 `/rtime board` 与 Folia 说明，统一为一份英文描述。
- 修正平台审计对 Modrinth 审核状态的判定：正常审核中（`status=processing` 且 `requested_status=approved`）允许发布，不因隐藏的版本列表 404 阻塞；版本/文件大小校验推迟到 `approved` 后复核。

## [0.12.0]

### 升级须知

- `data/devices.yml` 从 **schema v7 自动迁移到 v8**（启动时写回，保留 `backups/devices.yml.bak`）：旧讲台钟自动补
  `kind: lectern` / `lamps: []`，无需手动操作；旧版本无法读取 v8 文件，降级前请先还原备份。
- 新增命令关键字 `board` 成为保留字：如果你已有名为 `board` 的钟/设备，请在 `devices.yml` 中改名后再升级，
  否则 `/rtime board` 会当成创建灯牌命令而无法直接显示该设备。
- 无新增配置项（灯牌沿用 `limits.max-devices` / `allowed-areas` / `edit-cooldown-seconds` 与现有权限节点）。
- 旧版段条灯牌（`lamps:`）仍可加载但保留旧外观；`remove` 后重建即可获得 3×7 点阵字形与黑色边框背板。

### 新增

- **直驱七段灯牌 `/rtime board`**：最简只需 `/rtime board`（自动起名 `board-1`、`board-2`…，默认 `second` 显示 `HH:MM:SS`，
  按准星/朝向就位）；完整写法 `/rtime board [名字] [second|minute] [at x y z] [facing north|south|east|west]`，`minute` 可得到更小的
  `HH:MM` 钟。每个数字是完整 **3×7 点阵字形**（笔画连贯：0 边框连续、1/4/7 右列通高、8 边框+中横）并在时/分/秒之间加入**每 0.5 秒闪烁的 `:` 冒号**：
  **亮格/亮冒号 = 点亮的红石灯，暗格/暗冒号 = 黑色混凝土**（白天对比度更高）；显示层后面有一整层同色**黑色混凝土背板**并在上下左右各外扩 1 格形成黑色边框（padding），
  正反面一眼可辨（贴已有墙时保留墙方块）。`second` 130 段（27×7，126 点阵格 + 4 冒号点），`minute` 86 段（17×7，84 + 2）；
  锚点是左下角向右上展开；`off` 全部格子变黑（保留格子与背板），`on` 恢复，`remove` 进清理队列拆除全部格子、冒号和背板；
  灯位计入区域/数量/位置冲突，碰到别人方块不覆盖并报非法方块。旧版段条灯牌仍可加载，重建后获得新字形。
- 直接驱灯按区块 diff-only 写入（`applyPhysics=false`，避免红石灯邻居更新把灯熄灭），未加载区块跳过并在区块加载后补写；
  Folia 上格子是独立方块，可跨 region；背板计为展示方块。
- 状态输出新增 `灯牌：N 台 · 段位：K 个`；`/rtime help board` 与补全已支持（名字可省略，默认 `second`）。
- **Folia 物理输出验收**：新增 [`docs/operations/folia-physical-output-acceptance-2026-12-27.md`](docs/operations/folia-physical-output-acceptance-2026-12-27.md)
  （Folia 26.3-31 讲台 → 比较器 → 红石线 → 红石灯 492/492 逐秒匹配）；`docs/usage.md` 与 README 补充 Folia 支持边界
  （同 region、不用命令方块、区块需加载）。

### 修复

- 白天/强光下七段灯牌对比度低、正反面难区分：暗格改用黑色混凝土；显示层后增加同色黑色混凝土背板挡住背面；
  显示改为 3×7 点阵字形修复 0/1/4/7 等数字断开、显小问题；修复 8 误标成实心块（现为边框+中横、上下内圈暗）；
  新增闪烁冒号让显示符合常见 `HH:MM:SS` 钟表形式；灯牌/格子写入全部关闭物理更新，避免红石灯被邻接更新按“无红石信号”重算熄灭。

### 文档

- 新增 Folia 26.3 物理输出验收报告，并补充用户手册的 Folia 支持边界与七段灯牌最终形态/验收记录（维护者在 Paper/Folia 测试服手动验收通过）。

## [0.11.0]

### 升级须知

- **只换 jar 就能升级，不用再动 `messages.yml`**：0.10.0 曾建议把 `messages.yml` 换成新默认值。从 0.11.0 起不需要——
  启动时会把"形状已经对不上"的键自动换成内置默认文案，形状正确（含自定义）的键原样保留，被迁移的键会写进启动日志。
  已经升到 0.10.0 但没换 `messages.yml` 的实例（表现为 `/rtime <钟名>` 操作行重复半空、缺参提示还是旧 `/rtime help`），
  升到 0.11.0 会自动修正。
- 数据格式不变（schema v7），没有新增或移除配置项，无需二次重启，也不需要重建钟或清理任务。
- 首次启动会在日志里看到 `RealTime migrated N message key(s) to the 0.10.0 shape`；想保留旧文案，改完 `messages.yml` 后
  `/rtime reload` 即可（迁移不会写回文件）。

### 修复

- **从 0.9.0 升级不再需要手动换 `messages.yml`**：加载器只替换形状不匹配的键——
  `command.usage` 与 `command.help.*` 缺 `{usage}`、`command.device.hint` 仍带 `{name}`/`{actions}`、
  `command.toggle.incomplete` / `command.place.must-disable` / `command.remove.must-disable` 仍写 `<名字>`。
  这修掉"只换 jar"升级后操作行重复且半空、缺参提示指向旧帮助、帮助页仍是旧语法的问题。

### 内部（发布与文档，不影响服内行为）

- **Hangar 版本描述自动化**：发布时把发布说明（与 GitHub Release 同一份文本）作为 Hangar 的版本描述发送——
  工作流传 `-PhangarChangelogFile=dist/release-notes.md`，构建脚本经 publish 插件的 `changelog` 字段提交，
  超过 2,000 字符按整行截断；手动发布回退到 `CHANGELOG.md` 对应版本段。`0.5.0`–`0.10.0` 的版本页此前都是
  `No description provided`（构建脚本没设置该字段），历史版本按维护者决定不再补，从 0.11.0 起自动带上。
- **平台审计逐字比对一句话简介**：`scripts/platform-audit.sh` 不再只检查 Hangar 的一句话非空，而是与
  `docs/operations/platform-listings.md` 的权威文本逐字比对（该字段只能网页改，没有 API）。
- 平台文案与 `docs/usage.md` 对齐 0.10.0 的行为（原点规则、自动关机、`~`、短 ID、`help <动词>`、可点击下一步）。

## [0.10.0]

### 修复（开发脚本的跨平台兼容）

- **`./scripts/verify.sh` 在 Windows 上不再误报 CRLF**：原来的门禁把回车符当作 `git grep` 的模式，Git for Windows
  会先规范化它、结果匹配到**每一行**；而 MSYS 的 `grep` 又以文本模式打开文件、根本看不见 CR。两处都不可靠。
  现在改用 `git ls-files --eol`（字节级、各平台一致，二进制不会误报），仍排除 `*.bat/*.cmd/*.ps1`。
- **不再要求 `jq`**：`distribution-check.sh`（payload 预览与 `--remote` 的 Modrinth 校验）与三个 smoke 脚本
  （从 PaperMC API 取最新 stable 构建）改用 `grep`/`sed` 与内建转义，Windows 与 macOS 都不用额外安装。
- **不再依赖 `sha256sum`**：新增 `sha256_file`/`sha256_verify`，自动在 `sha256sum` / `shasum -a 256` /
  `openssl dgst -sha256` 之间选择（macOS 默认只有后两者）。
- **不再使用 `sed -i`**（GNU 与 BSD 的语法不同）：`test-release-scripts.sh` 改用临时文件替换。

### 新增（帮助与可点击）

- **`/rtime help <动词>`**：一条命令只看一个动词——完整写法 + 该动词的注意事项（`place` 会自动关机、坐标可写 `~`、
  手工摆位后没有展示方块；`cleanup` 的任务 ID 可写前几位…）。不认识的动词直接报"没有这个动词"；
  `/rtime help` 整页也**按权限过滤**，不会列你执行不了的命令。
- **"下一步"可以点**：未放置的槽位、`/rtime <钟名>` 末尾的操作行、清理队列条目、`update` 发现的新版本——
  点击只把命令**填进聊天栏**（不直接执行），回车由玩家按，权限在执行时才校验。
- 钟名增加输入校验：最长 24 字符，不能含 `&`、`§`、`{`、`}` 或空格（避免颜色码/占位符注入与显示错乱）。

### 修复（线上反馈）

- **`on` 不再在旧位置重建展示方块**：比较器/红石线/灯是 `create` 铺的"教学布局"。以前手工 `place` 挪走讲台后，
  每次 `on` 仍会在**旧坐标**重建（`off` 又消失），而且那批坐标一直被算作"已占用"——于是明明是空气也报
  "这个位置已经被占用"。现在第一次手工摆位就会把展示方块撤掉并忘掉那批坐标。
- **`place` / `at` 的原点改成"准星方块外侧的空中那格"**：对着地面建钟/摆讲台不会再埋进地板；什么都没对着时
  用**站着的那格**（不再是脚下那块地板）。以前还可能提示"讲台已立起"但实际因为目标不是空气而没立起来。
- **开着的钟 `place` 会先自动关机**（与 `remove` 一致），少一次"先关机再摆位"的报错。
- **Tab 补全在坐标位置提示 `~`**：`/rtime place clock 1 <TAB>`、`/rtime create clock at <TAB>` 会出现 `~`，
  和 `setblock` 的手感一致。
- **移除 `modules/command.yml` 的 `enabled`**：它此前只隐藏 `/rtime` 概览、其他动词照常执行，是个陷阱。
  `config.yml → general.enabled: false` 现在是唯一的只读开关：写世界的命令统一回"处于只读模式"，
  查询与占位符照常。

### 变更（命令更顺手）

- **`/rtime remove` 会先自动关机**：开着的钟不再先被拒绝一次，插件按 `off` → `remove` 的顺序执行
  （取书、输出归零、再拆），提示写明"已先关机再拆除"。手动 `off` → `remove` 仍然可用（想先看一眼布局就自己关）。
- **坐标支持 `~` 相对位置**：`/rtime place clock 3 ~ ~1 ~`、`/rtime create clock at ~ ~2 ~`。
  `~` 的基准与"不带坐标时的原点"一致（准星所指方块；没对着方块就是脚下那格），每个轴可以单独选绝对或相对；
  控制台用 `~` 会被明确告知相对坐标只能在游戏里用。
- **清理任务 ID 可以只写前几位**：`/rtime cleanup retry 3f2a`（至少 4 位十六进制，忽略大小写与短横线）。
  队列里显示 8 位短 ID，Tab 补全也给短 ID；前缀撞车时提示"多写几位"而不是猜一个。旧的完整 UUID 写法继续有效。

### 修复（提示与帮助）

- **命令提示不再把人带进死胡同**：漏参数时直接给出该动词的写法（`/rtime on` → `用法：/rtime on|off <钟名>`，
  `/rtime place lobby` → `用法：/rtime place <钟名> <槽位> [x y z]`），而不是统一回一句"用法：/rtime help"。
  `at` / `facing` 后面少给和给错分开说，`at a b c` 会报"坐标无效：a b c"（原来错报"要跟三个整数"）。
- **帮助页补全**：`create` 行补上 `second` 与 `nodisplay`，`place` 行补上 `[x y z]`；
  帮助页与"用法"提示现在渲染同一份语法（`messages.yml` 的 `command.syntax.*`），新增
  `CommandHelpSurfaceTest` 防止再次漂移。
- **拼错动词会给建议**：`/rtime creat` → "没有这台钟：creat" + 一行"如果是要执行命令：/rtime create <名字> …"
  （直接给出完整写法，不是只给动词）。
- **已移除的旧动词不能再当钟名**：`create info` / `list` / `device` / `demo` / `set` / `now` 现在会被拒绝
  （以前能建，但建完没有 `/rtime <钟名>` 入口）。
- **提示与权限对齐**：`/rtime <钟名>` 末尾的"操作"只列发送者能执行的命令，只读玩家看到的是"需要哪些权限"；
  没有任何钟时不再对只读玩家说"执行 /rtime create"。
- **提示回填真实钟名**：关机相关提示从 `/rtime off <名字>` 改成 `/rtime off lobby`。
- `/rtime status` 去掉重复的第二个标题；`/rtime <钟名>` 不再重复报告槽位数量；命令输出统一用"槽位"表示
  一个数字位，"讲台"只指方块。

### 修复（Tab 补全）

- **`create` 的选项推进不再卡住**：`facing` 给了方向后继续补 `minute/second/manual/nodisplay/at`（以前永远只给四个
  朝向，还会诱导出重复参数）；`at` 后面三个坐标输完就回到选项（以前一直静默）；已经写在行上的选项不重复给出，
  `minute`/`second` 互斥。
- **`place` 优先补还没放好的槽位**，全部就位后才给出全部槽位（用于挪位置）。
- **子参数补全按权限过滤**：没有 `realtime.device.edit` 不会补 `place` 的槽位，没有 `realtime.device.retire` 不会补
  清理任务 ID，没有 `realtime.update` 不会补 `check`/`download`。
- 新增 `CommandCompletionTest`（此前补全没有任何测试）。

### 文档

- `docs/usage.md`：新增「提示与补全」小节（写错时报什么、拼错动词怎么猜、提示与补全按权限给什么）；
  命令表补上 `retry` 也需要 `realtime.device.retire`，并说明 `realtime.command`（Bukkit 命令门）与
  `realtime.device.*`（具体动作）**两者都要满足**。
- `plugin.yml`：`usage` 改成一行指针（多行文本只在 `/help rtime` 里出现且与帮助页漂移），
  `realtime.command` 的描述不再声称它包含"plugin info"（`/rtime info` 早已移除）。

### 安装与升级须知（0.10.0）

- **建议换掉 `plugins/RealTime/messages.yml`**：这一版把提示/帮助文案整体重写了（`command.syntax.*`、`command.help.*-note`、
  `command.place.auto-disabled` 等）。加载器只补**缺失**的键、不覆盖你已有的键，所以老 `messages.yml` 里的旧文案会
  继续生效（例如老的 `command.usage` 仍是 v0.1 的写法，`command.device.hint` 会残留 `{actions}` 占位符）。
  想看到新文案就用新版文件替换（或删掉对应键让默认值生效）；自定义过的条目请手动同步。
- **`modules/command.yml` 的 `enabled` 已移除**：它此前只隐藏 `/rtime` 概览、其他命令照常执行。文件里留着不会报错、
  只是不再生效。只读需求请用 `config.yml → general.enabled: false` —— 现在它会**拒绝所有写世界的命令**
  （建钟/开关机/摆位/拆除/清理队列），时间、`status`、`help`、占位符照常。
- **行为变化（都向上兼容，不需要迁移）**：
  - `/rtime remove` 与 `/rtime place` 对开着的钟会**先自动关机**，不再先报一次"请先关机"。
  - 坐标支持 `~` 相对位置（`/rtime place clock 3 ~ ~1 ~`、`create … at ~ ~2 ~`），基准 = 准星方块外侧的空中格，
    没对着方块时用你站着的那格。
  - 清理任务 ID 可以只写前几位（≥4 位十六进制），队列里显示 8 位短 ID，Tab 补全也给短 ID；完整 UUID 继续有效。
  - **手工 `place` 过之后，这台钟不再重新生成展示方块**（比较器/红石线/灯），旧位置也不再算"已占用"。
    如果你的钟之前因为挪讲台而每次 `on` 都在原地长出一套装饰，这一版修好了；想要展示就用 `create` 新建或一开始用 `nodisplay`。
  - `/rtime help` 现在按权限过滤，并支持 `/rtime help <动词>`；提示行里的"下一步"可以点击（只填入聊天栏，不自动执行）。
  - 钟名限制为 ≤24 字符、不含 `&` `§` `{` `}` 或空格（只影响新建；已有名字照常加载）。
- **数据格式不变**：`data/devices.yml` 仍是 schema 7，不需要迁移；`config.yml` 不变。
- 本版没有破坏性变更；升级只需替换 jar（和可选的 `messages.yml`）。

## [0.9.0]

### 新增

- PlaceholderAPI 新增两个占位符，让告示牌/记分板能显示"有新版待重启"而不用敲命令：
  - `%realtime_update_available%` → `true` / `false`（有新版本，含已下载待重启）
  - `%realtime_latest_version%` → 重启后会装上的版本号；已是最新则为空字符串

### 文档

- 文档与代码对齐：`docs/usage.md` 的命令面口径改为"两读 + 五写 + 五个运维命令"（原来写的是六管，漏掉了 `update`）；
  `docs/product/requirements.md` 的命令清单去掉早已移除的 `/rtime now`、补上 `/rtime update`，权限列表补 `realtime.update`；
  `docs/release/distribution.md` 的权限口径同步；`docs/development/workflow.md` 的冒烟清单修正 `/rtime now` 说法并补上
  `scripts/smoke-update.sh`；架构总览在 `realtime-paper` 职责里点明 `update/` 包。
- `SECURITY.md` 新增「插件会碰哪些网络」：只在与更新检查相关时访问白名单内主机、只走 HTTPS、每次重定向都重校验、
  校验和由平台公布、**下载的 jar 不会被插件执行**（只放进 `plugins/update/`，由服务端在下次启动时处理）。

### 安装与升级须知（0.9.0）

- 相对 0.8.0 **没有行为变化、没有破坏性变更**：只是多了两个只读占位符，以及若干文档修正。
- 未安装 PlaceholderAPI 的服务器不受影响；已安装的会在启动日志里看到 `%realtime_update_available%`。
- `config.yml` / `modules/*.yml` / `data/devices.yml`（schema 7）格式不变，不需要迁移。

## [0.8.0]

### 新增

- **自动更新（检查 + 下载到更新目录）**：`/rtime update` 向 Hangar 查询新版本（失败时回退 GitHub Releases），
  `/rtime update download` 把校验过的 jar 放进服务器的 `plugins/update/`，**重启后**由 Paper 完成替换。
  不热替换插件、不重启服务器。
  - 新增 `modules/updates.yml`：`mode`（notify/download）、`channel`（release/any）、检查间隔、通知开关、
    白名单与体积上限；开发构建（`-SNAPSHOT`）默认不检查。
  - 新增权限 `realtime.update`（默认 OP，`realtime.admin` 的子权限）与 `/rtime status` 的更新状态行。
  - 安全：只走 HTTPS（loopback 除外，且需显式开启）、主机白名单在**每次重定向**都校验、JSON 1 MiB / jar 体积上限、
    必须带平台校验和（sha256/sha512），不符即删除下载且不留残file。
  - 线程模型：全部网络/磁盘工作在 Paper `AsyncScheduler`，回复经 `CommandTarget.runOnOwner` 回到玩家所在 region
    （Folia 安全）；检查单飞，不会叠加请求。
- 新增 `scripts/smoke-update.sh` + `scripts/update-fixture-server.py`：在真 Paper/Folia 上验证"下载 → 重启替换 →
  篡改校验和被拒"，已接进 `runtime-smoke` 的 paper/folia matrix。

### 文档

- 新增 [`docs/development/updates.md`](docs/development/updates.md)：Paper 的 `plugins/update` 到底怎么工作
  （按插件名匹配、开服时替换、坏文件被跳过）、三个平台各给哪种校验和、安全边界、为什么不做热替换/自动重启。
- 新增 [`docs/operations/acceptance-report-0.8.0.md`](docs/operations/acceptance-report-0.8.0.md)：真机（真实 Hangar +
  真实 CDN）把 `0.6.9` 通过插件自己的更新流程升到已发布的 `0.7.0`，并核对下载文件 sha256 与发布资产一致。
- `docs/usage.md` 增补自动更新一节、命令表与诊断字段；README、架构总览、需求、测试策略、平台文案同步。

### 安装与升级须知（0.8.0）

- **首次启动会自动生成 `plugins/RealTime/modules/updates.yml`**，默认 `mode: notify`：只检查、只提示，
  **不会**自动下载任何东西。想让它自己下就改成 `mode: download`。
- 新增命令 `/rtime update [check|download]`，新增权限 `realtime.update`（默认 OP）。`realtime.admin` 已包含它。
- `messages.yml` 新增若干键；**旧文件不用改**，缺失的键会自动回退内置默认值。
- 更新下载好之后**必须重启**才生效：插件不会热替换自己，也不会重启服务器。重启后 `plugins/` 里的
  RealTime jar 会自动变成新版本的文件名，`plugins/update/` 会被清空。
- 其余一切不变：命令、`devices.yml`（schema 7）、占位符、Paper/Folia 26.3+ 与 Java 25 的要求。
- 从 0.6.0 或更早升级的，请先读 [0.6.0 的升级须知](#060)（BCD 钟不再加载、命令面重写）。

## [0.7.0]

> 本版**没有**游戏内行为变化：只动文档与发布自动化。替换 jar 即可，数据仍是 schema v7，无需迁移。

### 工程

- **发布时自动同步平台项目页**：新增 `scripts/modrinth-page.sh`（`PATCH /v2/project`，写 `description` + `body`），
  与已有的 `scripts/hangar-page.sh` 一起接进 `release.yml`，发版后两端项目页不再需要手工粘贴；
  `scripts/distribution-check.sh` 断言这两个步骤都在，删掉就 CI 红。
  一句话简介/长描述的唯一源仍是 `docs/operations/platform-listings.md`。
  注意 Modrinth 的一句话简介字段叫 `description`，传 `summary` 会被**静默忽略**（仍返回 204）。
- **发布 job 可重跑**：`Create GitHub Release` 遇到已存在的 Release 时改为刷新资产（`--clobber`）与说明（`gh release edit`）；
  Hangar 上传失败自动重试一次。`v0.6.0` 就是卡在 Maven Central 403 上、只能手工补传的。
- **平台审计补齐**：`scripts/platform-audit.sh` 增加 Hangar **关键词**核对（分类、主页长度、每版本频道 / 游戏版本 / sha256
  原本就有），现在两端的项目信息都能一条命令审计。

### 文档

- `docs/` 与 0.6.0 对齐：清掉残留的 `/rtime info`、`/rtime list`、BCD/analog 双编码描述与 "per-encoding slot counts"。
- 旧验收报告（0.1.0、analog-2026-11-25）顶部加「历史文档（已过时）」横幅，指向当前报告。
- README 文档索引补上 [0.6.0 验收报告](docs/operations/acceptance-report-0.6.0.md) 与
  [平台文案源文件](docs/operations/platform-listings.md)。
- [`docs/release/distribution.md`](docs/release/distribution.md) 新增「项目页自动同步」一节：端点、权限、两个字段名坑。

### 安装与升级须知（0.7.0）

- **游戏内行为与 0.6.0 完全一致**：命令、配置、数据格式、占位符都没有变化，直接替换 jar 重启即可。
- 如果你是从 **0.5.0 或更早**升级，请先读 [0.6.0 的升级须知](#060)：BCD 钟不会再加载、命令面已重写。
- 本版新增的是**发布侧**能力：维护者发版后，Hangar 主页与 Modrinth 简介/长描述会自动从仓库文案同步，无需手工粘贴。

## [0.6.0]

> **这是一个破坏性版本**：BCD 编码被移除，命令面重写。升级前请读下面的「安装与升级须知」。

### 新增

- **命令面重写**：读两条 `/rtime`（时间 + 所有钟）与 `/rtime <钟名>`（一台钟的详情）；
  写 `create` / `on` / `off` / `place` / `remove`；运维 `status` / `cleanup` / `help` / `reload`。
  选项改成关键字（`minute`、`manual`、`nodisplay`、`at <x y z>`、`facing <朝向>`），顺序随意，写错会点名是哪个词。
- **钟名唯一、且不能与动词重名**：`/rtime <钟名>` 因此没有歧义；设备 UUID 不再需要手输（只出现在日志与 `status`）。
- **Tab 补全按语法重写**：一级为动词 + 钟名，`create` 补选项关键字，`place` 补钟名后再补槽位号。
- **`place` 立刻立讲台**：摆一个槽位就把讲台放到目标位置、正面朝向你、写上当前数字，
  同时清掉这个槽位原来那格讲台（仅限本钟的空讲台/带本书的讲台）。逐位摆放从"改个坐标"变成"看得见的施工"。
- `/rtime status` 增加「旧版 BCD 钟已忽略」计数，并显示模块开关、版本、时区。

### 变更（破坏性）

- **移除 BCD 编码，只保留讲台**（一个数字一个讲台，比较器读数 = 数字 + 1）：
  真机验收发现四位并联需要译码器，其延时不可控、显示对不上时间，故整条路径删除
  （`OutputEncoding`、BCD 位帧/编码器、`bcd`/`binary` 参数、按 4 位分组的布局参数、`%realtime_bcd%` 与 `%realtime_bcd_bits%` 占位符）。
- **默认精度改为 `second`**：`/rtime create <名字>` 建出来就是 6 个讲台、按秒跳；要 `HHmm` 才写 `minute`。
- **关机语义**：不再清空槽位，而是取走书（比较器读数归 0）并**保留讲台** —— 位置可见、可继续调整；`remove` 才真正拆。
- **持久化 schema v7**：设备记录不再写 `encoding`。v1–v6 文件里 `encoding: bcd`（或没有该字段，历史上等于 BCD）的钟
  会被**跳过**、写入一条 WARN 日志、并在 `/rtime status` 里列出，不会按讲台几何误加载。
- `demo` 概念并入 `create`；`device <子命令>` 兼容层删除（旧动词只回一行"已移除，改用 …"）。
- 退役（`remove`）仍然要求先 `off`：避免拆到一半还在写方块。

### 修复

- `place` 在设备开机的状态下仍然拒绝执行并给出提示，而不是静默改坐标后继续写旧槽位。
- 重名钟（只可能来自旧数据）会明确提示"有 N 台钟都叫这个名字"，而不是含糊的"未找到"。

### 工程

- 修 Modrinth 上传：payload 必须带 `dependencies`（空数组也要），`v0.5.0` 因此被拒（`400 missing field dependencies`）；
  已在工作流中补上，并由 `scripts/distribution-check.sh` 断言防回归。
- 命令解析抽成 `CommandSyntax`（纯 Kotlin、无 Bukkit 依赖）与 `CommandCompletion`，handler 变成薄分发器；
  单测从 166 增加到 118 项（删除 BCD 用例、新增解析/补全/名字规则/即时立讲台/关机保留讲台/schema v7 与旧数据跳过）。
- 两个 smoke 脚本改成讲台 + 扁平动词 + 名字寻址，CI 覆盖的就是文档里教的命令。

### 安装与升级须知（0.6.0）

**替换 jar 重启即可**，数据文件会自动迁移到 schema v7 —— 但本版有以下**必须知道**的变化：

1. **BCD 钟不再可用**：旧数据里 `encoding: bcd`（或老到没有 `encoding` 字段）的钟会**跳过加载**，
   启动日志有一条 WARN，`/rtime status` 会列出它们。这些钟的方块布局无法当作讲台钟复用，
   请用新命令重建（`/rtime create <名字>` 或 `manual` + `place`），然后从 `data/devices.yml` 里删掉旧条目。
   讲台钟（`encoding: analog`）**会自动迁移并继续工作**。
2. **命令全换了写法**（旧写法只提示、不执行）：

   | 旧 | 新 |
   |---|---|
   | `/rtime` | `/rtime`（现在同时列出所有钟） |
   | `/rtime info` / `/rtime list` | `/rtime` |
   | `/rtime info <设备>` | `/rtime <钟名>` |
   | `/rtime create <名字> <bcd\|analog> [second\|minute]` | `/rtime create <名字> [minute]`（讲台是唯一形式） |
   | `/rtime create … manual` | `/rtime create <名字> manual`（不变） |
   | `/rtime demo analog` | `/rtime create demo`（`demo` 不再特殊） |
   | `/rtime place <设备> <槽位>` / `set` | `/rtime place <钟名> <槽位>` |
   | `/rtime on\|off <设备>` | `/rtime on\|off <钟名>` |
   | `/rtime remove <设备>` | `/rtime remove <钟名>`（仍需先 `off`） |
   | `/rtime device <子命令>` | 直接写动词 |
   | `/rtime help all` | `/rtime help`（一页列全部） |

   设备名现在是**唯一**的：如果你有同名钟（只可能来自旧数据），先用 `/rtime` 看清并在 `devices.yml` 里改名。
3. **默认按秒**：不带 `minute` 的 `create` 会建 6 个讲台。想省空间就写 `minute`。
4. **`off` 不再拆方块**：关机只是取走书（比较器读数 0），讲台留在原地。要拆用 `remove`。
5. **`%realtime_bcd%` / `%realtime_bcd_bits%` 已删除**：用到它们的地方请改用 `%realtime_time%` 等（完整列表见 usage）。
6. **建议重新生成 `messages.yml`**：旧文件里的旧键（`command.device.…`）不会报错也不会生效，
   新版文案用的是新键。备份后删掉该文件再 `/rtime reload` 即可重新生成，只保留你自定义的 `prefix`。

## [0.5.0]

### 新增

- **一条命令建钟**：`/rtime create <名字> [bcd|analog] [second|minute]` 以玩家准星（或脚下）的方块为原点、
  朝向为轴线，自动排好所有源并放置展示方块（BCD：每槽正上方一盏灯；analog：每位一排讲台/比较器/红石线/灯），
  建完即启用。`/rtime demo <bcd|analog>` 是同义词（名字 `demo-<编码>`、默认按秒）。显式坐标形式保留
  （`/rtime create clock bcd second world 100 70 0 x+`），末尾可用 `nodisplay` 关掉展示方块。
- **逐位自由摆放**：`/rtime create <名字> bcd manual` 建一台**未启用、无展示方块**的钟，所有槽位处于「未放置」：
  不写世界、不参与坐标冲突。用 `/rtime place <设备> <槽位>` 按**任意顺序、任意坐标**定位（不给坐标时用准星位置），
  全部就位后 `/rtime on`。用于"红石机械里已经有别的方块占位、等距布局放不下"的场景。BCD 与 analog 完全一致
  （analog 摆出来的是讲台 + 插件生成的书，页码 = 数字）。
- **设备名寻址**：`info` / `on` / `off` / `remove` / `place` 都可以写设备名，同名冲突时提示改用 ID。
- **Tab 补全**：子命令、设备名与 ID、编码（`bcd`/`analog`）、分辨率（`minute`/`second`）、`manual`/`nodisplay`、
  槽位号、布局轴。
- **`/rtime help [create|place|cleanup|all]`**：默认只列 5 条日常命令，`all` 展开进阶项；`/rtime cleanup`
  不带参数即可查看队列。

### 变更

- **命令面收敛为 5 条日常命令**：`/rtime`、`/rtime create`、`/rtime info [设备]`、`/rtime on|off <设备>`、
  `/rtime remove <设备>`；`place` / `status` / `cleanup` / `reload` 收进 `/rtime help all`。`/rtime info` 无参数时
  同时列出所有设备（`list` 保留为独立命令）。**旧的 `/rtime device <子命令>` 仍然可用**，只是不再出现在帮助与补全里。
- **红石输出模块默认开启**（`modules/redstone.yml` → `enabled: true`）。没有设备时零开销；关闭后插件只读
  （`/rtime`、`/rtime info`、占位符仍可用）。
- `limits.allowed-areas` 为空视为**合法配置**（允许全图放置），启动日志以 `info` 说明一次，不再提示为警告。
- `/rtime create` **默认启用并放置展示方块**（此前创建为禁用、不放任何装饰方块）。想保持"自己接线"用 `nodisplay`，
  想先建后摆用 `manual`。
- 启动与每次 `/rtime reload` 各输出一行状态：红石模块是否开启、`allowed-areas` 是"全图"还是具体区域。
- 持久化 schema **v6**：每个输出新增 `unplaced` 标记（`manual` 建钟用）。v1–v5 自动迁移，旧槽位视为已放置。

### 修复

- **红石模块被关掉时给出明确提示**：以前 `/rtime create` 会成功返回但世界里什么都不出现，
  看起来像插件坏了。现在 `/rtime info` 显示 `红石输出模块：true/false`，建钟/改槽位/开机时若模块关闭会额外提示一行
  并说明怎么开。
- `place` 移动槽位后，若设备带展示方块，会提示「灯/比较器不会跟着移动」（展示方块属于默认布局），
  并建议手工接线或改用 `manual`。此前移动 analog 槽位会留下一个没人能解释的比较器/灯。

### 工程

- 迭代流程标准化：[`docs/development/workflow.md`](docs/development/workflow.md)（选任务 → 任务契约 → 分支命名 →
  本地门禁 → PR 四段式 → CI → squash 合并 → 父仓库 bump → 发版 → DoD / 证据状态）与
  [`tasks/TEMPLATE.md`](tasks/TEMPLATE.md) 任务契约模板；`AGENTS.md`、`tasks/README.md`、README 索引同步指向。
- Hangar / Modrinth 发布就绪：`scripts/distribution-check.sh`（离线校验 `plugin.yml`、工作流接线、Modrinth payload；
  `--remote` 追加公共 API 校验、`--check-tokens` 校验令牌，已并入 `verify.sh`）、
  [`docs/release/distribution.md`](docs/release/distribution.md)（项目创建、最小权限令牌、演练、排错、安全约束）。
- Release 工作流支持 `workflow_dispatch`（`ref` / `version` / `dry_run`）：完整跑版本解析、构建、jar 检查与分布预检
  而不创建 Release、不上传；演练走独立的 `release-dry-run` 环境，`release` 环境仍只允许 `v*` tag；
  Modrinth payload 的 loaders 补上 `folia`。
- `scripts/platform-audit.sh`：发版后核对 Hangar / Modrinth 项目页与本仓库文案（含每个 Hangar 版本的频道、`26.3`、sha256）。
- `scripts/hangar-page.sh`：把 `docs/operations/platform-listings.md` 的长描述推送到 Hangar 主页；发版工作流在 Hangar
  发布后自动同步（失败不影响发版）。
- smoke 脚本（`smoke-server.sh` / `smoke-device-cleanup.sh`）改用扁平命令，CI 覆盖的就是文档教的命令。

### 安装与升级须知（0.5.0）

**升级只需替换 jar 并重启**；`data/devices.yml` 会自动从 schema v5 迁移到 **v6**（旧设备、旧槽位坐标、清理队列
全部保留，已有槽位视为"已放置"，行为不变）。

三处**行为变化**需要你知道：

1. **`/rtime create` 现在默认启用并放置展示方块**（0.4.0 及以前是"创建为禁用、不放任何装饰方块"）。已有设备不受影响；
   想保持自己接线用 `nodisplay`，想先建后摆用 `manual`。
2. **红石模块默认开启**：只影响**全新安装**（已有的 `modules/redstone.yml` 不会被覆盖）。如果不希望插件碰世界，
   把它改成 `enabled: false` 再 `/rtime reload`。
3. **命令改成 5 条日常命令**（`create` / `info` / `on` / `off` / `remove`，进阶收进 `help all`）。
   旧的 `/rtime device <子命令>` **仍然可用**，现有脚本不用改；只是帮助和补全里不再出现。

Hangar 已有 `0.4.0`；本版发布后会自动上传 `0.5.0`（Release 频道）。Modrinth 项目仍在审核中，通过后同样自动上传。

## [0.4.0]

### 新增

- `/rtime cleanup dismiss <job-uuid>`（`realtime.device.retire`）：丢弃一个只剩 `需人工处理` 的清理任务，
  相关方块保持原样。用于"这些方块本来就不该清"的场景（典型：`device demo` 建在草地上，支撑位是原始地形），
  以前只能手改 `data/devices.yml`。仍有 `待处理` 项时会拒绝。
- `/rtime demo` 现在会单独提示"建示例前请确认该区域是空地"（独立消息键 `command.device.demo.hint`，老服的
  `messages.yml` 缺这个键时会自动使用内置文案），减少地形占位导致的非法方块。
- 新增面向使用者的 [usage guide](docs/usage.md)：安装、命令与权限、两种编码的接线、教学示例、清理队列、
  诊断、占位符与 FAQ；README、需求文档与实现说明改为引用它，去掉重复的命令表。

### 安装与升级须知（0.4.0）

- **无强制操作**：直接替换 jar 重启即可；`data/devices.yml` 仍是 schema **v5**，配置与数据结构均无变化。
- **新增可选命令** `/rtime device cleanup dismiss <job-uuid>`（`realtime.device.retire`）：当清理任务只剩
  `需人工处理`、而那些方块本来就不该由插件清理（地形、玩家建筑）时，用它确认并丢弃任务。以前只能手改
  `data/devices.yml`（文档禁止）。
- **会看到一条新提示**：`device demo` 之后多输出一行"建示例前请确认该区域是空地"。这是独立消息键
  `command.device.demo.hint`，不想保留就把它从 `messages.yml` 删掉（缺失时会退回内置文案，如需彻底隐藏请设成空字符串）。
- **命令与用法以 [usage guide](docs/usage.md) 为准**：README 与需求文档里的重复命令表已移除，历史文档
  （`docs/operations/*0.1.0*`）标注为历史快照。

## [0.3.0]

### 变更（命令面收敛）

命令从「三层 + 18 条路径」收敛为**一条命令一台钟**，`/rtime help` 只列 5 条日常用法：

| 日常 | 命令 |
|---|---|
| 时间 | `/rtime` |
| 建钟 | `/rtime create <名字> [bcd\|analog] [second\|minute]` |
| 看状态/列表 | `/rtime info [设备]` |
| 开关 | `/rtime on\|off <设备>` |
| 拆除 | `/rtime remove <设备>` |

进阶项（`/rtime help all`）：`place`（逐位摆源）、`status`（诊断）、`cleanup`（清理队列）、`reload`。
`list` 保留为独立命令；`device <子命令>` 作为兼容别名继续可用，但不再出现在帮助与补全里。

### 新增

- **一条命令建钟**：`/rtime create <名字> [bcd|analog] [second|minute]` 直接以玩家位置与朝向布局，
  并自动放置展示方块（灯 / 讲台+比较器+红石线），建完即启用。`/rtime demo` 成为同义词（名字 `demo-<编码>`、默认按秒）。
  显式坐标形式保留，并同样会放展示方块（`nodisplay` 关闭）。
- **逐位精确放置**：`/rtime place <设备> <槽位> [x y z]`，不给坐标就用准星所指（或脚下）的方块；
  `manual` 模式建出未启用的空钟，配合 `place` 逐个定位，用于等距布局被其它方块占位的场景。`set` 保留为别名。
- **设备名寻址**：`info` / `on` / `off` / `remove` / `place` 都可以写设备名，同名冲突时提示改用 ID。
- **Tab 补全补齐**：子命令、设备名与 ID、编码、分辨率、`nodisplay`/`manual`、槽位号、轴。
- **`/rtime help [create|place|cleanup|all]`**：默认只列 5 条日常命令，`all` 展开进阶项；`plugin.yml` 的 usage 同步为多行。

### 新增

- **`manual` 建钟 = 逐位自由摆放**：所有槽位以「未放置」创建（不写世界、不参与坐标冲突），
  `/rtime place <设备> <槽位>` 按任意顺序、任意坐标定位，全部就位后才能 `/rtime on`（否则提示还差几个）。
  `info` 会把未放置的槽位标成「未放置」。BCD 与 analog 完全一致（analog 摆出来的是讲台 + 插件书）。
  持久化 schema **v6**（每个输出多一个 `unplaced` 标记，v1–v5 自动迁移，旧槽位视为已放置）。

### 变更

- `place` 移动槽位后若设备带展示方块，会提示「灯/比较器不会跟着移动」，建议手工接线或用 `manual`。
- **红石输出模块默认开启**（`modules/redstone.yml` → `enabled: true`）。全新安装不再出现"命令成功但世界里没有方块"的
  默认状态；没有设备时该模块零开销。已有服务器的 `modules/redstone.yml` 不会被覆盖，行为不变。
- `limits.allowed-areas` 为空视为**合法配置**（允许全图放置），启动日志以 `info` 说明一次，不再当作警告。
- `/rtime create` 现在**默认启用**并放置展示方块（此前创建为禁用、不放任何装饰方块）。已有设备不受影响；
  想保持"自己接线"的用法加 `nodisplay`，想先建后摆用 `manual`。
- 启动与 `/rtime reload` 时各输出一行模块状态：红石模块是否开启、`allowed-areas` 是"全图"还是具体区域。

### 修复

- `place` 移动槽位后，如果设备带展示方块，会额外提示「灯/比较器不会跟着移动」，并给出手工接线或 `manual` 的建议
  （此前移动 analog 槽位会留下一个没人能解释的比较器/灯）。

- `device cleanup list` 现在把 demo 展示方块也计入 `待处理`/`需人工处理`，`device cleanup retry` 也会把
  `NEEDS_ATTENTION` 的展示方块重新排队 —— 之前只看槽位，导致 demo 设备退役后队列显示"需人工处理：1"，但实际还有
  多个展示方块卡着，且 retry 无法让任务完成。
- 周期扫描里 demo 展示方块的下标改为按存储列表计算（之前用了过滤后的下标），修掉"队列卡在 `待处理：1` 且永远不动"
  的问题 —— 只影响退役中的 demo 设备，普通 BCD/analog 设备不涉及。

### 安装与升级须知（0.3.0）

- **谁受影响**：只有**在 0.2.0 上用 `device demo` 建过教学示例**的服务器。普通 `device create` 建的 BCD/analog 设备
  的清理任务没有 `display:` 列表，不受这两个缺陷影响。
- **症状**（升级前）：退役 demo 设备后 `device cleanup list` 的 `需人工处理` 数字偏小（少算了灯/比较器/红石线），
  对任务执行 `cleanup retry` 也无法让它消失；或者数字正确但队列卡在 `待处理：1` 一直不动。
- **升级后怎么办**：把 0.3.0 的 jar 换上并重启即可 —— 卡住的清理任务会在区块加载时按正确路径完成；若仍有
  `需人工处理`，说明对应位置被非插件方块占着（例如 demo 建在树林里，树干/树叶占位），清掉那几格后再执行一次
  `/rtime device cleanup retry <job-uuid>` 即可。
- 提醒：`device demo` 只填空位，建示例前先把场地清空，否则槽位/灯位会被地形占住并报 `NEEDS_ATTENTION`。
- 本版**没有**配置或数据结构变更：`data/devices.yml` 仍是 schema **v5**，0.2.0 的存储可以直接用。

## [0.2.0]

### 新增

- **analog（讲台）编码**：一个数字 = 一个槽位。槽位是插件放置的讲台，里面放着插件生成的 15 页书，页码 = 数字；Paper 的
  `floor(page / (pageCount - 1) * 14) + 1` 在 15 页时化简为 `page + 1`，所以比较器读到的是**强度 1–10**，`HHmmss` 从
  24 条线降到 **6 条**。关闭设备会把槽位清空（先清书再拆讲台，避免掉落），且只操作"书仍属于该设备"的讲台，别人的书/方块只
  报 `NEEDS_ATTENTION`。`device create ... [stride] [bcd|analog]`，设备与清理任务持久化 `encoding`（schema v4，旧数据按
  `bcd` 迁移），`device status` 增加讲台放置/书页安装计数。
- **游戏内建设备**：`/rtime device create <名称> <minute|second> <世界> <x> <y> <z> <轴> [间距] [bcd|analog]`、
  `/rtime device set <uuid> <槽位> <x> <y> <z>`、`/rtime device demo <bcd|analog> <世界> <x> <y> <z> <轴>`，配合
  `limits`（`allowed-areas` / `max-devices` / `edit-cooldown-seconds`）与审计日志。
- **教学示例 `device demo`**：一条命令就地生成完整可读时钟并**立即启用**（analog：每位讲台 + 比较器/红石线/灯一行；BCD：
  每个槽位正上方一盏灯），让新人不用先学接线就能看懂两种编码。展示方块属于该设备（schema **v5**，设备 `demo:` / 清理任务
  `display:`），`disable` 拆、`enable` 重搭、`remove` 连展示一起清，只拆类型仍匹配的方块。
- **权限拆分**：`realtime.device.view`（默认 true）、`realtime.device.toggle` / `realtime.device.edit` /
  `realtime.device.retire`（默认 op）；`realtime.admin` 仍是父节点，包含以上全部 + `reload`。
- **默认布局间隔 + 分组**：新建设备 `stride` 默认 2（相邻槽位之间 1 格空气，避免信号互相干扰），BCD 每 4 位一组、数字之间
  再多 1 格空隙，方便目视区分。`minute` 设备占 34 格、`second` 占 52 格；**已存设备坐标不变**，显式 `[stride]` 仍可覆盖
  组内间距。

### 变更（命令面收敛）

命令从「三层 + 18 条路径」收敛为**一条命令一台钟**，`/rtime help` 只列 5 条日常用法：

| 日常 | 命令 |
|---|---|
| 时间 | `/rtime` |
| 建钟 | `/rtime create <名字> [bcd\|analog] [second\|minute]` |
| 看状态/列表 | `/rtime info [设备]` |
| 开关 | `/rtime on\|off <设备>` |
| 拆除 | `/rtime remove <设备>` |

进阶项（`/rtime help all`）：`place`（逐位摆源）、`status`（诊断）、`cleanup`（清理队列）、`reload`。
`list` 保留为独立命令；`device <子命令>` 作为兼容别名继续可用，但不再出现在帮助与补全里。

### 新增

- **一条命令建钟**：`/rtime create <名字> [bcd|analog] [second|minute]` 直接以玩家位置与朝向布局，
  并自动放置展示方块（灯 / 讲台+比较器+红石线），建完即启用。`/rtime demo` 成为同义词（名字 `demo-<编码>`、默认按秒）。
  显式坐标形式保留，并同样会放展示方块（`nodisplay` 关闭）。
- **逐位精确放置**：`/rtime place <设备> <槽位> [x y z]`，不给坐标就用准星所指（或脚下）的方块；
  `manual` 模式建出未启用的空钟，配合 `place` 逐个定位，用于等距布局被其它方块占位的场景。`set` 保留为别名。
- **设备名寻址**：`info` / `on` / `off` / `remove` / `place` 都可以写设备名，同名冲突时提示改用 ID。
- **Tab 补全补齐**：子命令、设备名与 ID、编码、分辨率、`nodisplay`/`manual`、槽位号、轴。
- **`/rtime help [create|place|cleanup|all]`**：默认只列 5 条日常命令，`all` 展开进阶项；`plugin.yml` 的 usage 同步为多行。

### 新增

- **`manual` 建钟 = 逐位自由摆放**：所有槽位以「未放置」创建（不写世界、不参与坐标冲突），
  `/rtime place <设备> <槽位>` 按任意顺序、任意坐标定位，全部就位后才能 `/rtime on`（否则提示还差几个）。
  `info` 会把未放置的槽位标成「未放置」。BCD 与 analog 完全一致（analog 摆出来的是讲台 + 插件书）。
  持久化 schema **v6**（每个输出多一个 `unplaced` 标记，v1–v5 自动迁移，旧槽位视为已放置）。

### 变更

- `place` 移动槽位后若设备带展示方块，会提示「灯/比较器不会跟着移动」，建议手工接线或用 `manual`。
- **红石输出模块默认开启**（`modules/redstone.yml` → `enabled: true`）。全新安装不再出现"命令成功但世界里没有方块"的
  默认状态；没有设备时该模块零开销。已有服务器的 `modules/redstone.yml` 不会被覆盖，行为不变。
- `limits.allowed-areas` 为空视为**合法配置**（允许全图放置），启动日志以 `info` 说明一次，不再当作警告。
- `/rtime create` 现在**默认启用**并放置展示方块（此前创建为禁用、不放任何装饰方块）。已有设备不受影响；
  想保持"自己接线"的用法加 `nodisplay`，想先建后摆用 `manual`。
- 启动与 `/rtime reload` 时各输出一行模块状态：红石模块是否开启、`allowed-areas` 是"全图"还是具体区域。

### 修复

- `place` 移动槽位后，如果设备带展示方块，会额外提示「灯/比较器不会跟着移动」，并给出手工接线或 `manual` 的建议
  （此前移动 analog 槽位会留下一个没人能解释的比较器/灯）。

- `device set` 现在要求设备处于**禁用**状态（补全也只推荐已禁用设备）：之前允许对启用中设备改槽位，而设备只写"当前槽位表"，
  旧槽位会留下一个永久通电的红石块（或一个讲台）。
- analog 设备 `disable` 现在把槽位整体清空（而不是只移走书留下空讲台），与 BCD "归 air" 一致，也让"改槽位不留残留"成立。
- 退役 analog 设备时，`disable` 留下的空白讲台现在也会被清理（先清空库存再拆方块，书不掉落），不再需要人工手拆 6 个讲台。

### 变更（命令面收敛）

命令从「三层 + 18 条路径」收敛为**一条命令一台钟**，`/rtime help` 只列 5 条日常用法：

| 日常 | 命令 |
|---|---|
| 时间 | `/rtime` |
| 建钟 | `/rtime create <名字> [bcd\|analog] [second\|minute]` |
| 看状态/列表 | `/rtime info [设备]` |
| 开关 | `/rtime on\|off <设备>` |
| 拆除 | `/rtime remove <设备>` |

进阶项（`/rtime help all`）：`place`（逐位摆源）、`status`（诊断）、`cleanup`（清理队列）、`reload`。
`list` 保留为独立命令；`device <子命令>` 作为兼容别名继续可用，但不再出现在帮助与补全里。

### 新增

- **一条命令建钟**：`/rtime create <名字> [bcd|analog] [second|minute]` 直接以玩家位置与朝向布局，
  并自动放置展示方块（灯 / 讲台+比较器+红石线），建完即启用。`/rtime demo` 成为同义词（名字 `demo-<编码>`、默认按秒）。
  显式坐标形式保留，并同样会放展示方块（`nodisplay` 关闭）。
- **逐位精确放置**：`/rtime place <设备> <槽位> [x y z]`，不给坐标就用准星所指（或脚下）的方块；
  `manual` 模式建出未启用的空钟，配合 `place` 逐个定位，用于等距布局被其它方块占位的场景。`set` 保留为别名。
- **设备名寻址**：`info` / `on` / `off` / `remove` / `place` 都可以写设备名，同名冲突时提示改用 ID。
- **Tab 补全补齐**：子命令、设备名与 ID、编码、分辨率、`nodisplay`/`manual`、槽位号、轴。
- **`/rtime help [create|place|cleanup|all]`**：默认只列 5 条日常命令，`all` 展开进阶项；`plugin.yml` 的 usage 同步为多行。

### 新增

- **`manual` 建钟 = 逐位自由摆放**：所有槽位以「未放置」创建（不写世界、不参与坐标冲突），
  `/rtime place <设备> <槽位>` 按任意顺序、任意坐标定位，全部就位后才能 `/rtime on`（否则提示还差几个）。
  `info` 会把未放置的槽位标成「未放置」。BCD 与 analog 完全一致（analog 摆出来的是讲台 + 插件书）。
  持久化 schema **v6**（每个输出多一个 `unplaced` 标记，v1–v5 自动迁移，旧槽位视为已放置）。

### 变更

- `place` 移动槽位后若设备带展示方块，会提示「灯/比较器不会跟着移动」，建议手工接线或用 `manual`。
- **红石输出模块默认开启**（`modules/redstone.yml` → `enabled: true`）。全新安装不再出现"命令成功但世界里没有方块"的
  默认状态；没有设备时该模块零开销。已有服务器的 `modules/redstone.yml` 不会被覆盖，行为不变。
- `limits.allowed-areas` 为空视为**合法配置**（允许全图放置），启动日志以 `info` 说明一次，不再当作警告。
- `/rtime create` 现在**默认启用**并放置展示方块（此前创建为禁用、不放任何装饰方块）。已有设备不受影响；
  想保持"自己接线"的用法加 `nodisplay`，想先建后摆用 `manual`。
- 启动与 `/rtime reload` 时各输出一行模块状态：红石模块是否开启、`allowed-areas` 是"全图"还是具体区域。

### 修复

- `place` 移动槽位后，如果设备带展示方块，会额外提示「灯/比较器不会跟着移动」，并给出手工接线或 `manual` 的建议
  （此前移动 analog 槽位会留下一个没人能解释的比较器/灯）。

- **红石模块未启用时给出明确提示**：`modules/redstone.yml` 被手动关掉时，`/rtime create` 会成功返回但世界里什么都不出现
  （槽位不写、展示方块不放置），
  看起来像插件坏了。现在 `/rtime info` 会显示 `红石输出模块：true/false`，
  建钟/改槽位/开机时若模块关闭会额外提示一行并说明怎么开。

### 工程

- Hangar 项目主页（长描述）改由 [`scripts/hangar-page.sh`](scripts/hangar-page.sh) 从
  `docs/operations/platform-listings.md` 推送（`PATCH /api/v1/pages/editmain/{project}`，需 `edit_page`）；
  发布工作流在 Hangar 发布后自动同步，失败不影响发版。分类与许可证没有 API，仍是网页操作。
- 新增 [`scripts/platform-audit.sh`](scripts/platform-audit.sh)：发版后核对 Hangar / Modrinth 项目页是否与本仓库文案一致
  （名称、分类、许可证、简介/长描述、链接、平台与游戏版本、loader，以及每个 Hangar 版本的频道、`26.3` 与 **sha256**）。
  Hangar 无需凭据；Modrinth 需要 `READ_PROJECT`，读不到时如实报「无法核对」而不是假装通过。

- `./scripts/verify.sh` 增加 CRLF 门禁，并新增 `.gitattributes`（`* text=auto eol=lf`，仅 Windows 启动器保留 CRLF），治掉
  Windows 上"整文件显示已修改"的假 diff。
- Paper/Folia runtime smoke 加固：块探针改用 `run list` 并逐位置重试，关键判定改为**按持久化清理队列**（Folia 对 region
  命令的 RCON 应答会丢包/报未加载，之前因此偶发失败）。

### 安装与升级须知（0.2.0）

- **环境要求不变**：Java 25 + Paper 或 Folia **26.3** 及以上（`api-version: 26.3`）。
- **直接从 0.1.0 覆盖升级**：把 `RealTime-0.2.0.jar` 放进 `plugins/` 替换旧 jar 后重启。
  `data/devices.yml` 会从 schema v3 自动迁移到 **v5**，迁移前自动备份到 `backups/devices.yml.bak`。
- **已有设备坐标不会移动**：新的默认布局（间隔 + 分组）只影响之后用 `device create` 新建的设备。
- **行为变化（请注意）**：
  - `device set`（移动槽位）现在要求设备处于**禁用**状态：`device disable` → `device set` → `device enable`。
    之前允许对启用中设备改槽位，会在世界里留下一个永久通电的红石块/讲台。
  - `analog` 设备 `disable` 现在会**清空槽位**（先移走书再拆讲台），不再留下空讲台；`enable` 会重新放回。
  - 新建 BCD 设备默认 **每格间隔 1 空气、每 4 位一组**（`minute` 占 34 格、`second` 占 52 格）。墙不够宽可以显式传
    间距（`... x+ 1`），或用 `device set` 微调。
- **权限**：新增 `realtime.device.view`（默认所有人）/ `toggle` / `edit` / `retire`（默认 op），
  `realtime.admin` 仍是父节点。**只给过 OP 的服无需改动**；若曾把 `realtime.admin` 发给非 OP，建议换成更细的节点。
- **新命令**：`device create ... [间距] [bcd|analog]`、`device set`、`device demo <bcd|analog> ...`。
  `device demo` 一条命令生成完整可看的时钟（含灯/比较器/红石线），适合教学与自测，`device remove` 可整体清除。
- **已知限制**：analog 的讲台是方块实体，比较器读数需要该区块处于 entity-ticking（有人在附近）；无人时到达现场会补齐。
  玩家可以打开讲台翻页，插件每 30 秒的全量复查会把页码写回。
- Hangar / Modrinth 仍未接入（未配置 `HANGAR_PROJECT_ID` / `MODRINTH_PROJECT_ID`），本次仍只发 GitHub Release。

## [0.1.0]

- Establish the independent Kotlin/JDK 25 Gradle project and Agent Native development workflow.
- Add the Clock-backed timezone-aware core service and deterministic time tests.
- Add the `/rtime` command, modular configuration, validation, and safe reload behavior.
- Add Paper/Folia scheduler adapters with explicit global, region, and entity task ownership and plugin-disable cancellation.
- Add the HHmm/HHmmss BCD encoder, validated redstone device model with `minute` (16 outputs) and `second` (24 outputs) resolution, schema-versioned YAML persistence, and region-safe redstone output.
- Add optional PlaceholderAPI integration with timezone-aware date/time, epoch, BCD, and device placeholders.
- Add device list/info/enable/disable/status commands and aggregate output diagnostics.
- Add schema-v2 deferred cleanup jobs and crash-safe retirement persistence; active-device removal and all cleanup coordinates are atomically persisted.
- Add Paper/Folia region-owned cleanup with startup/world/chunk-load retry, no forced chunk loading, redstone-block removal, and durable `NEEDS_ATTENTION` states for slots that hold anything else.
- Add cleanup queue inspection and admin retry commands, plus admin-only disabled-device retirement through `/rtime device remove <uuid>`.
- Add second-resolution devices: 24 BCD outputs (HHmmss) refreshed every second, schema v3 with `resolution: minute|second`, and automatic migration of earlier device stores.
- Output slots are now real power sources (`REDSTONE_BLOCK` / air) instead of forced `REDSTONE_WIRE` power, so connected redstone actually switches; the pre-release `output-power` key is ignored and `device enable|disable` keeps the device resolution.
- Detect frame changes every tick (≤50 ms) instead of on a 1 Hz task, dispatch only the slots whose state changed, group them per chunk (two region tasks instead of twenty-four per device) and re-check every slot every 30 s, so hundreds of devices stay cheap.
- Verify restart recovery, unloaded-chunk deferral, chunk-load retry, non-wire preservation, operator retry, and full retirement on both Paper and Folia.
- Add protected tag-based release automation, reproducible shaded JAR packaging, and SHA-256 checksums.

### 安装与升级须知（0.1.0 首个公开版本）

- **环境要求**：Java 25 + Paper 或 Folia **26.3** 及以上（插件声明 `api-version: 26.3`，低于此版本请勿安装）。
- **首次安装**：把 `RealTime-0.1.0.jar` 放进 `plugins/` 后启动，会自动生成 `plugins/RealTime/`
  （`config.yml`、`messages.yml`、`modules/command.yml`、`modules/redstone.yml`、`data/devices.yml`）。
- **红石模块默认关闭**（`modules/redstone.yml: enabled: false`）：确认测试区无误后再改成 `true`。
- **输出槽位必须是空位或红石方块**：设备里配置的每个坐标由插件放/撤 `redstone_block` 表示 1/0；
  槽位里若有其他方块，插件只告警、**不会覆盖**，需要先清空。
- **从开发快照升级**：`data/devices.yml` 会自动迁移到 schema 3（原文件备份到 `backups/devices.yml.bak`）；
  旧的 `output-power` 键会被忽略（输出固定满强度 15）。
- 设备/清理数据结构请勿手工编辑，用 `/rtime device ...` 命令操作。
