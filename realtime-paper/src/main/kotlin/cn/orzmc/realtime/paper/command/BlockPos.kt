package cn.orzmc.realtime.paper.command

import org.bukkit.block.BlockFace

/** Integer block position, so the anchor rule can be tested without a server. */
data class BlockPos(
    val x: Int,
    val y: Int,
    val z: Int,
) {
    fun relative(face: BlockFace): BlockPos = BlockPos(x + face.modX, y + face.modY, z + face.modZ)
}

/**
 * Where the coordinate-free forms (`create`, `place` without coordinates) put the
 * block.
 *
 * Aiming at a block targets the **air block in front of the face you look at** — the
 * spot a hand-placed lectern would occupy — so aiming at the floor builds on top of
 * it instead of burying the lectern inside it. Aiming at nothing falls back to the
 * block the player stands in, never the floor block underneath.
 */
fun placementAnchor(
    aimed: BlockPos?,
    face: BlockFace?,
    feet: BlockPos,
): BlockPos =
    when {
        aimed != null && face != null -> aimed.relative(face)
        aimed != null -> aimed
        else -> feet
    }
