package dev.azoolotl.godforged.entity.boss;

import dev.azoolotl.godforged.effect.Props3D;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * The First Forgemaster's attacks, dressed in 3D models (hammer, anvil, forged blades, molten cores, sigils) instead of
 * particle clouds. The damage logic stays in {@link BossAttacks}; this only adds what you see when an attack starts.
 */
public final class ForgeProps {
    private ForgeProps() {}

    private static List<ServerPlayerEntity> players(ServerWorld w, Vec3d from) {
        List<ServerPlayerEntity> out = new ArrayList<>();
        for (ServerPlayerEntity p : w.getPlayers()) if (p.isAlive() && !p.isSpectator() && p.getEntityPos().distanceTo(from) < 70) out.add(p);
        return out;
    }

    private static ServerPlayerEntity nearest(List<ServerPlayerEntity> ps, Vec3d from) {
        ServerPlayerEntity best = null;
        double bd = Double.MAX_VALUE;
        for (ServerPlayerEntity p : ps) {
            double d = p.getEntityPos().squaredDistanceTo(from);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    public static void attackStarted(ForgemasterEntity b, int id) {
        if (!(b.getEntityWorld() instanceof ServerWorld w)) return;
        try {
            Vec3d at = b.getEntityPos();
            List<ServerPlayerEntity> ps = players(w, at);
            ServerPlayerEntity near = nearest(ps, at);
            switch (id) {
                case BossAttack.BASIC -> {
                    if (near != null) Props3D.swordSlash(w, near.getEntityPos().add(0, 1, 0), Props3D.yawOf(near.getEntityPos().subtract(at)), "hammer_forge", "crescent_forge", 2.6f, 25f);
                }
                case BossAttack.PULSE -> Props3D.decalRing(w, at.add(0, -b.getHeight() * 0.0, 0), "ring_forge", 2f, 15f, 16, 6);
                case BossAttack.ORBS -> Props3D.orbitAround(w, b::getEntityPos, "orb_forge", 6, 4.5, 3.0, 50, 0.16, 1.3f);
                case BossAttack.SEAL -> {
                    for (ServerPlayerEntity p : ps) Props3D.decalRing(w, p.getEntityPos(), "sigil_forge", 7f, 4f, 40, 14);
                }
                case BossAttack.PROTECTION -> Props3D.orbitAround(w, () -> b.getEntityPos().add(0, 1.2, 0), "anvil_forge", 4, 3.6, 0.5, 70, -0.12, 1.5f);
                case BossAttack.FRACTURE -> {
                    if (near != null) Props3D.spikes(w, near.getEntityPos(), "spike_forge", 10, 4.2, 2.0f, 8, 50, true);
                }
                case BossAttack.ECHOES -> {
                    for (ServerPlayerEntity p : ps) Props3D.drop(w, "hammer_forge", p.getEntityPos(), 20, 7, 2.6f, 12, true);
                }
                case BossAttack.COLLAPSE -> {
                    for (ServerPlayerEntity p : ps) {
                        Props3D.decalRing(w, p.getEntityPos(), "ring_forge", 7f, 3f, 24, 4);
                        Props3D.drop(w, "anvil_forge", p.getEntityPos(), 28, 8, 3.2f, 16, false);
                    }
                }
                case BossAttack.CORE -> Props3D.orbitAround(w, () -> b.getEntityPos().add(0, 2.6, 0), "orb_forge", 1, 0.01, 0.0, 90, 0.1, 3.4f);
                case BossAttack.SIXFOLD -> {
                    Props3D.orbitAround(w, () -> b.getEntityPos().add(0, 1.0, 0), "blade_forge", 6, 5.0, 2.4, 60, 0.2, 1.8f);
                    for (ServerPlayerEntity p : ps) Props3D.drop(w, "blade_forge", p.getEntityPos(), 26, 8, 2.8f, 14, true);
                }
                case BossAttack.REFORGING -> {
                    Props3D.drop(w, "anvil_forge", at, 1, 1, 4.2f, 80, false);
                    Props3D.swordSlash(w, at.add(0, 3, 0), b.getYaw(), "hammer_forge", "crescent_forge", 3.6f, 0f);
                }
                case BossAttack.JUDGMENT -> {
                    for (ServerPlayerEntity p : ps) {
                        Props3D.decalRing(w, p.getEntityPos(), "sigil_forge", 8f, 4f, 36, 10);
                        Props3D.drop(w, "blade_forge", p.getEntityPos(), 36, 10, 4.4f, 20, true);
                    }
                }
                case BossAttack.FINAL -> {
                    Props3D.decalRing(w, at, "sigil_forge", 14f, 9f, 40, 40);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        Props3D.drop(w, "blade_forge", at.add(Math.cos(a) * 11, 0, Math.sin(a) * 11), 30, 12 + i, 3.6f, 40, true);
                    }
                }
                default -> { }
            }
        } catch (Throwable t) {
            dev.azoolotl.godforged.GodForged.LOG.error("Forgemaster prop failed", t);
        }
    }
}
