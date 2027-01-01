package dev.azoolotl.godforged.gem;

import dev.azoolotl.godforged.ability.UmbraAbilities;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * UMBRA: shadow, stealth and execution. Passive: permanent Night Vision and Strength I, Strength II whenever the
 * bearer stands in the dark (light level 7 or lower).
 */
public final class UmbraGem extends Gem {
    public UmbraGem() {
        super("umbra", 0x7A4DFF,
                new Ability("Shadow Step", 700, UmbraAbilities::step),
                new Ability("Eclipse", 1800, UmbraAbilities::eclipse));
    }

    @Override
    public void passive(ServerPlayerEntity p, long serverTick) {
        if (serverTick % 40 != 0) return;
        pulse(p, StatusEffects.NIGHT_VISION, 0, 320);
        boolean dark = p.getEntityWorld().getLightLevel(p.getBlockPos()) <= 7;
        pulse(p, StatusEffects.STRENGTH, dark ? 1 : 0, 120);
    }
}
