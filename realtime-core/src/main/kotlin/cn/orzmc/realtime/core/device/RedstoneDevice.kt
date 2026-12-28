package cn.orzmc.realtime.core.device

import java.util.UUID

/**
 * A configured clock device.
 *
 * A [DeviceKind.LECTERN] device is a row of lecterns, one per clock digit:
 * [resolution] decides how many digits there are (`HHmm` → 4, `HHmmss` → 6) and
 * therefore how many slots the device must define. A [DeviceKind.SEVEN_SEGMENT]
 * device is a display-only board: it has no lectern slots and instead owns the
 * redstone lamps in [lamps], which the plugin writes directly.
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
    /** Segment cells of a seven-segment board; empty for a lectern device. */
    val lamps: List<DisplayLamp> = emptyList(),
    /** Blinking `:` separator dots of a seven-segment board. */
    val colons: List<DisplayColon> = emptyList(),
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

    /** True when this device directly drives redstone lamps. */
    val hasLamps: Boolean
        get() = lamps.isNotEmpty()

    /** Dynamic segment cells of this device (segment cells + colon dots). */
    val segmentCount: Int
        get() = lamps.size + colons.size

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
            require(this.demoBlocks.none { Triple(it.x, it.y, it.z) in lampPositions }) {
                "Device display blocks must not overlap display lamps"
            }
            val cellPositions = lampPositions + colons.map { Triple(it.x, it.y, it.z) }
            require(this.demoBlocks.none { Triple(it.x, it.y, it.z) in cellPositions }) {
                "Device display blocks must not overlap display cells"
            }
        }
    }

    private fun validateLectern() {
        require(lamps.isEmpty()) { "A lectern device must not define display lamps" }
        require(colons.isEmpty()) { "A lectern device must not define display colons" }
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
        require(lamps.isNotEmpty()) { "A seven-segment board must define its lamps" }
        require(lamps.all { it.digit in 0 until resolution.digitCount }) {
            "Display lamp digit must be between 0 and ${resolution.digitCount - 1}"
        }
        require(
            (lamps.map { Triple(it.x, it.y, it.z) } + colons.map { Triple(it.x, it.y, it.z) }).toSet().size == lamps.size + colons.size,
        ) {
            "Display cell positions must be unique"
        }
        val digits = 0 until resolution.digitCount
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
        if (colons.isNotEmpty()) {
            val separators = resolution.digitCount / 2 - 1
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
