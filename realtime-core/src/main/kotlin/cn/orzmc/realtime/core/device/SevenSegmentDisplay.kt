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

/** A display cell or block that lives on the board's plane. */
interface DisplayCell {
    val x: Int
    val y: Int
    val z: Int
}

/**
 * One segment cell of a direct-driven seven-segment display.
 *
 * [digit] is the clock digit this cell belongs to (hour first, matching
 * [TimeDigits]); [segment] is the segment it lights. Lit cells are glowing
 * redstone lamps, dark cells are black concrete, written directly by the plugin.
 */
data class DisplayLamp(
    val digit: Int,
    val segment: SevenSegment,
    override val x: Int,
    override val y: Int,
    override val z: Int,
) : DisplayCell

/** Upper or lower dot of a blinking `:` separator. */
enum class ColonDot {
    TOP,
    BOTTOM,
}

/**
 * One dot of a `:` separator between two digit pairs.
 *
 * [separator] is 1 for the colon between hour and minute, 2 for the one between
 * minute and second. All colons blink together (on/off every half second).
 */
data class DisplayColon(
    val separator: Int,
    val dot: ColonDot,
    override val x: Int,
    override val y: Int,
    override val z: Int,
) : DisplayCell

/**
 * One pixel of the 3×7 glyph matrix of a digit.
 *
 * New boards use a full 3×7 pixel grid (21 cells per digit) with bitmap glyphs so
 * strokes connect cleanly (0 keeps a continuous border, 1 spans the full height,
 * 4/7 keep a full-height right column). Legacy segment-cell devices remain
 * loadable and keep their old rendering until recreated.
 */
data class DisplayPixel(
    val digit: Int,
    val row: Int,
    val column: Int,
    override val x: Int,
    override val y: Int,
    override val z: Int,
) : DisplayCell

/**
 * Geometry and digit patterns of the direct-driven seven-segment display.
 *
 * Each digit is a classic 3-wide × 7-tall seven-segment cell (3-block horizontal
 * segments, 2-block vertical sides, 17 cells per digit). Digits within one pair
 * (`HH`, `MM`, `SS`) have one empty column between them; between pairs there is a
 * 1-column colon zone flanked by one empty column on each side, so the rendered
 * time reads `HH:MM:SS` (or `HH:MM`). A cell's placement never depends on time:
 * the plugin builds the grid once and only toggles each cell afterwards.
 *
 * The anchor is the **bottom-left** cell of the display as the viewer sees it:
 * columns grow to the viewer's right and rows grow upward (world `y` + 0 … + 6).
 * `axis` is the direction the viewer faces when looking at the display
 * ([LayoutAxis.fromFacing]), matching how `create` reads `facing`.
 *
 * Behind the cell plane sits a full one-block-thick backing panel
 * ([backing]); it hides the lamp backs (so front/back are unambiguous) and gives
 * the digits a dark recessed backdrop.
 */
object SevenSegmentDisplay {
    /** Horizontal cells of one digit, left to right. */
    const val DIGIT_WIDTH: Int = 3

    /** Vertical cells of one digit, top to bottom. */
    const val DIGIT_HEIGHT: Int = 7

    /** Empty columns between two neighbouring digits of the same pair. */
    const val DIGIT_GAP: Int = 1

    /** Columns reserved between digit pairs: gap + colon column + gap. */
    const val COLON_ZONE: Int = 3

    /** Redstone lamps placed per digit: 3 horizontal segments × 3 + 4 vertical × 2. */
    const val LAMPS_PER_DIGIT: Int = 17

    /** Block state of a lit segment: a glowing redstone lamp. */
    const val ACTIVE_DATA: String = "minecraft:redstone_lamp[lit=true]"

    /**
     * Block state of a dark segment/cell: black concrete instead of an unlit
     * redstone lamp, so daylight contrast stays high (dark against bright lamp).
     */
    const val INACTIVE_DATA: String = "minecraft:black_concrete"

    /** Aesthetic dark backing material placed one block behind the cell plane. */
    const val BACKING_DATA: String = "minecraft:black_concrete"

    /** Extra black-concrete margin around the cell rectangle on all four sides. */
    const val BACKING_MARGIN: Int = 1

    /** Cells in one digit's full 3×7 pixel glyph matrix. */
    const val PIXELS_PER_DIGIT: Int = 21

