package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Props3D;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import dev.azoolotl.godforged.util.Terrain;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.DragonBreathParticleEffect;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** KRAGON gem: Karnage (G) and World's End (H). */
public final class KragonAbilities {
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private KragonAbilities() {}

    // ===================================================================== KARNAGE

    public static boolean karnage(ServerPlayerEntity p) {
        Vec3d c = Targeting.focus(p, 26);
        if (Targeting.nearby(p, c, 8.0).isEmpty()) {
            Msg.bar(p, "No enemies in the target area.");
            return false;
        }
        Scheduler.add(p.getUuid(), new Karnage(p.getUuid(), c), false);
        return true;
    }

    /** Wears down every piece of armour a victim has on, by a share of its maximum durability. */
    private static void shredArmor(LivingEntity e) {
        for (EquipmentSlot slot : ARMOR) {
            ItemStack s = e.getEquippedStack(slot);
            if (!s.isEmpty() && s.isDamageable()) s.damage(Math.max(6, (int) (s.getMaxDamage() * Config.kragonArmorDamageShare)), e, slot);
        }
    }

    /**
     * A marked area (radius 7.5). After a short telegraph everything inside is stunned for 3 s while enormous 3D dragon
     * jaws grow around each victim and snap shut, three times. Each bite hurts and chews through the victim's armour.
     */
    private static final class Karnage extends PlayerTask {
        private static final double RADIUS = 7.5;
        private static final int TELEGRAPH = 24, SNAP_DELAY = 6;
        private final Vec3d c;
        private final List<UUID> victims = new ArrayList<>();

