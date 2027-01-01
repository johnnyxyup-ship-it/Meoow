package dev.azoolotl.godforged.entity.boss;

import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Props3D;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.ModEntities;
import dev.azoolotl.godforged.item.ModItems;
import dev.azoolotl.godforged.item.ShogunsOathItem;
import dev.azoolotl.godforged.registry.GemGuard;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * THE LAST SHOGUN. A duel boss in the open world (no arena): three phases, telegraphed attacks and a parry stance.
 * While the Shogun holds his guard, melee hits are parried and punished and projectiles are sent back. If nobody
 * walks into the guard, the stance breaks and he is exposed. Dies into Shogun's Oath.
 */
public class LastShogunEntity extends HostileEntity {
    public static final TrackedData<Integer> ACTION = DataTracker.registerData(LastShogunEntity.class, TrackedDataHandlerRegistry.INTEGER);

    public enum Act { AWAKEN, IDLE, GUARD, COMBO, DASH, WAVE, RAIN, AFTERIMAGE, CLEAVE, FLURRY, EXPOSED, TRANSITION, DYING }

    private static final String[] LINES_PHASE = {"", "", "You carry the gems. Show me they are worth it.", "Enough. Now I fight for the last of my honour."};

    private final ServerBossBar bossBar = new ServerBossBar(Text.literal("The Last Shogun"), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
    private final Map<UUID, Float> damageBy = new HashMap<>();
    private Act act = Act.AWAKEN;
    private int actTick, phase = 1, idleTicks, guardUntil, exposedUntil, hitStop;
    private Act last = Act.IDLE;
    private boolean parried;
    private Vec3d dashFrom = Vec3d.ZERO, dashTo = Vec3d.ZERO, aimDir = Vec3d.ZERO;
    private final List<Vec3d> marks = new ArrayList<>();
    private final List<Double> waveAngles = new ArrayList<>();
    private final java.util.Set<UUID> hitThisAction = new java.util.HashSet<>();
    /** One model pixel in blocks: the model is 56 px tall, the Shogun about 3 blocks. */
    private static final double PX = 0.86 / 16.0;
    private ShogunRig rig;
    private Vec3d lastPos = Vec3d.ZERO;

    public LastShogunEntity(EntityType<? extends LastShogunEntity> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.MAX_HEALTH, 2600)
                .add(EntityAttributes.MOVEMENT_SPEED, 0.40)
                .add(EntityAttributes.ATTACK_DAMAGE, 20)
                .add(EntityAttributes.ARMOR, 22)
                .add(EntityAttributes.ARMOR_TOUGHNESS, 14)
                .add(EntityAttributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(EntityAttributes.FOLLOW_RANGE, 48)
                .add(EntityAttributes.SCALE, 1.55);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(ACTION, 0);
    }

    public int actionOrdinal() {
        return dataTracker.get(ACTION);
    }

    // ------------------------------------------------------------------ summoning

    /** @return an error message, or null on success. */
    public static String summon(ServerWorld w, Vec3d at) {
        if (!dev.azoolotl.godforged.data.Config.bossEnabled) return "Bosses are disabled in the config.";
        for (Entity e : w.iterateEntities()) if (e instanceof LastShogunEntity s && s.isAlive()) return "The Last Shogun is already present in this dimension.";
        LastShogunEntity s = ModEntities.SHOGUN.create(w, net.minecraft.entity.SpawnReason.COMMAND);
        if (s == null) return "Could not create the Shogun.";
        s.setPosition(at.x, at.y, at.z);
        int n = 0; // like the Forgemaster: more fighters, a tougher Shogun
        for (ServerPlayerEntity pl : w.getPlayers()) if (pl.isAlive() && !pl.isSpectator() && pl.squaredDistanceTo(at) < 48 * 48) n++;
        n = Math.max(1, Math.min(6, n));
        double hp = dev.azoolotl.godforged.data.Config.shogunHealth * (1 + dev.azoolotl.godforged.data.Config.bossPlayerScaling * (n - 1));
        s.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(hp);
        s.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE).setBaseValue(dev.azoolotl.godforged.data.Config.shogunDamage * (1 + 0.5 * dev.azoolotl.godforged.data.Config.bossPlayerScaling * (n - 1)));
        s.setHealth((float) hp);
        w.spawnEntity(s);
        return null;
    }

