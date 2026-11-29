package cn.orzmc.realtime.paper.command

import org.bukkit.block.BlockFace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlacementAnchorTest {
    @Test
    fun `aiming at a floor targets the air block above it`() {
        // Looking down at the block under your feet: the lectern belongs on top of it.
        assertEquals(
            BlockPos(10, 65, 10),
            placementAnchor(aimed = BlockPos(10, 64, 10), face = BlockFace.UP, feet = BlockPos(10, 65, 10)),
        )
    }

    @Test
    fun `aiming at a wall targets the air block in front of it`() {
        assertEquals(
            BlockPos(11, 65, 10),
            placementAnchor(aimed = BlockPos(12, 65, 10), face = BlockFace.WEST, feet = BlockPos(10, 65, 10)),
        )
    }

    @Test
    fun `aiming at nothing uses the block the player stands in`() {
        assertEquals(
            BlockPos(10, 65, 10),
            placementAnchor(aimed = null, face = BlockFace.UP, feet = BlockPos(10, 65, 10)),
        )
    }

    @Test
    fun `a hit without a face keeps the hit block instead of jumping to the feet`() {
        assertEquals(
            BlockPos(10, 64, 10),
            placementAnchor(aimed = BlockPos(10, 64, 10), face = null, feet = BlockPos(10, 65, 10)),
        )
    }
}