        Karnage(UUID id, Vec3d c) {
            super(id);
            this.c = c;
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            if (t == 0) {
                Compat.sound(w, c, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 1.6f, 1.2f);
                Compat.sound(w, c, SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK, 1.6f, 0.6f);
                Props3D.decalRing(w, c, "ring_kragon", 11f, 8.6f, TELEGRAPH, 40);   // the closing ring on the ground
                Props3D.decalRing(w, c, "sigil_kragon", 9.6f, 8.2f, TELEGRAPH, 40);
            }
            if (t < TELEGRAPH) {
                if (t % 6 == 0) CameraFx.shake(w, c, 26, 0.15f + 0.01f * t, 4, 0f);
                return false;
            }
            int since = t - TELEGRAPH;
            if (since == 0) {
                for (LivingEntity e : Targeting.nearby(p, c, RADIUS)) victims.add(e.getUuid());
            }
            if (since < 60 && since % 10 == 0) { // stun: slowed to a crawl, unable to jump, held in place
                for (UUID u : victims) {
                    if (w.getEntity(u) instanceof LivingEntity e && e.isAlive()) {
                        e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 25, 6, false, true, true));
                        e.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 25, 200, false, false, true));
                        TimeSlow.apply(e, 25);
                        Compat.launch(e, new Vec3d(0, Math.min(0, e.getVelocity().y), 0));
                    }
                }
            }
            // the jaws appear around every victim and snap shut SNAP_DELAY ticks later, three times
            if (since == 0 || since == 12 || since == 24) {
                for (UUID u : victims) {
                    if (w.getEntity(u) instanceof LivingEntity e && e.isAlive()) {
                        Vec3d mid = e.getEntityPos().add(0, e.getHeight() * 0.45, 0);
                        float yaw = (float) (Math.floor(Math.random() * 8) * 45.0);
                        Props3D.jaws(w, mid, "kragon", Math.max(1.5f, e.getHeight() * 1.0f), yaw, SNAP_DELAY, 8);
                    }
                }
                Compat.sound(w, c, SoundEvents.ENTITY_RAVAGER_ROAR, 1.2f, 1.4f);
            }
            if (since == SNAP_DELAY || since == 12 + SNAP_DELAY || since == 24 + SNAP_DELAY) bite(p, w);
            return since >= 40;
        }

        private void bite(ServerPlayerEntity p, ServerWorld w) {
            for (UUID u : victims) {
                if (!(w.getEntity(u) instanceof LivingEntity e) || !e.isAlive()) continue;
                Combat.hit(p, e, 12f);
                if (!e.isAlive()) continue;
                Combat.magic(p, e, 8f); // armour-ignoring bite on top
                shredArmor(e);
                Fx.burst(w, ParticleTypes.CRIT, e.getEntityPos().add(0, e.getHeight() * 0.5, 0), 6, 0.4, 0.1);
                Compat.sound(w, e.getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.3f, 0.6f);
                Compat.sound(w, e.getEntityPos(), SoundEvents.BLOCK_ANVIL_BREAK, 0.9f, 0.8f); // armour tearing
            }
            CameraFx.shake(w, c, 28, 0.5f, 6, 0f);
        }
    }

    // ===================================================================== WORLD'S END

    public static boolean worldsEnd(ServerPlayerEntity p) {
        List<LivingEntity> targets = Targeting.nearby(p, p.getEntityPos(), 26);
        if (targets.isEmpty()) {
            Msg.bar(p, "No enemies in range.");
            return false;
        }
        List<Vec3d> spots = new ArrayList<>();
        for (LivingEntity e : targets) {
            if (spots.size() >= 6) break;
            boolean close = false; // one blast per cluster of enemies
            for (Vec3d s : spots) if (s.distanceTo(e.getEntityPos()) < 5.0) close = true;
            if (!close) spots.add(e.getEntityPos());
        }
        Scheduler.add(p.getUuid(), new WorldsEnd(p.getUuid(), spots), false);
        return true;
    }

    /**
     * The sky is torn open at each marked spot: heavy damage, a launch and a permanent crater. Then a dragon (a 3D model
     * of a winged serpent) flies in, circles the enemies for 10 seconds and burns them with fire and dragon-breath bursts.
     */
    private static final class WorldsEnd extends PlayerTask {
        private static final int TELEGRAPH = 40;
        private static final int LIFE = 200;
        private static final double RADIUS = 3.8;
        private final List<Vec3d> spots;
        private Props3D.MiniDragon dragon;
        private Vec3d centre;

        WorldsEnd(UUID id, List<Vec3d> spots) {
            super(id);
            this.spots = spots;
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            if (t == 0) {
                Compat.sound(w, p.getEntityPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.6f);
                Compat.sound(w, p.getEntityPos(), SoundEvents.ENTITY_ENDER_DRAGON_AMBIENT, 2.0f, 0.5f);
                for (Vec3d s : spots) { // each blast is marked on the ground for two seconds
                    Props3D.decalRing(w, s, "ring_kragon", 7.5f, 4.6f, TELEGRAPH, 6);
                    Props3D.decalRing(w, s, "sigil_kragon", 5.2f, 4.2f, TELEGRAPH, 6);
                }
            }
            if (t < TELEGRAPH) {
                if (t % 8 == 0) CameraFx.shake(w, p.getEntityPos(), 40, 0.15f + 0.01f * t, 6, 0f);
                return false;
            }
            if (t == TELEGRAPH) {
                erupt(p, w);
                Vec3d sum = Vec3d.ZERO;
                for (Vec3d s : spots) sum = sum.add(s);
                centre = sum.multiply(1.0 / spots.size());
                dragon = new Props3D.MiniDragon(w, "kragon", centre, 2.4f);
            }
            int rel = t - TELEGRAPH;
            if (rel >= LIFE) {
                if (dragon != null) dragon.discard();
                return true;
            }
            LivingEntity nearest = Targeting.nearest(p, centre, 40);
            if (nearest != null) {
                centre = nearest.getEntityPos();
                dragon.moveCentre(centre);
            }
            Vec3d look = nearest == null ? null : nearest.getEntityPos().add(0, nearest.getHeight() * 0.5, 0);
            dragon.tick(rel, LIFE, look);
            if (rel > 20 && rel < LIFE - 14 && rel % 5 == 0) breathe(p, w, rel);
            return false;
        }

        private void erupt(ServerPlayerEntity p, ServerWorld w) {
            int cap = Math.max(100, Config.blockBreakCapPerAction / Math.max(1, spots.size()));
            for (Vec3d s : spots) {
                for (LivingEntity e : Targeting.nearby(p, s, RADIUS)) {
                    Combat.hit(p, e, 48f);
                    if (e.isAlive()) Combat.knock(e, s, 1.4, 1.9, null); // thrown skyward
                }
                if (Config.cratersBreakBlocks) Terrain.carveSphere(w, s.add(0, -0.5, 0), 4.6, cap); // permanent: never put back
                Props3D.decalRing(w, s, "ring_kragon", 3f, 11f, 9, 6);                              // the shockwave
                Props3D.shatter(w, s.add(0, 0.6, 0), "spike_kragon", 10, 0.55, 0.9f, 16);          // fangs of rock fly out
                Fx.burst(w, ParticleTypes.EXPLOSION_EMITTER, s.add(0, 0.5, 0), 1, 0, 0);
                Wave.spawn(w, s.add(0, 0.2, 0), ParticleTypes.FLAME, 9, 7, 0);
                Fx.debris(w, Blocks.MAGMA_BLOCK.getDefaultState(), s.add(0, 0.5, 0), 30, 2.6);
                Compat.sound(w, s, SoundEvents.ENTITY_GENERIC_EXPLODE, 3.0f, 0.5f);
                Compat.sound(w, s, SoundEvents.ENTITY_DRAGON_FIREBALL_EXPLODE, 2.5f, 0.6f);
            }
            CameraFx.shake(w, p.getEntityPos(), 56, 2.0f, 16, -0.05f);
        }

        /** The dragon breathes a short jet at the nearest enemy every quarter second, and a burst every two seconds. */
        private void breathe(ServerPlayerEntity p, ServerWorld w, int rel) {
            Vec3d mouth = dragon.mouth(rel);
            LivingEntity target = Targeting.nearest(p, mouth, 26);
            if (target == null) return;
            Vec3d at = target.getEntityPos().add(0, target.getHeight() * 0.5, 0);
            Fx.line(w, ParticleTypes.FLAME, mouth, at, 1.4);
            Combat.hit(p, target, 9f);
            Compat.ignite(target, 5);
            Compat.sound(w, mouth, SoundEvents.ENTITY_BLAZE_SHOOT, 1.2f, 0.5f);
            if (rel % 40 == 0) {
                for (LivingEntity e : Targeting.nearby(p, target.getEntityPos(), 3.4)) {
                    Combat.hit(p, e, 8f);
                    Compat.ignite(e, 4);
                }
                Fx.sphere(w, DragonBreathParticleEffect.of(DragonBreathParticleEffect.of(ParticleTypes.DRAGON_BREATH, 1.0f), 1.0f), target.getEntityPos().add(0, 0.6, 0), 1.6, 18);
                Compat.sound(w, mouth, SoundEvents.ENTITY_ENDER_DRAGON_SHOOT, 1.5f, 0.8f);
            }
        }
    }
}
