package cn.orzmc.realtime.paper.command

import cn.orzmc.realtime.core.device.DeviceDemo
import cn.orzmc.realtime.core.device.DeviceLayout
import cn.orzmc.realtime.core.device.LayoutAxis
import cn.orzmc.realtime.core.device.RedstoneDevice
import cn.orzmc.realtime.paper.command.CommandSyntax.Axis
import cn.orzmc.realtime.paper.command.CommandSyntax.CleanupAction
import cn.orzmc.realtime.paper.command.CommandSyntax.CoordinateInput
import cn.orzmc.realtime.paper.command.CommandSyntax.Coordinates
import cn.orzmc.realtime.paper.command.CommandSyntax.CreateMode
import cn.orzmc.realtime.paper.command.CommandSyntax.Invocation
import cn.orzmc.realtime.paper.device.DeviceAdministration
import cn.orzmc.realtime.paper.device.DeviceAreaNotAllowedException
import cn.orzmc.realtime.paper.device.DeviceCleanupAdministration
import cn.orzmc.realtime.paper.device.DeviceCleanupJobHasPendingOutputsException
import cn.orzmc.realtime.paper.device.DeviceCleanupJobNotFoundException
import cn.orzmc.realtime.paper.device.DeviceCleanupStatus
import cn.orzmc.realtime.paper.device.DeviceCreateRequest
import cn.orzmc.realtime.paper.device.DeviceDiagnostics
import cn.orzmc.realtime.paper.device.DeviceIncompleteException
import cn.orzmc.realtime.paper.device.DeviceLimitReachedException
import cn.orzmc.realtime.paper.device.DeviceMustBeDisabledException
import cn.orzmc.realtime.paper.device.DeviceNameTakenException
import cn.orzmc.realtime.paper.device.DeviceNotFoundException
import cn.orzmc.realtime.paper.device.DeviceOutputConflictException
import cn.orzmc.realtime.paper.device.DeviceOutputIndexException
import cn.orzmc.realtime.paper.device.DevicePlacement
import cn.orzmc.realtime.paper.device.DeviceRetirementAdministration
import cn.orzmc.realtime.paper.update.UpdateAdministration
import cn.orzmc.realtime.paper.update.UpdateOutcome
import cn.orzmc.realtime.paper.update.UpdateStatus
import java.util.UUID
import java.util.logging.Logger

/**
 * Executes `/rtime`.
 *
 * The grammar lives in [CommandSyntax]; this class only checks permissions, calls
 * the device services and renders messages, so every command reads as
 * "permission, service call, message".
 */
