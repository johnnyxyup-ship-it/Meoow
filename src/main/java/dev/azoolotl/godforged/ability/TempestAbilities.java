package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Props3D;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.data.ModData;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.registry.PlayerGems;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** TEMPEST gem: Thunderclap (G), Heaven's Wrath (H) and the critical-hit lightning passive. */
public final class TempestAbilities {
    private static final double CRIT_LIGHTNING_CHANCE = 0.20;

    private TempestAbilities() {}

    /**
     * One cyan strike. The damage is magic damage, which bypasses armour (armour-piercing). The bolt itself is
     * drawn as particles (cyan, never the vanilla yellow bolt) and never sets anything on fire.
     */
    public static void strike(ServerPlayerEntity p, LivingEntity e, float damage, double kbH, double kbV) {
        ServerWorld w = Compat.world(p);
        Vec3d at = e.getEntityPos();
        Props3D.bolt(w, at); // a tall 3D lightning bolt for a few ticks
        Fx.burst(w, ParticleTypes.ELECTRIC_SPARK, at.add(0, 1, 0), 6, 0.5, 0.25);
        Compat.sound(w, at, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.9f, 1.3f);
        Compat.sound(w, at, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.0f + ThreadLocalRandom.current().nextFloat() * 0.4f);
        Combat.magic(p, e, damage);
        if (e.isAlive() && kbH > 0) Combat.knock(e, p.getEntityPos(), kbH, kbV, p.getRotationVector());
    }

    /** The storm cloud is a 3D model now (see Props3D); this only adds a few sparks under it. */
    private static void stormCloud(ServerWorld w, Vec3d above, double spread) {
        Fx.burst(w, ParticleTypes.ELECTRIC_SPARK, above.add(0, -1, 0), 2, spread * 0.5, 0.05);
    }

    // ===================================================================== THUNDERCLAP

    public static boolean thunderclap(ServerPlayerEntity p) {
        Scheduler.add(p.getUuid(), new Thunderclap(p.getUuid()), false);
        return true;
    }

    /** 10 seconds: every entity near the caster is struck, two bolts at a time. */
    private static final class Thunderclap extends PlayerTask {
        private static final int DURATION = 200; // 10 seconds
        private static final double RADIUS = 12.0;

        Thunderclap(UUID id) {
            super(id);
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            if (t == 0) {
                Compat.sound(w, p.getEntityPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 1.6f, 0.8f);
                Wave.spawn(w, p.getEntityPos().add(0, 0.2, 0), ParticleTypes.SOUL_FIRE_FLAME, RADIUS, 10, 0);
                CameraFx.shake(w, p.getEntityPos(), 28, 0.5f, 8, 0f);
            }
            if (t >= DURATION) return true;
            Vec3d above = p.getEntityPos().add(0, 7, 0);
            if (t % 10 == 0) stormCloud(w, above, 3.5);                       // the storm hangs over the caster
            if (t % 20 == 0) Wave.spawn(w, p.getEntityPos().add(0, 0.2, 0), ParticleTypes.ELECTRIC_SPARK, RADIUS, 12, 0);
            if (t % 8 == 0) {
                List<LivingEntity> near = new ArrayList<>(Targeting.nearby(p, p.getEntityPos(), RADIUS));
                Collections.shuffle(near);
                for (int i = 0; i < Math.min(2, near.size()); i++) strike(p, near.get(i), 4.5f, 0.35, 0.25);
            }
            return false;
        }
    }

    // ===================================================================== HEAVEN'S WRATH

    public static boolean wrath(ServerPlayerEntity p) {
        List<UUID> targets = Targeting.nearby(p, p.getEntityPos(), 16).stream().limit(8).map(LivingEntity::getUuid).collect(Collectors.toList());
        if (targets.isEmpty()) {
            Msg.bar(p, "No enemies in range.");
            return false;
        }
        Scheduler.add(p.getUuid(), new Wrath(p.getUuid(), targets), true);
        return true;
    }

    /** Marks enemies, then five heavy armour-piercing strikes, each leaving 15 s of debuffs. */
    private static final class Wrath extends PlayerTask {
        private static final int MARK_TICKS = 24;
        private static final int STRIKES = 5;
        private static final int INTERVAL = 12;
        private static final int DEBUFF_TICKS = 300; // 15 seconds
        private final List<UUID> targets;
        private int strikes;
        /** Lightning spears in flight: they fall onto, and follow, their target, and the damage lands when they arrive. */
        private final List<Spear> spears = new ArrayList<>();

