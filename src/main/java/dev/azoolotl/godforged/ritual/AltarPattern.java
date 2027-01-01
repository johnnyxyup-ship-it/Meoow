package dev.azoolotl.godforged.ritual;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * The Divine Altar, relative to the Ritual Core (C):
 * <pre>
 *  layer -1 : 3x3 of gold blocks under C, ringed by 16 chiseled quartz blocks (a 5x5 plate)
 *  corners  : four quartz pillars (±2, 0..2, ±2) topped by sea lanterns at height 3
 * </pre>
 * Only these blocks matter. Breaking anything else around the altar never affects a ritual.
 */
public final class AltarPattern {
    private AltarPattern() {}

    /** @return null if the altar is complete, otherwise a short description of the first problem. */
    public static String validate(ServerWorld w, BlockPos core) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean inner = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                Block need = inner ? Blocks.GOLD_BLOCK : Blocks.CHISELED_QUARTZ_BLOCK;
                BlockPos p = core.add(dx, -1, dz);
                if (!w.getBlockState(p).isOf(need)) return "Missing " + (inner ? "Gold Block" : "Chiseled Quartz Block") + " at " + p.toShortString();
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int h = 0; h <= 2; h++) {
                    BlockPos p = core.add(2 * sx, h, 2 * sz);
                    if (!w.getBlockState(p).isOf(Blocks.QUARTZ_PILLAR)) return "Missing Quartz Pillar at " + p.toShortString();
                }
                BlockPos top = core.add(2 * sx, 3, 2 * sz);
                if (!w.getBlockState(top).isOf(Blocks.SEA_LANTERN)) return "Missing Sea Lantern at " + top.toShortString();
            }
        }
        return null;
    }

    public static String description() {
        return "Altar: a 3x3 of Gold Blocks under the Ritual Core ringed by 16 Chiseled Quartz (5x5 plate); "
                + "a Quartz Pillar three high on each corner, each topped with a Sea Lantern.";
    }
}
