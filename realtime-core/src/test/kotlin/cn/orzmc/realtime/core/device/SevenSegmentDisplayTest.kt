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
    fun `counts and widths include digit pairs and colon zones`() {
        assertEquals(102, SevenSegmentDisplay.lampCount(OutputResolution.SECOND))
        assertEquals(68, SevenSegmentDisplay.lampCount(OutputResolution.MINUTE))
        assertEquals(4, SevenSegmentDisplay.colonCount(OutputResolution.SECOND))
        assertEquals(2, SevenSegmentDisplay.colonCount(OutputResolution.MINUTE))
        assertEquals(106, SevenSegmentDisplay.segmentCount(OutputResolution.SECOND))
        assertEquals(70, SevenSegmentDisplay.segmentCount(OutputResolution.MINUTE))
        // HH:MM = 3+1+3 + gap/colon/gap(3) + 3+1+3 = 17; HH:MM:SS = 27.
        assertEquals(17, SevenSegmentDisplay.width(OutputResolution.MINUTE))
        assertEquals(27, SevenSegmentDisplay.width(OutputResolution.SECOND))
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
    fun `colons sit between digit pairs and do not overlap cells`() {
        val minuteLamps = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0)
        val minuteColons = SevenSegmentDisplay.colons(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0)
        assertEquals(
            listOf(
                DisplayColon(1, ColonDot.TOP, 8, 74, 0),
                DisplayColon(1, ColonDot.BOTTOM, 8, 72, 0),
            ),
            minuteColons,
        )
        assertTrue(minuteColons.none { colon -> minuteLamps.any { it.x == colon.x && it.y == colon.y && it.z == colon.z } })

        val secondColons = SevenSegmentDisplay.colons(OutputResolution.SECOND, LayoutAxis.Z_MINUS, 0, 70, 0)
        assertEquals(4, secondColons.size)
        assertEquals(setOf(8, 18), secondColons.map { it.x }.toSet())
        assertEquals(setOf(74, 72), secondColons.map { it.y }.toSet())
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
        // Digit 1 starts one gap after digit 0 (x = 10 + 4); digit 2 starts after the colon zone (x = 10 + 10).
        assertEquals(14, lamps.filter { it.digit == 1 }.minOf { it.x })
        assertEquals(20, lamps.filter { it.digit == 2 }.minOf { it.x })
    }

    @Test
    fun `pixel glyphs keep connected strokes and full height for every digit`() {
        assertEquals(126, SevenSegmentDisplay.pixelCount(OutputResolution.SECOND))
        assertEquals(84, SevenSegmentDisplay.pixelCount(OutputResolution.MINUTE))
        assertEquals(130, SevenSegmentDisplay.pixelSegmentCount(OutputResolution.SECOND))
        assertEquals(86, SevenSegmentDisplay.pixelSegmentCount(OutputResolution.MINUTE))

        // 0: border lit all around, middle row only the centre is dark.
        listOf(0, 1, 2).forEach { assertTrue(SevenSegmentDisplay.isPixelLit(0, 0, it)) }
        listOf(1, 2, 3, 4, 5).forEach { row ->
            assertTrue(SevenSegmentDisplay.isPixelLit(0, row, 0), "0 left row $row")
            assertTrue(SevenSegmentDisplay.isPixelLit(0, row, 2), "0 right row $row")
            assertFalse(SevenSegmentDisplay.isPixelLit(0, row, 1), "0 centre row $row")
        }
        listOf(0, 1, 2).forEach { assertTrue(SevenSegmentDisplay.isPixelLit(0, 6, it)) }

        // 1: right column lit from top to bottom.
        (0 until 7).forEach { row ->
            assertTrue(SevenSegmentDisplay.isPixelLit(1, row, 2), "1 right row $row")
            assertFalse(SevenSegmentDisplay.isPixelLit(1, row, 0))
            assertFalse(SevenSegmentDisplay.isPixelLit(1, row, 1))
        }
        // 4 and 7 also keep a full-height right column.
        (0 until 7).forEach { row ->
            assertTrue(SevenSegmentDisplay.isPixelLit(4, row, 2), "4 right row $row")
            assertTrue(SevenSegmentDisplay.isPixelLit(7, row, 2), "7 right row $row")
        }
        assertTrue(SevenSegmentDisplay.isPixelLit(4, 0, 0))
        assertTrue(SevenSegmentDisplay.isPixelLit(4, 3, 0))
        assertTrue(SevenSegmentDisplay.isPixelLit(4, 3, 1))

        // 8 has the same lit border as 0 plus the middle bar; interior cells stay dark.
        (0 until 7).forEach { row ->
            assertTrue(SevenSegmentDisplay.isPixelLit(8, row, 0), "8 left row $row")
            assertTrue(SevenSegmentDisplay.isPixelLit(8, row, 2), "8 right row $row")
            val expectedCentre = row == 0 || row == 3 || row == 6
            assertEquals(expectedCentre, SevenSegmentDisplay.isPixelLit(8, row, 1), "8 centre row $row")
        }

        // Every digit uses the full 3×7 height (top and bottom rows both lit).
        for (digit in 0..9) {
            assertTrue((0..2).any { SevenSegmentDisplay.isPixelLit(digit, 0, it) }, "digit $digit top")
            assertTrue((0..2).any { SevenSegmentDisplay.isPixelLit(digit, 6, it) }, "digit $digit bottom")
        }
    }

    @Test
    fun `pixel layout covers every digit and coordinate exactly once`() {
        for (resolution in OutputResolution.entries) {
            val pixels = SevenSegmentDisplay.pixels(resolution, LayoutAxis.X_PLUS, 10, 70, 5)
            assertEquals(SevenSegmentDisplay.pixelCount(resolution), pixels.size)
            assertEquals(pixels.size, pixels.map { Triple(it.x, it.y, it.z) }.toSet().size)
            assertEquals(
                resolution.digitCount * 7 * 3,
                pixels.map { Triple(it.digit, it.row, it.column) }.toSet().size,
            )
            assertTrue(pixels.all { it.x == 10 })
        }
    }

    @Test
    fun `backing panel pads the display rectangle by one black block on every side`() {
        val minuteNorth = SevenSegmentDisplay.backing(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0)
        assertEquals(19 * 9, minuteNorth.size)
        assertTrue(minuteNorth.all { it.data == SevenSegmentDisplay.BACKING_DATA })
        assertEquals("minecraft:black_concrete", SevenSegmentDisplay.BACKING_DATA)
        assertEquals(setOf(-1), minuteNorth.map { it.z }.toSet())
        assertEquals((-1..17).toSet(), minuteNorth.map { it.x }.toSet())
        assertEquals((69..77).toSet(), minuteNorth.map { it.y }.toSet())

        val secondEast = SevenSegmentDisplay.backing(OutputResolution.SECOND, LayoutAxis.X_PLUS, 0, 70, 0)
        assertEquals(29 * 9, secondEast.size)
        assertEquals(setOf(1), secondEast.map { it.x }.toSet())
        assertEquals((-1..27).toSet(), secondEast.map { it.z }.toSet())
        assertEquals((69..77).toSet(), secondEast.map { it.y }.toSet())
    }

    @Test
    fun `inferBoard recovers anchor and axis from a pixel grid`() {
        val cases =
            listOf(
                SevenSegmentDisplay.InferredBoard(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 10, 70, 5),
                SevenSegmentDisplay.InferredBoard(OutputResolution.MINUTE, LayoutAxis.Z_PLUS, 10, 70, 5),
                SevenSegmentDisplay.InferredBoard(OutputResolution.MINUTE, LayoutAxis.X_PLUS, 10, 70, 5),
                SevenSegmentDisplay.InferredBoard(OutputResolution.MINUTE, LayoutAxis.X_MINUS, 10, 70, 5),
            )
        cases.forEach { expected ->
            val pixels =
                SevenSegmentDisplay.pixels(
                    OutputResolution.MINUTE,
                    expected.axis,
                    expected.originX,
                    expected.originY,
                    expected.originZ,
                )
            val inferred = SevenSegmentDisplay.inferBoard(pixels, OutputResolution.MINUTE)
            assertEquals(expected, inferred)
        }
    }

    @Test
    fun `facing rotates the display to the viewer's right`() {
        val north = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.Z_MINUS, 0, 70, 0)
        val south = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.Z_PLUS, 0, 70, 0)
        val east = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.X_PLUS, 0, 70, 0)
        val west = SevenSegmentDisplay.layout(OutputResolution.MINUTE, LayoutAxis.X_MINUS, 0, 70, 0)

        assertTrue(north.all { it.z == 0 })
        assertEquals(16, north.maxOf { it.x })
        assertTrue(south.all { it.z == 0 })
        assertEquals(-16, south.minOf { it.x })
        assertTrue(east.all { it.x == 0 })
        assertEquals(16, east.maxOf { it.z })
        assertTrue(west.all { it.x == 0 })
        assertEquals(-16, west.minOf { it.z })
    }
}
