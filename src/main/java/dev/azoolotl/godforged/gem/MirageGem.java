package dev.azoolotl.godforged.gem;

import dev.azoolotl.godforged.ability.MirageAbilities;
import net.minecraft.server.network.ServerPlayerEntity;

/** MIRAGE: illusion, deception and spatial manipulation. The 20 % evade passive lives in ModEvents#allowDamage. */
public final class MirageGem extends Gem {
    public MirageGem() {
        super("mirage", 0x9B4DFF,
                new Ability("Phantom Dominion", 900, MirageAbilities::dominion),
                new Ability("Reality Break", 1800, MirageAbilities::realityBreak));
    }

    @Override
    public void passive(ServerPlayerEntity p, long serverTick) {
        // event driven: see ModEvents#allowDamage (evade chance)
    }
}
