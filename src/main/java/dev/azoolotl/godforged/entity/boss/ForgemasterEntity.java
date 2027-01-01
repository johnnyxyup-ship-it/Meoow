package dev.azoolotl.godforged.entity.boss;

import dev.azoolotl.godforged.ability.Flags;
import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.Summons;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The First Forgemaster. All gameplay (state machine, attacks, damage, phases, rewards) runs on the server; the
 * client only receives the phase / action / flags through the data tracker and animates from them.
 */
public class ForgemasterEntity extends HostileEntity {
    public static final TrackedData<Integer> PHASE = DataTracker.registerData(ForgemasterEntity.class, TrackedDataHandlerRegistry.INTEGER);
    public static final TrackedData<Integer> ACTION = DataTracker.registerData(ForgemasterEntity.class, TrackedDataHandlerRegistry.INTEGER);
    public static final TrackedData<Integer> FLAGS = DataTracker.registerData(ForgemasterEntity.class, TrackedDataHandlerRegistry.INTEGER);
    public static final TrackedData<Integer> STATE = DataTracker.registerData(ForgemasterEntity.class, TrackedDataHandlerRegistry.INTEGER);

    public static final int F_INVULN = 1, F_PROTECTED = 2, F_VULNERABLE = 4, F_DYING = 8, F_AWAKENING = 16, F_TRANSITION = 32, F_STAGGER = 64;

    private enum State { AWAKENING, IDLE, ATTACK, RECOVER, TRANSITION, DYING }

    /** A timed area on the arena floor: warns, then (depending on type) hurts once or keeps affecting players. */
    public static final class Zone {
        public static final int GRAVITY = 0, FRACTURE = 1, BLAST = 2;
        final int type, style;
        final Vec3d c;
        final double r;
        final int activeAt, expireAt;
        final float dmg;
        boolean fired;

        Zone(int type, Vec3d c, double r, int activeAt, int expireAt, float dmg, int style) {
            this.type = type;
            this.c = c;
            this.r = r;
            this.activeAt = activeAt;
            this.expireAt = expireAt;
            this.dmg = dmg;
            this.style = style;
        }
    }

    // ---- server state
    private Encounter encounter;
    private final ServerBossBar bossBar = new ServerBossBar(Text.literal("The First Forgemaster"), BossBar.Color.WHITE, BossBar.Style.NOTCHED_20);
    private final List<BossAttack> attacks = BossAttacks.create();
    private final Map<Integer, Integer> cooldownUntil = new HashMap<>();
    private final List<Zone> zones = new ArrayList<>();
    private List<ServerPlayerEntity> players = List.of();
    private State state = State.AWAKENING;
    private int stateTick;
    private int recoverLen = 20;
    private int transitionLen;
    private int transitionTo;
    private BossAttack current;
    private int lastAttackId;
    private UUID targetId;
    private int nextTargetSwitch;
    private int protectedUntil, vulnerableUntil, tempRemoveAt;
    private boolean finalExhaust;
    public boolean finalDone;
    public int vitalisHeals;
    private double scaleDamage = 1.0;

    // ---- client state (animation only)
    private int clientActionStartAge;
    private int clientStateStartAge;

    public ForgemasterEntity(EntityType<? extends ForgemasterEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
        setPersistent();
        experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.MAX_HEALTH, 1200)
                .add(EntityAttributes.MOVEMENT_SPEED, 0.28)
                .add(EntityAttributes.ATTACK_DAMAGE, 12)
                .add(EntityAttributes.ARMOR, 15)
                .add(EntityAttributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(EntityAttributes.FOLLOW_RANGE, 64)
                .add(EntityAttributes.SCALE, 1.6);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(PHASE, 1);
        builder.add(ACTION, 0);
        builder.add(FLAGS, F_AWAKENING | F_INVULN);
        builder.add(STATE, 0);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (data == ACTION) clientActionStartAge = age;
        if (data == STATE) clientStateStartAge = age;
    }

    // ------------------------------------------------------------------ accessors (also used by the client renderer)

