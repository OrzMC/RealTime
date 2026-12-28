package cn.orzmc.realtime.paper.config

import org.bukkit.configuration.InvalidConfigurationException
import org.bukkit.configuration.file.YamlConfiguration
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.IllformedLocaleException
import java.util.Locale

class RealTimeConfigurationLoader {
    fun load(dataFolder: File): RealTimeConfiguration {
        val rootFile = File(dataFolder, ROOT_CONFIG)
        val root = loadYaml(rootFile, ROOT_CONFIG)
        migrateRootConfig(root, rootFile)

        val generalEnabled = requiredBoolean(root, "general.enabled", ROOT_CONFIG)
        val timezoneName = requiredString(root, "time.timezone", ROOT_CONFIG)
        val localeName = requiredString(root, "time.locale", ROOT_CONFIG)
        val debugLogging = requiredBoolean(root, "logging.debug", ROOT_CONFIG)

        val zoneId =
            try {
                ZoneId.of(timezoneName)
            } catch (exception: DateTimeException) {
                throw ConfigurationException(
                    "$ROOT_CONFIG: invalid time.timezone '$timezoneName'",
                    exception,
                )
            }

        val locale =
            try {
                Locale.Builder().setLanguageTag(localeName.replace('_', '-')).build()
            } catch (exception: IllformedLocaleException) {
                throw ConfigurationException(
                    "$ROOT_CONFIG: invalid time.locale '$localeName'",
                    exception,
                )
            }
        if (locale.language.isBlank()) {
            throw ConfigurationException("$ROOT_CONFIG: time.locale must include a language")
        }

        // `modules/command.yml` only carries the time format now: the old `enabled`
        // switch hid the overview and nothing else, so it was removed instead of
        // pretending to turn the command module off.
        val command = loadYaml(File(dataFolder, COMMAND_CONFIG), COMMAND_CONFIG)
        val commandFormat = requiredString(command, "format", COMMAND_CONFIG)
        try {
            DateTimeFormatter.ofPattern(commandFormat, locale)
        } catch (exception: IllegalArgumentException) {
            throw ConfigurationException(
                "$COMMAND_CONFIG: invalid format pattern '$commandFormat'",
                exception,
            )
        }

        val messagesYaml = loadYaml(File(dataFolder, MESSAGES_CONFIG), MESSAGES_CONFIG)
        val configured =
            REQUIRED_MESSAGES.associateWith { key ->
                requiredString(messagesYaml, key, MESSAGES_CONFIG)
            } +
                OPTIONAL_MESSAGES.mapValues { (key, fallback) ->
                    if (messagesYaml.contains(key)) requiredString(messagesYaml, key, MESSAGES_CONFIG) else fallback
                }
        val (messages, migratedMessages) = migrateMessageShapes(configured)

        return RealTimeConfiguration(
            generalEnabled = generalEnabled,
            zoneId = zoneId,
            locale = locale,
            debugLogging = debugLogging,
            commandFormat = commandFormat,
            messages = messages,
            migratedMessages = migratedMessages,
        )
    }

    /**
     * Replaces templates whose *shape* no longer matches the code with the built-in
     * default.
     *
     * Message files are never overwritten (an operator may have customised them), so an
     * install upgraded from 0.9.0 would otherwise keep templates the new code cannot
     * fill: a `command.usage` without `{usage}`, help lines without `{usage}`, or a
     * `command.device.hint` that still contains `{name}`/`{actions}`. Only those keys
     * are replaced — a customised template that already has the right placeholders is
     * kept as it is.
     */
    private fun migrateMessageShapes(messages: Map<String, String>): Pair<Map<String, String>, List<String>> {
        val migrated = mutableListOf<String>()
        val result = messages.toMutableMap()

        fun replaceWhen(
            key: String,
            needsReplacing: (String) -> Boolean,
        ) {
            val current = result[key] ?: return
            val fallback = OPTIONAL_MESSAGES[key] ?: return
            if (!needsReplacing(current)) return
            result[key] = fallback
            migrated += key
        }

        REQUIRED_PLACEHOLDERS.forEach { (key, placeholder) ->
            replaceWhen(key) { !it.contains(placeholder) }
        }
        OBSOLETE_PLACEHOLDERS.forEach { (key, placeholders) ->
            replaceWhen(key) { template -> placeholders.any { template.contains(it) } }
        }
        return result to migrated.sorted()
    }

