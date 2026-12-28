package cn.orzmc.realtime.paper.device

import cn.orzmc.realtime.core.device.DeviceKind
import cn.orzmc.realtime.core.device.LayoutAxis
import cn.orzmc.realtime.core.device.OutputResolution
import cn.orzmc.realtime.core.device.RedstoneDevice
import cn.orzmc.realtime.core.device.SevenSegmentDisplay
import cn.orzmc.realtime.core.time.ClockRealTimeService
import cn.orzmc.realtime.paper.command.RuntimeState
import cn.orzmc.realtime.paper.config.RealTimeConfiguration
import cn.orzmc.realtime.paper.message.MessageCatalog
import cn.orzmc.realtime.paper.scheduler.PaperFoliaScheduler
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler
import io.papermc.paper.threadedregions.scheduler.RegionScheduler
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import org.bukkit.Chunk
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Lightable
import org.bukkit.event.world.ChunkLoadEvent
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.PluginManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import java.util.function.Consumer
import java.util.logging.Logger

/**
 * Direct-driven seven-segment boards: the plugin writes the redstone lamps
 * itself, keeps the lamp bodies when switched off, never overwrites a player
 * block and refreshes chunks that load later.
 */
class RedstoneDeviceManagerBoardTest {
    @Test
    fun `places every lamp with the current digit pattern`() {
        val fixture = fixture(OutputResolution.MINUTE)

        fixture.startAndRefresh()
        fixture.runPendingRegions()

        val board = fixture.initialState.devices.single()
        assertEquals(84, board.pixels.size)
        assertEquals(2, board.colons.size)
        board.pixels.forEach { pixel ->
            val expected =
                SevenSegmentDisplay.isPixelLit(fixture.digitsAtStart[pixel.digit], pixel.row, pixel.column)
            assertEquals(
                if (expected) Material.REDSTONE_LAMP else Material.BLACK_CONCRETE,
                fixture.typeAt(pixel.x, pixel.y, pixel.z),
                "pixel $pixel",
            )
            assertEquals(expected, fixture.litAt(pixel.x, pixel.y, pixel.z), "pixel $pixel")
        }
        board.colons.forEach { colon ->
            assertEquals(Material.REDSTONE_LAMP, fixture.typeAt(colon.x, colon.y, colon.z))
            assertTrue(fixture.litAt(colon.x, colon.y, colon.z))
        }
        assertEquals(19 * 9, board.demoBlocks.size)
        assertTrue(
            board.demoBlocks.all {
                fixture.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE
            },
        )
        assertEquals(1, fixture.manager.snapshot().configuredBoards)
        assertEquals(86, fixture.manager.snapshot().configuredLamps)
        assertEquals(86L, fixture.manager.snapshot().powerChanges)
        assertEquals(0L, fixture.manager.snapshot().writeFailures)
        assertEquals(0L, fixture.manager.snapshot().invalidOutputBlocks)
        // Direct-driven lamps must never run neighbour updates: a redstone lamp
        // recalculates lit from redstone power on a neighbour change and would go dark.
        assertEquals(0, fixture.physicsTrueUpdates())
    }

    @Test
    fun `turning the board off keeps its lamps and extinguishes them`() {
        val fixture = fixture(OutputResolution.MINUTE)
        fixture.startAndRefresh()
        fixture.runPendingRegions()
        val board = fixture.initialState.devices.single()
        assertTrue(board.pixels.any { fixture.litAt(it.x, it.y, it.z) })

        val disabled = copyBoard(board, enabled = false)
        fixture.replaceState(fixture.initialState.copy(devices = listOf(disabled)))
        fixture.requestRefresh()
        fixture.runPendingRegions()

        assertEquals(0, fixture.physicsTrueUpdates())
        assertTrue(board.pixels.all { fixture.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE })
        assertTrue(board.pixels.none { fixture.litAt(it.x, it.y, it.z) })
        assertTrue(board.colons.all { fixture.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE })
        assertTrue(
            board.demoBlocks.all {
                fixture.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE
            },
        )

        val enabled = copyBoard(board, enabled = true)
        fixture.replaceState(fixture.initialState.copy(devices = listOf(enabled)))
        fixture.requestRefresh()
        fixture.runPendingRegions()

        board.pixels.forEach { pixel ->
            assertEquals(
                SevenSegmentDisplay.isPixelLit(fixture.digitsAtStart[pixel.digit], pixel.row, pixel.column),
                fixture.litAt(pixel.x, pixel.y, pixel.z),
            )
        }
    }

