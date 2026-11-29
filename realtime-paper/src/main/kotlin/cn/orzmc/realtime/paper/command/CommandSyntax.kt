package cn.orzmc.realtime.paper.command

import cn.orzmc.realtime.core.device.LayoutAxis
import cn.orzmc.realtime.core.device.OutputResolution
import java.util.Locale
import java.util.UUID

/**
 * The grammar of `/rtime`, kept free of Bukkit types so it can be exercised directly.
 *
 * Reading is two commands: `/rtime` (time plus every clock) and `/rtime <name>` (one
 * clock). Everything else is a verb. Options are keywords, so their order never
 * matters and a typo can be reported by name instead of falling back to the usage
 * text.
 *
 * Every verb owns exactly one syntax line (`command.syntax.*`). The help page and
 * the usage error render that same line, so the two can no longer drift apart.
 */
object CommandSyntax {
    /** The required template that wraps a syntax line with a "usage:" label. */
    const val USAGE_KEY: String = "command.usage"

    /** A clock shows seconds unless `minute` is asked for. */
    val DEFAULT_RESOLUTION: OutputResolution = OutputResolution.SECOND

    const val CREATE = "create"
    const val ON = "on"
    const val OFF = "off"
    const val PLACE = "place"
    const val REMOVE = "remove"
    const val STATUS = "status"
    const val CLEANUP = "cleanup"
    const val UPDATE = "update"
    const val HELP = "help"
    const val RELOAD = "reload"

    val VERBS: List<String> =
        listOf(CREATE, ON, OFF, PLACE, REMOVE, STATUS, CLEANUP, UPDATE, HELP, RELOAD)

    /** Words `/rtime update` accepts after the verb. */
    const val UPDATE_CHECK = "check"
    const val UPDATE_DOWNLOAD = "download"

    /** Verbs that existed before 0.6.0, with what replaced them. */
    private val REMOVED_VERBS: Map<String, String> =
        mapOf(
            "info" to "/rtime 或 /rtime <钟名>",
            "list" to "/rtime",
            "device" to "/rtime create、/rtime place 等",
            "demo" to "/rtime create <名字>",
            "set" to "/rtime place",
            "now" to "/rtime",
        )

    /**
     * A clock may not be named after any accepted word, or `/rtime <name>` would be
     * ambiguous. Removed verbs count too: they are still intercepted before the
     * clock lookup, so such a clock could be created but never shown again.
     */
    val RESERVED_NAMES: Set<String> = VERBS.toSet() + REMOVED_VERBS.keys

    /** Message key holding the syntax of each verb; help and usage errors both use it. */
    val SYNTAX_KEYS: Map<String, String> =
        mapOf(
            CREATE to "command.syntax.create",
            ON to "command.syntax.toggle",
            OFF to "command.syntax.toggle",
            PLACE to "command.syntax.place",
            REMOVE to "command.syntax.remove",
            STATUS to "command.syntax.status",
            CLEANUP to "command.syntax.cleanup",
            UPDATE to "command.syntax.update",
            HELP to "command.syntax.help",
            RELOAD to "command.syntax.reload",
        )

    /** Syntax of the two read-only forms; the help page renders them directly. */
    const val OVERVIEW_SYNTAX_KEY: String = "command.syntax.time"

    const val DEVICE_SYNTAX_KEY: String = "command.syntax.device"

    sealed interface Invocation {
        data object Overview : Invocation

        data class ShowDevice(
            val name: String,
        ) : Invocation

        data class Create(
            val name: String,
            val spec: CreateSpec,
        ) : Invocation

        data class Toggle(
            val name: String,
            val enabled: Boolean,
        ) : Invocation

        data class Place(
            val name: String,
            val slot: Int?,
            val coordinates: Coordinates?,
        ) : Invocation

        data class Remove(
            val name: String,
        ) : Invocation

        data object Status : Invocation

        data class Cleanup(
            val action: CleanupAction,
        ) : Invocation

        data class Update(
            val action: UpdateAction,
        ) : Invocation

        data object Help : Invocation

        data object Reload : Invocation

        /** A verb from an older version; [replacement] says what to type instead. */
        data class Removed(
            val verb: String,
            val replacement: String,
        ) : Invocation

        /**
         * Parse error; [key] is a message key and [placeholders] fill it in.
         *
         * [usageKey] names the syntax line of the verb that was typed (`command.syntax.*`);
         * the caller renders it into the `{usage}` slot of [USAGE_KEY] when [key] is the
         * generic usage error, so the report always says how the verb is spelled.
         */
        data class Invalid(
            val key: String,
            val placeholders: Map<String, String> = emptyMap(),
            val usageKey: String? = null,
        ) : Invocation
    }

