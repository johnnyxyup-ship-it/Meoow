package dev.azoolotl.godforged.effect;

import dev.azoolotl.godforged.mixin.DisplayEntityInvoker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.AffineTransformation;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side 3D props: item display entities whose item model is one of our own block models. They are created with
 * a summon command (so the NBT is the stable, documented format) and then driven directly through the invokers.
 * Anything tagged {@link #TAG} that this server run did not create is stale (after a restart or chunk reload) and is removed on load.
 */
public final class Disp {
    public static final String TAG = "gf3d";
    /** Display entities created and still owned by running effects in this server session. */
    public static final Set<UUID> LIVE = new HashSet<>();

    private Disp() {}

    public static DisplayEntity.ItemDisplayEntity spawn(ServerWorld w, Vec3d pos, String modelId, int viewRange, int teleportTicks, int interpTicks) {
        UUID id = UUID.randomUUID();
        LIVE.add(id); // registered first: the entity-load hook must not treat it as stale
        long m = id.getMostSignificantBits(), l = id.getLeastSignificantBits();
        String uuid = "[I;" + (int) (m >>> 32) + "," + (int) m + "," + (int) (l >>> 32) + "," + (int) l + "]";
        String nbt = "{UUID:" + uuid + ",Tags:[\"" + TAG + "\"],"
                + "item:{id:\"minecraft:stick\",count:1,components:{\"minecraft:item_model\":\"" + modelId + "\"}},"
                + "item_display:\"none\",billboard:\"fixed\",view_range:" + viewRange + "f,teleport_duration:" + teleportTicks
                + ",interpolation_duration:" + interpTicks + ",brightness:{sky:15,block:15},shadow_radius:0f,"
                + "transformation:{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],scale:[0.001f,0.001f,0.001f],right_rotation:[0f,0f,0f,1f]}}";
        MinecraftServer server = w.getServer();
        server.getCommandManager().executeWithPrefix(server.getCommandSource().withWorld(w).withSilent(),
                String.format(Locale.ROOT, "summon minecraft:item_display %.4f %.4f %.4f %s", pos.x, pos.y, pos.z, nbt));
        Entity e = w.getEntity(id);
        if (e instanceof DisplayEntity.ItemDisplayEntity d) return d;
        LIVE.remove(id);
        return null;
    }

    public static void set(DisplayEntity.ItemDisplayEntity e, Matrix4f m, int interpTicks) {
        DisplayEntityInvoker inv = (DisplayEntityInvoker) (Object) e;
        inv.godforged$setTransformation(new AffineTransformation(m));
        inv.godforged$setInterpolationDuration(interpTicks);
        inv.godforged$setStartInterpolation(0);
    }

    public static void discard(Entity e) {
        if (e == null) return;
        LIVE.remove(e.getUuid());
        e.discard();
    }

    /** True for a display this mod made that no running effect owns (leftover after a restart or a reload). */
    public static boolean isStale(Entity e) {
        return e instanceof DisplayEntity.ItemDisplayEntity && e.getCommandTags().contains(TAG) && !LIVE.contains(e.getUuid());
    }
}