    @Test
    fun `never overwrites a player block at a lamp position`() {
        val fixture = fixture(OutputResolution.MINUTE)
        val board = fixture.initialState.devices.single()
        val first = board.pixels.first()
        fixture.setCell(first.x, first.y, first.z, Material.STONE)

        fixture.startAndRefresh()
        fixture.runPendingRegions()

        assertEquals(Material.STONE, fixture.typeAt(first.x, first.y, first.z))
        assertTrue(fixture.manager.snapshot().invalidOutputBlocks > 0)
        board.pixels.drop(1).forEach { pixel ->
            val expected =
                SevenSegmentDisplay.isPixelLit(fixture.digitsAtStart[pixel.digit], pixel.row, pixel.column)
            assertEquals(
                if (expected) Material.REDSTONE_LAMP else Material.BLACK_CONCRETE,
                fixture.typeAt(pixel.x, pixel.y, pixel.z),
            )
        }
    }

    @Test
    fun `updates only the lamps whose segment changed`() {
        val fixture = fixture(OutputResolution.SECOND)
        fixture.startAndRefresh()
        fixture.runPendingRegions()
        val before = fixture.manager.snapshot().powerChanges

        // Force a re-check with unchanged time: reads every lamp but writes none.
        fixture.requestRefresh()
        fixture.runPendingRegions()
        assertEquals(before, fixture.manager.snapshot().powerChanges)

        // Move the wall clock one second: the seconds ones digit changes from 0 to 1.
        fixture.advanceSeconds(1)
        fixture.tick()
        fixture.runPendingRegions()
        assertTrue(fixture.manager.snapshot().powerChanges > before)
        val secondOnes = 5
        val board = fixture.initialState.devices.single()
        board.pixels.filter { it.digit == secondOnes }.forEach { pixel ->
            val expected = SevenSegmentDisplay.isPixelLit(1, pixel.row, pixel.column)
            assertEquals(expected, fixture.litAt(pixel.x, pixel.y, pixel.z))
            assertEquals(
                if (expected) Material.REDSTONE_LAMP else Material.BLACK_CONCRETE,
                fixture.typeAt(pixel.x, pixel.y, pixel.z),
            )
        }
    }

    @Test
    fun `skips an unloaded chunk and fills it in when the chunk loads`() {
        val fixture = fixture(OutputResolution.MINUTE)
        val board = fixture.initialState.devices.single()
        val targetChunk = (board.pixels.first().x shr 4) to (board.pixels.first().z shr 4)
        fixture.loadedChunks.remove(targetChunk)
        val skipped =
            board.pixels.count { (it.x shr 4) == targetChunk.first && (it.z shr 4) == targetChunk.second } +
                board.colons.count { (it.x shr 4) == targetChunk.first && (it.z shr 4) == targetChunk.second }

        fixture.startAndRefresh()
        fixture.runPendingRegions()

        assertEquals(skipped.toLong(), fixture.manager.snapshot().unloadedChunkSkips)
        board.pixels
            .filter { (it.x shr 4) == targetChunk.first && (it.z shr 4) == targetChunk.second }
            .forEach { assertEquals(Material.AIR, fixture.typeAt(it.x, it.y, it.z)) }

        fixture.loadedChunks += targetChunk
        val chunk =
            fake<Chunk> { method, _ ->
                when (method.name) {
                    "getX" -> targetChunk.first
                    "getZ" -> targetChunk.second
                    "getWorld" -> fixture.world
                    else -> null
                }
            }
        fixture.manager.onChunkLoad(ChunkLoadEvent(chunk, false))
        fixture.runPendingRegions()

        board.pixels
            .filter { (it.x shr 4) == targetChunk.first && (it.z shr 4) == targetChunk.second }
            .forEach { pixel ->
                val expected =
                    SevenSegmentDisplay.isPixelLit(fixture.digitsAtStart[pixel.digit], pixel.row, pixel.column)
                assertEquals(
                    if (expected) Material.REDSTONE_LAMP else Material.BLACK_CONCRETE,
                    fixture.typeAt(pixel.x, pixel.y, pixel.z),
                )
                assertEquals(expected, fixture.litAt(pixel.x, pixel.y, pixel.z))
            }
    }

