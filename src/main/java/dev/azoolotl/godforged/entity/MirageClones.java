package dev.azoolotl.godforged.entity;

import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.util.Compat;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Bookkeeping for Mirage's decoys (vanilla Mannequin entities dressed as the caster). */
public final class MirageClones {
    private static final String TAG = "godforged_clone:";
    /** Clones that belong to a currently running Phantom Dominion; anything else found tagged is stale and removed. */
    private static final Set<UUID> ACTIVE = new HashSet<>();

    private MirageClones() {}

    public static String tag(UUID owner) {
        return TAG + owner;
    }

    /** The player a decoy belongs to, or null. */
    public static UUID ownerOf(Entity e) {
        for (String t : e.getCommandTags()) {
            if (t.startsWith(TAG)) {
                try {
                    return UUID.fromString(t.substring(TAG.length()));
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    public static boolean isClone(Entity e) {
        for (String t : e.getCommandTags()) if (t.startsWith(TAG)) return true;
        return false;
    }

    public static void register(UUID cloneId) {
        ACTIVE.add(cloneId);
    }

    public static void unregister(UUID cloneId) {
        ACTIVE.remove(cloneId);
    }

    /** A decoy that dies (or times out) dissolves into mirror shards: no death, no drops, the copied gear never reaches the ground. */
    public static void pop(Entity e) {
        if (e.getEntityWorld() instanceof ServerWorld w) {
            dev.azoolotl.godforged.effect.Props3D.shatter(w, e.getEntityPos().add(0, 1, 0), "shard_mirage", 9, 0.3, 0.55f, 12);
            Fx.burst(w, ParticleTypes.REVERSE_PORTAL, e.getEntityPos().add(0, 1, 0), 14, 0.5, 0.3);
            Compat.sound(w, e.getEntityPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.2f, 1.4f);
        }
        unregister(e.getUuid());
        e.discard();
    }

    /** After a restart or chunk reload, tagged clones that no task owns are leftovers. */
    public static void onLoad(Entity e) {
        if (isClone(e) && !ACTIVE.contains(e.getUuid())) e.discard();
    }
}
