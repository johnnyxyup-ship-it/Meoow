package dev.azoolotl.godforged.gem;

import dev.azoolotl.godforged.item.GemItem;
import dev.azoolotl.godforged.item.ModComponents;
import dev.azoolotl.godforged.registry.DivineRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class Gems {
    public static final Map<String, Gem> ALL = new LinkedHashMap<>();

    static {
        reg(new GodforgedGem());
        reg(new CrimsonGem());
        reg(new AzureVoidGem());
        reg(new VitalisGem());
        reg(new DominionGem());
        reg(new CataclysmGem());
        reg(new TempestGem());
        reg(new ChronosGem());
        reg(new UmbraGem());
        reg(new GlaciesGem());
        reg(new MirageGem());
        reg(new KragonGem());
    }

    private Gems() {}

    private static void reg(Gem g) {
        ALL.put(g.id, g);
    }

    public static Gem get(String id) {
        return ALL.get(id);
    }

    public static Gem of(ItemStack s) {
        return s.getItem() instanceof GemItem gi ? gi.gem : null;
    }

    // ------------------------------------------------------------------ client-safe (loose) lookups

    /** Gem in the main hand, then off hand, then the first gem in the inventory. Used by the client for key feedback. */
    public static Gem activeGem(PlayerEntity p) {
        Gem g = of(p.getMainHandStack());
        if (g != null) return g;
        g = of(p.getOffHandStack());
        if (g != null) return g;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            g = of(inv.getStack(i));
            if (g != null) return g;
        }
        return ShogunBlade.heldBy(p);
    }

    /** Loose check (any item of that gem). Server code that gates gameplay must use PlayerGems.has instead. */
    public static boolean carries(PlayerEntity p, String id) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            Gem g = of(inv.getStack(i));
            if (g != null && g.id.equals(id)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ server-side strict selection

    public record Selection(Gem gem, ItemStack stack, String error) {}

    /** Why this stack cannot be used by this player right now, or null if it can. */
    public static String validate(ServerPlayerEntity p, Gem g, ItemStack st) {
        String serial = st.get(ModComponents.GEM_SERIAL);
        if (serial == null || !DivineRegistry.isCurrent(g.id, serial)) return "This is not the legitimate " + g.displayName() + " gem.";
        if (st.contains(ModComponents.UNATTUNED)) return "Right-click the gem to attune it first.";
        UUID owner = DivineRegistry.ownerOf(g.id);
        if (!p.getUuid().equals(owner)) return "This gem is bound to someone else. Right-click it to take it for yourself.";
        return null;
    }

    /**
     * Picks the gem the keys should act on: a usable gem in the main hand, then the off hand, then the inventory.
     * If none is usable the first gem found is returned together with the reason.
     */
    public static Selection select(ServerPlayerEntity p) {
        Selection firstBad = null;
        PlayerInventory inv = p.getInventory();
        ItemStack[] order = new ItemStack[inv.size() + 2];
        order[0] = p.getMainHandStack();
        order[1] = p.getOffHandStack();
        for (int i = 0; i < inv.size(); i++) order[i + 2] = inv.getStack(i);
        for (ItemStack st : order) {
            Gem g = of(st);
            if (g == null) continue;
            String err = validate(p, g, st);
            if (err == null) return new Selection(g, st, null);
            if (firstBad == null) firstBad = new Selection(g, st, err);
        }
        return firstBad;
    }

    // ------------------------------------------------------------------ inventory helpers

    public static void removeItems(ServerPlayerEntity p, String id) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            Gem g = of(inv.getStack(i));
            if (g != null && g.id.equals(id)) inv.setStack(i, ItemStack.EMPTY);
        }
    }
}
