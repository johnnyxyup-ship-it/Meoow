package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.Summons;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.entity.EntityType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

/** DOMINION gem: Piglin Legion (G) and Warden (H). All AI/ownership logic is in {@link Summons}. */
public final class DominionAbilities {
    private DominionAbilities() {}

    public static boolean legion(ServerPlayerEntity p) {
        int missing = Config.maxPiglins - Summons.count(p.getUuid(), EntityType.PIGLIN_BRUTE);
        if (missing <= 0) {
            Msg.bar(p, "Your legion is already at full strength.");
            return false;
        }
        int spawned;
        try {
            spawned = Summons.spawnBrutes(p);
        } catch (Throwable t) {
            dev.azoolotl.godforged.GodForged.LOG.error("Dominion: Piglin Legion failed", t);
            Msg.chat(p, "Piglin Legion failed (" + t.getClass().getSimpleName() + ": " + t.getMessage() + "). Please send the server log.");
            return false;
        }
        if (spawned > 0) Scheduler.add(p.getUuid(), new LegionWatch(p.getUuid()), false);
        if (spawned <= 0) {
            Msg.bar(p, "The legion could not manifest here (see server log).");
            return false;
        }
        ServerWorld w = Compat.world(p);
        Vec3d at = p.getEntityPos();
        Compat.lightning(w, at);
        Wave.spawn(w, at.add(0, 0.2, 0), ParticleTypes.SOUL_FIRE_FLAME, 6, 8, 0);
        Wave.spawn(w, at.add(0, 0.2, 0), ParticleTypes.WITCH, 4, 6, 2);
        Fx.sphere(w, ParticleTypes.SOUL, at.add(0, 1, 0), 1.2, 40);
        Compat.sound(w, at, SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f, 0.8f);
        Compat.sound(w, at, SoundEvents.ENTITY_PIGLIN_BRUTE_ANGRY, 1.4f, 0.8f);
        CameraFx.shake(w, at, 24, 0.5f, 8, 0f);
        Msg.bar(p, "Piglin Legion: " + spawned + " brute(s) answer your call.");
        return true;
    }

    /** A second after the legion appears: if no brute is left, say so instead of failing silently. */
    private static final class LegionWatch extends PlayerTask {
        LegionWatch(java.util.UUID id) {
            super(id);
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            if (t < 20) return false;
            if (Summons.count(p.getUuid(), EntityType.PIGLIN_BRUTE) == 0) {
                dev.azoolotl.godforged.GodForged.LOG.warn("Dominion: every Piglin Brute of {} vanished within a second of spawning", p.getName().getString());
                Msg.chat(p, "The Piglin Legion vanished right after appearing. Check the server log for 'Dominion' and whether the world difficulty is Peaceful.");
            }
            return true;
        }
    }

    public static boolean warden(ServerPlayerEntity p) {
        if (!Summons.spawnWarden(p)) {
            Msg.bar(p, "The Warden could not manifest here (see server log).");
            return false;
        }
        ServerWorld w = Compat.world(p);
        Vec3d at = p.getEntityPos();
        Compat.lightning(w, at);
        Wave.spawn(w, at.add(0, 0.2, 0), ParticleTypes.SCULK_SOUL, 8, 10, 0);
        Wave.spawn(w, at.add(0, 0.2, 0), ParticleTypes.SOUL_FIRE_FLAME, 5, 7, 3);
        Fx.sphere(w, ParticleTypes.SCULK_SOUL, at.add(0, 1, 0), 1.5, 50);
        Compat.sound(w, at, SoundEvents.ENTITY_WARDEN_EMERGE, 1.6f, 1.0f);
        Compat.sound(w, at, SoundEvents.ENTITY_WARDEN_ROAR, 1.2f, 0.9f);
        CameraFx.shake(w, at, 32, 0.8f, 12, 0f);
        return true;
    }
}
