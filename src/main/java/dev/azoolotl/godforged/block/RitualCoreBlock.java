package dev.azoolotl.godforged.block;

import dev.azoolotl.godforged.ritual.RitualManager;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** The heart of a Divine Altar. Right-click it (on a valid altar) to choose and begin a ritual. */
public class RitualCoreBlock extends Block {
    public RitualCoreBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (player instanceof ServerPlayerEntity sp && world instanceof ServerWorld sw) RitualManager.openMenu(sp, sw, pos);
        return ActionResult.SUCCESS;
    }
}