    @Test
    fun `a board with the redstone module off is not placed and settles existing lamps dark`() {
        val fixture = fixture(OutputResolution.MINUTE)
        val board = fixture.initialState.devices.single()
        fixture.replaceState(
            fixture.initialState.copy(redstoneConfiguration = RedstoneConfiguration(enabled = false)),
        )

        fixture.startAndRefresh()
        fixture.runPendingRegions()

        // Module disabled means no world writes: an empty area stays air.
        assertTrue(board.pixels.all { fixture.typeAt(it.x, it.y, it.z) == Material.AIR })
        assertTrue(board.demoBlocks.all { fixture.typeAt(it.x, it.y, it.z) == Material.AIR })
        assertTrue(board.colons.all { fixture.typeAt(it.x, it.y, it.z) == Material.AIR })
        assertEquals(0, fixture.physicsTrueUpdates())

        // Existing cells settle dark (black concrete); the backing panel is removed.
        val placed = fixture(OutputResolution.MINUTE)
        placed.startAndRefresh()
        placed.runPendingRegions()
        assertTrue(board.pixels.any { placed.litAt(it.x, it.y, it.z) })
        placed.replaceState(
            placed.initialState.copy(redstoneConfiguration = RedstoneConfiguration(enabled = false)),
        )
        placed.requestRefresh()
        placed.runPendingRegions()
        assertTrue(board.pixels.all { placed.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE })
        assertTrue(board.pixels.none { placed.litAt(it.x, it.y, it.z) })
        assertTrue(board.demoBlocks.all { placed.typeAt(it.x, it.y, it.z) == Material.AIR })
        assertTrue(board.colons.all { placed.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE })
        assertEquals(0, placed.physicsTrueUpdates())
    }

    @Test
    fun `colon dots blink every half second without disturbing the digits`() {
        val fixture = fixture(OutputResolution.MINUTE)
        fixture.startAndRefresh()
        fixture.runPendingRegions()
        val board = fixture.initialState.devices.single()
        val beforeSegments = board.pixels.associate { Triple(it.x, it.y, it.z) to fixture.typeAt(it.x, it.y, it.z) }
        assertTrue(board.colons.all { fixture.typeAt(it.x, it.y, it.z) == Material.REDSTONE_LAMP })

        fixture.advanceMillis(500)
        fixture.tick()
        fixture.runPendingRegions()

        assertTrue(board.colons.all { fixture.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE })
        board.pixels.forEach { pixel ->
            assertEquals(
                beforeSegments.getValue(Triple(pixel.x, pixel.y, pixel.z)),
                fixture.typeAt(pixel.x, pixel.y, pixel.z),
            )
        }

        fixture.advanceMillis(500)
        fixture.tick()
        fixture.runPendingRegions()
        assertTrue(board.colons.all { fixture.typeAt(it.x, it.y, it.z) == Material.REDSTONE_LAMP })
    }

    @Test
    fun `backing panel leaves an existing wall intact`() {
        val fixture = fixture(OutputResolution.MINUTE)
        val board = fixture.initialState.devices.single()
        val wall = board.demoBlocks.first()
        fixture.setCell(wall.x, wall.y, wall.z, Material.STONE)

        fixture.startAndRefresh()
        fixture.runPendingRegions()

        assertEquals(Material.STONE, fixture.typeAt(wall.x, wall.y, wall.z))
        assertEquals(0L, fixture.manager.snapshot().invalidOutputBlocks)
        assertTrue(
            board.demoBlocks.drop(1).all {
                fixture.typeAt(it.x, it.y, it.z) == Material.BLACK_CONCRETE
            },
        )
    }

    private fun copyBoard(
        board: RedstoneDevice,
        enabled: Boolean,
    ): RedstoneDevice =
        RedstoneDevice(
            board.id,
            board.name,
            board.worldName,
            enabled,
            board.outputs,
            board.resolution,
            board.demoBlocks,
            board.kind,
            board.lamps,
            board.colons,
            board.pixels,
        )

    private class Cell(
        var type: Material,
        var lit: Boolean = false,
    )

    private class Fixture(
        val manager: RedstoneDeviceManager,
        val world: World,
        val loadedChunks: MutableSet<Pair<Int, Int>>,
        val initialState: RuntimeState,
        val digitsAtStart: List<Int>,
        val startAndRefresh: () -> Unit,
        val requestRefresh: () -> Unit,
        val runPendingRegions: () -> Unit,
        val tick: () -> Unit,
        val advanceSeconds: (Long) -> Unit,
        val advanceMillis: (Long) -> Unit,
        val typeAt: (Int, Int, Int) -> Material,
        val litAt: (Int, Int, Int) -> Boolean,
        val setCell: (Int, Int, Int, Material) -> Unit,
        val physicsTrueUpdates: () -> Int,
        val replaceState: (RuntimeState) -> Unit,
    )

