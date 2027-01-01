package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.UUID;

/** UMBRA gem: Shadow Step (G) and Eclipse (H). */
public final class UmbraAbilities {
    private UmbraAbilities() {}

    // ===================================================================== SHADOW STEP

    private static boolean clear(ServerWorld w, Vec3d v) {
        BlockPos bp = BlockPos.ofFloored(v);
        BlockState st = w.getBlockState(bp);
        return st.getCollisionShape(w, bp).isEmpty() && !st.getFluidState().isIn(FluidTags.LAVA);
    }

    private static double segmentDistance(Vec3d a, Vec3d b, Vec3d p) {
        Vec3d ab = b.subtract(a);
        double l2 = ab.lengthSquared();
        double t = l2 < 1e-6 ? 0 : Math.max(0, Math.min(1, p.subtract(a).dotProduct(ab) / l2));
        return p.distanceTo(a.add(ab.multiply(t)));
    }

    /**
     * Blinks up to 18 blocks along the line of sight, stopping before any solid block, and cuts down everything
     * the body passes through (22 armour-piercing damage, blindness, weakness). Brief invulnerability, no fall damage.
     */
    public static boolean step(ServerPlayerEntity p) {
        ServerWorld w = Compat.world(p);
        Vec3d start = p.getEntityPos();
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVector();
        double eyeOffset = eye.y - start.y;
        Vec3d dest = null;
        for (double s = 1.0; s <= 18.0; s += 0.5) {
            Vec3d e = eye.add(look.multiply(s));
            Vec3d feet = e.subtract(0, eyeOffset, 0);
            if (!clear(w, e) || !clear(w, feet)) break;
            dest = feet;
        }
        if (dest == null || dest.distanceTo(start) < 3.0) {
            Msg.bar(p, "No room to step.");
            return false;
        }

        Vec3d mid = start.add(dest).multiply(0.5);
        double reach = start.distanceTo(dest) / 2 + 3;
        for (LivingEntity e : Targeting.nearby(p, mid, reach)) {
            Vec3d center = e.getEntityPos().add(0, e.getHeight() * 0.5, 0);
            if (segmentDistance(start.add(0, 1, 0), dest.add(0, 1, 0), center) > 2.1) continue;
            Combat.magic(p, e, 22f);
            if (!e.isAlive()) continue;
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 80, 0, false, true, true));
            Vec3d dir = dest.subtract(start);
            Fx.slash(w, ParticleTypes.WITCH, center, dir, 2.4, 16);
            Fx.burst(w, ParticleTypes.LARGE_SMOKE, center, 14, 0.5, 0.08);
            Compat.sound(w, e.getEntityPos(), SoundEvents.ENTITY_PHANTOM_BITE, 1.2f, 0.7f);
        }

        // the trail: smoke, a violet seam, and an afterimage that lingers for a second and a half
        Fx.line(w, ParticleTypes.LARGE_SMOKE, start.add(0, 1, 0), dest.add(0, 1, 0), 0.5);
        Fx.line(w, ParticleTypes.REVERSE_PORTAL, start.add(0, 1.3, 0), dest.add(0, 1.3, 0), 0.4);
        Fx.line(w, ParticleTypes.WITCH, start.add(0, 0.6, 0), dest.add(0, 0.6, 0), 0.7);
        Fx.implosion(w, ParticleTypes.LARGE_SMOKE, start.add(0, 1, 0), 2.4, 30, 6);
        Fx.burst(w, ParticleTypes.REVERSE_PORTAL, start.add(0, 1, 0), 30, 0.5, 0.3);
        Wave.spawn(w, start.add(0, 0.2, 0), ParticleTypes.WITCH, 3.5, 5, 0);
        Compat.sound(w, start, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.3f, 0.5f);
        Scheduler.add(new UUID(0L, 0L), new Afterimage(w, start, dest), false);

        Compat.teleportFacing(p, dest.x, dest.y, dest.z, p.getYaw(), p.getPitch());
        Compat.launch(p, look.multiply(0.4));
        Flags.F f = Flags.of(p);
        f.untouchableUntil = Flags.tick + 10;
        f.noFallUntil = Flags.tick + 60;

        Fx.burst(w, ParticleTypes.LARGE_SMOKE, dest.add(0, 1, 0), 36, 0.7, 0.2);
        Fx.sphere(w, ParticleTypes.REVERSE_PORTAL, dest.add(0, 1, 0), 1.2, 40);
        Wave.spawn(w, dest.add(0, 0.2, 0), ParticleTypes.WITCH, 4, 6, 0);
        Compat.sound(w, dest, SoundEvents.ITEM_TRIDENT_RIPTIDE_1, 1.4f, 0.6f);
        Compat.sound(w, dest, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.8f);
        CameraFx.owner(p, 0.3f, 8, 0.07f);
        return true;
    }

    /** Dark smoke that hangs along the path for 30 ticks. Cosmetic only. */
    private static final class Afterimage implements Scheduler.Task {
        private final ServerWorld w;
        private final Vec3d a, b;
        private int age;

        Afterimage(ServerWorld w, Vec3d a, Vec3d b) {
            this.w = w;
            this.a = a;
            this.b = b;
        }

        @Override
        public boolean tick(MinecraftServer server) {
            if (age % 3 == 0) {
                for (int i = 0; i <= 5; i++) {
                    Vec3d at = a.add(b.subtract(a).multiply(i / 5.0)).add(0, 1, 0);
                    Fx.burst(w, ParticleTypes.LARGE_SMOKE, at, 3, 0.35, 0.01);
                }
            }
            return ++age >= 30;
        }
    }

    // ===================================================================== ECLIPSE

    public static boolean eclipse(ServerPlayerEntity p) {
        Scheduler.add(p.getUuid(), new Eclipse(p.getUuid()), false);
        return true;
    }

    /**
     * 8 seconds of night around the caster (radius 12, follows them): enemies are blinded, darkened, slowed and
     * drained; the caster turns invisible, fast and strong. The dark then collapses inward, dragging everything to
     * the centre for a final 20 damage.
     */
    private static final class Eclipse extends PlayerTask {
        private static final int DURATION = 160;
        private static final double RADIUS = 12.0;

        Eclipse(UUID id) {
            super(id);
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            Vec3d c = p.getEntityPos();
            if (t == 0) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, DURATION, 0, false, false, true));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, DURATION, 1, false, false, true));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, DURATION, 1, false, false, true));
                Compat.sound(w, c, SoundEvents.ENTITY_WITHER_SPAWN, 1.4f, 1.6f);
                Compat.sound(w, c, SoundEvents.ENTITY_ENDERMAN_STARE, 1.6f, 0.5f);
                Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.LARGE_SMOKE, RADIUS, 10, 0);
                Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.WITCH, RADIUS * 0.7, 9, 2);
                Fx.burst(w, ParticleTypes.SQUID_INK, c.add(0, 1, 0), 30, 1.0, 0.3);
                CameraFx.shake(w, c, 30, 0.5f, 10, 0f);
            }
            if (t >= DURATION) {
                collapse(p, w, c);
                return true;
            }
            if (t % 3 == 0) Fx.sphere(w, ParticleTypes.LARGE_SMOKE, c.add(0, 1, 0), RADIUS, 26);        // the dome of night
            if (t % 4 == 0) Fx.helix(w, ParticleTypes.REVERSE_PORTAL, c, new Vec3d(0, 1, 0), RADIUS * 0.9, t, 5);
            if (t % 6 == 0) {                                                                           // the black sun overhead
                Fx.ring(w, ParticleTypes.WITCH, c.add(0, 13, 0), 3.4, 22);
                Fx.ring(w, ParticleTypes.LARGE_SMOKE, c.add(0, 13, 0), 2.2, 14);
            }
            if (t % 20 == 0) Compat.sound(w, c, SoundEvents.BLOCK_PORTAL_AMBIENT, 0.9f, 0.5f);

            if (t % 5 == 0) {
                for (LivingEntity e : Targeting.nearby(p, c, RADIUS)) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 40, 0, false, false, true));
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0, false, false, true));
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 0, false, false, true));
                    if (t % 10 == 0) {
                        Combat.magic(p, e, 2.5f); // the dark gnaws, ignoring armour
                        Fx.burst(w, ParticleTypes.LARGE_SMOKE, e.getEntityPos().add(0, e.getHeight() * 0.5, 0), 6, 0.35, 0.03);
                    }
                }
            }
            return false;
        }

        private void collapse(ServerPlayerEntity p, ServerWorld w, Vec3d c) {
            for (LivingEntity e : Targeting.nearby(p, c, RADIUS + 2)) {
                Vec3d to = c.add(0, 1, 0).subtract(e.getEntityPos());
                double d = to.length();
                if (d > 0.5) Compat.launch(e, to.multiply(1.1 / d).add(0, 0.3, 0)); // dragged to the middle
                Combat.magic(p, e, 20f);
            }
            Fx.implosion(w, ParticleTypes.LARGE_SMOKE, c.add(0, 1, 0), RADIUS, 110, 8);
            Fx.implosion(w, ParticleTypes.REVERSE_PORTAL, c.add(0, 1, 0), RADIUS, 70, 8);
            Fx.burst(w, ParticleTypes.EXPLOSION_EMITTER, c.add(0, 1, 0), 1, 0, 0);
            Fx.burst(w, ParticleTypes.SONIC_BOOM, c.add(0, 1, 0), 1, 0, 0);
            Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.WITCH, 9, 8, 0);
            Compat.sound(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.6f, 0.5f);
            Compat.sound(w, c, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.6f, 0.4f);
            CameraFx.shake(w, c, 36, 1.0f, 12, 0.04f);
        }
    }
}
