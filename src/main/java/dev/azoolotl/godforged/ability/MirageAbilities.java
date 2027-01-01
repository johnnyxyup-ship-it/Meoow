package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Props3D;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.MirageClones;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** MIRAGE gem: Phantom Dominion (G) and Reality Break (H). */
public final class MirageAbilities {
    private static final Map<UUID, Long> BROKEN = new HashMap<>();
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private MirageAbilities() {}

    // ===================================================================== state shared with the event hooks

    /** True while an entity is under Reality Break: it can use utilities but cannot hurt anyone. */
    public static boolean isBroken(Entity e) {
        Long until = BROKEN.get(e.getUuid());
        return until != null && until > Flags.tick;
    }

    public static void cleanup() {
        BROKEN.values().removeIf(v -> v <= Flags.tick);
    }

    // ===================================================================== PHANTOM DOMINION

    public static boolean dominion(ServerPlayerEntity p) {
        Identifier id = Identifier.of("minecraft", "mannequin");
        if (!Registries.ENTITY_TYPE.containsId(id)) {
            Msg.bar(p, "Phantom Dominion needs the mannequin entity (Minecraft 1.21.9 or newer).");
            return false;
        }
        Scheduler.add(p.getUuid(), new Dominion(p.getUuid(), Registries.ENTITY_TYPE.get(id)), false);
        return true;
    }

    /**
     * Copies of the caster that are real bodies: they wear the caster's armour and carry the caster's weapon, share the
     * caster's potion effects, walk, sprint and jump with proper physics, fight with the caster's attack strength (and
     * critical hits when they strike while falling), and have the caster's health. They can be hit and they can die.
     * Gems and the Shogun Blade are never copied. When a copy dies or time runs out it shatters and drops nothing.
     */
    private static final class Dominion extends PlayerTask {
        private final EntityType<?> type;
        private final List<LivingEntity> clones = new ArrayList<>();
        private final List<Double> formation = new ArrayList<>();
        private final Map<UUID, Integer> readyAt = new HashMap<>();
        private boolean started;

        Dominion(UUID id, EntityType<?> type) {
            super(id);
            this.type = type;
        }

        /** The caster's full profile as SNBT: name, uuid and the textures property (skin), so the copy looks exactly like the caster. */
        private static String profileNbt(ServerPlayerEntity p) {
            String name = safeName(p);
            if (name == null) return null;
            StringBuilder sb = new StringBuilder("{name:\"" + name + "\"");
            long hi = p.getUuid().getMostSignificantBits(), lo = p.getUuid().getLeastSignificantBits();
            sb.append(",id:[I;").append((int) (hi >>> 32)).append(',').append((int) hi).append(',').append((int) (lo >>> 32)).append(',').append((int) lo).append(']');
            try {
                StringBuilder props = new StringBuilder();
                for (var prop : p.getGameProfile().properties().get("textures")) {
                    if (props.length() > 0) props.append(',');
                    props.append("{name:\"textures\",value:\"").append(prop.value()).append('"');
                    if (prop.signature() != null) props.append(",signature:\"").append(prop.signature()).append('"');
                    props.append('}');
                }
                if (props.length() > 0) sb.append(",properties:[").append(props).append(']');
            } catch (Throwable ignored) {
                // no textures available (offline account): the copy falls back to the name lookup
            }
            return sb.append('}').toString();
        }

        private static String safeName(ServerPlayerEntity p) {
            String n = p.getName().getString();
            return n.matches("[A-Za-z0-9_]{1,16}") ? n : null;
        }

        /** Blocks per tick, exactly like a player: walking or sprinting, adjusted by Speed and Slowness. */
        private static double playerSpeed(LivingEntity c, boolean sprint) {
            double s = sprint ? 0.2806 : 0.2158;
            StatusEffectInstance fast = c.getStatusEffect(StatusEffects.SPEED), slow = c.getStatusEffect(StatusEffects.SLOWNESS);
            if (fast != null) s *= 1 + 0.2 * (fast.getAmplifier() + 1);
            if (slow != null) s *= Math.max(0, 1 - 0.15 * (slow.getAmplifier() + 1));
            return s;
        }