    public int getPhase() {
        return dataTracker.get(PHASE);
    }

    public int getAction() {
        return dataTracker.get(ACTION);
    }

    public boolean flag(int f) {
        return (dataTracker.get(FLAGS) & f) != 0;
    }

    private void setBossFlag(int f, boolean on) {
        int v = dataTracker.get(FLAGS);
        dataTracker.set(FLAGS, on ? (v | f) : (v & ~f));
    }

    public int flagsValue() {
        return dataTracker.get(FLAGS);
    }

    /** State ordinal: 0 awakening, 1 idle, 2 attack, 3 recover, 4 transition, 5 dying. */
    public int stateOrdinal() {
        return dataTracker.get(STATE);
    }

    /** Client: ticks since the current state started. */
    public int stateTicks() {
        return Math.max(0, age - clientStateStartAge);
    }

    /** Client: ticks since the current action started. */
    public int actionTicks() {
        return Math.max(0, age - clientActionStartAge);
    }

    public String stateName() {
        return state.name();
    }

    // ------------------------------------------------------------------ helpers for attacks

    public ServerWorld world() {
        return (ServerWorld) getEntityWorld();
    }

    public Vec3d center() {
        return encounter.arena.top();
    }

    public double floorY() {
        return encounter.arena.center.getY();
    }

    public int radius() {
        return encounter.arena.radius;
    }

    public Encounter encounter() {
        return encounter;
    }

    public List<ServerPlayerEntity> players() {
        return players;
    }

    public ServerPlayerEntity target() {
        if (targetId == null) return null;
        for (ServerPlayerEntity p : players) if (p.getUuid().equals(targetId)) return p;
        return null;
    }

    public Vec3d corePos() {
        return getEntityPos().add(0, getHeight() * 0.62, 0);
    }

    public float healthFraction() {
        return getHealth() / getMaxHealth();
    }

    /** Scales a base damage value by the configured boss damage and by the number of players. */
    public float d(float base) {
        return (float) (base * (dev.azoolotl.godforged.data.Config.bossDamage / 12.0) * scaleDamage);
    }

    public void hurt(ServerPlayerEntity p, float amount, boolean magic) {
        ServerWorld w = world();
        DamageSource src = magic ? w.getDamageSources().indirectMagic(this, this) : w.getDamageSources().mobAttack(this);
        p.timeUntilRegen = 0;
        p.damage(w, src, amount);
    }

    public void say(String text) {
        for (ServerPlayerEntity p : players) Msg.bar(p, text);
    }

    public Zone addZone(int type, Vec3d c, double r, int warnTicks, int activeTicks, float dmg, int style) {
        Zone z = new Zone(type, c, r, age + warnTicks, age + warnTicks + Math.max(1, activeTicks), dmg, style);
        if (zones.size() < 40) zones.add(z);
        return z;
    }

    public void protect(int ticks) {
        protectedUntil = Math.max(protectedUntil, age + ticks);
    }

    public void expose(int ticks, boolean finalWindow) {
        vulnerableUntil = Math.max(vulnerableUntil, age + ticks);
        finalExhaust = finalWindow;
        Compat.sound(world(), getEntityPos(), SoundEvents.BLOCK_BEACON_DEACTIVATE, 2.0f, 0.5f);
        say("The core is exposed!");
    }

    public void scheduleTempRemoval(int ticksFromNow) {
        tempRemoveAt = age + ticksFromNow;
    }

    public void faceTarget() {
        ServerPlayerEntity t = target();
        if (t != null) getLookControl().lookAt(t.getX(), t.getEyeY(), t.getZ());
    }

    // ------------------------------------------------------------------ setup

