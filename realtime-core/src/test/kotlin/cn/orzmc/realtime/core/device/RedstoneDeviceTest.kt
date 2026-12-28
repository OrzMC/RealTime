package cn.orzmc.realtime.core.device

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class RedstoneDeviceTest {
    @Test
    fun `sorts outputs by bit index and validates the four minute digits`() {
        val outputs = outputs(OutputResolution.MINUTE).reversed()
        val device = RedstoneDevice(UUID.randomUUID(), "clock", "world", true, outputs, OutputResolution.MINUTE)

        assertEquals(OutputResolution.MINUTE, device.resolution)
        assertEquals((0 until 4).toList(), device.outputs.map(DeviceOutput::bitIndex))
    }

    @Test
    fun `accepts six outputs for second resolution`() {
        val device =
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                outputs(OutputResolution.SECOND),
                OutputResolution.SECOND,
            )

        assertEquals(OutputResolution.SECOND, device.resolution)
        assertEquals((0 until 6).toList(), device.outputs.map(DeviceOutput::bitIndex))
    }

    @Test
    fun `rejects output counts that do not match the declared resolution`() {
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                outputs(OutputResolution.MINUTE),
                OutputResolution.SECOND,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                outputs(OutputResolution.SECOND),
                OutputResolution.MINUTE,
            )
        }
    }

    @Test
    fun `rejects duplicate bit indexes and duplicate block positions`() {
        val duplicateBit = outputs(OutputResolution.MINUTE).toMutableList().also { it[3] = it[0].copy(x = 100) }
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(UUID.randomUUID(), "clock", "world", true, duplicateBit, OutputResolution.MINUTE)
        }

        val duplicatePosition =
            outputs(OutputResolution.SECOND).toMutableList().also { it[5] = it[5].copy(x = 0, y = 64, z = 0) }
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                duplicatePosition,
                OutputResolution.SECOND,
            )
        }
    }

    @Test
    fun `unplaced slots do not need a unique position`() {
        val outputs =
            listOf(
                DeviceOutput(0, 0, 64, 0, unplaced = true),
                DeviceOutput(1, 0, 64, 0, unplaced = true),
                DeviceOutput(2, 4, 64, 0),
                DeviceOutput(3, 6, 64, 0),
            )
        val device = RedstoneDevice(UUID.randomUUID(), "clock", "world", false, outputs, OutputResolution.MINUTE)

        assertEquals(2, device.unplacedOutputs.size)
        assertEquals(4, device.outputCount)
    }

    @Test
    fun `rejects bit indexes beyond the supported maximum`() {
        assertThrows(IllegalArgumentException::class.java) {
            DeviceOutput(bitIndex = OutputResolution.MAX_DIGITS, x = 0, y = 64, z = 0)
        }
    }

    @Test
    fun `display blocks must not overlap slots and must be unique`() {
        val slots = (0 until 4).map { DeviceOutput(it, it * 2, 64, 0) }
        val display = listOf(DemoBlock(0, 65, 0, "minecraft:redstone_lamp"))

        val device =
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                slots,
                OutputResolution.MINUTE,
                display,
            )
        assertTrue(device.hasDisplay)
        assertEquals(display, device.demoBlocks)

        assertFalse(
            RedstoneDevice(UUID.randomUUID(), "clock", "world", true, slots, OutputResolution.MINUTE)
                .hasDisplay,
        )
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                slots,
                OutputResolution.MINUTE,
                listOf(DemoBlock(0, 64, 0, "minecraft:redstone_lamp")),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                slots,
                OutputResolution.MINUTE,
                listOf(
                    DemoBlock(10, 65, 0, "minecraft:redstone_lamp"),
                    DemoBlock(10, 65, 0, "minecraft:stone"),
                ),
            )
        }
    }

    @Test
    fun `board kind has no lectern outputs and validates its lamp grid`() {
        val lamps = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0)
        val board =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "wall",
                worldName = "world",
                enabled = true,
                outputs = emptyList(),
                resolution = OutputResolution.MINUTE,
                kind = DeviceKind.SEVEN_SEGMENT,
                lamps = lamps,
            )

        assertEquals(DeviceKind.SEVEN_SEGMENT, board.kind)
        assertTrue(board.isSevenSegmentBoard)
        assertTrue(board.hasLamps)
        assertEquals(0, board.outputCount)
        assertEquals(lamps, board.lamps)

        val withBacking =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "wall-backing",
                worldName = "world",
                enabled = true,
                outputs = emptyList(),
                resolution = OutputResolution.MINUTE,
                demoBlocks = SevenSegmentDisplay.backing(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0),
                kind = DeviceKind.SEVEN_SEGMENT,
                lamps = lamps,
            )
        assertEquals(19 * 9, withBacking.demoBlocks.size)
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "overlap",
                "world",
                true,
                outputs = emptyList(),
                resolution = OutputResolution.MINUTE,
                demoBlocks = listOf(DemoBlock(0, 70, 0, "minecraft:deepslate_tiles")),
                kind = DeviceKind.SEVEN_SEGMENT,
                lamps = lamps,
            )
        }
        val withColons =
            RedstoneDevice(
                id = UUID.randomUUID(),
                name = "wall-colons",
                worldName = "world",
                enabled = true,
                outputs = emptyList(),
                resolution = OutputResolution.MINUTE,
                kind = DeviceKind.SEVEN_SEGMENT,
                lamps = lamps,
                colons = SevenSegmentDisplay.colons(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0),
            )
        assertEquals(68 + 2, withColons.segmentCount)

        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "bad",
                "world",
                true,
                outputs = emptyList(),
                resolution = OutputResolution.MINUTE,
                kind = DeviceKind.SEVEN_SEGMENT,
                lamps = emptyList(),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "bad",
                "world",
                true,
                outputs = outputs(OutputResolution.MINUTE),
                resolution = OutputResolution.MINUTE,
                kind = DeviceKind.SEVEN_SEGMENT,
                lamps = lamps,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "bad",
                "world",
                true,
                outputs = emptyList(),
                resolution = OutputResolution.SECOND,
                kind = DeviceKind.SEVEN_SEGMENT,
                lamps = lamps,
            )
        }
        // A lectern device must never carry display lamps.
        assertThrows(IllegalArgumentException::class.java) {
            RedstoneDevice(
                UUID.randomUUID(),
                "clock",
                "world",
                true,
                outputs = outputs(OutputResolution.MINUTE),
                resolution = OutputResolution.MINUTE,
                lamps = lamps,
            )
        }
    }

    private fun outputs(resolution: OutputResolution) =
        (0 until resolution.digitCount).map { index ->
            DeviceOutput(bitIndex = index, x = index * 2, y = 64, z = 0)
        }
}