        /** The value of an attack attribute for someone holding this item (base value plus the item's own modifiers). */
        private static double weaponStat(ItemStack stack, net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> attribute, double base) {
            double value = base;
            net.minecraft.component.type.AttributeModifiersComponent mods = stack.get(net.minecraft.component.DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (mods != null) {
                for (net.minecraft.component.type.AttributeModifiersComponent.Entry en : mods.modifiers()) {
                    if (en.attribute() == attribute && en.slot().matches(EquipmentSlot.MAINHAND)
                            && en.modifier().operation() == net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_VALUE) {
                        value += en.modifier().value();
                    }
                }
            }
            return value;
        }

        private void start(ServerPlayerEntity p, ServerWorld w) {
            started = true;
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            int n = Config.mirageCloneCount;
            MinecraftServer server = Compat.server(p);
            String profile = profileNbt(p);
            for (int i = 0; i < n; i++) {
                Entity e = type.create(w, SpawnReason.MOB_SUMMONED);
                if (!(e instanceof LivingEntity clone)) continue;
                double a = 2 * Math.PI * i / n + rnd.nextDouble(-0.2, 0.2);
                double r = 2.6 + rnd.nextDouble(0, 1.2);
                double x = p.getX() + Math.cos(a) * r, z = p.getZ() + Math.sin(a) * r;
                clone.setPosition(x, groundY(w, x, p.getY(), z, p), z);
                clone.setYaw(p.getYaw());
                clone.setCustomName(Text.literal(p.getName().getString()));
                clone.setCustomNameVisible(true);
                clone.addCommandTag(MirageClones.tag(p.getUuid()));
                MirageClones.register(clone.getUuid());
                var maxHp = clone.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.MAX_HEALTH);
                if (maxHp != null) maxHp.setBaseValue(20.0); // a copy always has exactly 20 HP
                clone.setHealth(20f);
                clone.setInvulnerable(false);
                if (!w.spawnEntity(clone)) {
                    MirageClones.unregister(clone.getUuid());
                    continue;
                }
                if (profile != null) { // the owner's skin, handed over with its textures so nothing has to be looked up
                    server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(),
                            "data merge entity " + clone.getUuid() + " {profile:" + profile + ",hide_description:1b}");
                }
                clones.add(clone);
                formation.add(a);
                copyGear(p, clone);
                copyEffects(p, clone);
                Props3D.mirrorFlash(w, clone.getEntityPos(), p.getYaw() + 180f);
            }
            Compat.sound(w, p.getEntityPos(), SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, 1.4f, 1.1f);
            Compat.sound(w, p.getEntityPos(), SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.4f, 1.0f);
            CameraFx.owner(p, 0.2f, 6, 0.04f);
        }

        /** Same armour and hand items as the caster. Gem items are never copied (a copy would be a duplicate gem). */
        private static void copyGear(ServerPlayerEntity p, LivingEntity clone) {
            for (EquipmentSlot slot : SLOTS) {
                ItemStack s = p.getEquippedStack(slot);
                if (Gems.of(s) != null || s.getItem() instanceof dev.azoolotl.godforged.item.ShogunBladeItem) s = ItemStack.EMPTY;
                ItemStack mine = clone.getEquippedStack(slot);
                if (!ItemStack.areEqual(mine, s)) clone.equipStack(slot, s.copy());
            }
        }

