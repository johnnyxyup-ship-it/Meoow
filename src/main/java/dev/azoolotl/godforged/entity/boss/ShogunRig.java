package dev.azoolotl.godforged.entity.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.effect.Disp;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Last Shogun's body: your Blockbench model, converted to one item model per bone (data/godforged/shogun_rig.json plus
 * models/item/shogun/*), shown as display entities that follow the boss and are posed every other tick from the bone
 * hierarchy and the animation keyframes. Nothing here needs a client-side mod.
 */
public final class ShogunRig {
    private record Key(double t, float[] v) {}

    private static final class Track {
        List<Key> rotation, position, scale;
    }

    private static final class Anim {
        double length;
        boolean loop;
        final Map<String, Track> tracks = new HashMap<>();
    }

    private static final class PartDef {
        String model;
        float[] center, origin, rot;
        boolean extra;
    }

    private static final class BoneDef {
        String name;
        int parent = -1;
        float[] pivot, rot;
        final List<PartDef> parts = new ArrayList<>();
    }

    private static final List<BoneDef> BONES = new ArrayList<>();
    private static final Map<String, Anim> ANIMS = new HashMap<>();
    private static float[] root = {0, 0, 0};
    private static boolean loaded;

    static {
        try (InputStream in = ShogunRig.class.getResourceAsStream("/data/godforged/shogun_rig.json")) {
            if (in == null) throw new IllegalStateException("shogun_rig.json is missing from the jar");
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            root = floats(o.getAsJsonObject("scale_ref").getAsJsonArray("root_pivot"));
            Map<String, Integer> index = new HashMap<>();
            for (JsonElement je : o.getAsJsonArray("bones")) {
                JsonObject b = je.getAsJsonObject();
                BoneDef def = new BoneDef();
                def.name = b.get("name").getAsString();
                def.pivot = floats(b.getAsJsonArray("pivot"));
                def.rot = floats(b.getAsJsonArray("rot"));
                if (!b.get("parent").isJsonNull()) def.parent = index.get(b.get("parent").getAsString());
                for (JsonElement pe : b.getAsJsonArray("parts")) {
                    PartDef p = new PartDef();
                    p.model = pe.getAsJsonObject().get("model").getAsString();
                    p.center = floats(pe.getAsJsonObject().getAsJsonArray("center"));
                    def.parts.add(p);
                }
                for (JsonElement pe : b.getAsJsonArray("extras")) {
                    JsonObject po = pe.getAsJsonObject();
                    PartDef p = new PartDef();
                    p.extra = true;
                    p.model = po.get("model").getAsString();
                    p.center = floats(po.getAsJsonArray("center"));
                    p.origin = floats(po.getAsJsonArray("origin"));
                    p.rot = floats(po.getAsJsonArray("rot"));
                    def.parts.add(p);
                }
                index.put(def.name, BONES.size());
                BONES.add(def);
            }
            for (Map.Entry<String, JsonElement> ae : o.getAsJsonObject("animations").entrySet()) {
                JsonObject a = ae.getValue().getAsJsonObject();
                Anim an = new Anim();
                an.length = a.get("length").getAsDouble();
                an.loop = a.get("loop").getAsBoolean();
                for (Map.Entry<String, JsonElement> te : a.getAsJsonObject("tracks").entrySet()) {
                    Track tr = new Track();
                    JsonObject to = te.getValue().getAsJsonObject();
                    tr.rotation = keys(to.getAsJsonArray("rotation"));
                    tr.position = keys(to.getAsJsonArray("position"));
                    tr.scale = keys(to.getAsJsonArray("scale"));
                    an.tracks.put(te.getKey(), tr);
                }
                ANIMS.put(ae.getKey(), an);
            }
            loaded = true;
        } catch (Exception ex) {
            GodForged.LOG.error("The Last Shogun's rig could not be loaded; he will use the plain humanoid model instead", ex);
        }
    }

    private static float[] floats(JsonArray a) {
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }

    private static List<Key> keys(JsonArray a) {
        if (a == null) return null;
        List<Key> out = new ArrayList<>();
        for (JsonElement e : a) {
            JsonArray row = e.getAsJsonArray();
            out.add(new Key(row.get(0).getAsDouble(), floats(row.get(1).getAsJsonArray())));
        }
        return out;
    }

    public static boolean available() {
        return loaded;
    }

    // ------------------------------------------------------------------ instance

    private static final class Obj {
        PartDef def;
        int bone;
        DisplayEntity.ItemDisplayEntity entity;
    }

    private final List<Obj> objs = new ArrayList<>();
    private String base = "idle", over;
    private double baseT, overT;
    private boolean overHold, first = true;

    private ShogunRig() {}

    public static ShogunRig create(ServerWorld w, Vec3d pos) {
        if (!loaded) return null;
        ShogunRig rig = new ShogunRig();
        for (int i = 0; i < BONES.size(); i++) {
            for (PartDef pd : BONES.get(i).parts) {
                Obj o = new Obj();
                o.def = pd;
                o.bone = i;
                o.entity = Disp.spawn(w, pos, pd.model, 4, 2, 2);
                if (o.entity != null) rig.objs.add(o);
            }
        }
        if (rig.objs.isEmpty()) return null;
        return rig;
    }

    public boolean intact() {
        for (Obj o : objs) if (o.entity == null || o.entity.isRemoved()) return false;
        return true;
    }