    public void begin(Encounter enc, int playerCount) {
        this.encounter = enc;
        int n = Math.max(1, Math.min(6, playerCount));
        double hp = dev.azoolotl.godforged.data.Config.bossHealth * (1.0 + dev.azoolotl.godforged.data.Config.bossPlayerScaling * (n - 1));
        scaleDamage = 1.0 + 0.25 * (n - 1) * Math.min(1.0, dev.azoolotl.godforged.data.Config.bossPlayerScaling * 2);
        Compat.setBase(this, EntityAttributes.MAX_HEALTH, hp);
        Compat.setBase(this, EntityAttributes.MOVEMENT_SPEED, dev.azoolotl.godforged.data.Config.bossMoveSpeed);
        Compat.setBase(this, EntityAttributes.ATTACK_DAMAGE, dev.azoolotl.godforged.data.Config.bossDamage);
        Compat.setBase(this, EntityAttributes.ARMOR, dev.azoolotl.godforged.data.Config.bossArmor); // invisible full iron set
        Compat.setBase(this, EntityAttributes.KNOCKBACK_RESISTANCE, dev.azoolotl.godforged.data.Config.bossKnockbackResistance);
        setHealth((float) hp);
    }

    // ------------------------------------------------------------------ vanilla hooks

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return effect.getEffectType().value().getCategory() != StatusEffectCategory.HARMFUL; // high status resistance
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void checkDespawn() {
        // persistent boss: never despawns by distance
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return getPhase() == 1 ? SoundEvents.BLOCK_BEACON_AMBIENT : SoundEvents.ENTITY_WARDEN_HEARTBEAT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_WITHER_DEATH;
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        bossBar.clearPlayers();
        super.remove(reason);
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (encounter == null || state == State.AWAKENING || state == State.TRANSITION || state == State.DYING || flag(F_INVULN)) {
            Fx.burst(world, ParticleTypes.END_ROD, corePos(), 4, 0.6, 0.05);
            Compat.sound(world, getEntityPos(), SoundEvents.BLOCK_ANVIL_LAND, 0.5f, 1.8f); // deflected
            return false;
        }
        float amt = amount;
        if (protectedUntil > age) { // Ancient Protection: the barrier flares where it is struck
            amt *= 0.35f;
            Fx.burst(world, ParticleTypes.END_ROD, corePos().add((random.nextDouble() - 0.5) * 3, (random.nextDouble() - 0.5) * 2, (random.nextDouble() - 0.5) * 3), 6, 0.2, 0.05);
            Compat.sound(world, getEntityPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 0.8f, 1.6f);
        }
        if (vulnerableUntil > age) amt *= finalExhaust ? 2.0f : 1.6f;             // exposed core
        amt *= protectionMultiplier(source);                                      // invisible Protection IV on a full set
        amt = Math.min(amt, getMaxHealth() * 0.06f);                              // no single-hit kills
        if (getHealth() - amt <= 1.0f) {
            startDying();
            return false;
        }
        Entity attacker = source.getAttacker();
        UUID credit = null;
        if (attacker instanceof ServerPlayerEntity sp) credit = sp.getUuid();
        else if (attacker != null) credit = Summons.ownerOf(attacker); // a Dominion summon's damage is credited to its owner
        if (credit != null) encounter.recordDamage(credit, amt);
        return super.damage(world, source, amt);
    }

