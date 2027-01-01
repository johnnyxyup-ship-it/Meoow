package dev.azoolotl.godforged.effect;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;

/** Visual beacon on a dropped Forgemaster's Core so players can find and contest it. Cosmetic only. */
public final class CoreBeacon {
    public static final String TAG = "godforged_core";
    private static final Set<UUID> CORES = new HashSet<>();

    private CoreBeacon() {}

    public static void track(Entity e) {
        if (e instanceof ItemEntity && e.getCommandTags().contains(TAG)) CORES.add(e.getUuid());
    }

    public static void onUnload(Entity e) {
        if (e instanceof ItemEntity ie && ie.getRemovalReason() != null && ie.getRemovalReason().shouldDestroy()) CORES.remove(e.getUuid());
    }

    public static void tick(MinecraftServer server, long tick) {
        if (CORES.isEmpty() || tick % 10 != 0) return;
        for (Iterator<UUID> it = CORES.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            for (ServerWorld w : server.getWorlds()) {
                Entity e = w.getEntity(id);
                if (e == null) continue;
                Vec3d at = e.getEntityPos().add(0, 0.4, 0);
                Fx.pillar(w, ParticleTypes.END_ROD, at, 7, 0.9);
                Fx.burst(w, ParticleTypes.WAX_ON, at.add(0, 0.5, 0), 6, 0.35, 0.05);
                if (tick % 40 == 0) {
                    Wave.spawn(w, at, ParticleTypes.WITCH, 3.0, 10, 0);
                    Fx.helix(w, ParticleTypes.END_ROD, at, new Vec3d(0, 1, 0), 1.0, (int) tick, 4);
                }
                break;
            }
        }
    }
}