    private fun migrateRootConfig(
        root: YamlConfiguration,
        file: File,
    ) {
        val version = root.get("config-version")
        if (version == null) {
            val backup = File(file.parentFile, "backups/config.yml.v0.bak")
            if (!backup.exists()) {
                backup.parentFile?.mkdirs()
                try {
                    file.copyTo(backup)
                } catch (exception: IOException) {
                    throw ConfigurationException("Unable to back up legacy $ROOT_CONFIG", exception)
                }
            }

            if (!root.contains("general.enabled")) root.set("general.enabled", true)
            if (!root.contains("time.timezone")) root.set("time.timezone", "Asia/Shanghai")
            if (!root.contains("time.locale")) root.set("time.locale", "zh_CN")
            if (!root.contains("logging.debug")) root.set("logging.debug", false)
            root.set("config-version", SUPPORTED_CONFIG_VERSION)
            try {
                root.save(file)
            } catch (exception: IOException) {
                throw ConfigurationException("Unable to migrate legacy $ROOT_CONFIG", exception)
            }
            return
        }

        if (version !is Int || version != SUPPORTED_CONFIG_VERSION) {
            throw ConfigurationException(
                "$ROOT_CONFIG: config-version must be $SUPPORTED_CONFIG_VERSION",
            )
        }
    }

    private fun loadYaml(
        file: File,
        relativePath: String,
    ): YamlConfiguration {
        if (!file.isFile) {
            throw ConfigurationException("$relativePath is missing")
        }

        val yaml = YamlConfiguration()
        try {
            yaml.load(file)
        } catch (exception: IOException) {
            throw ConfigurationException("Unable to read $relativePath", exception)
        } catch (exception: InvalidConfigurationException) {
            throw ConfigurationException("Unable to parse $relativePath: ${exception.message}", exception)
        }
        return yaml
    }

    private fun requiredString(
        yaml: YamlConfiguration,
        path: String,
        file: String,
    ): String {
        val value = yaml.get(path)
        if (value !is String || value.isBlank()) {
            throw ConfigurationException("$file: '$path' must be a non-empty string")
        }
        return value.trim()
    }

    private fun requiredBoolean(
        yaml: YamlConfiguration,
        path: String,
        file: String,
    ): Boolean {
        val value = yaml.get(path)
        if (value !is Boolean) {
            throw ConfigurationException("$file: '$path' must be true or false")
        }
        return value
    }