        /** The copy has every potion effect the caster has (except glowing), refreshed as they change. */
        private static void copyEffects(ServerPlayerEntity p, LivingEntity clone) {
            for (StatusEffectInstance inst : p.getStatusEffects()) {
                if (inst.getEffectType() == StatusEffects.GLOWING || inst.getEffectType() == StatusEffects.HEALTH_BOOST
                        || inst.getEffectType() == StatusEffects.ABSORPTION) continue; // no extra health: a copy stays at 20 HP
                clone.addStatusEffect(new StatusEffectInstance(inst));
            }
            for (StatusEffectInstance inst : new ArrayList<>(clone.getStatusEffects())) {
                if (!p.hasStatusEffect(inst.getEffectType())) clone.removeStatusEffect(inst.getEffectType());
            }
        }

        private double groundY(ServerWorld w, double x, double y, double z, Entity ref) {
            HitResult hit = w.raycast(new RaycastContext(new Vec3d(x, y + 2.5, z), new Vec3d(x, y - 6, z),
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, ref));
            return hit.getType() == HitResult.Type.MISS ? y : hit.getEntityPos().y;
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            if (!started) {
                start(p, w);
                if (clones.isEmpty()) return true;
            }
            if (t >= Config.mirageCloneSeconds * 20) return true;
            for (int i = clones.size() - 1; i >= 0; i--) {
                LivingEntity c = clones.get(i);
                if (c.isRemoved() || !c.isAlive()) { // killed (the death event already dissolved it)
                    clones.remove(i);
                    formation.remove(i);
                    continue;
                }
                if (t % 10 == 0) copyEffects(p, c);
                if (t % 20 == 0) copyGear(p, c);
                drive(p, w, c, formation.get(i), t);
            }
            return clones.isEmpty();
        }

        private LivingEntity nearestFoe(ServerPlayerEntity p, LivingEntity c) {
            LivingEntity best = null;
            double bd = 14 * 14;
            for (LivingEntity e : Targeting.nearby(p, c.getEntityPos(), 14)) {
                double d = e.squaredDistanceTo(c);
                if (d < bd) {
                    bd = d;
                    best = e;
                }
            }
            return best;
        }

