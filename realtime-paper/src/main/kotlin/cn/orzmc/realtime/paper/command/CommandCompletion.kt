package cn.orzmc.realtime.paper.command

import cn.orzmc.realtime.core.device.OutputResolution
import java.util.Locale

/** One clock as tab completion needs to see it. */
data class CompletionDevice(
    val name: String,
    val enabled: Boolean,
    val slots: Int,
    /** Slots that already have a position; `place` suggests the others first. */
    val placedSlots: Set<Int> = emptySet(),
)

/**
 * Tab completion for `/rtime`, written as a pure function of the arguments, the
 * clocks and the sender's permissions.
 *
 * Completion mirrors the grammar: the first token is a fixed verb list, `create`
 * completes its option keywords and their values, and every verb that takes a clock
 * completes clock names before anything else. Clock names are dynamic data and must
 * never be added to the top-level verb list (`max-devices` can be 50 and would grow
 * the list without bound); `/rtime <name>` remains accepted when typed by hand.
 * Suggestions are filtered by the same permission the command itself checks, so
 * completion never offers something that would be refused.
 */
object CommandCompletion {
    private val FACINGS = listOf("north", "south", "east", "west")

    fun complete(
        args: Array<out String>,
        devices: List<CompletionDevice>,
        cleanupJobIds: List<String>,
        hasPermission: (String) -> Boolean,
    ): List<String> {
        if (args.isEmpty()) return emptyList()
        val raw = args.last()
        val typed = args.dropLast(1)

        fun matching(options: List<String>): List<String> = options.filter { it.startsWith(raw, ignoreCase = true) }

        fun deviceNames(): List<String> = devices.map { it.name }

        if (typed.isEmpty()) {
            val verbs =
                buildList {
                    if (hasPermission(RealTimeCommandHandler.EDIT_PERMISSION)) {
                        add(CommandSyntax.CREATE)
                        add(CommandSyntax.BOARD)
                        add(CommandSyntax.PLACE)
                    }
                    if (hasPermission(RealTimeCommandHandler.TOGGLE_PERMISSION)) {
                        add(CommandSyntax.ON)
                        add(CommandSyntax.OFF)
                    }
                    if (hasPermission(RealTimeCommandHandler.RETIRE_PERMISSION)) add(CommandSyntax.REMOVE)
                    if (hasPermission(RealTimeCommandHandler.VIEW_PERMISSION)) {
                        add(CommandSyntax.STATUS)
                        add(CommandSyntax.CLEANUP)
                    }
                    if (hasPermission(RealTimeCommandHandler.UPDATE_PERMISSION)) add(CommandSyntax.UPDATE)
                    if (hasPermission(RealTimeCommandHandler.ADMIN_PERMISSION)) add(CommandSyntax.RELOAD)
                    add(CommandSyntax.HELP)
                }
            return matching(verbs)
        }

        return when (val verb = typed[0].lowercase(Locale.ROOT)) {
            CommandSyntax.CREATE ->
                if (hasPermission(RealTimeCommandHandler.EDIT_PERMISSION)) {
                    createCandidates(typed.drop(1), raw) { matching(it) }
                } else {
                    emptyList()
                }
            CommandSyntax.BOARD ->
                if (hasPermission(RealTimeCommandHandler.EDIT_PERMISSION)) {
                    boardCandidates(typed.drop(1), raw) { matching(it) }
                } else {
                    emptyList()
                }
            CommandSyntax.ON, CommandSyntax.OFF ->
                if (typed.size == 1 && hasPermission(RealTimeCommandHandler.TOGGLE_PERMISSION)) {
                    matching(deviceNames())
                } else {
                    emptyList()
                }
            CommandSyntax.REMOVE ->
                if (typed.size == 1 && hasPermission(RealTimeCommandHandler.RETIRE_PERMISSION)) {
                    matching(deviceNames())
                } else {
                    emptyList()
                }
            CommandSyntax.PLACE -> {
                if (!hasPermission(RealTimeCommandHandler.EDIT_PERMISSION)) return emptyList()
                if (typed.size == 1) return matching(deviceNames())
                // Slot, then three coordinates: offer the `~` shorthand the way
                // vanilla `setblock` does instead of leaving the token blank.
                if (typed.size in 3..5) return matching(listOf(RELATIVE))
                if (typed.size > 5) return emptyList()
                val device = devices.firstOrNull { it.name.equals(typed[1], ignoreCase = true) } ?: return emptyList()
                // Offer the slots that still need a position first; once every slot has
                // one, all slots are offered so a placed one can be moved.
                val missing = (0 until device.slots).filter { it !in device.placedSlots }
                val slots = missing.ifEmpty { (0 until device.slots).toList() }
                matching(slots.map { it.toString() })
            }
            CommandSyntax.UPDATE ->
                if (typed.size == 1 && hasPermission(RealTimeCommandHandler.UPDATE_PERMISSION)) {
                    matching(listOf(CommandSyntax.UPDATE_CHECK, CommandSyntax.UPDATE_DOWNLOAD))
                } else {
                    emptyList()
                }
            CommandSyntax.CLEANUP -> {
                if (!hasPermission(RealTimeCommandHandler.VIEW_PERMISSION)) return emptyList()
                if (typed.size == 1) return matching(listOf(RETRY, DISMISS))
                if (typed.size != 2) return emptyList()
                if (!typed[1].equals(RETRY, true) && !typed[1].equals(DISMISS, true)) return emptyList()
                if (!hasPermission(RealTimeCommandHandler.RETIRE_PERMISSION)) return emptyList()
                matching(cleanupJobIds)
            }
            else -> emptyList()
        }
    }

