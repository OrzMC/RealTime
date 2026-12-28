package cn.orzmc.realtime.paper.command

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Completion is the only way most players discover the grammar, so it is pinned
 * here: what is offered at every position, what is *not* offered once a value is on
 * the line, and what the sender's permissions remove from the list.
 */
class CommandCompletionTest {
    private val jobId = "aaaaaaaa-1111-2222-3333-444444444444"

    private fun complete(
        vararg args: String,
        permissions: Set<String> = ALL_PERMISSIONS,
        devices: List<CompletionDevice> = DEVICES,
    ): List<String> = CommandCompletion.complete(arrayOf(*args), devices, listOf(jobId)) { it in permissions }

    @Test
    fun `the first token is only the fixed verb list`() {
        assertEquals(
            listOf("create", "board", "place", "on", "off", "remove", "status", "cleanup", "update", "reload", "help"),
            complete(""),
        )
        assertEquals(listOf("create", "cleanup"), complete("c"))
        assertEquals(listOf("board"), complete("b"))
        assertEquals(emptyList<String>(), complete("lo"))
        assertEquals(listOf("status"), complete("stat"))
    }

    @Test
    fun `the first token stays fixed no matter how many clocks exist`() {
        val manyDevices =
            (1..50).map {
                CompletionDevice("clock-$it", enabled = true, slots = 6)
            }

        val expected =
            listOf("create", "board", "place", "on", "off", "remove", "status", "cleanup", "update", "reload", "help")
        assertEquals(expected, complete("", devices = manyDevices))
        assertEquals(listOf("create", "cleanup"), complete("c", devices = manyDevices))
        assertEquals(listOf("board"), complete("b", devices = manyDevices))
    }

    @Test
    fun `the first token only offers what the sender may run`() {
        assertEquals(listOf("status", "cleanup", "help"), complete("", permissions = VIEW_ONLY))
        assertEquals(listOf("help"), complete("", permissions = emptySet()))
    }

    @Test
    fun `create completes its options but not the clock name`() {
        assertEquals(emptyList<String>(), complete("create", ""))
        assertEquals(
            listOf("minute", "second", "manual", "nodisplay", "at", "facing"),
            complete("create", "lobby", ""),
        )
        assertEquals(listOf("minute"), complete("create", "lobby", "min"))
    }

    @Test
    fun `create does not offer an option that is already on the line`() {
        // minute and second are mutually exclusive, so neither is offered again.
        assertEquals(
            listOf("manual", "nodisplay", "at", "facing"),
            complete("create", "lobby", "minute", ""),
        )
        assertEquals(
            listOf("minute", "second", "nodisplay", "at", "facing"),
            complete("create", "lobby", "manual", ""),
        )
    }

    @Test
    fun `board completes only its own options`() {
        assertEquals(
            listOf("minute", "second", "at", "facing"),
            complete("board", ""),
        )
        assertEquals(
            listOf("minute", "second", "at", "facing"),
            complete("board", "lobby", ""),
        )
        assertEquals(listOf("north", "south", "east", "west"), complete("board", "lobby", "facing", ""))
        assertEquals(
            listOf("minute", "second", "at"),
            complete("board", "lobby", "facing", "north", ""),
        )
        // Without a name the first option still completes.
        assertEquals(listOf("second"), complete("board", "sec"))
    }

    @Test
    fun `facing completes the compass and then hands back to the other options`() {
        assertEquals(listOf("north", "south", "east", "west"), complete("create", "lobby", "facing", ""))
        assertEquals(listOf("north"), complete("create", "lobby", "facing", "nor"))
        assertEquals(
            listOf("minute", "second", "manual", "nodisplay", "at"),
            complete("create", "lobby", "facing", "north", ""),
        )
    }

    @Test
    fun `at suggests the tilde shorthand until the three coordinates are on the line`() {
        assertEquals(listOf("~"), complete("create", "lobby", "at", ""))
        assertEquals(listOf("~"), complete("create", "lobby", "at", "~", ""))
        // A number in progress filters the shorthand out instead of hiding it silently.
        assertEquals(emptyList<String>(), complete("create", "lobby", "at", "1"))
        assertEquals(listOf("~"), complete("create", "lobby", "at", "~", "~5", ""))
        assertEquals(
            listOf("minute", "second", "manual", "nodisplay", "facing"),
            complete("create", "lobby", "at", "1", "64", "0", ""),
        )
    }

