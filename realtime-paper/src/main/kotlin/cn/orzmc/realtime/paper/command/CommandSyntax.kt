package cn.orzmc.realtime.paper.command

import cn.orzmc.realtime.core.device.LayoutAxis
import cn.orzmc.realtime.core.device.OutputResolution
import java.util.Locale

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

    /** A board is smallest and quickest with four digits (`HHmm`) unless asked otherwise. */
    val DEFAULT_BOARD_RESOLUTION: OutputResolution = OutputResolution.MINUTE

    const val CREATE = "create"
    const val BOARD = "board"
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
        listOf(CREATE, BOARD, ON, OFF, PLACE, REMOVE, STATUS, CLEANUP, UPDATE, HELP, RELOAD)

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
            BOARD to "command.syntax.board",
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

        /** `/rtime board [name] ...`: a direct-driven seven-segment display; null name is auto-generated. */
        data class Board(
            val name: String?,
            val spec: BoardSpec,
        ) : Invocation

        data class Toggle(
            val name: String,
            val enabled: Boolean,
        ) : Invocation

        data class Place(
            val name: String,
            val slot: Int?,
            val coordinates: CoordinateInput?,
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

        /** `/rtime help <verb>`: one verb in detail, including its gotchas. */
        data class HelpVerb(
            val verb: String,
        ) : Invocation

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

    /**
     * One axis of a position: an absolute block coordinate or an offset from the
     * sender (`~`, `~5`, `~-3`) — the same spelling Minecraft commands use.
     *
     * Resolution needs the sender, so it happens in the handler; keeping it out of
     * the parser is what lets `~` be tested without a server.
     */
    sealed interface Axis {
        data class Absolute(
            val value: Int,
        ) : Axis

        data class Relative(
            val offset: Int,
        ) : Axis
    }

    data class CoordinateInput(
        val x: Axis,
        val y: Axis,
        val z: Axis,
    ) {
        val needsSender: Boolean
            get() = x is Axis.Relative || y is Axis.Relative || z is Axis.Relative
    }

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
        /** Explicit origin; `~` offsets are resolved against the sender. */
        val at: CoordinateInput? = null,
        /** Explicit growth direction; defaults to where the player looks. */
        val facing: LayoutAxis? = null,
    )

    data class BoardSpec(
        val resolution: OutputResolution = DEFAULT_BOARD_RESOLUTION,
        /** Explicit bottom-left anchor; `~` offsets are resolved against the sender. */
        val at: CoordinateInput? = null,
        /** Direction the viewer faces, defaults to the player's facing. */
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

        /**
         * Retries or dismisses one queued job. [reference] is what the sender typed:
         * a full job UUID or a unique prefix of it (at least [CLEANUP_REFERENCE_MIN_LENGTH]
         * hex digits), so nobody has to copy 36 characters by hand.
         */
        data class Retry(
            val reference: String,
        ) : CleanupAction

        data class Dismiss(
            val reference: String,
        ) : CleanupAction
    }

    /** Clock names appear in chat, tab completion and the device file. */
    const val MAX_NAME_LENGTH: Int = 24

    private const val INVALID_NAME_CHARS = "&§{}" + " 	"

    /** Shortest accepted cleanup-job prefix, in hex digits (dashes are ignored). */
    const val CLEANUP_REFERENCE_MIN_LENGTH: Int = 4

    private const val CLEANUP_REFERENCE_MAX_LENGTH: Int = 32

    /** Strips the separators a UUID carries so prefixes can be matched consistently. */
    fun normalizeCleanupReference(reference: String): String = reference.replace("-", "").lowercase(Locale.ROOT)

    /**
     * A reference is either a plain hex prefix (at least four digits) or a canonical
     * UUID. Anything else is reported by name instead of silently matching nothing.
     */
    fun isCleanupReference(reference: String): Boolean {
        if (UUID_PATTERN.matches(reference)) return true
        return reference.length in CLEANUP_REFERENCE_MIN_LENGTH..CLEANUP_REFERENCE_MAX_LENGTH &&
            reference.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    private val UUID_PATTERN =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    fun parse(args: Array<out String>): Invocation {
        if (args.isEmpty()) return Invocation.Overview
        val verb = args[0].lowercase(Locale.ROOT)
        val rest = args.drop(1)
        REMOVED_VERBS[verb]?.let { replacement -> return Invocation.Removed(verb, replacement) }
        return when (verb) {
            CREATE -> parseCreate(rest)
            BOARD -> parseBoard(rest)
            ON, OFF -> parseToggle(verb, rest)
            PLACE -> parsePlace(rest)
            REMOVE -> parseName(REMOVE, rest) { Invocation.Remove(it) }
            STATUS -> if (rest.isEmpty()) Invocation.Status else usage(STATUS)
            CLEANUP -> parseCleanup(rest)
            UPDATE -> parseUpdate(rest)
            HELP -> parseHelp(rest)
            RELOAD -> if (rest.isEmpty()) Invocation.Reload else usage(RELOAD)
            // Anything else is a clock name: `/rtime lobby` reads one clock.
            else -> Invocation.ShowDevice(args[0])
        }
    }

    private fun parseToggle(
        verb: String,
        rest: List<String>,
    ): Invocation = parseName(verb, rest) { name -> Invocation.Toggle(name, verb == ON) }

    /**
     * `/rtime help` lists everything, `/rtime help <verb>` explains one verb.
     *
     * A verb that was removed still explains its replacement; an unknown word gets
     * the usual "did you mean" suggestion through [suggestVerbFor].
     */
    private fun parseHelp(rest: List<String>): Invocation {
        val token = rest.firstOrNull() ?: return Invocation.Help
        if (rest.size != 1) return usage(HELP)
        val verb = token.lowercase(Locale.ROOT)
        REMOVED_VERBS[verb]?.let { replacement -> return Invocation.Removed(verb, replacement) }
        if (verb in VERBS) return Invocation.HelpVerb(verb)
        return Invocation.Invalid("command.help.unknown", mapOf("verb" to token), usageKey = SYNTAX_KEYS[HELP])
    }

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
        // Names are rendered in chat and in messages.yml placeholders, so formatting
        // codes (`&`, `§`) and placeholder braces are refused instead of escaped.
        if (name.length > MAX_NAME_LENGTH || name.any { it in INVALID_NAME_CHARS }) {
            return Invocation.Invalid("command.create.invalid-name", mapOf("name" to name))
        }
        var resolution: OutputResolution? = null
        var mode = CreateMode.DISPLAY
        var at: CoordinateInput? = null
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

    private fun parseBoard(rest: List<String>): Invocation {
        var name: String? = null
        var index = 0
        val first = rest.firstOrNull()
        if (first != null && first.lowercase(Locale.ROOT) !in BOARD_OPTION_KEYWORDS) {
            if (first.lowercase(Locale.ROOT) in RESERVED_NAMES) {
                return Invocation.Invalid("command.create.reserved-name", mapOf("name" to first))
            }
            if (first.length > MAX_NAME_LENGTH || first.any { it in INVALID_NAME_CHARS }) {
                return Invocation.Invalid("command.create.invalid-name", mapOf("name" to first))
            }
            name = first
            index = 1
        }
        var resolution: OutputResolution? = null
        var at: CoordinateInput? = null
        var facing: LayoutAxis? = null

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
                token == "at" -> {
                    if (at != null) {
                        return Invocation.Invalid("command.create.duplicate-option", mapOf("value" to rest[index]))
                    }
                    val tokens = rest.drop(index + 1)
                    val parsed = parseCoordinates(tokens)
                    if (parsed == null) {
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
                else -> return Invocation.Invalid("command.board.unknown-option", mapOf("value" to rest[index]))
            }
        }
        return Invocation.Board(name, BoardSpec(resolution ?: DEFAULT_BOARD_RESOLUTION, at, facing))
    }

    private val BOARD_OPTION_KEYWORDS = setOf("minute", "second", "at", "facing", "manual", "nodisplay")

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
                5 ->
                    parseCoordinates(rest.drop(2))?.first
                        ?: return Invocation.Invalid(
                            "command.place.invalid-coordinates",
                            mapOf("value" to rest.drop(2).joinToString(" ")),
                        )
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
                val reference = rest.getOrNull(1)
                if (reference == null || !isCleanupReference(reference)) {
                    return Invocation.Invalid("command.cleanup.invalid-id", mapOf("id" to (reference ?: "")))
                }
                if (rest.size != 2) return usage(CLEANUP)
                Invocation.Cleanup(
                    if (rest[0].equals("retry", true)) CleanupAction.Retry(reference) else CleanupAction.Dismiss(reference),
                )
            }
            else -> usage(CLEANUP)
        }

    /**
     * Reads exactly three axes starting at [tokens] and returns them with the number
     * of tokens consumed, so a bare `at` can be told apart from a bad one.
     *
     * Each token is an integer or a `~` offset; a token that is neither makes the
     * whole triple invalid (`null`).
     */
    private fun parseCoordinates(tokens: List<String>): Pair<CoordinateInput, Int>? {
        val x = parseAxis(tokens.getOrNull(0)) ?: return null
        val y = parseAxis(tokens.getOrNull(1)) ?: return null
        val z = parseAxis(tokens.getOrNull(2)) ?: return null
        return CoordinateInput(x, y, z) to 3
    }

    private fun parseAxis(token: String?): Axis? {
        if (token == null) return null
        if (token == "~") return Axis.Relative(0)
        if (token.startsWith("~")) {
            val offset = token.drop(1).toIntOrNull() ?: return null
            return Axis.Relative(offset)
        }
        return token.toIntOrNull()?.let { Axis.Absolute(it) }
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
