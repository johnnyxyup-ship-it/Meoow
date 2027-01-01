package dev.azoolotl.godforged.ritual;

import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.item.GemLore;
import dev.azoolotl.godforged.item.ModItems;
import dev.azoolotl.godforged.registry.DivineRegistry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** The Ritual Core's menu: every gem, its ingredients (with what you have), and whether the slot is still free. */
public final class RitualSelectHandler extends GenericContainerScreenHandler {
    private final List<Gem> gems;
    private final ServerWorld world;
    private final BlockPos core;
    private final ServerPlayerEntity player;

    public RitualSelectHandler(int syncId, PlayerInventory inv, SimpleInventory menu, List<Gem> gems, ServerWorld world, BlockPos core) {
        super(ScreenHandlerType.GENERIC_9X2, syncId, inv, menu, 2);
        this.gems = gems;
        this.world = world;
        this.core = core;
        this.player = inv.player instanceof ServerPlayerEntity sp ? sp : null;
    }

    static int count(ServerPlayerEntity p, Item item) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(item)) n += inv.getStack(i).getCount();
        return n;
    }

    private static ItemStack entry(ServerPlayerEntity p, Gem g) {
        DivineRegistry.Status st = DivineRegistry.status(g.id);
        RitualRecipes.Recipe rec = RitualRecipes.get(g.id);
        List<Text> lore = new ArrayList<>();
        if (st != DivineRegistry.Status.AVAILABLE || rec == null) {
            ItemStack locked = new ItemStack(Items.BARRIER);
            locked.set(DataComponentTypes.CUSTOM_NAME, Text.literal(g.displayName() + " (locked)").formatted(Formatting.DARK_GRAY, Formatting.BOLD));
            lore.add(Text.literal(st == DivineRegistry.Status.RESERVED ? "A ritual already holds this gem." : "This gem is already claimed.").formatted(Formatting.RED, Formatting.BOLD));
            locked.set(DataComponentTypes.LORE, new LoreComponent(lore));
            return locked;
        }
        ItemStack stack = new ItemStack(ModItems.GEMS.get(g.id));
        boolean all = true;
        lore.add(Text.literal("Ingredients (all consumed at the start):").formatted(Formatting.GOLD, Formatting.BOLD));
        for (RitualRecipes.Ing ing : rec.ingredients()) {
            int have = count(p, ing.item());
            boolean ok = have >= ing.count();
            all &= ok;
            lore.add(Text.literal((ok ? "  \u2714 " : "  \u2718 ") + ing.count() + "x " + ing.item().getName().getString() + "  (you have " + have + ")")
                    .formatted(ok ? Formatting.GREEN : Formatting.RED));
        }
        lore.add(Text.literal(" "));
        lore.add(Text.literal("G - " + g.ability(1).name()).formatted(Formatting.GRAY));
        lore.add(Text.literal("H - " + g.ability(2).name()).formatted(Formatting.GRAY));
        lore.add(Text.literal(" "));
        lore.add(all ? Text.literal("Click to begin the 10 minute ritual.").formatted(Formatting.YELLOW, Formatting.BOLD)
                : Text.literal("You are missing ingredients.").formatted(Formatting.RED));
        stack.set(DataComponentTypes.LORE, new LoreComponent(lore));
        return stack;
    }

    public static SimpleInventory build(ServerPlayerEntity p, List<Gem> gems) {
        SimpleInventory menu = new SimpleInventory(18);
        for (int i = 0; i < gems.size() && i < 18; i++) menu.setStack(i, entry(p, gems.get(i)));
        return menu;
    }

    private void refresh() {
        if (player == null) return;
        for (int i = 0; i < gems.size() && i < 18; i++) getInventory().setStack(i, entry(player, gems.get(i)));
    }

    @Override
    public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity p) {
        if (p instanceof ServerPlayerEntity sp && actionType == SlotActionType.PICKUP && slotIndex >= 0 && slotIndex < gems.size()) {
            RitualManager.tryStart(sp, world, core, gems.get(slotIndex));
            if (DivineRegistry.ritual() != null) sp.closeHandledScreen();
            else refresh();
        }
        syncState();
    }

    @Override
    public ItemStack quickMove(PlayerEntity p, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canUse(PlayerEntity p) {
        return true;
    }
}