    private fun fixture(resolution: OutputResolution): Fixture {
        val cells = mutableMapOf<Triple<Int, Int, Int>, Cell>()
        var physicsTrue = 0
        val initialInstant = Instant.parse("2026-11-23T15:59:00Z")
        var currentInstant = initialInstant
        val clock =
            object : Clock() {
                override fun getZone(): ZoneId = ZoneOffset.UTC

                override fun withZone(zone: ZoneId): Clock = this

                override fun instant(): Instant = currentInstant
            }
        val worldName = "world"
        val loadedChunks = mutableSetOf<Pair<Int, Int>>()
        for (cx in -2..4) {
            for (cz in -2..2) loadedChunks += cx to cz
        }

        fun cellAt(
            x: Int,
            y: Int,
            z: Int,
        ): Cell = cells.getOrPut(Triple(x, y, z)) { Cell(Material.AIR) }

        fun lampData(initialLit: Boolean): BlockData {
            var lit = initialLit
            return Proxy
                .newProxyInstance(
                    BlockData::class.java.classLoader,
                    arrayOf(BlockData::class.java, Lightable::class.java),
                ) { _, method, args ->
                    when (method.name) {
                        "getMaterial" -> Material.REDSTONE_LAMP
                        "isLit" -> lit
                        "setLit" -> {
                            lit = args!![0] as Boolean
                            null
                        }
                        "clone" -> lampData(lit)
                        "equals" -> false
                        "hashCode" -> 0
                        "toString" -> "minecraft:redstone_lamp[lit=$lit]"
                        else -> null
                    }
                }.let { it as BlockData }
        }

        fun materialData(material: Material): BlockData =
            Proxy
                .newProxyInstance(
                    BlockData::class.java.classLoader,
                    arrayOf(BlockData::class.java),
                ) { _, method, _ ->
                    when (method.name) {
                        "getMaterial" -> material
                        "clone" -> materialData(material)
                        "equals" -> false
                        "hashCode" -> 0
                        "toString" -> material.key.toString()
                        else -> null
                    }
                }.let { it as BlockData }

        fun dataFromString(data: String): BlockData =
            when (val material = Material.matchMaterial(data.substringBefore('['))) {
                Material.REDSTONE_LAMP -> lampData(data.contains("lit=true"))
                null -> error("unsupported block data $data")
                else -> materialData(material)
            }

        fun blockAt(
            x: Int,
            y: Int,
            z: Int,
        ): Block =
            fake { method, args ->
                val cell = cellAt(x, y, z)
                when (method.name) {
                    "getType" -> cell.type
                    "setType" -> {
                        if (args!!.getOrNull(1) == true) physicsTrue += 1
                        cell.type = args[0] as Material
                        cell.lit = false
                        null
                    }
                    "getBlockData" ->
                        when (cell.type) {
                            Material.REDSTONE_LAMP -> lampData(cell.lit)
                            Material.AIR -> materialData(Material.AIR)
                            else -> materialData(cell.type)
                        }
                    "setBlockData" -> {
                        if (args!!.getOrNull(1) == true) physicsTrue += 1
                        val data = args[0] as BlockData
                        cell.type = data.material
                        cell.lit = (data as? Lightable)?.isLit ?: false
                        null
                    }
                    "getState" -> null
                    else -> null
                }
            }
        val world =
            fake<World> { method, args ->
                when (method.name) {
                    "getName" -> worldName
                    "isChunkLoaded" -> {
                        val cx = args!![0] as Int
                        val cz = args[1] as Int
                        (cx to cz) in loadedChunks
                    }
                    "getBlockAt" -> blockAt(args!![0] as Int, args[1] as Int, args[2] as Int)
                    else -> null
                }
            }
        val pluginManager = fake<PluginManager> { _, _ -> null }
        val server =
            fake<Server> { method, _ ->
                when (method.name) {
                    "getWorld" -> world
                    "getPluginManager" -> pluginManager
                    else -> null
                }
            }
        var globalCallback: Consumer<ScheduledTask>? = null
        var periodicCallback: Consumer<ScheduledTask>? = null
        val scheduledTask = fakeScheduledTask()
        val globalScheduler =
            fake<GlobalRegionScheduler> { method, args ->
                when (method.name) {
                    "run" -> globalCallback = args!![1] as Consumer<ScheduledTask>
                    "runAtFixedRate" -> periodicCallback = args!![1] as Consumer<ScheduledTask>
                }
                scheduledTask
            }
        val regionCallbacks = mutableListOf<Consumer<ScheduledTask>>()
        val regionScheduler =
            fake<RegionScheduler> { method, args ->
                if (method.name == "run") {
                    regionCallbacks += args!![2] as Consumer<ScheduledTask>
                }
                scheduledTask
            }
        val plugin = fake<Plugin> { _, _ -> null }
        val scheduler = PaperFoliaScheduler(plugin, globalScheduler, regionScheduler)
        val configuration =
            RealTimeConfiguration(
                generalEnabled = true,
                zoneId = ZoneId.of("Asia/Shanghai"),
                locale = Locale.forLanguageTag("zh-CN"),
                debugLogging = false,
                commandFormat = "uuuu-MM-dd HH:mm:ss XXX",
                messages = emptyMap(),
            )
        val pixels = SevenSegmentDisplay.pixels(resolution, LayoutAxis.X_PLUS, 0, 64, 0)
        val colons = SevenSegmentDisplay.colons(resolution, LayoutAxis.X_PLUS, 0, 64, 0)
        val board =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "wall",
                worldName = worldName,
                enabled = true,
                outputs = emptyList(),
                resolution = resolution,
                demoBlocks = SevenSegmentDisplay.backing(resolution, LayoutAxis.X_PLUS, 0, 64, 0),
                kind = DeviceKind.SEVEN_SEGMENT,
                colons = colons,
                pixels = pixels,
            )
        var runtimeState =
            RuntimeState(
                configuration = configuration,
                timeService = ClockRealTimeService(clock, configuration.zoneId, configuration.locale),
                messages = MessageCatalog(emptyMap()),
                redstoneConfiguration = RedstoneConfiguration(enabled = true),
                devices = listOf(board),
            )
        val manager =
            RedstoneDeviceManager(
                server = server,
                scheduler = scheduler,
                stateProvider = { runtimeState },
                logger = Logger.getLogger("test"),
                books = FakeBooks(),
                blockDataFactory = { data -> dataFromString(data) },
            )
        val digitsAtStart =
            cn.orzmc.realtime.core.device.TimeDigits
                .of(initialInstant.atZone(configuration.zoneId).toLocalTime())
                .values(resolution)

