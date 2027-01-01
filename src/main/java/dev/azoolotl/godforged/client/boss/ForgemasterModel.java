package dev.azoolotl.godforged.client.boss;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.entity.boss.ForgemasterEntity;
import net.minecraft.client.model.*;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Detailed procedural model of the First Forgemaster (about 200 cuboids).
 *
 * <ul>
 *   <li>Body: chest, abdomen, pelvis, front/back plates, gorget, belt, rune plates, a caged two-part core,
 *       a three-panel cape, five tassets and a tapering energy tail instead of legs.</li>
 *   <li>Head: skull, jaw, brow, helm, faceplate, crest, two horns and a five-spike crown.</li>
 *   <li>Arms: shoulder, upper arm, pauldron with spike, elbow, forearm, vambrace, hand with thumb and three fingers.</li>
 *   <li>Floating: halo with rays, three runed rings, six crystal clusters, six shards, six armour plates, six wing blades.</li>
 * </ul>
 * Phase 1 wears all armour, phase 2 keeps broken pieces and shows fragments, phase 3 is the bare radiant form with
 * wings. Poses come from the synced attack id, state and phase; state changes (awakening, transition, death) tear
 * the armour apart or assemble it.
 */
public class ForgemasterModel extends EntityModel<ForgemasterRenderState> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(GodForged.id("forgemaster"), "main");

    // ------------------------------------------------------------------ model construction

    /** Packs each cuboid's UV net into one of four 128x128 quadrants of the 256x256 texture. */
    private static final class Pack {
        final int[] cx = new int[4], cy = new int[4], rh = new int[4];

        int[] next(int q, float w, float h, float d) {
            int nw = (int) Math.ceil(2 * (d + w)), nh = (int) Math.ceil(d + h);
            if (cx[q] + nw > 128) {
                cx[q] = 0;
                cy[q] += rh[q];
                rh[q] = 0;
            }
            if (cy[q] + nh > 128) cy[q] = Math.max(0, 128 - nh); // out of room: reuse texels instead of failing
            int u = (q % 2) * 128 + cx[q], v = (q / 2) * 128 + cy[q];
            cx[q] += nw;
            rh[q] = Math.max(rh[q], nh);
            return new int[]{u, v};
        }
    }

    private static final int WHITE = 0, DARK = 1, GOLD = 2, VIOLET = 3;
    private static Pack pack;

    private static ModelPartData box(ModelPartData parent, String name, int q, float x, float y, float z, float w, float h, float d,
                                     float px, float py, float pz, float pitch, float yaw, float roll, boolean mirror) {
        int[] uv = pack.next(q, w, h, d);
        ModelPartBuilder b = ModelPartBuilder.create().uv(uv[0], uv[1]);
        if (mirror) b = b.mirrored();
        b = b.cuboid(x, y, z, w, h, d);
        return parent.addChild(name, b, ModelTransform.of(px, py, pz, pitch, yaw, roll));
    }

    private static ModelPartData group(ModelPartData parent, String name, float px, float py, float pz) {
        return parent.addChild(name, ModelPartBuilder.create(), ModelTransform.origin(px, py, pz));
    }

    private static void ring(ModelPartData root, String name, float radius, int segments, float tilt, int runeBlocks) {
        ModelPartData ring = root.addChild(name, ModelPartBuilder.create(), ModelTransform.of(0, 8, 0, tilt, 0, 0));
        float len = (float) (2 * radius * Math.sin(Math.PI / segments)) + 0.5f;
        for (int i = 0; i < segments; i++) {
            double a = i * 2 * Math.PI / segments;
            box(ring, name + i, GOLD, -len / 2, -0.6f, -0.6f, len, 1.2f, 1.2f,
                    (float) (Math.cos(a) * radius), 0, (float) (Math.sin(a) * radius), 0, (float) (-(a + Math.PI / 2)), 0, false);
        }
        for (int i = 0; i < runeBlocks; i++) { // chunky rune stones set into the ring
            double a = i * 2 * Math.PI / runeBlocks;
            box(ring, name + "r" + i, VIOLET, -1.5f, -1.5f, -1.5f, 3, 3, 3,
                    (float) (Math.cos(a) * radius), 0, (float) (Math.sin(a) * radius), 0, (float) (-(a + Math.PI / 2)), 0, false);
        }
    }

    public static TexturedModelData getTexturedModelData() {
        pack = new Pack();
        ModelData md = new ModelData();
        ModelPartData root = md.getRoot();
        ModelPartData body = group(root, "body", 0, 8, 0);
        ModelPartData head = group(body, "head", 0, -8, 0);
        box(head, "skull", WHITE, -4, -8, -4, 8, 8, 8, 0, 0, 0, 0, 0, 0, false); // MUST be first: the face texture (eyes) lives at uv 0,0

        // ---- head
        box(head, "jaw", DARK, -3, 0, -3.6f, 6, 2, 6.6f, 0, 0, 0, 0, 0, 0, false);
        box(head, "brow", DARK, -4.3f, -6.8f, -4.6f, 8.6f, 1.3f, 1, 0, 0, 0, 0, 0, 0, false);
        box(head, "helm", WHITE, -4.7f, -9.2f, -4.7f, 9.4f, 5.2f, 9.4f, 0, 0, 0, 0, 0, 0, false);
        box(head, "faceplate", GOLD, -3.4f, -5.6f, -5.2f, 6.8f, 5.6f, 1, 0, 0, 0, 0, 0, 0, false);
        box(head, "crest", GOLD, -0.7f, -13.8f, -5.6f, 1.4f, 5, 11.2f, 0, 0, 0, 0, 0, 0, false);
        box(head, "hornL", GOLD, -0.8f, -6.6f, -0.8f, 1.6f, 6.6f, 1.6f, -4.7f, -7, 0, 0, 0, 0.55f, false);
        box(head, "hornR", GOLD, -0.8f, -6.6f, -0.8f, 1.6f, 6.6f, 1.6f, 4.7f, -7, 0, 0, 0, -0.55f, true);
        for (int i = 0; i < 5; i++) { // crown of spikes fanned behind the head
            double a = Math.toRadians(-64 + 32 * i);
            box(head, "crown" + i, GOLD, -0.6f, -5.8f, -0.6f, 1.2f, 5.8f, 1.2f,
                    (float) (Math.sin(a) * 5.6), -7.5f, (float) (3.0 + Math.cos(a) * 1.6), 0.4f, 0, (float) (a * 0.5), false);
        }

        // ---- torso
        box(body, "chest", WHITE, -6.5f, -8, -3.8f, 13, 10, 7.6f, 0, 0, 0, 0, 0, 0, false);
        box(body, "abdomen", DARK, -4.5f, 2, -2.8f, 9, 6, 5.6f, 0, 0, 0, 0, 0, 0, false);
        box(body, "pelvis", WHITE, -5.2f, 8, -3.2f, 10.4f, 4, 6.4f, 0, 0, 0, 0, 0, 0, false);
        box(body, "plateFront", WHITE, -7, -8.6f, -4.7f, 14, 8, 1.2f, 0, 0, 0, 0, 0, 0, false);
        box(body, "plateBack", WHITE, -6.8f, -8.2f, 3.5f, 13.6f, 9, 1.2f, 0, 0, 0, 0, 0, 0, false);
        box(body, "gorget", GOLD, -4.7f, -9.4f, -3.3f, 9.4f, 2.2f, 6.6f, 0, 0, 0, 0, 0, 0, false);
        box(body, "belt", GOLD, -5.7f, 7, -3.7f, 11.4f, 1.8f, 7.4f, 0, 0, 0, 0, 0, 0, false);
        box(body, "runeL", VIOLET, -1.2f, -6, -0.3f, 2.4f, 5, 0.6f, -4.4f, 0, -3.95f, 0, 0, 0, false);
        box(body, "runeR", VIOLET, -1.2f, -6, -0.3f, 2.4f, 5, 0.6f, 4.4f, 0, -3.95f, 0, 0, 0, false);
        // caged core: two nested cubes and four bars that swing open when the core is exposed
        ModelPartData core = group(body, "core", 0, -3, -4.4f);
        box(core, "core1", VIOLET, -2, -2, -1, 4, 4, 2, 0, 0, 0, 0, 0, 0, false);
        box(core, "core2", VIOLET, -1.2f, -1.2f, -1.2f, 2.4f, 2.4f, 2.4f, 0, 0, -0.5f, 0, 0, 0, false);
        box(core, "cageT", GOLD, -2.8f, -0.4f, -0.6f, 5.6f, 0.8f, 1.2f, 0, -3.2f, -0.2f, 0, 0, 0, false);
        box(core, "cageB", GOLD, -2.8f, -0.4f, -0.6f, 5.6f, 0.8f, 1.2f, 0, 3.2f, -0.2f, 0, 0, 0, false);
        box(core, "cageL", GOLD, -0.4f, -2.8f, -0.6f, 0.8f, 5.6f, 1.2f, -3.2f, 0, -0.2f, 0, 0, 0, false);
        box(core, "cageR", GOLD, -0.4f, -2.8f, -0.6f, 0.8f, 5.6f, 1.2f, 3.2f, 0, -0.2f, 0, 0, 0, false);
        for (int i = 0; i < 3; i++) { // three-panel cape
            box(body, "cape" + i, DARK, -3f, 0, 0, 6, 15, 0.6f, -6 + 6 * i, -6.5f, 4.3f, 0, 0, 0, false);
        }
        for (int i = 0; i < 5; i++) { // tassets: the armoured skirt that replaces legs
            box(body, "tasset" + i, GOLD, -1.2f, 0, -1.2f, 2.4f, 9, 2.4f, -4.8f + 2.4f * i, 12, 0, 0, 0, 0, false);
        }
        ModelPartData t0 = box(body, "tail0", VIOLET, -2.2f, 0, -2.2f, 4.4f, 6, 4.4f, 0, 12, 0, 0, 0, 0, false);
        ModelPartData t1 = box(t0, "tail1", VIOLET, -1.6f, 0, -1.6f, 3.2f, 6, 3.2f, 0, 6, 0, 0, 0, 0, false);
        box(t1, "tail2", VIOLET, -1, 0, -1, 2, 6, 2, 0, 6, 0, 0, 0, 0, false);
        for (int side = 0; side < 2; side++) { // six wing blades, three per side, fan open in the final phase
            ModelPartData wing = group(body, side == 0 ? "wingL" : "wingR", side == 0 ? -3 : 3, -6, 4.6f);
            for (int i = 0; i < 3; i++) {
                float sgn = side == 0 ? 1 : -1;
                box(wing, "wing" + side + i, VIOLET, -0.6f, 0, -0.3f, 1.2f, 22 - 4 * i, 0.6f, 0, 0, 0, 0.35f, 0, sgn * (0.5f + 0.45f * i), side == 1);
            }
        }

        // ---- arms (0 = left, 1 = right)
        for (int side = 0; side < 2; side++) {
            float sgn = side == 0 ? -1 : 1;
            String n = side == 0 ? "armL" : "armR";
            boolean mir = side == 1;
            ModelPartData arm = group(body, n, sgn * 9, -6, 0);
            box(arm, "upper", DARK, -2, 0, -2, 4, 8, 4, 0, 0, 0, 0, 0, 0, mir);
            box(arm, "pauldron", WHITE, -3.5f, -2.6f, -4.3f, 7, 3, 8.6f, 0, 0, 0, 0, 0, 0, mir);
            box(arm, "spike", GOLD, -0.5f, -3.6f, -0.5f, 1, 3.6f, 1, 0, -2.6f, 0, 0, 0, sgn * 0.25f, mir);
            ModelPartData elbow = group(arm, "elbow", 0, 8, 0);
            box(elbow, "forearm", DARK, -1.8f, 0, -1.8f, 3.6f, 8, 3.6f, 0, 0, 0, 0, 0, 0, mir);
            box(elbow, "vambrace", WHITE, -2.4f, 1, -2.4f, 4.8f, 5, 4.8f, 0, 0, 0, 0, 0, 0, mir);
            ModelPartData hand = group(elbow, "hand", 0, 8, 0);
            box(hand, "palm", DARK, -1.5f, 0, -1.5f, 3, 3, 3, 0, 0, 0, 0, 0, 0, mir);
            box(hand, "thumb", DARK, -0.5f, 0, -0.5f, 1, 2, 1, -sgn * 1.7f, 0.5f, -0.6f, 0, 0, -sgn * 0.5f, mir);
            for (int f = 0; f < 3; f++) box(hand, "finger" + f, DARK, -0.4f, 0, -0.4f, 0.8f, 2.6f, 0.8f, -1 + f, 3, 0, 0, 0, 0, mir);
        }

        // ---- floating: halo, rings, crystals, shards, armour plates
        ModelPartData halo = group(root, "halo", 0, -15, 0);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            box(halo, "h" + i, GOLD, -1.9f, -0.5f, -0.5f, 3.8f, 1, 1, (float) (Math.cos(a) * 7.5), 0, (float) (Math.sin(a) * 7.5), 0, (float) (-(a + Math.PI / 2)), 0, false);
        }
        for (int i = 0; i < 4; i++) { // four rays
            box(halo, "ray" + i, GOLD, 7.8f, -0.4f, -0.4f, 6, 0.8f, 0.8f, 0, 0, 0, 0, (float) (i * Math.PI / 2), 0, false);
        }
        ring(root, "ringA", 14, 12, 0.35f, 4);
        ring(root, "ringB", 18.5f, 14, -0.5f, 4);
        ring(root, "ringC", 23, 16, 0.2f, 6);
        for (int i = 0; i < 6; i++) {
            ModelPartData c = group(root, "crystal" + i, 0, 8, 0);
            box(c, "main", VIOLET, -1.6f, -4, -1.6f, 3.2f, 8, 3.2f, 0, 0, 0, 0, 0, 0, false);
            box(c, "s1", VIOLET, -0.8f, -2.6f, -0.8f, 1.6f, 5.2f, 1.6f, 1.9f, 1, 0, 0, 0, 0.5f, false);
            box(c, "s2", VIOLET, -0.7f, -2.2f, -0.7f, 1.4f, 4.4f, 1.4f, -1.7f, 2, 0.6f, 0, 0, -0.6f, false);
            box(root, "frag" + i, DARK, -2, -1, -1, 4, 2, 2, 0, 8, 0, 0, 0, 0, false);
            box(root, "plate" + i, WHITE, -3, -0.6f, -2, 6, 1.2f, 4, 0, 8, 0, 0, 0, 0, false);
        }
        return TexturedModelData.of(md, 256, 256);
    }

    // ------------------------------------------------------------------ runtime parts

    private final ModelPart body, head, jaw, core, core2, cageT, cageB, cageL, cageR, halo, ringA, ringB, ringC;
    private final ModelPart helm, faceplate, crest, hornL, hornR, plateFront, plateBack, gorget, belt, pauldronL, pauldronR, spikeL, spikeR;
    private final ModelPart[] arm = new ModelPart[2], elbow = new ModelPart[2], hand = new ModelPart[2], vambrace = new ModelPart[2];
    private final ModelPart[][] finger = new ModelPart[2][3];
    private final ModelPart[] thumb = new ModelPart[2];
    private final ModelPart[] cape = new ModelPart[3], tassets = new ModelPart[5], tail = new ModelPart[3];
    private final ModelPart[] wingGroup = new ModelPart[2];
    private final ModelPart[][] wings = new ModelPart[2][3];
    private final ModelPart[] crystals = new ModelPart[6], frags = new ModelPart[6], plates = new ModelPart[6];
    private final ModelPart[] runes = new ModelPart[2];
    /** Parts that fly apart in transitions and in death, with a fixed pseudo-random direction each. */
    private final List<ModelPart> breakable = new ArrayList<>();

    private static ModelPart g(ModelPart root, String path) {
        ModelPart p = root;
        for (String s : path.split("/")) p = p.getChild(s);
        return p;
    }

    private static void setOrigin(ModelPart part, float x, float y, float z) {
        part.originX = x;
        part.originY = y;
        part.originZ = z;
    }

    public ForgemasterModel(ModelPart root) {
        super(root);
        body = g(root, "body");
        head = g(root, "body/head");
        jaw = g(root, "body/head/jaw");
        helm = g(root, "body/head/helm");
        faceplate = g(root, "body/head/faceplate");
        crest = g(root, "body/head/crest");
        hornL = g(root, "body/head/hornL");
        hornR = g(root, "body/head/hornR");
        plateFront = g(root, "body/plateFront");
        plateBack = g(root, "body/plateBack");
        gorget = g(root, "body/gorget");
        belt = g(root, "body/belt");
        core = g(root, "body/core");
        core2 = g(root, "body/core/core2");
        cageT = g(root, "body/core/cageT");
        cageB = g(root, "body/core/cageB");
        cageL = g(root, "body/core/cageL");
        cageR = g(root, "body/core/cageR");
        runes[0] = g(root, "body/runeL");
        runes[1] = g(root, "body/runeR");
        halo = g(root, "halo");
        ringA = g(root, "ringA");
        ringB = g(root, "ringB");
        ringC = g(root, "ringC");
        for (int s = 0; s < 2; s++) {
            String a = s == 0 ? "body/armL" : "body/armR";
            arm[s] = g(root, a);
            elbow[s] = g(root, a + "/elbow");
            hand[s] = g(root, a + "/elbow/hand");
            vambrace[s] = g(root, a + "/elbow/vambrace");
            thumb[s] = g(root, a + "/elbow/hand/thumb");
            for (int f = 0; f < 3; f++) finger[s][f] = g(root, a + "/elbow/hand/finger" + f);
            wingGroup[s] = g(root, s == 0 ? "body/wingL" : "body/wingR");
            for (int i = 0; i < 3; i++) wings[s][i] = g(root, (s == 0 ? "body/wingL/wing0" : "body/wingR/wing1") + i);
        }
        pauldronL = g(root, "body/armL/pauldron");
        pauldronR = g(root, "body/armR/pauldron");
        spikeL = g(root, "body/armL/spike");
        spikeR = g(root, "body/armR/spike");
        for (int i = 0; i < 3; i++) cape[i] = g(root, "body/cape" + i);
        for (int i = 0; i < 5; i++) tassets[i] = g(root, "body/tasset" + i);
        tail[0] = g(root, "body/tail0");
        tail[1] = g(root, "body/tail0/tail1");
        tail[2] = g(root, "body/tail0/tail1/tail2");
        for (int i = 0; i < 6; i++) {
            crystals[i] = g(root, "crystal" + i);
            frags[i] = g(root, "frag" + i);
            plates[i] = g(root, "plate" + i);
        }
        addAll(breakable, helm, faceplate, crest, hornL, hornR, plateFront, plateBack, gorget, belt,
                pauldronL, pauldronR, spikeL, spikeR, vambrace[0], vambrace[1]);
        addAll(breakable, tassets);
    }

    private static void addAll(List<ModelPart> list, ModelPart... parts) {
        for (ModelPart p : parts) list.add(p);
    }

    // ------------------------------------------------------------------ animation

    private static float ease(float x) {
        return Math.max(0f, Math.min(1f, x));
    }

    private static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    @Override
    public void setAngles(ForgemasterRenderState s) {
        super.setAngles(s); // resets every part to its modelled pose, so everything below is relative to that
        final float t = s.age;
        final int phase = Math.max(1, Math.min(3, s.phase));
        final boolean awakening = s.state == 0, transition = s.state == 4, dying = s.state == 5;
        final boolean exposed = (s.flags & ForgemasterEntity.F_VULNERABLE) != 0;
        final boolean shielded = (s.flags & ForgemasterEntity.F_PROTECTED) != 0;
        final float st = s.stateTicks;
        final float p = s.actionTicks;
        final int act = s.state == 2 ? s.action : 0;
        final float bob = (float) Math.sin(t * 0.08) * 1.2f;

        // ---- which pieces exist in which phase
        boolean p1 = phase == 1, p12 = phase <= 2, p23 = phase >= 2;
        helm.visible = faceplate.visible = crest.visible = hornL.visible = hornR.visible = p1;
        plateFront.visible = p1;
        plateBack.visible = gorget.visible = p12;
        belt.visible = p1;
        pauldronL.visible = spikeL.visible = p12;
        pauldronR.visible = spikeR.visible = p1;
        vambrace[0].visible = vambrace[1].visible = p1;
        tassets[0].visible = tassets[2].visible = tassets[4].visible = p12;
        tassets[1].visible = tassets[3].visible = p1;
        for (ModelPart tl : tail) tl.visible = p23;
        wingGroup[0].visible = wingGroup[1].visible = phase == 3 || (phase == 2 && transition);
        ringC.visible = p23;
        for (int i = 0; i < 6; i++) {
            frags[i].visible = p23 && phase == 2;
            plates[i].visible = phase == 2;
        }

        // ---- pose parameters (index 0 = left, 1 = right); each attack overrides what it needs
        float[] sp = {(float) Math.sin(t * 0.05) * 0.06f, (float) Math.sin(t * 0.05 + 1) * 0.06f}; // shoulder pitch
        float[] sr = {0.2f, -0.2f};   // shoulder roll (outward)
        float[] sy = {0, 0};          // shoulder yaw
        float[] el = {-0.25f, -0.25f}; // elbow bend
        float[] hp = {0, 0};          // wrist pitch
        float[] fc = {0.3f, 0.3f};    // finger curl
        float bodyYaw = 0, bodyPitch = 0, headPitch = 0, cage = 0, coreScale = 1, haloScale = 1, wingFlare = 0.25f, crystalR = 21, crystalSpeed = 1, ringSpin = 1,
                tiltA = 0.35f, tiltB = -0.5f, tiltC = 0.2f, shake = 0;

        switch (act) {
            case 1 -> { // Forge Strike: wind up, hold, overhead chop
                float w = ease(p / 12f), c = ease((p - 12f) / 4f);
                sp[1] = lerp(-2.7f * w, 0.5f, c);
                el[1] = lerp(-0.7f * w, -0.1f, c);
                sp[0] = 0.5f * w;
                bodyYaw = lerp(0.35f * w, -0.45f, c);
                bodyPitch = lerp(-0.1f * w, 0.25f, c);
                fc[1] = lerp(0.9f, 0.1f, c);
                tiltA = 0.9f;
            }
            case 2 -> { // Forge Pulse: arms spread, palms up, rings flatten; slam down on release
                float w = ease(p / 26f), r = ease((p - 30f) / 5f);
                sr[0] = lerp(1.2f * w, 0.3f, r);
                sr[1] = lerp(-1.2f * w, -0.3f, r);
                sp[0] = sp[1] = lerp(-0.3f * w, 0.7f, r);
                el[0] = el[1] = lerp(-0.9f * w, -0.1f, r);
                hp[0] = hp[1] = lerp(-0.7f * w, 0.3f, r);
                fc[0] = fc[1] = 0.1f;
                tiltA = tiltB = tiltC = 0f;
                ringSpin = 3.5f;
                coreScale = 1.3f;
            }
            case 3 -> { // Prismatic Orbs: arms flung wide, crystals fan out
                float w = ease(p / 10f);
                sr[0] = 1.45f * w;
                sr[1] = -1.45f * w;
                el[0] = el[1] = -1.1f * w;
                hp[0] = hp[1] = -0.4f * w;
                crystalR = 27;
                crystalSpeed = 2.2f;
                tiltB = 0f;
            }
            case 4 -> { // Gravity Seal: right hand presses down, left braces
                float w = ease(p / 8f);
                sp[1] = -1.3f * w;
                el[1] = -0.3f * w;
                hp[1] = 1.0f * w;
                sp[0] = -0.5f * w;
                bodyPitch = 0.18f * w;
                ringSpin = 0.5f;
                tiltA = tiltB = 0.05f;
            }
            case 5 -> { // Ancient Protection: arms crossed over the core, rings drawn tight
                float w = ease(p / 10f);
                sp[0] = sp[1] = -0.8f * w;
                sy[0] = 0.9f * w;
                sy[1] = -0.9f * w;
                el[0] = el[1] = -1.7f * w;
                sr[0] = sr[1] = 0.05f;
                haloScale = 1.35f;
                crystalR = 15;
                ringSpin = 0.4f;
            }
            case 6 -> { // Reality Fracture: clawed hands forward, trembling
                float w = ease(p / 8f);
                sp[0] = sp[1] = -1.4f * w;
                el[0] = el[1] = -0.3f * w;
                fc[0] = fc[1] = 1.2f;
                shake = 0.05f * w;
                headPitch = 0.2f;
            }
            case 7 -> { // Gem Echoes: arms conduct, alternating high sweeps
                float a = (float) Math.sin(p * 0.2f), b = (float) Math.cos(p * 0.2f);
                sp[0] = -1.9f * ease(a * 0.5f + 0.5f);
                sp[1] = -1.9f * ease(b * 0.5f + 0.5f);
                sr[0] = 0.5f;
                sr[1] = -0.5f;
                bodyYaw = a * 0.2f;
                crystalSpeed = 2.0f;
                coreScale = 1.2f;
            }
            case 8 -> { // Celestial Collapse: draw everything in, then burst
                float w = ease(p / 48f), r = ease((p - 50f) / 4f);
                sr[0] = lerp(1.0f * w, 0.2f, r);
                sr[1] = lerp(-1.0f * w, -0.2f, r);
                sp[0] = sp[1] = lerp(-1.6f * w, 0.4f, r);
                crystalR = lerp(lerp(21f, 7f, w), 30f, r);
                ringSpin = lerp(1f + 3f * w, 1f, r);
                tiltA = tiltB = tiltC = lerp(1.3f * w, 0.3f, r);
                coreScale = lerp(1f + 0.5f * w, 1f, r);
                bodyPitch = lerp(-0.12f * w, 0.1f, r);
            }
            case 9 -> { // Unstable Core: head back, arms hang open, cage splays
                float w = ease(p / 8f);
                headPitch = -0.55f * w;
                sr[0] = 0.8f * w;
                sr[1] = -0.8f * w;
                cage = 1f * w;
                coreScale = 1.5f;
                bodyPitch = -0.12f * w;
                crystalR = 28;
            }
            case 10 -> { // Sixfold Cataclysm: arms raised high, six crystals in a hexagon, rings upright
                float w = ease(p / 24f);
                sp[0] = sp[1] = -2.8f * w;
                sr[0] = 0.3f;
                sr[1] = -0.3f;
                tiltA = tiltB = tiltC = 1.5f * w;
                crystalSpeed = 0.2f;
                crystalR = 26;
                wingFlare = 0.9f;
            }
            case 11 -> { // World Reforging: fists hammer down in rhythm
                float hammer = (float) Math.abs(Math.sin(p * 0.18f));
                sp[0] = sp[1] = lerp(-1.9f, 0.5f, 1f - hammer);
                el[0] = el[1] = -0.3f;
                fc[0] = fc[1] = 1.3f;
                bodyPitch = 0.12f + 0.14f * (1f - hammer);
                shake = 0.02f;
            }
            case 12 -> { // Primordial Judgment: right arm points, ring becomes a crosshair
                float w = ease(p / 6f);
                sp[1] = -1.55f * w;
                el[1] = 0f;
                fc[1] = 0.0f;
                sp[0] = -0.3f * w;
                tiltA = 1.57f;
                tiltB = 0f;
                ringSpin = 2f;
                headPitch = 0.1f;
            }
            case 13 -> { // Final Revelation: wings flare, everything converges, then a flung-open release
                float w = ease(p / 108f), r = ease((p - 110f) / 3f);
                sp[0] = sp[1] = lerp(-2.9f * w, -0.2f, r);
                sr[0] = lerp(0.35f, 1.55f, r);
                sr[1] = -sr[0];
                wingFlare = lerp(0.3f + 0.9f * w, 1.4f, r);
                crystalR = lerp(lerp(21f, 5f, w), 34f, r);
                ringSpin = lerp(1f + 5f * w, 1f, r);
                tiltA = tiltB = tiltC = lerp(1.4f * w, 0f, r);
                coreScale = lerp(1f + 1.2f * w, 0.8f, r);
                haloScale = lerp(1f + 0.7f * w, 1.2f, r);
                shake = 0.06f * w;
                cage = w;
            }
            default -> { }
        }

        // ---- state animations
        float disassemble = 0;
        if (awakening) { // assemble from a folded, bowed pose
            float k = ease(st / 80f);
            sp[0] = sp[1] = lerp(-0.8f, sp[0], k);
            sy[0] = lerp(0.8f, 0f, k);
            sy[1] = lerp(-0.8f, 0f, k);
            el[0] = el[1] = lerp(-1.7f, -0.25f, k);
            headPitch = lerp(0.7f, 0f, k);
            ringSpin = 0.2f + 0.8f * k;
            crystalR = lerp(4f, 21f, k);
            coreScale = lerp(0.2f, 1f, k);
            haloScale = lerp(0.2f, 1f, k);
        } else if (transition) { // convulse; the old armour is torn off
            float k = ease(st / (phase == 1 ? 100f : 120f));
            shake = 0.04f + 0.09f * k;
            ringSpin = 1f + 4f * k;
            tiltA = 0.35f + 1.2f * (float) Math.sin(t * 0.3f);
            coreScale = 1f + 0.9f * k * (0.6f + 0.4f * (float) Math.sin(t * 0.7f));
            headPitch = -0.4f * k;
            sr[0] = 0.6f * k;
            sr[1] = -0.6f * k;
            cage = k;
            disassemble = k * 12f;
        } else if (dying) { // come apart, rings and crystals spiral outward, core burns out
            float k = ease(st / 100f);
            shake = 0.05f + 0.06f * k;
            disassemble = 10f + k * 40f;
            crystalR = 21f + 30f * k;
            ringSpin = 1f + 6f * k;
            coreScale = lerp(1.6f, 0.1f, k);
            haloScale = 1f + 1.5f * k;
            wingFlare = 0.3f + 1.0f * k;
            sr[0] = 0.8f + 0.7f * k;
            sr[1] = -sr[0];
            headPitch = -0.6f * k;
            cage = 1f;
        }
        if (exposed && act != 9) {
            cage = Math.max(cage, 0.8f);
            coreScale = Math.max(coreScale, 1.45f);
        }
        if (shielded) {
            haloScale = Math.max(haloScale, 1.3f);
            ringSpin = Math.min(ringSpin, 0.6f);
        }

        // ---- apply: torso and head
        float jx = shake > 0 ? (float) Math.sin(t * 2.3f) * shake : 0, jz = shake > 0 ? (float) Math.cos(t * 2.9f) * shake : 0;
        setOrigin(body, 0, 8 + bob, 0);
        body.yaw = bodyYaw + jx;
        body.pitch = bodyPitch + jz;
        body.roll = jx * 0.5f;
        float headYaw = s.relativeHeadYaw * ((float) Math.PI / 180f);
        head.yaw = headYaw * 0.8f;
        head.pitch = s.pitch * ((float) Math.PI / 180f) * 0.7f + headPitch;
        head.roll = shake > 0 ? jx : 0f;
        jaw.pitch = (act == 9 || dying ? 0.45f : 0.05f) + (float) Math.sin(t * 0.07) * 0.02f;
        for (int i = 0; i < 3; i++) cape[i].pitch = 0.1f + (float) Math.sin(t * 0.09 + i * 0.8) * 0.1f + (act != 0 ? 0.15f : 0f) + (dying ? 0.6f : 0f);
        for (int i = 0; i < 5; i++) tassets[i].pitch = (float) Math.sin(t * 0.07 + i) * 0.07f;
        for (int i = 0; i < 3; i++) tail[i].pitch = (float) Math.sin(t * 0.1 + i * 0.9) * 0.18f;
        runes[0].visible = runes[1].visible = true;

        // ---- core and cage
        core.xScale = core.yScale = core.zScale = coreScale * (1f + 0.1f * (float) Math.sin(t * (0.15f + 0.07f * phase)));
        core2.yaw = t * 0.12f;
        core2.pitch = t * 0.09f;
        cageT.pitch = -cage * 1.2f;
        cageB.pitch = cage * 1.2f;
        cageL.roll = cage * 1.2f;
        cageR.roll = -cage * 1.2f;

        // ---- arms
        for (int i = 0; i < 2; i++) {
            arm[i].pitch = sp[i];
            arm[i].roll = sr[i];
            arm[i].yaw = sy[i];
            elbow[i].pitch = el[i];
            hand[i].pitch = hp[i];
            for (int f = 0; f < 3; f++) finger[i][f].pitch = fc[i] + (f == 1 ? 0.15f : 0f);
            thumb[i].roll = (i == 0 ? -1 : 1) * (0.5f - 0.3f * fc[i]);
        }

        // ---- halo, rings, wings
        setOrigin(halo, 0, -15 + bob, 0);
        halo.yaw = t * 0.04f;
        halo.xScale = halo.yScale = halo.zScale = haloScale * (1f + 0.04f * (float) Math.sin(t * 0.2f));
        float spin = 0.02f * (1 + 0.7f * (phase - 1)) * ringSpin;
        setOrigin(ringA, 0, 8 + bob, 0);
        setOrigin(ringB, 0, 8 + bob, 0);
        setOrigin(ringC, 0, 8 + bob, 0);
        ringA.yaw = t * spin * 1.5f;
        ringB.yaw = -t * spin;
        ringC.yaw = t * spin * 0.7f;
        ringA.pitch = tiltA;
        ringB.pitch = tiltB;
        ringC.pitch = tiltC;
        ringA.roll = transition ? (float) Math.sin(t * 0.9) * 0.4f : 0f;
        for (int sd = 0; sd < 2; sd++) {
            wingGroup[sd].roll = (sd == 0 ? 1 : -1) * (wingFlare - 0.25f) * 0.7f;
            wingGroup[sd].yaw = (sd == 0 ? -1 : 1) * (wingFlare - 0.25f) * 0.5f + (float) Math.sin(t * 0.06 + sd) * 0.05f;
            for (int i = 0; i < 3; i++) wings[sd][i].roll = (sd == 0 ? 1 : -1) * (0.3f + wingFlare * (0.6f + 0.35f * i)) + (float) Math.sin(t * 0.08 + i) * 0.04f;
        }

        // ---- orbiting crystal clusters, shards and plates
        for (int i = 0; i < 6; i++) {
            float a = t * 0.03f * crystalSpeed * (1 + 0.5f * phase) + i * (float) Math.PI / 3f;
            setOrigin(crystals[i], (float) Math.cos(a) * crystalR, 8 + bob + (float) Math.sin(t * 0.07 + i) * 3f, (float) Math.sin(a) * crystalR);
            crystals[i].yaw = -a;
            crystals[i].roll = (float) Math.sin(t * 0.05 + i) * 0.2f;
            float b2 = -t * 0.045f + i * (float) Math.PI / 3f;
            setOrigin(frags[i], (float) Math.cos(b2) * 10f, 4 + bob + (float) Math.sin(t * 0.09 + i * 2) * 4f, (float) Math.sin(b2) * 10f);
            frags[i].yaw = b2;
            frags[i].pitch = t * 0.05f + i;
            float b3 = t * 0.03f + i * (float) Math.PI / 3f + 0.5f;
            setOrigin(plates[i], (float) Math.cos(b3) * 14f, 2 + bob + (float) Math.sin(t * 0.06 + i) * 5f, (float) Math.sin(b3) * 14f);
            plates[i].yaw = -b3;
            plates[i].pitch = 0.4f * (float) Math.sin(t * 0.05 + i);
        }

        // ---- armour tearing apart (transition) / the whole figure coming apart (death)
        if (disassemble > 0) {
            for (int i = 0; i < breakable.size(); i++) {
                ModelPart bp = breakable.get(i);
                float dx = (float) Math.cos(i * 2.4) * disassemble, dy = (-0.3f + 0.7f * (float) Math.sin(i * 1.3)) * disassemble, dz = (float) Math.sin(i * 2.4) * disassemble;
                setOrigin(bp, bp.originX + dx, bp.originY + dy, bp.originZ + dz);
                bp.pitch += disassemble * 0.05f * (1 + i % 3);
                bp.roll += disassemble * 0.04f * (1 + i % 2);
            }
        }
    }
}