    @Test
    fun `place offers the tilde shorthand for the three coordinates`() {
        assertEquals(listOf("~"), complete("place", "lobby", "1", ""))
        assertEquals(listOf("~"), complete("place", "lobby", "1", "~", ""))
        assertEquals(listOf("~"), complete("place", "lobby", "1", "~", "~-1", ""))
        assertEquals(emptyList<String>(), complete("place", "lobby", "1", "~", "~-1", "64", ""))
    }

    @Test
    fun `place offers the clock names, then only the slots that still need a position`() {
        assertEquals(listOf("lobby", "wall"), complete("place", ""))
        assertEquals(listOf("1", "2", "3", "4", "5"), complete("place", "lobby", ""))
        assertEquals(listOf("0", "1", "2"), complete("place", "wall", ""))

        val placedEverywhere = listOf(CompletionDevice("lobby", true, 2, placedSlots = setOf(0, 1)))
        assertEquals(listOf("0", "1"), complete("place", "lobby", "", devices = placedEverywhere))
    }

    @Test
    fun `toggle and remove complete clock names only with their own permission`() {
        assertEquals(listOf("lobby", "wall"), complete("on", ""))
        assertEquals(listOf("lobby", "wall"), complete("off", ""))
        assertEquals(listOf("lobby", "wall"), complete("remove", ""))
        assertEquals(emptyList<String>(), complete("on", "", permissions = VIEW_ONLY))
        assertEquals(emptyList<String>(), complete("remove", "", permissions = VIEW_ONLY))
        assertEquals(emptyList<String>(), complete("place", "lobby", "", permissions = VIEW_ONLY))
        assertEquals(emptyList<String>(), complete("create", "lobby", "", permissions = VIEW_ONLY))
        assertEquals(emptyList<String>(), complete("board", "lobby", "", permissions = VIEW_ONLY))
    }

    @Test
    fun `update and cleanup sub-arguments are permission gated`() {
        assertEquals(listOf("check", "download"), complete("update", ""))
        assertEquals(emptyList<String>(), complete("update", "", permissions = VIEW_ONLY))

        assertEquals(listOf("retry", "dismiss"), complete("cleanup", ""))
        assertEquals(listOf(jobId), complete("cleanup", "retry", ""))
        assertEquals(listOf(jobId), complete("cleanup", "dismiss", ""))

        // Listing the queue needs view; acting on an entry needs retire.
        assertEquals(emptyList<String>(), complete("cleanup", "retry", "", permissions = VIEW_ONLY))
        assertEquals(emptyList<String>(), complete("cleanup", "", permissions = emptySet()))
    }

    @Test
    fun `anonymous clock arguments are not completed`() {
        assertEquals(emptyList<String>(), complete("lobby", ""))
        assertEquals(emptyList<String>(), complete("status", ""))
        assertEquals(emptyList<String>(), complete("help", "c"))
        assertEquals(emptyList<String>(), complete("update", "check", ""))
        assertEquals(emptyList<String>(), complete("creat", ""))
    }

    private companion object {
        val VIEW_ONLY = setOf(RealTimeCommandHandler.VIEW_PERMISSION)

        val ALL_PERMISSIONS =
            setOf(
                RealTimeCommandHandler.COMMAND_PERMISSION,
                RealTimeCommandHandler.VIEW_PERMISSION,
                RealTimeCommandHandler.TOGGLE_PERMISSION,
                RealTimeCommandHandler.EDIT_PERMISSION,
                RealTimeCommandHandler.RETIRE_PERMISSION,
                RealTimeCommandHandler.ADMIN_PERMISSION,
                RealTimeCommandHandler.UPDATE_PERMISSION,
            )

        val DEVICES =
            listOf(
                CompletionDevice("lobby", enabled = true, slots = 6, placedSlots = setOf(0)),
                CompletionDevice("wall", enabled = false, slots = 3),
            )
    }
}