class RealTimeCommandHandler(
    private val pluginVersion: String,
    private val currentState: () -> RuntimeState,
    private val reload: () -> Result<RuntimeState>,
    private val deviceAdministration: DeviceAdministration? = null,
    private val deviceDiagnostics: DeviceDiagnostics? = null,
    private val devicePlacement: DevicePlacement? = null,
    private val cleanupAdministration: DeviceCleanupAdministration? = null,
    private val deviceRetirement: DeviceRetirementAdministration? = null,
    private val updateAdministration: UpdateAdministration? = null,
    private val skippedLegacyDevices: () -> List<String> = { emptyList() },
    private val logger: Logger? = null,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val lastEditAt = mutableMapOf<UUID, Long>()

    fun execute(
        target: CommandTarget,
        args: Array<out String>,
    ): Boolean {
        val state = currentState()
        val invocation = CommandSyntax.parse(args)
        // `general.enabled: false` is the single read-only switch: reads and the
        // placeholders keep working, everything that writes the world refuses here.
        if (!state.configuration.generalEnabled && invocation.writesDevices()) {
            target.sendMessage(state.messages.render("command.disabled"))
            return true
        }
        when (invocation) {
            Invocation.Overview -> showOverview(target, state)
            is Invocation.ShowDevice -> showDevice(target, state, invocation.name)
            is Invocation.Create -> createDevice(target, state, invocation)
            is Invocation.Toggle -> toggleDevice(target, state, invocation)
            is Invocation.Place -> placeSlot(target, state, invocation)
            is Invocation.Remove -> removeDevice(target, state, invocation)
            Invocation.Status -> showStatus(target, state)
            is Invocation.Cleanup -> showCleanup(target, state, invocation.action)
            is Invocation.Update -> runUpdate(target, state, invocation.action)
            Invocation.Help -> showHelp(target, state)
            Invocation.Reload -> reloadConfiguration(target, state)
            is Invocation.Removed ->
                target.sendMessage(
                    state.messages.render(
                        "command.removed",
                        mapOf("verb" to invocation.verb, "replacement" to invocation.replacement),
                    ),
                )
            is Invocation.Invalid -> target.sendMessage(renderInvalid(state, invocation))
        }
        return true
    }

    fun complete(
        target: CommandTarget,
        args: Array<out String>,
    ): List<String> {
        if (args.isEmpty()) return emptyList()
        val devices =
            deviceAdministration
                ?.list()
                .orEmpty()
                .map { device ->
                    CompletionDevice(
                        name = device.name,
                        enabled = device.enabled,
                        slots = device.outputCount,
                        placedSlots =
                            device.outputs
                                .filterNot { it.unplaced }
                                .map { it.bitIndex }
                                .toSet(),
                    )
                }
        // Short references are what an operator can retype; a colliding prefix
        // falls back to the full UUID so completion never offers an ambiguous one.
        val jobs = cleanupAdministration?.list().orEmpty()
        val byShort = jobs.groupBy { shortId(it.id) }
        val jobIds = jobs.map { job -> if (byShort.getValue(shortId(job.id)).size == 1) shortId(job.id) else job.id.toString() }
        return CommandCompletion.complete(args, devices, jobIds) { permission -> target.hasPermission(permission) }
    }

    private fun showOverview(
        target: CommandTarget,
        state: RuntimeState,
    ) {
        if (!target.hasPermission(COMMAND_PERMISSION)) return sendNoPermission(target, state)
        val snapshot = state.timeService.snapshot()
        target.sendMessage(
            state.messages.render(
                "command.now",
                mapOf(
                    "datetime" to state.timeService.format(snapshot, state.configuration.commandFormat),
                    "timezone" to state.configuration.zoneId.id,
                ),
            ),
        )
        if (!target.hasPermission(VIEW_PERMISSION)) return
        val administration = deviceAdministration ?: return
        val devices = administration.list()
        if (devices.isEmpty()) {
            // A viewer cannot create anything, so do not tell them to.
            val key = if (target.hasPermission(EDIT_PERMISSION)) "command.overview.empty" else "command.overview.empty-viewer"
            target.sendMessage(state.messages.render(key))
        } else {
            target.sendMessage(
                state.messages.render("command.overview.header", mapOf("count" to devices.size.toString())),
            )
            devices.forEach { device ->
                val unplaced = device.unplacedOutputs.size
                val extra =
                    if (unplaced > 0) {
                        state.messages.render("command.overview.unplaced", mapOf("count" to unplaced.toString()))
                    } else {
                        ""
                    }
                target.sendMessage(
                    state.messages.render(
                        "command.overview.item",
                        mapOf(
                            "state" to deviceStateLabel(state, device.enabled),
                            "name" to device.name,
                            "resolution" to device.resolution.label,
                            "count" to device.outputCount.toString(),
                            "extra" to extra,
                        ),
                    ),
                )
            }
        }
        val pending = state.cleanupJobs.size
        if (pending > 0) {
            target.sendMessage(
                state.messages.render("command.overview.cleanup-hint", mapOf("count" to pending.toString())),
            )
        }
    }

    private fun showDevice(
        target: CommandTarget,
        state: RuntimeState,
        name: String,
    ) {
        if (!target.hasPermission(VIEW_PERMISSION)) return sendNoPermission(target, state)
        val administration = deviceAdministration ?: return sendUnavailable(target, state)
        val device = resolve(target, state, administration, name) ?: return
        target.sendMessage(state.messages.render("command.device.header", mapOf("name" to device.name)))
        target.sendMessage(
            state.messages.render("command.device.state-line", mapOf("state" to deviceStateLabel(state, device.enabled))),
        )
        target.sendMessage(state.messages.render("command.device.world", mapOf("world" to device.worldName)))
        target.sendMessage(
            state.messages.render(
                "command.device.resolution",
                mapOf("resolution" to device.resolution.label, "count" to device.outputCount.toString()),
            ),
        )
        target.sendMessage(
            state.messages.render("command.device.outputs", mapOf("count" to device.outputCount.toString())),
        )
        device.outputs.forEach { output ->
            val placeholders =
                mapOf(
                    "bit" to output.bitIndex.toString(),
                    "x" to output.x.toString(),
                    "y" to output.y.toString(),
                    "z" to output.z.toString(),
                    "name" to device.name,
                )
            val key = if (output.unplaced) "command.device.output-unplaced" else "command.device.output"
            target.sendMessage(state.messages.render(key, placeholders))
        }
        sendDeviceHint(target, state, device)
    }

    /**
     * Offers only the actions the sender may actually run; a view-only player gets a
     * sentence instead of four commands that all end in "no permission".
     */
    private fun sendDeviceHint(
        target: CommandTarget,
        state: RuntimeState,
        device: RedstoneDevice,
    ) {
        val placeholders = mapOf("name" to device.name)
        val actions =
            buildList {
                if (target.hasPermission(TOGGLE_PERMISSION)) {
                    add(state.messages.render("command.device.hint-toggle", placeholders))
                }
                if (target.hasPermission(EDIT_PERMISSION)) {
                    add(state.messages.render("command.device.hint-place", placeholders))
                }
                if (target.hasPermission(RETIRE_PERMISSION)) {
                    add(state.messages.render("command.device.hint-remove", placeholders))
                }
            }
        if (actions.isEmpty()) {
            target.sendMessage(state.messages.render("command.device.hint-viewer"))
            return
        }
        target.sendMessage(
            state.messages.render("command.device.hint", mapOf("actions" to actions.joinToString(" &7· "))),
        )
    }

    private fun createDevice(
        target: CommandTarget,
        state: RuntimeState,
        invocation: Invocation.Create,
    ) {
        if (!target.hasPermission(EDIT_PERMISSION)) return sendNoPermission(target, state)
        val administration = deviceAdministration ?: return sendUnavailable(target, state)
        val spec = invocation.spec
        // A clock is built in the world the builder stands in, so `create` is a
        // player command; `at` only replaces the origin, not the world.
        val placement = target.placement
        if (placement == null) {
            target.sendMessage(state.messages.render("command.create.placement-required"))
            return
        }
        val origin: Coordinates =
            spec.at?.let { input -> resolveCoordinates(target, state, input) ?: return }
                ?: Coordinates(placement.x, placement.y, placement.z)
        val worldName = placement.worldName
        val axis = spec.facing ?: placement?.axis ?: LayoutAxis.X_PLUS
        val outputs =
            runCatching { DeviceLayout.DEFAULT.outputs(spec.resolution, axis, origin.x, origin.y, origin.z) }
                .getOrElse {
                    target.sendMessage(
                        state.messages.render(
                            "command.create.invalid-coordinate",
                            mapOf("value" to "${origin.x} ${origin.y} ${origin.z}"),
                        ),
                    )
                    return
                }
        val demoBlocks =
            if (spec.mode == CreateMode.DISPLAY) DeviceDemo.display(axis, outputs) else emptyList()
        val effectiveOutputs = if (spec.mode == CreateMode.MANUAL) outputs.map { it.copy(unplaced = true) } else outputs
        if (!acquireEditSlot(target, state)) return

        runCatching {
            administration.create(
                DeviceCreateRequest(
                    name = invocation.name,
                    worldName = worldName,
                    resolution = spec.resolution,
                    outputs = effectiveOutputs,
                    demoBlocks = demoBlocks,
                    enabled = spec.mode != CreateMode.MANUAL,
                ),
            )
        }.fold(
            onSuccess = { device ->
                logger?.info(
                    "RealTime clock '${device.name}' (${device.id}) created by ${target.actorName}: " +
                        "${device.worldName} ${device.resolution.label} ${device.outputCount} slots + " +
                        "${device.demoBlocks.size} display blocks, enabled=${device.enabled}",
                )
                target.sendMessage(
                    state.messages.render(
                        "command.create.built",
                        mapOf(
                            "name" to device.name,
                            "resolution" to device.resolution.label,
                            "count" to device.outputCount.toString(),
                            "display" to device.demoBlocks.size.toString(),
                            "state" to deviceStateLabel(state, device.enabled),
                        ),
                    ),
                )
                if (spec.mode == CreateMode.MANUAL) {
                    target.sendMessage(
                        state.messages.render(
                            "command.create.manual-hint",
                            mapOf("name" to device.name, "max" to (device.outputCount - 1).toString()),
                        ),
                    )
                }
                warnIfRedstoneDisabled(target, state)
            },
            onFailure = { exception -> sendEditFailure(target, state, exception) },
        )
    }

    private fun toggleDevice(
        target: CommandTarget,
        state: RuntimeState,
        invocation: Invocation.Toggle,
    ) {
        if (!target.hasPermission(TOGGLE_PERMISSION)) return sendNoPermission(target, state)
        val administration = deviceAdministration ?: return sendUnavailable(target, state)
        val device = resolve(target, state, administration, invocation.name) ?: return
        runCatching { administration.setEnabled(device.id, invocation.enabled) }.fold(
            onSuccess = { updated ->
                target.sendMessage(
                    state.messages.render(
                        if (invocation.enabled) "command.toggle.enabled" else "command.toggle.disabled",
                        mapOf("name" to updated.name),
                    ),
                )
                if (invocation.enabled) warnIfRedstoneDisabled(target, state)
            },
            onFailure = { exception ->
                if (exception is DeviceIncompleteException) {
                    target.sendMessage(
                        state.messages.render(
                            "command.toggle.incomplete",
                            mapOf("count" to exception.unplaced.toString(), "name" to device.name),
                        ),
                    )
                } else {
                    sendFailure(target, state, exception)
                }
            },
        )
    }

    private fun placeSlot(
        target: CommandTarget,
        state: RuntimeState,
        invocation: Invocation.Place,
    ) {
        if (!target.hasPermission(EDIT_PERMISSION)) return sendNoPermission(target, state)
        val administration = deviceAdministration ?: return sendUnavailable(target, state)
        val device = resolve(target, state, administration, invocation.name) ?: return
        val coordinates =
            invocation.coordinates?.let { input -> resolveCoordinates(target, state, input) ?: return }
                ?: run {
                    val placement = target.placement
                    if (placement == null) {
                        target.sendMessage(state.messages.render("command.create.placement-required"))
                        return
                    }
                    if (!placement.worldName.equals(device.worldName, ignoreCase = true)) {
                        target.sendMessage(
                            state.messages.render(
                                "command.place.world-mismatch",
                                mapOf("world" to device.worldName, "current" to placement.worldName),
                            ),
                        )
                        return
                    }
                    Coordinates(placement.x, placement.y, placement.z)
                }
        val slot = invocation.slot ?: return
        val previous = device.outputs.firstOrNull { it.bitIndex == slot }
        if (!acquireEditSlot(target, state)) return
        // Slots move while the clock is off so nothing keeps writing the old spot;
        // doing that step here is the same as asking for `off` first, minus the error.
        val wasEnabled = device.enabled
        if (wasEnabled) {
            runCatching { administration.setEnabled(device.id, false) }.onFailure { exception ->
                sendFailure(target, state, exception)
                return
            }
            target.sendMessage(state.messages.render("command.place.auto-disabled"))
        }
        // The teaching display belongs to the layout `create` built; moving a slot
        // makes the layout hand-made, so clear it before the record changes.
        val hadDisplay = device.demoBlocks.isNotEmpty()
        if (hadDisplay) devicePlacement?.clearDisplay(device.id)

        runCatching { administration.setOutput(device.id, slot, coordinates.x, coordinates.y, coordinates.z) }.fold(
            onSuccess = { updated ->
                val placed = updated.outputs.first { it.bitIndex == slot }
                logger?.info(
                    "RealTime clock '${updated.name}' (${updated.id}) slot $slot placed at " +
                        "${coordinates.x},${coordinates.y},${coordinates.z} by ${target.actorName}",
                )
                // Show the lectern right away: seeing it (and which way it looks) is
                // the point of placing a slot by hand.
                devicePlacement?.placeSlotNow(
                    deviceId = updated.id,
                    slot = placed,
                    previous = previous,
                    facing = target.placement?.lecternFacing,
                )
                target.sendMessage(
                    state.messages.render(
                        "command.place.success",
                        mapOf(
                            "bit" to slot.toString(),
                            "x" to coordinates.x.toString(),
                            "y" to coordinates.y.toString(),
                            "z" to coordinates.z.toString(),
                        ),
                    ),
                )
                if (hadDisplay) target.sendMessage(state.messages.render("command.place.display-cleared"))
                warnIfRedstoneDisabled(target, state)
            },
            onFailure = { exception -> sendEditFailure(target, state, exception, device.name) },
        )
    }

    private fun removeDevice(
        target: CommandTarget,
        state: RuntimeState,
        invocation: Invocation.Remove,
    ) {
        if (!target.hasPermission(RETIRE_PERMISSION)) return sendNoPermission(target, state)
        val administration = deviceAdministration ?: return sendUnavailable(target, state)
        val retirement = deviceRetirement ?: return sendUnavailable(target, state)
        val device = resolve(target, state, administration, invocation.name) ?: return
        // `retire` refuses an enabled clock; turning it off first is the same two
        // steps an operator would run, minus the second error. Disabling never fails
        // on an incomplete clock, and the retirement itself still re-checks.
        val wasEnabled = device.enabled
        if (wasEnabled) {
            runCatching { administration.setEnabled(device.id, false) }.onFailure { exception ->
                sendFailure(target, state, exception)
                return
            }
            logger?.info(
                "RealTime clock '${device.name}' (${device.id}) disabled automatically before retirement " +
                    "by ${target.actorName}",
            )
        }
        runCatching { retirement.retire(device.id) }.fold(
            onSuccess = { job ->
                target.sendMessage(
                    state.messages.render(
                        if (wasEnabled) "command.remove.success-auto" else "command.remove.success",
                        mapOf("name" to device.name, "job" to shortId(job.id)),
                    ),
                )
            },
            onFailure = { exception ->
                when (exception) {
                    is DeviceMustBeDisabledException ->
                        target.sendMessage(
                            state.messages.render("command.remove.must-disable", mapOf("name" to device.name)),
                        )
                    is DeviceNotFoundException ->
                        target.sendMessage(
                            state.messages.render("command.remove.not-found", mapOf("name" to device.name)),
                        )
                    else -> sendFailure(target, state, exception)
                }
            },
        )
    }

    private fun showStatus(
        target: CommandTarget,
        state: RuntimeState,
    ) {
        if (!target.hasPermission(VIEW_PERMISSION)) return sendNoPermission(target, state)
        target.sendMessage(state.messages.render("command.info.header"))
        target.sendMessage(state.messages.render("command.info.version", mapOf("version" to pluginVersion)))
        target.sendMessage(
            state.messages.render("command.info.timezone", mapOf("timezone" to state.configuration.zoneId.id)),
        )
        target.sendMessage(
            state.messages.render("command.info.locale", mapOf("locale" to state.configuration.locale.toLanguageTag())),
        )
        target.sendMessage(
            state.messages.render(
                "command.info.redstone-enabled",
                mapOf("enabled" to state.redstoneConfiguration.enabled.toString()),
            ),
        )
        val diagnostics = deviceDiagnostics
        if (diagnostics == null) {
            target.sendMessage(state.messages.render("command.unavailable"))
        } else {
            val snapshot = diagnostics.snapshot()
            target.sendMessage(
                state.messages.render(
                    "command.status.devices",
                    mapOf(
                        "configured" to snapshot.configuredDevices.toString(),
                        "enabled" to snapshot.enabledDevices.toString(),
                        "outputs" to snapshot.configuredOutputs.toString(),
                    ),
                ),
            )
            target.sendMessage(
                state.messages.render(
                    "command.status.checks",
                    mapOf(
                        "checks" to snapshot.outputChecks.toString(),
                        "unloaded" to snapshot.unloadedChunkSkips.toString(),
                        "stale" to snapshot.staleOutputUpdates.toString(),
                    ),
                ),
            )
            target.sendMessage(
                state.messages.render(
                    "command.status.outcomes",
                    mapOf(
                        "changed" to snapshot.powerChanges.toString(),
                        "unchanged" to snapshot.unchangedOutputs.toString(),
                        "invalid" to snapshot.invalidOutputBlocks.toString(),
                        "failures" to snapshot.writeFailures.toString(),
                    ),
                ),
            )
            if (snapshot.demoBlocksPlaced > 0 || snapshot.demoBlocksCleared > 0) {
                target.sendMessage(
                    state.messages.render(
                        "command.status.display",
                        mapOf(
                            "placed" to snapshot.demoBlocksPlaced.toString(),
                            "cleared" to snapshot.demoBlocksCleared.toString(),
                        ),
                    ),
                )
            }
            target.sendMessage(
                state.messages.render(
                    "command.status.analog",
                    mapOf(
                        "lecterns" to snapshot.lecternPlacements.toString(),
                        "books" to snapshot.bookWrites.toString(),
                    ),
                ),
            )
        }
        updateAdministration?.let { administration ->
            target.sendMessage(renderUpdateStatus(state, administration.status()))
        }
        val legacy = skippedLegacyDevices()
        if (legacy.isNotEmpty()) {
            target.sendMessage(
                state.messages.render(
                    "command.status.ignored",
                    mapOf("count" to legacy.size.toString(), "names" to legacy.joinToString("; ")),
                ),
            )
        }
    }

    private fun runUpdate(
        target: CommandTarget,
        state: RuntimeState,
        action: CommandSyntax.UpdateAction,
    ) {
        if (!target.hasPermission(UPDATE_PERMISSION)) return sendNoPermission(target, state)
        val administration = updateAdministration ?: return sendUnavailable(target, state)
        when (action) {
            CommandSyntax.UpdateAction.CHECK -> {
                target.sendMessage(state.messages.render("command.update.checking"))
                administration.checkNow { outcome -> target.runOnOwner { reportUpdate(target, state, outcome) } }
            }
            CommandSyntax.UpdateAction.DOWNLOAD -> {
                target.sendMessage(state.messages.render("command.update.downloading"))
                administration.download { outcome -> target.runOnOwner { reportUpdate(target, state, outcome) } }
            }
        }
    }

    /**
     * Renders the updater result. The callback arrives from the updater's async
     * thread, but [CommandTarget.runOnOwner] has already moved it back to where the
     * sender may be touched.
     */
    private fun reportUpdate(
        target: CommandTarget,
        state: RuntimeState,
        outcome: UpdateOutcome,
    ) {
        val message =
            when (outcome) {
                is UpdateOutcome.Checked -> renderUpdateStatus(state, outcome.status)
                is UpdateOutcome.Installed ->
                    state.messages.render(
                        "command.update.downloaded",
                        mapOf(
                            "version" to outcome.version.normalized(),
                            "file" to outcome.file.toString(),
                            "bytes" to outcome.bytes.toString(),
                        ),
                    )
                is UpdateOutcome.Refused ->
                    state.messages.render("command.update.refused", mapOf("reason" to outcome.reason))
            }
        target.sendMessage(message)
    }

    /** One line for `/rtime status` and for the check result; the same mapping both places. */
    private fun renderUpdateStatus(
        state: RuntimeState,
        status: UpdateStatus,
    ): String =
        when (status) {
            is UpdateStatus.Disabled ->
                state.messages.render("command.update.disabled", mapOf("reason" to status.reason))
            UpdateStatus.Idle -> state.messages.render("command.update.idle")
            UpdateStatus.Checking -> state.messages.render("command.update.checking")
            is UpdateStatus.UpToDate ->
                state.messages.render("command.update.latest", mapOf("version" to status.current.normalized()))
            is UpdateStatus.Available ->
                state.messages.render(
                    "command.update.available",
                    mapOf(
                        "version" to status.manifest.version.normalized(),
                        "current" to pluginVersion,
                        "source" to status.manifest.source.configValue,
                    ),
                )
            is UpdateStatus.Downloaded ->
                state.messages.render(
                    "command.update.pending",
                    mapOf(
                        "version" to status.manifest.version.normalized(),
                        "file" to status.file.toString(),
                    ),
                )
            is UpdateStatus.Failed ->
                state.messages.render("command.update.failed", mapOf("reason" to status.reason))
        }

    private fun showCleanup(
        target: CommandTarget,
        state: RuntimeState,
        action: CleanupAction,
    ) {
        val administration = cleanupAdministration ?: return sendUnavailable(target, state)
        when (action) {
            CleanupAction.List -> {
                if (!target.hasPermission(VIEW_PERMISSION)) return sendNoPermission(target, state)
                val jobs = administration.list()
                if (jobs.isEmpty()) {
                    target.sendMessage(state.messages.render("command.cleanup.empty"))
                    return
                }
                target.sendMessage(
                    state.messages.render("command.cleanup.header", mapOf("count" to jobs.size.toString())),
                )
                jobs.forEach { job ->
                    target.sendMessage(
                        state.messages.render(
                            "command.cleanup.item",
                            mapOf(
                                "name" to job.deviceName,
                                "id" to shortId(job.id),
                                "world" to job.worldName,
                                "pending" to
                                    (
                                        job.outputs.count { it.status == DeviceCleanupStatus.PENDING } +
                                            job.display.count { it.status == DeviceCleanupStatus.PENDING }
                                    ).toString(),
                                "attention" to
                                    (
                                        job.outputs.count { it.status == DeviceCleanupStatus.NEEDS_ATTENTION } +
                                            job.display.count { it.status == DeviceCleanupStatus.NEEDS_ATTENTION }
                                    ).toString(),
                            ),
                        ),
                    )
                }
            }
            is CleanupAction.Retry -> {
                if (!target.hasPermission(RETIRE_PERMISSION)) return sendNoPermission(target, state)
                val id = resolveCleanupJob(target, state, administration, action.reference) ?: return
                runCatching { administration.retry(id) }.fold(
                    onSuccess = { job ->
                        target.sendMessage(
                            state.messages.render("command.cleanup.retry-success", mapOf("id" to shortId(job.id))),
                        )
                    },
                    onFailure = { exception -> sendCleanupFailure(target, state, action.reference, exception) },
                )
            }
            is CleanupAction.Dismiss -> {
                if (!target.hasPermission(RETIRE_PERMISSION)) return sendNoPermission(target, state)
                val id = resolveCleanupJob(target, state, administration, action.reference) ?: return
                runCatching { administration.dismiss(id) }.fold(
                    onSuccess = { job ->
                        logger?.info(
                            "RealTime cleanup job ${job.id} of clock '${job.deviceName}' dismissed by " +
                                "${target.actorName}: " +
                                "${job.outputs.count { it.status == DeviceCleanupStatus.NEEDS_ATTENTION }} slot(s) and " +
                                "${job.display.count { it.status == DeviceCleanupStatus.NEEDS_ATTENTION }} display " +
                                "block(s) left as they are",
                        )
                        target.sendMessage(
                            state.messages.render(
                                "command.cleanup.dismiss-success",
                                mapOf("id" to shortId(job.id), "name" to job.deviceName),
                            ),
                        )
                    },
                    onFailure = { exception ->
                        if (exception is DeviceCleanupJobHasPendingOutputsException) {
                            target.sendMessage(
                                state.messages.render(
                                    "command.cleanup.dismiss-has-pending",
                                    mapOf("id" to action.reference),
                                ),
                            )
                        } else {
                            sendCleanupFailure(target, state, action.reference, exception)
                        }
                    },
                )
            }
        }
    }

    private fun sendCleanupFailure(
        target: CommandTarget,
        state: RuntimeState,
        reference: String,
        exception: Throwable,
    ) {
        val key =
            if (exception is DeviceCleanupJobNotFoundException) {
                "command.cleanup.not-found"
            } else {
                "command.cleanup.error"
            }
        target.sendMessage(
            state.messages.render(
                key,
                mapOf("id" to reference, "reason" to (exception.message ?: "unknown error")),
            ),
        )
    }

    private fun showHelp(
        target: CommandTarget,
        state: RuntimeState,
    ) {
        target.sendMessage(state.messages.render("command.help.header"))
        HELP_LINES.forEach { (key, syntaxKey) ->
            target.sendMessage(state.messages.render(key, mapOf("usage" to state.messages.render(syntaxKey))))
        }
        target.sendMessage(state.messages.render("command.help.footer"))
    }

    private fun reloadConfiguration(
        target: CommandTarget,
        previousState: RuntimeState,
    ) {
        if (!target.hasPermission(ADMIN_PERMISSION)) return sendNoPermission(target, previousState)
        reload().fold(
            onSuccess = { newState -> target.sendMessage(newState.messages.render("command.reload.success")) },
            onFailure = { exception ->
                target.sendMessage(
                    previousState.messages.render(
                        "command.reload.failure",
                        mapOf("reason" to (exception.message ?: "unknown error")),
                    ),
                )
            },
        )
    }

    /**
     * Resolves `~` offsets against the same anchor the player-only forms already use
     * (the aimed block, or the block under the sender). Absolute input never needs
     * the sender, which is why the parser can stay pure.
     */
    private fun resolveCoordinates(
        target: CommandTarget,
        state: RuntimeState,
        input: CoordinateInput,
    ): Coordinates? {
        val anchor = target.placement
        if (input.needsSender && anchor == null) {
            target.sendMessage(state.messages.render("command.coordinates.relative-requires-player"))
            return null
        }

        fun resolve(
            axis: Axis,
            base: Int,
        ): Int =
            when (axis) {
                is Axis.Absolute -> axis.value
                is Axis.Relative -> base + axis.offset
            }

        return Coordinates(
            x = resolve(input.x, anchor?.x ?: 0),
            y = resolve(input.y, anchor?.y ?: 0),
            z = resolve(input.z, anchor?.z ?: 0),
        )
    }

    /**
     * Finds the queued job a typed reference points at: a full UUID or a unique
     * prefix of it, with or without dashes.
     *
     * Reports ambiguity instead of guessing, so a short prefix can never act on the
     * wrong clock.
     */
    private fun resolveCleanupJob(
        target: CommandTarget,
        state: RuntimeState,
        administration: DeviceCleanupAdministration,
        reference: String,
    ): UUID? {
        val wanted = CommandSyntax.normalizeCleanupReference(reference)
        val matches =
            administration.list().filter { job ->
                CommandSyntax.normalizeCleanupReference(job.id.toString()).startsWith(wanted)
            }
        return when (matches.size) {
            1 -> matches.single().id
            0 -> {
                target.sendMessage(state.messages.render("command.cleanup.not-found", mapOf("id" to reference)))
                null
            }
            else -> {
                target.sendMessage(
                    state.messages.render(
                        "command.cleanup.ambiguous",
                        mapOf("reference" to reference, "count" to matches.size.toString()),
                    ),
                )
                null
            }
        }
    }

    /** How a job id is shown: eight hex digits, which the commands accept back. */
    private fun shortId(id: UUID): String = id.toString().take(SHORT_ID_LENGTH)

    /** True for the invocations that place, move or retire blocks. */
    private fun Invocation.writesDevices(): Boolean =
        when (this) {
            is Invocation.Create, is Invocation.Toggle, is Invocation.Place, is Invocation.Remove -> true
            is Invocation.Cleanup -> action !is CleanupAction.List
            else -> false
        }

    /** Renders a parse error, resolving the verb's syntax line for the generic usage error. */
    private fun renderInvalid(
        state: RuntimeState,
        invocation: Invocation.Invalid,
    ): String {
        val placeholders =
            invocation.usageKey
                ?.let { invocation.placeholders + ("usage" to state.messages.render(it)) }
                ?: invocation.placeholders
        return state.messages.render(invocation.key, placeholders)
    }

    /** Resolves a clock by name; names are unique, so there is no ambiguity left. */
    private fun resolve(
        target: CommandTarget,
        state: RuntimeState,
        administration: DeviceAdministration,
        name: String,
    ): RedstoneDevice? {
        val matches = administration.list().filter { it.name.equals(name, ignoreCase = true) }
        if (matches.size == 1) return matches.single()
        val key = if (matches.isEmpty()) "command.not-found" else "command.ambiguous"
        target.sendMessage(
            state.messages.render(key, mapOf("name" to name, "count" to matches.size.toString())),
        )
        if (matches.isEmpty()) {
            // A typo reads like a clock name; offer the spelling it probably meant.
            val suggestion = CommandSyntax.suggestVerbFor(name)
            val syntaxKey = suggestion?.let { CommandSyntax.SYNTAX_KEYS[it] }
            if (syntaxKey != null) {
                target.sendMessage(
                    state.messages.render("command.not-found-hint", mapOf("usage" to state.messages.render(syntaxKey))),
                )
            }
        }
        return null
    }

    private fun acquireEditSlot(
        target: CommandTarget,
        state: RuntimeState,
    ): Boolean {
        val actor = target.actorId ?: return true
        val cooldown = state.redstoneConfiguration.limits.editCooldownSeconds
        if (cooldown <= 0) return true
        val now = nowMillis()
        val previous = lastEditAt[actor]
        if (previous != null) {
            val remaining = cooldown * 1000L - (now - previous)
            if (remaining > 0) {
                target.sendMessage(
                    state.messages.render(
                        "command.retry",
                        mapOf("seconds" to ((remaining + 999) / 1000).toString()),
                    ),
                )
                return false
            }
        }
        lastEditAt[actor] = now
        return true
    }

    private fun sendEditFailure(
        target: CommandTarget,
        state: RuntimeState,
        exception: Throwable,
        name: String? = null,
    ) {
        val message =
            when (exception) {
                is DeviceNameTakenException ->
                    state.messages.render("command.create.duplicate-name", mapOf("name" to exception.name))
                is DeviceLimitReachedException ->
                    state.messages.render("command.create.limit", mapOf("limit" to exception.limit.toString()))
                is DeviceAreaNotAllowedException ->
                    state.messages.render(
                        "command.create.area",
                        mapOf(
                            "world" to exception.worldName,
                            "x" to exception.x.toString(),
                            "z" to exception.z.toString(),
                        ),
                    )
                is DeviceOutputConflictException ->
                    state.messages.render(
                        "command.create.conflict",
                        mapOf(
                            "x" to exception.x.toString(),
                            "y" to exception.y.toString(),
                            "z" to exception.z.toString(),
                        ),
                    )
                is DeviceOutputIndexException ->
                    state.messages.render(
                        "command.place.index",
                        mapOf("bit" to exception.bitIndex.toString(), "max" to exception.maxIndex.toString()),
                    )
                is DeviceMustBeDisabledException ->
                    state.messages.render(
                        "command.place.must-disable",
                        name?.let { mapOf("name" to it) }.orEmpty(),
                    )
                is DeviceNotFoundException ->
                    state.messages.render("command.not-found", mapOf("name" to exception.message.orEmpty()))
                else ->
                    state.messages.render(
                        "command.error",
                        mapOf("reason" to (exception.message ?: "unknown error")),
                    )
            }
        target.sendMessage(message)
    }

    private fun sendFailure(
        target: CommandTarget,
        state: RuntimeState,
        exception: Throwable,
    ) {
        if (exception is DeviceNotFoundException) {
            target.sendMessage(state.messages.render("command.not-found", mapOf("name" to exception.message.orEmpty())))
            return
        }
        target.sendMessage(
            state.messages.render("command.error", mapOf("reason" to (exception.message ?: "unknown error"))),
        )
    }

    private fun deviceStateLabel(
        state: RuntimeState,
        enabled: Boolean,
    ): String = state.messages.render(if (enabled) "command.device.state-enabled" else "command.device.state-disabled")

    /**
     * Warns when the redstone module is off: the command succeeds, but nothing is
     * ever written, which otherwise looks like a broken plugin.
     */
    private fun warnIfRedstoneDisabled(
        target: CommandTarget,
        state: RuntimeState,
    ) {
        if (state.redstoneConfiguration.enabled) return
        target.sendMessage(state.messages.render("command.warn.redstone-disabled"))
    }

    private fun sendNoPermission(
        target: CommandTarget,
        state: RuntimeState,
    ) {
        target.sendMessage(state.messages.render("command.no-permission"))
    }

    private fun sendUnavailable(
        target: CommandTarget,
        state: RuntimeState,
    ) {
        target.sendMessage(state.messages.render("command.unavailable"))
    }

    companion object {
        const val COMMAND_PERMISSION = "realtime.command"
        const val VIEW_PERMISSION = "realtime.device.view"
        const val TOGGLE_PERMISSION = "realtime.device.toggle"
        const val EDIT_PERMISSION = "realtime.device.edit"
        const val RETIRE_PERMISSION = "realtime.device.retire"
        const val ADMIN_PERMISSION = "realtime.admin"
        const val UPDATE_PERMISSION = "realtime.update"

        /** How much of a cleanup job id is shown (and accepted) as a short reference. */
        const val SHORT_ID_LENGTH = 8

        private val HELP_LINES =
            listOf(
                "command.help.time" to CommandSyntax.OVERVIEW_SYNTAX_KEY,
                "command.help.device" to CommandSyntax.DEVICE_SYNTAX_KEY,
                "command.help.create" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.CREATE),
                "command.help.toggle" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.ON),
                "command.help.place" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.PLACE),
                "command.help.remove" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.REMOVE),
                "command.help.status" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.STATUS),
                "command.help.cleanup" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.CLEANUP),
                "command.help.update" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.UPDATE),
                "command.help.reload" to CommandSyntax.SYNTAX_KEYS.getValue(CommandSyntax.RELOAD),
            )
    }
}
