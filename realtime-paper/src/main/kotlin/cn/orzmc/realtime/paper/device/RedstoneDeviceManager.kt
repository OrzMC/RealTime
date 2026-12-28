package cn.orzmc.realtime.paper.device

import cn.orzmc.realtime.core.device.AnalogScale
import cn.orzmc.realtime.core.device.DemoBlock
import cn.orzmc.realtime.core.device.DeviceOutput
import cn.orzmc.realtime.core.device.DisplayCell
import cn.orzmc.realtime.core.device.OutputResolution
import cn.orzmc.realtime.core.device.RedstoneDevice
import cn.orzmc.realtime.core.device.SevenSegmentDisplay
import cn.orzmc.realtime.core.device.TimeDigits
import cn.orzmc.realtime.paper.command.RuntimeState
import cn.orzmc.realtime.paper.scheduler.PaperFoliaScheduler
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.block.Lectern
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Lightable
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.world.ChunkLoadEvent
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Logger
import org.bukkit.block.data.type.Lectern as LecternData

/**
 * Updates configured device outputs without loading chunks.
 *
 * Global work calculates the current frame. Every block read/write is dispatched
 * to the owning region. Chunk-load events refresh outputs that were previously
 * skipped because their chunks were unloaded.
 *
 * ## Output slots
 *
 * A slot is a lectern holding the plugin's 15-page book; the page index is the
 * digit, so a comparator behind the lectern reads `digit + 1`. Turning the device
 * off removes the book, which drops the read to level 0 ([AnalogScale.NO_BOOK])
 * while the lectern itself stays where it is: an operator can always see the
 * build, and a slot that was placed by hand keeps its position.
 *
 * Anything else in a slot is left untouched and reported as an invalid output:
 * the manager never overwrites blocks or books it does not own.
 *
 * The global task runs every tick and only compares the wall-clock second with the
 * last one it acted on, so a change is picked up on the first tick after it
 * happens (<= 50 ms at 20 TPS) instead of at an arbitrary phase of a one-second
 * task. Scheduling only happens when a frame actually changed.
 *
 * Writes are diffed per device: only slots whose desired state changed are
 * dispatched, grouped per chunk so a six-slot device costs one region task. A full re-check of every slot runs every
 * [FULL_CHECK_INTERVAL_SECONDS] so manual edits and invalid blocks are still
 * noticed without paying that cost every second.
 */