    /**
     * The boss "wears" an invisible full set of iron armour with Protection IV on every piece. The armour points
     * come from the ARMOR attribute (vanilla applies them), nothing is equipped or drawn, and the armour can
     * never break. Protection stacks per piece (4 x level, capped at 20 points) at 4 % each, like vanilla, and
     * does not apply to damage that bypasses enchantments.
     */
    private float protectionMultiplier(DamageSource source) {
        if (dev.azoolotl.godforged.data.Config.bossProtectionLevel <= 0 || source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_ENCHANTMENTS)) return 1f;
        int epf = Math.min(20, 4 * dev.azoolotl.godforged.data.Config.bossProtectionLevel);
        return 1f - epf * 0.04f;
    }

    // ------------------------------------------------------------------ main loop

    @Override
    public void tick() {
        super.tick();
        if (getEntityWorld() instanceof ServerWorld w) serverTick(w);
    }

    private void serverTick(ServerWorld w) {
        if (encounter == null) { // reloaded from disk with no encounter: the fight is over
            discard();
            return;
        }
        stateTick++;
        if (age % 10 == 0) refreshPlayers();
        if (age % 5 == 0) updateBossBar();
        if (tempRemoveAt != 0 && age >= tempRemoveAt) {
            encounter.arena.removeTemps(w);
            tempRemoveAt = 0;
        }
        tickZones(w);
        ambientFx(w);
        if (protectedUntil > age) {
            setBossFlag(F_PROTECTED, true);
            if (age % 4 == 0) Fx.sphere(w, ParticleTypes.END_ROD, corePos(), 3.4, 22);
        } else setBossFlag(F_PROTECTED, false);
        setBossFlag(F_VULNERABLE, vulnerableUntil > age);

        switch (state) {
            case AWAKENING -> tickAwakening(w);
            case TRANSITION -> tickTransition(w);
            case DYING -> tickDying(w);
            case IDLE -> tickIdle(w);
            case ATTACK -> tickAttack(w);
            case RECOVER -> {
                moveTowards(hoverGoal(null), dev.azoolotl.godforged.data.Config.bossMoveSpeed * 0.3);
                if (stateTick >= recoverLen) enter(State.IDLE);
            }
        }
        if (state == State.IDLE || state == State.ATTACK || state == State.RECOVER) checkPhase();
    }

    private void enter(State s) {
        state = s;
        stateTick = 0;
        dataTracker.set(STATE, s.ordinal());
    }

    private void refreshPlayers() {
        List<ServerPlayerEntity> list = new ArrayList<>();
        for (ServerPlayerEntity p : encounter.participants()) if (!p.isCreative()) list.add(p);
        players = list;
        if (target() == null || age >= nextTargetSwitch) pickTarget();
    }

    /** Weighted by proximity and recent damage, but re-rolled regularly so one player is never targeted forever. */
    private void pickTarget() {
        if (players.isEmpty()) {
            targetId = null;
            return;
        }
        double total = 0;
        double[] w = new double[players.size()];
        for (int i = 0; i < w.length; i++) {
            ServerPlayerEntity p = players.get(i);
            double dist = Math.max(3, p.distanceTo(this));
            w[i] = (1.0 / dist) * (p.getUuid().equals(targetId) ? 0.35 : 1.0); // prefer switching
            total += w[i];
        }
        double r = ThreadLocalRandom.current().nextDouble() * total;
        for (int i = 0; i < w.length; i++) {
            r -= w[i];
            if (r <= 0 || i == w.length - 1) {
                targetId = players.get(i).getUuid();
                break;
            }
        }
        nextTargetSwitch = age + 120 + ThreadLocalRandom.current().nextInt(120);
    }

    private void updateBossBar() {
        int phase = getPhase();
        bossBar.setPercent(Math.max(0f, Math.min(1f, healthFraction())));
        bossBar.setName(Text.literal("The First Forgemaster  -  " + (phase == 1 ? "The Bound Creator" : phase == 2 ? "The Shattered God" : "The Original Source")));
        bossBar.setColor(phase == 1 ? BossBar.Color.WHITE : phase == 2 ? BossBar.Color.PURPLE : BossBar.Color.YELLOW);
        List<ServerPlayerEntity> shown = new ArrayList<>(bossBar.getPlayers());
        for (ServerPlayerEntity p : shown) if (!players.contains(p)) bossBar.removePlayer(p);
        for (ServerPlayerEntity p : players) if (!shown.contains(p)) bossBar.addPlayer(p);
    }

    // ------------------------------------------------------------------ movement

    private Vec3d hoverGoal(ServerPlayerEntity t) {
        Vec3d c = center();
        double hy = floorY() + 3.2 + Math.sin(age * 0.06) * 0.25;
        if (t == null) return new Vec3d(getX(), hy, getZ());
        Vec3d dir = new Vec3d(t.getX() - c.x, 0, t.getZ() - c.z);
        double len = Math.min(dir.length(), radius() - 8.0);
        Vec3d gp = dir.lengthSquared() < 1e-4 ? c : c.add(dir.normalize().multiply(len * 0.55)); // stays nearer the middle than the player
        return new Vec3d(gp.x, hy, gp.z);
    }

    public void moveTowards(Vec3d goal, double speed) {
        Vec3d to = goal.subtract(getEntityPos());
        double dist = to.length();
        Vec3d want = dist < 0.25 ? Vec3d.ZERO : to.multiply(Math.min(speed, dist * 0.2) / dist);
        setVelocity(getVelocity().lerp(want, 0.12));
        Vec3d c = center();
        if (Math.hypot(getX() - c.x, getZ() - c.z) > radius() - 6) setVelocity(getVelocity().add(c.subtract(getEntityPos()).normalize().multiply(0.02))); // soft leash
    }

    // ------------------------------------------------------------------ idle / attack selection

    private void tickIdle(ServerWorld w) {
        ServerPlayerEntity t = target();
        faceTarget();
        moveTowards(hoverGoal(t), dev.azoolotl.godforged.data.Config.bossMoveSpeed * (getPhase() == 1 ? 0.5 : 0.7));
        int gcd = getPhase() == 1 ? 60 : getPhase() == 2 ? 40 : 28; // attack frequency rises with each phase
        if (players.isEmpty() || stateTick < gcd) return;
        BossAttack next = pickAttack();
        if (next != null) startAttack(next);
    }

    private BossAttack pickAttack() {
        int phase = getPhase();
        for (BossAttack a : attacks) { // the finale is forced the moment it becomes available
            if (a.id == BossAttack.FINAL && a.allowedIn(phase) && a.weight(this) > 0 && cooldownUntil.getOrDefault(a.id, 0) <= age) return a;
        }
        List<BossAttack> pool = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0;
        for (BossAttack a : attacks) {
            if (a.id == BossAttack.FINAL || !a.allowedIn(phase) || cooldownUntil.getOrDefault(a.id, 0) > age) continue;
            double w = a.weight(this);
            if (w <= 0) continue;
            if (a.id == lastAttackId) w *= 0.15; // avoid repeating the same attack
            pool.add(a);
            weights.add(w);
            total += w;
        }
        if (pool.isEmpty()) return null;
        double r = ThreadLocalRandom.current().nextDouble() * total;
        for (int i = 0; i < pool.size(); i++) {
            r -= weights.get(i);
            if (r <= 0) return pool.get(i);
        }
        return pool.get(pool.size() - 1);
    }

    private void startAttack(BossAttack a) {
        current = a;
        lastAttackId = a.id;
        cooldownUntil.put(a.id, age + a.cooldown());
        dataTracker.set(ACTION, a.id);
        enter(State.ATTACK);
        a.begin(this);
        ForgeProps.attackStarted(this, a.id);
    }

    private void tickAttack(ServerWorld w) {
        if (current == null) {
            enter(State.IDLE);
            return;
        }
        if (current.id != BossAttack.BASIC && current.id != BossAttack.PULSE) moveTowards(hoverGoal(null), 0.02);
        boolean attackDone;
        dev.azoolotl.godforged.effect.Fx.density(0.3f); // boss attacks lean on models, not particle spam
        try {
            attackDone = current.tick(this, stateTick - 1);
        } finally {
            dev.azoolotl.godforged.effect.Fx.density(1f);
        }
        if (attackDone) finishAttack();
    }

    private void finishAttack() {
        if (current != null) current.end(this);
        recoverLen = current == null ? 20 : current.recovery();
        current = null;
        dataTracker.set(ACTION, 0);
        enter(State.RECOVER);
    }

    // ------------------------------------------------------------------ phases

    private void checkPhase() {
        float f = healthFraction();
        int phase = getPhase();
        if (phase == 1 && f <= 0.70f) beginTransition(2);
        else if (phase == 2 && f <= 0.30f) beginTransition(3);
    }

    private void beginTransition(int to) {
        if (current != null) {
            current.end(this);
            current = null;
            dataTracker.set(ACTION, 0);
        }
        zones.clear();
        encounter.arena.removeTemps(world());
        transitionTo = to;
        transitionLen = to == 2 ? 100 : 120;
        setBossFlag(F_TRANSITION, true);
        setBossFlag(F_INVULN, true);
        enter(State.TRANSITION);
        ServerWorld w = world();
        Compat.sound(w, getEntityPos(), to == 2 ? SoundEvents.ENTITY_ENDER_DRAGON_GROWL : SoundEvents.ENTITY_WITHER_SPAWN, 3.0f, to == 2 ? 0.6f : 0.8f);
        say(to == 2 ? "The armour cracks - The Shattered God!" : "The Source awakens!");
    }

    private void tickTransition(ServerWorld w) {
        setVelocity(getVelocity().multiply(0.8));
        Vec3d core = corePos();
        int t = stateTick;
        float prog = t / (float) transitionLen;
        if (t % 4 == 0) {
            Fx.helix(w, ParticleTypes.END_ROD, core, new Vec3d(0, 1, 0), 2.6 - 1.4 * prog, t, 6);
            Fx.burst(w, transitionTo == 2 ? ParticleTypes.PORTAL : ParticleTypes.WAX_ON, core, 12, 1.4, 0.3);
            Fx.debris(w, Blocks.GOLD_BLOCK.getDefaultState(), core, 12, 1.6); // armour fragments flying off
        }
        if (t % 10 == 0) CameraFx.shake(w, getEntityPos(), 48, 0.25f + 0.55f * prog, 12, 0f);
        if (t == transitionLen - 12) Compat.sound(w, getEntityPos(), SoundEvents.BLOCK_BEACON_POWER_SELECT, 3.0f, 0.5f);
        if (t >= transitionLen) {
            dataTracker.set(PHASE, transitionTo);
            encounter.arena.evolve(transitionTo);
            setBossFlag(F_TRANSITION, false);
            setBossFlag(F_INVULN, false);
            Wave.spawn(w, new Vec3d(getX(), floorY() + 0.2, getZ()), ParticleTypes.END_ROD, radius(), 14, 0);
            Wave.spawn(w, new Vec3d(getX(), floorY() + 0.2, getZ()), transitionTo == 2 ? ParticleTypes.PORTAL : ParticleTypes.WAX_ON, radius() * 0.7, 12, 2);
            Fx.burst(w, ParticleTypes.EXPLOSION_EMITTER, core, 1, 0, 0);
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_GENERIC_EXPLODE, 3.0f, 0.5f);
            CameraFx.shake(w, getEntityPos(), 60, 1.6f, 16, -0.05f);
            enter(State.IDLE);
            stateTick = -20; // brief grace before the first attack of the new phase
        }
    }

    // ------------------------------------------------------------------ awakening / death

    private void tickAwakening(ServerWorld w) {
        ServerPlayerEntity t = players.isEmpty() ? null : players.get(0);
        if (stateTick == 1) {
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_WARDEN_EMERGE, 3.0f, 0.6f);
            Compat.sound(w, getEntityPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, 3.0f, 0.5f);
            refreshPlayers();
        }
        Vec3d core = corePos();
        if (stateTick % 4 == 0) Fx.implosion(w, ParticleTypes.END_ROD, core, 6, 40, 10);
        if (stateTick % 20 == 0) CameraFx.shake(w, getEntityPos(), 48, 0.2f + stateTick * 0.004f, 14, 0f);
        if (stateTick == 60) say("The First Forgemaster awakens.");
        if (stateTick >= 80) {
            setBossFlag(F_AWAKENING, false);
            setBossFlag(F_INVULN, false);
            Wave.spawn(w, new Vec3d(getX(), floorY() + 0.2, getZ()), ParticleTypes.END_ROD, radius(), 12, 0);
            enter(State.IDLE);
        }
    }

    private void startDying() {
        if (state == State.DYING) return;
        if (current != null) {
            current.end(this);
            current = null;
        }
        dataTracker.set(ACTION, 0);
        zones.clear();
        encounter.arena.removeTemps(world());
        setHealth(1f);
        setBossFlag(F_DYING, true);
        setBossFlag(F_INVULN, true);
        enter(State.DYING);
        say("The Forgemaster falters...");
    }

    private void tickDying(ServerWorld w) {
        setVelocity(getVelocity().multiply(0.7));
        Vec3d core = corePos();
        if (stateTick % 3 == 0) {
            Fx.burst(w, ParticleTypes.END_ROD, core, 18, 1.8, 0.2);
            Fx.burst(w, ParticleTypes.PORTAL, core, 14, 1.8, 0.4);
            Fx.debris(w, Blocks.GOLD_BLOCK.getDefaultState(), core.add(0, 0.5, 0), 10, 1.8);
        }
        if (stateTick % 12 == 0) {
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f + stateTick * 0.004f);
            CameraFx.shake(w, getEntityPos(), 48, 0.4f + stateTick * 0.01f, 12, 0f);
        }
        if (stateTick >= 100) {
            Fx.burst(w, ParticleTypes.EXPLOSION_EMITTER, core, 1, 0, 0);
            Fx.sphere(w, ParticleTypes.END_ROD, core, 2.0, 120);
            Fx.sphere(w, ParticleTypes.WAX_ON, core, 3.0, 100);
            Wave.spawn(w, new Vec3d(getX(), floorY() + 0.2, getZ()), ParticleTypes.WAX_ON, radius(), 16, 0);
            Compat.sound(w, getEntityPos(), SoundEvents.ENTITY_WITHER_DEATH, 3.0f, 0.7f);
            Compat.sound(w, getEntityPos(), SoundEvents.ITEM_TOTEM_USE, 3.0f, 0.6f);
            CameraFx.shake(w, getEntityPos(), 64, 2.0f, 20, 0.06f);
            encounter.onBossDefeated(getEntityPos());
            discard();
        }
    }

    /** Called by the encounter when it ends the fight early. */
    public void cleanupForEnd() {
        if (current != null) {
            current.end(this);
            current = null;
        }
        zones.clear();
        bossBar.clearPlayers();
    }

    // ------------------------------------------------------------------ zones

    private void tickZones(ServerWorld w) {
        if (zones.isEmpty()) return;
        for (Iterator<Zone> it = zones.iterator(); it.hasNext(); ) {
            Zone z = it.next();
            if (age < z.activeAt) { // warning: a closing ring with a beam in the zone's colour
                if (age % 4 == 0) {
                    double k = 1.0 - (z.activeAt - age) / 60.0;
                    Fx.ring(w, warnParticle(z), z.c.add(0, 0.15, 0), z.r, (int) (z.r * 6));
                    Fx.ring(w, warnParticle(z), z.c.add(0, 0.15, 0), Math.max(0.5, z.r * Math.max(0, Math.min(1, k))), 10);
                    if (age % 8 == 0 && zones.size() <= 10) BossAttacks.star(w, warnParticle(z), z.c.add(0, 0.2, 0), z.r * 0.8, z.type == Zone.BLAST ? 5 : 6, age * 0.06);
                    if (z.type == Zone.FRACTURE && age % 8 == 0) BossAttacks.cracks(w, z.c.add(0, 0.2, 0), z.r * 1.15);
                    if (z.type == Zone.BLAST) Fx.pillar(w, warnParticle(z), z.c, 3, 1.0);
                }
                continue;
            }
            if (z.type == Zone.BLAST) {
                if (!z.fired) {
                    z.fired = true;
                    detonate(w, z);
                }
                it.remove();
                continue;
            }
            if (age >= z.expireAt) {
                it.remove();
                continue;
            }
            boolean gravity = z.type == Zone.GRAVITY;
            if (age % 4 == 0) {
                Fx.ring(w, gravity ? ParticleTypes.PORTAL : ParticleTypes.REVERSE_PORTAL, z.c.add(0, 0.2, 0), z.r, (int) (z.r * 5));
                Fx.burst(w, gravity ? ParticleTypes.PORTAL : ParticleTypes.END_ROD, z.c.add(0, 1.2, 0), 8, z.r * 0.55, 0.05);
            }
            if (age % 10 == 0) {
                for (ServerPlayerEntity p : players) {
                    double dx = p.getX() - z.c.x, dz = p.getZ() - z.c.z;
                    if (dx * dx + dz * dz > z.r * z.r || Math.abs(p.getY() - z.c.y) > 3.5) continue;
                    if (gravity) { // altered movement: heavy and floaty
                        p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS, 20, 2, false, false, true));
                        p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOW_FALLING, 20, 0, false, false, true));
                    } else {
                        hurt(p, d(3f), true);
                        p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.NAUSEA, 80, 0, false, true, true));
                        p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.WEAKNESS, 60, 0, false, true, true));
                    }
                }
            }
        }
    }

    private static net.minecraft.particle.ParticleEffect warnParticle(Zone z) {
        return switch (z.type == Zone.BLAST ? z.style : -1) {
            case 1 -> ParticleTypes.FLAME;
            case 2 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 3 -> ParticleTypes.HAPPY_VILLAGER;
            case 4 -> ParticleTypes.WITCH;
            case 5 -> ParticleTypes.LAVA;
            case 6 -> ParticleTypes.WAX_ON;
            default -> z.type == Zone.GRAVITY ? ParticleTypes.WITCH : ParticleTypes.END_ROD;
        };
    }

    /** A zone's burst: each gem style has its own look and a small extra effect. */
    private void detonate(ServerWorld w, Zone z) {
        Vec3d c = z.c;
        for (ServerPlayerEntity p : players) {
            double dx = p.getX() - c.x, dz = p.getZ() - c.z;
            if (dx * dx + dz * dz > z.r * z.r || Math.abs(p.getY() - c.y) > 3.5) continue;
            hurt(p, d(z.dmg), true);
            Combat2.knock(p, c, 1.3, 0.7);
            switch (z.style) {
                case 1 -> Compat.ignite(p, 4);
                case 2 -> p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS, 60, 1, false, true, true));
                case 3 -> p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.WEAKNESS, 80, 0, false, true, true));
                case 4 -> p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.NAUSEA, 80, 0, false, true, true));
                case 6 -> p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.BLINDNESS, 40, 0, false, true, true));
                default -> { }
            }
        }
        var main = warnParticle(z);
        Fx.burst(w, ParticleTypes.EXPLOSION, c.add(0, 0.6, 0), 2, 0.5, 0);
        Fx.sphere(w, main, c.add(0, 1, 0), z.r * 0.5, 40);
        Fx.pillar(w, main, c, 9, 0.8);
        Wave.spawn(w, c.add(0, 0.2, 0), main, z.r, 5, 0);
        Compat.sound(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.2f, 0.9f);
        CameraFx.shake(w, c, 28, 0.5f, 6, 0f);
    }

    /** Tiny knockback helper (horizontal from the source, computed on the XZ plane only). */
    private static final class Combat2 {
        static void knock(ServerPlayerEntity p, Vec3d from, double h, double v) {
            double dx = p.getX() - from.x, dz = p.getZ() - from.z;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 1e-3) {
                dx = 1;
                dz = 0;
                len = 1;
            }
            Compat.launch(p, new Vec3d(dx / len * h, v, dz / len * h));
        }
    }

    // ------------------------------------------------------------------ ambient visuals (rings/crystals are in the model)

    private void ambientFx(ServerWorld w) {
        if (age % 10 != 0) return;
        Vec3d core = corePos();
        int phase = getPhase();
        Fx.burst(w, phase == 1 ? ParticleTypes.END_ROD : phase == 2 ? ParticleTypes.PORTAL : ParticleTypes.WAX_ON, core, phase + 1, 0.5, 0.04);
        if (phase >= 2 && age % 20 == 0) Fx.burst(w, ParticleTypes.END_ROD, getEntityPos().add(0, getHeight() * 0.9, 0), 2, 0.4, 0.02); // eyes
    }
}
