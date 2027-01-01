package dev.azoolotl.godforged.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.azoolotl.godforged.ability.Flags;
import dev.azoolotl.godforged.ability.Scheduler;
import dev.azoolotl.godforged.data.Config;
import dev.azoolotl.godforged.data.GemData;
import dev.azoolotl.godforged.data.ModData;
import dev.azoolotl.godforged.entity.Summons;
import dev.azoolotl.godforged.registry.DivineRegistry;
import dev.azoolotl.godforged.registry.GemGuard;
import dev.azoolotl.godforged.ritual.RitualManager;
import net.minecraft.server.MinecraftServer;
import dev.azoolotl.godforged.entity.boss.Encounter;
import dev.azoolotl.godforged.gem.Ability;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.network.ServerNetworking;
import dev.azoolotl.godforged.util.Compat;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * /godforged give|remove|list|inspect|reset|reload|summons (op level 2)
 * /godforged trust add|remove|list (any player: manages their own protected allies)
 */
public final class GodForgedCommand {
    private static final SuggestionProvider<ServerCommandSource> GEM_SUGGESTIONS =
            (ctx, builder) -> CommandSource.suggestMatching(Gems.ALL.keySet(), builder);

    private GodForgedCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(build()));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> build() {
        return literal("godforged")
                .then(literal("give").requires(Compat::isAdmin)
                        .then(argument("gem", StringArgumentType.word()).suggests(GEM_SUGGESTIONS)
                                .then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::give))))
                .then(literal("remove").requires(Compat::isAdmin)
                        .then(argument("gem", StringArgumentType.word()).suggests(GEM_SUGGESTIONS)
                                .then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::remove))))
                .then(literal("recipe")
                        .executes(ctx -> recipe(ctx, null))
                        .then(argument("gem", StringArgumentType.word()).suggests(GEM_SUGGESTIONS)
                                .executes(ctx -> recipe(ctx, StringArgumentType.getString(ctx, "gem")))))
                .then(literal("list").requires(Compat::isAdmin).executes(GodForgedCommand::list))
                .then(literal("reload").requires(Compat::isAdmin).executes(GodForgedCommand::reload))
                .then(literal("inspect").requires(Compat::isAdmin)
                        .then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::inspect)))
                .then(literal("reset").requires(Compat::isAdmin)
                        .then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::reset)))
                .then(literal("summons").requires(Compat::isAdmin)
                        .then(literal("remove")
                                .then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::removeSummons))))
                .then(literal("item").requires(Compat::isAdmin)
                        .then(literal("blade").then(argument("player", EntityArgumentType.player()).executes(ctx -> giveItem(ctx, true))))
                        .then(literal("oath").then(argument("player", EntityArgumentType.player()).executes(ctx -> giveItem(ctx, false)))))
                .then(literal("boss").requires(Compat::isAdmin)
                        .then(literal("summon").then(literal("forgemaster").executes(GodForgedCommand::bossSummon))
                                .then(literal("shogun").executes(GodForgedCommand::shogunSummon)))
                        .then(literal("despawn").executes(GodForgedCommand::bossDespawn)
                                .then(literal("shogun").executes(GodForgedCommand::shogunDespawn)))
                        .then(literal("status").executes(GodForgedCommand::bossStatus))
                        .then(literal("reset").executes(GodForgedCommand::bossReset)))
                .then(literal("registry").executes(GodForgedCommand::registry))
                .then(literal("ritual")
                        .then(literal("status").executes(GodForgedCommand::ritualStatus))
                        .then(literal("start").requires(Compat::isAdmin).executes(GodForgedCommand::ritualStartAny)
                                .then(argument("gem", StringArgumentType.word()).suggests(GEM_SUGGESTIONS).executes(c -> ritualStart(c, 12000))
                                        .then(argument("seconds", com.mojang.brigadier.arguments.IntegerArgumentType.integer(10, 600))
                                                .executes(c -> ritualStart(c, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "seconds") * 20)))))
                        .then(literal("cancel").requires(Compat::isAdmin).executes(GodForgedCommand::ritualCancel)))
                .then(literal("release").requires(Compat::isAdmin)
                        .then(argument("gem", StringArgumentType.word()).suggests(GEM_SUGGESTIONS).executes(GodForgedCommand::release)))
                .then(literal("debug").requires(Compat::isAdmin).executes(GodForgedCommand::debug))
                .then(literal("core").requires(Compat::isAdmin)
                        .then(literal("give").then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::coreGive))))
                .then(literal("trust")
                        .then(literal("add").then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::trustAdd)))
                        .then(literal("remove").then(argument("player", EntityArgumentType.player()).executes(GodForgedCommand::trustRemove)))
                        .then(literal("list").executes(GodForgedCommand::trustList)));
    }

    private static Gem gem(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        String id = StringArgumentType.getString(c, "gem").toLowerCase(Locale.ROOT);
        Gem g = Gems.get(id);
        if (g == null) {
            throw new SimpleCommandExceptionType(Text.literal("Unknown gem '" + id + "'. Use /godforged list")).create();
        }
        return g;
    }

    private static int give(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        Gem g = gem(c);
        ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "player");
        // validated by the Divine Registry: a claimed or reserved gem can never be handed out a second time
        String serial = DivineRegistry.claimAvailable(g.id, target.getUuid(), "admin give");
        if (serial == null) {
            throw new SimpleCommandExceptionType(Text.literal("The " + g.displayName() + " gem is already "
                    + DivineRegistry.status(g.id).name().toLowerCase(Locale.ROOT) + ". Use /godforged release " + g.id + " first.")).create();
        }
        GemGuard.give(target, GemGuard.stack(g, serial, true));
        GemGuard.syncAll(c.getSource().getServer());
        c.getSource().sendFeedback(() -> Text.literal("Gave the " + g.displayName() + " gem to " + target.getName().getString()), true);
        return 1;
    }

    private static int remove(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        Gem g = gem(c);
        ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "player");
        GemData d = ModData.of(target);
        boolean wasOwner = target.getUuid().equals(DivineRegistry.ownerOf(g.id));
        Gems.removeItems(target, g.id);
        if (wasOwner) DivineRegistry.release(g.id, "admin remove from " + target.getName().getString());
        Scheduler.cancelFor(c.getSource().getServer(), target.getUuid());
        for (int slot = 1; slot <= 2; slot++) {
            String key = g.id + ":" + slot;
            if (d.cooldowns.remove(key) != null) ServerNetworking.syncCooldown(target, key, 0);
        }
        if (g.id.equals("dominion")) Summons.removeAll(target.getUuid());
        if (g.id.equals("vitalis")) dev.azoolotl.godforged.gem.VitalisGem.removeHealthBoost(target);
        GemGuard.syncAll(c.getSource().getServer());
        c.getSource().sendFeedback(() -> Text.literal(wasOwner
                ? "Removed the " + g.displayName() + " gem from " + target.getName().getString() + " and freed its world slot"
                : target.getName().getString() + " did not own the " + g.displayName() + " gem"), true);
        return wasOwner ? 1 : 0;
    }

    private static int registry(CommandContext<ServerCommandSource> c) {
        boolean admin = Compat.isAdmin(c.getSource());
        c.getSource().sendFeedback(() -> Text.literal("=== Divine Registry ===").formatted(net.minecraft.util.Formatting.GOLD), false);
        for (Gem g : Gems.ALL.values()) {
            DivineRegistry.Status st = DivineRegistry.status(g.id);
            net.minecraft.util.Formatting color = st == DivineRegistry.Status.AVAILABLE ? net.minecraft.util.Formatting.GREEN
                    : st == DivineRegistry.Status.RESERVED ? net.minecraft.util.Formatting.YELLOW : net.minecraft.util.Formatting.RED;
            String extra = "";
            if (admin && st == DivineRegistry.Status.CLAIMED) {
                UUID o = DivineRegistry.ownerOf(g.id);
                ServerPlayerEntity op = o == null ? null : c.getSource().getServer().getPlayerManager().getPlayer(o);
                extra = " (" + (op != null ? op.getName().getString() : String.valueOf(o)) + ")";
            }
            String line = g.displayName() + ": " + st.name() + extra;
            c.getSource().sendFeedback(() -> Text.literal(line).formatted(color), false);
        }
        return Gems.ALL.size();
    }

    private static int ritualStatus(CommandContext<ServerCommandSource> c) {
        String line = RitualManager.statusLine(c.getSource().getServer());
        c.getSource().sendFeedback(() -> Text.literal(line).formatted(net.minecraft.util.Formatting.GOLD), false);
        return 1;
    }

    private static int ritualStartAny(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        for (Gem g : Gems.ALL.values()) {
            if (DivineRegistry.status(g.id) == DivineRegistry.Status.AVAILABLE) return doRitualStart(c, g.id, 12000);
        }
        throw new SimpleCommandExceptionType(Text.literal("No gem is available for a ritual.")).create();
    }

    private static int ritualStart(CommandContext<ServerCommandSource> c, int ticks) throws CommandSyntaxException {
        return doRitualStart(c, gem(c).id, ticks);
    }

    private static int doRitualStart(CommandContext<ServerCommandSource> c, String gemId, int ticks) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        String err = RitualManager.startAdmin(p, gemId, ticks / 20);
        if (err != null) throw new SimpleCommandExceptionType(Text.literal(err)).create();
        c.getSource().sendFeedback(() -> Text.literal("Test ritual started for " + gemId + " (" + ticks / 20 + " s). A Ritual Core was placed at your feet."), true);
        return 1;
    }

    private static int ritualCancel(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        if (!RitualManager.cancel(c.getSource().getServer(), "The ritual was cancelled by an administrator.")) {
            throw new SimpleCommandExceptionType(Text.literal("No ritual is active.")).create();
        }
        c.getSource().sendFeedback(() -> Text.literal("Ritual cancelled; its gem is available again."), true);
        return 1;
    }

    private static int release(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        Gem g = gem(c);
        MinecraftServer server = c.getSource().getServer();
        String ritual = DivineRegistry.ritualIdOf(g.id);
        if (ritual != null) RitualManager.cancelForGem(server, g.id, "released by an administrator");
        DivineRegistry.release(g.id, "admin release by " + c.getSource().getName());
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) Gems.removeItems(p, g.id); // old items are revoked anyway
        GemGuard.syncAll(server);
        c.getSource().sendFeedback(() -> Text.literal("The " + g.displayName() + " gem's world slot was released. Every old copy is now counterfeit."), true);
        return 1;
    }

    private static int debug(CommandContext<ServerCommandSource> c) {
        c.getSource().sendFeedback(() -> Text.literal("=== GODFORGED debug ===").formatted(net.minecraft.util.Formatting.GOLD), false);
        for (String l : DivineRegistry.describe()) c.getSource().sendFeedback(() -> Text.literal(l), false);
        c.getSource().sendFeedback(() -> Text.literal("Ritual: " + RitualManager.statusLine(c.getSource().getServer())), false);
        for (String l : DivineRegistry.recentLog(8)) c.getSource().sendFeedback(() -> Text.literal("log: " + l), false);
        return 1;
    }

    private static int coreGive(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "player");
        GemGuard.give(target, new net.minecraft.item.ItemStack(dev.azoolotl.godforged.item.ModItems.FORGEMASTERS_CORE));
        c.getSource().sendFeedback(() -> Text.literal("Gave a Forgemaster's Core to " + target.getName().getString()), true);
        return 1;
    }

    private static int list(CommandContext<ServerCommandSource> c) {
        for (Gem g : Gems.ALL.values()) {
            Ability a1 = g.ability(1), a2 = g.ability(2);
            c.getSource().sendFeedback(() -> Text.literal("- " + g.id + ": [G] " + a1.name() + " (" + a1.cooldownTicks() / 20
                    + "s), [H] " + a2.name() + " (" + a2.cooldownTicks() / 20 + "s)"), false);
        }
        return Gems.ALL.size();
    }

    private static int reload(CommandContext<ServerCommandSource> c) {
        Config.load();
        c.getSource().sendFeedback(() -> Text.literal("GODFORGED config reloaded."), true);
        return 1;
    }

    private static int inspect(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
        GemData d = ModData.of(t);
        long now = Compat.server(t).getOverworld().getTime();
        StringBuilder sb = new StringBuilder(t.getName().getString()).append(": gems=").append(DivineRegistry.ownedBy(t.getUuid()));
        sb.append(", trusted=").append(d.trusted.size()).append(", summons=").append(Summons.total(t.getUuid()));
        for (Map.Entry<String, Long> e : d.cooldowns.entrySet()) {
            long rem = e.getValue() - now;
            if (rem > 0) sb.append(", ").append(e.getKey()).append("=").append((rem + 19) / 20).append("s");
        }
        if (d.resurrectReadyAt > now) sb.append(", resurrection=").append((d.resurrectReadyAt - now + 19) / 20).append("s");
        c.getSource().sendFeedback(() -> Text.literal(sb.toString()), false);
        return 1;
    }

    private static int reset(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
        GemData d = ModData.of(t);
        for (String key : new ArrayList<>(d.cooldowns.keySet())) ServerNetworking.syncCooldown(t, key, 0);
        ServerNetworking.syncCooldown(t, "vitalis:res", 0);
        d.cooldowns.clear();
        d.resurrectReadyAt = 0;
        Scheduler.cancelFor(c.getSource().getServer(), t.getUuid());
        Flags.clear(t.getUuid());
        Summons.removeAll(t.getUuid());
        c.getSource().sendFeedback(() -> Text.literal("Reset gem state (cooldowns, active abilities, summons) for " + t.getName().getString()), true);
        return 1;
    }

    private static int removeSummons(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player");
        int n = Summons.removeAll(t.getUuid());
        c.getSource().sendFeedback(() -> Text.literal("Removed " + n + " summon(s) of " + t.getName().getString()), true);
        return n;
    }

    // ---- The First Forgemaster ----

    private static int bossSummon(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        String error = Encounter.summon(Compat.world(p), p.getEntityPos(), p);
        if (error != null) throw new SimpleCommandExceptionType(Text.literal(error)).create();
        c.getSource().sendFeedback(() -> Text.literal("The Origin Forge is forming above " + p.getName().getString() + ". Challengers within 20 blocks will be carried up."), true);
        return 1;
    }

    /** Anyone can read the ritual ingredients. Gems have no crafting recipe; each one is made at a Ritual Core altar. */
    private static int recipe(CommandContext<ServerCommandSource> c, String id) {
        java.util.List<String> ids = id == null ? new java.util.ArrayList<>(dev.azoolotl.godforged.ritual.RitualRecipes.ALL.keySet()) : java.util.List.of(id);
        c.getSource().sendFeedback(() -> Text.literal("Gem rituals (altar: Ritual Core = gold block, obsidian, nether star; 3x3 gold blocks, 16 chiseled quartz, 4 quartz pillars with sea lanterns)"), false);
        for (String g : ids) {
            dev.azoolotl.godforged.ritual.RitualRecipes.Recipe r = dev.azoolotl.godforged.ritual.RitualRecipes.ALL.get(g);
            dev.azoolotl.godforged.gem.Gem gem = dev.azoolotl.godforged.gem.Gems.get(g);
            if (r == null || gem == null) {
                c.getSource().sendError(Text.literal("Unknown gem: " + g));
                return 0;
            }
            StringBuilder sb = new StringBuilder(gem.displayName()).append(": ");
            for (int i = 0; i < r.ingredients().size(); i++) {
                var ing = r.ingredients().get(i);
                if (i > 0) sb.append(", ");
                sb.append(ing.count()).append("x ").append(ing.item().getName().getString());
            }
            String line = sb.toString();
            c.getSource().sendFeedback(() -> Text.literal(line), false);
        }
        return ids.size();
    }

    private static int giveItem(CommandContext<ServerCommandSource> c, boolean blade) throws CommandSyntaxException {
        ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "player");
        net.minecraft.item.ItemStack st = new net.minecraft.item.ItemStack(blade ? dev.azoolotl.godforged.item.ModItems.SHOGUN_BLADE : dev.azoolotl.godforged.item.ModItems.SHOGUNS_OATH);
        dev.azoolotl.godforged.registry.GemGuard.give(target, st);
        c.getSource().sendFeedback(() -> Text.literal("Gave " + (blade ? "the Shogun Blade" : "Shogun's Oath") + " to " + target.getName().getString() + "."), true);
        return 1;
    }

    private static int shogunSummon(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        String error = dev.azoolotl.godforged.entity.boss.LastShogunEntity.summon(Compat.world(p), p.getEntityPos().add(p.getRotationVector().multiply(1, 0, 1).normalize().multiply(6)));
        if (error != null) throw new SimpleCommandExceptionType(Text.literal(error)).create();
        c.getSource().sendFeedback(() -> Text.literal("The Last Shogun stirs."), true);
        return 1;
    }

    private static int shogunDespawn(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        int n = dev.azoolotl.godforged.entity.boss.LastShogunEntity.despawnAll(Compat.world(p));
        c.getSource().sendFeedback(() -> Text.literal(n == 0 ? "There is no Shogun here." : "The Last Shogun was dismissed."), true);
        return n;
    }

    private static int bossDespawn(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        Encounter e = Encounter.current();
        if (e == null) throw new SimpleCommandExceptionType(Text.literal("There is no Forgemaster encounter.")).create();
        e.abort("The Forgemaster has been dismissed.");
        c.getSource().sendFeedback(() -> Text.literal("Forgemaster dismissed. Players are being returned and the arena is being removed."), true);
        return 1;
    }

    private static int bossStatus(CommandContext<ServerCommandSource> c) {
        Encounter e = Encounter.current();
        String msg = e == null ? "No Forgemaster encounter is active." : e.status();
        c.getSource().sendFeedback(() -> Text.literal(msg), false);
        return 1;
    }

    private static int bossReset(CommandContext<ServerCommandSource> c) {
        Encounter e = Encounter.current();
        if (e != null) e.abort("The encounter was reset by an administrator.");
        else Encounter.recover(c.getSource().getServer()); // also sweeps any arena left over from a crash
        c.getSource().sendFeedback(() -> Text.literal("Forgemaster encounter reset."), true);
        return 1;
    }

    // ---- trust list (self-service) ----

    private static int trustAdd(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity self = c.getSource().getPlayerOrThrow();
        ServerPlayerEntity other = EntityArgumentType.getPlayer(c, "player");
        if (other == self) throw new SimpleCommandExceptionType(Text.literal("You are always protected from your own abilities.")).create();
        boolean added = ModData.of(self).trusted.add(other.getUuid());
        c.getSource().sendFeedback(() -> Text.literal(added
                ? other.getName().getString() + " is now protected from your gem abilities and summons."
                : other.getName().getString() + " is already trusted."), false);
        return 1;
    }

    private static int trustRemove(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity self = c.getSource().getPlayerOrThrow();
        ServerPlayerEntity other = EntityArgumentType.getPlayer(c, "player");
        boolean removed = ModData.of(self).trusted.remove(other.getUuid());
        c.getSource().sendFeedback(() -> Text.literal(removed
                ? other.getName().getString() + " is no longer trusted."
                : other.getName().getString() + " was not trusted."), false);
        return removed ? 1 : 0;
    }

    private static int trustList(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity self = c.getSource().getPlayerOrThrow();
        StringBuilder sb = new StringBuilder("Trusted allies: ");
        var pm = c.getSource().getServer().getPlayerManager();
        boolean any = false;
        for (UUID u : ModData.of(self).trusted) {
            ServerPlayerEntity p = pm.getPlayer(u);
            sb.append(any ? ", " : "").append(p != null ? p.getName().getString() : u.toString());
            any = true;
        }
        if (!any) sb.append("none");
        c.getSource().sendFeedback(() -> Text.literal(sb.toString()), false);
        return 1;
    }
}
