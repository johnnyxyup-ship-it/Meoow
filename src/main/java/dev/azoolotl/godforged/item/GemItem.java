package dev.azoolotl.godforged.item;

import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.GemFx;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.registry.DivineRegistry;
import dev.azoolotl.godforged.registry.GemGuard;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/**
 * A unique gem item. Right-click attunes it: the registry validates the serial and moves ownership to the holder.
 * That is also how a gem is taken from a dead player or a chest: whoever holds the legitimate item can attune it.
 */
public class GemItem extends Item {
    public final Gem gem;

    public GemItem(Settings settings, Gem gem) {
        super(settings);
        this.gem = gem;
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        if (!(user instanceof ServerPlayerEntity sp)) return ActionResult.SUCCESS;
        ItemStack stack = user.getStackInHand(hand);
        String serial = stack.get(ModComponents.GEM_SERIAL);
        if (serial == null || !DivineRegistry.isCurrent(gem.id, serial)) {
            sp.setStackInHand(hand, ItemStack.EMPTY); // counterfeit: gone
            Msg.chat(sp, "This " + gem.displayName() + " gem is a counterfeit and crumbles to dust.");
            return ActionResult.SUCCESS;
        }
        boolean mine = sp.getUuid().equals(DivineRegistry.ownerOf(gem.id));
        if (mine && !stack.contains(ModComponents.UNATTUNED)) {
            Msg.bar(sp, "This gem is already attuned to you.");
            return ActionResult.SUCCESS;
        }
        if (!DivineRegistry.attune(gem.id, serial, sp.getUuid())) {
            Msg.bar(sp, "The gem refuses to attune.");
            return ActionResult.SUCCESS;
        }
        stack.remove(ModComponents.UNATTUNED);
        stack.set(DataComponentTypes.LORE, new LoreComponent(GemLore.lines(gem, false)));
        GemGuard.syncAll(Compat.server(sp));
        var w = Compat.world(sp);
        GemFx.activation(sp, gem, 1);
        Fx.sphere(w, GemFx.palette(gem.id).main(), sp.getEntityPos().add(0, 1, 0), 1.3, 60);
        Compat.sound(w, sp.getEntityPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, 1.4f, 1.3f);
        Msg.chat(sp, "The " + gem.displayName() + " gem binds itself to you.");
        return ActionResult.SUCCESS;
    }
}
