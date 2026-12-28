package cn.orzmc.realtime.paper.command

import cn.orzmc.realtime.core.device.LayoutAxis
import cn.orzmc.realtime.core.device.OutputResolution
import cn.orzmc.realtime.paper.command.CommandSyntax.CleanupAction
import cn.orzmc.realtime.paper.command.CommandSyntax.CreateMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class CommandSyntaxTest {
    private fun parse(vararg args: String) = CommandSyntax.parse(arrayOf(*args))

    @Test
    fun `no arguments shows the overview and a bare name shows that clock`() {
        assertEquals(CommandSyntax.Invocation.Overview, parse())
        assertEquals(CommandSyntax.Invocation.ShowDevice("lobby"), parse("lobby"))
        assertEquals(CommandSyntax.Invocation.ShowDevice("Lobby"), parse("Lobby"))
    }

    @Test
    fun `create defaults to second resolution, display blocks and enabled`() {
        val create = parse("create", "lobby") as CommandSyntax.Invocation.Create

        assertEquals("lobby", create.name)
        assertEquals(OutputResolution.SECOND, create.spec.resolution)
        assertEquals(CreateMode.DISPLAY, create.spec.mode)
        assertEquals(null, create.spec.at)
        assertEquals(null, create.spec.facing)
    }

    @Test
    fun `create accepts resolution, mode, origin and facing in any order`() {
        val create =
            parse("create", "wall", "facing", "west", "at", "10", "64", "-3", "minute", "nodisplay") as
                CommandSyntax.Invocation.Create

        assertEquals(OutputResolution.MINUTE, create.spec.resolution)
        assertEquals(CreateMode.NO_DISPLAY, create.spec.mode)
        assertEquals(absolute(10, 64, -3), create.spec.at)
        assertEquals(LayoutAxis.X_MINUS, create.spec.facing)
    }

    @Test
    fun `manual wins over nodisplay and still parses the origin`() {
        val create =
            parse("create", "machine", "nodisplay", "manual", "at", "0", "70", "0") as
                CommandSyntax.Invocation.Create

        assertEquals(CreateMode.MANUAL, create.spec.mode)
        assertEquals(absolute(0, 70, 0), create.spec.at)
    }

    @Test
    fun `create reports the bad token instead of dumping the usage`() {
        val unknown = parse("create", "lobby", "seconds") as CommandSyntax.Invocation.Invalid
        assertEquals("command.create.unknown-option", unknown.key)
        assertEquals("seconds", unknown.placeholders["value"])

        val facing = parse("create", "lobby", "facing", "up") as CommandSyntax.Invocation.Invalid
        assertEquals("command.create.invalid-facing", facing.key)

        val missing = parse("create", "lobby", "at", "1", "2") as CommandSyntax.Invocation.Invalid
        assertEquals("command.create.missing-coordinates", missing.key)

        val duplicate = parse("create", "lobby", "minute", "second") as CommandSyntax.Invocation.Invalid
        assertEquals("command.create.duplicate-option", duplicate.key)
    }

    @Test
    fun `board is minimal, defaults to minute and accepts optional name, resolution, origin and facing`() {
        val bare = parse("board") as CommandSyntax.Invocation.Board
        assertEquals(null, bare.name)
        assertEquals(OutputResolution.MINUTE, bare.spec.resolution)
        assertEquals(null, bare.spec.at)
        assertEquals(null, bare.spec.facing)

        val optionFirst = parse("board", "second") as CommandSyntax.Invocation.Board
        assertEquals(null, optionFirst.name)
        assertEquals(OutputResolution.SECOND, optionFirst.spec.resolution)

        val plain = parse("board", "wall") as CommandSyntax.Invocation.Board
        assertEquals("wall", plain.name)
        assertEquals(OutputResolution.MINUTE, plain.spec.resolution)
        assertEquals(null, plain.spec.at)
        assertEquals(null, plain.spec.facing)

        val explicit =
            parse("board", "wall", "facing", "west", "at", "10", "64", "-3", "second") as
                CommandSyntax.Invocation.Board
        assertEquals(OutputResolution.SECOND, explicit.spec.resolution)
        assertEquals(absolute(10, 64, -3), explicit.spec.at)
        assertEquals(LayoutAxis.X_MINUS, explicit.spec.facing)
    }

    @Test
    fun `board rejects create-only options and reserved names`() {
        val manual = parse("board", "wall", "manual") as CommandSyntax.Invocation.Invalid
        assertEquals("command.board.unknown-option", manual.key)
        assertEquals("manual", manual.placeholders["value"])

        val bareManual = parse("board", "manual") as CommandSyntax.Invocation.Invalid
        assertEquals("command.board.unknown-option", bareManual.key)

        val nodisplay = parse("board", "wall", "nodisplay") as CommandSyntax.Invocation.Invalid
        assertEquals("command.board.unknown-option", nodisplay.key)

        assertEquals(
            "command.create.reserved-name",
            (parse("board", "board") as CommandSyntax.Invocation.Invalid).key,
        )
        assertEquals(
            "command.create.reserved-name",
            (parse("create", "board") as CommandSyntax.Invocation.Invalid).key,
        )
    }

    @Test
    fun `a verb cannot be used as a clock name`() {
        val invalid = parse("create", "place") as CommandSyntax.Invocation.Invalid
        assertEquals("command.create.reserved-name", invalid.key)
    }

    @Test
    fun `toggle, remove and place carry the clock name`() {
        assertEquals(
            CommandSyntax.Invocation.Toggle("lobby", true),
            parse("on", "lobby"),
        )
        assertEquals(
            CommandSyntax.Invocation.Toggle("lobby", false),
            parse("OFF", "lobby"),
        )
        assertEquals(CommandSyntax.Invocation.Remove("lobby"), parse("remove", "lobby"))
        assertEquals(
            CommandSyntax.Invocation.Place("lobby", 3, null),
            parse("place", "lobby", "3"),
        )
        assertEquals(
            CommandSyntax.Invocation.Place("lobby", 3, absolute(1, 64, 2)),
            parse("place", "lobby", "3", "1", "64", "2"),
        )
    }

    @Test
    fun `place rejects a bad slot or a partial coordinate triple`() {
        assertEquals(
            "command.place.invalid-slot",
            (parse("place", "lobby", "x") as CommandSyntax.Invocation.Invalid).key,
        )
        assertEquals(
            "command.place.invalid-slot",
            (parse("place", "lobby", "-1") as CommandSyntax.Invocation.Invalid).key,
        )
        assertEquals(
            "command.place.invalid-coordinates",
            (parse("place", "lobby", "3", "1", "2", "x") as CommandSyntax.Invocation.Invalid).key,
        )
        assertEquals("command.usage", (parse("place", "lobby", "3", "1") as CommandSyntax.Invocation.Invalid).key)
    }

    @Test
    fun `cleanup lists, retries and dismisses by job id`() {
        assertEquals(
            CommandSyntax.Invocation.Cleanup(CleanupAction.List),
            parse("cleanup"),
        )
        val id = UUID.randomUUID()
        assertEquals(
            CommandSyntax.Invocation.Cleanup(CleanupAction.Retry(id.toString())),
            parse("cleanup", "retry", id.toString()),
        )
        assertEquals(
            CommandSyntax.Invocation.Cleanup(CleanupAction.Dismiss(id.toString())),
            parse("cleanup", "dismiss", id.toString()),
        )
        assertEquals(
            "command.cleanup.invalid-id",
            (parse("cleanup", "retry", "nope") as CommandSyntax.Invocation.Invalid).key,
        )
    }

    @Test
    fun `simple verbs reject extra arguments`() {
        assertEquals("command.usage", (parse("status", "x") as CommandSyntax.Invocation.Invalid).key)
        assertEquals("command.help.unknown", (parse("help", "all") as CommandSyntax.Invocation.Invalid).key)
        assertEquals("command.usage", (parse("reload", "now") as CommandSyntax.Invocation.Invalid).key)
        assertEquals("command.usage", (parse("on") as CommandSyntax.Invocation.Invalid).key)
    }

    @Test
    fun `update checks by default and takes check or download`() {
        assertEquals(CommandSyntax.Invocation.Update(CommandSyntax.UpdateAction.CHECK), parse("update"))
        assertEquals(CommandSyntax.Invocation.Update(CommandSyntax.UpdateAction.CHECK), parse("update", "check"))
        assertEquals(CommandSyntax.Invocation.Update(CommandSyntax.UpdateAction.DOWNLOAD), parse("update", "download"))
        assertEquals(CommandSyntax.Invocation.Update(CommandSyntax.UpdateAction.DOWNLOAD), parse("UPDATE", "DOWNLOAD"))
        assertEquals("command.usage", (parse("update", "install") as CommandSyntax.Invocation.Invalid).key)
        assertEquals("command.usage", (parse("update", "check", "now") as CommandSyntax.Invocation.Invalid).key)
    }

    @Test
    fun `update is a reserved name so a clock cannot shadow it`() {
        assertTrue(CommandSyntax.RESERVED_NAMES.contains("update"))
        assertEquals(
            "command.create.reserved-name",
            (parse("create", "update") as CommandSyntax.Invocation.Invalid).key,
        )
    }

    @Test
    fun `verbs removed in this version point at their replacement`() {
        listOf("info", "list", "device", "demo", "set", "now").forEach { verb ->
            val removed = parse(verb) as CommandSyntax.Invocation.Removed
            assertEquals(verb, removed.verb)
            assertTrue(removed.replacement.isNotBlank())
        }
    }

    @Test
    fun `a missing argument asks for that verb syntax instead of the help page`() {
        val on = parse("on") as CommandSyntax.Invocation.Invalid
        assertEquals("command.usage", on.key)
        assertEquals("command.syntax.toggle", on.usageKey)

        val place = parse("place", "lobby") as CommandSyntax.Invocation.Invalid
        assertEquals("command.usage", place.key)
        assertEquals("command.syntax.place", place.usageKey)

        val cleanup = parse("cleanup", "retry") as CommandSyntax.Invocation.Invalid
        assertEquals("command.cleanup.invalid-id", cleanup.key)

        val status = parse("status", "all") as CommandSyntax.Invocation.Invalid
        assertEquals("command.syntax.status", status.usageKey)
    }

    @Test
    fun `every verb owns exactly one syntax line`() {
        CommandSyntax.VERBS.forEach { verb ->
            assertTrue(CommandSyntax.SYNTAX_KEYS[verb] != null, "no syntax key for $verb")
            assertTrue(
                CommandSyntax.SYNTAX_KEYS.getValue(verb).startsWith("command.syntax."),
                "unexpected syntax key for $verb",
            )
        }
    }

    @Test
    fun `create separates a missing facing value, a bad facing and bad coordinates`() {
        assertEquals(
            "command.create.missing-facing",
            (parse("create", "lobby", "facing") as CommandSyntax.Invocation.Invalid).key,
        )
        val badCoordinates = parse("create", "lobby", "at", "a", "b", "c") as CommandSyntax.Invocation.Invalid
        assertEquals("command.create.invalid-coordinate", badCoordinates.key)
        assertEquals("a b c", badCoordinates.placeholders["value"])
        assertEquals(
            "command.create.missing-coordinates",
            (parse("create", "lobby", "at", "1", "2") as CommandSyntax.Invocation.Invalid).key,
        )
    }

    @Test
    fun `verbs that were removed are reserved clock names as well`() {
        listOf("info", "list", "device", "demo", "set", "now").forEach { verb ->
            assertTrue(CommandSyntax.RESERVED_NAMES.contains(verb), "$verb must be reserved")
            assertEquals(
                "command.create.reserved-name",
                (parse("create", verb) as CommandSyntax.Invocation.Invalid).key,
                "$verb must not be usable as a clock name",
            )
        }
    }

    @Test
    fun `a mistyped verb is suggested, an ordinary clock name is not`() {
        assertEquals("create", CommandSyntax.suggestVerbFor("creat"))
        assertEquals("place", CommandSyntax.suggestVerbFor("Palce"))
        assertEquals("status", CommandSyntax.suggestVerbFor("stat"))
        assertEquals(null, CommandSyntax.suggestVerbFor("nope"))
        assertEquals(null, CommandSyntax.suggestVerbFor("lobby"))
        assertEquals(null, CommandSyntax.suggestVerbFor("on"))
    }

    @Test
    fun `cleanup accepts a short prefix but rejects something that is not hex`() {
        assertEquals(
            CommandSyntax.Invocation.Cleanup(CleanupAction.Retry("3f2a")),
            parse("cleanup", "retry", "3f2a"),
        )
        assertEquals(
            CommandSyntax.Invocation.Cleanup(CleanupAction.Dismiss("3F2A1C")),
            parse("cleanup", "dismiss", "3F2A1C"),
        )
        listOf("3f2", "xyz1", "3f2a-", "").forEach { reference ->
            assertEquals(
                "command.cleanup.invalid-id",
                (parse("cleanup", "retry", reference) as CommandSyntax.Invocation.Invalid).key,
                "'$reference' must be rejected",
            )
        }
        assertEquals(true, CommandSyntax.isCleanupReference("aaaaaaaa-1111-2222-3333-444444444444"))
        assertEquals(4, CommandSyntax.CLEANUP_REFERENCE_MIN_LENGTH)
    }

    @Test
    fun `coordinates accept absolute values and tilde offsets in the same triple`() {
        val create = parse("create", "lobby", "at", "~", "~5", "-3") as CommandSyntax.Invocation.Create
        assertEquals(
            CommandSyntax.CoordinateInput(
                CommandSyntax.Axis.Relative(0),
                CommandSyntax.Axis.Relative(5),
                CommandSyntax.Axis.Absolute(-3),
            ),
            create.spec.at,
        )
        assertEquals(true, create.spec.at!!.needsSender)

        val place = parse("place", "lobby", "2", "~", "~-1", "64") as CommandSyntax.Invocation.Place
        assertEquals(
            CommandSyntax.CoordinateInput(
                CommandSyntax.Axis.Relative(0),
                CommandSyntax.Axis.Relative(-1),
                CommandSyntax.Axis.Absolute(64),
            ),
            place.coordinates,
        )

        assertEquals(false, absolute(1, 2, 3).needsSender)
        assertEquals(
            "command.create.invalid-coordinate",
            (parse("create", "lobby", "at", "~x", "2", "3") as CommandSyntax.Invocation.Invalid).key,
        )
        assertEquals(
            "command.place.invalid-coordinates",
            (parse("place", "lobby", "2", "~", "2", "~x") as CommandSyntax.Invocation.Invalid).key,
        )
    }

    private fun absolute(
        x: Int,
        y: Int,
        z: Int,
    ) = CommandSyntax.CoordinateInput(
        CommandSyntax.Axis.Absolute(x),
        CommandSyntax.Axis.Absolute(y),
        CommandSyntax.Axis.Absolute(z),
    )

    @Test
    fun `help takes one verb and explains it`() {
        assertEquals(CommandSyntax.Invocation.Help, parse("help"))
        assertEquals(CommandSyntax.Invocation.HelpVerb("place"), parse("help", "place"))
        assertEquals(CommandSyntax.Invocation.HelpVerb("off"), parse("help", "OFF"))
        assertEquals(
            "command.help.unknown",
            (parse("help", "palce") as CommandSyntax.Invocation.Invalid).key,
        )
        assertEquals(
            "command.usage",
            (parse("help", "place", "extra") as CommandSyntax.Invocation.Invalid).key,
        )
        // A removed verb still points at its replacement instead of "unknown".
        assertEquals(
            CommandSyntax.Invocation.Removed("now", "/rtime"),
            parse("help", "now"),
        )
    }

    @Test
    fun `clock names reject formatting codes placeholders and excess length`() {
        listOf("a&cb", "a§bb", "a{b}", "a b", "0123456789012345678901234").forEach { name ->
            val invalid = parse("create", name) as CommandSyntax.Invocation.Invalid
            assertEquals("command.create.invalid-name", invalid.key, name)
            assertEquals(name, invalid.placeholders["name"])
        }
        assertEquals(24, CommandSyntax.MAX_NAME_LENGTH)
        assertEquals(
            24,
            (parse("create", "a".repeat(24)) as CommandSyntax.Invocation.Create).name.length,
        )
    }
}
