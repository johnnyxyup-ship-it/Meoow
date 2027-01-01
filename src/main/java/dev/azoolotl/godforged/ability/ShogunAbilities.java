package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Shogun Blade abilities: Drawing Cut (G) and Crimson Tempest (H). */
public final class ShogunAbilities {
    private ShogunAbilities() {}

    // ===================================================================== DRAWING CUT

    public static boolean drawingCut(ServerPlayerEntity p) {
        Vec3d look = p.getRotationVector();
        Vec3d dir = new Vec3d(look.x, Math.max(-0.25, Math.min(0.35, look.y)), look.z).normalize();
        Scheduler.add(p.getUuid(), new Cut(p.getUuid(), dir), false);
        return true;
    }

    /** A short sheathed glint, then one dash of up to 14 blocks that cuts everything within 2.2 blocks of the path. */
    private static final class Cut extends PlayerTask {
        private static final int WINDUP = 6, DASH_TICKS = 4;
        private static final double MAX = 14.0;
        private final Vec3d dir;
        private Vec3d from, to;
        private final Set<UUID> hit = new LinkedHashSet<>();

        Cut(UUID id, Vec3d dir) {
            super(id);
            this.dir = dir;
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            if (t < WINDUP) { // the blade is half drawn: a thin red glint runs along the path
                Vec3d eye = p.getEyePos();
                Fx.line(w, ParticleTypes.CRIT, eye, eye.add(dir.multiply(MAX)), 1.2);
                Fx.burst(w, ParticleTypes.CRIMSON_SPORE, p.getEntityPos().add(0, 1, 0), 3, 0.4, 0.02);
                if (t == 0) Compat.sound(w, p.getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.4f, 0.6f);
                return false;
            }
            int d = t - WINDUP;
            if (d == 0) {
                from = p.getEntityPos();
                to = from.add(dir.multiply(freeDistance(p, w)));
                Flags.of(p.getUuid()).untouchableUntil = Flags.tick + DASH_TICKS + 6;
                Flags.of(p.getUuid()).noFallUntil = Flags.tick + 40;
                Compat.sound(w, from, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.6f, 0.6f);
                Compat.sound(w, from, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.7f, 1.8f);
            }
            if (d < DASH_TICKS) {
                Vec3d a = from.lerp(to, d / (double) DASH_TICKS), b = from.lerp(to, (d + 1) / (double) DASH_TICKS);
                Compat.teleport(p, b.x, b.y, b.z);
                Fx.line(w, ParticleTypes.SWEEP_ATTACK, a.add(0, 1, 0), b.add(0, 1, 0), 1.0);
                Fx.line(w, ParticleTypes.CRIMSON_SPORE, a.add(0, 0.9, 0), b.add(0, 0.9, 0), 0.3);
                Fx.burst(w, ParticleTypes.CRIT, b.add(0, 1, 0), 10, 0.5, 0.2);
                for (LivingEntity e : Targeting.nearby(p, b.add(0, 0.5, 0), 2.2)) {
                    if (!hit.add(e.getUuid())) continue;
                    Combat.hit(p, e, 20f);
                    Combat.knock(e, a, 0.6, 0.35, dir);
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 1, false, true, true));
                    Fx.burst(w, ParticleTypes.SWEEP_ATTACK, e.getEntityPos().add(0, e.getHeight() * 0.5, 0), 3, 0.3, 0.0);
                    Compat.sound(w, e.getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.2f, 0.8f);
                }
                return false;
            }
            // the cuts land a moment after the blade passes: a crossing slash on every victim
            for (UUID u : hit) {
                if (w.getEntity(u) instanceof LivingEntity e && e.isAlive()) {
                    Vec3d c = e.getEntityPos().add(0, e.getHeight() * 0.5, 0);
                    Fx.line(w, ParticleTypes.CRIT, c.add(-1, 1, -1), c.add(1, -1, 1), 0.3);
                    Fx.line(w, ParticleTypes.CRIT, c.add(1, 1, -1), c.add(-1, -1, 1), 0.3);
                    Combat.hit(p, e, 8f);
                    Compat.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 1.3f);
                }
            }
            if (!hit.isEmpty()) CameraFx.shake(w, p.getEntityPos(), 20, 0.5f, 5, 0f);
            Compat.sound(w, p.getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.0f, 1.2f); // the blade slides home
            return true;
        }

        /** Distance the dash may cover before a wall stops it (checked at feet and head height). */
        private double freeDistance(ServerPlayerEntity p, ServerWorld w) {
            double best = MAX;
            for (double h : new double[]{0.2, 1.7}) {
                Vec3d s = p.getEntityPos().add(0, h, 0);
                HitResult r = w.raycast(new RaycastContext(s, s.add(dir.multiply(MAX + 0.6)),
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
                if (r.getType() != HitResult.Type.MISS) best = Math.min(best, Math.max(0, r.getEntityPos().distanceTo(s) - 0.6));
            }
            return best;
        }
    }

    // ===================================================================== CRIMSON TEMPEST

    public static boolean crimsonTempest(ServerPlayerEntity p) {
        if (Targeting.nearby(p, p.getEntityPos(), 7).isEmpty()) {
            Msg.bar(p, "No enemies in range.");
            return false;
        }
        Scheduler.add(p.getUuid(), new Tempest(p.getUuid()), false);
        return true;
    }

    /** 2.5 seconds of whirling cuts around the bearer (six pulses), then a shockwave. The bearer can still move. */
    private static final class Tempest extends PlayerTask {
        private static final int SPIN = 50;
        private static final double RADIUS = 5.0;

        Tempest(UUID id) {
            super(id);
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            Vec3d c = p.getEntityPos();
            if (t == 0) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, SPIN + 10, 1, true, false, true));
                Compat.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.6f, 0.5f);
            }
            if (t < SPIN) {
                double a = t * 0.55; // two interleaved arms of crimson sweeps
                for (int arm = 0; arm < 2; arm++) {
                    double ang = a + arm * Math.PI;
                    Vec3d pt = c.add(Math.cos(ang) * RADIUS * 0.8, 1.0, Math.sin(ang) * RADIUS * 0.8);
                    Fx.line(w, ParticleTypes.CRIMSON_SPORE, c.add(0, 1, 0), pt, 0.5);
                    Fx.burst(w, ParticleTypes.SWEEP_ATTACK, pt, 1, 0, 0);
                }
                if (t % 5 == 0) Fx.ring(w, ParticleTypes.CRIT, c.add(0, 0.2 + (t % 10) * 0.1, 0), RADIUS, 36);
                if (t % 8 == 4) {
                    Compat.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.8f + (t % 16) * 0.02f);
                    for (LivingEntity e : Targeting.nearby(p, c, RADIUS)) {
                        Combat.hit(p, e, 7f);
                        Vec3d pull = c.subtract(e.getEntityPos()).multiply(0.12, 0, 0.12); // drag them into the blades
                        Compat.launch(e, new Vec3d(pull.x, 0.1, pull.z));
                    }
                }
                return false;
            }
            // finisher
            for (LivingEntity e : Targeting.nearby(p, c, RADIUS + 2)) {
                Combat.hit(p, e, 18f);
                Combat.knock(e, c, 1.5, 0.8, p.getRotationVector());
            }
            Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.CRIMSON_SPORE, RADIUS + 2, 8, 0);
            Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.SWEEP_ATTACK, RADIUS + 1, 6, 1);
            Fx.sphere(w, ParticleTypes.CRIT, c.add(0, 1, 0), 2.5, 80);
            Compat.sound(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.4f, 1.3f);
            Compat.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.6f, 0.6f);
            CameraFx.shake(w, c, 28, 0.8f, 8, 0f);
            return true;
        }
    }

    // ===================================================================== passive

    /** Bloodthirst: the holder heals for a share of the damage dealt (never more than 6 health per hit). */
    public static void bloodthirst(ServerPlayerEntity p, float dealt) {
        if (dealt <= 0) return;
        p.heal(Math.min(6f, dealt * 0.15f));
    }
}
