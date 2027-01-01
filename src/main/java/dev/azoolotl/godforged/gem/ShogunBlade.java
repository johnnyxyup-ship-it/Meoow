package dev.azoolotl.godforged.gem;

import dev.azoolotl.godforged.ability.ShogunAbilities;
import dev.azoolotl.godforged.item.ShogunBladeItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/** Pseudo-gem for the Shogun Blade: not unique, not in the registry, active only while held in the main hand. */
public final class ShogunBlade {
    public static final Gem GEM = new BladeGem();

    private ShogunBlade() {}

    /** The blade's ability set if the player holds the blade in the main hand, else null. */
    public static Gem heldBy(PlayerEntity p) {
        return p.getMainHandStack().getItem() instanceof ShogunBladeItem ? GEM : null;
    }

    private static final class BladeGem extends Gem {
        BladeGem() {
            super("shogun_blade", 0xC81E2D,
                    new Ability("Drawing Cut", 400, ShogunAbilities::drawingCut),
                    new Ability("Crimson Tempest", 900, ShogunAbilities::crimsonTempest));
        }

        @Override
        public void passive(ServerPlayerEntity p, long serverTick) {
            // event driven: bloodthirst lives in ModEvents#afterDamage
        }
    }
}