    public void base(String name) {
        if (!name.equals(base) && ANIMS.containsKey(name)) {
            base = name;
            baseT = 0;
        }
    }

    public String base() {
        return base;
    }

    /** Plays a one-shot animation over the base loop (blended in and out). With hold the last pose stays. */
    public void once(String name, boolean hold) {
        if (!ANIMS.containsKey(name)) return;
        over = name;
        overT = 0;
        overHold = hold;
    }

    public boolean playing() {
        return over != null;
    }

    private static float[] sample(List<Key> keys, double t, float[] def) {
        if (keys == null || keys.isEmpty()) return def;
        if (t <= keys.get(0).t()) return keys.get(0).v();
        for (int i = 1; i < keys.size(); i++) {
            Key a = keys.get(i - 1), b = keys.get(i);
            if (t <= b.t()) {
                float k = (float) ((t - a.t()) / Math.max(1e-6, b.t() - a.t()));
                return new float[]{a.v()[0] + (b.v()[0] - a.v()[0]) * k, a.v()[1] + (b.v()[1] - a.v()[1]) * k, a.v()[2] + (b.v()[2] - a.v()[2]) * k};
            }
        }
        return keys.get(keys.size() - 1).v();
    }

    private static final float[] ZERO = {0, 0, 0}, ONE = {1, 1, 1};

    private static float[] lerp(float[] a, float[] b, float k) {
        return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
    }

    private float[] channel(String bone, String ch, float[] def, double bt, double ot, float weight) {
        Anim ba = ANIMS.get(base);
        Track bt0 = ba == null ? null : ba.tracks.get(bone);
        float[] v = def;
        if (bt0 != null) v = sample("rotation".equals(ch) ? bt0.rotation : "position".equals(ch) ? bt0.position : bt0.scale, bt, def);
        if (over != null) {
            Anim oa = ANIMS.get(over);
            Track ot0 = oa == null ? null : oa.tracks.get(bone);
            List<Key> ks = ot0 == null ? null : "rotation".equals(ch) ? ot0.rotation : "position".equals(ch) ? ot0.position : ot0.scale;
            if (ks != null && !ks.isEmpty()) v = lerp(v, sample(ks, ot, def), weight);
        }
        return v;
    }

    /** @param dt seconds since the last call, @param k model pixels to blocks */
    public void update(Vec3d pos, float yawDeg, double k, double dt, int interp) {
        Anim ba = ANIMS.get(base);
        baseT += dt;
        if (ba != null) baseT = ba.loop ? baseT % ba.length : Math.min(baseT, ba.length);
        float weight = 0;
        if (over != null) {
            Anim oa = ANIMS.get(over);
            overT += dt;
            if (oa == null || (!overHold && overT >= oa.length)) {
                over = null;
            } else {
                double t = Math.min(overT, oa.length);
                weight = (float) Math.min(1.0, t / 0.12);
                if (!overHold) weight = (float) Math.min(weight, Math.max(0, (oa.length - t) / 0.18));
            }
        }
        Matrix4f[] g = new Matrix4f[BONES.size()];
        for (int i = 0; i < BONES.size(); i++) {
            BoneDef b = BONES.get(i);
            float[] rot = channel(b.name, "rotation", ZERO, baseT, overT, weight);
            float[] ps = channel(b.name, "position", ZERO, baseT, overT, weight);
            float[] sc = channel(b.name, "scale", ONE, baseT, overT, weight);
            Matrix4f local = new Matrix4f()
                    .translate(b.pivot[0], b.pivot[1], b.pivot[2])
                    .translate(ps[0], ps[1], ps[2])
                    .rotateZYX((float) Math.toRadians(b.rot[2] + rot[2]), (float) Math.toRadians(b.rot[1] + rot[1]), (float) Math.toRadians(b.rot[0] + rot[0]))
                    .scale(sc[0], sc[1], sc[2])
                    .translate(-b.pivot[0], -b.pivot[1], -b.pivot[2]);
            g[i] = b.parent < 0 ? local : new Matrix4f(g[b.parent]).mul(local);
        }
        Matrix4f baseM = new Matrix4f().rotateY((float) (Math.PI - Math.toRadians(yawDeg))).scale((float) k).translate(-root[0], 0, -root[2]);
        int step = first ? 0 : interp;
        for (Obj o : objs) {
            if (o.entity == null || o.entity.isRemoved()) continue;
            Matrix4f m = new Matrix4f(baseM).mul(g[o.bone]);
            PartDef d = o.def;
            if (d.extra) {
                m.translate(d.origin[0], d.origin[1], d.origin[2])
                        .rotateZYX((float) Math.toRadians(d.rot[2]), (float) Math.toRadians(d.rot[1]), (float) Math.toRadians(d.rot[0]))
                        .translate(d.center[0] - d.origin[0], d.center[1] - d.origin[1], d.center[2] - d.origin[2]);
            } else {
                m.translate(d.center[0], d.center[1], d.center[2]);
            }
            m.scale(16f); // the item model is 1 unit = 1 block = 16 px; everything above was worked out in pixels
            o.entity.setPosition(pos.x, pos.y, pos.z);
            Disp.set(o.entity, m, step);
        }
        first = false;
    }

    public void discard() {
        for (Obj o : objs) Disp.discard(o.entity);
        objs.clear();
    }
}