    data class Coordinates(
        val x: Int,
        val y: Int,
        val z: Int,
    )

    enum class CreateMode {
        /** Slots and display blocks are built and the device starts enabled. */
        DISPLAY,

        /** Slots are built, display blocks are not. */
        NO_DISPLAY,

        /** Nothing is built: every slot waits for `place`, the device starts disabled. */
        MANUAL,
    }

    data class CreateSpec(
        val resolution: OutputResolution = DEFAULT_RESOLUTION,
        val mode: CreateMode = CreateMode.DISPLAY,
        /** Explicit origin, for the console and for scripting. */
        val at: Coordinates? = null,
        /** Explicit growth direction; defaults to where the player looks. */
        val facing: LayoutAxis? = null,
    )

    enum class UpdateAction {
        /** Ask the platforms now and report the result. */
        CHECK,

        /** Fetch the offered build into the server's update folder. */
        DOWNLOAD,
    }

    sealed interface CleanupAction {
        data object List : CleanupAction

        data class Retry(
            val id: UUID,
        ) : CleanupAction

        data class Dismiss(
            val id: UUID,
        ) : CleanupAction
    }

    fun parse(args: Array<out String>): Invocation {
        if (args.isEmpty()) return Invocation.Overview
        val verb = args[0].lowercase(Locale.ROOT)
        val rest = args.drop(1)
        REMOVED_VERBS[verb]?.let { replacement -> return Invocation.Removed(verb, replacement) }
        return when (verb) {
            CREATE -> parseCreate(rest)
            ON, OFF -> parseToggle(verb, rest)
            PLACE -> parsePlace(rest)
            REMOVE -> parseName(REMOVE, rest) { Invocation.Remove(it) }
            STATUS -> if (rest.isEmpty()) Invocation.Status else usage(STATUS)
            CLEANUP -> parseCleanup(rest)
            UPDATE -> parseUpdate(rest)
            HELP -> if (rest.isEmpty()) Invocation.Help else usage(HELP)
            RELOAD -> if (rest.isEmpty()) Invocation.Reload else usage(RELOAD)
            // Anything else is a clock name: `/rtime lobby` reads one clock.
            else -> Invocation.ShowDevice(args[0])
        }
    }

    private fun parseToggle(
        verb: String,
        rest: List<String>,
    ): Invocation = parseName(verb, rest) { name -> Invocation.Toggle(name, verb == ON) }

    private fun parseName(
        verb: String,
        rest: List<String>,
        build: (String) -> Invocation,
    ): Invocation {
        if (rest.size != 1) return usage(verb)
        return build(rest.single())
    }

    private fun parseCreate(rest: List<String>): Invocation {
        val name = rest.firstOrNull() ?: return usage(CREATE)
        if (name.lowercase(Locale.ROOT) in RESERVED_NAMES) {
            return Invocation.Invalid("command.create.reserved-name", mapOf("name" to name))
        }
        var resolution: OutputResolution? = null
        var mode = CreateMode.DISPLAY
        var at: Coordinates? = null
        var facing: LayoutAxis? = null

        var index = 1
        while (index < rest.size) {
            val token = rest[index].lowercase(Locale.ROOT)
            when {
                token == OutputResolution.MINUTE.configValue || token == OutputResolution.SECOND.configValue -> {
                    if (resolution != null) {
                        return Invocation.Invalid("command.create.duplicate-option", mapOf("value" to rest[index]))
                    }
                    resolution = OutputResolution.fromConfig(token)
                    index += 1
                }
                token == "manual" -> {
                    mode = CreateMode.MANUAL
                    index += 1
                }
                token == "nodisplay" -> {
                    if (mode != CreateMode.MANUAL) mode = CreateMode.NO_DISPLAY
                    index += 1
                }
                token == "at" -> {
                    if (at != null) {
                        return Invocation.Invalid("command.create.duplicate-option", mapOf("value" to rest[index]))
                    }
                    val tokens = rest.drop(index + 1)
                    val parsed = parseCoordinates(tokens)
                    if (parsed == null) {
                        // Three tokens that are not integers and fewer than three are
                        // different mistakes; say which one happened.
                        return if (tokens.size >= 3) {
                            Invocation.Invalid(
                                "command.create.invalid-coordinate",
                                mapOf("value" to tokens.take(3).joinToString(" ")),
                            )
                        } else {
                            Invocation.Invalid("command.create.missing-coordinates")
                        }
                    }
                    at = parsed.first
                    index += 1 + parsed.second
                }
                token == "facing" -> {
                    if (facing != null) {
                        return Invocation.Invalid("command.create.duplicate-option", mapOf("value" to rest[index]))
                    }
                    val value =
                        rest.getOrNull(index + 1)
                            ?: return Invocation.Invalid("command.create.missing-facing")
                    facing =
                        LayoutAxis.fromFacing(value)
                            ?: return Invocation.Invalid("command.create.invalid-facing", mapOf("value" to value))
                    index += 2
                }
                else -> return Invocation.Invalid("command.create.unknown-option", mapOf("value" to rest[index]))
            }
        }
        return Invocation.Create(
            name = name,
            spec = CreateSpec(resolution ?: DEFAULT_RESOLUTION, mode, at, facing),
        )
    }