    companion object {
        const val ROOT_CONFIG = "config.yml"
        const val COMMAND_CONFIG = "modules/command.yml"
        const val MESSAGES_CONFIG = "messages.yml"
        const val SUPPORTED_CONFIG_VERSION = 1

        val REQUIRED_MESSAGES =
            listOf(
                "prefix",
                "command.now",
                "command.info.header",
                "command.info.version",
                "command.info.timezone",
                "command.info.locale",
                "command.reload.success",
                "command.reload.failure",
                "command.no-permission",
                "command.disabled",
            )

        private val OPTIONAL_MESSAGES =
            mapOf(
                "command.info.redstone-enabled" to "{prefix}&7红石输出模块：&f{enabled}",
                "command.usage" to "{prefix}&f用法：&e{usage}",
                "command.syntax.time" to "/rtime",
                "command.syntax.device" to "/rtime <钟名>",
                "command.syntax.create" to
                    "/rtime create <名字> [second|minute] [manual] [nodisplay] [at x y z] [facing north|south|east|west]",
                "command.syntax.board" to
                    "/rtime board [名字] [second|minute] [at x y z] [facing north|south|east|west]",
                "command.syntax.toggle" to "/rtime on|off <钟名>",
                "command.syntax.place" to "/rtime place <钟名> <槽位> [x y z]",
                "command.syntax.remove" to "/rtime remove <钟名>",
                "command.syntax.status" to "/rtime status",
                "command.syntax.cleanup" to "/rtime cleanup [retry|dismiss <任务ID>]",
                "command.syntax.update" to "/rtime update [check|download]",
                "command.syntax.help" to "/rtime help",
                "command.syntax.reload" to "/rtime reload",
                "command.overview.header" to "{prefix}&b钟（{count}）",
                "command.overview.empty" to "{prefix}&7还没有任何钟。站在要建的位置执行 &f/rtime create <名字>&7。",
                "command.overview.empty-viewer" to "{prefix}&7还没有任何钟。",
                "command.overview.item" to "{prefix}{state} &f{name} &8· &7{resolution} &8· &7{count} 个槽位{extra}",
                "command.overview.board-item" to "{prefix}{state} &f{name} &8· &7{resolution} &8· &7七段红石灯牌",
                "command.overview.unplaced" to " &8· &c{count} 个未放置",
                "command.overview.cleanup-hint" to "{prefix}&7还有 {count} 个清理任务没跑完：&f/rtime cleanup",
                "command.device.header" to "{prefix}&b钟：&f{name}",
                "command.device.state-line" to "{prefix}&7状态：{state}",
                "command.device.world" to "{prefix}&7世界：&f{world}",
                "command.device.resolution" to "{prefix}&7精度：&f{resolution}",
                "command.device.outputs" to "{prefix}&7槽位（{count}）：",
                "command.device.board" to
                    "{prefix}&7七段红石灯牌：&f{lamps} 个段位（亮=红石灯，暗=黑色混凝土；插件直驱）",
                "command.device.output" to "{prefix}&8槽 {bit}：&f{x}, {y}, {z}",
                "command.device.output-unplaced" to "{prefix}&8槽 {bit}：&7未放置（&f/rtime place {name} {bit}&7 立讲台）",
                "command.device.hint" to "{prefix}&7操作：",
                "command.device.hint-toggle" to "&f/rtime on {name}&7 · &f/rtime off {name}",
                "command.device.hint-place" to "&f/rtime place {name} <槽位>",
                "command.device.hint-remove" to "&f/rtime remove {name}",
                "command.device.hint-viewer" to
                    "{prefix}&7只能查看：改动需要 &frealtime.device.toggle&7 / &frealtime.device.edit&7 / " +
                    "&frealtime.device.retire&7 权限。",
                "command.device.state-enabled" to "&a启用",
                "command.device.state-disabled" to "&c禁用",
                "command.create.built" to
                    "{prefix}&a已建好 &f{name} &8· &7{resolution} · &7{count} 个槽位 + {display} 个展示方块 &8· {state}",
                "command.create.manual-hint" to
                    "{prefix}&7槽位都还没位置：对着目标方块执行 &f/rtime place {name} <0..{max}>&7，每摆一个会立刻立起讲台；全部摆完 &f/rtime on {name}&7。",
                "command.create.unknown-option" to
                    "{prefix}&c不认识的参数：&f{value} &7（可用：second / minute / manual / nodisplay / at <x y z> / facing <朝向>）",
                "command.create.duplicate-option" to "{prefix}&c参数重复：&f{value}",
                "command.create.duplicate-name" to "{prefix}&c已经有一台叫 &f{name}&c 的钟了，换个名字。",
                "command.create.reserved-name" to "{prefix}&c&f{name}&c 是命令关键字，换一个名字。",
                "command.create.missing-coordinates" to "{prefix}&c&fat &7后面要跟三个整数：&f/rtime create clock at 100 64 0",
                "command.create.invalid-coordinate" to "{prefix}&c坐标无效：&f{value}",
                "command.create.missing-facing" to "{prefix}&c&ffacing &7后面要跟朝向：&fnorth、south、east、west",
                "command.create.invalid-name" to
                    "{prefix}&c名字太长或含有不允许的字符（&f& § {{ }}&c 或空格），最多 {max} 个字符。",
                "command.create.invalid-facing" to "{prefix}&c朝向无效：&f{value} &7（可用：north、south、east、west）",
                "command.create.placement-required" to "{prefix}&c建钟要在游戏里执行：站到目标位置再输入命令（控制台没有朝向和世界）。",
                "command.create.limit" to "{prefix}&c钟的数量已达上限（{limit}），请先拆掉不用的。",
                "command.create.area" to "{prefix}&c坐标不在允许区域内：&f{world} {x}, {z}",
                "command.create.conflict" to "{prefix}&c这个位置已经被占用：&f{x}, {y}, {z}",
                "command.board.built" to
                    "{prefix}&a已建好七段灯牌 &f{name} &8· &7{resolution} · &7{lamps} 个段位 &8· {state}",
                "command.board.hint" to
                    "{prefix}&7默认 second（27×7、130 段，含闪烁冒号），&fminute &7为 17×7、86 段；" +
                    "数字用 3×7 点阵显示 HH:MM:SS/HH:MM（冒号每 0.5 秒闪烁），背面是一整面黑色混凝土背板（四周各外扩 1 格形成黑色边框）；" +
                    "&f/rtime off {name}&7 熄灭为黑（保留段位/背板）、&f/rtime on {name}&7 恢复、&f/rtime remove {name}&7 拆除。",
                "command.board.unknown-option" to
                    "{prefix}&c不认识的参数：&f{value} &7（可用：second / minute / at <x y z> / facing <朝向>）",
                "command.place.success" to "{prefix}&a槽 {bit} 已放到 &f{x}, {y}, {z}&a，讲台已立起。",
                "command.place.invalid-slot" to "{prefix}&c槽位号无效：&f{value}",
                "command.place.invalid-coordinates" to "{prefix}&c坐标无效：&f{value}",
                "command.place.world-mismatch" to "{prefix}&c这台钟在世界 &f{world}&c，你当前在 &f{current}&c。",
                "command.place.board" to "{prefix}&c&f{name}&c 是七段灯牌，没有讲台槽位可摆位。",
                "command.place.auto-disabled" to "{prefix}&7这台钟原来是开着的，已先关机再摆位。",
                "command.place.display-cleared" to
                    "{prefix}&7原来的展示方块（比较器/红石线/灯）已撤掉：既然在手工摆位，展示就不跟着走了。",
                "command.place.must-disable" to
                    "{prefix}&c先关机再摆位（开着的钟会一直写旧槽位）：&f/rtime off {name}",
                "command.place.index" to "{prefix}&c槽位超出范围（0–{max}）：&f{bit}",
                "command.toggle.enabled" to "{prefix}&a{name} 已开机。",
                "command.toggle.disabled" to "{prefix}&e{name} 已关机（讲台保留，输出归零）。",
                "command.toggle.incomplete" to
                    "{prefix}&c还有 {count} 个槽位没有位置：用 &f/rtime place {name} <槽位>&7 摆好，再 &f/rtime on {name}&7。",
                "command.remove.success" to "{prefix}&a{name} 已拆除，清理任务入队：&f{job}",
                "command.remove.success-auto" to
                    "{prefix}&a{name} 原来是开着的，已先关机再拆除；清理任务入队：&f{job}",
                "command.remove.must-disable" to "{prefix}&c先关机再拆：&f/rtime off {name}",
                "command.remove.not-found" to "{prefix}&c没有这台钟：&f{name}",
                "command.status.devices" to "{prefix}&7钟：&f{configured} 台（开着 {enabled} 台）· 槽位：&f{outputs}",
                "command.status.boards" to "{prefix}&7灯牌：&f{boards} 台 · 段位：&f{lamps} 个",
                "command.status.checks" to "{prefix}&7输出检查：&f{checks} · 未加载区块跳过：&f{unloaded} · 过期配置：&f{stale}",
                "command.status.outcomes" to
                    "{prefix}&7变化：&f{changed} · 无变化：&f{unchanged} · 非法方块：&f{invalid} · 写入失败：&f{failures}",
                "command.status.display" to "{prefix}&7展示方块：放置 &f{placed}&7 · 清除 &f{cleared}",
                "command.status.analog" to "{prefix}&7讲台：放置 &f{lecterns}&7 · 书页写入 &f{books}",
                "command.status.ignored" to
                    "{prefix}&e有 {count} 台旧版 BCD 钟已不再加载（本版本已移除 BCD 编码），请从 devices.yml 里删掉：&f{names}",
                "command.cleanup.header" to "{prefix}&b清理队列（{count}）",
                "command.cleanup.empty" to "{prefix}&7清理队列是空的。",
                "command.cleanup.item" to
                    "{prefix}&f{name} &7[{id}] &8{world} &8待处理：&e{pending} &8需人工处理：&c{attention}",
                "command.cleanup.retry-success" to "{prefix}&a已重新排队：&f{id}",
                "command.cleanup.dismiss-success" to "{prefix}&a已丢弃清理任务 &f{name} &7[{id}]&a，方块保持原样。",
                "command.cleanup.dismiss-has-pending" to "{prefix}&c这个任务还有待处理项，等它跑完再丢弃：&f{id}",
                "command.cleanup.invalid-id" to
                    "{prefix}&c清理任务 ID 格式无效：&f{id} &7（至少 4 位十六进制；可以只写前几位）",
                "command.cleanup.not-found" to "{prefix}&c没有这个清理任务：&f{id} &7（&f/rtime cleanup&7 看全部）",
                "command.cleanup.ambiguous" to
                    "{prefix}&c有 {count} 个清理任务的 ID 以 &f{reference}&c 开头，多写几位再试。",
                "command.cleanup.error" to "{prefix}&c清理任务操作失败：&f{reason}",
                "command.help.header" to "{prefix}&bRealTime 命令",
                "command.help.time" to "{prefix}&f{usage} &7- 现在几点 + 所有钟",
                "command.help.device" to "{prefix}&f{usage} &7- 这台钟的详情：槽位坐标、还差哪几个",
                "command.help.create" to "{prefix}&f{usage} &7- 在你面前建一台钟（默认按秒、带展示方块、自动开机）",
                "command.help.board" to
                    "{prefix}&f{usage} &7- 在你面前建一块直驱七段红石灯牌（不写名字自动起名，默认 second）",
                "command.help.toggle" to "{prefix}&f{usage} &7- 开机 / 关机（关机只是取走书，讲台留着）",
                "command.help.place" to "{prefix}&f{usage} &7- 把某个槽位摆到你看着的位置（讲台立刻立起来）",
                "command.help.remove" to "{prefix}&f{usage} &7- 拆掉并清理方块（开着的钟会先自动关机）",
                "command.help.status" to "{prefix}&f{usage} &7- 运行状态与输出诊断（排查\"为什么不亮\"）",
                "command.help.cleanup" to
                    "{prefix}&f{usage} &7- 拆钟后的清理队列（不带参数＝查看队列，任务 ID 可只写前几位）",
                "command.help.update" to "{prefix}&f{usage} &7- 检查新版本 / 下载到 plugins/update（重启生效）",
                "command.help.reload" to "{prefix}&f{usage} &7- 重载配置",
                "command.help.create-note" to
                    "{prefix}&7默认原点：准星方块外侧的空中那格（没对着方块就是站着那格）；&fmanual &7建完是关机状态，" +
                    "需要逐个 &fplace&7；&fnodisplay &7不放比较器/灯。",
                "command.help.board-note" to
                    "{prefix}&7锚点是灯牌左下角，向右上展开；&fsecond（默认）&7= 6 位 130 段（27×7，126 点阵格 + 4 冒号点），" +
                    "&fminute &7= 4 位 86 段（17×7，84 + 2）；每个数字是 3×7 点阵（亮=红石灯、暗=黑色混凝土），" +
                    "笔画连贯（0 边框连续、1/4/7 右列通高、8 边框+中横）；背面为黑色混凝土背板并在上下左右各外扩 1 格形成黑色边框（挡住反面，墙上的既有方块会被保留）；" +
                    "冒号每 0.5 秒闪烁；灯位只能是空气或灯牌自己的方块。",
                "command.help.toggle-note" to
                    "{prefix}&7关机只是取走讲台里的书：讲台留着，比较器读数归零；开机前所有槽位都要有位置。",
                "command.help.place-note" to
                    "{prefix}&7开着的钟会先自动关机；坐标可写 &f~&7/&f~N&7；手工摆位后这台钟不再有展示方块。",
                "command.help.remove-note" to "{prefix}&7开着的钟会先自动关机；方块进清理队列，用 &f/rtime cleanup&7 查看。",
                "command.help.status-note" to
                    "{prefix}&7排查\"为什么不亮\"：先看 &f红石输出模块&7 是否为 true，再看 &f变化&7/&f写入失败&7。",
                "command.help.cleanup-note" to
                    "{prefix}&7不带参数=查看队列；任务 ID 可只写前几位；&fretry&7/&fdismiss&7 需要 &frealtime.device.retire&7。",
                "command.help.update-note" to "{prefix}&7只下载到 &fplugins/update/&7，重启服务器后才生效。",
                "command.help.footer" to
                    "{prefix}&7顶层只补全动词；钟名在 &fon/off/place/remove&7 后补全（也可点 &f/rtime&7 概览里的名字）；" +
                    "槽位号、清理任务 ID 同样可补全；&f/rtime help <动词>&7 只看一条；" +
                    "&fmanual &7建一台自己摆位的钟，&fnodisplay &7不放比较器/灯。",
                "command.update.checking" to "{prefix}&7正在检查新版本…",
                "command.update.downloading" to "{prefix}&7正在下载新版本…",
                "command.update.idle" to "{prefix}&7更新：还没有检查过（&f/rtime update&7 立刻检查）",
                "command.update.latest" to "{prefix}&7更新：已是最新（&f{version}&7）",
                "command.update.available" to
                    "{prefix}&e更新：&f{version}&e 可用（当前 &f{current}&e，来源 &f{source}&e）· &f/rtime update download&7 下载到更新目录",
                "command.update.downloaded" to
                    "{prefix}&a已下载 &f{version}&a 到 &f{file}&a（&f{bytes}&a 字节，校验通过）。重启服务器即生效。",
                "command.update.pending" to "{prefix}&e更新：&f{version}&e 已下载待重启（&f{file}&e）",
                "command.update.disabled" to "{prefix}&7更新检查已关闭：&f{reason}",
                "command.update.failed" to "{prefix}&c更新检查失败：&f{reason}",
                "command.update.refused" to "{prefix}&c没有下载：&f{reason}",
                "command.removed" to "{prefix}&e&f{verb}&e 这个写法已经移除，改用 &f{replacement}&e。",
                "command.not-found" to "{prefix}&c没有这台钟：&f{name} &7（&f/rtime&7 看全部）",
                "command.help.unknown" to "{prefix}&c没有这个动词：&f{verb} &7（&f/rtime help&7 看全部）",
                "command.not-found-hint" to "{prefix}&7如果是要执行命令：&f{usage}",
                "command.ambiguous" to "{prefix}&c有 {count} 台钟都叫 &f{name}&c，请先在 devices.yml 里改名。",
                "command.retry" to "{prefix}&c操作太快，请 &f{seconds} &c秒后再试。",
                "command.coordinates.relative-requires-player" to
                    "{prefix}&c相对坐标（&f~&c）只有在游戏里执行才有意义：控制台没有位置。",
                "command.warn.redstone-disabled" to
                    "{prefix}&e注意：红石输出模块未启用（plugins/RealTime/modules/redstone.yml → enabled: true），设备不会真的输出或放置方块。改完执行 /rtime reload。",
                "command.unavailable" to "{prefix}&c设备管理服务当前不可用。",
                "command.error" to "{prefix}&c设备操作失败：&f{reason}",
            )

        /**
         * Templates that must interpolate [placeholder]; a file written before the
         * placeholder existed is replaced by the default (see [migrateMessageShapes]).
         */
        val REQUIRED_PLACEHOLDERS: Map<String, String> =
            mapOf(
                "command.usage" to "{usage}",
                "command.help.time" to "{usage}",
                "command.help.device" to "{usage}",
                "command.help.create" to "{usage}",
                "command.help.board" to "{usage}",
                "command.help.toggle" to "{usage}",
                "command.help.place" to "{usage}",
                "command.help.remove" to "{usage}",
                "command.help.status" to "{usage}",
                "command.help.cleanup" to "{usage}",
                "command.help.update" to "{usage}",
                "command.help.reload" to "{usage}",
            )

        /**
         * Templates that still carry a placeholder the code stopped filling (0.9.0
         * wrote `{name}` into the hint line and `<名字>` into the disable hints).
         */
        val OBSOLETE_PLACEHOLDERS: Map<String, List<String>> =
            mapOf(
                "command.device.hint" to listOf("{name}", "{actions}"),
                "command.toggle.incomplete" to listOf("<名字>"),
                "command.place.must-disable" to listOf("<名字>"),
                "command.remove.must-disable" to listOf("<名字>"),
            )

        /** Message keys every install must define (they have no fallback). */
        val REQUIRED_MESSAGE_KEYS: List<String> = REQUIRED_MESSAGES

        /** Message keys that fall back to the built-in defaults when absent. */
        val OPTIONAL_MESSAGE_KEYS: Set<String> = OPTIONAL_MESSAGES.keys

        /** The built-in defaults themselves (also what a shape migration falls back to). */
        val OPTIONAL_MESSAGE_DEFAULTS: Map<String, String> = OPTIONAL_MESSAGES
    }
}