    /**
     * `create` takes the clock name first, so only its options are completed.
     *
     * Three rules keep the suggestions on the next legal step: coordinates after
     * `at` suppress everything until the triple is complete, `facing` suggests its
     * four compass values, and options already on the line are not offered again
     * (the parser would report a duplicate).
     */
    private fun createCandidates(
        rest: List<String>,
        raw: String,
        matching: (List<String>) -> List<String>,
    ): List<String> {
        if (rest.isEmpty()) return emptyList()
        val options = rest.drop(1).map { it.lowercase(Locale.ROOT) }
        val atIndex = options.indexOfLast { it == AT }
        if (atIndex >= 0 && options.size - atIndex - 1 < 3) return matching(listOf(RELATIVE))
        if (options.lastOrNull() == FACING) return matching(FACINGS)

        val used = options.toSet()
        val reused = used.any { it == OutputResolution.MINUTE.configValue || it == OutputResolution.SECOND.configValue }
        val candidates =
            buildList {
                if (!reused) addAll(OutputResolution.entries.map { it.configValue })
                if (MANUAL !in used) add(MANUAL)
                if (NO_DISPLAY !in used) add(NO_DISPLAY)
                if (AT !in used) add(AT)
                if (FACING !in used) add(FACING)
            }
        return matching(candidates)
    }

    private fun boardCandidates(
        rest: List<String>,
        raw: String,
        matching: (List<String>) -> List<String>,
    ): List<String> {
        val optionKeywords = setOf("minute", "second", "at", "facing")
        if (rest.isEmpty()) return matching(optionKeywords.toList())
        val hasName =
            rest.first().lowercase(Locale.ROOT) !in optionKeywords &&
                rest.first().lowercase(Locale.ROOT) !in setOf("manual", "nodisplay")
        val options = (if (hasName) rest.drop(1) else rest).map { it.lowercase(Locale.ROOT) }
        val atIndex = options.indexOfLast { it == AT }
        if (atIndex >= 0 && options.size - atIndex - 1 < 3) return matching(listOf(RELATIVE))
        if (options.lastOrNull() == FACING) return matching(FACINGS)

        val used = options.toSet()
        val reused = used.any { it == OutputResolution.MINUTE.configValue || it == OutputResolution.SECOND.configValue }
        val candidates =
            buildList {
                if (!reused) addAll(OutputResolution.entries.map { it.configValue })
                if (AT !in used) add(AT)
                if (FACING !in used) add(FACING)
            }
        return matching(candidates)
    }

    private const val AT = "at"
    private const val RELATIVE = "~"
    private const val FACING = "facing"
    private const val MANUAL = "manual"
    private const val NO_DISPLAY = "nodisplay"
    private const val RETRY = "retry"
    private const val DISMISS = "dismiss"
}
