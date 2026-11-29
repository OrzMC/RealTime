package cn.orzmc.realtime.paper.config

import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.DateTimeException
import java.time.ZoneId
import java.util.Locale

class RealTimeConfigurationLoaderTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `loads explicit timezone locale and command format`() {
        writeConfiguration()

        val configuration = RealTimeConfigurationLoader().load(temporaryDirectory.toFile())

        assertEquals(true, configuration.generalEnabled)
        assertEquals(ZoneId.of("Asia/Shanghai"), configuration.zoneId)
        assertEquals(Locale.forLanguageTag("zh-CN"), configuration.locale)
        assertEquals("uuuu-MM-dd HH:mm:ss XXX", configuration.commandFormat)
        assertEquals("{prefix}clocks {count}", configuration.messages["command.overview.header"])
        assertEquals("{prefix}devices {configured} enabled {enabled} outputs {outputs}", configuration.messages["command.status.devices"])
    }

    @Test
    fun `the shipped messages template declares exactly the keys the loader knows`() {
        val yaml = YamlConfiguration()
        val stream =
            RealTimeConfigurationLoader::class.java.getResourceAsStream("/messages.yml")
                ?: error("messages.yml is missing from the plugin resources")
        stream.reader(Charsets.UTF_8).use { reader -> yaml.load(reader) }
        val shipped = yaml.getKeys(true).filter { yaml.get(it) is String }.toSet()
        val declared =
            RealTimeConfigurationLoader.REQUIRED_MESSAGE_KEYS.toSet() +
                RealTimeConfigurationLoader.OPTIONAL_MESSAGE_KEYS

        assertEquals(emptySet<String>(), declared - shipped, "keys declared but missing from messages.yml")
        assertEquals(
            emptySet<String>(),
            shipped.filter { it.startsWith("command.") }.toSet() - declared,
            "messages.yml keys that nothing renders",
        )
    }

    @Test
    fun `loads default device messages when upgrading an older message file`() {
        writeConfiguration()
        val messagesFile = temporaryDirectory.resolve("messages.yml")
        val legacyMessages = Files.readString(messagesFile).substringBefore("  device:")
        Files.writeString(messagesFile, legacyMessages)

        val configuration = RealTimeConfigurationLoader().load(temporaryDirectory.toFile())

        assertEquals("{prefix}&b钟（{count}）", configuration.messages["command.overview.header"])
        assertEquals("{prefix}&7操作：", configuration.messages["command.device.hint"])
    }

    @Test
    fun `a 0_9_0 message file is migrated only where the shape no longer matches`() {
        writeConfiguration()
        val messagesFile = temporaryDirectory.resolve("messages.yml")
        // 0.9.0 shapes: usage and help lines without {usage}, a hint line with {name},
        // and literal "<名字>" in the disable hints. One help line is custom but already
        // interpolates {usage}, so it must survive untouched.
        val legacy =
            """
            prefix: '&8[&bRealTime&8]&r '
            command:
              now: '{prefix}now'
              info:
                header: '{prefix}info'
                version: '{prefix}version {version}'
                timezone: '{prefix}timezone {timezone}'
                locale: '{prefix}locale {locale}'
              reload:
                success: '{prefix}reloaded'
                failure: '{prefix}failed {reason}'
              no-permission: '{prefix}denied'
              disabled: '{prefix}disabled'
              usage: '{prefix}&f用法：&e/rtime help'
              device:
                resolution: '{prefix}&7精度：&f{resolution} &7（{count} 个讲台）'
                hint: '{prefix}&7操作：&f/rtime on {name}&7 · &f/rtime place {name} <槽位>'
              toggle:
                incomplete: '{prefix}&c还有 {count} 个槽位没有位置：用 &f/rtime place <名字> <槽位>&7 摆好再开机。'
              place:
                must-disable: '{prefix}&c先关机再摆位：&f/rtime off <名字>'
              remove:
                must-disable: '{prefix}&c先关机再拆：&f/rtime off <名字>'
              help:
                create: '{prefix}&f/rtime create <名字> [minute] [manual] [at x y z] &7- 建钟'
                place: '{prefix}&f{usage} &7- 自定义的摆位说明'
            """.trimIndent()
        Files.writeString(messagesFile, legacy)

        val configuration = RealTimeConfigurationLoader().load(temporaryDirectory.toFile())

        assertEquals("{prefix}&f用法：&e{usage}", configuration.messages["command.usage"])
        assertEquals(
            "{prefix}&f{usage} &7- 在你面前建一台钟（默认按秒、带展示方块、自动开机）",
            configuration.messages["command.help.create"],
        )
        assertEquals("{prefix}&7操作：", configuration.messages["command.device.hint"])
        assertEquals(
            RealTimeConfigurationLoader.OPTIONAL_MESSAGE_DEFAULTS.getValue("command.toggle.incomplete"),
            configuration.messages["command.toggle.incomplete"],
        )
        // Custom text with the right shape is preserved.
        assertEquals("{prefix}&f{usage} &7- 自定义的摆位说明", configuration.messages["command.help.place"])
        assertEquals("{prefix}now", configuration.messages["command.now"])
        assertEquals(
            listOf(
                "command.device.hint",
                "command.help.create",
                "command.place.must-disable",
                "command.remove.must-disable",
                "command.toggle.incomplete",
                "command.usage",
            ),
            configuration.migratedMessages,
        )
    }

    @Test
    fun `the shipped messages template already has the 0_10_0 shape`() {
        val yaml = YamlConfiguration()
        val stream =
            RealTimeConfigurationLoader::class.java.getResourceAsStream("/messages.yml")
                ?: error("messages.yml is missing from the plugin resources")
        stream.reader(Charsets.UTF_8).use { reader -> yaml.load(reader) }

        RealTimeConfigurationLoader.REQUIRED_PLACEHOLDERS.forEach { (key, placeholder) ->
            val template = yaml.getString(key) ?: error("$key is missing from messages.yml")
            assertEquals(true, template.contains(placeholder), "$key must interpolate $placeholder")
        }
        RealTimeConfigurationLoader.OBSOLETE_PLACEHOLDERS.forEach { (key, placeholders) ->
            val template = yaml.getString(key) ?: error("$key is missing from messages.yml")
            placeholders.forEach { placeholder ->
                assertEquals(false, template.contains(placeholder), "$key must not contain $placeholder any more")
            }
        }
    }

    @Test
    fun `rejects invalid timezone with file and key context`() {
        writeConfiguration(timezone = "Mars/Olympus")

        val exception =
            assertThrows(ConfigurationException::class.java) {
                RealTimeConfigurationLoader().load(temporaryDirectory.toFile())
            }

        assertEquals(true, exception.message!!.contains("config.yml"))
        assertEquals(true, exception.message!!.contains("time.timezone"))
        assertEquals(true, exception.cause is DateTimeException)
    }

    @Test
    fun `rejects invalid locale with file and key context`() {
        writeConfiguration(locale = "bad_locale_tag_!")

        val exception =
            assertThrows(ConfigurationException::class.java) {
                RealTimeConfigurationLoader().load(temporaryDirectory.toFile())
            }

        assertEquals(true, exception.message!!.contains("time.locale"))
    }

    @Test
    fun `rejects invalid date time format before activating configuration`() {
        writeConfiguration(format = "uuuu-MM-dd-XXXXXX")

        val exception =
            assertThrows(ConfigurationException::class.java) {
                RealTimeConfigurationLoader().load(temporaryDirectory.toFile())
            }

        assertEquals(true, exception.message!!.contains("modules/command.yml"))
        assertEquals(true, exception.message!!.contains("format"))
    }

    @Test
    fun `rejects unsupported configuration versions`() {
        writeConfiguration(version = 2)

        val exception =
            assertThrows(ConfigurationException::class.java) {
                RealTimeConfigurationLoader().load(temporaryDirectory.toFile())
            }

        assertEquals(true, exception.message!!.contains("config-version"))
    }

    @Test
    fun `migrates unversioned root configuration and keeps a backup`() {
        writeConfiguration(version = null)

        val configuration = RealTimeConfigurationLoader().load(temporaryDirectory.toFile())

        assertEquals(ZoneId.of("Asia/Shanghai"), configuration.zoneId)
        assertEquals(true, Files.isRegularFile(temporaryDirectory.resolve("backups/config.yml.v0.bak")))
        assertEquals(true, Files.readString(temporaryDirectory.resolve("config.yml")).contains("config-version: 1"))
    }

    private fun writeConfiguration(
        version: Int? = 1,
        timezone: String = "Asia/Shanghai",
        locale: String = "zh_CN",
        format: String = "uuuu-MM-dd HH:mm:ss XXX",
    ) {
        Files.createDirectories(temporaryDirectory.resolve("modules"))
        Files.writeString(
            temporaryDirectory.resolve("config.yml"),
            """
            ${version?.let { "config-version: $it" }.orEmpty()}
            general:
              enabled: true
            time:
              timezone: $timezone
              locale: $locale
            logging:
              debug: false
            """.trimIndent(),
        )
        Files.writeString(
            temporaryDirectory.resolve("modules/command.yml"),
            """
            format: '$format'
            """.trimIndent(),
        )
        Files.writeString(
            temporaryDirectory.resolve("messages.yml"),
            """
            prefix: '&8[&bRealTime&8]&r '
            command:
              now: '{prefix}now'
              info:
                header: '{prefix}info'
                version: '{prefix}version {version}'
                timezone: '{prefix}timezone {timezone}'
                locale: '{prefix}locale {locale}'
              reload:
                success: '{prefix}reloaded'
                failure: '{prefix}failed {reason}'
              no-permission: '{prefix}denied'
              disabled: '{prefix}disabled'
              usage: '{prefix}usage'
              device:
                unavailable: '{prefix}unavailable'
              status:
                devices: '{prefix}devices {configured} enabled {enabled} outputs {outputs}'
                checks: '{prefix}checks {checks} unloaded {unloaded} stale {stale}'
                outcomes: '{prefix}changed {changed} unchanged {unchanged} invalid {invalid} failures {failures}'
              overview:
                header: '{prefix}clocks {count}'
            """.trimIndent(),
        )
    }
}
