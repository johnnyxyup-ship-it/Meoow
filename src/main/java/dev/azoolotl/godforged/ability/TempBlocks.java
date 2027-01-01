package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.entity.boss.Encounter;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Temporary blocks (Glacies ice). Only ever placed into free air, never into a cell an entity occupies or the
 * boss arena, and removed again only if the cell is still exactly the block that was placed.
 */
public final class TempBlocks {
    private static final class Entry {
        final ServerWorld world;
        final BlockPos pos;
        final BlockState state;
        final long expires;

        Entry(ServerWorld world, BlockPos pos, BlockState state, long expires) {
            this.world = world;
            this.pos = pos;
            this.state = state;
            this.expires = expires;
        }
    }

    private static final List<Entry> LIST = new ArrayList<>();

    private TempBlocks() {}

    public static boolean place(ServerWorld w, BlockPos pos, BlockState st, int ticks) {
        if (!w.isInBuildLimit(pos) || Encounter.protects(w, pos)) return false;
        BlockState cur = w.getBlockState(pos);
        if (!(cur.isAir() || cur.isReplaceable())) return false;
        if (!w.getEntitiesByClass(LivingEntity.class, new Box(pos), e -> true).isEmpty()) return false;
        w.setBlockState(pos, st, Block.NOTIFY_ALL);
        LIST.add(new Entry(w, pos.toImmutable(), st, Flags.tick + ticks));
        return true;
    }

    public static void tick() {
        if (LIST.isEmpty()) return;
        for (Iterator<Entry> it = LIST.iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (Flags.tick < e.expires) continue;
            if (e.world.getBlockState(e.pos) == e.state) e.world.setBlockState(e.pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
            it.remove();
        }
    }

    public static void clearAll() {
        for (Entry e : LIST) {
            if (e.world.getBlockState(e.pos) == e.state) e.world.setBlockState(e.pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
        }
        LIST.clear();
    }
}
