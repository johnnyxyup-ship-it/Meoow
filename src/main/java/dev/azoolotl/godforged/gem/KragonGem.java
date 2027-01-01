package dev.azoolotl.godforged.gem;

import dev.azoolotl.godforged.ability.KragonAbilities;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;

/**
 * KRAGON: absolute fire and draconic battlefield control.
 * Passive: strongly reduced freezing (buildup melts away, freeze damage is cut to a third, see ModEvents) and a small
 * Speed bonus while standing on snow or ice.
 */
public final class KragonGem extends Gem {
    public KragonGem() {
        super("kragon", 0xE02B2B,
                new Ability("Karnage", 1000, KragonAbilities::karnage),
                new Ability("World's End", 2600, KragonAbilities::worldsEnd));
    }

    @Override
    public void passive(ServerPlayerEntity p, long serverTick) {
        p.setFrozenTicks(Math.max(0, p.getFrozenTicks() - 60)); // freezing buildup melts away
        BlockPos feet = p.getBlockPos();
        BlockState here = p.getEntityWorld().getBlockState(feet);
        BlockState below = p.getEntityWorld().getBlockState(feet.down());
        boolean cold = here.isIn(BlockTags.SNOW) || below.isIn(BlockTags.SNOW) || below.isIn(BlockTags.ICE);
        if (cold) pulse(p, net.minecraft.entity.effect.StatusEffects.SPEED, 0, 50); // small bonus on snow and ice
    }
}
