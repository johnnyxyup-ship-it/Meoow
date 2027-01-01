package dev.azoolotl.godforged.registry;

import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.item.ModComponents;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Which gems a player can actually USE right now: a legitimate (registry-current), attuned item in their
 * inventory that the registry says they own. Refreshed once a second, so passives and event hooks can ask
 * cheaply. Active abilities re-validate in real time (see Gems#select).
 */
public final class PlayerGems {
    private static final Map<UUID, Set<String>> CACHE = new HashMap<>();

    private PlayerGems() {}

    public static void refresh(ServerPlayerEntity p) {
        Set<String> s = new HashSet<>();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            Gem g = Gems.of(st);
            if (g == null) continue;
            String serial = st.get(ModComponents.GEM_SERIAL);
            if (serial != null && DivineRegistry.isCurrent(g.id, serial) && !st.contains(ModComponents.UNATTUNED)
                    && p.getUuid().equals(DivineRegistry.ownerOf(g.id))) {
                s.add(g.id);
            }
        }
        CACHE.put(p.getUuid(), s);
    }

    public static boolean has(ServerPlayerEntity p, String gemId) {
        Set<String> s = CACHE.get(p.getUuid());
        return s != null && s.contains(gemId);
    }

    public static Set<String> of(ServerPlayerEntity p) {
        Set<String> s = CACHE.get(p.getUuid());
        return s == null ? Set.of() : s;
    }

    public static void clear(UUID id) {
        CACHE.remove(id);
    }
}
