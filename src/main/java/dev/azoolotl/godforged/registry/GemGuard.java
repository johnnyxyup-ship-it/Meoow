package dev.azoolotl.godforged.registry;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.ability.Flags;
import dev.azoolotl.godforged.data.GemData;
import dev.azoolotl.godforged.data.ModData;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.item.GemLore;
import dev.azoolotl.godforged.item.ModComponents;
import dev.azoolotl.godforged.item.ModItems;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Enforces the registry in the physical world: stamps, validates and de-duplicates gem items, drops gems on
 * death (even with keepInventory), notices when the legitimate item is destroyed, and migrates legacy owners.
 */
public final class GemGuard {
    private GemGuard() {}

    // ------------------------------------------------------------------ stacks

    public static ItemStack stack(Gem g, String serial, boolean attuned) {
        ItemStack s = new ItemStack(ModItems.GEMS.get(g.id));
        s.set(ModComponents.GEM_SERIAL, serial);
        if (!attuned) {
            s.set(ModComponents.UNATTUNED, true);
            s.set(DataComponentTypes.LORE, new LoreComponent(GemLore.lines(g, true)));
        }
        return s;
    }

    public static void give(ServerPlayerEntity p, ItemStack stack) {
        if (!p.getInventory().insertStack(stack)) p.dropItem(stack, false);
    }

    // ------------------------------------------------------------------ periodic validation

