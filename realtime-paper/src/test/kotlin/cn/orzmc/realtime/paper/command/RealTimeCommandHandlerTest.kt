package cn.orzmc.realtime.paper.command

import cn.orzmc.realtime.core.device.DemoBlock
import cn.orzmc.realtime.core.device.DeviceOutput
import cn.orzmc.realtime.core.device.LayoutAxis
import cn.orzmc.realtime.core.device.OutputResolution
import cn.orzmc.realtime.core.device.RedstoneDevice
import cn.orzmc.realtime.core.time.ClockRealTimeService
import cn.orzmc.realtime.paper.config.RealTimeConfiguration
import cn.orzmc.realtime.paper.device.DeviceAdministration
import cn.orzmc.realtime.paper.device.DeviceCleanupAdministration
import cn.orzmc.realtime.paper.device.DeviceCleanupJob
import cn.orzmc.realtime.paper.device.DeviceCleanupOutput
import cn.orzmc.realtime.paper.device.DeviceCleanupStatus
import cn.orzmc.realtime.paper.device.DeviceCreateRequest
import cn.orzmc.realtime.paper.device.DeviceIncompleteException
import cn.orzmc.realtime.paper.device.DeviceNameTakenException
import cn.orzmc.realtime.paper.device.DeviceOutputIndexException
import cn.orzmc.realtime.paper.device.DevicePlacement
import cn.orzmc.realtime.paper.device.DeviceRetirementAdministration
import cn.orzmc.realtime.paper.device.RedstoneConfiguration
import cn.orzmc.realtime.paper.message.MessageCatalog
import cn.orzmc.realtime.paper.update.UpdateAdministration
import cn.orzmc.realtime.paper.update.UpdateOutcome
import cn.orzmc.realtime.paper.update.UpdateStatus
import org.bukkit.block.BlockFace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

