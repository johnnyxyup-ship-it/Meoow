package dev.azoolotl.godforged.item;

import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.registry.GemGuard;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** Shogun's Oath: right-click to swear it and receive the Shogun Blade. The oath is consumed. */
public class ShogunsOathItem extends Item {
    public ShogunsOathItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        if (user instanceof ServerPlayerEntity sp) swear(sp, hand);
        return ActionResult.SUCCESS;
    }

    /** Swaps the oath in the given hand for the Shogun Blade. Also called from the use-item event (see ModEvents). */
    public static ActionResult swear(ServerPlayerEntity sp, Hand hand) {
        dev.azoolotl.godforged.GodForged.LOG.info("{} swore Shogun's Oath", sp.getName().getString());
        ItemStack blade = new ItemStack(ModItems.SHOGUN_BLADE);
        sp.setStackInHand(hand, blade); // the oath is one item (stack size 1) and becomes the blade in the same slot
        sp.getInventory().markDirty();
        var w = Compat.world(sp);
        Fx.sphere(w, ParticleTypes.CRIMSON_SPORE, sp.getEntityPos().add(0, 1, 0), 1.4, 60);
        Fx.burst(w, ParticleTypes.SWEEP_ATTACK, sp.getEntityPos().add(0, 1, 0), 6, 0.5, 0.0);
        Compat.sound(w, sp.getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.6f, 0.6f);
        Compat.sound(w, sp.getEntityPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, 1.0f, 1.6f);
        Msg.chat(sp, "You swear the oath. The Shogun Blade answers.");
        return ActionResult.SUCCESS;
    }
}
