package cn.orzmc.realtime.core.device

import java.util.UUID

/**
 * A configured clock device.
 *
 * A [DeviceKind.LECTERN] device is a row of lecterns, one per clock digit:
 * [resolution] decides how many digits there are (`HHmm` → 4, `HHmmss` → 6) and
 * therefore how many slots the device must define. A [DeviceKind.SEVEN_SEGMENT]
 * device is a display-only board: it has no lectern slots and instead owns the
 * 3×7 pixel glyphs in [pixels], legacy segment cells in [lamps], and colon dots
 * in [colons], which the plugin writes directly.
 */
class RedstoneDevice(
    val id: UUID,
    val name: String,
    val worldName: String,
    val enabled: Boolean,
    outputs: List<DeviceOutput>,
    val resolution: OutputResolution = OutputResolution.SECOND,
    /**
     * Display blocks of a created lectern device: comparators, dust and lamps
     * the plugin places and removes together with the device. Empty for a device
     * built with `manual`/`nodisplay`, which only ever touches its own slots,
     * and always empty for a seven-segment board.
     */
    val demoBlocks: List<DemoBlock> = emptyList(),
    val kind: DeviceKind = DeviceKind.LECTERN,
    /** Legacy segment cells of a seven-segment board (recreate for pixel glyphs). */
    val lamps: List<DisplayLamp> = emptyList(),
    /** Blinking `:` separator dots of a seven-segment board. */
    val colons: List<DisplayColon> = emptyList(),
    /** 3×7 pixel glyph cells of a modern seven-segment board (21 per digit). */
    val pixels: List<DisplayPixel> = emptyList(),
) {
    val outputs: List<DeviceOutput> = outputs.sortedBy(DeviceOutput::bitIndex)

    /** Slots whose position has not been chosen yet (`create ... manual`). */
    val unplacedOutputs: List<DeviceOutput>
        get() = this.outputs.filter(DeviceOutput::unplaced)

    /** Number of lectern slots this device defines; a seven-segment board has none. */
    val outputCount: Int
        get() = this.outputs.size

    /** True when this device is a direct-driven redstone-lamp display. */
    val isSevenSegmentBoard: Boolean
        get() = kind == DeviceKind.SEVEN_SEGMENT

    /** True when the plugin also owns teaching display blocks for this device. */
    val hasDisplay: Boolean
        get() = demoBlocks.isNotEmpty()

    /** True when this device directly drives legacy segment cells. */
    val hasLamps: Boolean
        get() = lamps.isNotEmpty()

    /** Dynamic display cells of this device (glyph pixels/legacy lamps + colon dots). */
    val segmentCount: Int
        get() = pixels.size + lamps.size + colons.size

    init {
        require(name.isNotBlank()) { "Device name must not be blank" }
        require(worldName.isNotBlank()) { "World name must not be blank" }
        when (kind) {
            DeviceKind.LECTERN -> validateLectern()
            DeviceKind.SEVEN_SEGMENT -> validateSevenSegment()
        }
        require(
            this.demoBlocks
                .map { Triple(it.x, it.y, it.z) }
                .toSet()
                .size == demoBlocks.size,
        ) {
            "Device display block positions must be unique"
        }
        if (kind == DeviceKind.LECTERN) {
            val placedOutputs = this.outputs.filterNot(DeviceOutput::unplaced)
            val slotPositions = placedOutputs.map { Triple(it.x, it.y, it.z) }.toSet()
            require(this.demoBlocks.none { Triple(it.x, it.y, it.z) in slotPositions }) {
                "Device display blocks must not overlap output slots"
            }
        } else {
            val lampPositions = lamps.map { Triple(it.x, it.y, it.z) }.toSet()
            val pixelPositions = pixels.map { Triple(it.x, it.y, it.z) }.toSet()
            val cellPositions =
                lampPositions + pixelPositions + colons.map { Triple(it.x, it.y, it.z) }
            require(this.demoBlocks.none { Triple(it.x, it.y, it.z) in cellPositions }) {
                "Device display blocks must not overlap display cells"
            }
        }
    }

    private fun validateLectern() {
        require(lamps.isEmpty()) { "A lectern device must not define display lamps" }
        require(colons.isEmpty()) { "A lectern device must not define display colons" }
        require(pixels.isEmpty()) { "A lectern device must not define display pixels" }
        val expected = resolution.digitCount
        require(outputs.size == expected) {
            "A ${resolution.configValue}-resolution device must define exactly $expected outputs (${resolution.label})"
        }
        require(outputs.map(DeviceOutput::bitIndex).toSet() == (0 until expected).toSet()) {
            "Device output slot indexes must cover 0 through ${expected - 1} exactly once"
        }
        val placed = outputs.filterNot(DeviceOutput::unplaced)
        require(placed.map { Triple(it.x, it.y, it.z) }.toSet().size == placed.size) {
            "Device output block positions must be unique"
        }
    }

    private fun validateSevenSegment() {
        require(outputs.isEmpty()) { "A seven-segment board must not define lectern outputs" }
        require(pixels.isNotEmpty() || lamps.isNotEmpty()) {
            "A seven-segment board must define its pixels or legacy lamps"
        }
        require(pixels.isEmpty() || lamps.isEmpty()) {
            "A seven-segment board cannot mix pixel glyphs and legacy segment lamps"
        }
        val digitCount = resolution.digitCount
        val digits = 0 until digitCount
        val allCells =
            lamps.map { Triple(it.x, it.y, it.z) } +
                pixels.map { Triple(it.x, it.y, it.z) } +
                colons.map { Triple(it.x, it.y, it.z) }
        require(allCells.toSet().size == allCells.size) { "Display cell positions must be unique" }

        if (pixels.isNotEmpty()) {
            require(pixels.all { it.digit in digits }) {
                "Display pixel digit must be between 0 and ${digitCount - 1}"
            }
            require(
                pixels.all { it.row in 0 until SevenSegmentDisplay.DIGIT_HEIGHT && it.column in 0 until SevenSegmentDisplay.DIGIT_WIDTH },
            ) {
                "Display pixel row/column is out of range"
            }
            require(pixels.size == digitCount * SevenSegmentDisplay.PIXELS_PER_DIGIT) {
                "A seven-segment board must define every pixel of every digit"
            }
            require(
                pixels.map { Triple(it.digit, it.row, it.column) }.toSet().size == pixels.size,
            ) {
                "Display pixels must cover each digit/row/column exactly once"
            }
            require(digits.all { digit -> pixels.any { it.digit == digit } }) {
                "A seven-segment board must define pixels for every digit"
            }
        } else {
            require(lamps.all { it.digit in digits }) {
                "Display lamp digit must be between 0 and ${digitCount - 1}"
            }
            require(digits.all { digit -> lamps.any { it.digit == digit } }) {
                "A seven-segment board must define lamps for every digit"
            }
            require(
                digits.all { digit ->
                    SevenSegment.entries.all { segment ->
                        lamps.any { it.digit == digit && it.segment == segment }
                    }
                },
            ) {
                "A seven-segment board must define every segment of every digit"
            }
        }
        if (colons.isNotEmpty() || pixels.isNotEmpty()) {
            val separators = digitCount / 2 - 1
            require(colons.size == SevenSegmentDisplay.colonCount(resolution)) {
                "A seven-segment board must define every colon dot or none"
            }
            require(colons.all { it.separator in 1..separators }) {
                "Display colon separator is out of range"
            }
            require(
                (1..separators).all { separator ->
                    ColonDot.entries.all { dot -> colons.any { it.separator == separator && it.dot == dot } }
                },
            ) {
                "A seven-segment board must define every colon dot"
            }
        }
    }
}
