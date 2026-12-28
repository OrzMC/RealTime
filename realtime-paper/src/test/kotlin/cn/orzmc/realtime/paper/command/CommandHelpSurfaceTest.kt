package cn.orzmc.realtime.paper.command

import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Keeps the help page and the usage errors on one source of truth.
 *
 * Each help line is a template that interpolates `{usage}`; the syntax itself lives in
 * `command.syntax.*` and is also what a usage error renders. These assertions catch the
 * two ways that used to drift: a help line that stopped interpolating `{usage}`, and a
 * verb without a syntax line.
 */
class CommandHelpSurfaceTest {
    private val messages: Map<String, String> by lazy {
        val yaml = YamlConfiguration()
        val stream =
            CommandHelpSurfaceTest::class.java.getResourceAsStream("/messages.yml")
                ?: error("messages.yml is missing from the plugin resources")
        stream.reader(Charsets.UTF_8).use { yaml.load(it) }
        yaml.getKeys(true).filter { yaml.get(it) is String }.associateWith { yaml.get(it) as String }
    }

    @Test
    fun `every help line interpolates the shared syntax line`() {
        HELP_LINES.forEach { key ->
            val template = messages[key] ?: error("$key is missing from messages.yml")
            assertTrue(template.contains("{usage}"), "$key must interpolate {usage}: $template")
        }
    }

    @Test
    fun `every syntax line is a usable command`() {
        (
            CommandSyntax.VERBS.map { CommandSyntax.SYNTAX_KEYS.getValue(it) } +
                listOf(CommandSyntax.OVERVIEW_SYNTAX_KEY, CommandSyntax.DEVICE_SYNTAX_KEY)
        ).distinct()
            .forEach { key ->
                val syntax = messages[key] ?: error("$key is missing from messages.yml")
                assertTrue(syntax.startsWith("/rtime"), "$key must be a /rtime command: $syntax")
            }
    }

    @Test
    fun `the usage label keeps its placeholder`() {
        assertEquals("{prefix}&f用法：&e{usage}", messages["command.usage"])
    }

    private companion object {
        /** Same keys the handler renders, in the same order. */
        val HELP_LINES =
            listOf(
                "command.help.time",
                "command.help.device",
                "command.help.create",
                "command.help.board",
                "command.help.toggle",
                "command.help.place",
                "command.help.remove",
                "command.help.status",
                "command.help.cleanup",
                "command.help.update",
                "command.help.reload",
            )
    }
}