        private static final class Spear {
            UUID target;
            Props3D.Prop prop;
            Props3D.Trail ribbon;
            int born;
        }

        Wrath(UUID id, List<UUID> targets) {
            super(id);
            this.targets = targets;
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            if (t == 0) {
                Compat.sound(w, p.getEntityPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 1.8f, 0.6f);
                Compat.sound(w, p.getEntityPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, 1.4f, 1.6f);
                stormCloud(w, p.getEntityPos().add(0, 9, 0), 6.0);
                CameraFx.shake(w, p.getEntityPos(), 32, 0.6f, 10, 0f);
            }
            if (t < MARK_TICKS && t % 4 == 0) { // marks: a closing ring and a thin beam over every victim
                double r = 3.0 - 2.0 * t / MARK_TICKS;
                for (UUID u : targets) {
                    if (w.getEntity(u) instanceof LivingEntity le && le.isAlive() && t % 8 == 0) {
                        Props3D.decalRing(w, le.getEntityPos(), "ring_tempest", (float) (r * 1.6 + 0.8), (float) (r * 1.6 + 0.2), 8, 2);
                    }
                }
            }
            if (t >= MARK_TICKS && (t - MARK_TICKS) % INTERVAL == 0 && strikes < STRIKES) {
                strikes++;
                for (UUID u : targets) { // one lightning spear per victim per round, launched from the storm above
                    if (!(w.getEntity(u) instanceof LivingEntity le) || !le.isAlive()) continue;
                    Spear sp = new Spear();
                    sp.target = u;
                    sp.born = t;
                    sp.prop = Props3D.strike(w, "spear_tempest", le.getEntityPos().add(0, 24, 0));
                    sp.ribbon = new Props3D.Trail(w, "mote_tempest", 5, 1, le.getEntityPos().add(0, 24, 0));
                    spears.add(sp);
                }
                Compat.sound(w, p.getEntityPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 1.2f, 1.4f);
            }
            for (java.util.Iterator<Spear> it = spears.iterator(); it.hasNext(); ) {
                Spear sp = it.next();
                float k = (t - sp.born) / 8f;
                if (!(w.getEntity(sp.target) instanceof LivingEntity le) || !le.isAlive()) {
                    sp.prop.discard();
                    sp.ribbon.discard();
                    it.remove();
                    continue;
                }
                Vec3d aim = le.getEntityPos().add(0, le.getHeight() * 0.5, 0);
                if (k < 1f) { // homing fall: straight down at first, then onto the victim wherever it runs
                    Vec3d pos = aim.add(0, 24 * (1 - k) * (1 - k), 0);
                    sp.prop.aimUp(pos, new Vec3d(0, -1, 0), t * 12f, 2.7f, 1);
                    sp.ribbon.update(pos.add(0, 1.2, 0), 2.2f, 21f);
                } else {
                    sp.prop.discard();
                    sp.ribbon.discard();
                    it.remove();
                    strike(p, le, 11f, 1.5, 0.7); // heavy knockback (and a 3D bolt)
                    if (le.isAlive()) {
                        le.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, DEBUFF_TICKS, 1, false, true, true));
                        le.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, DEBUFF_TICKS, 0, false, true, true));
                        le.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, DEBUFF_TICKS, 0, false, true, true));
                    }
                    CameraFx.shake(w, le.getEntityPos(), 24, 0.45f, 6, 0f);
                }
            }
            return strikes >= STRIKES && spears.isEmpty() && t >= MARK_TICKS + (STRIKES - 1) * INTERVAL + 8;
        }
    }

    // ===================================================================== PASSIVE: crits call lightning

    /** Replicates vanilla's critical-hit conditions at the moment of the swing. */
    private static boolean isCriticalHit(ServerPlayerEntity p) {
        return p.getAttackCooldownProgress(0.5f) > 0.9f
                && p.fallDistance > 0 && !p.isOnGround() && !p.isClimbing() && !p.isTouchingWater()
                && !p.hasStatusEffect(StatusEffects.BLINDNESS) && !p.hasVehicle() && !p.isSprinting();
    }

    /** Called from the attack event (server side only). */
    public static void onAttack(ServerPlayerEntity p, LivingEntity target) {
        if (!PlayerGems.has(p, "tempest")) return;
        if (!Targeting.valid(p, target) || !isCriticalHit(p)) return;
        if (ThreadLocalRandom.current().nextDouble() >= CRIT_LIGHTNING_CHANCE) return;
        strike(p, target, 7f, 0.5, 0.3);
    }
}
