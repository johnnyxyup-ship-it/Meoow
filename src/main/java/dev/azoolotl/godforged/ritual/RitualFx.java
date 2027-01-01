package dev.azoolotl.godforged.ritual;

import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.GemFx;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.registry.DivineRegistry.RitualRecord;
import dev.azoolotl.godforged.util.Compat;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

/** All ritual visuals and sounds. Every gem has its own palette, sigil (number of points, spin) and soundscape. */
public final class RitualFx {
    private RitualFx() {}

    static void sound(ServerWorld w, Vec3d at, String id, float vol, float pitch) {
        Compat.sound(w, at, RitualRecipes.sound(id), vol, pitch);
    }

    private static void star(ServerWorld w, ParticleEffect p, Vec3d c, double r, int points, double rot) {
        Vec3d[] v = new Vec3d[points];
        for (int i = 0; i < points; i++) {
            double a = rot + 2 * Math.PI * i / points;
            v[i] = c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        }
        int step = points >= 5 ? 2 : 1;
        if (points >= 7 && points % 2 == 1) step = 3;
        for (int i = 0; i < points; i++) Fx.line(w, p, v[i], v[(i + step) % points], 1.0);
    }

    static Vec3d center(RitualRecord r) {
        return new Vec3d(r.x + 0.5, r.y + 0.6, r.z + 0.5);
    }

    /** Runs every tick while the core stands; works out its own cadence. {@code stage} is 0..4. */
    public static void idle(ServerWorld w, RitualRecord r, int stage, long tick) {
        if (tick % 5 != 0) return;
        RitualRecipes.Recipe rec = RitualRecipes.get(r.gem);
        if (rec == null) return;
        RitualRecipes.Style st = rec.style();
        GemFx.Palette pal = GemFx.palette(r.gem);
        Vec3d c = center(r);
        Vec3d floor = c.add(0, -0.5, 0);
        double rot = tick * 0.02 * st.spin();
        if (tick % 10 == 0) { // the altar sigil: this gem's own star, spinning its own way
            star(w, pal.accent(), floor.add(0, 0.05, 0), 3.4, st.points(), rot);
            Fx.ring(w, pal.main(), floor.add(0, 0.05, 0), 3.6, 24);
        }
        Fx.helix(w, pal.main(), c, new Vec3d(0, 1, 0), 1.6 + 0.2 * stage, (int) tick, 2 + stage);
        Fx.burst(w, pal.spark(), c.add(0, 0.5, 0), 1 + stage * 2, 0.4, 0.03);
        if (stage >= 1 && tick % 40 == 0) Fx.pillar(w, pal.accent(), c, 22 + stage * 6, 1.5);                   // light to the sky
        if (stage >= 2 && tick % 20 == 0) { // energy convergence: beams from the sky to the core
            for (int k = 0; k < 6; k++) {
                double a = rot * 4 + k * Math.PI / 3;
                Fx.line(w, pal.accent(), c.add(Math.cos(a) * 11, 13, Math.sin(a) * 11), c, 1.5);
            }
        }
        if (stage >= 3 && tick % 100 == 0) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            Compat.lightning(w, c.add(rnd.nextDouble(-7, 7), -0.5, rnd.nextDouble(-7, 7)));
        }
        if (tick % 100 == 0) sound(w, c, st.ambient(), 1.4f, st.pitch());
    }

    public static void paused(ServerWorld w, BlockPos core, long pausedTicks) {
        Vec3d c = Vec3d.ofCenter(core);
        Fx.burst(w, ParticleTypes.SMOKE, c, 10, 0.6, 0.04);
        Fx.ring(w, ParticleTypes.SMOKE, c.add(0, -0.4, 0), 3, 20);
    }

    public static void stageBurst(ServerWorld w, RitualRecord r, int stage) {
        RitualRecipes.Style st = RitualRecipes.get(r.gem).style();
        GemFx.Palette pal = GemFx.palette(r.gem);
        Vec3d c = center(r);
        sound(w, c, st.pulse(), 2.0f, st.pitch());
        Wave.spawn(w, c.add(0, -0.4, 0), pal.main(), 8 + stage * 3, 14, 0);
        Wave.spawn(w, c.add(0, -0.4, 0), pal.accent(), 6 + stage * 2, 12, 3);
        Fx.sphere(w, pal.spark(), c, 1.5 + stage * 0.4, 40 + stage * 20);
        if (stage >= 1) Compat.lightning(w, c.add(0, -0.5, 0));
        CameraFx.shake(w, c, 60, 0.35f + 0.15f * stage, 12, 0f);
    }

    /** Stage 4: the gem takes shape above the altar. */
    public static void forming(ServerWorld w, RitualRecord r, Vec3d at, double progress, long tick) {
        if (tick % 5 != 0) return;
        RitualRecipes.Style st = RitualRecipes.get(r.gem).style();
        GemFx.Palette pal = GemFx.palette(r.gem);
        Fx.implosion(w, pal.main(), at, 7 - 5 * progress, 18 + (int) (30 * progress), 12);
        star(w, pal.accent(), at, 1.6 + progress, st.points(), tick * 0.05 * st.spin());
        Fx.burst(w, pal.spark(), at, 4 + (int) (14 * progress), 0.5, 0.05);
        if (tick % 20 == 0) CameraFx.shake(w, at, 48, 0.2f + 0.5f * (float) progress, 10, 0f);
    }

    public static void manifest(ServerWorld w, RitualRecord r, Vec3d at) {
        RitualRecipes.Style st = RitualRecipes.get(r.gem).style();
        GemFx.Palette pal = GemFx.palette(r.gem);
        sound(w, at, st.finish(), 3.0f, st.pitch());
        Compat.lightning(w, at.add(0, -3, 0));
        Fx.burst(w, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
        Fx.sphere(w, pal.main(), at, 3.0, 160);
        Wave.spawn(w, at.add(0, -3.4, 0), pal.main(), 20, 14, 0);
        Wave.spawn(w, at.add(0, -3.4, 0), pal.accent(), 14, 12, 3);
        Fx.pillar(w, pal.accent(), at.add(0, -3, 0), 60, 1.2);
        CameraFx.shake(w, at, 80, 1.5f, 18, -0.05f);
    }

    /** The first claim: a flash, an implosion into the winner and a rising crown of light. */
    public static void claim(ServerWorld w, RitualRecord r, Vec3d winnerPos) {
        GemFx.Palette pal = GemFx.palette(r.gem);
        RitualRecipes.Style st = RitualRecipes.get(r.gem).style();
        Fx.implosion(w, pal.main(), winnerPos.add(0, 1, 0), 6, 120, 8);
        Fx.sphere(w, pal.accent(), winnerPos.add(0, 1, 0), 1.2, 90);
        Fx.pillar(w, pal.main(), winnerPos, 40, 1.0);
        Wave.spawn(w, winnerPos.add(0, 0.2, 0), pal.main(), 10, 10, 0);
        Compat.lightning(w, winnerPos);
        sound(w, winnerPos, st.finish(), 2.5f, st.pitch() + 0.2f);
        Compat.sound(w, winnerPos, net.minecraft.sound.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 2.0f, 1.0f);
        CameraFx.shake(w, winnerPos, 60, 1.0f, 14, 0.05f);
    }
}
