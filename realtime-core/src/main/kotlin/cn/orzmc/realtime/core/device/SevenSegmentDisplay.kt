package cn.orzmc.realtime.core.device

/** The seven segments of one decimal digit, labelled clockwise from the top. */
enum class SevenSegment {
    A,
    B,
    C,
    D,
    E,
    F,
    G,
}

/**
 * One redstone lamp of a direct-driven seven-segment display.
 *
 * [digit] is the clock digit this lamp belongs to (hour first, matching
 * [TimeDigits]); [segment] is the segment it lights. The plugin writes the lamp's
 * lit state directly, so one digit is one physical 3×7 grid of redstone lamps.
 */
data class DisplayLamp(
    val digit: Int,
    val segment: SevenSegment,
    val x: Int,
    val y: Int,
    val z: Int,
)

/**
 * Geometry and digit patterns of the direct-driven redstone-lamp display.
 *
 * Each digit is a classic 3-wide × 7-tall seven-segment cell (3-block horizontal
 * segments, 2-block vertical sides, 17 lamps per digit); digits sit side by side
 * with one empty column between them. A lamp's placement never depends on the
 * time: the plugin builds the whole grid once and only toggles `lit` afterwards.
 *
 * The anchor is the **bottom-left** lamp of the display as the viewer sees it:
 * columns grow to the viewer's right and rows grow upward (world `y` + 0 … + 6).
 * `axis` is the direction the viewer faces when looking at the display
 * ([LayoutAxis.fromFacing]), matching how `create` reads `facing`.
 */
object SevenSegmentDisplay {
    /** Horizontal cells of one digit, left to right. */
    const val DIGIT_WIDTH: Int = 3

    /** Vertical cells of one digit, top to bottom. */
    const val DIGIT_HEIGHT: Int = 7

    /** Empty columns between two neighbouring digits. */
    const val DIGIT_GAP: Int = 1

    /** Redstone lamps placed per digit: 3 horizontal segments × 3 + 4 vertical × 2. */
    const val LAMPS_PER_DIGIT: Int = 17

    /** Block state of a lit segment: a glowing redstone lamp. */
    const val ACTIVE_DATA: String = "minecraft:redstone_lamp[lit=true]"

    /**
     * Block state of an unlit segment: black concrete instead of an unlit redstone
     * lamp, so daylight contrast stays high (a dark segment against a bright lamp).
     */
    const val INACTIVE_DATA: String = "minecraft:black_concrete"

    /** Materials an existing segment cell may have before the plugin owns it. */
    val SEGMENT_MATERIALS: Set<String> = setOf("minecraft:redstone_lamp", "minecraft:black_concrete")

    private val SEGMENT_CELLS: Map<SevenSegment, List<Pair<Int, Int>>> =
        mapOf(
            SevenSegment.A to listOf(0 to 0, 1 to 0, 2 to 0),
            SevenSegment.B to listOf(2 to 1, 2 to 2),
            SevenSegment.C to listOf(2 to 4, 2 to 5),
            SevenSegment.D to listOf(0 to 6, 1 to 6, 2 to 6),
            SevenSegment.E to listOf(0 to 4, 0 to 5),
            SevenSegment.F to listOf(0 to 1, 0 to 2),
            SevenSegment.G to listOf(0 to 3, 1 to 3, 2 to 3),
        )

    private val DIGIT_SEGMENTS: Map<Int, Set<SevenSegment>> =
        mapOf(
            0 to setOf(SevenSegment.A, SevenSegment.B, SevenSegment.C, SevenSegment.D, SevenSegment.E, SevenSegment.F),
            1 to setOf(SevenSegment.B, SevenSegment.C),
            2 to setOf(SevenSegment.A, SevenSegment.B, SevenSegment.D, SevenSegment.E, SevenSegment.G),
            3 to setOf(SevenSegment.A, SevenSegment.B, SevenSegment.C, SevenSegment.D, SevenSegment.G),
            4 to setOf(SevenSegment.B, SevenSegment.C, SevenSegment.F, SevenSegment.G),
            5 to setOf(SevenSegment.A, SevenSegment.C, SevenSegment.D, SevenSegment.F, SevenSegment.G),
            6 to
                setOf(
                    SevenSegment.A,
                    SevenSegment.C,
                    SevenSegment.D,
                    SevenSegment.E,
                    SevenSegment.F,
                    SevenSegment.G,
                ),
            7 to setOf(SevenSegment.A, SevenSegment.B, SevenSegment.C),
            8 to SevenSegment.entries.toSet(),
            9 to
                setOf(
                    SevenSegment.A,
                    SevenSegment.B,
                    SevenSegment.C,
                    SevenSegment.D,
                    SevenSegment.F,
                    SevenSegment.G,
                ),
        )

