package dev.azoolotl.godforged.effect;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.util.Compat;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Real 3D visuals: display entities that show our own models (assets/godforged/models/item/fx, generated per gem
 * colour by tools/gen_fx2.py). Abilities and bosses use the building blocks below (tracked strikes, jaws, a flying
 * dragon, shattering mirrors, sword slashes, floor decals). Nothing here needs client code.
 */
public final class Props3D {
    private Props3D() {}

    // ------------------------------------------------------------------ a single prop

    public static final class Prop {
        private final DisplayEntity.ItemDisplayEntity e;
        long touched;

        private Prop(DisplayEntity.ItemDisplayEntity e) {
            this.e = e;
            this.touched = clock;
        }

        public boolean alive() {
            return e != null && !e.isRemoved();
        }

        public void pose(Vec3d at, float yaw, float pitch, float roll, float sx, float sy, float sz, int interp) {
            if (!alive()) return;
            touched = clock;
            e.setPosition(at.x, at.y, at.z);
            Disp.set(e, new Matrix4f().rotateY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(pitch))
                    .rotateZ((float) Math.toRadians(roll)).scale(sx, sy, sz), interp);
        }

        public void pose(Vec3d at, float yaw, float pitch, float roll, float scale, int interp) {
            pose(at, yaw, pitch, roll, scale, scale, scale, interp);
        }

        /** Turns the model so its +Y axis points along {@code axis}, then spins it by {@code roll} degrees around that axis. */
        public void aimUp(Vec3d at, Vec3d axis, float roll, float scale, int interp) {
            if (!alive() || axis.lengthSquared() < 1e-8) return;
            touched = clock;
            Vec3d n = axis.normalize();
            Quaternionf q = new Quaternionf().rotationTo(0f, 1f, 0f, (float) n.x, (float) n.y, (float) n.z);
            e.setPosition(at.x, at.y, at.z);
            Disp.set(e, new Matrix4f().rotate(q).rotateY((float) Math.toRadians(roll)).scale(scale), interp);
        }

        /** Turns the model so its front (-Z) looks along {@code dir}; {@code bank} rolls it sideways. */
        public void aimFront(Vec3d at, Vec3d dir, float bank, float sx, float sy, float sz, int interp) {
            if (!alive() || dir.lengthSquared() < 1e-8) return;
            touched = clock;
            Vec3d n = dir.normalize();
            Quaternionf q = new Quaternionf().rotationTo(0f, 0f, -1f, (float) n.x, (float) n.y, (float) n.z);
            e.setPosition(at.x, at.y, at.z);
            Disp.set(e, new Matrix4f().rotate(q).rotateZ((float) Math.toRadians(bank)).scale(sx, sy, sz), interp);
        }