    public static void tick(MinecraftServer server) {
        long t = Flags.tick;
        if (t % 10 == 0) scan(server, t % 100 == 0);
        if (t % 40 == 0) upkeep(server);
        if (t % 20 == 0) {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) PlayerGems.refresh(p);
        }
    }

    /** Dropped gems never despawn, cannot be destroyed (only the void could) and are lifted out of the void if they fall in. */
    private static void upkeep(MinecraftServer server) {
        for (ServerWorld w : server.getWorlds()) {
            for (net.minecraft.entity.Entity e : w.iterateEntities()) {
                if (!(e instanceof ItemEntity ie) || Gems.of(ie.getStack()) == null) continue;
                ie.setNeverDespawn();
                ie.setInvulnerable(true);
                ie.setGlowing(true);
                if (ie.getY() < w.getBottomY() + 2) {
                    int top = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(ie.getX()), (int) Math.floor(ie.getZ()));
                    Compat.teleport(ie, ie.getX(), top + 1, ie.getZ());
                    ie.setVelocity(Vec3d.ZERO);
                }
            }
        }
    }

    private static void scan(MinecraftServer server, boolean enderChests) {
        Set<String> seen = new HashSet<>();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            check(p, p.getInventory(), seen);
            if (enderChests) check(p, p.getEnderChestInventory(), seen);
        }
    }

    private static void check(ServerPlayerEntity p, Inventory inv, Set<String> seen) {
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            Gem g = Gems.of(st);
            if (g == null) continue;
            String serial = st.get(ModComponents.GEM_SERIAL);
            if (serial == null && DivineRegistry.isLegacyFor(g.id, p.getUuid())) { // an old item of a migrated owner: stamp it
                serial = DivineRegistry.serialOf(g.id);
                st.set(ModComponents.GEM_SERIAL, serial);
                DivineRegistry.markStamped(g.id);
            }
            if (st.getCount() != 1 || serial == null || !DivineRegistry.isCurrent(g.id, serial)) {
                inv.setStack(i, ItemStack.EMPTY);
                Msg.chat(p, "A counterfeit " + g.displayName() + " gem crumbles to dust in your hands.");
                GodForged.LOG.warn("Destroyed counterfeit {} gem (serial {}) held by {}", g.id, serial, p.getName().getString());
            } else if (!seen.add(serial)) {
                inv.setStack(i, ItemStack.EMPTY);
                Msg.chat(p, "A duplicate " + g.displayName() + " gem vanishes.");
                GodForged.LOG.warn("Destroyed duplicate {} gem (serial {}) held by {}", g.id, serial, p.getName().getString());
            }
        }
    }

    // ------------------------------------------------------------------ ownership cache

    public static void syncOwned(ServerPlayerEntity p) {
        GemData d = ModData.of(p);
        d.owned.clear();
        d.owned.addAll(DivineRegistry.ownedBy(p.getUuid()));
        PlayerGems.refresh(p);
    }

    public static void syncAll(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) syncOwned(p);
    }

    /** A player joins: migrate legacy ownership once, then mirror the registry. */
    public static void onJoin(ServerPlayerEntity p) {
        GemData d = ModData.of(p);
        if (d.registryVersion == 0) {
            for (String id : new LinkedHashSet<>(d.owned)) {
                Gem g = Gems.get(id);
                if (g == null || p.getUuid().equals(DivineRegistry.ownerOf(id))) continue;
                String serial = DivineRegistry.adoptLegacy(id, p.getUuid());
                if (serial != null) {
                    if (!hasUnstamped(p, id)) give(p, stack(g, serial, true));
                    Msg.chat(p, "Your " + g.displayName() + " gem was registered in the Divine Registry.");
                } else {
                    Msg.chat(p, "Your old " + g.displayName() + " gem could not be registered: another one is already claimed.");
                }
            }
            d.registryVersion = 1;
        }
        syncOwned(p);
    }

    private static boolean hasUnstamped(ServerPlayerEntity p, String id) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            Gem g = Gems.of(inv.getStack(i));
            if (g != null && g.id.equals(id) && inv.getStack(i).get(ModComponents.GEM_SERIAL) == null) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ death: gems always drop

    /**
     * Moves every legitimate gem out of the inventory into the world, whatever keepInventory says. The dropped item
     * is unattuned, so whoever picks it up must attune it. The registry slot stays claimed; nothing is re-issued.
     */
    public static void dropAll(ServerPlayerEntity p) {
        ServerWorld w = Compat.world(p);
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            Gem g = Gems.of(st);
            if (g == null) continue;
            inv.setStack(i, ItemStack.EMPTY);
            String serial = st.get(ModComponents.GEM_SERIAL);
            if (serial == null || !DivineRegistry.isCurrent(g.id, serial)) continue; // counterfeits just vanish
            ItemStack drop = st.copy();
            drop.set(ModComponents.UNATTUNED, true);
            drop.set(DataComponentTypes.LORE, new LoreComponent(GemLore.lines(g, true)));
            ItemEntity ie = new ItemEntity(w, p.getX(), p.getY() + 0.5, p.getZ(), drop);
            ie.setPickupDelay(40);
            ie.setNeverDespawn();
            ie.setInvulnerable(true);
            ie.setGlowing(true); // easy to find
            ThreadLocalRandom r = ThreadLocalRandom.current();
            ie.setVelocity(r.nextDouble(-0.15, 0.15), 0.3, r.nextDouble(-0.15, 0.15));
            w.spawnEntity(ie);
            GodForged.LOG.info("{} dropped the {} gem on death at {}", p.getName().getString(), g.id, p.getBlockPos().toShortString());
        }
        PlayerGems.clear(p.getUuid());
    }

    // ------------------------------------------------------------------ destruction: despawn, void, cactus, lava ...

    /**
     * Called when an entity leaves the world. If it was the item entity of a legitimate gem and it was destroyed (not
     * picked up, not stored by a hopper), the slot is freed and the old serial is revoked.
     */
    public static void onEntityUnload(net.minecraft.entity.Entity entity, ServerWorld w) {
        if (!(entity instanceof ItemEntity ie)) return;
        var reason = ie.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return; // chunk unload / dimension change: still exists
        ItemStack st = ie.getStack();
        Gem g = Gems.of(st);
        if (g == null) return;
        String serial = st.get(ModComponents.GEM_SERIAL);
        if (serial == null || !DivineRegistry.isCurrent(g.id, serial)) return;
        if (DivineRegistry.status(g.id) == DivineRegistry.Status.RESERVED) return; // a ritual gem is handled by the ritual
        if (RegistryHooks.isExpectedRemoval(ie.getUuid())) return;
        for (ServerPlayerEntity p : w.getPlayers()) { // picked up: it is in that player's inventory now
            if (p.squaredDistanceTo(ie) <= 36 && holds(p, serial)) return;
        }
        if (containerHolds(w, ie.getBlockPos(), serial)) return; // sucked into a hopper / chest next to it
        DivineRegistry.reportDestroyed(g.id, serial, "destroyed in the world (" + reason + ") at " + ie.getBlockPos().toShortString());
    }

    private static boolean holds(ServerPlayerEntity p, String serial) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (serial.equals(inv.getStack(i).get(ModComponents.GEM_SERIAL))) return true;
        return false;
    }

    private static boolean containerHolds(ServerWorld w, BlockPos at, String serial) {
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) {
            BlockEntity be = w.getBlockEntity(at.add(dx, dy, dz));
            if (be instanceof Inventory inv) {
                for (int i = 0; i < inv.size(); i++) if (serial.equals(inv.getStack(i).get(ModComponents.GEM_SERIAL))) return true;
            }
        }
        return false;
    }

    /** Spawns a gem item entity (used by rituals and admin tools). */
    public static ItemEntity spawnItem(ServerWorld w, Vec3d at, ItemStack stack) {
        ItemEntity ie = new ItemEntity(w, at.x, at.y, at.z, stack);
        w.spawnEntity(ie);
        return ie;
    }
}