class RealTimeCommandHandlerTest {
    @Test
    fun `no arguments prints the time and every clock`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = true)))
        val target = target(VIEW, EDIT)
        val handler = handler(administration = administration)

        handler.execute(target, emptyArray())

        assertTrue(target.messages.first().contains("2026-11-23 23:59:00"), target.messages.toString())
        assertTrue(target.messages.any { it.contains("lobby") && it.contains("HHmmss") }, target.messages.toString())
    }

    @Test
    fun `a bare name prints one clock with its slots and the actions the sender may run`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = true)))
        val target = target(VIEW, EDIT)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("lobby"))

        assertTrue(target.messages.any { it.contains("lobby") })
        assertTrue(target.messages.any { it.contains("槽 5") }, target.messages.toString())
        assertTrue(target.messages.any { it.contains("/rtime place lobby") }, target.messages.toString())
        // No toggle/retire permission: those commands must not be advertised.
        assertTrue(target.messages.none { it.contains("/rtime on lobby") }, target.messages.toString())
        assertTrue(target.messages.none { it.contains("/rtime remove lobby") }, target.messages.toString())
    }

    @Test
    fun `a view-only sender is told what the changes need instead of being handed commands`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = true)))
        val target = target(VIEW)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("lobby"))

        assertTrue(target.messages.last().contains("只能查看"), target.messages.toString())
        assertTrue(target.messages.none { it.contains("/rtime place lobby") }, target.messages.toString())
    }

    @Test
    fun `an unknown name explains that no such clock exists`() {
        val target = target(VIEW)
        val handler = handler(administration = RecordingDeviceAdministration(emptyList()))

        handler.execute(target, arrayOf("nope"))

        assertTrue(target.messages.single().contains("没有这台钟"))
    }

    @Test
    fun `a mistyped verb gets a suggestion instead of a bare not-found line`() {
        val target = target(VIEW)
        val handler = handler(administration = RecordingDeviceAdministration(emptyList()))

        handler.execute(target, arrayOf("creat"))

        assertEquals(2, target.messages.size, target.messages.toString())
        assertTrue(target.messages[0].contains("没有这台钟"))
        assertTrue(target.messages[1].contains("/rtime create"), target.messages.toString())
    }

    @Test
    fun `a missing argument reports the verb syntax instead of pointing at help`() {
        val target = target(VIEW, TOGGLE)
        val handler = handler(administration = RecordingDeviceAdministration(emptyList()))

        handler.execute(target, arrayOf("on"))

        assertTrue(target.messages.single().contains("/rtime on|off <钟名>"), target.messages.toString())
    }

    @Test
    fun `a missing slot reports how place is spelled`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(VIEW, EDIT)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("place", "lobby"))

        assertTrue(target.messages.single().contains("/rtime place <钟名> <槽位> [x y z]"), target.messages.toString())
    }

    @Test
    fun `create builds a second clock that is enabled and decorated by default`() {
        val administration = RecordingDeviceAdministration(emptyList())
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("create", "lobby"))

        val request = checkNotNull(administration.created)
        assertEquals("lobby", request.name)
        assertEquals(OutputResolution.SECOND, request.resolution)
        assertEquals(6, request.outputs.size)
        assertEquals(true, request.enabled)
        assertEquals(6 * 5, request.demoBlocks.size)
        assertEquals(listOf(100, 102, 104, 106, 108, 110), request.outputs.map { it.x })
    }

    @Test
    fun `board creates an enabled seven-segment display with no lectern slots`() {
        val administration = RecordingDeviceAdministration(emptyList())
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("board", "wall"))

        val request = checkNotNull(administration.created)
        assertEquals("wall", request.name)
        assertEquals(OutputResolution.SECOND, request.resolution)
        assertTrue(request.outputs.isEmpty())
        assertEquals(29 * 9, request.demoBlocks.size)
        assertEquals(setOf("minecraft:black_concrete"), request.demoBlocks.map { it.material }.toSet())
        assertEquals(cn.orzmc.realtime.core.device.DeviceKind.SEVEN_SEGMENT, request.kind)
        assertTrue(request.lamps.isEmpty())
        assertEquals(126, request.pixels.size)
        assertEquals(4, request.colons.size)
        assertEquals(true, request.enabled)
        // Placement axis is X_PLUS: the wall plane sits on x = 100 and digits grow +z.
        assertTrue(request.pixels.all { it.x == 100 })
        assertEquals(100, request.pixels.minOf { it.x })
        // Backing sits one block behind the wall plane (east = +x).
        assertEquals(setOf(101), request.demoBlocks.map { it.x }.toSet())
        assertTrue(target.messages.any { it.contains("七段灯牌") && it.contains("130") }, target.messages.toString())
    }

    @Test
    fun `bare board auto-names itself and uses the second default`() {
        val existing = clock("board-1", enabled = true)
        val administration = RecordingDeviceAdministration(listOf(existing))
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("board"))

        val request = checkNotNull(administration.created)
        assertEquals("board-2", request.name)
        assertEquals(OutputResolution.SECOND, request.resolution)
        assertEquals(126, request.pixels.size)
        assertEquals(4, request.colons.size)
        assertEquals(29 * 9, request.demoBlocks.size)
        assertTrue(target.messages.any { it.contains("board-2") && it.contains("130") }, target.messages.toString())
    }

    @Test
    fun `board takes minute and an explicit anchor and facing`() {
        val administration = RecordingDeviceAdministration(emptyList())
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("board", "wall", "minute", "at", "10", "64", "-3", "facing", "north"))

        val request = checkNotNull(administration.created)
        assertEquals(OutputResolution.MINUTE, request.resolution)
        assertEquals(84, request.pixels.size)
        assertEquals(2, request.colons.size)
        assertEquals(19 * 9, request.demoBlocks.size)
        assertEquals(setOf(-3), request.pixels.map { it.z }.toSet())
        assertEquals(10, request.pixels.minOf { it.x })
        assertEquals(70, request.pixels.maxOf { it.y })
        assertEquals(26, request.pixels.maxOf { it.x })
        // Viewer faces north: backing sits behind the wall plane (north = -z), 17×7.
        assertEquals(setOf(-4), request.demoBlocks.map { it.z }.toSet())
        assertEquals((9..27).toSet(), request.demoBlocks.map { it.x }.toSet())
        assertEquals((63..71).toSet(), request.demoBlocks.map { it.y }.toSet())
    }

    @Test
    fun `board needs a player placement like create`() {
        val target = target(EDIT)
        val handler = handler(administration = RecordingDeviceAdministration(emptyList()))

        handler.execute(target, arrayOf("board", "wall", "at", "0", "64", "0"))

        assertTrue(target.messages.single().contains("要在游戏里执行"), target.messages.toString())
    }

    @Test
    fun `place is refused on a board because it has no lectern slots`() {
        val board =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "wall",
                worldName = "world",
                enabled = true,
                outputs = emptyList(),
                resolution = OutputResolution.MINUTE,
                kind = cn.orzmc.realtime.core.device.DeviceKind.SEVEN_SEGMENT,
                lamps =
                    cn.orzmc.realtime.core.device.SevenSegmentDisplay.layout(
                        OutputResolution.MINUTE,
                        LayoutAxis.X_PLUS,
                        0,
                        64,
                        0,
                    ),
            )
        val administration = RecordingDeviceAdministration(listOf(board))
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("place", "wall", "0"))

        assertTrue(target.messages.single().contains("没有讲台槽位"), target.messages.toString())
        assertEquals(null, administration.movedOutput)
    }

    @Test
    fun `board is listed as a board and its help line is available`() {
        val board =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "wall",
                worldName = "world",
                enabled = true,
                outputs = emptyList(),
                resolution = OutputResolution.MINUTE,
                kind = cn.orzmc.realtime.core.device.DeviceKind.SEVEN_SEGMENT,
                pixels =
                    cn.orzmc.realtime.core.device.SevenSegmentDisplay.pixels(
                        OutputResolution.MINUTE,
                        LayoutAxis.X_PLUS,
                        0,
                        64,
                        0,
                    ),
                colons =
                    cn.orzmc.realtime.core.device.SevenSegmentDisplay.colons(
                        OutputResolution.MINUTE,
                        LayoutAxis.X_PLUS,
                        0,
                        64,
                        0,
                    ),
            )
        val administration = RecordingDeviceAdministration(listOf(board))
        val target = target(VIEW, EDIT)
        val handler = handler(administration = administration)

        handler.execute(target, emptyArray())
        assertTrue(target.messages.any { it.contains("wall") && it.contains("七段红石灯牌") }, target.messages.toString())

        target.messages.clear()
        handler.execute(target, arrayOf("wall"))
        assertTrue(target.messages.any { it.contains("86 个段位") }, target.messages.toString())

        target.messages.clear()
        handler.execute(target, arrayOf("help", "board"))
        assertTrue(target.messages.any { it.contains("/rtime board [名字]") }, target.messages.toString())
        assertTrue(target.messages.any { it.contains("130") }, target.messages.toString())
        assertTrue(target.messages.any { it.contains("黑色混凝土") }, target.messages.toString())
    }

    @Test
    fun `read-only mode refuses board creation`() {
        val administration = RecordingDeviceAdministration(emptyList())
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration, generalEnabled = false)

        handler.execute(target, arrayOf("board", "wall"))

        assertTrue(target.messages.single().contains("只读模式"), target.messages.toString())
        assertEquals(null, administration.created)
    }

    @Test
    fun `create manual leaves every slot unplaced and the clock off`() {
        val administration = RecordingDeviceAdministration(emptyList())
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("create", "machine", "manual"))

        val request = checkNotNull(administration.created)
        assertTrue(request.outputs.all(DeviceOutput::unplaced))
        assertEquals(false, request.enabled)
        assertTrue(request.demoBlocks.isEmpty())
        assertTrue(target.messages.any { it.contains("/rtime place machine") }, target.messages.toString())
    }

    @Test
    fun `create can take an origin and a facing from the console-readable form`() {
        val administration = RecordingDeviceAdministration(emptyList())
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("create", "wall", "at", "10", "64", "-3", "facing", "west", "minute"))

        val request = checkNotNull(administration.created)
        assertEquals(OutputResolution.MINUTE, request.resolution)
        assertEquals(listOf(10, 8, 6, 4), request.outputs.map { it.x })
    }

    @Test
    fun `create needs a player even when an origin is given`() {
        val target = target(EDIT)
        val handler = handler(administration = RecordingDeviceAdministration(emptyList()))

        handler.execute(target, arrayOf("create", "lobby", "at", "0", "64", "0"))

        assertTrue(target.messages.single().contains("要在游戏里执行"), target.messages.toString())
    }

    @Test
    fun `a duplicate clock name is refused with the name`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = true)))
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("create", "Lobby"))

        assertTrue(target.messages.single().contains("Lobby"), target.messages.toString())
        assertNull(administration.created)
    }

    @Test
    fun `place moves the slot and asks for the lectern to be built right away`() {
        val device = clock("lobby", enabled = false)
        val administration = RecordingDeviceAdministration(listOf(device))
        val placement = RecordingPlacement()
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration, placement = placement)

        handler.execute(target, arrayOf("place", "lobby", "2"))

        val moved = checkNotNull(administration.movedOutput)
        assertEquals("lobby", moved.first)
        assertEquals(2, moved.second)
        assertEquals(Triple(100, 64, 5), moved.third)
        val placed = checkNotNull(placement.placed)
        assertEquals(2, placed.slot.bitIndex)
        assertEquals(device.outputs[2], placed.previous)
        assertEquals(BlockFace.SOUTH, placed.facing)
        assertTrue(target.messages.single().contains("讲台已立起"))
    }

    @Test
    fun `place reports a slot outside the clock`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("place", "lobby", "9"))

        assertTrue(target.messages.single().contains("槽位超出范围"), target.messages.toString())
    }

    @Test
    fun `place turns a running clock off first instead of refusing`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = true)))
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("place", "lobby", "1"))

        assertEquals(listOf(false), administration.toggles)
        assertTrue(target.messages.any { it.contains("已先关机") }, target.messages.toString())
        assertTrue(target.messages.any { it.contains("讲台已立起") }, target.messages.toString())
    }

    @Test
    fun `place drops the teaching display and says so`() {
        val device =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "lobby",
                worldName = "world",
                enabled = false,
                outputs = (0 until 6).map { DeviceOutput(it, it * 2, 64, 0) },
                demoBlocks = listOf(DemoBlock(0, 64, 1, "minecraft:redstone_lamp")),
            )
        val administration = RecordingDeviceAdministration(listOf(device))
        val placement = RecordingPlacement()
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration, placement = placement)

        handler.execute(target, arrayOf("place", "lobby", "1"))

        assertEquals(1, placement.clearedDisplays)
        assertTrue(target.messages.any { it.contains("展示方块") }, target.messages.toString())
    }

    @Test
    fun `read-only mode refuses writes but keeps the time readable`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(VIEW, EDIT, TOGGLE, RETIRE)
        val handler = handler(administration = administration, generalEnabled = false)

        handler.execute(target, emptyArray())
        assertTrue(target.messages.first().contains("2026-11-23 23:59:00"), target.messages.toString())

        target.messages.clear()
        handler.execute(target, arrayOf("create", "lobby2"))
        assertTrue(target.messages.single().contains("只读模式"), target.messages.toString())
        assertNull(administration.created)

        target.messages.clear()
        handler.execute(target, arrayOf("place", "lobby", "1"))
        assertTrue(target.messages.single().contains("只读模式"), target.messages.toString())
        assertTrue(administration.toggles.isEmpty(), administration.toggles.toString())

        target.messages.clear()
        handler.execute(target, arrayOf("status"))
        assertTrue(target.messages.any { it.contains("运行状态") }, target.messages.toString())
    }

    @Test
    fun `on and off report the state and name`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(TOGGLE)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("on", "lobby"))
        handler.execute(target, arrayOf("off", "lobby"))

        assertTrue(target.messages[0].contains("已开机"))
        assertTrue(target.messages[1].contains("已关机"))
        assertEquals(listOf(true, false), administration.toggles)
    }

    @Test
    fun `on with slots still unplaced says how many are missing`() {
        val device =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "machine",
                worldName = "world",
                enabled = false,
                outputs = (0 until 6).map { DeviceOutput(it, 0, 64, 0, unplaced = true) },
                resolution = OutputResolution.SECOND,
            )
        val administration = FailingToggleAdministration(listOf(device))
        val target = target(TOGGLE)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("on", "machine"))

        assertTrue(target.messages.single().contains("6 个槽位"), target.messages.toString())
    }

    @Test
    fun `remove retires the clock and reports the cleanup job`() {
        val device = clock("lobby", enabled = false)
        val administration = RecordingDeviceAdministration(listOf(device))
        val retirement = RecordingRetirement(DeviceCleanupJob.fromDevice(device, null))
        val target = target(RETIRE)
        val handler = handler(administration = administration, retirement = retirement)

        handler.execute(target, arrayOf("remove", "lobby"))

        assertEquals(1, retirement.retireCount)
        assertTrue(
            target.messages
                .single()
                .contains("清理任务已入队")
                .not(),
        )
        assertTrue(target.messages.single().contains("已拆除"), target.messages.toString())
    }

    @Test
    fun `remove turns an enabled clock off first instead of refusing`() {
        val device = clock("lobby", enabled = true)
        val administration = RecordingDeviceAdministration(listOf(device))
        val retirement = RecordingRetirement(DeviceCleanupJob.fromDevice(device, null))
        val target = target(RETIRE)
        val handler = handler(administration = administration, retirement = retirement)

        handler.execute(target, arrayOf("remove", "lobby"))

        assertEquals(listOf(false), administration.toggles)
        assertEquals(1, retirement.retireCount)
        assertTrue(target.messages.single().contains("已先关机"), target.messages.toString())
    }

    @Test
    fun `remove of a disabled clock does not toggle anything`() {
        val device = clock("lobby", enabled = false)
        val administration = RecordingDeviceAdministration(listOf(device))
        val retirement = RecordingRetirement(DeviceCleanupJob.fromDevice(device, null))
        val target = target(RETIRE)
        val handler = handler(administration = administration, retirement = retirement)

        handler.execute(target, arrayOf("remove", "lobby"))

        assertTrue(administration.toggles.isEmpty(), administration.toggles.toString())
        assertTrue(target.messages.single().contains("已拆除"), target.messages.toString())
    }

    @Test
    fun `create resolves tilde offsets against the sender position`() {
        val administration = RecordingDeviceAdministration(emptyList())
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("create", "lobby", "at", "~", "~2", "~-1"))

        val request = checkNotNull(administration.created)
        // placement() aims at 100, 64, 5
        assertEquals(listOf(100, 102, 104, 106, 108, 110), request.outputs.map { it.x })
        assertEquals(listOf(66, 66, 66, 66, 66, 66), request.outputs.map { it.y })
        assertEquals(listOf(4, 4, 4, 4, 4, 4), request.outputs.map { it.z })
    }

    @Test
    fun `place resolves tilde offsets against the sender position`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(EDIT, placement = placement())
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("place", "lobby", "2", "~", "~-1", "~3"))

        val moved = checkNotNull(administration.movedOutput)
        assertEquals(2, moved.second)
        assertEquals(Triple(100, 63, 8), moved.third)
    }

    @Test
    fun `a console sender cannot use relative coordinates`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(EDIT)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("place", "lobby", "2", "~", "~", "~"))

        assertTrue(target.messages.single().contains("相对坐标"), target.messages.toString())
        assertNull(administration.movedOutput)
    }

    @Test
    fun `cleanup accepts a short job id and reports what it acted on`() {
        val device = clock("lobby", enabled = false)
        val job = DeviceCleanupJob.fromDevice(device, null)
        val cleanup = RecordingCleanup(listOf(job))
        val target = target(VIEW, RETIRE)
        val handler = handler(administration = RecordingDeviceAdministration(listOf(device)), cleanup = cleanup)

        val short = job.id.toString().take(8)
        handler.execute(target, arrayOf("cleanup", "dismiss", short))

        assertEquals(1, cleanup.dismissCount)
        assertTrue(target.messages.last().contains("已丢弃"), target.messages.toString())
        assertTrue(target.messages.last().contains(short), target.messages.toString())
    }

    @Test
    fun `cleanup lists short ids that can be typed back`() {
        val device = clock("lobby", enabled = false)
        val job = DeviceCleanupJob.fromDevice(device, null)
        val cleanup = RecordingCleanup(listOf(job))
        val target = target(VIEW, RETIRE)
        val handler = handler(administration = RecordingDeviceAdministration(listOf(device)), cleanup = cleanup)

        handler.execute(target, arrayOf("cleanup"))

        val short = job.id.toString().take(8)
        assertTrue(target.messages.last().contains(short), target.messages.toString())
        assertTrue(target.messages.last().length < 100, target.messages.toString())
        assertEquals(listOf(short), handler.complete(target, arrayOf("cleanup", "retry", "")))
    }

    @Test
    fun `a shared short id is reported instead of guessing`() {
        val device = clock("lobby", enabled = false)
        val first = DeviceCleanupJob.fromDevice(device, null)
        val sharedPrefix = first.id.toString().take(4)
        val twin = first.copy(id = UUID.fromString(sharedPrefix + "1111-2222-3333-4444-444444444444"))
        val cleanup = RecordingCleanup(listOf(first, twin))
        val target = target(VIEW, RETIRE)
        val handler = handler(administration = RecordingDeviceAdministration(listOf(device)), cleanup = cleanup)

        handler.execute(target, arrayOf("cleanup", "dismiss", sharedPrefix))

        assertTrue(target.messages.single().contains("多写几位"), target.messages.toString())
        assertEquals(0, cleanup.dismissCount)
    }

    @Test
    fun `an unknown cleanup reference says it was not found`() {
        val device = clock("lobby", enabled = false)
        val cleanup = RecordingCleanup(listOf(DeviceCleanupJob.fromDevice(device, null)))
        val target = target(VIEW, RETIRE)
        val handler = handler(administration = RecordingDeviceAdministration(listOf(device)), cleanup = cleanup)

        handler.execute(target, arrayOf("cleanup", "retry", "deadbeef"))

        assertTrue(target.messages.single().contains("没有这个清理任务"), target.messages.toString())
    }

    @Test
    fun `cleanup lists pending jobs and dismisses them by id`() {
        val device = clock("lobby", enabled = false)
        val job = DeviceCleanupJob.fromDevice(device, null)
        val withAttention =
            job.copy(
                outputs =
                    job.outputs.map {
                        DeviceCleanupOutput(it.output, DeviceCleanupStatus.NEEDS_ATTENTION, "terrain changed")
                    },
            )
        val cleanup = RecordingCleanup(listOf(withAttention))
        val target = target(VIEW, RETIRE)
        val handler = handler(administration = RecordingDeviceAdministration(listOf(device)), cleanup = cleanup)

        handler.execute(target, arrayOf("cleanup"))
        handler.execute(target, arrayOf("cleanup", "dismiss", job.id.toString()))

        assertTrue(target.messages.first().contains("清理队列"), target.messages.toString())
        assertEquals(1, cleanup.dismissCount)
        assertTrue(target.messages.last().contains("已丢弃"), target.messages.toString())
    }

    @Test
    fun `status prints the module state and the counters`() {
        val target = target(VIEW)
        val handler = handler()

        handler.execute(target, arrayOf("status"))

        assertTrue(target.messages.any { it.contains("红石输出模块") }, target.messages.toString())
        assertTrue(target.messages.any { it.contains("输出检查") }, target.messages.toString())
    }

    @Test
    fun `help only lists what the sender may run`() {
        val target = target(VIEW)
        val handler = handler()

        handler.execute(target, arrayOf("help"))

        val page = target.messages.joinToString("\n")
        assertTrue(page.contains("/rtime <钟名>"), page)
        assertTrue(page.contains("/rtime status"), page)
        assertTrue(!page.contains("/rtime create"), page)
        assertTrue(!page.contains("/rtime reload"), page)
    }

    @Test
    fun `help verb explains one verb with its gotchas`() {
        val target = target(VIEW, EDIT)
        val handler = handler()

        handler.execute(target, arrayOf("help", "place"))

        val page = target.messages.joinToString("\n")
        assertTrue(page.contains("/rtime place <钟名> <槽位> [x y z]"), page)
        assertTrue(page.contains("手工摆位后这台钟不再有展示方块"), page)
    }

    @Test
    fun `help verb needs the permission of that verb`() {
        val target = target(VIEW)
        val handler = handler()

        handler.execute(target, arrayOf("help", "reload"))

        assertTrue(target.messages.single().contains("没有权限"), target.messages.toString())
    }

    @Test
    fun `help for an unknown verb names it instead of dumping the page`() {
        val target = target(VIEW)
        val handler = handler()

        handler.execute(target, arrayOf("help", "all"))

        assertTrue(target.messages.single().contains("没有这个动词"), target.messages.toString())
    }

    @Test
    fun `the next step for an unplaced slot can be clicked`() {
        val manual =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "lobby",
                worldName = "world",
                enabled = false,
                outputs = (0 until 6).map { DeviceOutput(it, 0, 0, 0, unplaced = true) },
            )
        val administration = RecordingDeviceAdministration(listOf(manual))
        val target = target(VIEW, EDIT)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("lobby"))

        val clicks = target.components.mapNotNull { it.clickEvent() }
        assertTrue(
            clicks.contains(
                net.kyori.adventure.text.event.ClickEvent
                    .suggestCommand("/rtime place lobby 0"),
            ),
            clicks.toString(),
        )
        assertTrue(
            clicks.contains(
                net.kyori.adventure.text.event.ClickEvent
                    .suggestCommand("/rtime place lobby 5"),
            ),
            clicks.toString(),
        )
    }

    @Test
    fun `help lists the whole surface in one page`() {
        val target = target(VIEW, EDIT, TOGGLE, RETIRE, ADMIN)
        val handler = handler()

        handler.execute(target, arrayOf("help"))

        assertEquals(13, target.messages.size)
        assertTrue(target.messages.any { it.contains("/rtime create") })
        assertTrue(target.messages.any { it.contains("/rtime board") })
        assertTrue(target.messages.any { it.contains("/rtime place") })
        assertTrue(target.messages.any { it.contains("/rtime update") })
    }

    @Test
    fun `verbs removed in this version point at the new spelling`() {
        val target = target(VIEW)
        val handler = handler()

        listOf("info", "list", "demo", "set", "device").forEach { verb ->
            target.messages.clear()
            handler.execute(target, arrayOf(verb))
            assertTrue(target.messages.single().contains("已经移除"), "$verb -> ${target.messages}")
        }
    }

    @Test
    fun `missing permissions are reported instead of running the command`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(VIEW)
        val handler = handler(administration = administration)

        handler.execute(target, arrayOf("on", "lobby"))

        assertTrue(target.messages.single().contains("没有权限"))
        assertTrue(administration.toggles.isEmpty())
    }

    @Test
    fun `completion offers verbs at top level and clock names after verbs`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = false)))
        val target = target(VIEW, EDIT, TOGGLE)
        val handler = handler(administration = administration)

        assertTrue(handler.complete(target, arrayOf("")).contains("create"))
        assertTrue(!handler.complete(target, arrayOf("")).contains("lobby"))
        assertEquals(listOf("lobby"), handler.complete(target, arrayOf("off", "")))
        assertEquals(listOf("lobby"), handler.complete(target, arrayOf("on", "")))
        assertEquals(listOf("lobby"), handler.complete(target, arrayOf("place", "")))
        assertTrue(handler.complete(target, arrayOf("place", "lobby", "")).contains("3"))
        assertTrue(handler.complete(target, arrayOf("create", "wall", "")).contains("manual"))
    }

    @Test
    fun `overview rows suggest the shorthand clock command when clicked`() {
        val administration = RecordingDeviceAdministration(listOf(clock("lobby", enabled = true)))
        val target = target(VIEW, EDIT)
        val handler = handler(administration = administration)

        handler.execute(target, emptyArray())

        val clicks = target.components.mapNotNull { it.clickEvent() }
        assertTrue(
            clicks.contains(
                net.kyori.adventure.text.event.ClickEvent
                    .suggestCommand("/rtime lobby"),
            ),
            clicks.toString(),
        )
    }

    /** The real texts, so assertions can look at what an operator actually sees. */
    private fun shippedMessages(): Map<String, String> {
        val yaml =
            org.bukkit.configuration.file
                .YamlConfiguration()
        val stream =
            RealTimeCommandHandler::class.java.getResourceAsStream("/messages.yml")
                ?: error("messages.yml is missing from the plugin resources")
        stream.reader(Charsets.UTF_8).use { yaml.load(it) }
        return yaml
            .getKeys(true)
            .filter { yaml.get(it) is String }
            .associateWith { yaml.get(it) as String }
    }

    private fun clock(
        name: String,
        enabled: Boolean,
    ) = RedstoneDevice(
        id = UUID.randomUUID(),
        name = name,
        worldName = "world",
        enabled = enabled,
        outputs = (0 until 6).map { DeviceOutput(it, it * 2, 64, 0) },
        resolution = OutputResolution.SECOND,
    )

    private fun placement() =
        PlayerPlacement(
            worldName = "world",
            x = 100,
            y = 64,
            z = 5,
            axis = LayoutAxis.X_PLUS,
            lecternFacing = BlockFace.SOUTH,
        )

    private fun target(
        vararg permissions: String,
        placement: PlayerPlacement? = null,
    ) = RecordingTarget(permissions.toSet(), placement = placement)

    private fun handler(
        administration: DeviceAdministration? = null,
        placement: DevicePlacement? = null,
        retirement: DeviceRetirementAdministration? = null,
        cleanup: DeviceCleanupAdministration? = null,
        updates: UpdateAdministration? = null,
        generalEnabled: Boolean = true,
    ) = RealTimeCommandHandler(
        pluginVersion = "0.6.0-SNAPSHOT",
        currentState = { state(generalEnabled) },
        reload = { Result.success(state(generalEnabled)) },
        deviceAdministration = administration,
        deviceDiagnostics = { snapshot },
        devicePlacement = placement,
        cleanupAdministration = cleanup,
        deviceRetirement = retirement,
        updateAdministration = updates,
        skippedLegacyDevices = { emptyList() },
    )

    private fun state(generalEnabled: Boolean = true): RuntimeState {
        val configuration =
            RealTimeConfiguration(
                generalEnabled = generalEnabled,
                zoneId = ZoneId.of("Asia/Shanghai"),
                locale = Locale.forLanguageTag("zh-CN"),
                debugLogging = false,
                commandFormat = "uuuu-MM-dd HH:mm:ss XXX",
                messages = emptyMap(),
            )
        return RuntimeState(
            configuration = configuration,
            timeService =
                ClockRealTimeService(
                    clock = Clock.fixed(Instant.parse("2026-11-23T15:59:00Z"), ZoneOffset.UTC),
                    zoneId = configuration.zoneId,
                    locale = configuration.locale,
                ),
            messages = MessageCatalog(shippedMessages()),
            redstoneConfiguration = RedstoneConfiguration(enabled = true),
        )
    }

    private val snapshot =
        cn.orzmc.realtime.paper.device.RedstoneDiagnosticsSnapshot(
            configuredDevices = 1,
            enabledDevices = 1,
            configuredOutputs = 6,
            outputChecks = 10,
            unloadedChunkSkips = 0,
            staleOutputUpdates = 0,
            invalidOutputBlocks = 0,
            powerChanges = 3,
            unchangedOutputs = 7,
            writeFailures = 0,
        )

    @Test
    fun `update needs the update permission`() {
        val target = target(VIEW)
        val handler = handler(updates = RecordingUpdates(UpdateStatus.UpToDate(version("0.6.0"), Instant.EPOCH)))

        handler.execute(target, arrayOf("update"))

        assertTrue(target.messages.single().contains("没有权限"), target.messages.toString())
    }

    @Test
    fun `update reports the offered version and how to fetch it`() {
        val manifest = manifest("0.7.0")
        val target = target(UPDATE)
        val handler = handler(updates = RecordingUpdates(UpdateStatus.Available(manifest, Instant.EPOCH)))

        handler.execute(target, arrayOf("update"))

        assertTrue(target.messages.any { it.contains("正在检查") }, target.messages.toString())
        assertTrue(target.messages.any { it.contains("0.7.0") }, target.messages.toString())
    }

    @Test
    fun `update says the build is current when nothing newer exists`() {
        val target = target(UPDATE)
        val handler = handler(updates = RecordingUpdates(UpdateStatus.UpToDate(version("0.6.0"), Instant.EPOCH)))

        handler.execute(target, arrayOf("update", "check"))

        assertTrue(target.messages.any { it.contains("已是最新") }, target.messages.toString())
    }

    @Test
    fun `update download reports the file it wrote`() {
        val updates =
            RecordingUpdates(
                UpdateStatus.Available(manifest("0.7.0"), Instant.EPOCH),
                download =
                    UpdateOutcome.Installed(
                        java.nio.file.Path
                            .of("/srv/plugins/update/RealTime-0.7.0.jar"),
                        version("0.7.0"),
                        2183111,
                    ),
            )
        val target = target(UPDATE)
        val handler = handler(updates = updates)

        handler.execute(target, arrayOf("update", "download"))

        assertTrue(target.messages.any { it.contains("正在下载") }, target.messages.toString())
        assertTrue(target.messages.any { it.contains("RealTime-0.7.0.jar") && it.contains("2183111") }, target.messages.toString())
    }

    @Test
    fun `a refused download explains why`() {
        val updates =
            RecordingUpdates(
                UpdateStatus.UpToDate(version("0.6.0"), Instant.EPOCH),
                download = UpdateOutcome.Refused("RealTime 0.6.0 is already the newest version"),
            )
        val target = target(UPDATE)
        val handler = handler(updates = updates)

        handler.execute(target, arrayOf("update", "download"))

        assertTrue(target.messages.any { it.contains("没有下载") && it.contains("already the newest") }, target.messages.toString())
    }

    @Test
    fun `status shows the updater state`() {
        val target = target(VIEW)
        val handler = handler(updates = RecordingUpdates(UpdateStatus.Available(manifest("0.7.0"), Instant.EPOCH)))

        handler.execute(target, arrayOf("status"))

        assertTrue(target.messages.any { it.contains("0.7.0") && it.contains("更新") }, target.messages.toString())
    }

    private fun version(text: String) =
        cn.orzmc.realtime.core.update.SemanticVersion
            .parse(text)

    private fun manifest(text: String) =
        cn.orzmc.realtime.core.update.UpdateManifest(
            version = version(text),
            downloadUrl = "https://hangarcdn.papermc.io/plugins/OrzMC/RealTime/versions/$text/PAPER/RealTime-$text.jar",
            digest =
                cn.orzmc.realtime.core.update.Digest
                    .of(cn.orzmc.realtime.core.update.DigestAlgorithm.SHA256, "a".repeat(64)),
            sizeBytes = 2183111,
            source = cn.orzmc.realtime.core.update.UpdateSource.HANGAR,
        )

    private class RecordingUpdates(
        private val current: UpdateStatus,
        private val download: UpdateOutcome = UpdateOutcome.Refused("no update"),
    ) : UpdateAdministration {
        override fun status(): UpdateStatus = current

        override fun checkNow(onResult: (UpdateOutcome) -> Unit) = onResult(UpdateOutcome.Checked(current))

        override fun download(onResult: (UpdateOutcome) -> Unit) = onResult(download)
    }

    private class RecordingDeviceAdministration(
        initial: List<RedstoneDevice>,
    ) : DeviceAdministration {
        val devices = initial.toMutableList()
        var created: DeviceCreateRequest? = null
        var movedOutput: Triple<String, Int, Triple<Int, Int, Int>>? = null
        val toggles = mutableListOf<Boolean>()

        override fun list(): List<RedstoneDevice> = devices.toList()

        override fun find(id: UUID): RedstoneDevice? = devices.firstOrNull { it.id == id }

        override fun create(request: DeviceCreateRequest): RedstoneDevice {
            if (devices.any { it.name.equals(request.name, ignoreCase = true) }) {
                throw DeviceNameTakenException(request.name)
            }
            created = request
            val device =
                RedstoneDevice(
                    id = UUID.randomUUID(),
                    name = request.name,
                    worldName = request.worldName,
                    enabled = request.enabled,
                    outputs = request.outputs,
                    resolution = request.resolution,
                    demoBlocks = request.demoBlocks,
                    kind = request.kind,
                    lamps = request.lamps,
                    colons = request.colons,
                    pixels = request.pixels,
                )
            devices += device
            return device
        }

        override fun setOutput(
            id: UUID,
            bitIndex: Int,
            x: Int,
            y: Int,
            z: Int,
        ): RedstoneDevice {
            val current = devices.first { it.id == id }
            if (current.enabled) {
                throw cn.orzmc.realtime.paper.device
                    .DeviceMustBeDisabledException(id)
            }
            if (bitIndex !in 0 until current.outputCount) {
                throw DeviceOutputIndexException(bitIndex, current.outputCount - 1)
            }
            movedOutput = Triple(current.name, bitIndex, Triple(x, y, z))
            val updated =
                RedstoneDevice(
                    id = current.id,
                    name = current.name,
                    worldName = current.worldName,
                    enabled = current.enabled,
                    outputs = current.outputs.map { if (it.bitIndex == bitIndex) DeviceOutput(it.bitIndex, x, y, z) else it },
                    resolution = current.resolution,
                    demoBlocks = current.demoBlocks,
                    kind = current.kind,
                    lamps = current.lamps,
                    colons = current.colons,
                    pixels = current.pixels,
                )
            devices[devices.indexOfFirst { it.id == id }] = updated
            return updated
        }

        override fun setEnabled(
            id: UUID,
            enabled: Boolean,
        ): RedstoneDevice {
            val current = devices.first { it.id == id }
            toggles += enabled
            val updated =
                RedstoneDevice(
                    id = current.id,
                    name = current.name,
                    worldName = current.worldName,
                    enabled = enabled,
                    outputs = current.outputs,
                    resolution = current.resolution,
                    demoBlocks = current.demoBlocks,
                    kind = current.kind,
                    lamps = current.lamps,
                    colons = current.colons,
                    pixels = current.pixels,
                )
            devices[devices.indexOfFirst { it.id == id }] = updated
            return updated
        }
    }

    private class FailingToggleAdministration(
        initial: List<RedstoneDevice>,
    ) : DeviceAdministration by RecordingDeviceAdministration(initial) {
        override fun setEnabled(
            id: UUID,
            enabled: Boolean,
        ): RedstoneDevice = throw DeviceIncompleteException(id, 6)
    }

    private data class Placed(
        val slot: DeviceOutput,
        val previous: DeviceOutput?,
        val facing: BlockFace?,
    )

    private class RecordingPlacement : DevicePlacement {
        var placed: Placed? = null
        var clearedDisplays = 0

        override fun clearDisplay(deviceId: UUID) {
            clearedDisplays += 1
        }

        override fun placeSlotNow(
            deviceId: UUID,
            slot: DeviceOutput,
            previous: DeviceOutput?,
            facing: BlockFace?,
        ) {
            placed = Placed(slot, previous, facing)
        }
    }

    private class RecordingRetirement(
        private val job: DeviceCleanupJob,
    ) : DeviceRetirementAdministration {
        var retireCount = 0

        override fun retire(id: UUID): DeviceCleanupJob {
            retireCount += 1
            return job
        }
    }

    private class RecordingCleanup(
        private val jobs: List<DeviceCleanupJob>,
    ) : DeviceCleanupAdministration {
        var dismissCount = 0

        override fun list(): List<DeviceCleanupJob> = jobs

        override fun retry(jobId: UUID): DeviceCleanupJob = jobs.first { it.id == jobId }

        override fun dismiss(jobId: UUID): DeviceCleanupJob {
            dismissCount += 1
            return jobs.first { it.id == jobId }
        }
    }

    private class RecordingTarget(
        private val permissions: Set<String>,
        override val placement: PlayerPlacement? = null,
    ) : CommandTarget {
        override val actorName: String = "tester"

        override val actorId: UUID? = null

        val messages = mutableListOf<String>()
        val components = mutableListOf<net.kyori.adventure.text.Component>()

        override fun hasPermission(permission: String): Boolean =
            permission in permissions ||
                RealTimeCommandHandler.ADMIN_PERMISSION in permissions ||
                // `realtime.command` is a child of every device permission in plugin.yml.
                (permission == RealTimeCommandHandler.COMMAND_PERMISSION && permissions.isNotEmpty())

        override fun sendMessage(message: String) {
            messages += message
        }

        override fun sendMessage(message: net.kyori.adventure.text.Component) {
            components += message
            messages +=
                net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                    .legacySection()
                    .serialize(message)
        }
    }

    private companion object {
        const val VIEW = RealTimeCommandHandler.VIEW_PERMISSION
        const val EDIT = RealTimeCommandHandler.EDIT_PERMISSION
        const val TOGGLE = RealTimeCommandHandler.TOGGLE_PERMISSION
        const val RETIRE = RealTimeCommandHandler.RETIRE_PERMISSION
        const val ADMIN = RealTimeCommandHandler.ADMIN_PERMISSION
        const val UPDATE = RealTimeCommandHandler.UPDATE_PERMISSION
    }
}
