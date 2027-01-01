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
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * The Forgemaster's Core menu. A server-side chest GUI (vanilla clients need nothing installed). Free gems show
 * their icon, lore and abilities; claimed or reserved gems show as locked. A click is one server-side registry
 * transaction: only if it succeeds is the Core consumed and an UNATTUNED gem given.
 */
public final class GemSelectHandler extends GenericContainerScreenHandler {
    private final List<Gem> gems;

    public GemSelectHandler(int syncId, PlayerInventory inv, SimpleInventory menu, List<Gem> gems) {
        super(ScreenHandlerType.GENERIC_9X2, syncId, inv, menu, 2);
        this.gems = gems;
    }

    private static ItemStack entry(Gem g) {
        DivineRegistry.Status st = DivineRegistry.status(g.id);
        if (st == DivineRegistry.Status.AVAILABLE) {
            ItemStack stack = new ItemStack(ModItems.GEMS.get(g.id));
            List<Text> lore = new ArrayList<>(GemLore.lines(g, false));
            lore.add(Text.literal(" "));
            lore.add(Text.literal("Click to choose this gem.").formatted(Formatting.YELLOW, Formatting.BOLD));
            stack.set(DataComponentTypes.LORE, new LoreComponent(lore));
            return stack;
        }
        ItemStack locked = new ItemStack(Items.BARRIER);
        locked.set(DataComponentTypes.CUSTOM_NAME, Text.literal(g.displayName() + " (locked)").formatted(Formatting.DARK_GRAY, Formatting.BOLD));
        List<Text> lore = new ArrayList<>();
        lore.add(Text.literal(st == DivineRegistry.Status.RESERVED ? "A ritual is forming this gem." : "Already claimed by someone.").formatted(Formatting.RED, Formatting.BOLD));
        lore.add(Text.literal(" "));
        lore.addAll(GemLore.lines(g, false));
        locked.set(DataComponentTypes.LORE, new LoreComponent(lore));
        return locked;
    }

    public static SimpleInventory buildMenu(ServerPlayerEntity p, List<Gem> gems) {
        SimpleInventory menu = new SimpleInventory(18);
        for (int i = 0; i < gems.size() && i < 18; i++) menu.setStack(i, entry(gems.get(i)));
        return menu;
    }

    private void refresh() {
        for (int i = 0; i < gems.size() && i < 18; i++) getInventory().setStack(i, entry(gems.get(i)));
    }

    @Override
    public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
        if (player instanceof ServerPlayerEntity sp && actionType == SlotActionType.PICKUP && slotIndex >= 0 && slotIndex < gems.size()) {
            choose(sp, gems.get(slotIndex));
        }
        syncState(); // every other click is ignored; resync so the client never keeps a phantom item on its cursor
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return true;
    }

    private void choose(ServerPlayerEntity sp, Gem gem) {
        ItemStack core = findCore(sp);
        if (core == null) {
            Msg.bar(sp, "You no longer have a Forgemaster's Core.");
            sp.closeHandledScreen();
            return;
        }
        // one atomic registry transaction decides; two players clicking the same gem can never both succeed
        String serial = DivineRegistry.claimAvailable(gem.id, sp.getUuid(), "Forgemaster's Core");
        if (serial == null) {
            Msg.bar(sp, "The " + gem.displayName() + " gem is no longer available.");
            Compat.sound(Compat.world(sp), sp.getEntityPos(), SoundEvents.BLOCK_ANVIL_LAND, 0.8f, 1.6f);
            refresh();
            return;
        }
        core.decrement(1); // the Core is consumed only after the claim succeeded
        GemGuard.give(sp, GemGuard.stack(gem, serial, false)); // arrives UNATTUNED
        GemGuard.syncAll(Compat.server(sp));
        var w = Compat.world(sp);
        GemFx.activation(sp, gem, 1);
        Fx.sphere(w, GemFx.palette(gem.id).main(), sp.getEntityPos().add(0, 1, 0), 1.3, 60);
        Compat.sound(w, sp.getEntityPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, 1.4f, 1.3f);
        Msg.chat(sp, "The " + gem.displayName() + " gem is yours. Right-click it to attune it.");
        sp.closeHandledScreen();
    }

    private static ItemStack findCore(ServerPlayerEntity p) {
        if (p.getMainHandStack().isOf(ModItems.FORGEMASTERS_CORE)) return p.getMainHandStack();
        if (p.getOffHandStack().isOf(ModItems.FORGEMASTERS_CORE)) return p.getOffHandStack();
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(ModItems.FORGEMASTERS_CORE)) return inv.getStack(i);
        return null;
    }
}