        return Fixture(
            manager = manager,
            world = world,
            loadedChunks = loadedChunks,
            initialState = runtimeState,
            digitsAtStart = digitsAtStart,
            startAndRefresh = {
                manager.start(plugin)
                globalCallback!!.accept(scheduledTask)
            },
            requestRefresh = {
                manager.requestRefresh()
                globalCallback!!.accept(scheduledTask)
            },
            runPendingRegions = {
                val pending = regionCallbacks.toList()
                regionCallbacks.clear()
                pending.forEach { it.accept(scheduledTask) }
            },
            tick = { periodicCallback!!.accept(scheduledTask) },
            advanceSeconds = { seconds -> currentInstant = currentInstant.plusSeconds(seconds) },
            advanceMillis = { millis -> currentInstant = currentInstant.plusMillis(millis) },
            typeAt = { x, y, z -> cellAt(x, y, z).type },
            litAt = { x, y, z -> cellAt(x, y, z).lit },
            setCell = { x, y, z, material ->
                val cell = cellAt(x, y, z)
                cell.type = material
                cell.lit = false
            },
            physicsTrueUpdates = { physicsTrue },
            replaceState = { runtimeState = it },
        )
    }

    private class FakeBooks : AnalogBookFactory {
        override fun install(
            inventory: org.bukkit.inventory.Inventory,
            deviceId: UUID,
        ) = Unit

        override fun holdsDeviceBook(
            inventory: org.bukkit.inventory.Inventory,
            deviceId: UUID,
        ): Boolean = false

        override fun isSlotEmpty(inventory: org.bukkit.inventory.Inventory): Boolean = true

        override fun clear(inventory: org.bukkit.inventory.Inventory) = Unit
    }

    private fun fakeScheduledTask(): ScheduledTask =
        fake { method, _ ->
            when (method.name) {
                "cancel" -> ScheduledTask.CancelledState.CANCELLED_BY_CALLER
                "isCancelled" -> false
                "isRepeatingTask" -> true
                else -> null
            }
        }

    private inline fun <reified T> fake(noinline handler: (Method, Array<out Any?>?) -> Any?): T {
        val type = T::class.java
        val instance =
            Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
                handler(method, args)
            }
        return type.cast(instance)
    }
}
