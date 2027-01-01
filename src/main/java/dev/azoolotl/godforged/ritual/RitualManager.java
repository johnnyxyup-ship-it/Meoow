package dev.azoolotl.godforged.ritual;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.ability.Flags;
import dev.azoolotl.godforged.block.ModBlocks;
import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.GemFx;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.item.ModItems;
import dev.azoolotl.godforged.registry.DivineRegistry;
import dev.azoolotl.godforged.registry.DivineRegistry.RitualRecord;
import dev.azoolotl.godforged.registry.GemGuard;
import dev.azoolotl.godforged.registry.RegistryHooks;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.VindicatorEntity;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Divine Ritual: exactly 12,000 ticks (10 minutes) of server time. State lives in the registry file, so a
 * restart never resets it. Progress only counts while the Ritual Core block stands; a broken core pauses the
 * clock (the gem stays reserved), a replaced core resumes it, and a ritual left broken longer than the configured
 * timeout collapses and frees its gem. When the clock runs out the gem manifests above the altar and the first
 * player to reach it wins it through one atomic registry transaction.
 */
public final class RitualManager {
    private static final String GUARD_TAG = "godforged_ritual_guardian:";
    private static final String GEM_TAG = "godforged_ritual_gem";
    private static final String[] HEADLINES = {
            "A powerful ritual has begun!",
            "The First Awakening: the ritual grows stronger!",
            "Energy Convergence: guardians rise around the altar!",
            "Divine Disturbance: the altar grows dangerous!",
            "Final Convergence: the gem is taking shape above the altar!"};

    private static final List<UUID> GUARDIANS = new ArrayList<>();

    private record Bolt(ServerWorld world, Vec3d at, long when, ParticleEffect fx) {}

    private static final List<Bolt> BOLTS = new ArrayList<>();

    private RitualManager() {}

    // ------------------------------------------------------------------ helpers

    static ServerWorld world(MinecraftServer s, String dim) {
        Identifier id = Identifier.tryParse(dim);
        return id == null ? null : s.getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
    }

    static String prettyDim(String dim) {
        return switch (dim) {
            case "minecraft:overworld" -> "Overworld";
            case "minecraft:the_nether" -> "The Nether";
            case "minecraft:the_end" -> "The End";
            default -> dim;
        };
    }