        public void discard() {
            if (e != null) Disp.discard(e);
        }
    }

    private static final List<Prop> ALL = new ArrayList<>();
    private static long clock;

    public static Prop prop(ServerWorld w, String model, Vec3d at) {
        DisplayEntity.ItemDisplayEntity e = Disp.spawn(w, at, "godforged:fx/" + model, 4, 2, 2);
        Prop p = new Prop(e);
        if (e != null) ALL.add(p);
        return p;
    }

    // ------------------------------------------------------------------ shows (scripts)

    private interface Script {
        boolean tick(int t);
    }

    private static final class Show {
        UUID owner; // null: a world show (boss attacks)
        Script script;
        int t;
    }

    private static final List<Show> SHOWS = new ArrayList<>();

    private static void run(ServerPlayerEntity owner, Script s) {
        Show sh = new Show();
        sh.owner = owner == null ? null : owner.getUuid();
        sh.script = s;
        if (SHOWS.size() > 80) SHOWS.remove(0);
        SHOWS.add(sh);
    }

    public static void tick(MinecraftServer server) {
        clock++;
        for (Show s : new ArrayList<>(SHOWS)) { // a copy: scripts may start further shows while they run
            boolean done;
            try {
                done = s.owner != null && server.getPlayerManager().getPlayer(s.owner) == null || s.script.tick(s.t++);
            } catch (Throwable ex) {
                GodForged.LOG.error("A 3D effect failed and was removed", ex);
                done = true;
            }
            if (done) SHOWS.remove(s);
        }
        // props that nothing touched for 3 seconds belong to a script that ended or failed: remove them
        for (Iterator<Prop> it = ALL.iterator(); it.hasNext(); ) {
            Prop p = it.next();
            if (!p.alive() || clock - p.touched > 60) {
                p.discard();
                it.remove();
            }
        }
    }

    public static void clearAll() {
        for (Prop p : ALL) p.discard();
        ALL.clear();
        SHOWS.clear();
    }

    private static void drop(List<Prop> props) {
        for (Prop p : props) p.discard();
        ALL.removeAll(props);
    }

    // ------------------------------------------------------------------ helpers

    private static double rnd(double a, double b) {
        return ThreadLocalRandom.current().nextDouble(a, b);
    }

    public static Vec3d forward(ServerPlayerEntity p) {
        double yaw = Math.toRadians(p.getYaw());
        return new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    public static float yawOf(Vec3d dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
    }

    private static float ease(float k) {
        k = Math.max(0, Math.min(1, k));
        return k * k * (3 - 2 * k);
    }

    /** Ease-out with a small overshoot: things pop into being and settle, like a spell taking hold. */
    private static float back(float k) {
        k = Math.max(0, Math.min(1, k));
        float c1 = 1.70158f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(k - 1, 3) + c1 * (float) Math.pow(k - 1, 2);
    }

    private static float pulse(int t, double speed, float amp) {
        return 1f + amp * (float) Math.sin(t * speed);
    }

    /** A ribbon of small glowing motes that follow a moving point with a delay and shrink away behind it. */
    public static final class Trail {
        private final List<Prop> motes = new ArrayList<>();
        private final java.util.ArrayDeque<Vec3d> hist = new java.util.ArrayDeque<>();
        private final int gap;

        public Trail(ServerWorld w, String model, int n, int gap, Vec3d at) {
            this.gap = gap;
            for (int i = 0; i < n; i++) motes.add(prop(w, model, at));
        }

        public void update(Vec3d pos, float scale, float spin) {
            hist.addFirst(pos);
            while (hist.size() > motes.size() * gap + 2) hist.removeLast();
            Vec3d[] arr = hist.toArray(new Vec3d[0]);
            for (int i = 0; i < motes.size(); i++) {
                int idx = Math.min(arr.length - 1, (i + 1) * gap);
                float f = 1f - (i + 1f) / (motes.size() + 1f);
                motes.get(i).pose(arr[idx], spin * (i + 1), spin * 0.6f * (i + 1), spin * 0.3f * i, Math.max(0.01f, scale * f), 1);
            }
        }

        public void discard() {
            drop(motes);
        }
    }

    /** A casting circle: a sigil and a ring turn in opposite directions on the ground, bloom open, hold and fold away. */
    public static void castCircle(ServerWorld w, Vec3d at, String gem, float radius, int ticks) {
        Prop sig = prop(w, "sigil_" + gem, at), ring = prop(w, "ring_" + gem, at);
        float s = radius / 0.875f;
        run(null, t -> {
            if (t > ticks) {
                sig.discard();
                ring.discard();
                return true;
            }
            float g = Math.max(0.01f, Math.min(back(t / 9f), ease((ticks - t) / 8f)));
            float sc = s * g;
            double lift = 0.05 + 7.5 / 16.0 * sc;
            sig.pose(at.add(0, lift, 0), t * 6f, 0, 0, sc, sc, sc, 1);
            ring.pose(at.add(0, lift + 0.03, 0), -t * 4f, 0, 0, sc * 1.14f, sc * 1.14f, sc * 1.14f, 1);
            return false;
        });
    }

    // ------------------------------------------------------------------ reusable effects

    private static final class Mote {
        Prop p;
        Vec3d at, vel;
        int born;
    }

    /** A greatsword cuts through a point in a four-tick arc, shedding light motes from its tip, with a crescent of light behind it. */
    public static void swordSlash(ServerWorld w, Vec3d through, float yawDeg, String blade, String crescent, float scale, float tilt) {
        String gem = gemOf(blade);
        Prop b = prop(w, blade, through);
        Prop c = crescent == null ? null : prop(w, crescent, through);
        List<Mote> motes = new ArrayList<>();
        run(null, t -> {
            if (t > 13) {
                if (c != null) c.discard();
                b.discard();
                for (Mote m : motes) m.p.discard();
                ALL.removeIf(pp -> !pp.alive());
                return true;
            }
            float k = ease(t / 4f);
            float roll = tilt + (-70f + 140f * k);
            float fade = t <= 5 ? 1f : Math.max(0.01f, 1f - (t - 5) / 8f);
            float sc = scale * Math.max(0.05f, back(Math.min(1f, (t + 1) / 3f)));      // snaps in with an overshoot
            double rr = Math.toRadians(roll);
            Vec3d bladeDir = rotateY(new Vec3d(-Math.sin(rr), Math.cos(rr), 0), yawDeg);
            b.pose(through.add(bladeDir.multiply(0.9 * scale)), yawDeg, 0, roll, sc * fade, 1);
            if (c != null) c.pose(through, yawDeg, 0, tilt + 90f * k - 40f, scale * 1.15f * (t < 2 ? 0.01f : fade), 1);
            if (t <= 5) {
                Vec3d tip = through.add(bladeDir.multiply(2.1 * scale));
                for (int i = 0; i < 2; i++) {
                    Mote m = new Mote();
                    m.at = tip.add(rnd(-0.2, 0.2), rnd(-0.2, 0.2), rnd(-0.2, 0.2));
                    m.vel = new Vec3d(rnd(-0.05, 0.05), rnd(0.02, 0.09), rnd(-0.05, 0.05));
                    m.born = t;
                    m.p = prop(w, "mote_" + gem, m.at);
                    motes.add(m);
                }
            }
            for (java.util.Iterator<Mote> it = motes.iterator(); it.hasNext(); ) {
                Mote m = it.next();
                int age = t - m.born;
                if (age >= 8) {
                    m.p.discard();
                    it.remove();
                    continue;
                }
                m.at = m.at.add(m.vel);
                m.p.pose(m.at, age * 40f, age * 25f, 0, 1.1f * (1f - age / 8f), 1);
            }
            return false;
        });
    }

    private static Vec3d rotateY(Vec3d v, float yawDeg) {
        double a = Math.toRadians(-yawDeg), c = Math.cos(a), s = Math.sin(a);
        return new Vec3d(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    /** A flat ring decal on the ground that shrinks (a telegraph) or grows (a shockwave). */
    public static void decalRing(ServerWorld w, Vec3d at, String model, float from, float to, int ticks, int holdAfter) {
        Prop p = prop(w, model, at.add(0, 0.05, 0));
        run(null, t -> {
            if (t > ticks + holdAfter) {
                p.discard();
                return true;
            }
            float k = Math.min(1f, t / (float) Math.max(1, ticks));
            float s = from + (to - from) * ease(k);
            float fade = t > ticks ? Math.max(0.01f, 1f - (t - ticks) / (float) Math.max(1, holdAfter)) : 1f;
            float sc = s * fade;
            p.pose(at.add(0, 0.05 + 7.5 / 16.0 * sc, 0), t * 4f, 0, 0, sc, sc, sc, 1); // lifted so the flat ring lies on the ground
            return false;
        });
    }

    /** A flat lane marker along a direction, for beams and slashes that are about to fire. */
    public static void decalLane(ServerWorld w, Vec3d from, Vec3d dir, String model, float width, float length, int ticks) {
        Prop p = prop(w, model, from);
        float yaw = yawOf(dir);
        run(null, t -> {
            if (t > ticks) {
                p.discard();
                return true;
            }
            float pulse = 0.85f + 0.15f * (float) Math.sin(t * 0.8);
            float sx = width * 16f / 3f * pulse, sz = length * 16f / 30f; // the strip model is 3 px wide and 30 px long
            Vec3d mid = from.add(dir.normalize().multiply(length * 0.5)).add(0, 0.05 + 7.5 / 16.0, 0);
            p.pose(mid, yaw, 0, 0, sx, 1f, sz, 1);
            return false;
        });
    }

    /** A model flies in a straight line (crescent waves, thrown blades) and vanishes at the end. */
    public static void fly(ServerWorld w, String model, Vec3d from, Vec3d dir, double speed, int ticks, float scale, boolean flat) {
        Prop p = prop(w, model, from);
        Vec3d d = dir.normalize();
        float yaw = yawOf(d);
        run(null, t -> {
            if (t > ticks) {
                p.discard();
                return true;
            }
            float fade = t > ticks - 3 ? 0.4f : 1f;
            p.pose(from.add(d.multiply(speed * t)), yaw, flat ? 90 : 0, 0, scale * fade, 1);
            return false;
        });
    }

    /** Pieces flying outward and shrinking: a shattering mirror, a broken seal. */
    public static void shatter(ServerWorld w, Vec3d at, String shard, int count, double speed, float scale, int ticks) {
        List<Prop> list = new ArrayList<>();
        List<Vec3d> dirs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(prop(w, shard, at));
            Vec3d d = new Vec3d(rnd(-1, 1), rnd(-0.4, 1), rnd(-1, 1));
            dirs.add(d.lengthSquared() < 1e-4 ? new Vec3d(0, 1, 0) : d.normalize());
        }
        run(null, t -> {
            if (t > ticks) {
                drop(list);
                return true;
            }
            float k = t / (float) ticks;
            for (int i = 0; i < list.size(); i++) {
                Vec3d d = dirs.get(i);
                Vec3d pos = at.add(d.multiply(speed * t * (1 - 0.4 * k))).add(0, -0.5 * 0.02 * t * t, 0);
                list.get(i).aimUp(pos, d, t * 18f + i * 40, scale * (1f - k * 0.8f), 1);
            }
            return false;
        });
    }

    /** Clamping jaws around a point: open, hang for a moment, then snap shut (Karnage). */
    public static void jaws(ServerWorld w, Vec3d at, String gem, float scale, float yawDeg, int snapAt, int stay) {
        Prop up = prop(w, "jaw_up_" + gem, at), low = prop(w, "jaw_low_" + gem, at);
        run(null, t -> {
            if (t > snapAt + stay) {
                up.discard();
                low.discard();
                return true;
            }
            float rise = t < 5 ? ease(t / 5f) : 1f;                            // the jaws grow into being first
            float o = (t < snapAt ? 1f : 1f - Math.min(1f, (t - snapAt) / 2f)) * rise; // wide open until the snap, then shut in two ticks
            up.pose(at.add(rotateY(new Vec3d(0, 0.85 * scale * o, -0.1 * scale * o), yawDeg)), yawDeg, -24f * o, 0, scale * Math.max(0.01f, rise), 1);
            low.pose(at.add(rotateY(new Vec3d(0, -0.6 * scale * o, 0.08 * scale * o), yawDeg)), yawDeg, 11f * o, 0, scale * Math.max(0.01f, rise), 1);
            if (t == snapAt + 1) {
                Fx.burst(w, ParticleTypes.CRIT, at.add(0, 1, 0), 6, 0.5, 0.1);
                Compat.sound(w, at, SoundEvents.ENTITY_EVOKER_FANGS_ATTACK, 1.2f, 0.7f);
            }
            return false;
        });
    }

    private static String gemOf(String model) {
        return model.endsWith("_shogun_blade") ? "shogun_blade" : model.substring(model.lastIndexOf('_') + 1);
    }

    /** A model falls from the sky point-first onto a spot, sticks there for a while, then sinks. A shockwave ring marks the landing. */
    public static void drop(ServerWorld w, String model, Vec3d ground, double height, int fallTicks, float scale, int stay, boolean tipDown) {
        Prop pr = prop(w, model, ground.add(0, height, 0));
        run(null, t -> {
            if (t > fallTicks + stay + 8) {
                pr.discard();
                return true;
            }
            Vec3d axis = tipDown ? new Vec3d(0.05, -1, 0.03) : new Vec3d(0, 1, 0);
            if (t < fallTicks) {
                float k = (t + 1f) / fallTicks;
                pr.aimUp(ground.add(0, (tipDown ? 1.2 : 0.65) * scale + height * (1 - k * k), 0), axis, t * 10f, scale, 1);
            } else if (t < fallTicks + stay) {
                pr.aimUp(ground.add(0, (tipDown ? 1.0 : 0.65) * scale, 0), axis, 0, scale, 1);
                if (t == fallTicks) {
                    Fx.debris(w, net.minecraft.block.Blocks.DEEPSLATE.getDefaultState(), ground.add(0, 0.3, 0), 10, 0.6);
                    decalRing(w, ground, "ring_" + gemOf(model), 1.2f, 3.2f * scale / 2f, 6, 5);
                    Compat.sound(w, ground, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.8f, 1.5f);
                }
            } else {
                float k = (t - fallTicks - stay) / 8f;
                pr.aimUp(ground.add(0, (tipDown ? 1.0 : 0.65) * scale - 2.4 * scale * k, 0), axis, 0, scale, 1);
            }
            return false;
        });
    }

    /** Props that rise out of the ground in a ring (and optionally one in the middle), hold, and sink back. */
    public static void spikes(ServerWorld w, Vec3d centre, String model, int count, double ringR, float scale, int delay, int life, boolean middle) {
        List<Prop> list = new ArrayList<>();
        List<Vec3d> spots = new ArrayList<>();
        List<Float> tilt = new ArrayList<>();
        int n = count + (middle ? 1 : 0);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / Math.max(1, count) + rnd(-0.2, 0.2);
            Vec3d at = middle && i == count ? centre : centre.add(Math.cos(a) * ringR, 0, Math.sin(a) * ringR);
            spots.add(at);
            tilt.add((float) rnd(-14, 14));
            list.add(prop(w, model, at.add(0, -3 * scale, 0)));
        }
        run(null, t -> {
            if (t > delay + life) {
                drop(list);
                return true;
            }
            for (int i = 0; i < list.size(); i++) {
                int start = delay + i * 2;
                float sc = (middle && i == list.size() - 1) ? scale * 1.5f : scale;
                if (t < start) list.get(i).pose(spots.get(i).add(0, -3 * sc, 0), i * 47f, 0, tilt.get(i), 0.01f, 0);
                else if (t == start) {
                    list.get(i).pose(spots.get(i).add(0, 0.5 * sc, 0), i * 47f, 0, tilt.get(i), sc, 4);
                    Fx.debris(w, net.minecraft.block.Blocks.STONE.getDefaultState(), spots.get(i).add(0, 0.3, 0), 6, 0.4);
                    Compat.sound(w, spots.get(i), SoundEvents.BLOCK_STONE_BREAK, 1.0f, 0.7f);
                } else if (t == delay + life - 8) list.get(i).pose(spots.get(i).add(0, -3 * sc, 0), i * 47f, 0, tilt.get(i), sc, 8);
                else list.get(i).touched = clock;
            }
            return false;
        });
    }

    /** Props circling a moving centre (a boss, for instance). */
    public static void orbitAround(ServerWorld w, java.util.function.Supplier<Vec3d> centre, String model, int count, double radius, double height, int ticks, double rate, float scale) {
        List<Prop> list = new ArrayList<>();
        for (int i = 0; i < count; i++) list.add(prop(w, model, centre.get()));
        run(null, t -> {
            if (t > ticks) {
                drop(list);
                return true;
            }
            float g = Math.min(ease(t / 10f), ease((ticks - t) / 10f));
            Vec3d c = centre.get();
            for (int i = 0; i < list.size(); i++) {
                double a = t * rate + i * Math.PI * 2 / count;
                list.get(i).aimUp(c.add(Math.cos(a) * radius, height + 0.3 * Math.sin(t * 0.2 + i), Math.sin(a) * radius), new Vec3d(Math.cos(a) * 0.35, 1, Math.sin(a) * 0.35), t * 6f, scale * Math.max(0.01f, g), 1);
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ the flying mini dragon (Kragon: World's End)

    public static final class MiniDragon {
        private static final int BODY = 5, TAIL = 4;
        private final ServerWorld w;
        private final Prop head, wingL, wingR;
        private final List<Prop> body = new ArrayList<>(), tail = new ArrayList<>();
        private Vec3d centre;
        private final double radius;
        private final double height;
        private double theta = rnd(0, Math.PI * 2);
        private final float scale;
        private final Trail embers;

        public MiniDragon(ServerWorld w, String gem, Vec3d centre, float scale) {
            this.w = w;
            this.centre = centre;
            this.scale = scale;
            this.radius = 9.0;
            this.height = 8.5;
            head = prop(w, "dhead_" + gem, centre);
            wingL = prop(w, "dwing_" + gem, centre);
            wingR = prop(w, "dwing_l_" + gem, centre);
            for (int i = 0; i < BODY; i++) body.add(prop(w, "dbody_" + gem, centre));
            for (int i = 0; i < TAIL; i++) tail.add(prop(w, "dtail_" + gem, centre));
            embers = new Trail(w, "mote_" + gem, 7, 2, centre);
        }

        public void moveCentre(Vec3d c) {
            centre = centre.lerp(c, 0.12);
        }

        private Vec3d at(double time) {
            double th = theta + 0.07 * time;
            return centre.add(Math.cos(th) * radius, height + Math.sin(time * 0.13) * 0.9, Math.sin(th) * radius);
        }

        public Vec3d mouth(int t) {
            Vec3d h = at(t), d = at(t + 0.5).subtract(at(t - 0.5)).normalize();
            return h.add(d.multiply(1.4 * scale)).add(0, -0.2 * scale, 0);
        }

        /** @param t ticks since the dragon appeared, @param life total ticks */
        public void tick(int t, int life, Vec3d lookAt) {
            float in = ease(t / 18f), out = ease((life - t) / 14f), g = Math.min(in, out);
            float s = scale * Math.max(0.01f, g);
            double lag = 3.2;
            Vec3d hp = at(t);
            Vec3d hd = lookAt != null ? lookAt.subtract(hp).multiply(0.35).add(at(t + 0.5).subtract(at(t - 0.5)).normalize().multiply(0.65)) : at(t + 0.5).subtract(at(t - 0.5));
            float bank = (float) (14 * Math.sin(t * 0.07));
            head.aimFront(hp, hd, bank, s, s, s, 1);
            embers.update(hp.add(hd.normalize().multiply(1.3 * scale)), 1.7f * Math.max(0.01f, g), 9f); // a ribbon of embers streams from the jaws
            double flap = Math.sin(t * 0.5) * 32 + 8;
            Vec3d wp = at(t - 1.5).add(0, 0.3 * scale, 0);
            Vec3d fwd = at(t - 1.5 + 0.5).subtract(at(t - 1.5 - 0.5)).normalize();
            float yaw = yawOf(fwd);
            wingL.pose(wp, yaw + 90, 0, (float) flap, s * 1.05f, 1);
            wingR.pose(wp, yaw - 90, 0, (float) -flap, s * 1.05f, 1);
            for (int i = 0; i < body.size(); i++) {
                double tt = t - lag * (i + 1);
                body.get(i).aimFront(at(tt), at(tt + 0.5).subtract(at(tt - 0.5)), bank, s, s * (1f - i * 0.04f), s * (1f - i * 0.04f), 1);
            }
            for (int i = 0; i < tail.size(); i++) {
                double tt = t - lag * (BODY + i + 1.2);
                float ts = s * (0.85f - i * 0.16f);
                tail.get(i).aimFront(at(tt), at(tt + 0.5).subtract(at(tt - 0.5)), bank, ts, ts, ts, 1);
            }
        }

        public Vec3d headPos(int t) {
            return at(t);
        }

        public void discard() {
            head.discard();
            wingL.discard();
            wingR.discard();
            drop(body);
            drop(tail);
            embers.discard();
        }
    }

    // ------------------------------------------------------------------ ability scripts (everything that starts with the ability itself)

    /** Called for every ability the moment it starts (gem id, slot 1 = G / blade R, slot 2 = H / blade V). Only the abilities that have 3D spells appear here. */
    public static void activation(ServerPlayerEntity p, String gem, int slot) {
        try {
            ServerWorld w = Compat.world(p);
            Vec3d here = p.getEntityPos();
            switch (gem + ":" + slot) {
                case "godforged:2" -> castCircle(w, here, "godforged", 4.6f, 90);
                case "azure_void:1" -> rift(p, w, Targeting.focus(p, 26));
                case "azure_void:2" -> castCircle(w, here, "azure_void", 4.6f, 60);
                case "umbra:1" -> umbraScythes(p, w);
                case "umbra:2" -> umbraTendrils(p, w);
                case "vitalis:1" -> lotus(p, w, here);
                case "chronos:1" -> grandClock(p, w, Targeting.focus(p, 12).add(0, 0.1, 0)); // the same spot Temporal Prison uses
                case "chronos:2" -> sandClocks(p, w);
                case "tempest:1" -> stormCloud(p, w);
                case "tempest:2" -> castCircle(w, here, "tempest", 4.8f, 70);
                case "mirage:1" -> mirageOrbit(p, w);
                case "mirage:2" -> mirrorBreak(p, w);
                default -> { }
            }
        } catch (Throwable t) {
            GodForged.LOG.error("Could not start the 3D effect for {}:{}", gem, slot, t);
        }
    }

    private static Vec3d forwardOf(float yaw) {
        double a = Math.toRadians(yaw);
        return new Vec3d(-Math.sin(a), 0, Math.cos(a));
    }

    /** Event Horizon: a circle is drawn, a rift tears open with an overshoot, shards and motes spiral in, then it implodes in a burst of shards. */
    private static void rift(ServerPlayerEntity p, ServerWorld w, Vec3d focus) {
        Vec3d c = focus.add(0, 2.4, 0);
        int life = 90;
        castCircle(w, focus, "azure_void", 5.4f, life + 8);
        Prop core = prop(w, "rift_azure_void", c);
        List<Prop> shards = new ArrayList<>(), motes = new ArrayList<>();
        for (int i = 0; i < 8; i++) shards.add(prop(w, "shard_azure_void", c));
        for (int i = 0; i < 10; i++) motes.add(prop(w, "mote_azure_void", c));
        run(p, t -> {
            if (t > life) {
                core.discard();
                drop(shards);
                drop(motes);
                shatter(w, c, "shard_azure_void", 16, 0.75, 0.9f, 14);
                Compat.sound(w, c, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1.6f, 0.5f);
                return true;
            }
            float g = Math.max(0.01f, Math.min(back(t / 18f), ease((life - t) / 8f)));
            core.pose(c, t * 7f, 16f * (float) Math.sin(t * 0.07), t * 3f, 2.8f * g * pulse(t, 0.5, 0.06f), 1);
            for (int i = 0; i < shards.size(); i++) {
                double phase = (t * 0.045 + i * 0.125) % 1.0;                       // each shard spirals in and is swallowed, then reappears outside
                double r = 8.0 * (1 - phase) + 0.6, a = i * 0.8 + t * 0.2 + phase * 5.0;
                Vec3d pos = c.add(Math.cos(a) * r, Math.sin(i * 1.7 + t * 0.1) * 1.6 * (1 - phase), Math.sin(a) * r);
                shards.get(i).aimUp(pos, c.subtract(pos), t * 9f, 0.6f * (float) (0.3 + 0.7 * (1 - phase)) * g, 1);
            }
            for (int i = 0; i < motes.size(); i++) {                                // a faster inner swirl of sparks
                double phase = (t * 0.08 + i * 0.1) % 1.0;
                double r = 5.0 * (1 - phase) + 0.4, a = -i * 0.63 - t * 0.35 - phase * 6.0;
                motes.get(i).pose(c.add(Math.cos(a) * r, (phase - 0.5) * 1.4, Math.sin(a) * r), t * 20f, t * 11f, 0, 1.3f * (1f - (float) phase) * g, 1);
            }
            return false;
        });
    }

    /** Two scythes cross in front of the caster, each followed by a crescent after-image; shadow wisps spiral up with ribbons behind them. */
    private static void umbraScythes(ServerPlayerEntity p, ServerWorld w) {
        castCircle(w, p.getEntityPos(), "umbra", 4.2f, 46);
        Prop a = prop(w, "claw_umbra", p.getEntityPos()), b = prop(w, "claw_umbra", p.getEntityPos());
        Prop ca = prop(w, "crescent_umbra", p.getEntityPos()), cb = prop(w, "crescent_umbra", p.getEntityPos());
        List<Prop> wisps = new ArrayList<>();
        List<Trail> trails = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            wisps.add(prop(w, "wisp_umbra", p.getEntityPos()));
            trails.add(new Trail(w, "mote_umbra", 4, 2, p.getEntityPos()));
        }
        run(p, t -> {
            if (t > 36 || !p.isAlive()) {
                a.discard();
                b.discard();
                ca.discard();
                cb.discard();
                drop(wisps);
                for (Trail tr : trails) tr.discard();
                return true;
            }
            float k = ease(t / 14f), fade = t > 28 ? Math.max(0.01f, 1f - (t - 28) / 8f) : 1f;
            float grow = Math.min(1f, back(t / 7f));
            Vec3d f = forward(p), at = p.getEntityPos().add(0, 1.4, 0).add(f.multiply(1.8));
            float yaw = p.getYaw();
            float sweep = -62f + 124f * k;
            a.pose(at, yaw, 0, sweep, 2.2f * fade * grow, 1);                    // the scythes cross in front of the caster
            b.pose(at, yaw, 0, -sweep, 2.2f * fade * grow, 1);
            float lag = -62f + 124f * ease(Math.max(0, t - 3) / 14f);            // a crescent after-image trails each blade
            ca.pose(at.add(0, 0.3, 0), yaw, 0, lag - 55f, 2.5f * fade * Math.min(1f, t / 4f), 1);
            cb.pose(at.add(0, 0.3, 0), yaw, 0, -lag + 55f, 2.5f * fade * Math.min(1f, t / 4f), 1);
            for (int i = 0; i < wisps.size(); i++) {
                double ang = t * 0.4 + i * Math.PI / 2, r = 2.3 - t * 0.02;
                Vec3d pos = p.getEntityPos().add(Math.cos(ang) * r, 0.5 + t * 0.075 + 0.35 * i, Math.sin(ang) * r);
                wisps.get(i).aimUp(pos, new Vec3d(-Math.sin(ang), 0.5, Math.cos(ang)), 0, 1.0f * fade, 1);
                trails.get(i).update(pos, 0.9f * fade, 14f);
            }
            return false;
        });
    }

    /** Thorned tendrils whip up out of the ground in a spiral order around the caster, swaying like living things; wisps circle with ribbons. */
    private static void umbraTendrils(ServerPlayerEntity p, ServerWorld w) {
        Vec3d base = p.getEntityPos();
        castCircle(w, base, "umbra", 5.0f, 72);
        List<Prop> vines = new ArrayList<>(), wisps = new ArrayList<>();
        List<Trail> trails = new ArrayList<>();
        for (int i = 0; i < 8; i++) vines.add(prop(w, "tendril_umbra", base));
        for (int i = 0; i < 3; i++) {
            wisps.add(prop(w, "wisp_umbra", base));
            trails.add(new Trail(w, "mote_umbra", 4, 2, base));
        }
        run(p, t -> {
            if (t > 68) {
                drop(vines);
                drop(wisps);
                for (Trail tr : trails) tr.discard();
                return true;
            }
            for (int i = 0; i < vines.size(); i++) {
                double ang = i * Math.PI / 4 + 0.3;
                float g = t < i * 2 ? 0.01f : Math.max(0.01f, Math.min(back((t - i * 2) / 10f), ease((68 - t) / 10f)));
                double r = 3.3 + (i % 2) * 1.2;
                Vec3d pos = base.add(Math.cos(ang) * r, 0.95 * 1.7 * g + 0.05, Math.sin(ang) * r);
                float whip = (float) (Math.sin(t * 0.42 + i) * 16 + Math.sin(t * 0.9 + i * 2) * 5);   // restless, never still
                vines.get(i).pose(pos, (float) Math.toDegrees(-ang) + 90, whip, whip * 0.5f, 1.8f * g, 1);
            }
            for (int i = 0; i < wisps.size(); i++) {
                double ang = t * 0.33 + i * Math.PI * 2 / 3;
                Vec3d pos = base.add(Math.cos(ang) * 2.4, 1.3 + 0.6 * Math.sin(t * 0.2 + i), Math.sin(ang) * 2.4);
                wisps.get(i).aimUp(pos, new Vec3d(-Math.sin(ang), 0.2, Math.cos(ang)), 0, 1.2f, 1);
                trails.get(i).update(pos, 1.0f, 12f);
            }
            return false;
        });
    }

    /** A lotus blooms under the caster from a glowing circle; petals open with an overshoot, leaves and motes spiral upward, and it scatters leaves at the end. */
    private static void lotus(ServerPlayerEntity p, ServerWorld w, Vec3d at) {
        castCircle(w, at, "vitalis", 4.4f, 70);
        Prop flower = prop(w, "bloom_vitalis", at);
        List<Prop> leaves = new ArrayList<>(), motes = new ArrayList<>();
        for (int i = 0; i < 6; i++) leaves.add(prop(w, "leaf_vitalis", at));
        for (int i = 0; i < 8; i++) motes.add(prop(w, "mote_vitalis", at));
        run(p, t -> {
            if (t > 66) {
                flower.discard();
                drop(leaves);
                drop(motes);
                shatter(w, p.getEntityPos().add(0, 1.2, 0), "leaf_vitalis", 10, 0.3, 0.8f, 16);
                return true;
            }
            float g = Math.max(0.01f, Math.min(back(t / 14f), ease((66 - t) / 8f)));
            Vec3d c = p.getEntityPos();
            flower.pose(c.add(0, 0.05, 0), t * 2.4f, 0, 0, 3.9f * g * pulse(t, 0.25, 0.04f), 1);
            for (int i = 0; i < leaves.size(); i++) {
                double a = t * 0.17 + i * Math.PI / 3, rr = 2.5 + 0.5 * Math.sin(t * 0.2 + i);
                leaves.get(i).aimUp(c.add(Math.cos(a) * rr, 0.6 + t * 0.035 + 0.2 * i, Math.sin(a) * rr), new Vec3d(-Math.sin(a), 0.6, Math.cos(a)), t * 5f, 0.95f * g, 1);
            }
            for (int i = 0; i < motes.size(); i++) {
                double phase = (t * 0.03 + i * 0.125) % 1.0, a = i * 0.9 + t * 0.12;
                motes.get(i).pose(c.add(Math.cos(a) * (1.2 + phase * 1.6), 0.2 + phase * 3.4, Math.sin(a) * (1.2 + phase * 1.6)), t * 9f, 0, 0, 1.2f * (float) Math.sin(Math.PI * phase) * g, 1);
            }
            return false;
        });
    }

    /** A grand clock forms over the target area inside a turning circle; its hands accelerate faster and faster, gears orbit it, and it chimes and bursts into cogs. */
    private static void grandClock(ServerPlayerEntity p, ServerWorld w, Vec3d focus) {
        Vec3d c = focus.add(0, 7.5, 0);
        Vec3d to = p.getEntityPos().subtract(c);
        float yaw = yawOf(new Vec3d(to.x, 0, to.z));
        int life = 160;
        castCircle(w, focus, "chronos", 6.2f, life + 6);
        Prop face = prop(w, "clock_chronos", c), hour = prop(w, "hand_chronos", c), minute = prop(w, "hand_chronos", c), second = prop(w, "hand_chronos", c);
        List<Prop> gears = new ArrayList<>();
        for (int i = 0; i < 4; i++) gears.add(prop(w, "gear_chronos", c));
        Vec3d right = new Vec3d(Math.cos(Math.toRadians(yaw)), 0, Math.sin(Math.toRadians(yaw)));
        run(p, t -> {
            if (t > life) {
                face.discard();
                hour.discard();
                minute.discard();
                second.discard();
                drop(gears);
                shatter(w, c, "gear_chronos", 10, 0.6, 1.1f, 18);
                shatter(w, c, "mote_chronos", 14, 0.85, 0.9f, 16);
                return true;
            }
            float g = Math.max(0.01f, Math.min(back(t / 20f), ease((life - t) / 8f)));
            float chime = t > life - 16 ? 1f + 0.1f * (float) Math.sin((t - (life - 16)) * 1.3) : 1f;
            float s = 3.6f * g * chime;
            Vec3d front = forwardOf(yaw).multiply(0.16 * s);
            face.pose(c, yaw, 0, 0, s, 1);
            // time speeds up: each hand starts slowly and accelerates
            hour.pose(c.add(front), yaw, 0, -(t * 0.9f + t * t * 0.02f), s * 0.62f, s * 0.62f, s * 0.62f, 1);
            minute.pose(c.add(front.multiply(1.5)), yaw, 0, -(t * 5f + t * t * 0.12f), s * 0.9f, s * 0.9f, s * 0.9f, 1);
            second.pose(c.add(front.multiply(2.0)), yaw, 0, -(t * 20f + t * t * 0.4f), s * 0.95f, s * 0.95f, s * 0.35f, 1);
            for (int i = 0; i < gears.size(); i++) {
                double a = t * 0.05 + i * Math.PI / 2, rr = 5.6 * s / 3.6;
                Vec3d pos = c.add(right.multiply(Math.cos(a) * rr)).add(0, Math.sin(a) * rr, 0).add(front.multiply(0.4));
                gears.get(i).pose(pos, yaw, 0, t * (i % 2 == 0 ? 7f : -7f), 0.8f * g, 1);
            }
            if (t == life - 14) {
                Compat.sound(w, focus, SoundEvents.BLOCK_BELL_USE, 2.5f, 0.6f);
                Compat.sound(w, focus, SoundEvents.BLOCK_BELL_RESONATE, 2.0f, 0.5f);
            }
            return false;
        });
    }

    /** Two small hourglasses drift around the caster for four seconds, each turning over now and then with a ribbon of sand-glints behind it. */
    private static void sandClocks(ServerPlayerEntity p, ServerWorld w) {
        int life = 80;
        List<Prop> glasses = new ArrayList<>();
        List<Trail> trails = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            glasses.add(prop(w, "hourglass_chronos", p.getEntityPos()));
            trails.add(new Trail(w, "mote_chronos", 5, 2, p.getEntityPos()));
        }
        run(p, t -> {
            if (t > life || !p.isAlive()) {
                for (int i = 0; i < glasses.size(); i++) {
                    shatter(w, glasses.get(i).alive() ? p.getEntityPos().add(0, 1.4, 0) : p.getEntityPos(), "mote_chronos", 6, 0.22, 0.7f, 10);
                    glasses.get(i).discard();
                    trails.get(i).discard();
                }
                return true;
            }
            float g = Math.max(0.01f, Math.min(back(t / 10f), ease((life - t) / 8f)));
            for (int i = 0; i < glasses.size(); i++) {
                double a = t * 0.14 + i * Math.PI;
                Vec3d pos = p.getEntityPos().add(Math.cos(a) * 1.8, 1.4 + 0.2 * Math.sin(t * 0.22 + i * 2), Math.sin(a) * 1.8);
                int tt = t + i * 13, turns = tt / 26, ph = tt % 26;
                float roll = turns * 180f + (ph < 9 ? 180f * ease(ph / 9f) : 0f);   // it turns over every 1.3 s
                glasses.get(i).pose(pos, (float) Math.toDegrees(-a) + 90, 0, roll, 0.58f * g, 1);
                trails.get(i).update(pos, 0.9f * g, 10f);
            }
            return false;
        });
    }

    /** A storm gathers overhead from a circle on the ground: a churning cloud, crackling orbs with ribbons, and flickers of lightning. */
    private static void stormCloud(ServerPlayerEntity p, ServerWorld w) {
        castCircle(w, p.getEntityPos(), "tempest", 4.2f, 48);
        Prop cloud = prop(w, "stormcloud_tempest", p.getEntityPos());
        List<Prop> orbs = new ArrayList<>();
        List<Trail> trails = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            orbs.add(prop(w, "orb_tempest", p.getEntityPos()));
            trails.add(new Trail(w, "mote_tempest", 4, 2, p.getEntityPos()));
        }
        run(p, t -> {
            int life = 210;
            if (t > life || !p.isAlive()) {
                cloud.discard();
                drop(orbs);
                for (Trail tr : trails) tr.discard();
                return true;
            }
            float g = Math.max(0.01f, Math.min(back(t / 16f), ease((life - t) / 12f)));
            Vec3d c = p.getEntityPos();
            cloud.pose(c.add(0, 7.5 + 0.3 * Math.sin(t * 0.1), 0), t * 1.4f, 0, 0, 3.6f * g * pulse(t, 0.3, 0.05f), 1);
            for (int i = 0; i < orbs.size(); i++) {
                double a = t * 0.2 + i * Math.PI * 2 / 3;
                Vec3d pos = c.add(Math.cos(a) * 2.2, 1.4 + 0.5 * Math.sin(t * 0.17 + i), Math.sin(a) * 2.2);
                orbs.get(i).pose(pos, t * 12f, t * 7f, 0, 0.55f * g * pulse(t + i * 3, 0.9, 0.2f), 1);
                trails.get(i).update(pos, 0.9f * g, 16f);
            }
            if (t > 20 && t % 11 == 0 && t < life - 10) {                     // a flicker of lightning somewhere around the caster
                double a = rnd(0, Math.PI * 2), r = rnd(3, 6);
                bolt(w, c.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            }
            return false;
        });
    }

    /** Lightning that strikes a point: a tall bolt model for a few ticks that stutters like a real flash (also called by Tempest's strikes). */
    public static void bolt(ServerWorld w, Vec3d at) {
        Prop b = prop(w, "bolt_tempest", at.add(0, 3.4, 0));
        float yaw = (float) rnd(0, 360);
        run(null, t -> {
            if (t > 6) {
                b.discard();
                return true;
            }
            float flick = (t == 2 || t == 5) ? 0.35f : 1f;                    // a double flash
            float s = 2.6f * flick;
            b.pose(at.add(0, 3.2, 0), yaw, 0, 0, s, s * (t == 0 ? 0.4f : 1f), s, 0);
            return false;
        });
    }

    /** Mirror shards circle the caster inside a circle of light, each with a glinting ribbon. */
    private static void mirageOrbit(ServerPlayerEntity p, ServerWorld w) {
        castCircle(w, p.getEntityPos(), "mirage", 3.8f, 44);
        List<Prop> shards = new ArrayList<>();
        List<Trail> trails = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            shards.add(prop(w, "shard_mirage", p.getEntityPos()));
            trails.add(new Trail(w, "mote_mirage", 3, 2, p.getEntityPos()));
        }
        run(p, t -> {
            if (t > 300 || !p.isAlive()) {
                drop(shards);
                for (Trail tr : trails) tr.discard();
                return true;
            }
            float g = Math.max(0.01f, Math.min(back(t / 14f), ease((300 - t) / 12f)));
            for (int i = 0; i < shards.size(); i++) {
                double a = t * 0.1 + i * Math.PI / 2;
                Vec3d pos = p.getEntityPos().add(Math.cos(a) * 2.3, 1.2 + 0.25 * Math.sin(t * 0.13 + i), Math.sin(a) * 2.3);
                shards.get(i).aimUp(pos, new Vec3d(Math.cos(a) * 0.4, 1, Math.sin(a) * 0.4), t * 5f, 0.9f * g, 1);
                trails.get(i).update(pos, 0.8f * g, 8f);
            }
            return false;
        });
    }

    /** A copy of the caster steps out of a mirror: the pane flashes, cracks and bursts into shards. */
    public static void mirrorFlash(ServerWorld w, Vec3d at, float yaw) {
        Prop m = prop(w, "mirror_mirage", at.add(0, 1.0, 0));
        run(null, t -> {
            if (t > 14) {
                m.discard();
                shatter(w, at.add(0, 1.2, 0), "shard_mirage", 8, 0.28, 0.5f, 12);
                shatter(w, at.add(0, 1.2, 0), "mote_mirage", 6, 0.2, 0.7f, 10);
                return true;
            }
            float g = t < 8 ? back(t / 6f) : Math.max(0.01f, 1f - (t - 8) / 6f);
            m.pose(at.add(0, 1.1, 0), yaw, 0, 0, 1.15f * Math.max(0.01f, g), 1);
            return false;
        });
    }

    /** Reality Break: a huge mirror rises in front of the caster, ripples, cracks wider and wider and shatters outward in a storm of shards. */
    private static void mirrorBreak(ServerPlayerEntity p, ServerWorld w) {
        Vec3d f = forward(p), c = p.getEntityPos().add(f.multiply(5.5)).add(0, 3.3, 0);
        float yaw = p.getYaw() + 180f;
        castCircle(w, p.getEntityPos(), "mirage", 5.0f, 34);
        Prop m = prop(w, "mirror_mirage", c);
        run(p, t -> {
            if (t > 26) {
                m.discard();
                shatter(w, c, "shard_mirage", 26, 0.9, 1.5f, 18);
                shatter(w, c, "mote_mirage", 20, 1.1, 1.0f, 16);
                shatter(w, p.getEntityPos().add(0, 1.2, 0), "shard_mirage", 14, 0.55, 0.9f, 16);
                decalRing(w, p.getEntityPos(), "ring_mirage", 2f, 14f, 10, 6);
                Compat.sound(w, c, SoundEvents.BLOCK_GLASS_BREAK, 2.6f, 0.6f);
                Compat.sound(w, c, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 2.4f, 0.5f);
                return true;
            }
            float g = Math.max(0.01f, back(t / 9f));
            float ripple = t < 16 ? 1f + 0.05f * (float) Math.sin(t * 1.1) : 1f;
            float shiver = t > 16 ? (float) Math.sin(t * 5.0) * (1.5f + (t - 16) * 0.35f) : 0f;   // the cracks widen: it trembles harder
            m.pose(c, yaw + shiver, 0, shiver, 3.2f * g * ripple, 1);
            return false;
        });
    }

    // ------------------------------------------------------------------ event-driven helpers used by the ability classes

    /** A tracked strike (meteor, lightning spear): create it, pose it every tick as it flies, discard when it lands. */
    public static Prop strike(ServerWorld w, String model, Vec3d start) {
        return prop(w, model, start);
    }
}