    /** Removes every Shogun in the world without drops. @return how many were removed. */
    public static int despawnAll(ServerWorld w) {
        int n = 0;
        for (Entity e : w.iterateEntities()) if (e instanceof LastShogunEntity s) {
            s.discard();
            n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ helpers

    private ServerWorld world() {
        return (ServerWorld) getEntityWorld();
    }

    private List<ServerPlayerEntity> players() {
        List<ServerPlayerEntity> out = new ArrayList<>();
        for (ServerPlayerEntity p : world().getPlayers()) if (p.isAlive() && !p.isSpectator() && p.squaredDistanceTo(this) <= 60 * 60) out.add(p);
        return out;
    }

    private ServerPlayerEntity target() {
        ServerPlayerEntity best = null;
        double bd = Double.MAX_VALUE;
        for (ServerPlayerEntity p : players()) {
            double d = p.squaredDistanceTo(this);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    private Vec3d chest() {
        return getEntityPos().add(0, getHeight() * 0.6, 0);
    }

    private void say(String text) {
        for (ServerPlayerEntity p : players()) Msg.chat(p, "The Last Shogun: " + text);
    }

    private void set(Act a) {
        last = act;
        act = a;
        actTick = 0;
        hitThisAction.clear();
        dataTracker.set(ACTION, a.ordinal());
        anim(a);
    }

    private float dmg(float mult) {
        return (float) (getAttributeValue(EntityAttributes.ATTACK_DAMAGE) * mult * dev.azoolotl.godforged.data.Config.damageScale);
    }

    private void strike(ServerPlayerEntity p, float amount, double horizontal, double vertical) {
        if (!p.isAlive() || !hitThisAction.add(p.getUuid()) && act != Act.COMBO) return;
        p.damage(world(), getDamageSources().mobAttack(this), amount);
        Vec3d away = p.getEntityPos().subtract(getEntityPos());
        Compat.launch(p, new Vec3d(away.x, 0, away.z).normalize().multiply(horizontal).add(0, vertical, 0));
        Fx.burst(world(), ParticleTypes.CRIT, p.getEntityPos().add(0, 1, 0), 14, 0.4, 0.2);
    }

    // ------------------------------------------------------------------ the brain

    @Override
    public void tick() {
        super.tick();
        if (!(getEntityWorld() instanceof ServerWorld w)) return;
        if (hitStop > 0) { // a brief freeze after a parry for weight
            hitStop--;
            return;
        }
        if (ShogunRig.available() && (rig == null || age % 20 == 0 && !rig.intact())) {
            if (rig != null) rig.discard();
            rig = ShogunRig.create(w, getEntityPos());
            setInvisible(rig != null); // the display-entity body replaces the plain model; without it the humanoid shows
        }
        actTick++;
        updateBar();
        ServerPlayerEntity t = target();
        if (t == null && act != Act.DYING && act != Act.AWAKEN) { // nobody near: stand ready
            if (age % 40 == 0) setHealth(Math.min(getMaxHealth(), getHealth() + getMaxHealth() * 0.01f));
            return;
        }
        faceTowards(t);
        Fx.density(0.3f); // the attacks are 3D models; particles only accent them
        try {
        switch (act) {
            case AWAKEN -> awaken(w);
            case IDLE -> idle(w, t);
            case GUARD -> guard(w, t);
            case COMBO -> combo(w, t);
            case DASH -> dash(w, t);
            case WAVE -> wave(w, t);
            case RAIN -> rain(w, t);
            case AFTERIMAGE -> afterimage(w, t);
            case EXPOSED -> exposed(w);
            case TRANSITION -> transition(w);
            case CLEAVE -> cleave(w, t);
            case FLURRY -> flurry(w, t);
            case DYING -> dying(w);
        }
        } finally {
            Fx.density(1f);
        }
        checkPhase();
        driveRig();
    }

    /** Poses the body: walk/run/idle from the real speed, stance animations from the fight state. */
    private void driveRig() {
        if (rig == null) return;
        double speed = getEntityPos().subtract(lastPos).multiply(1, 0, 1).length();
        lastPos = getEntityPos();
        String base = switch (act) {
            case GUARD -> actTick > 10 ? "guard" : "idle";
            case EXPOSED -> "exposed";
            case DYING -> "idle";
            default -> speed > 0.2 ? "run" : speed > 0.035 ? "walk" : "idle";
        };
        rig.base(base);
        if (age % 2 == 0) rig.update(getEntityPos(), getYaw(), PX, 0.1, 2);
    }

    private void anim(Act a) {
        if (rig == null) return;
        switch (a) {
            case AWAKEN, TRANSITION -> rig.once("secret_blood_oath_salute", false);
            case DASH, AFTERIMAGE -> rig.once("ability2_crimson_thrust", false);
            case WAVE, RAIN, CLEAVE -> rig.once("ability1_oni_cleave", false);
            case DYING -> rig.once("death", true);
            default -> { }
        }
    }

    private void faceTowards(ServerPlayerEntity t) {
        if (t == null || act == Act.DASH && actTick > 14) return;
        double dx = t.getX() - getX(), dz = t.getZ() - getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        setYaw(yaw);
        setHeadYaw(yaw);
        setBodyYaw(yaw);
    }

    private void updateBar() {
        bossBar.setPercent(Math.max(0f, Math.min(1f, getHealth() / getMaxHealth())));
        bossBar.setName(Text.literal("The Last Shogun  -  " + (phase == 1 ? "Guardian of the Gems" : phase == 2 ? "The Unsheathed" : "The Final Stand")));
        bossBar.setColor(phase == 1 ? BossBar.Color.RED : phase == 2 ? BossBar.Color.PURPLE : BossBar.Color.WHITE);
        if (age % 10 == 0) {
            List<ServerPlayerEntity> near = players();
            for (ServerPlayerEntity p : near) bossBar.addPlayer(p);
            for (ServerPlayerEntity p : new ArrayList<>(bossBar.getPlayers())) if (!near.contains(p)) bossBar.removePlayer(p);
        }
    }

    private void checkPhase() {
        if (act == Act.DYING || act == Act.TRANSITION || act == Act.AWAKEN) return;
        float f = getHealth() / getMaxHealth();
        int want = f < 0.33f ? 3 : f < 0.66f ? 2 : 1;
        if (want > phase) {
            phase = want;
            say(LINES_PHASE[phase]);
            if (phase == 3) getAttributeInstance(EntityAttributes.MOVEMENT_SPEED).setBaseValue(0.5);
            set(Act.TRANSITION);
        }
    }

    private void awaken(ServerWorld w) {
        if (actTick == 1) {
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_WARDEN_EMERGE, 2.0f, 0.8f);
            say("Another one comes for the gems. Then draw your blade.");
        }
        if (actTick % 4 == 0) Fx.ring(w, ParticleTypes.CRIMSON_SPORE, getEntityPos().add(0, 0.1, 0), 1.0 + actTick * 0.08, 24);
        if (actTick >= 60) {
            Compat.sound(w, getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.8f, 0.5f);
            Wave.spawn(w, getEntityPos().add(0, 0.2, 0), ParticleTypes.CRIMSON_SPORE, 9, 8, 0);
            set(Act.IDLE);
        }
    }

    private void transition(ServerWorld w) { // brief, invulnerable: a shockwave pushes everyone back
        if (actTick == 1) {
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 2.0f, 0.7f);
            for (ServerPlayerEntity p : players()) if (p.squaredDistanceTo(this) < 100) Compat.launch(p, p.getEntityPos().subtract(getEntityPos()).multiply(0.35, 0, 0.35).add(0, 0.6, 0));
            Wave.spawn(w, getEntityPos().add(0, 0.2, 0), ParticleTypes.SWEEP_ATTACK, 10, 8, 0);
            CameraFx.shake(w, getEntityPos(), 40, 0.9f, 10, 0f);
        }
        if (actTick % 3 == 0) Fx.sphere(w, ParticleTypes.CRIMSON_SPORE, getEntityPos().add(0, 1.2, 0), 1.8, 24);
        if (actTick >= 45) set(Act.IDLE);
    }

    // ---- idle: close in, then pick an attack

    private void idle(ServerWorld w, ServerPlayerEntity t) {
        idleTicks++;
        double d = Math.sqrt(squaredDistanceTo(t));
        if (d > 3.0) getNavigation().startMovingTo(t, 1.25);
        else getNavigation().stop();
        int wait = phase == 1 ? 24 : phase == 2 ? 15 : 7;
        if (idleTicks < wait) return;
        idleTicks = 0;
        pickAttack(d, t);
    }

    private void pickAttack(double d, ServerPlayerEntity t) {
        List<Act> pool = new ArrayList<>();
        if (d < 5.5) {
            pool.add(Act.COMBO); pool.add(Act.COMBO); pool.add(Act.GUARD); pool.add(Act.CLEAVE);
        } else {
            pool.add(Act.DASH); pool.add(Act.WAVE); pool.add(Act.GUARD); pool.add(Act.CLEAVE);
        }
        if (phase >= 2) { pool.add(Act.FLURRY); pool.add(Act.FLURRY); }
        if (phase >= 2) pool.add(Act.RAIN);
        if (phase >= 3) { pool.add(Act.AFTERIMAGE); pool.add(Act.AFTERIMAGE); }
        if (phase >= 2 && d < 9) pool.add(Act.DASH);
        pool.removeIf(a -> a == last && pool.size() > 1);
        Act pick = pool.get(random.nextInt(pool.size()));
        if (phase == 3 && pick == Act.COMBO && random.nextInt(3) == 0) blinkBehind(t); // afterimage: appears behind the target
        beginAttack(pick, t);
    }

    private void blinkBehind(ServerPlayerEntity t) {
        ServerWorld w = world();
        Vec3d back = t.getRotationVector().multiply(1, 0, 1).normalize().multiply(-2.2);
        Fx.burst(w, ParticleTypes.REVERSE_PORTAL, getEntityPos().add(0, 1, 0), 30, 0.4, 0.3);
        Compat.teleport(this, t.getX() + back.x, t.getY(), t.getZ() + back.z);
        Fx.burst(w, ParticleTypes.CRIMSON_SPORE, getEntityPos().add(0, 1, 0), 30, 0.4, 0.3);
        Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.2f, 0.6f);
    }

    private void beginAttack(Act a, ServerPlayerEntity t) {
        getNavigation().stop();
        set(a);
        Vec3d to = t.getEntityPos().subtract(getEntityPos());
        aimDir = new Vec3d(to.x, 0, to.z).normalize();
        if (a == Act.DASH) {
            dashFrom = getEntityPos();
            double len = Math.min(16.0, Math.sqrt(to.x * to.x + to.z * to.z) + 3.0);
            dashTo = dashFrom.add(aimDir.multiply(len));
        }
        if (a == Act.WAVE) {
            waveAngles.clear();
            waveAngles.add(0.0);
            if (phase >= 2) { waveAngles.add(0.35); waveAngles.add(-0.35); }
            if (phase >= 3) { waveAngles.add(0.7); waveAngles.add(-0.7); }
        }
        if (a == Act.CLEAVE) {
            marks.clear();
            marks.add(t.getEntityPos());
        }
        if (a == Act.AFTERIMAGE) { // three shadow clones take position around the target
            marks.clear();
            double start = random.nextDouble() * Math.PI * 2;
            for (int i = 0; i < 3; i++) {
                double ang = start + i * Math.PI * 2 / 3;
                marks.add(t.getEntityPos().add(Math.cos(ang) * 3.6, 0, Math.sin(ang) * 3.6));
            }
        }
        if (a == Act.RAIN) {
            marks.clear();
            for (ServerPlayerEntity p : players()) {
                marks.add(p.getEntityPos()); // one mark directly under each player: keep moving
                for (int i = 0; i < 3; i++) marks.add(p.getEntityPos().add((random.nextDouble() - 0.5) * 12, 0, (random.nextDouble() - 0.5) * 12));
            }
        }
    }

    // ---- GUARD: the duel stance

    private void guard(ServerWorld w, ServerPlayerEntity t) {
        final int charge = 10, window = phase == 3 ? 20 : 26;
        if (actTick == 1) {
            parried = false;
            Compat.sound(w, getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.6f, 0.4f);
            Props3D.decalRing(w, getEntityPos(), "sigil_shogun_blade", 6.5f, 3.8f, charge, window + 4); // the stance is drawn on the ground
        }
        if (actTick <= charge) return;
        if (actTick == charge + 1) {
            guardUntil = age + window;
            Compat.sound(w, getEntityPos(), SoundEvents.BLOCK_ANVIL_PLACE, 1.4f, 1.6f);
            Props3D.decalRing(w, getEntityPos(), "ring_shogun_blade", 3.2f, 4.6f, 4, window - 2);
        }
        if (parried) { // punished: a short recovery
            guardUntil = 0;
            if (actTick > charge + 18) set(Act.IDLE);
            return;
        }
        if (actTick >= charge + window + 1) { // nobody fell for it: the stance breaks
            guardUntil = 0;
            exposedUntil = age + 50;
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_IRON_GOLEM_DAMAGE, 1.3f, 0.7f);
            set(Act.EXPOSED);
        }
    }

