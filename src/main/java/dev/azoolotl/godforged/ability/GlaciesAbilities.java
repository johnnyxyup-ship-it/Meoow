package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** GLACIES gem: Absolute Zero (G) and Blizzard (H). */
public final class GlaciesAbilities {
    private GlaciesAbilities() {}

    /** Seals an entity in a shell of packed ice (floor, walls and lid) that melts after {@code ticks}. */
    private static void encase(ServerWorld w, LivingEntity e, int ticks) {
        BlockPos base = e.getBlockPos();
        int h = (int) Math.ceil(e.getHeight());
        for (int dy = -1; dy <= h; dy++) {
            boolean cap = dy == -1 || dy == h;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean side = dx != 0 || dz != 0;
                    if (!cap && !side) continue; // the inside stays free
                    TempBlocks.place(w, base.add(dx, dy, dz), Blocks.PACKED_ICE.getDefaultState(), ticks);
                }
            }
        }
    }

    // ===================================================================== ABSOLUTE ZERO

    public static boolean zero(ServerPlayerEntity p) {
        if (Targeting.nearby(p, p.getEntityPos(), 12).isEmpty()) {
            Msg.bar(p, "No enemies in range.");
            return false;
        }
        Scheduler.add(p.getUuid(), new Zero(p.getUuid()), true);
        return true;
    }

    /** A short charge, then a frost nova: damage, deep freeze, and every enemy sealed in ice for 5 seconds. */
    private static final class Zero extends PlayerTask {
        private static final double RADIUS = 12.0;
        private static final int CHARGE = 14;

        Zero(UUID id) {
            super(id);
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            Vec3d c = p.getEntityPos();
            if (t < CHARGE) {
                if (t == 0) Compat.sound(w, c, SoundEvents.BLOCK_POWDER_SNOW_BREAK, 1.8f, 0.5f);
                if (t % 2 == 0) {
                    Fx.implosion(w, ParticleTypes.SNOWFLAKE, c.add(0, 1, 0), 6, 30, 8);
                    Fx.ring(w, ParticleTypes.SNOWFLAKE, c.add(0, 0.15, 0), 1 + RADIUS * t / CHARGE, 28);
                }
                CameraFx.owner(p, 0.05f + 0.01f * t, 4, -0.01f * t);
                return false;
            }
            // the nova
            List<LivingEntity> hit = Targeting.nearby(p, c, RADIUS);
            int sealed = 0;
            for (LivingEntity e : hit) {
                Combat.magic(p, e, 16f);
                if (!e.isAlive()) continue;
                e.setFrozenTicks(280);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 3, false, true, true));
                if (sealed++ < 8) encase(w, e, 100);
                Fx.debris(w, Blocks.PACKED_ICE.getDefaultState(), e.getEntityPos().add(0, e.getHeight() * 0.5, 0), 22, 0.8);
                Fx.burst(w, ParticleTypes.SNOWFLAKE, e.getEntityPos().add(0, e.getHeight() * 0.5, 0), 20, 0.5, 0.05);
            }
            Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.SNOWFLAKE, RADIUS, 10, 0);
            Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.END_ROD, RADIUS * 0.8, 9, 1);
            Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.CLOUD, RADIUS * 0.6, 8, 2);
            Fx.sphere(w, ParticleTypes.SNOWFLAKE, c.add(0, 1, 0), 2.0, 80);
            Fx.burst(w, ParticleTypes.EXPLOSION, c.add(0, 1, 0), 1, 0, 0);
            Compat.sound(w, c, SoundEvents.BLOCK_GLASS_BREAK, 1.8f, 0.6f);
            Compat.sound(w, c, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.6f, 0.7f);
            Compat.sound(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.9f, 1.4f);
            CameraFx.shake(w, c, 30, 0.8f, 8, -0.03f);
            return true;
        }
    }

    // ===================================================================== BLIZZARD

    public static boolean blizzard(ServerPlayerEntity p) {
        Scheduler.add(p.getUuid(), new Blizzard(p.getUuid()), false);
        return true;
    }

    /**
     * 10 seconds of storm that follows the caster (radius 14): everything inside is slowed and slowly frozen,
     * takes frostbite, and every 1.5 seconds an ice spear falls on a random enemy. The caster is quick and shielded.
     */
    private static final class Blizzard extends PlayerTask {
        private static final int DURATION = 200;
        private static final double RADIUS = 14.0;

        Blizzard(UUID id) {
            super(id);
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            Vec3d c = p.getEntityPos();
            if (t == 0) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, DURATION, 1, false, true, true));
                Compat.sound(w, c, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.6f, 0.5f);
                Compat.sound(w, c, SoundEvents.WEATHER_RAIN_ABOVE, 1.4f, 0.5f);
                Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.SNOWFLAKE, RADIUS, 12, 0);
                Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.CLOUD, RADIUS * 0.7, 10, 2);
                CameraFx.shake(w, c, 30, 0.4f, 8, 0f);
            }
            if (t >= DURATION) {
                Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.END_ROD, RADIUS, 8, 0);
                Compat.sound(w, c, SoundEvents.BLOCK_GLASS_BREAK, 1.2f, 1.2f);
                return true;
            }
            if (t % 20 == 0) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 30, 1, false, false, true));

            // the storm: a cloud deck, falling snow across the whole area, and a slow cold gale spiralling round it
            Fx.burst(w, ParticleTypes.SNOWFLAKE, c.add(0, 6, 0), 26, RADIUS * 0.55, 0.12);
            if (t % 4 == 0) {
                Fx.burst(w, ParticleTypes.CLOUD, c.add(0, 10, 0), 14, RADIUS * 0.5, 0.01);
                Fx.helix(w, ParticleTypes.SNOWFLAKE, c.add(0, 0.5, 0), new Vec3d(0, 1, 0), RADIUS * 0.8, t, 5);
            }
            if (t % 20 == 0) Wave.spawn(w, c.add(0, 0.15, 0), ParticleTypes.SNOWFLAKE, RADIUS, 12, 0);

            List<LivingEntity> in = new ArrayList<>(Targeting.nearby(p, c, RADIUS));
            if (t % 5 == 0) {
                for (LivingEntity e : in) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 25, 1, false, false, true));
                    e.setFrozenTicks(Math.min(300, e.getFrozenTicks() + 30)); // creeping frostbite
                }
            }
            if (t % 20 == 10) {
                for (LivingEntity e : in) {
                    Combat.magic(p, e, 3.5f);
                    Fx.burst(w, ParticleTypes.SNOWFLAKE, e.getEntityPos().add(0, e.getHeight() * 0.5, 0), 8, 0.35, 0.03);
                }
            }
            if (t % 30 == 12 && !in.isEmpty()) { // an ice spear from the cloud deck onto a random enemy
                LivingEntity e = in.get(ThreadLocalRandom.current().nextInt(in.size()));
                Vec3d at = e.getEntityPos();
                Fx.line(w, ParticleTypes.END_ROD, at.add(0, 20, 0), at.add(0, 1, 0), 0.6);
                Fx.line(w, ParticleTypes.SNOWFLAKE, at.add(0.4, 20, 0), at.add(0, 1, 0), 0.9);
                Combat.magic(p, e, 10f);
                if (e.isAlive()) Combat.knock(e, p.getEntityPos(), 0.4, 0.7, null);
                Fx.debris(w, Blocks.PACKED_ICE.getDefaultState(), at.add(0, 0.5, 0), 24, 1.0);
                Fx.burst(w, ParticleTypes.EXPLOSION, at.add(0, 0.8, 0), 1, 0, 0);
                Wave.spawn(w, at.add(0, 0.15, 0), ParticleTypes.SNOWFLAKE, 3, 4, 0);
                Compat.sound(w, at, SoundEvents.BLOCK_GLASS_BREAK, 1.2f, 0.8f);
                Compat.sound(w, at, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1.0f, 1.0f);
                CameraFx.shake(w, at, 18, 0.3f, 4, 0f);
            }
            return false;
        }
    }
}