class RedstoneDeviceManager(
    private val server: Server,
    private val scheduler: PaperFoliaScheduler,
    private val stateProvider: () -> RuntimeState,
    private val logger: Logger,
    private val books: AnalogBookFactory = DeviceBooks,
    private val blockDataFactory: (String) -> BlockData = { data -> Bukkit.createBlockData(data) },
) : Listener,
    DeviceDiagnostics,
    DevicePlacement {
    private val warnedOutputs = ConcurrentHashMap.newKeySet<String>()
    private val warnedWorlds = ConcurrentHashMap.newKeySet<String>()
    private val outputChecks = AtomicLong()
    private val unloadedChunkSkips = AtomicLong()
    private val staleOutputUpdates = AtomicLong()
    private val invalidOutputBlocks = AtomicLong()
    private val powerChanges = AtomicLong()
    private val unchangedOutputs = AtomicLong()
    private val writeFailures = AtomicLong()
    private val lecternPlacements = AtomicLong()
    private val bookWrites = AtomicLong()
    private val demoBlocksPlaced = AtomicLong()
    private val demoBlocksCleared = AtomicLong()
    private var lastMinuteEpoch: Long? = null
    private var lastSecondEpoch: Long? = null
    private var lastHalfSecondEpoch: Long? = null
    private var lastFullCheckEpoch: Long? = null
    private val lastWritten = ConcurrentHashMap<UUID, WrittenFrame>()
    private val lastLampStates = ConcurrentHashMap<UUID, Array<Boolean?>>()
    private val lastPixelStates = ConcurrentHashMap<UUID, Array<Boolean?>>()
    private val lastColonStates = ConcurrentHashMap<UUID, Array<Boolean?>>()
    private val demoState = ConcurrentHashMap<UUID, Boolean>()

    /** Device state captured when a write batch was dispatched. */
    private data class WrittenFrame(
        val device: RedstoneDevice,
        val values: List<Int>,
    )

    override fun snapshot(): RedstoneDiagnosticsSnapshot {
        val devices = stateProvider().devices
        return RedstoneDiagnosticsSnapshot(
            configuredDevices = devices.size,
            enabledDevices = devices.count { it.enabled },
            configuredOutputs = devices.sumOf { it.outputs.size },
            outputChecks = outputChecks.get(),
            unloadedChunkSkips = unloadedChunkSkips.get(),
            staleOutputUpdates = staleOutputUpdates.get(),
            invalidOutputBlocks = invalidOutputBlocks.get(),
            powerChanges = powerChanges.get(),
            unchangedOutputs = unchangedOutputs.get(),
            writeFailures = writeFailures.get(),
            lecternPlacements = lecternPlacements.get(),
            bookWrites = bookWrites.get(),
            demoBlocksPlaced = demoBlocksPlaced.get(),
            demoBlocksCleared = demoBlocksCleared.get(),
            configuredBoards = devices.count { it.isSevenSegmentBoard },
            configuredLamps = devices.sumOf { it.segmentCount },
        )
    }

    fun start(plugin: Plugin) {
        server.pluginManager.registerEvents(this, plugin)
        scheduler.repeatGlobal(initialDelayTicks = REFRESH_PERIOD_TICKS, periodTicks = REFRESH_PERIOD_TICKS) {
            refreshCurrentFrame(force = false)
        }
        scheduler.runGlobal {
            refreshCurrentFrame(force = true)
        }
    }

    fun requestRefresh() {
        scheduler.runGlobal {
            lastMinuteEpoch = null
            lastSecondEpoch = null
            lastHalfSecondEpoch = null
            lastFullCheckEpoch = null
            lastWritten.clear()
            lastLampStates.clear()
            lastPixelStates.clear()
            lastColonStates.clear()
            demoState.clear()
            refreshCurrentFrame(force = true)
        }
    }

    @EventHandler
    fun onChunkLoad(event: ChunkLoadEvent) {
        val state = stateProvider()
        val world = event.world
        val chunk = event.chunk
        val snapshot = state.timeService.snapshot()
        val frame = TimeDigits.of(snapshot.zonedDateTime.toLocalTime())
        val colonVisible = colonPhase(snapshot.instant.toEpochMilli())
        state.devices
            .asSequence()
            .filter { it.worldName == world.name }
            .flatMap { device -> device.outputs.asSequence().map { device to it } }
            .filter { (_, output) ->
                output.x shr 4 == chunk.x && output.z shr 4 == chunk.z
            }.forEach { (device, output) ->
                applyOutput(
                    world = world,
                    device = device,
                    output = output,
                    value = state.valuesFor(device, frame)[output.bitIndex],
                )
            }
        state.devices
            .asSequence()
            .filter { it.worldName == world.name && it.demoBlocks.isNotEmpty() }
            .forEach { device ->
                val present = state.isDemoPresent(device)
                device.demoBlocks
                    .filter { it.x shr 4 == chunk.x && it.z shr 4 == chunk.z }
                    .forEach { block -> applyDemoBlock(world, device, block, present) }
            }
        state.devices
            .asSequence()
            .filter { it.worldName == world.name && it.hasLamps }
            .forEach { device ->
                val desired = state.boardLampStates(device, frame)
                val desiredColons = state.boardColonStates(device, colonVisible)
                val indexes =
                    device.lamps
                        .withIndex()
                        .filter { (_, lamp) -> lamp.x shr 4 == chunk.x && lamp.z shr 4 == chunk.z }
                        .map { (index, _) -> index }
                val colonIndexes =
                    device.colons
                        .withIndex()
                        .filter { (_, colon) -> colon.x shr 4 == chunk.x && colon.z shr 4 == chunk.z }
                        .map { (index, _) -> index }
                if (indexes.isEmpty() && colonIndexes.isEmpty()) return@forEach
                val placeMissing = state.configuration.generalEnabled && state.redstoneConfiguration.enabled
                indexes.forEach { index ->
                    applyDisplayLamp(world, device, device.lamps[index], desired[index], placeMissing)
                }
                colonIndexes.forEach { index ->
                    applyDisplayLamp(world, device, device.colons[index], desiredColons[index], placeMissing)
                }
                if (indexes.isNotEmpty()) recordLampStates(device, desired, indexes)
                if (colonIndexes.isNotEmpty()) recordColonStates(device, desiredColons, colonIndexes)
            }
        state.devices
            .asSequence()
            .filter { it.worldName == world.name && it.pixels.isNotEmpty() }
            .forEach { device ->
                val desired = state.boardPixelStates(device, frame)
                val indexes =
                    device.pixels
                        .withIndex()
                        .filter { (_, pixel) -> pixel.x shr 4 == chunk.x && pixel.z shr 4 == chunk.z }
                        .map { (index, _) -> index }
                if (indexes.isEmpty()) return@forEach
                val placeMissing = state.configuration.generalEnabled && state.redstoneConfiguration.enabled
                indexes.forEach { index ->
                    applyDisplayLamp(world, device, device.pixels[index], desired[index], placeMissing)
                }
                recordPixelStates(device, desired, indexes)
            }
    }

    private fun colonPhase(epochMillis: Long): Boolean = Math.floorDiv(epochMillis, 500L) % 2L == 0L

    private fun refreshCurrentFrame(force: Boolean) {
        val state = stateProvider()
        val snapshot = state.timeService.snapshot()
        val epochSecond = snapshot.epochSecond
        val epochMinute = epochSecond / SECONDS_PER_MINUTE
        val epochMillis = snapshot.instant.toEpochMilli()
        val halfSecondEpoch = Math.floorDiv(epochMillis, 500L)
        val colonVisible = halfSecondEpoch % 2L == 0L

        val previousCheck = lastFullCheckEpoch
        val fullCheckDue = force || previousCheck == null || epochSecond - previousCheck >= FULL_CHECK_INTERVAL_SECONDS
        val secondChanged = force || lastSecondEpoch != epochSecond
        val minuteChanged = force || lastMinuteEpoch != epochMinute
        val halfSecondChanged = force || lastHalfSecondEpoch != halfSecondEpoch
        if (!secondChanged && !minuteChanged && !halfSecondChanged && !fullCheckDue) return

        lastSecondEpoch = epochSecond
        lastMinuteEpoch = epochMinute
        lastHalfSecondEpoch = halfSecondEpoch
        if (fullCheckDue) lastFullCheckEpoch = epochSecond
        if (!force && (!state.configuration.generalEnabled || !state.redstoneConfiguration.enabled)) return

        if (force || fullCheckDue) {
            lastWritten.clear()
            lastLampStates.clear()
            lastPixelStates.clear()
            lastColonStates.clear()
        }
        val resolutions =
            buildSet {
                if (secondChanged || fullCheckDue) add(OutputResolution.SECOND)
                if (minuteChanged || fullCheckDue) add(OutputResolution.MINUTE)
            }
        val frame = TimeDigits.of(snapshot.zonedDateTime.toLocalTime())
        scheduleOutputs(state, frame, resolutions, includeDisabled = force)
        scheduleDisplayLamps(state, frame, resolutions, includeDisabled = force)
        scheduleDisplayPixels(state, frame, resolutions, includeDisabled = force)
        scheduleDisplayColons(state, colonVisible, includeDisabled = force)
        if (force || fullCheckDue) scheduleDemoBlocks(state, includeDisabled = force)
    }

    /**
     * Places or removes the display blocks of a demo build.
     *
     * Demo blocks are static, so this only runs on a forced refresh (enable,
     * disable, reload, start) and on the 30 s full re-check; the per-device
     * [demoState] cache keeps a settled demo at one region task per change.
     */
    private fun scheduleDemoBlocks(
        state: RuntimeState,
        includeDisabled: Boolean,
    ) {
        state.devices
            .asSequence()
            .filter { it.demoBlocks.isNotEmpty() }
            .filter { includeDisabled || it.enabled || it.isSevenSegmentBoard }
            .forEach { device ->
                val present = state.isDemoPresent(device)
                if (demoState[device.id] == present) return@forEach
                val world = server.getWorld(device.worldName) ?: return@forEach
                device.demoBlocks
                    .groupBy { (it.x shr 4) to (it.z shr 4) }
                    .forEach { (chunk, blocks) ->
                        val anchor = blocks.first()
                        val location =
                            Location(world, anchor.x.toDouble(), anchor.y.toDouble(), anchor.z.toDouble())
                        scheduler.runRegion(location) { target ->
                            val targetWorld = target.world ?: return@runRegion
                            if (!targetWorld.isChunkLoaded(chunk.first, chunk.second)) return@runRegion
                            val current = stateProvider()
                            val currentDevice = current.devices.firstOrNull { it.id == device.id } ?: return@runRegion
                            val currentPresent = current.isDemoPresent(currentDevice)
                            blocks.forEach { block ->
                                applyDemoBlock(targetWorld, currentDevice, block, currentPresent)
                            }
                            demoState[currentDevice.id] = currentPresent
                        }
                    }
            }
    }

    private fun RuntimeState.isDemoPresent(device: RedstoneDevice): Boolean =
        configuration.generalEnabled &&
            redstoneConfiguration.enabled &&
            (device.isSevenSegmentBoard || device.enabled)

    private fun applyDemoBlock(
        world: World,
        device: RedstoneDevice,
        block: DemoBlock,
        present: Boolean,
    ) {
        val expected =
            try {
                blockDataFactory(block.data)
            } catch (exception: IllegalArgumentException) {
                logger.warning("RealTime device '${device.name}' demo block ${block.data} is invalid: ${exception.message}")
                return
            }
        val target = world.getBlockAt(block.x, block.y, block.z)
        val current = target.type
        val physics = !device.isSevenSegmentBoard
        try {
            if (device.isSevenSegmentBoard) {
                // Board demo blocks are the backing panel. When the board is mounted
                // on an existing wall those cells are solid wall blocks: leave them
                // alone (they serve as the backing) instead of reporting invalid.
                if (present) {
                    when {
                        current == expected.material -> Unit
                        current == Material.AIR -> {
                            target.setBlockData(expected, physics)
                            demoBlocksPlaced.incrementAndGet()
                        }
                        else -> Unit
                    }
                } else {
                    when {
                        current == expected.material -> {
                            target.setType(Material.AIR, physics)
                            demoBlocksCleared.incrementAndGet()
                        }
                        else -> Unit
                    }
                }
                return
            }
            if (present) {
                when {
                    current == expected.material -> Unit
                    current == Material.AIR -> {
                        target.setBlockData(expected, physics)
                        demoBlocksPlaced.incrementAndGet()
                    }
                    else -> invalidDemoBlock(device, block, world, "is $current, expected AIR or ${expected.material}")
                }
            } else {
                when {
                    current == Material.AIR -> Unit
                    current == expected.material -> {
                        target.setType(Material.AIR, physics)
                        demoBlocksCleared.incrementAndGet()
                    }
                    else -> invalidDemoBlock(device, block, world, "is $current, expected AIR or ${expected.material}")
                }
            }
        } catch (exception: Exception) {
            writeFailures.incrementAndGet()
            logger.warning(
                "RealTime device '${device.name}' demo block at " +
                    "${world.name}:${block.x},${block.y},${block.z} failed: ${exception.message}",
            )
        }
    }

    private fun invalidDemoBlock(
        device: RedstoneDevice,
        block: DemoBlock,
        world: World,
        detail: String,
    ) {
        invalidOutputBlocks.incrementAndGet()
        if (warnedOutputs.add("demo:${device.id}:${block.x},${block.y},${block.z}")) {
            logger.warning(
                "RealTime device '${device.name}' demo block at " +
                    "${world.name}:${block.x},${block.y},${block.z} $detail.",
            )
        }
    }

    private fun scheduleOutputs(
        state: RuntimeState,
        frame: TimeDigits,
        resolutions: Set<OutputResolution>,
        includeDisabled: Boolean,
    ) {
        state.devices
            .asSequence()
            .filter { includeDisabled || it.enabled }
            .filter { it.resolution in resolutions }
            .filter { it.outputs.isNotEmpty() }
            .forEach { device -> scheduleDeviceOutputs(state, frame, device) }
    }

    /** Desired lit state of every lamp on a seven-segment board. */
    private fun RuntimeState.boardLampStates(
        device: RedstoneDevice,
        frame: TimeDigits,
    ): BooleanArray {
        val off = !configuration.generalEnabled || !redstoneConfiguration.enabled || !device.enabled
        if (off) return BooleanArray(device.lamps.size) { false }
        val digits = frame.values(device.resolution)
        return BooleanArray(device.lamps.size) { index ->
            val lamp = device.lamps[index]
            SevenSegmentDisplay.isLit(digits[lamp.digit], lamp.segment)
        }
    }

    /**
     * Toggles the directly driven segment cells of seven-segment boards.
     *
     * Lit segments are glowing redstone lamps and unlit segments are black concrete,
     * so the digits stay readable in daylight. Only cells whose desired state differs
     * from the last applied frame are dispatched, grouped per chunk/region because
     * cells are independent blocks and need no cross-region redstone propagation. A
     * forced refresh or the periodic full check re-reads every cell so manual edits
     * are noticed and repaired; a disabled board turns every cell dark.
     */
    private fun scheduleDisplayLamps(
        state: RuntimeState,
        frame: TimeDigits,
        resolutions: Set<OutputResolution>,
        includeDisabled: Boolean,
    ) {
        state.devices
            .asSequence()
            .filter { it.hasLamps && it.resolution in resolutions }
            .filter { includeDisabled || it.enabled }
            .forEach { device -> scheduleDeviceLamps(state, frame, device) }
    }

    private fun scheduleDeviceLamps(
        state: RuntimeState,
        frame: TimeDigits,
        device: RedstoneDevice,
    ) {
        val desired = state.boardLampStates(device, frame)
        val previous = lastLampStates[device.id]
        val changedIndexes =
            if (previous == null || previous.size != desired.size) {
                device.lamps.indices.toList()
            } else {
                desired.indices.filter { index -> previous[index] != desired[index] }
            }
        if (changedIndexes.isEmpty()) return
        val world =
            server.getWorld(device.worldName)
                ?: run {
                    if (warnedWorlds.add(device.worldName)) {
                        logger.warning(
                            "RealTime board '${device.name}' references an unloaded or missing world " +
                                device.worldName + ".",
                        )
                    }
                    return
                }
        changedIndexes
            .groupBy { index ->
                val lamp = device.lamps[index]
                (lamp.x shr 4) to (lamp.z shr 4)
            }.forEach { (chunk, indexes) ->
                val anchor = device.lamps[indexes.first()]
                val location = Location(world, anchor.x.toDouble(), anchor.y.toDouble(), anchor.z.toDouble())
                scheduler.runRegion(location) { target ->
                    val targetWorld = target.world ?: return@runRegion
                    if (!targetWorld.isChunkLoaded(chunk.first, chunk.second)) {
                        unloadedChunkSkips.addAndGet(indexes.size.toLong())
                        return@runRegion
                    }
                    val currentState = stateProvider()
                    val currentDevice = currentState.devices.firstOrNull { it.id == device.id }
                    if (
                        currentDevice == null ||
                        !currentDevice.hasLamps ||
                        currentDevice.lamps.size != device.lamps.size ||
                        indexes.any { index -> currentDevice.lamps[index] != device.lamps[index] }
                    ) {
                        staleOutputUpdates.addAndGet(indexes.size.toLong())
                        return@runRegion
                    }
                    val effective =
                        if (currentState === state) {
                            desired
                        } else {
                            currentState.boardLampStates(
                                currentDevice,
                                TimeDigits.of(currentState.timeService.now().toLocalTime()),
                            )
                        }
                    indexes.forEach { index ->
                        applyDisplayLamp(
                            targetWorld,
                            currentDevice,
                            currentDevice.lamps[index],
                            effective[index],
                            placeMissing = currentState.configuration.generalEnabled && currentState.redstoneConfiguration.enabled,
                        )
                    }
                    recordLampStates(currentDevice, effective, indexes)
                }
            }
    }

    private fun recordLampStates(
        device: RedstoneDevice,
        desired: BooleanArray,
        indexes: List<Int>,
    ) {
        lastLampStates.compute(device.id) { _, previous ->
            val updated =
                if (previous == null || previous.size != desired.size) {
                    arrayOfNulls<Boolean>(desired.size)
                } else {
                    previous.copyOf()
                }
            indexes.forEach { index -> updated[index] = desired[index] }
            updated
        }
    }

    /** Desired state of every pixel cell on a seven-segment board. */
    private fun RuntimeState.boardPixelStates(
        device: RedstoneDevice,
        frame: TimeDigits,
    ): BooleanArray {
        val off = !configuration.generalEnabled || !redstoneConfiguration.enabled || !device.enabled
        if (off) return BooleanArray(device.pixels.size) { false }
        val digits = frame.values(device.resolution)
        return BooleanArray(device.pixels.size) { index ->
            val pixel = device.pixels[index]
            SevenSegmentDisplay.isPixelLit(digits[pixel.digit], pixel.row, pixel.column)
        }
    }

    private fun scheduleDisplayPixels(
        state: RuntimeState,
        frame: TimeDigits,
        resolutions: Set<OutputResolution>,
        includeDisabled: Boolean,
    ) {
        state.devices
            .asSequence()
            .filter { it.pixels.isNotEmpty() && it.resolution in resolutions }
            .filter { includeDisabled || it.enabled }
            .forEach { device -> scheduleDevicePixels(state, frame, device) }
    }

    private fun scheduleDevicePixels(
        state: RuntimeState,
        frame: TimeDigits,
        device: RedstoneDevice,
    ) {
        val desired = state.boardPixelStates(device, frame)
        val previous = lastPixelStates[device.id]
        val changedIndexes =
            if (previous == null || previous.size != desired.size) {
                device.pixels.indices.toList()
            } else {
                desired.indices.filter { index -> previous[index] != desired[index] }
            }
        if (changedIndexes.isEmpty()) return
        val world =
            server.getWorld(device.worldName)
                ?: run {
                    if (warnedWorlds.add(device.worldName)) {
                        logger.warning(
                            "RealTime board '${device.name}' references an unloaded or missing world " +
                                device.worldName + ".",
                        )
                    }
                    return
                }
        changedIndexes
            .groupBy { index ->
                val pixel = device.pixels[index]
                (pixel.x shr 4) to (pixel.z shr 4)
            }.forEach { (chunk, indexes) ->
                val anchor = device.pixels[indexes.first()]
                val location = Location(world, anchor.x.toDouble(), anchor.y.toDouble(), anchor.z.toDouble())
                scheduler.runRegion(location) { target ->
                    val targetWorld = target.world ?: return@runRegion
                    if (!targetWorld.isChunkLoaded(chunk.first, chunk.second)) {
                        unloadedChunkSkips.addAndGet(indexes.size.toLong())
                        return@runRegion
                    }
                    val currentState = stateProvider()
                    val currentDevice = currentState.devices.firstOrNull { it.id == device.id }
                    if (
                        currentDevice == null ||
                        currentDevice.pixels.size != device.pixels.size ||
                        indexes.any { index -> currentDevice.pixels[index] != device.pixels[index] }
                    ) {
                        staleOutputUpdates.addAndGet(indexes.size.toLong())
                        return@runRegion
                    }
                    val effective =
                        if (currentState === state) {
                            desired
                        } else {
                            currentState.boardPixelStates(
                                currentDevice,
                                TimeDigits.of(currentState.timeService.now().toLocalTime()),
                            )
                        }
                    indexes.forEach { index ->
                        applyDisplayLamp(
                            targetWorld,
                            currentDevice,
                            currentDevice.pixels[index],
                            effective[index],
                            placeMissing = currentState.configuration.generalEnabled && currentState.redstoneConfiguration.enabled,
                        )
                    }
                    recordPixelStates(currentDevice, effective, indexes)
                }
            }
    }

    private fun recordPixelStates(
        device: RedstoneDevice,
        desired: BooleanArray,
        indexes: List<Int>,
    ) {
        lastPixelStates.compute(device.id) { _, previous ->
            val updated =
                if (previous == null || previous.size != desired.size) {
                    arrayOfNulls<Boolean>(desired.size)
                } else {
                    previous.copyOf()
                }
            indexes.forEach { index -> updated[index] = desired[index] }
            updated
        }
    }

    /** Desired state of every colon dot on a seven-segment board. */
    private fun RuntimeState.boardColonStates(
        device: RedstoneDevice,
        colonVisible: Boolean,
    ): BooleanArray {
        val off = !configuration.generalEnabled || !redstoneConfiguration.enabled || !device.enabled
        return BooleanArray(device.colons.size) { !off && colonVisible }
    }

    /**
     * Toggles the blinking `:` separator dots on seven-segment boards.
     *
     * Dots blink together on a 0.5 s phase (visible on even half-seconds), updated
     * independently of the digits so a minute board's colon also blinks.
     */
    private fun scheduleDisplayColons(
        state: RuntimeState,
        colonVisible: Boolean,
        includeDisabled: Boolean,
    ) {
        state.devices
            .asSequence()
            .filter { it.colons.isNotEmpty() }
            .filter { includeDisabled || it.enabled }
            .forEach { device -> scheduleDeviceColons(state, device, colonVisible) }
    }

    private fun scheduleDeviceColons(
        state: RuntimeState,
        device: RedstoneDevice,
        colonVisible: Boolean,
    ) {
        val desired = state.boardColonStates(device, colonVisible)
        val previous = lastColonStates[device.id]
        val changedIndexes =
            if (previous == null || previous.size != desired.size) {
                device.colons.indices.toList()
            } else {
                desired.indices.filter { index -> previous[index] != desired[index] }
            }
        if (changedIndexes.isEmpty()) return
        val world =
            server.getWorld(device.worldName)
                ?: run {
                    if (warnedWorlds.add(device.worldName)) {
                        logger.warning(
                            "RealTime board '${device.name}' references an unloaded or missing world " +
                                device.worldName + ".",
                        )
                    }
                    return
                }
        changedIndexes
            .groupBy { index ->
                val colon = device.colons[index]
                (colon.x shr 4) to (colon.z shr 4)
            }.forEach { (chunk, indexes) ->
                val anchor = device.colons[indexes.first()]
                val location = Location(world, anchor.x.toDouble(), anchor.y.toDouble(), anchor.z.toDouble())
                scheduler.runRegion(location) { target ->
                    val targetWorld = target.world ?: return@runRegion
                    if (!targetWorld.isChunkLoaded(chunk.first, chunk.second)) {
                        unloadedChunkSkips.addAndGet(indexes.size.toLong())
                        return@runRegion
                    }
                    val currentState = stateProvider()
                    val currentDevice = currentState.devices.firstOrNull { it.id == device.id }
                    if (
                        currentDevice == null ||
                        currentDevice.colons.size != device.colons.size ||
                        indexes.any { index -> currentDevice.colons[index] != device.colons[index] }
                    ) {
                        staleOutputUpdates.addAndGet(indexes.size.toLong())
                        return@runRegion
                    }
                    val effective =
                        if (currentState === state) {
                            desired
                        } else {
                            currentState.boardColonStates(
                                currentDevice,
                                colonPhase(
                                    currentState.timeService
                                        .snapshot()
                                        .instant
                                        .toEpochMilli(),
                                ),
                            )
                        }
                    indexes.forEach { index ->
                        applyDisplayLamp(
                            targetWorld,
                            currentDevice,
                            currentDevice.colons[index],
                            effective[index],
                            placeMissing = currentState.configuration.generalEnabled && currentState.redstoneConfiguration.enabled,
                        )
                    }
                    recordColonStates(currentDevice, effective, indexes)
                }
            }
    }

    private fun recordColonStates(
        device: RedstoneDevice,
        desired: BooleanArray,
        indexes: List<Int>,
    ) {
        lastColonStates.compute(device.id) { _, previous ->
            val updated =
                if (previous == null || previous.size != desired.size) {
                    arrayOfNulls<Boolean>(desired.size)
                } else {
                    previous.copyOf()
                }
            indexes.forEach { index -> updated[index] = desired[index] }
            updated
        }
    }

    private fun applyDisplayLamp(
        world: World,
        device: RedstoneDevice,
        lamp: DisplayCell,
        lit: Boolean,
        placeMissing: Boolean,
    ) {
        outputChecks.incrementAndGet()
        try {
            val block = world.getBlockAt(lamp.x, lamp.y, lamp.z)
            if (lit) {
                applyLitSegment(world, block, device, lamp, placeMissing)
            } else {
                applyDarkSegment(world, block, device, lamp, placeMissing)
            }
        } catch (exception: Exception) {
            writeFailures.incrementAndGet()
            logger.warning(
                "RealTime board '${device.name}' cell at " +
                    "${world.name}:${lamp.x},${lamp.y},${lamp.z} failed: ${exception.message}",
            )
        }
    }

    private fun applyLitSegment(
        world: World,
        block: org.bukkit.block.Block,
        device: RedstoneDevice,
        lamp: DisplayCell,
        placeMissing: Boolean,
    ) {
        when (block.type) {
            Material.AIR -> {
                if (!placeMissing) {
                    // Redstone module off: never place new cells, only settle existing ones.
                    unchangedOutputs.incrementAndGet()
                    return
                }
                // Direct-driven cells must not run neighbour updates: a redstone
                // lamp recalculates `lit` from redstone power on a neighbour change,
                // which would extinguish it because this board has no wiring.
                block.setBlockData(blockDataFactory(SevenSegmentDisplay.ACTIVE_DATA), false)
                powerChanges.incrementAndGet()
            }
            Material.REDSTONE_LAMP -> {
                val data = block.blockData
                val lightable = data as? Lightable
                if (lightable == null) {
                    invalidDisplayLamp(device, lamp, world, "does not expose a lightable state")
                    return
                }
                if (lightable.isLit) {
                    unchangedOutputs.incrementAndGet()
                    return
                }
                val updated = data.clone() as Lightable
                updated.isLit = true
                block.setBlockData(updated as BlockData, false)
                powerChanges.incrementAndGet()
            }
            Material.BLACK_CONCRETE -> {
                block.setBlockData(blockDataFactory(SevenSegmentDisplay.ACTIVE_DATA), false)
                powerChanges.incrementAndGet()
            }
            else ->
                invalidDisplayLamp(
                    device,
                    lamp,
                    world,
                    "is ${block.type}, expected AIR, REDSTONE_LAMP or BLACK_CONCRETE",
                )
        }
    }

    private fun applyDarkSegment(
        world: World,
        block: org.bukkit.block.Block,
        device: RedstoneDevice,
        lamp: DisplayCell,
        placeMissing: Boolean,
    ) {
        when (block.type) {
            Material.BLACK_CONCRETE -> unchangedOutputs.incrementAndGet()
            Material.AIR -> {
                if (!placeMissing) {
                    unchangedOutputs.incrementAndGet()
                    return
                }
                block.setBlockData(blockDataFactory(SevenSegmentDisplay.INACTIVE_DATA), false)
                powerChanges.incrementAndGet()
            }
            Material.REDSTONE_LAMP -> {
                block.setBlockData(blockDataFactory(SevenSegmentDisplay.INACTIVE_DATA), false)
                powerChanges.incrementAndGet()
            }
            else ->
                invalidDisplayLamp(
                    device,
                    lamp,
                    world,
                    "is ${block.type}, expected AIR, REDSTONE_LAMP or BLACK_CONCRETE",
                )
        }
    }

    private fun invalidDisplayLamp(
        device: RedstoneDevice,
        lamp: DisplayCell,
        world: World,
        detail: String,
    ) {
        invalidOutputBlocks.incrementAndGet()
        if (warnedOutputs.add("lamp:${device.id}:${lamp.x},${lamp.y},${lamp.z}")) {
            logger.warning(
                "RealTime board '${device.name}' cell at " +
                    "${world.name}:${lamp.x},${lamp.y},${lamp.z} $detail.",
            )
        }
    }

    private fun scheduleDeviceOutputs(
        state: RuntimeState,
        frame: TimeDigits,
        device: RedstoneDevice,
    ) {
        val desired = state.valuesFor(device, frame)
        val previous = lastWritten[device.id]
        val changedIndexes =
            when {
                previous == null || previous.device !== device || previous.values.size != desired.size ->
                    device.outputs.indices.filter { index -> !device.outputs[index].unplaced }
                else -> desired.indices.filter { index -> desired[index] != previous.values[index] }
            }
        // Slots waiting for a position (manual builds) have nothing to write yet.
        val placeableIndexes = changedIndexes.filter { index -> !device.outputs[index].unplaced }
        if (placeableIndexes.isEmpty()) return

        val world =
            server.getWorld(device.worldName)
                ?: run {
                    if (warnedWorlds.add(device.worldName)) {
                        logger.warning(
                            "RealTime device '${device.name}' references an unloaded or missing world " +
                                device.worldName + ".",
                        )
                    }
                    return
                }

        placeableIndexes
            .groupBy { index ->
                val output = device.outputs[index]
                (output.x shr 4) to (output.z shr 4)
            }.forEach { (chunk, indexes) ->
                val anchor = device.outputs[indexes.first()]
                val location =
                    Location(
                        world,
                        anchor.x.toDouble(),
                        anchor.y.toDouble(),
                        anchor.z.toDouble(),
                    )
                scheduler.runRegion(location) { target ->
                    val targetWorld = target.world ?: return@runRegion
                    if (!targetWorld.isChunkLoaded(chunk.first, chunk.second)) {
                        // Do not record these slots as written: keep them queued for
                        // the next change, the chunk-load refresh or the full re-check.
                        unloadedChunkSkips.addAndGet(indexes.size.toLong())
                        return@runRegion
                    }

                    val currentState = stateProvider()
                    val currentDevice = currentState.devices.firstOrNull { it.id == device.id }
                    val effective =
                        if (currentState === state) {
                            desired
                        } else {
                            currentState.valuesFor(
                                currentDevice ?: device,
                                TimeDigits.of(currentState.timeService.now().toLocalTime()),
                            )
                        }
                    indexes.forEach { index ->
                        val output = device.outputs[index]
                        val outputStillConfigured =
                            currentDevice?.outputs?.any { currentOutput ->
                                currentOutput.bitIndex == output.bitIndex &&
                                    currentOutput.x == output.x &&
                                    currentOutput.y == output.y &&
                                    currentOutput.z == output.z
                            } == true
                        if (currentDevice == null || !outputStillConfigured) staleOutputUpdates.incrementAndGet()
                        applyOutput(
                            world = targetWorld,
                            device = currentDevice ?: device,
                            output = output,
                            value =
                                if (outputStillConfigured) {
                                    effective.getOrElse(output.bitIndex) { AnalogScale.NO_BOOK }
                                } else {
                                    AnalogScale.NO_BOOK
                                },
                        )
                    }
                    recordWritten(device, effective, indexes)
                }
            }
    }

    /**
     * Marks the slots this batch actually applied so the next diff only schedules
     * real changes. Slots skipped by an unloaded chunk stay unrecorded on purpose.
     */
    private fun recordWritten(
        device: RedstoneDevice,
        values: List<Int>,
        indexes: List<Int>,
    ) {
        lastWritten.compute(device.id) { _, previous ->
            if (previous == null || previous.device !== device || previous.values.size != values.size) {
                WrittenFrame(device, values)
            } else {
                val updated = previous.values.toMutableList()
                indexes.forEach { index -> updated[index] = values[index] }
                WrittenFrame(device, updated)
            }
        }
    }

    /** Desired slot values for [device], honouring the enable switches. */
    private fun RuntimeState.valuesFor(
        device: RedstoneDevice,
        frame: TimeDigits,
    ): List<Int> {
        val off = !configuration.generalEnabled || !redstoneConfiguration.enabled || !device.enabled
        return when {
            device.isSevenSegmentBoard -> emptyList()
            off -> List(device.outputs.size) { AnalogScale.NO_BOOK }
            else -> frame.values(device.resolution)
        }
    }

    private fun applyOutput(
        world: World,
        device: RedstoneDevice,
        output: DeviceOutput,
        value: Int,
    ) {
        outputChecks.incrementAndGet()
        try {
            applyAnalogOutput(world, device, output, value)
        } catch (exception: Exception) {
            writeFailures.incrementAndGet()
            logger.warning(
                "RealTime device '${device.name}' output ${output.bitIndex} update failed: ${exception.message}",
            )
        }
    }

    /**
     * Drives one analog slot.
     *
     * [value] is the digit (`0`–`9`) or [AnalogScale.NO_BOOK] when the device is
     * disabled. The slot must be air (the lectern is placed for the operator) or a
     * lectern belonging to this device; a lectern with a foreign book keeps its
     * contents and is reported instead of being overwritten.
     */
    private fun applyAnalogOutput(
        world: World,
        device: RedstoneDevice,
        output: DeviceOutput,
        value: Int,
    ) {
        val block = world.getBlockAt(output.x, output.y, output.z)
        val currentType = block.type
        val blank = value == AnalogScale.NO_BOOK
        if (currentType == Material.AIR && blank) {
            unchangedOutputs.incrementAndGet()
            return
        }
        when (currentType) {
            Material.AIR -> {
                block.setType(Material.LECTERN, true)
                lecternPlacements.incrementAndGet()
            }
            Material.LECTERN -> Unit
            else -> {
                invalidOutputBlock(
                    device,
                    output,
                    world,
                    "is $currentType, expected AIR or ${Material.LECTERN}",
                )
                return
            }
        }

        val lectern =
            block.getState(false) as? Lectern
                ?: run {
                    invalidOutputBlock(device, output, world, "does not expose a lectern")
                    return
                }
        val inventory = lectern.inventory
        if (!books.isSlotEmpty(inventory) && !books.holdsDeviceBook(inventory, device.id)) {
            invalidOutputBlock(device, output, world, "holds a foreign book, expected the RealTime book")
            return
        }

        if (blank) {
            // A device that is off keeps its lecterns and only gives up the book:
            // the read drops to level 0, the build stays visible, and a slot that
            // was positioned by hand is not silently deleted.
            if (!books.isSlotEmpty(inventory)) {
                books.clear(inventory)
                bookWrites.incrementAndGet()
                powerChanges.incrementAndGet()
            } else {
                unchangedOutputs.incrementAndGet()
            }
            return
        }

        if (!AnalogScale.isDigit(value)) {
            invalidOutputBlock(device, output, world, "carries $value, expected a digit 0..${AnalogScale.MAX_DIGIT}")
            return
        }

        val page = AnalogScale.pageForDigit(value)
        val bookChanged = !books.holdsDeviceBook(inventory, device.id)
        if (bookChanged) {
            books.install(inventory, device.id)
            bookWrites.incrementAndGet()
        }
        // Writing the book resets the page, so a fresh page index is always required.
        if (bookChanged || lectern.page != page) {
            lectern.setPage(page)
            powerChanges.incrementAndGet()
        } else {
            unchangedOutputs.incrementAndGet()
        }
    }

    /**
     * Builds one slot right away, so `place` is reviewable in the world.
     *
     * The lectern is created with [facing] (the direction the operator looks at it
     * from) and carries this device's book at the digit of the current time; a
     * device that is off gets a blank lectern, exactly like a regular refresh.
     * The slot this one moved away from is cleared first, but only when it still
     * belongs to this device.
     */
    override fun placeSlotNow(
        deviceId: UUID,
        slot: DeviceOutput,
        previous: DeviceOutput?,
        facing: BlockFace?,
    ) {
        val state = stateProvider()
        val device = state.devices.firstOrNull { it.id == deviceId } ?: return
        val world = server.getWorld(device.worldName) ?: return
        val value = state.valuesFor(device, TimeDigits.of(state.timeService.now().toLocalTime()))[slot.bitIndex]
        if (previous != null && previous != slot) runAt(world, previous) { clearLectern(it, device.id) }
        runAt(world, slot) { block -> buildLectern(world, device, slot, block, value, facing) }
        // The diff cache no longer describes the world; let the next refresh re-check it.
        lastWritten.remove(deviceId)
        requestRefresh()
    }

    override fun clearDisplay(deviceId: UUID) {
        val state = stateProvider()
        val device = state.devices.firstOrNull { it.id == deviceId } ?: return
        if (device.demoBlocks.isEmpty()) return
        val world = server.getWorld(device.worldName) ?: return
        device.demoBlocks
            .groupBy { (it.x shr 4) to (it.z shr 4) }
            .forEach { (chunk, blocks) ->
                val anchor = blocks.first()
                val location = Location(world, anchor.x.toDouble(), anchor.y.toDouble(), anchor.z.toDouble())
                scheduler.runRegion(location) { target ->
                    val targetWorld = target.world ?: return@runRegion
                    if (!targetWorld.isChunkLoaded(chunk.first, chunk.second)) return@runRegion
                    blocks.forEach { block -> applyDemoBlock(targetWorld, device, block, present = false) }
                }
            }
        demoState[deviceId] = false
    }

    private fun runAt(
        world: World,
        slot: DeviceOutput,
        action: (org.bukkit.block.Block) -> Unit,
    ) {
        val location = Location(world, slot.x.toDouble(), slot.y.toDouble(), slot.z.toDouble())
        try {
            scheduler.runRegion(location) { target ->
                val targetWorld = target.world ?: return@runRegion
                action(targetWorld.getBlockAt(slot.x, slot.y, slot.z))
            }
        } catch (exception: Exception) {
            writeFailures.incrementAndGet()
            logger.warning("RealTime could not schedule slot write at ${world.name}:${slot.x},${slot.y},${slot.z}: ${exception.message}")
        }
    }

    /** Removes a lectern that still holds this device's book (or nothing at all). */
    private fun clearLectern(
        block: org.bukkit.block.Block,
        deviceId: UUID,
    ) {
        if (block.type != Material.LECTERN) return
        val lectern = block.getState(false) as? Lectern ?: return
        val inventory = lectern.inventory
        if (!books.isSlotEmpty(inventory) && !books.holdsDeviceBook(inventory, deviceId)) return
        if (!books.isSlotEmpty(inventory)) {
            books.clear(inventory)
            bookWrites.incrementAndGet()
        }
        block.setType(Material.AIR, true)
    }

    private fun buildLectern(
        world: World,
        device: RedstoneDevice,
        slot: DeviceOutput,
        block: org.bukkit.block.Block,
        value: Int,
        facing: BlockFace?,
    ) {
        when (block.type) {
            Material.LECTERN -> Unit
            Material.AIR -> {
                val data =
                    (Material.LECTERN.createBlockData() as LecternData).apply {
                        this.facing = facing ?: BlockFace.NORTH
                    }
                block.setBlockData(data, true)
                lecternPlacements.incrementAndGet()
            }
            else -> {
                invalidOutputBlock(device, slot, world, "is ${block.type}, expected AIR or LECTERN")
                return
            }
        }
        val lectern = block.getState(false) as? Lectern ?: return
        if (facing != null) {
            val data = lectern.blockData
            if (data is LecternData) {
                data.facing = facing
                block.setBlockData(data, true)
            }
        }
        val inventory = lectern.inventory
        if (value == AnalogScale.NO_BOOK) {
            if (!books.isSlotEmpty(inventory)) {
                books.clear(inventory)
                bookWrites.incrementAndGet()
            }
            return
        }
        if (!books.holdsDeviceBook(inventory, device.id)) {
            books.install(inventory, device.id)
            bookWrites.incrementAndGet()
        }
        (block.getState(false) as? Lectern)?.setPage(AnalogScale.pageForDigit(value))
    }

    private fun invalidOutputBlock(
        device: RedstoneDevice,
        output: DeviceOutput,
        world: World,
        detail: String,
    ) {
        invalidOutputBlocks.incrementAndGet()
        if (warnedOutputs.add("${device.id}:${output.bitIndex}")) {
            logger.warning(
                "RealTime device '${device.name}' output ${output.bitIndex} at " +
                    "${world.name}:${output.x},${output.y},${output.z} $detail.",
            )
        }
    }

    private companion object {
        const val REFRESH_PERIOD_TICKS = 1L
        const val SECONDS_PER_MINUTE = 60L
        const val FULL_CHECK_INTERVAL_SECONDS = 30L
    }
}
