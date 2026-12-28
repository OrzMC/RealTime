package cn.orzmc.realtime.core.device

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SevenSegmentDisplayTest {
    @Test
    fun `digit patterns match a seven-segment display`() {
        assertEquals(
            setOf(SevenSegment.A, SevenSegment.B, SevenSegment.C, SevenSegment.D, SevenSegment.E, SevenSegment.F),
            SevenSegmentDisplay.litSegments(0),
        )
        assertEquals(setOf(SevenSegment.B, SevenSegment.C), SevenSegmentDisplay.litSegments(1))
        assertEquals(
            setOf(SevenSegment.A, SevenSegment.B, SevenSegment.D, SevenSegment.E, SevenSegment.G),
            SevenSegmentDisplay.litSegments(2),
        )
        assertEquals(SevenSegment.entries.toSet(), SevenSegmentDisplay.litSegments(8))
        for (digit in 0..9) {
            assertTrue(SevenSegmentDisplay.litSegments(digit).isNotEmpty())
            assertFalse(SevenSegmentDisplay.litSegments(digit).isEmpty())
        }
        assertThrows(IllegalArgumentException::class.java) { SevenSegmentDisplay.litSegments(10) }
    }

    @Test
    fun `a second board has 102 lamps and is 23 wide`() {
        assertEquals(102, SevenSegmentDisplay.lampCount(OutputResolution.SECOND))
        assertEquals(68, SevenSegmentDisplay.lampCount(OutputResolution.MINUTE))
        assertEquals(23, SevenSegmentDisplay.width(OutputResolution.SECOND))
        assertEquals(15, SevenSegmentDisplay.width(OutputResolution.MINUTE))
    }

    @Test
    fun `layout covers every digit and segment exactly once per cell`() {
        for (resolution in OutputResolution.entries) {
            val lamps = SevenSegmentDisplay.layout(resolution, LayoutAxis.Z_MINUS, 10, 70, 5)
            assertEquals(SevenSegmentDisplay.lampCount(resolution), lamps.size)
            assertEquals(lamps.size, lamps.map { Triple(it.x, it.y, it.z) }.toSet().size)
            assertEquals(
                (0 until resolution.digitCount).flatMap { digit -> SevenSegment.entries.map { digit to it } }.toSet(),
                lamps.map { it.digit to it.segment }.toSet(),
            )
            for (digit in 0 until resolution.digitCount) {
                for (segment in SevenSegment.entries) {
                    val cells = lamps.filter { it.digit == digit && it.segment == segment }
                    assertEquals(SevenSegmentDisplay.cellsOf(segment).size, cells.size)
                }
            }
        }
    }

    @Test
    fun `anchor is bottom-left and rows grow upward`() {
        val lamps = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 10, 70, 5)

        // Viewer faces north: digits grow east (+x), the wall plane is z = 5.
        assertEquals(setOf(5), lamps.map { it.z }.toSet())
        assertEquals(10, lamps.filter { it.digit == 0 }.minOf { it.x })
        // Digit 0 bottom row (segment D) sits on y = 70; top row sits on y = 76.
        assertEquals(setOf(70), lamps.filter { it.digit == 0 && it.segment == SevenSegment.D }.map { it.y }.toSet())
        assertEquals(setOf(76), lamps.filter { it.digit == 0 && it.segment == SevenSegment.A }.map { it.y }.toSet())
        // One empty column between digits: digit 1 starts at x = 10 + 4.
        assertEquals(14, lamps.filter { it.digit == 1 }.minOf { it.x })
    }

    @Test
    fun `front marker sits in front of the bottom-left cell and faces the viewer`() {
        assertEquals(
            DemoBlock(-1, 70, 0, "minecraft:stone_button[face=wall,facing=west]"),
            SevenSegmentDisplay.frontMarker(LayoutAxis.X_PLUS, 0, 70, 0),
        )
        assertEquals(
            DemoBlock(1, 70, 0, "minecraft:stone_button[face=wall,facing=east]"),
            SevenSegmentDisplay.frontMarker(LayoutAxis.X_MINUS, 0, 70, 0),
        )
        assertEquals(
            DemoBlock(0, 70, -1, "minecraft:stone_button[face=wall,facing=north]"),
            SevenSegmentDisplay.frontMarker(LayoutAxis.Z_PLUS, 0, 70, 0),
        )
        assertEquals(
            DemoBlock(0, 70, 1, "minecraft:stone_button[face=wall,facing=south]"),
            SevenSegmentDisplay.frontMarker(LayoutAxis.Z_MINUS, 0, 70, 0),
        )
    }

    @Test
    fun `facing rotates the display to the viewer's right`() {
        val north = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0)
        val south = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.Z_PLUS, 0, 70, 0)
        val east = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.X_PLUS, 0, 70, 0)
        val west = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.X_MINUS, 0, 70, 0)

        assertTrue(north.all { it.z == 0 })
        assertEquals(14, north.maxOf { it.x })
        assertTrue(south.all { it.z == 0 })
        assertEquals(-14, south.minOf { it.x })
        assertEquals(setOf(14), north.filter { it.digit == 3 }.map { it.x }.let { xs -> setOf(xs.maxOrNull()) })
        assertTrue(east.all { it.x == 0 })
        assertEquals(14, east.maxOf { it.z })
        assertTrue(west.all { it.x == 0 })
        assertEquals(-14, west.minOf { it.z })
    }
}
