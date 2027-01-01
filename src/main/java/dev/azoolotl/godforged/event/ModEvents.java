package dev.azoolotl.godforged.event;

import dev.azoolotl.godforged.ability.Flags;
import dev.azoolotl.godforged.ability.ChronosAbilities;
import dev.azoolotl.godforged.effect.Disp;
import dev.azoolotl.godforged.effect.Props3D;
import dev.azoolotl.godforged.ability.MirageAbilities;
import dev.azoolotl.godforged.entity.MirageClones;
import dev.azoolotl.godforged.entity.Targeting;
import dev.azoolotl.godforged.ability.Scheduler;
import dev.azoolotl.godforged.ability.TempestAbilities;
import dev.azoolotl.godforged.ability.TempBlocks;
import dev.azoolotl.godforged.ability.TimeSlow;
import dev.azoolotl.godforged.data.GemData;
import dev.azoolotl.godforged.data.ModData;
import dev.azoolotl.godforged.effect.CameraFx;
import dev.azoolotl.godforged.effect.CoreBeacon;
import dev.azoolotl.godforged.entity.boss.Encounter;
import dev.azoolotl.godforged.effect.Fx;
import dev.azoolotl.godforged.effect.GemFx;
import dev.azoolotl.godforged.effect.Wave;
import dev.azoolotl.godforged.entity.Summons;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.gem.VitalisGem;
import dev.azoolotl.godforged.network.ServerNetworking;
import dev.azoolotl.godforged.registry.DivineRegistry;
import dev.azoolotl.godforged.registry.GemGuard;
import dev.azoolotl.godforged.registry.PlayerGems;
import dev.azoolotl.godforged.ritual.RitualManager;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;

import java.util.List;

/** Every event hook in one place; each is registered exactly once from GodForged#onInitialize. */
public final class ModEvents {
    private static final int RESURRECT_COOLDOWN_TICKS = 6000; // 5 minutes
    private static final int RESURRECT_INVULN_TICKS = 100;    // 5 seconds