    init {
        require(SEGMENT_CELLS.keys == SevenSegment.entries.toSet()) {
            "Every seven-segment must define its cells"
        }
        require(SEGMENT_CELLS.values.sumOf { it.size } == LAMPS_PER_DIGIT) {
            "A digit must contain exactly $LAMPS_PER_DIGIT lamps"
        }
        require(
            SEGMENT_CELLS.values
                .flatten()
                .toSet()
                .size == LAMPS_PER_DIGIT,
        ) {
            "Segment cells must not overlap"
        }
        require(DIGIT_SEGMENTS.keys == (0..9).toSet()) {
            "Every decimal digit must define its lit segments"
        }
    }

    /** Grid cells `(column, rowFromTop)` occupied by [segment]. */
    fun cellsOf(segment: SevenSegment): List<Pair<Int, Int>> = SEGMENT_CELLS.getValue(segment)

    /** Segments lit for [digit] (0–9). */
    fun litSegments(digit: Int): Set<SevenSegment> {
        require(digit in 0..9) { "digit must be between 0 and 9" }
        return DIGIT_SEGMENTS.getValue(digit)
    }

    /** True when [segment] is lit for [digit]. */
    fun isLit(
        digit: Int,
        segment: SevenSegment,
    ): Boolean = segment in litSegments(digit)

    /**
     * One front-face marker placed beside the bottom-left cell so a free-standing
     * board is visibly one-sided: the button exists only on the viewer's side.
     */
    fun frontMarker(
        axis: LayoutAxis,
        originX: Int,
        originY: Int,
        originZ: Int,
    ): DemoBlock {
        val front =
            when (axis) {
                // `axis` is the direction the viewer faces; the front normal points
                // back towards the viewer. The button faces the viewer as well.
                LayoutAxis.X_PLUS -> Triple(-1, 0, "west")
                LayoutAxis.X_MINUS -> Triple(1, 0, "east")
                LayoutAxis.Z_PLUS -> Triple(0, -1, "north")
                LayoutAxis.Z_MINUS -> Triple(0, 1, "south")
            }
        return DemoBlock(
            originX + front.first,
            originY,
            originZ + front.second,
            "minecraft:stone_button[face=wall,facing=${front.third}]",
        )
    }

    /** Width of a complete display in blocks (all digits and gaps). */
    fun width(resolution: OutputResolution): Int {
        val digits = resolution.digitCount
        return digits * DIGIT_WIDTH + (digits - 1) * DIGIT_GAP
    }

    /** Lamps needed for a complete display of [resolution]. */
    fun lampCount(resolution: OutputResolution): Int = resolution.digitCount * LAMPS_PER_DIGIT

    /**
     * Lamps of a complete display for [resolution], anchored at bottom-left
     * ([originX], [originY], [originZ]) and growing to the viewer's right/up.
     */
    fun layout(
        resolution: OutputResolution,
        axis: LayoutAxis,
        originX: Int,
        originY: Int,
        originZ: Int,
    ): List<DisplayLamp> {
        val step =
            when (axis) {
                LayoutAxis.X_PLUS -> 0 to 1
                LayoutAxis.X_MINUS -> 0 to -1
                LayoutAxis.Z_PLUS -> -1 to 0
                LayoutAxis.Z_MINUS -> 1 to 0
            }
        return buildList {
            for (digit in 0 until resolution.digitCount) {
                val leftColumn = digit * (DIGIT_WIDTH + DIGIT_GAP)
                for (segment in SevenSegment.entries) {
                    for ((column, rowFromTop) in SEGMENT_CELLS.getValue(segment)) {
                        val offset = leftColumn + column
                        val height = DIGIT_HEIGHT - 1 - rowFromTop
                        add(
                            DisplayLamp(
                                digit = digit,
                                segment = segment,
                                x = originX + offset * step.first,
                                y = originY + height,
                                z = originZ + offset * step.second,
                            ),
                        )
                    }
                }
            }
        }
    }
}