    private static String clock(long ticks) {
        long s = Math.max(0, ticks) / 20;
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    private static void forceChunk(ServerWorld w, RitualRecord r, boolean on) {
        w.setChunkForced(r.x >> 4, r.z >> 4, on);
    }

    // ------------------------------------------------------------------ starting

    public static void openMenu(ServerPlayerEntity p, ServerWorld w, BlockPos core) {
        MinecraftServer server = Compat.server(p);
        if (DivineRegistry.ritual() != null) {
            Msg.chat(p, "A ritual is already in progress. " + statusLine(server));
            return;
        }
        String problem = AltarPattern.validate(w, core);
        if (problem != null) {
            Msg.chat(p, "The altar is incomplete. " + problem);
            Msg.chat(p, AltarPattern.description());
            return;
        }
        List<Gem> gems = new ArrayList<>(Gems.ALL.values());
        SimpleInventory menu = RitualSelectHandler.build(p, gems);
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (id, inv, pl) -> new RitualSelectHandler(id, inv, menu, gems, w, core),
                Text.literal("Divine Ritual - choose a gem")));
    }

    private static int count(ServerPlayerEntity p, Item item) {
        return RitualSelectHandler.count(p, item);
    }

    private static void take(ServerPlayerEntity p, Item item, int n) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size() && n > 0; i++) {
            ItemStack st = inv.getStack(i);
            if (!st.isOf(item)) continue;
            int d = Math.min(n, st.getCount());
            st.decrement(d);
            n -= d;
        }
    }

    /** Validates everything, reserves the gem atomically, then consumes the ingredients. */
    public static void tryStart(ServerPlayerEntity p, ServerWorld w, BlockPos core, Gem gem) {
        MinecraftServer server = Compat.server(p);
        if (DivineRegistry.ritual() != null) {
            Msg.chat(p, "A ritual is already in progress.");
            return;
        }
        if (!p.isAlive() || p.isSpectator() || p.squaredDistanceTo(Vec3d.ofCenter(core)) > 64
                || !w.getBlockState(core).isOf(ModBlocks.RITUAL_CORE)) {
            Msg.chat(p, "You must stand at the Ritual Core.");
            return;
        }
        String problem = AltarPattern.validate(w, core);
        if (problem != null) {
            Msg.chat(p, "The altar is incomplete. " + problem);
            return;
        }
        RitualRecipes.Recipe rec = RitualRecipes.get(gem.id);
        if (rec == null) {
            Msg.chat(p, "That gem has no ritual.");
            return;
        }
        for (RitualRecipes.Ing ing : rec.ingredients()) { // nothing is touched until everything is verified
            if (count(p, ing.item()) < ing.count()) {
                Msg.chat(p, "Missing ingredient: " + ing.count() + "x " + ing.item().getName().getString());
                return;
            }
        }
        String id = UUID.randomUUID().toString();
        if (!DivineRegistry.reserve(gem.id, id)) { // atomic: only one ritual can ever hold a gem
            Msg.chat(p, "The " + gem.displayName() + " gem is no longer available.");
            return;
        }
        for (RitualRecipes.Ing ing : rec.ingredients()) take(p, ing.item(), ing.count());
        RitualRecord r = new RitualRecord();
        r.id = id;
        r.gem = gem.id;
        r.dim = w.getRegistryKey().getValue().toString();
        r.starter = p.getUuid().toString();
        r.x = core.getX();
        r.y = core.getY();
        r.z = core.getZ();
        DivineRegistry.setRitual(r);
        forceChunk(w, r, true);
        GodForged.LOG.info("Ritual {} for {} started by {} at {}", id, gem.id, p.getName().getString(), core.toShortString());
        p.closeHandledScreen();
    }

    /** Administrative test start: no altar, no ingredients; places a Ritual Core at the player's feet. */
    public static String startAdmin(ServerPlayerEntity p, String gemId, int seconds) {
        if (DivineRegistry.ritual() != null) return "A ritual is already running (use /godforged ritual cancel).";
        Gem gem = Gems.get(gemId);
        if (gem == null) return "Unknown gem.";
        String id = UUID.randomUUID().toString();
        if (!DivineRegistry.reserve(gem.id, id)) return "The " + gem.displayName() + " gem is not available.";
        ServerWorld w = Compat.world(p);
        BlockPos pos = p.getBlockPos();
        if (!(w.getBlockState(pos).isAir() || w.getBlockState(pos).isReplaceable())) pos = pos.up();
        w.setBlockState(pos, ModBlocks.RITUAL_CORE.getDefaultState());
        RitualRecord r = new RitualRecord();
        r.id = id;
        r.gem = gem.id;
        r.dim = w.getRegistryKey().getValue().toString();
        r.starter = p.getUuid().toString();
        r.x = pos.getX();
        r.y = pos.getY();
        r.z = pos.getZ();
        r.total = Math.max(200L, seconds * 20L);
        DivineRegistry.setRitual(r);
        forceChunk(w, r, true);
        return null;
    }

    // ------------------------------------------------------------------ the clock

    public static void tick(MinecraftServer server) {
        long now = Flags.tick;
        for (Iterator<Bolt> it = BOLTS.iterator(); it.hasNext(); ) {
            Bolt b = it.next();
            if (now >= b.when()) {
                Compat.lightning(b.world(), b.at());
                for (ServerPlayerEntity p : b.world().getPlayers()) {
                    if (p.isAlive() && !p.isSpectator() && p.getEntityPos().distanceTo(b.at()) <= 2.6) {
                        p.damage(b.world(), b.world().getDamageSources().magic(), 8f);
                    }
                }
                it.remove();
            } else if ((b.when() - now) % 5 == 0) {
                Fx.ring(b.world(), b.fx(), b.at().add(0, 0.1, 0), 2.6, 16); // telegraph
            }
        }
        RitualRecord r = DivineRegistry.ritual();
        if (r == null) return;
        ServerWorld w = world(server, r.dim);
        if (w == null || !w.getChunkManager().isChunkLoaded(r.x >> 4, r.z >> 4)) return; // cannot verify the core: neither progress nor pause
        Gem gem = Gems.get(r.gem);
        if (gem == null) return;
        if (r.manifested) {
            tickManifested(server, w, r, gem);
            return;
        }
        BlockPos core = new BlockPos(r.x, r.y, r.z);
        if (!w.getBlockState(core).isOf(ModBlocks.RITUAL_CORE)) { // the core is broken: the countdown pauses, the reservation stays
            if (r.pausedTicks == 0) broadcastPause(server, r, true);
            r.pausedTicks++;
            if (r.pausedTicks % 40 == 0) RitualFx.paused(w, core, r.pausedTicks);
            if (r.pausedTicks >= Config.ritualAbandonMinutes * 1200L) {
                collapse(server, r, "The abandoned ritual collapsed. The " + gem.displayName() + " gem is free again.");
            } else if (now % 100 == 0) {
                DivineRegistry.setRitual(r);
            }
            return;
        }
        if (r.pausedTicks > 0) { // repaired
            r.pausedTicks = 0;
            broadcastPause(server, r, false);
        }
        r.elapsed++;
        int idx = (int) Math.min(5, r.elapsed * 5 / Math.max(1, r.total));
        while (r.lastStage < Math.min(4, idx)) {
            r.lastStage++;
            onStage(server, w, r, gem, r.lastStage);
        }
        RitualFx.idle(w, r, Math.max(0, r.lastStage), r.elapsed);
        if (r.lastStage >= 2) upkeep(w, r);
        if (r.lastStage >= 3) danger(w, r);
        if (r.lastStage >= 4) forming(w, r, gem);
        if (r.elapsed >= r.total) {
            manifest(server, w, r, gem);
            return;
        }
        if (r.elapsed % 100 == 0) DivineRegistry.setRitual(r); // progress survives a restart or crash
    }

    private static void onStage(MinecraftServer server, ServerWorld w, RitualRecord r, Gem gem, int stage) {
        broadcast(server, r, HEADLINES[stage], stage == 0 ? SoundEvents.ENTITY_ENDER_DRAGON_GROWL : SoundEvents.BLOCK_BEACON_ACTIVATE, 0.8f + 0.1f * stage);
        RitualFx.stageBurst(w, r, stage);
        int near = nearbyPlayers(w, r, 40);
        if (stage == 2) spawnGuardians(w, r, 3 + Math.min(3, near), false);
        if (stage == 3) spawnGuardians(w, r, 3 + Math.min(4, near), true);
        if (stage == 4) previewEntity(w, r, gem);
        DivineRegistry.setRitual(r);
    }

    private static int nearbyPlayers(ServerWorld w, RitualRecord r, double range) {
        int n = 0;
        Vec3d c = RitualFx.center(r);
        for (ServerPlayerEntity p : w.getPlayers()) if (p.isAlive() && !p.isSpectator() && p.getEntityPos().distanceTo(c) <= range) n++;
        return n;
    }

    // ------------------------------------------------------------------ guardians and danger

    private static void purge(ServerWorld w) {
        GUARDIANS.removeIf(u -> {
            Entity e = w.getEntity(u);
            return e == null || !e.isAlive();
        });
    }

    private static void spawnGuardians(ServerWorld w, RitualRecord r, int count, boolean strong) {
        if (w.getDifficulty() == Difficulty.PEACEFUL) return; // hostile mobs cannot exist there
        purge(w);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < count && GUARDIANS.size() < 10; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 6 + rnd.nextDouble() * 4;
            double x = r.x + 0.5 + Math.cos(a) * d, z = r.z + 0.5 + Math.sin(a) * d, y = r.y;
            EntityType<?> type = switch (i % 3) {
                case 0 -> EntityType.VINDICATOR;
                case 1 -> EntityType.WITHER_SKELETON;
                default -> strong ? EntityType.EVOKER : EntityType.PILLAGER;
            };
            Entity e = type.create(w, SpawnReason.EVENT);
            if (!(e instanceof MobEntity m)) continue;
            m.setPosition(x, y, z);
            for (int dy = 0; dy < 4 && !w.isSpaceEmpty(m); dy++) m.setPosition(x, ++y, z);
            m.setPersistent();
            m.addCommandTag(GUARD_TAG + r.id);
            if (m instanceof VindicatorEntity) m.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
            if (m instanceof WitherSkeletonEntity) m.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
            if (m instanceof PillagerEntity) m.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, StatusEffectInstance.INFINITE, strong ? 1 : 0, false, false, false));
            if (w.spawnEntity(m)) {
                GUARDIANS.add(m.getUuid());
                Fx.burst(w, GemFx.palette(r.gem).main(), m.getEntityPos().add(0, 1, 0), 20, 0.5, 0.08);
            }
        }
    }

    /** Keeps the guardian count up as the ritual escalates. */
    private static void upkeep(ServerWorld w, RitualRecord r) {
        if (Flags.tick % 200 != 0) return;
        purge(w);
        int target = r.lastStage >= 4 ? 8 : r.lastStage == 3 ? 7 : 4;
        if (GUARDIANS.size() < target) spawnGuardians(w, r, 1, r.lastStage >= 3);
    }

    private static void danger(ServerWorld w, RitualRecord r) {
        if (Flags.tick % 60 != 0) return;
        List<ServerPlayerEntity> near = new ArrayList<>();
        Vec3d c = RitualFx.center(r);
        for (ServerPlayerEntity p : w.getPlayers()) if (p.isAlive() && !p.isSpectator() && p.getEntityPos().distanceTo(c) <= 24) near.add(p);
        Collections.shuffle(near);
        ParticleEffect fx = GemFx.palette(r.gem).accent();
        for (int i = 0; i < Math.min(near.size(), r.lastStage - 1); i++) BOLTS.add(new Bolt(w, near.get(i).getEntityPos(), Flags.tick + 25, fx));
    }

    // ------------------------------------------------------------------ the forming gem and manifestation

    private static ItemEntity previewOf(ServerWorld w, RitualRecord r) {
        if (r.itemEntity == null) return null;
        try {
            return w.getEntity(UUID.fromString(r.itemEntity)) instanceof ItemEntity ie ? ie : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static ItemEntity previewEntity(ServerWorld w, RitualRecord r, Gem gem) {
        Vec3d at = RitualFx.center(r).add(0, 2.8, 0);
        ItemEntity ie = new ItemEntity(w, at.x, at.y, at.z, new ItemStack(ModItems.GEMS.get(gem.id))); // no serial: only a picture
        ie.setNoGravity(true);
        ie.setVelocity(Vec3d.ZERO);
        ie.setPickupDelayInfinite(); // cannot be collected by hand
        ie.setNeverDespawn();
        ie.addCommandTag(GEM_TAG);
        w.spawnEntity(ie);
        r.itemEntity = ie.getUuid().toString();
        return ie;
    }

    private static void forming(ServerWorld w, RitualRecord r, Gem gem) {
        if (previewOf(w, r) == null) previewEntity(w, r, gem);
        double progress = Math.max(0, Math.min(1, (r.elapsed - r.total * 4.0 / 5.0) / (r.total / 5.0)));
        RitualFx.forming(w, r, RitualFx.center(r).add(0, 2.8, 0), progress, r.elapsed);
    }

    private static void manifest(MinecraftServer server, ServerWorld w, RitualRecord r, Gem gem) {
        String serial = DivineRegistry.manifest(r.gem, r.id);
        if (serial == null) { // the registry no longer agrees with the ritual: end safely, never duplicate
            collapse(server, r, "The ritual failed: its gem is no longer reserved.");
            return;
        }
        ItemEntity ie = previewOf(w, r);
        if (ie == null) ie = previewEntity(w, r, gem);
        ie.setStack(GemGuard.stack(gem, serial, true)); // the one legitimate item, claimable by touch
        r.manifested = true;
        r.serial = serial;
        r.manifestedAt = w.getTime();
        DivineRegistry.setRitual(r);
        RitualFx.manifest(w, r, ie.getEntityPos());
        broadcast(server, r, "The gem has MANIFESTED! Reach it first to claim it!", SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f);
    }

    private static void tickManifested(MinecraftServer server, ServerWorld w, RitualRecord r, Gem gem) {
        long t = Flags.tick;
        if (t % 5 != 0) return;
        ItemEntity ie = previewOf(w, r);
        if (ie == null) {
            if (w.getTime() - r.manifestedAt > 200) { // the chunk is force-loaded, so it is really gone
                DivineRegistry.cancelReservation(r.gem, r.id); // frees the slot and revokes the serial
                finish(server, w, r);
                broadcastText(server, "The manifested " + gem.displayName() + " gem was lost. Its slot is free again.");
            }
            return;
        }
        GemFx.Palette pal = GemFx.palette(r.gem);
        Vec3d at = ie.getEntityPos();
        Fx.pillar(w, pal.main(), at.add(0, -3, 0), 40, 1.4);
        Fx.helix(w, pal.accent(), at, new Vec3d(0, 1, 0), 1.3, (int) t, 4);
        Fx.burst(w, pal.spark(), at, 5, 0.4, 0.04);
        ServerPlayerEntity winner = null;
        double best = 6.25; // 2.5 blocks
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            double d = p.squaredDistanceTo(ie);
            if (d < best || (winner != null && d == best && p.getUuid().compareTo(winner.getUuid()) < 0)) {
                best = d;
                winner = p;
            }
        }
        if (winner != null) claim(server, w, r, gem, ie, winner);
    }

    private static void claim(MinecraftServer server, ServerWorld w, RitualRecord r, Gem gem, ItemEntity ie, ServerPlayerEntity winner) {
        String serial = DivineRegistry.claimManifested(r.gem, r.id, winner.getUuid()); // the atomic decision
        if (serial == null) {
            GodForged.LOG.warn("Claim of {} by {} was refused by the registry; nothing was given", r.gem, winner.getName().getString());
            return;
        }
        RegistryHooks.expectRemoval(ie.getUuid());
        ie.discard();
        GemGuard.give(winner, GemGuard.stack(gem, serial, true));
        GemGuard.syncAll(server);
        RitualFx.claim(w, r, winner.getEntityPos());
        MutableText name = Text.literal(winner.getName().getString()).formatted(Formatting.YELLOW, Formatting.BOLD);
        broadcastText(server, Text.literal("[DIVINE CLAIM] ").formatted(Formatting.GOLD, Formatting.BOLD)
                .append(name).append(Text.literal(" has claimed the ").formatted(Formatting.WHITE))
                .append(Text.literal(gem.displayName() + " gem").setStyle(Style.EMPTY.withColor(gem.color).withBold(true)))
                .append(Text.literal("!").formatted(Formatting.WHITE)));
        finish(server, w, r);
    }

    // ------------------------------------------------------------------ ending

    private static void finish(MinecraftServer server, ServerWorld w, RitualRecord r) {
        for (UUID u : GUARDIANS) {
            Entity e = w.getEntity(u);
            if (e != null) e.discard();
        }
        GUARDIANS.clear();
        BOLTS.clear();
        ItemEntity ie = previewOf(w, r);
        if (ie != null) {
            RegistryHooks.expectRemoval(ie.getUuid());
            ie.discard();
        }
        forceChunk(w, r, false);
        DivineRegistry.clearRitual();
    }

    private static void collapse(MinecraftServer server, RitualRecord r, String message) {
        ServerWorld w = world(server, r.dim);
        DivineRegistry.cancelReservation(r.gem, r.id); // frees the gem (revokes a manifested serial too)
        if (w != null) finish(server, w, r);
        else DivineRegistry.clearRitual();
        broadcastText(server, message);
    }

    public static boolean cancel(MinecraftServer server, String reason) {
        RitualRecord r = DivineRegistry.ritual();
        if (r == null) return false;
        collapse(server, r, reason);
        return true;
    }

    public static void cancelForGem(MinecraftServer server, String gem, String reason) {
        RitualRecord r = DivineRegistry.ritual();
        if (r != null && r.gem.equals(gem)) collapse(server, r, reason);
    }

    // ------------------------------------------------------------------ startup and entity bookkeeping

    public static void onServerStarted(MinecraftServer server) {
        RitualRecord r = DivineRegistry.ritual();
        if (r == null) return;
        ServerWorld w = world(server, r.dim);
        DivineRegistry.Status st = DivineRegistry.status(r.gem);
        boolean consistent = st == DivineRegistry.Status.RESERVED && r.id.equals(DivineRegistry.ritualIdOf(r.gem));
        if (!consistent && st == DivineRegistry.Status.AVAILABLE) consistent = DivineRegistry.reserve(r.gem, r.id); // repair a half-written state
        if (!consistent || w == null) {
            GodForged.LOG.warn("Ritual {} no longer matches the registry; clearing it", r.id);
            DivineRegistry.clearRitual();
            return;
        }
        forceChunk(w, r, true); // forced chunks normally persist; make sure
        GodForged.LOG.info("Ritual {} for {} resumed at {} ticks of {}", r.id, r.gem, r.elapsed, r.total);
    }

    public static void onEntityLoad(Entity e) {
        RitualRecord r = DivineRegistry.ritual();
        for (String tag : e.getCommandTags()) {
            if (tag.startsWith(GUARD_TAG)) {
                if (r == null || !tag.equals(GUARD_TAG + r.id)) e.discard();
                else GUARDIANS.add(e.getUuid());
                return;
            }
            if (tag.equals(GEM_TAG)) {
                if (r == null || r.itemEntity == null || !r.itemEntity.equals(e.getUuid().toString())) e.discard();
                return;
            }
        }
    }

    // ------------------------------------------------------------------ messages

    public static String statusLine(MinecraftServer server) {
        RitualRecord r = DivineRegistry.ritual();
        if (r == null) return "No ritual is active.";
        Gem gem = Gems.get(r.gem);
        String name = gem == null ? r.gem : gem.displayName();
        String where = prettyDim(r.dim) + " (" + r.dim + ") X: " + r.x + ", Y: " + r.y + ", Z: " + r.z;
        if (r.manifested) return name + " gem MANIFESTED at " + where + " - first to reach it claims it!";
        long remain = r.total - r.elapsed;
        return name + " ritual at " + where + " - " + clock(remain) + " remaining, stage " + Math.max(0, r.lastStage) + "/4"
                + (r.pausedTicks > 0 ? " [PAUSED: core broken, collapses in " + clock(Config.ritualAbandonMinutes * 1200L - r.pausedTicks) + "]" : "");
    }

    private static void broadcastText(MinecraftServer server, String s) {
        broadcastText(server, Text.literal(s).formatted(Formatting.GOLD));
    }

    private static void broadcastText(MinecraftServer server, Text t) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) p.sendMessage(t, false);
    }

    private static void broadcastPause(MinecraftServer server, RitualRecord r, boolean paused) {
        Gem gem = Gems.get(r.gem);
        broadcastText(server, Text.literal(paused
                ? "[DIVINE DISTURBANCE] The ritual core of the " + gem.displayName() + " gem was broken at X: " + r.x + ", Y: " + r.y + ", Z: " + r.z + " - the countdown is PAUSED!"
                : "[DIVINE DISTURBANCE] The ritual core was restored. The " + gem.displayName() + " ritual resumes at " + clock(r.total - r.elapsed) + ".")
                .formatted(paused ? Formatting.RED : Formatting.GREEN, Formatting.BOLD));
    }

    /** The global coordinate broadcast: every online player, in every dimension, gets the exact location. */
    private static void broadcast(MinecraftServer server, RitualRecord r, String headline, net.minecraft.sound.SoundEvent sound, float pitch) {
        Gem gem = Gems.get(r.gem);
        long remain = r.manifested ? 0 : r.total - r.elapsed;
        MutableText gemName = Text.literal(gem.displayName()).setStyle(Style.EMPTY.withColor(gem.color).withBold(true));
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.sendMessage(Text.literal(" "), false);
            p.sendMessage(Text.literal("[DIVINE DISTURBANCE DETECTED]").formatted(Formatting.DARK_RED, Formatting.BOLD), false);
            p.sendMessage(Text.literal(headline).formatted(Formatting.GOLD, Formatting.BOLD), false);
            p.sendMessage(Text.literal("Gem: ").formatted(Formatting.GRAY).append(gemName), false);
            p.sendMessage(Text.literal("Dimension: ").formatted(Formatting.GRAY).append(Text.literal(prettyDim(r.dim) + " (" + r.dim + ")").formatted(Formatting.WHITE)), false);
            p.sendMessage(Text.literal("Coordinates: ").formatted(Formatting.GRAY)
                    .append(Text.literal("X: " + r.x + ", Y: " + r.y + ", Z: " + r.z).formatted(Formatting.AQUA, Formatting.BOLD)), false);
            p.sendMessage(Text.literal("Time Remaining: ").formatted(Formatting.GRAY).append(Text.literal(clock(remain)).formatted(Formatting.YELLOW, Formatting.BOLD)), false);
            p.sendMessage(Text.literal("Divine disturbance: " + gem.displayName() + " at " + r.x + ", " + r.y + ", " + r.z + " [" + prettyDim(r.dim) + "]")
                    .formatted(Formatting.RED, Formatting.BOLD), true);
            p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket(
                    net.minecraft.registry.entry.RegistryEntry.of(sound), SoundCategory.MASTER,
                    p.getX(), p.getY(), p.getZ(), 0.9f, pitch, p.getRandom().nextLong()));
        }
    }
}