    private void exposed(ServerWorld w) {
        if (actTick % 5 == 0) Fx.burst(w, ParticleTypes.CRIT, chest(), 6, 0.5, 0.05);
        if (age >= exposedUntil) set(Act.IDLE);
    }

    // ---- COMBO: 3 swings (4 from phase 2), each telegraphed by a red flash

    private void combo(ServerWorld w, ServerPlayerEntity t) {
        int swings = phase >= 3 ? 6 : phase == 2 ? 5 : 4, gap = phase == 3 ? 10 : 12;
        double d = Math.sqrt(squaredDistanceTo(t));
        if (d > 2.6) getNavigation().startMovingTo(t, 1.5);
        else getNavigation().stop();
        int into = actTick - 6;
        if (into >= 0 && gap >= 10 && into % gap == gap - 9 && into / gap < swings && rig != null) rig.once("sword_slash", false);
        if (into >= 0 && into % gap == gap - 1 && into / gap < swings) {
            Vec3d face = t.getEntityPos().subtract(getEntityPos());
            Vec3d dir = new Vec3d(face.x, 0, face.z).normalize();
            int n = into / gap;
            // each swing is a giant blade cutting through the space in front of him, alternating diagonals, with a crescent after it
            Props3D.swordSlash(w, chest().add(dir.multiply(2.0)), Props3D.yawOf(dir), "blade_shogun_blade", "crescent_shogun_blade", 2.5f, n % 2 == 0 ? 30f : -30f);
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f, 0.7f + 0.1f * n);
            swingHand(net.minecraft.util.Hand.MAIN_HAND);
            if (squaredDistanceTo(t) < 4.6 * 4.6) strike(t, dmg(n == swings - 1 ? 1.4f : 1.0f), 0.7, 0.3);
        }
        if (into / gap >= swings && into % gap >= 6) set(Act.IDLE);
    }

    // ---- DASH: a red line shows the path; then he is across it in four ticks

    private void dash(ServerWorld w, ServerPlayerEntity t) {
        final int tele = 16;
        if (actTick <= tele) {
            if (actTick == 1) {
                Props3D.decalLane(w, dashFrom, dashTo.subtract(dashFrom), "strip_shogun_blade", 1.5f, (float) dashTo.subtract(dashFrom).length(), tele);
                Compat.sound(w, getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.6f, 0.6f);
            }
            return;
        }
        int s = actTick - tele;
        if (s <= 4) {
            Vec3d a = dashFrom.lerp(dashTo, (s - 1) / 4.0), b = dashFrom.lerp(dashTo, s / 4.0);
            Compat.teleport(this, b.x, b.y, b.z);
            if (s == 1) {
                Compat.sound(w, a, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 1.0f, 1.8f);
                Vec3d dir = dashTo.subtract(dashFrom);
                Props3D.fly(w, "crescent_shogun_blade", dashFrom.add(0, 1.2, 0), dir, 4.0, 5, 3.4f, true); // the cut he leaves behind
            }
            for (ServerPlayerEntity p : players()) if (distToSegment(p.getEntityPos().add(0, 0.9, 0), a.add(0, 1, 0), b.add(0, 1, 0)) < 2.0) strike(p, dmg(1.6f), 1.0, 0.5);
            return;
        }
        if (s == 5) { exposedUntil = age + 24; } // overextended: a short opening
        if (s >= 12) set(Act.IDLE);
    }

    private static double distToSegment(Vec3d p, Vec3d a, Vec3d b) {
        Vec3d ab = b.subtract(a);
        double l2 = ab.lengthSquared();
        double k = l2 < 1e-6 ? 0 : Math.max(0, Math.min(1, p.subtract(a).dotProduct(ab) / l2));
        return p.distanceTo(a.add(ab.multiply(k)));
    }

    // ---- WAVE: crescent slashes along telegraphed lanes

    private void wave(ServerWorld w, ServerPlayerEntity t) {
        final int tele = 16;
        double base = Math.atan2(aimDir.z, aimDir.x);
        if (actTick <= tele) {
            if (actTick == 1) {
                for (double a : waveAngles) {
                    Vec3d dir = new Vec3d(Math.cos(base + a), 0, Math.sin(base + a));
                    Props3D.decalLane(w, getEntityPos(), dir, "strip_shogun_blade", 1.3f, 18f, tele); // the lanes light up on the ground
                }
                Compat.sound(w, getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.3f, 0.5f);
            }
            return;
        }
        if (actTick == tele + 1) {
            swingHand(net.minecraft.util.Hand.MAIN_HAND);
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.8f, 0.5f);
            for (double a : waveAngles) {
                Vec3d dir = new Vec3d(Math.cos(base + a), 0, Math.sin(base + a));
                Vec3d from = chest(), to = from.add(dir.multiply(18));
                Props3D.fly(w, "crescent_shogun_blade", from.add(dir.multiply(1.2)), dir, 3.4, 6, 3.6f, true); // a crescent of steel rushes down the lane
                for (ServerPlayerEntity p : players()) if (distToSegment(p.getEntityPos().add(0, 0.9, 0), from, to) < 1.5) strike(p, dmg(1.1f), 0.6, 0.4);
            }
            CameraFx.shake(w, getEntityPos(), 24, 0.4f, 5, 0f);
        }
        if (actTick >= tele + 12) set(Act.IDLE);
    }

    // ---- RAIN: ground marks, then blades erupt

    private void rain(ServerWorld w, ServerPlayerEntity t) {
        final int tele = 28, fall = 6;
        if (actTick == 1) {
            for (Vec3d m : marks) Props3D.decalRing(w, groundAt(w, m), "ring_shogun_blade", 5.2f, 2.8f, tele, 6);
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK, 1.6f, 0.6f);
        }
        if (actTick == tele + 1 - fall) { // the blades are released so that they land exactly when the marks close
            for (Vec3d m : marks) Props3D.drop(w, "blade_shogun_blade", groundAt(w, m), 22, fall, 2.6f, 14, true);
        }
        if (actTick == tele + 1) {
            for (Vec3d m : marks) {
                Vec3d g = groundAt(w, m);
                Compat.sound(w, g, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.2f, 0.7f);
                for (ServerPlayerEntity p : players()) if (p.getEntityPos().distanceTo(g) < 2.6) strike(p, dmg(1.3f), 0.5, 0.9);
                hitThisAction.clear(); // each blade may hit separately
            }
            CameraFx.shake(w, getEntityPos(), 40, 0.6f, 6, 0f);
        }
        if (actTick >= tele + 14) set(Act.IDLE);
    }

    // ---- CLEAVE: a leap onto the target's position, marked on the ground; a huge overhead slam

    private void cleave(ServerWorld w, ServerPlayerEntity t) {
        final int tele = 26;
        Vec3d at = marks.isEmpty() ? t.getEntityPos() : marks.get(0);
        if (actTick == 1) {
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_RAVAGER_ROAR, 1.6f, 0.7f);
            Vec3d g = groundAt(w, at);
            Props3D.decalRing(w, g, "ring_shogun_blade", 9.5f, 7.4f, tele, 4);
            Props3D.decalRing(w, g, "sigil_shogun_blade", 8.6f, 6.6f, tele, 4);
        }
        if (actTick <= tele) return;
        if (actTick == tele + 1) {
            Vec3d g = groundAt(w, at);
            Fx.burst(w, ParticleTypes.REVERSE_PORTAL, getEntityPos().add(0, 1, 0), 10, 0.4, 0.3);
            Compat.teleport(this, g.x, g.y, g.z);
            for (int i = 0; i < 8; i++) { // eight crescents burst outward along the ground
                double a = i * Math.PI / 4;
                Props3D.fly(w, "crescent_shogun_blade", g.add(0, 0.9, 0), new Vec3d(Math.cos(a), 0, Math.sin(a)), 1.1, 9, 3.2f, true);
            }
            Props3D.drop(w, "blade_shogun_blade", g, 16, 3, 4.6f, 12, true); // the blade that cleaves the ground
            Props3D.decalRing(w, g, "ring_shogun_blade", 2f, 13f, 8, 6);
            Fx.debris(w, Blocks.OBSIDIAN.getDefaultState(), g.add(0, 0.3, 0), 14, 1.6);
            Compat.sound(w, g, SoundEvents.ENTITY_GENERIC_EXPLODE, 2.0f, 0.7f);
            CameraFx.shake(w, g, 40, 1.0f, 10, 0f);
            hitThisAction.clear();
            for (ServerPlayerEntity p : players()) {
                if (p.getEntityPos().distanceTo(g) < 6.5) {
                    strike(p, dmg(2.2f), 1.3, 0.9);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 2));
                }
            }
            exposedUntil = age + 30; // the slam leaves him open
        }
        if (actTick >= tele + 14) set(Act.IDLE);
    }

    // ---- FLURRY (phase 2+): he blinks beside the target and cuts, six times, a few ticks apart

    private void flurry(ServerWorld w, ServerPlayerEntity t) {
        final int gap = 7, cuts = 6, lead = 8;
        int into = actTick - lead;
        if (into < 0) {
            if (actTick == 1) Compat.sound(w, getEntityPos(), SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.6f, 0.5f);
            return;
        }
        int i = into / gap, ph = into % gap;
        if (i >= cuts) {
            set(Act.IDLE);
            return;
        }
        if (ph == 0) {
            double a = random.nextDouble() * Math.PI * 2;
            Fx.burst(w, ParticleTypes.REVERSE_PORTAL, getEntityPos().add(0, 1, 0), 6, 0.3, 0.2);
            Compat.teleport(this, t.getX() + Math.cos(a) * 2.3, t.getY(), t.getZ() + Math.sin(a) * 2.3);
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.7f + 0.05f * i);
            if (rig != null) rig.once("sword_slash", false);
        }
        if (ph == 4) {
            hitThisAction.clear();
            Vec3d to = t.getEntityPos().add(0, 1, 0);
            Props3D.swordSlash(w, to, Props3D.yawOf(to.subtract(getEntityPos())), "blade_shogun_blade", "crescent_shogun_blade", 2.3f, (i % 2 == 0 ? 1 : -1) * (20f + 10f * (i % 3)));
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f, 0.9f + 0.05f * i);
            swingHand(net.minecraft.util.Hand.MAIN_HAND);
            if (squaredDistanceTo(t) < 3.8 * 3.8) strike(t, dmg(i == cuts - 1 ? 1.5f : 0.9f), 0.5, 0.3);
        }
    }

    // ---- AFTERIMAGE (phase 3): shadow clones appear around the target and cut in one after another

    private void afterimage(ServerWorld w, ServerPlayerEntity t) {
        final int tele = 20, gap = 9;
        if (actTick == 1) {
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.4f, 0.5f);
            for (Vec3d m : marks) Props3D.decalRing(w, groundAt(w, m), "sigil_shogun_blade", 4.2f, 2.6f, tele, 18); // where each shadow will stand
        }
        if (actTick <= tele + gap * 3) {
            for (int i = 0; i < marks.size(); i++) {
                if (actTick == tele + gap * i) { // this shadow cuts at the target
                    hitThisAction.clear();
                    Vec3d g = groundAt(w, marks.get(i)).add(0, 1, 0), to = t.getEntityPos().add(0, 1, 0);
                    Vec3d dir = to.subtract(g);
                    Props3D.swordSlash(w, to, Props3D.yawOf(new Vec3d(dir.x, 0, dir.z)), "blade_shogun_blade", "crescent_shogun_blade", 2.7f, i % 2 == 0 ? 35f : -35f);
                    Fx.burst(w, ParticleTypes.REVERSE_PORTAL, g, 8, 0.3, 0.2);
                    Compat.sound(w, g, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f, 0.8f + 0.2f * i);
                    for (ServerPlayerEntity p : players()) if (p.getEntityPos().distanceTo(g) < 4.6 && distToSegment(p.getEntityPos().add(0, 0.9, 0), g, to.add(to.subtract(g).normalize().multiply(1.5))) < 1.6) strike(p, dmg(1.2f), 0.7, 0.4);
                }
            }
            return;
        }
        Vec3d last = groundAt(w, marks.get(marks.size() - 1));
        Fx.burst(w, ParticleTypes.CRIMSON_SPORE, getEntityPos().add(0, 1, 0), 10, 0.4, 0.3);
        Compat.teleport(this, last.x, last.y, last.z); // the real Shogun steps out of the last shadow
        exposedUntil = age + 20;
        set(Act.IDLE);
    }

    private Vec3d groundAt(ServerWorld w, Vec3d at) {
        net.minecraft.util.hit.HitResult r = w.raycast(new net.minecraft.world.RaycastContext(at.add(0, 4, 0), at.add(0, -10, 0),
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, this));
        return r.getType() == net.minecraft.util.hit.HitResult.Type.MISS ? at : r.getPos();
    }

    // ------------------------------------------------------------------ damage rules

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return effect.getEffectType().value().getCategory() != StatusEffectCategory.HARMFUL;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void checkDespawn() {
        // persistent boss
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        bossBar.clearPlayers();
        if (rig != null) {
            rig.discard();
            rig = null;
        }
        super.remove(reason);
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (act == Act.AWAKEN || act == Act.TRANSITION || act == Act.DYING) {
            Fx.burst(world, ParticleTypes.END_ROD, chest(), 4, 0.6, 0.05);
            Compat.sound(world, getEntityPos(), SoundEvents.BLOCK_ANVIL_LAND, 0.5f, 1.8f);
            return false;
        }
        Entity attacker = source.getAttacker();
        // the duel: in guard, melee from the front is parried and punished, projectiles are sent back
        if (guardUntil > age) {
            boolean projectile = source.getSource() instanceof ProjectileEntity;
            boolean front = attacker != null && frontArc(attacker);
            if (projectile || front) {
                parry(world, source, attacker, projectile);
                return false;
            }
        }
        float amt = amount;
        if (age < exposedUntil) amt *= 1.5f;                       // exposed after a broken guard or a dash
        amt = Math.min(amt, getMaxHealth() * 0.025f);              // no single-hit kills: at most 2.5 % of his health per hit
        if (getHealth() - amt <= 1.0f) {
            startDying();
            return false;
        }
        if (attacker instanceof ServerPlayerEntity sp) damageBy.merge(sp.getUuid(), amt, Float::sum);
        return super.damage(world, source, amt);
    }

    private boolean frontArc(Entity attacker) {
        Vec3d to = attacker.getEntityPos().subtract(getEntityPos()).multiply(1, 0, 1).normalize();
        Vec3d fwd = Vec3d.fromPolar(0, getYaw()).multiply(1, 0, 1).normalize();
        return fwd.dotProduct(to) > 0.2;
    }

    private void parry(ServerWorld w, DamageSource source, Entity attacker, boolean projectile) {
        parried = true;
        hitStop = 5;
        if (rig != null) rig.once("parry", false);
        Compat.sound(w, getEntityPos(), SoundEvents.BLOCK_ANVIL_LAND, 1.6f, 1.9f);
        Compat.sound(w, getEntityPos(), SoundEvents.ITEM_SHIELD_BLOCK, 1.4f, 0.8f);
        Fx.burst(w, ParticleTypes.END_ROD, chest().add(Vec3d.fromPolar(0, getYaw()).multiply(0.8)), 24, 0.5, 0.15);
        Fx.burst(w, ParticleTypes.CRIT, chest(), 20, 0.7, 0.3);
        CameraFx.shake(w, getEntityPos(), 14, 0.4f, 4, 0f);
        if (projectile && source.getSource() instanceof ProjectileEntity proj) { // sent straight back at its shooter
            Vec3d v = proj.getVelocity();
            Entity owner = proj.getOwner();
            Vec3d back = owner != null ? owner.getEntityPos().add(0, owner.getHeight() * 0.5, 0).subtract(proj.getEntityPos()).normalize().multiply(Math.max(1.2, v.length())) : v.multiply(-1);
            proj.setVelocity(back);
            proj.setOwner(this);
            Fx.line(w, ParticleTypes.CRIT, proj.getEntityPos(), proj.getEntityPos().add(back), 0.3);
        } else if (attacker instanceof LivingEntity victim) { // the counter-slash
            swingHand(net.minecraft.util.Hand.MAIN_HAND);
            Props3D.swordSlash(w, victim.getEntityPos().add(0, 1, 0), Props3D.yawOf(victim.getEntityPos().subtract(getEntityPos())), "blade_shogun_blade", "crescent_shogun_blade", 2.4f, 40f);
            victim.damage(w, getDamageSources().mobAttack(this), dmg(1.4f));
            Vec3d away = victim.getEntityPos().subtract(getEntityPos());
            Compat.launch(victim, new Vec3d(away.x, 0, away.z).normalize().multiply(1.1).add(0, 0.5, 0));
            if (victim instanceof ServerPlayerEntity vp) Msg.bar(vp, "Parried! Wait for his guard to drop.");
        }
    }

    // ------------------------------------------------------------------ death

    private void startDying() {
        if (act == Act.DYING) return;
        guardUntil = 0;
        setHealth(1.0f);
        say("So the guardian falls... take what was always meant to be passed on.");
        set(Act.DYING);
        Compat.sound(world(), getEntityPos(), SoundEvents.ENTITY_WITHER_DEATH, 2.0f, 1.2f);
    }

    private void dying(ServerWorld w) {
        getNavigation().stop();
        if (actTick % 2 == 0) Fx.sphere(w, ParticleTypes.CRIMSON_SPORE, getEntityPos().add(0, 1, 0), 1.0 + actTick * 0.02, 20);
        if (actTick % 10 == 0) Fx.burst(w, ParticleTypes.END_ROD, chest(), 8, 0.6, 0.1);
        if (actTick < 80) return;
        Wave.spawn(w, getEntityPos().add(0, 0.2, 0), ParticleTypes.END_ROD, 12, 10, 0);
        Fx.sphere(w, ParticleTypes.FLAME, getEntityPos().add(0, 1, 0), 2.5, 120);
        Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_GENERIC_EXPLODE, 2.0f, 0.8f);
        CameraFx.shake(w, getEntityPos(), 40, 1.2f, 12, 0f);
        List<ServerPlayerEntity> winners = new ArrayList<>();
        for (ServerPlayerEntity p : w.getPlayers()) if (damageBy.containsKey(p.getUuid())) winners.add(p);
        if (dev.azoolotl.godforged.data.Config.shogunOathPerPlayer && !winners.isEmpty()) {
            for (ServerPlayerEntity p : winners) {
                GemGuard.give(p, new ItemStack(ModItems.SHOGUNS_OATH));
                Msg.chat(p, "Shogun's Oath is yours. Right-click it to take the Shogun Blade.");
            }
        } else {
            ItemEntity oath = GemGuard.spawnItem(w, getEntityPos().add(0, 1.0, 0), new ItemStack(ModItems.SHOGUNS_OATH));
            oath.setPickupDelay(60);
            oath.setNeverDespawn();
            for (ServerPlayerEntity p : players()) Msg.chat(p, "Shogun's Oath has fallen. Whoever takes it first may claim the blade.");
        }
        discard();
    }
}