    /**
     * 3×7 pixel glyphs (rows top→bottom, `1` = lit). Designed for connected strokes:
     * 0 has a continuous border with only the middle centre dark; 1 is a full-height
     * right stroke; 4 and 7 keep a full-height right column so they never look
     * smaller or broken. Every digit uses the same 3×7 height.
     */
    private val DIGIT_BITMAPS: Map<Int, List<String>> =
        mapOf(
            0 to listOf("111", "101", "101", "101", "101", "101", "111"),
            1 to listOf("001", "001", "001", "001", "001", "001", "001"),
            2 to listOf("111", "001", "001", "111", "100", "100", "111"),
            3 to listOf("111", "001", "001", "111", "001", "001", "111"),
            4 to listOf("101", "101", "101", "111", "001", "001", "001"),
            5 to listOf("111", "100", "100", "111", "001", "001", "111"),
            6 to listOf("111", "100", "100", "111", "101", "101", "111"),
            7 to listOf("111", "001", "001", "001", "001", "001", "001"),
            8 to listOf("111", "101", "101", "111", "101", "101", "111"),
            9 to listOf("111", "101", "101", "111", "001", "001", "111"),
        )

    /** Materials an existing segment cell may have before the plugin owns it. */
    val SEGMENT_MATERIALS: Set<String> = setOf("minecraft:redstone_lamp", "minecraft:black_concrete")

    private const val PAIR_WIDTH: Int = DIGIT_WIDTH * 2 + DIGIT_GAP