    private fun parsePlace(rest: List<String>): Invocation {
        val name = rest.firstOrNull() ?: return usage(PLACE)
        val slotToken = rest.getOrNull(1) ?: return usage(PLACE)
        val slot =
            slotToken.toIntOrNull()
                ?: return Invocation.Invalid("command.place.invalid-slot", mapOf("value" to slotToken))
        if (slot < 0) return Invocation.Invalid("command.place.invalid-slot", mapOf("value" to slot.toString()))
        val coordinates =
            when (rest.size) {
                2 -> null
                5 -> {
                    val x = rest[2].toIntOrNull()
                    val y = rest[3].toIntOrNull()
                    val z = rest[4].toIntOrNull()
                    if (x == null || y == null || z == null) {
                        return Invocation.Invalid("command.place.invalid-coordinates", mapOf("value" to rest.drop(2).joinToString(" ")))
                    }
                    Coordinates(x, y, z)
                }
                else -> return usage(PLACE)
            }
        return Invocation.Place(name, slot, coordinates)
    }

    private fun parseUpdate(rest: List<String>): Invocation =
        when (rest.size) {
            0 -> Invocation.Update(UpdateAction.CHECK)
            1 ->
                when (rest[0].lowercase(Locale.ROOT)) {
                    UPDATE_CHECK -> Invocation.Update(UpdateAction.CHECK)
                    UPDATE_DOWNLOAD -> Invocation.Update(UpdateAction.DOWNLOAD)
                    else -> usage(UPDATE)
                }
            else -> usage(UPDATE)
        }

    private fun parseCleanup(rest: List<String>): Invocation =
        when (rest.firstOrNull()?.lowercase(Locale.ROOT)) {
            null -> Invocation.Cleanup(CleanupAction.List)
            "retry", "dismiss" -> {
                val id =
                    rest.getOrNull(1)?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                        ?: return Invocation.Invalid("command.cleanup.invalid-id", mapOf("id" to (rest.getOrNull(1) ?: "")))
                if (rest.size != 2) return usage(CLEANUP)
                Invocation.Cleanup(
                    if (rest[0].equals("retry", true)) CleanupAction.Retry(id) else CleanupAction.Dismiss(id),
                )
            }
            else -> usage(CLEANUP)
        }

    /**
     * Reads exactly three integers starting at [tokens] and returns them with the
     * number of tokens consumed, so a bare `at` can be told apart from a bad one.
     */
    private fun parseCoordinates(tokens: List<String>): Pair<Coordinates, Int>? {
        val x = tokens.getOrNull(0)?.toIntOrNull() ?: return null
        val y = tokens.getOrNull(1)?.toIntOrNull() ?: return null
        val z = tokens.getOrNull(2)?.toIntOrNull() ?: return null
        return Coordinates(x, y, z) to 3
    }

    private fun usage(verb: String): Invocation = Invocation.Invalid(USAGE_KEY, usageKey = SYNTAX_KEYS[verb])

    /**
     * Suggests a verb for a token that was not recognised as one, so a typo reads as
     * "did you mean /rtime create" instead of "no such clock".
     *
     * The first letter must match and at most two edits are allowed: that catches
     * transpositions (`palce`), missing letters (`creat`) and truncations (`stat`)
     * while staying quiet for ordinary clock names.
     */
    fun suggestVerbFor(token: String): String? {
        val candidate = token.lowercase(Locale.ROOT)
        if (candidate.length < 3) return null
        return VERBS
            .filter { it.first() == candidate.first() }
            .map { it to editDistance(candidate, it) }
            .filter { (_, distance) -> distance <= 2 }
            .minByOrNull { (_, distance) -> distance }
            ?.first
    }

    private fun editDistance(
        left: String,
        right: String,
    ): Int {
        var previous = IntArray(right.length + 1) { it }
        var current = IntArray(right.length + 1)
        left.forEachIndexed { leftIndex, leftChar ->
            current[0] = leftIndex + 1
            right.forEachIndexed { rightIndex, rightChar ->
                val substitution = previous[rightIndex] + if (leftChar == rightChar) 0 else 1
                current[rightIndex + 1] = minOf(previous[rightIndex + 1] + 1, current[rightIndex] + 1, substitution)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[right.length]
    }
}