    private ModEvents() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(ModEvents::tick);
        // The Origin Forge cannot be broken by anyone (players keep building and breaking their own blocks in it)
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !(world instanceof net.minecraft.server.world.ServerWorld sw) || !Encounter.protects(sw, pos));
        // Tempest passive: critical hits have a 20 % chance to call lightning (server side only)
        // Shogun's Oath: right-click turns it into the Shogun Blade (done here so it never depends on Item#use being reached)
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player instanceof ServerPlayerEntity sp && player.getStackInHand(hand).getItem() instanceof dev.azoolotl.godforged.item.ShogunsOathItem) {
                return dev.azoolotl.godforged.item.ShogunsOathItem.swear(sp, hand);
            }
            return ActionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity sp && MirageAbilities.isBroken(sp)) return ActionResult.FAIL; // Reality Break
            if (player instanceof ServerPlayerEntity sp && entity instanceof LivingEntity target) TempestAbilities.onAttack(sp, target);
            // Shogun Blade: a blocking player's shield is knocked out of use for 5 seconds
            if (player instanceof ServerPlayerEntity sp && sp.getMainHandStack().getItem() instanceof dev.azoolotl.godforged.item.ShogunBladeItem
                    && entity instanceof net.minecraft.entity.player.PlayerEntity victim && victim.isBlocking()) {
                net.minecraft.item.ItemStack shield = victim.getActiveItem();
                victim.getItemCooldownManager().set(shield, 100);
                victim.clearActiveItem();
                var sw = Compat.world(sp);
                Compat.sound(sw, victim.getEntityPos(), net.minecraft.sound.SoundEvents.ITEM_SHIELD_BREAK, 1.0f, 0.9f);
                Fx.burst(sw, ParticleTypes.CRIT, victim.getEntityPos().add(0, 1.2, 0), 14, 0.4, 0.2);
            }
            return ActionResult.PASS;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(ModEvents::allowDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(ModEvents::afterDamage);
        ServerLivingEntityEvents.ALLOW_DEATH.register(ModEvents::allowDeath);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity p) Scheduler.cancelFor(Compat.server(p), p.getUuid());
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            GemGuard.syncOwned(newPlayer); // ownership comes from the registry; nothing is re-issued on respawn
            ServerNetworking.syncAll(newPlayer);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerNetworking.syncAll(handler.player);
            GemGuard.onJoin(handler.player);
            Encounter.onJoin(handler.player); // a player who logged out inside an arena that no longer exists is brought home
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Scheduler.cancelFor(server, handler.player.getUuid()); // restores gravity, releases captured targets, ...
            Flags.clear(handler.player.getUuid());
            ChronosAbilities.forget(handler.player.getUuid());
            PlayerGems.clear(handler.player.getUuid());
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            Summons.track(entity);
            CoreBeacon.track(entity);
            RitualManager.onEntityLoad(entity);
            MirageClones.onLoad(entity);
            if (Disp.isStale(entity)) entity.discard(); // 3D props left over from before a restart
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            Summons.untrack(entity);
            GemGuard.onEntityUnload(entity, world);
            CoreBeacon.onUnload(entity); // frees a gem slot if its item was destroyed (void, cactus, despawn ...)
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                Scheduler.cancelFor(destination.getServer(), player.getUuid()));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            DivineRegistry.load(server);   // world-wide gem uniqueness data
            Encounter.recover(server);     // sweeps an arena left by a crash
            RitualManager.onServerStarted(server); // a running ritual continues where it stopped
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Encounter.shutdown(server);                                      // return players, remove the arena
            DivineRegistry.save();
            TempBlocks.clearAll();
            Props3D.clearAll();                                           // melt any ice before the world saves
            Scheduler.cancelAll(server);
        });
    }

    // ------------------------------------------------------------------ tick + passives

    private static void tick(MinecraftServer server) {
        Flags.tick++;
        Scheduler.tick(server);
        Summons.tick(server);
        Encounter.tick(server);
        GemGuard.tick(server);
            Props3D.tick(server);
        RitualManager.tick(server);
        CoreBeacon.tick(server, Flags.tick);
        TempBlocks.tick();
        if (Flags.tick % 4 == 0) ChronosAbilities.record(server);
        if (Flags.tick % 40 == 0) {
            TimeSlow.cleanup();
            MirageAbilities.cleanup();
        }
        if (Flags.tick % 20 == 0) passives(server);
    }

    private static void passives(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            GemData d = ModData.of(p);
            boolean hasVitalis = PlayerGems.has(p, "vitalis");
            if (!hasVitalis) VitalisGem.removeHealthBoost(p); // permanent boost ends when the gem does
            if (PlayerGems.of(p).isEmpty()) continue;
            for (Gem g : Gems.ALL.values()) {
                if (PlayerGems.has(p, g.id)) g.passive(p, Flags.tick);
            }
            if (Flags.tick % 40 == 0) { // subtle idle aura around whoever is holding a gem
                Gem held = Gems.of(p.getMainHandStack());
                if (held != null && PlayerGems.has(p, held.id)) GemFx.idleAura(p, held);
            }
        }
    }

    // ------------------------------------------------------------------ damage filter

    private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        // Mirage decoys just dissolve; nothing can hurt or kill them for real
        if (MirageClones.isClone(entity)) { // a copy is a real body: it can be hit, unless the hit comes from its owner or the owner's friends
            net.minecraft.entity.Entity att = source.getAttacker();
            java.util.UUID owner = MirageClones.ownerOf(entity);
            if (att != null && owner != null) {
                if (att.getUuid().equals(owner) || MirageClones.isClone(att)) return false;
                if (att instanceof ServerPlayerEntity ap) {
                    ServerPlayerEntity ownerPlayer = Compat.server(ap).getPlayerManager().getPlayer(owner);
                    if (ownerPlayer != null && Targeting.isProtected(ownerPlayer, ap)) return false;
                }
            }
            return true;
        }
        // Reality Break: an afflicted attacker cannot hurt anybody (utilities still work)
        if (source.getAttacker() instanceof LivingEntity afflicted && MirageAbilities.isBroken(afflicted)) return false;
        // Dominion summons never hurt their owner / trusted allies / sibling summons
        if (source.getAttacker() != null && Summons.protects(source.getAttacker(), entity)) return false;
        if (source.getSource() != null && Summons.protects(source.getSource(), entity)) return false;

        if (entity instanceof ServerPlayerEntity p) {
            if (Flags.untouchable(p.getUuid())) return false; // Ascension / Pursuit / Cataclysm / resurrection
            if (source.isOf(DamageTypes.FREEZE) && PlayerGems.has(p, "kragon") && Flags.tick % 3 != 0) return false; // Kragon: freezing hurts a third as often
            if ((source.getAttacker() != null || source.getSource() != null) && PlayerGems.has(p, "mirage")
                    && java.util.concurrent.ThreadLocalRandom.current().nextDouble() < dev.azoolotl.godforged.data.Config.mirageEvadeChance) {
                var ew = Compat.world(p); // Mirage passive: the attack lands on a reflection and deals no damage
                Fx.burst(ew, ParticleTypes.REVERSE_PORTAL, p.getEntityPos().add(0, 1, 0), 30, 0.5, 0.3);
                Fx.burst(ew, ParticleTypes.END_ROD, p.getEntityPos().add(0, 1, 0), 10, 0.4, 0.2);
                Compat.sound(ew, p.getEntityPos(), net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.0f, 1.5f);
                Msg.bar(p, "Evaded!");
                return false;
            }
            if (source.isOf(DamageTypes.FREEZE) && PlayerGems.has(p, "glacies")) return false; // Glacies: immune to freezing
            if (source.isOf(DamageTypes.FALL) && Flags.noFall(p.getUuid())) return false;
            if (isGodforgedImmune(source) && PlayerGems.has(p, "godforged")) {
                return false; // GODFORGED passive: fire, wither and fall immunity
            }
        }
        return true;
    }

    private static boolean isGodforgedImmune(DamageSource s) {
        return s.isOf(DamageTypes.FALL) || s.isOf(DamageTypes.IN_FIRE) || s.isOf(DamageTypes.ON_FIRE)
                || s.isOf(DamageTypes.LAVA) || s.isOf(DamageTypes.HOT_FLOOR) || s.isOf(DamageTypes.WITHER);
    }

    /** Last Bastion: heal a share of every hit. heal() fires no damage event, and a guard flag blocks re-entry. */
    private static void afterDamage(LivingEntity entity, DamageSource source, float baseDamage, float damageTaken, boolean blocked) {
        // Shogun Blade passive: Bloodthirst
        if (damageTaken > 0 && source.getAttacker() instanceof ServerPlayerEntity bp && bp != entity
                && bp.getMainHandStack().getItem() instanceof dev.azoolotl.godforged.item.ShogunBladeItem) {
            dev.azoolotl.godforged.ability.ShogunAbilities.bloodthirst(bp, damageTaken);
        }
        if (damageTaken > 0 && entity instanceof ServerPlayerEntity vp && source.getAttacker() instanceof LivingEntity att && att != vp
                && PlayerGems.has(vp, "glacies")) {
            // Glacies passive: whoever strikes the bearer is chilled
            att.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 0, false, true, true));
            att.setFrozenTicks(Math.min(220, att.getFrozenTicks() + 70));
            Fx.burst(Compat.world(vp), ParticleTypes.SNOWFLAKE, att.getEntityPos().add(0, att.getHeight() * 0.5, 0), 12, 0.4, 0.05);
        }
        if (damageTaken <= 0 || !(entity instanceof ServerPlayerEntity p)) return;
        Flags.F f = Flags.of(p.getUuid());
        if (!f.bastion || f.healing) return;
        f.healing = true;
        try {
            p.heal(damageTaken * 0.5f);
        } finally {
            f.healing = false;
        }
    }

    // ------------------------------------------------------------------ death handling

    private static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (MirageClones.isClone(entity)) {
            MirageClones.pop(entity);
            return false;
        }
        if (!(entity instanceof ServerPlayerEntity p)) return true;
        GemData d = ModData.of(p);
        boolean unrevivable = source.isOf(DamageTypes.GENERIC_KILL) || source.isOf(DamageTypes.OUT_OF_WORLD);
        long now = Compat.server(p).getOverworld().getTime();

        if (!unrevivable && PlayerGems.has(p, "vitalis") && d.resurrectReadyAt <= now) {
            resurrect(p, d, now);
            return false; // death cancelled; fires at most once per recharge cycle
        }
        // A gem always falls out of the inventory when its holder dies, even with keepInventory. It is never re-issued.
        GemGuard.dropAll(p);
        return true;
    }

    private static void resurrect(ServerPlayerEntity p, GemData d, long now) {
        d.resurrectReadyAt = now + RESURRECT_COOLDOWN_TICKS;
        ServerNetworking.syncCooldown(p, "vitalis:res", d.resurrectReadyAt);
        p.clearStatusEffects(); // cleanses wither / poison that would instantly kill again
        VitalisGem.ensureHealthBoost(p); // permanent boost back before health is computed
        p.setFireTicks(0);
        p.setHealth(Math.max(10.0f, p.getMaxHealth() * 0.6f));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 2, false, true, true));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 200, 2, false, true, true));
        Flags.F f = Flags.of(p.getUuid());
        f.untouchableUntil = Flags.tick + RESURRECT_INVULN_TICKS; // ~5 s of invulnerability
        f.noFallUntil = Flags.tick + RESURRECT_INVULN_TICKS + 40;
        Compat.resetFall(p);
        var w = Compat.world(p);
        Fx.burst(w, ParticleTypes.TOTEM_OF_UNDYING, p.getEntityPos().add(0, 1, 0), 60, 0.6, 0.5);
        Fx.pillar(w, ParticleTypes.END_ROD, p.getEntityPos(), 8, 0.4);
        Wave.spawn(w, p.getEntityPos().add(0, 0.3, 0), ParticleTypes.HAPPY_VILLAGER, 9, 9, 0);
        Wave.spawn(w, p.getEntityPos().add(0, 0.3, 0), ParticleTypes.END_ROD, 6, 7, 2);
        CameraFx.shake(w, p.getEntityPos(), 24, 0.6f, 8, 0.05f);
        Compat.sound(w, p.getEntityPos(), SoundEvents.ITEM_TOTEM_USE, 1.5f, 1.0f);
        Msg.chat(p, "Vitalis pulls you back from death. Recharging for 5 minutes.");
    }
}