        /** One tick of a copy: choose a goal (a foe, else its place beside the caster), walk, jump, face, fight. */
        private void drive(ServerPlayerEntity p, ServerWorld w, LivingEntity c, double slot, int t) {
            LivingEntity foe = nearestFoe(p, c);
            Vec3d goal;
            double yawRad = Math.toRadians(p.getYaw());
            if (foe != null) goal = foe.getEntityPos();
            else goal = p.getEntityPos().add(Math.cos(slot + yawRad) * 3.2, 0, Math.sin(slot + yawRad) * 3.2);
            if (c.squaredDistanceTo(p) > 26 * 26) { // lost: step back to the caster
                Compat.teleport(c, p.getX() + Math.cos(slot) * 2.5, p.getY(), p.getZ() + Math.sin(slot) * 2.5);
                return;
            }
            Vec3d to = goal.subtract(c.getEntityPos());
            double len = Math.hypot(to.x, to.z);
            double stop = foe != null ? 1.6 : 1.1;
            boolean sprint = foe != null || p.isSprinting();
            double speed = playerSpeed(c, sprint);
            double vx = 0, vz = 0;
            if (len > stop) {
                vx = to.x / len * speed;
                vz = to.z / len * speed;
            }
            Vec3d v = c.getVelocity();
            double vy = v.y;
            boolean wantJump = c.isOnGround() && (c.horizontalCollision
                    || (foe != null && foe.getY() > c.getY() + 0.9)
                    || (!p.isOnGround() && p.getVelocity().y > 0.2)                       // the caster jumps: so does the copy
                    || (foe != null && len < 4.2 && ready(c, t)));                       // jump into the strike for a critical hit
            if (wantJump) {
                int boost = c.hasStatusEffect(StatusEffects.JUMP_BOOST) ? c.getStatusEffect(StatusEffects.JUMP_BOOST).getAmplifier() + 1 : 0;
                vy = 0.42 + 0.1 * boost;
            }
            c.setVelocity(vx, vy, vz);
            double fx = foe != null ? foe.getX() - c.getX() : (len > 0.2 ? to.x : 0), fz = foe != null ? foe.getZ() - c.getZ() : (len > 0.2 ? to.z : 0);
            if (Math.abs(fx) + Math.abs(fz) > 0.05) {
                float yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));
                c.setYaw(yaw);
                c.setHeadYaw(yaw);
                c.setBodyYaw(yaw);
            }
            c.setSprinting(sprint && len > stop);
            c.setSneaking(foe == null && p.isSneaking());
            if (foe != null) strike(p, w, c, foe, t);
        }

        private boolean ready(LivingEntity c, int t) {
            return t >= readyAt.getOrDefault(c.getUuid(), 0);
        }

        private void strike(ServerPlayerEntity p, ServerWorld w, LivingEntity clone, LivingEntity foe, int t) {
            if (clone.squaredDistanceTo(foe) > 3.4 * 3.4 || !ready(clone, t)) return;
            boolean falling = !clone.isOnGround() && clone.getVelocity().y < 0;
            if (!falling && t < readyAt.getOrDefault(clone.getUuid(), 0) + 14) return; // wait for the jump unless it has been waiting a while
            // the same rhythm and punch as a player holding this item: full-strength swings only
            double attackSpeed = weaponStat(clone.getMainHandStack(), net.minecraft.entity.attribute.EntityAttributes.ATTACK_SPEED, 4.0);
            readyAt.put(clone.getUuid(), t + (int) Math.max(10, Math.round(20.0 / Math.max(0.5, attackSpeed))));
            double dmg = weaponStat(clone.getMainHandStack(), net.minecraft.entity.attribute.EntityAttributes.ATTACK_DAMAGE, 1.0);
            StatusEffectInstance strength = clone.getStatusEffect(StatusEffects.STRENGTH);
            if (strength != null) dmg += 3.0 * (strength.getAmplifier() + 1);
            boolean crit = falling;
            if (crit) dmg *= 1.5;
            clone.swingHand(Hand.MAIN_HAND);
            foe.damage(w, p.getDamageSources().playerAttack(p), (float) dmg); // credited to (and protected by) the caster, reduced by the victim's armour
            Combat.knock(foe, clone.getEntityPos(), 0.45, 0.25, null);
            Vec3d at = foe.getEntityPos().add(0, foe.getHeight() * 0.5, 0);
            if (crit) Fx.burst(w, ParticleTypes.CRIT, at, 10, 0.3, 0.2);
            Compat.sound(w, foe.getEntityPos(), crit ? SoundEvents.ENTITY_PLAYER_ATTACK_CRIT : SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 0.9f, 1.0f);
        }

        @Override
        protected void cleanup(ServerPlayerEntity p) {
            for (LivingEntity c : clones) if (!c.isRemoved()) MirageClones.pop(c);
            clones.clear();
        }
    }

    // ===================================================================== REALITY BREAK

    public static boolean realityBreak(ServerPlayerEntity p) {
        if (Targeting.nearby(p, p.getEntityPos(), 14).isEmpty()) {
            Msg.bar(p, "No enemies in range.");
            return false;
        }
        Scheduler.add(p.getUuid(), new Break(p.getUuid()), true);
        return true;
    }

    private static void shuffleInventory(ServerPlayerEntity p) {
        PlayerInventory inv = p.getInventory();
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < PlayerInventory.MAIN_SIZE; i++) stacks.add(inv.getStack(i));
        Collections.shuffle(stacks); // the very same stacks, only moved: nothing is created or lost
        for (int i = 0; i < PlayerInventory.MAIN_SIZE; i++) inv.setStack(i, stacks.get(i));
        p.playerScreenHandler.sendContentUpdates();
        p.currentScreenHandler.sendContentUpdates();
    }

    /**
     * The mirror cracks, then shatters: every enemy within 14 blocks is stunned for 3 s, disoriented (nausea, darkness,
     * a shaken screen), has hotbar and inventory shuffled (twice), receives every harmful effect for the configured time,
     * and cannot damage anyone for that time. Utilities (movement, healing, building) keep working.
     */
    private static final class Break extends PlayerTask {
        private static final int TELEGRAPH = 12;
        private static final int STUN_TICKS = 60;
        private final List<UUID> victims = new ArrayList<>();

        Break(UUID id) {
            super(id);
        }

        @Override
        protected boolean step(ServerPlayerEntity p, int t) {
            ServerWorld w = Compat.world(p);
            Vec3d c = p.getEntityPos();
            if (t == 0) {
                Compat.sound(w, c, SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1.8f, 0.7f);
                Compat.sound(w, c, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1.6f, 0.5f);
            }
            if (t < TELEGRAPH) { // cracks run through the air as the radius closes in
                Fx.sphere(w, ParticleTypes.END_ROD, c.add(0, 1, 0), 14.0 * (1 - t / (double) TELEGRAPH) + 1, 36);
                if (t % 3 == 0) Fx.implosion(w, ParticleTypes.REVERSE_PORTAL, c.add(0, 1, 0), 14, 30, 8);
                CameraFx.shake(w, c, 28, 0.15f + 0.02f * t, 4, 0f);
                return false;
            }
            int dur = Config.mirageBreakSeconds * 20;
            if (t == TELEGRAPH) {
                for (LivingEntity e : Targeting.nearby(p, c, 14)) {
                    victims.add(e.getUuid());
                    BROKEN.put(e.getUuid(), Flags.tick + dur);
                    afflict(e, dur);
                    if (e instanceof ServerPlayerEntity vp) {
                        shuffleInventory(vp);
                        CameraFx.owner(vp, 1.6f, 40, -0.08f);
                        Msg.chat(vp, "REALITY BREAKS! You cannot hurt anyone for " + Config.mirageBreakSeconds + " seconds.");
                    }
                    Fx.burst(w, ParticleTypes.REVERSE_PORTAL, e.getEntityPos().add(0, e.getHeight() * 0.5, 0), 40, 0.5, 0.4);
                }
                Fx.sphere(w, ParticleTypes.WITCH, c.add(0, 1, 0), 3.0, 120);
                Fx.debris(w, Blocks.AMETHYST_BLOCK.getDefaultState(), c.add(0, 1.5, 0), 70, 3.0);
                Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.REVERSE_PORTAL, 14, 10, 0);
                Wave.spawn(w, c.add(0, 0.2, 0), ParticleTypes.END_ROD, 10, 8, 2);
                Compat.sound(w, c, SoundEvents.BLOCK_GLASS_BREAK, 2.5f, 0.6f);
                Compat.sound(w, c, SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 2.0f, 0.5f);
                Compat.sound(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0f, 1.6f);
                CameraFx.shake(w, c, 36, 1.0f, 12, 0f);
            }
            int since = t - TELEGRAPH;
            if (since < STUN_TICKS) { // the stun: nobody moves
                for (UUID u : victims) {
                    Entity e = w.getEntity(u);
                    if (e instanceof LivingEntity le && le.isAlive()) {
                        Compat.launch(le, new Vec3d(0, Math.min(0, le.getVelocity().y), 0));
                        if (since % 10 == 0) Fx.ring(w, ParticleTypes.END_ROD, le.getEntityPos().add(0, 0.1, 0), 1.0, 10);
                    }
                }
            }
            if (since == 40) {
                for (UUID u : victims) if (w.getEntity(u) instanceof ServerPlayerEntity vp && vp.isAlive()) shuffleInventory(vp); // second scramble
            }
            return since >= STUN_TICKS;
        }

        private static void afflict(LivingEntity e, int dur) {
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, dur, 6, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, dur, 200, false, false, true)); // amplifier >= 128: cannot jump
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, dur, 1, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, dur, 2, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, dur, 0, false, true, true)); // the blur
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 50, 0, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, dur, 0, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.HUNGER, dur, 2, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, dur, 0, false, true, true));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.UNLUCK, dur, 2, false, true, true));
        }
    }
}