    /** Distance from the start of one digit pair to the start of the next. */
    private const val PAIR_STRIDE: Int = PAIR_WIDTH + COLON_ZONE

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
            "A digit must contain exactly $LAMPS_PER_DIGIT cells"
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
        require(DIGIT_BITMAPS.keys == (0..9).toSet()) {
            "Every decimal digit must define a 3×7 pixel glyph"
        }
        require(
            DIGIT_BITMAPS.values.all { rows ->
                rows.size == DIGIT_HEIGHT && rows.all { it.length == DIGIT_WIDTH }
            },
        ) {
            "Pixel glyphs must be exactly 3×7"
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

    /** True when pixel ([row], [column]) is lit for [digit] in the 3×7 glyph. */
    fun isPixelLit(
        digit: Int,
        row: Int,
        column: Int,
    ): Boolean {
        require(digit in 0..9) { "digit must be between 0 and 9" }
        require(row in 0 until DIGIT_HEIGHT) { "row must be between 0 and ${DIGIT_HEIGHT - 1}" }
        require(column in 0 until DIGIT_WIDTH) { "column must be between 0 and ${DIGIT_WIDTH - 1}" }
        return DIGIT_BITMAPS.getValue(digit)[row][column] == '1'
    }

    /** Full 3×7 pixel cells of a complete display for [resolution]. */
    fun pixels(
        resolution: OutputResolution,
        axis: LayoutAxis,
        originX: Int,
        originY: Int,
        originZ: Int,
    ): List<DisplayPixel> {
        val step = horizontalStep(axis)
        return buildList {
            for (digit in 0 until resolution.digitCount) {
                val leftColumn = digitStartColumn(digit)
                for (row in 0 until DIGIT_HEIGHT) {
                    for (column in 0 until DIGIT_WIDTH) {
                        val offset = leftColumn + column
                        val height = DIGIT_HEIGHT - 1 - row
                        add(
                            DisplayPixel(
                                digit = digit,
                                row = row,
                                column = column,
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

    /** Width of a complete display in blocks (digits, gaps and colon zones). */
    fun width(resolution: OutputResolution): Int {
        val pairs = resolution.digitCount / 2
        return pairs * PAIR_WIDTH + (pairs - 1) * COLON_ZONE
    }

    /** Segment cells needed for a complete display of [resolution] (digits only). */
    fun lampCount(resolution: OutputResolution): Int = resolution.digitCount * LAMPS_PER_DIGIT

    /** Colon dots of a complete display of [resolution]. */
    fun colonCount(resolution: OutputResolution): Int {
        val separators = resolution.digitCount / 2 - 1
        return separators * 2
    }

    /** All dynamic cells of a display: segment cells + colon dots. */
    fun segmentCount(resolution: OutputResolution): Int = lampCount(resolution) + colonCount(resolution)

    /** Pixel cells of a complete 3×7 bitmap display (21 per digit). */
    fun pixelCount(resolution: OutputResolution): Int = resolution.digitCount * PIXELS_PER_DIGIT

    /** All dynamic cells of a modern pixel display: pixels + colon dots. */
    fun pixelSegmentCount(resolution: OutputResolution): Int = pixelCount(resolution) + colonCount(resolution)

    /** First column (0-based) of [digit] inside the resolved layout. */
    fun digitStartColumn(digit: Int): Int = (digit / 2) * PAIR_STRIDE + (digit % 2) * (DIGIT_WIDTH + DIGIT_GAP)

    /** Column (0-based) of the colon after digit pair [separator] (1-based). */
    fun colonColumn(separator: Int): Int = separator * PAIR_STRIDE - 2

    /**
     * Segment cells of a complete display for [resolution], anchored at bottom-left
     * ([originX], [originY], [originZ]) and growing to the viewer's right/up.
     */
    fun layout(
        resolution: OutputResolution,
        axis: LayoutAxis,
        originX: Int,
        originY: Int,
        originZ: Int,
    ): List<DisplayLamp> {
        val step = horizontalStep(axis)
        return buildList {
            for (digit in 0 until resolution.digitCount) {
                val leftColumn = digitStartColumn(digit)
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

    /**
     * Colon dots of a complete display for [resolution], positioned between digit
     * pairs (`HH:MM`, `HH:MM:SS`). Dots sit on rows 2 and 4 of the 7-row cell grid.
     */
    fun colons(
        resolution: OutputResolution,
        axis: LayoutAxis,
        originX: Int,
        originY: Int,
        originZ: Int,
    ): List<DisplayColon> {
        val step = horizontalStep(axis)
        val separators = resolution.digitCount / 2 - 1
        return buildList {
            for (separator in 1..separators) {
                val column = colonColumn(separator)
                for ((dot, rowFromTop) in listOf(ColonDot.TOP to 2, ColonDot.BOTTOM to 4)) {
                    val height = DIGIT_HEIGHT - 1 - rowFromTop
                    add(
                        DisplayColon(
                            separator = separator,
                            dot = dot,
                            x = originX + column * step.first,
                            y = originY + height,
                            z = originZ + column * step.second,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Full one-block-deep backing panel behind the display rectangle, padded by
     * [BACKING_MARGIN] black-concrete blocks on every side so the clock has a
     * visible frame/margin around the glyphs.
     *
     * One layer opposite the viewer, covering `(width + 2) × (7 + 2)`, so the back
     * side is a clean dark panel (no mirrored digits) and the front shows a black
     * padded backdrop. When the board is mounted on an existing wall those positions
     * already contain wall blocks; the manager leaves them untouched.
     */
    fun backing(
        resolution: OutputResolution,
        axis: LayoutAxis,
        originX: Int,
        originY: Int,
        originZ: Int,
    ): List<DemoBlock> {
        val step = horizontalStep(axis)
        val behind =
            when (axis) {
                LayoutAxis.X_PLUS -> 1 to 0
                LayoutAxis.X_MINUS -> -1 to 0
                LayoutAxis.Z_PLUS -> 0 to 1
                LayoutAxis.Z_MINUS -> 0 to -1
            }
        val margin = BACKING_MARGIN
        return buildList {
            for (column in -margin until width(resolution) + margin) {
                for (heightOffset in -margin..(DIGIT_HEIGHT - 1 + margin)) {
                    add(
                        DemoBlock(
                            x = originX + column * step.first + behind.first,
                            y = originY + heightOffset,
                            z = originZ + column * step.second + behind.second,
                            data = BACKING_DATA,
                        ),
                    )
                }
            }
        }
    }

    /** Geometry recovered from a complete pixel grid (used to normalise older backing data). */
    data class InferredBoard(
        val resolution: OutputResolution,
        val axis: LayoutAxis,
        val originX: Int,
        val originY: Int,
        val originZ: Int,
    )

    /**
     * Recovers anchor/axis of a pixel board from its glyph cells, so stored backing
     * panels can be regenerated with the current margin after layout updates.
     */
    fun inferBoard(
        pixels: List<DisplayPixel>,
        resolution: OutputResolution,
    ): InferredBoard? {
        if (pixels.isEmpty()) return null
        val first = pixels.first()
        val planeX = pixels.all { it.x == first.x }
        val planeZ = pixels.all { it.z == first.z }
        val originY = pixels.minOf { it.y }
        val digit0 = pixels.filter { it.digit == 0 }
        val digit1 = pixels.filter { it.digit == 1 }
        if (digit0.isEmpty() || digit1.isEmpty()) return null
        return when {
            planeX && !planeZ -> {
                val sign = if (digit1.minOf { it.z } > digit0.minOf { it.z }) 1 else -1
                val originZ = if (sign > 0) pixels.minOf { it.z } else pixels.maxOf { it.z }
                InferredBoard(
                    resolution,
                    if (sign > 0) LayoutAxis.X_PLUS else LayoutAxis.X_MINUS,
                    first.x,
                    originY,
                    originZ,
                )
            }
            planeZ && !planeX -> {
                val sign = if (digit1.minOf { it.x } > digit0.minOf { it.x }) 1 else -1
                val originX = if (sign > 0) pixels.minOf { it.x } else pixels.maxOf { it.x }
                InferredBoard(
                    resolution,
                    if (sign > 0) LayoutAxis.Z_MINUS else LayoutAxis.Z_PLUS,
                    originX,
                    originY,
                    first.z,
                )
            }
            else -> null
        }
    }

    private fun horizontalStep(axis: LayoutAxis): Pair<Int, Int> =
        when (axis) {
            LayoutAxis.X_PLUS -> 0 to 1
            LayoutAxis.X_MINUS -> 0 to -1
            LayoutAxis.Z_PLUS -> -1 to 0
            LayoutAxis.Z_MINUS -> 1 to 0
        }
}
