package dev.azoolotl.godforged.gem;

import dev.azoolotl.godforged.ability.GlaciesAbilities;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * GLACIES: absolute cold. Passive: Resistance I, immunity to freezing (and powder snow), and anything that
 * strikes the bearer is chilled (see ModEvents#afterDamage).
 */
public final class GlaciesGem extends Gem {
    public GlaciesGem() {
        super("glacies", 0x8FE3FF,
                new Ability("Absolute Zero", 1100, GlaciesAbilities::zero),
                new Ability("Blizzard", 2000, GlaciesAbilities::blizzard));
    }

    @Override
    public void passive(ServerPlayerEntity p, long serverTick) {
        p.setFrozenTicks(0); // never freezes, whatever the source
        if (serverTick % 40 != 0) return;
        pulse(p, StatusEffects.RESISTANCE, 0, 120);
    }
}
