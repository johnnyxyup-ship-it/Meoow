package dev.azoolotl.godforged.ability;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.data.GemData;
import dev.azoolotl.godforged.data.ModData;
import dev.azoolotl.godforged.effect.GemFx;
import dev.azoolotl.godforged.gem.Ability;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.gem.ShogunBlade;
import dev.azoolotl.godforged.network.ServerNetworking;
import dev.azoolotl.godforged.util.Compat;
import dev.azoolotl.godforged.util.Msg;
import net.minecraft.server.network.ServerPlayerEntity;

/** The only entry point for activating abilities. Everything is validated here, server side. */
public final class AbilityManager {
    private AbilityManager() {}

    /** Slots 1 and 2 are the gem keys (G, H). Slots 3 and 4 are the Shogun Blade's own keys (R, V). */
    public static void request(ServerPlayerEntity p, int slot) {
        if (slot < 1 || slot > 4) return;
        Flags.F flags = Flags.of(p.getUuid());
        if (Flags.tick - flags.lastRequest < 4) return; // packet-spam / duplicate guard
        flags.lastRequest = Flags.tick;
        if (!p.isAlive() || p.isSpectator()) return;

        Gems.Selection sel;
        int abilitySlot = slot;
        if (slot >= 3) {
            Gem blade = ShogunBlade.heldBy(p);
            if (blade == null) {
                Msg.bar(p, "Hold the Shogun Blade to use its abilities.");
                return;
            }
            sel = new Gems.Selection(blade, p.getMainHandStack(), null);
            abilitySlot = slot - 2;
        } else {
            // the stack must be the registry's current legitimate item, attuned, and bound to this player
            sel = Gems.select(p);
            if (sel == null) { // no gem at all: G and H fall back to the blade, if it is in hand
                Gem blade = ShogunBlade.heldBy(p);
                if (blade == null) return;
                sel = new Gems.Selection(blade, p.getMainHandStack(), null);
            }
        }
        if (sel.error() != null) {
            Msg.bar(p, sel.error());
            return;
        }
        Gem gem = sel.gem();
        GemData data = ModData.of(p);
        Ability ability = gem.ability(abilitySlot);
        String key = gem.id + ":" + abilitySlot;
        long now = Compat.server(p).getOverworld().getTime();
        long end = data.cooldownEnd(key);
        if (end > now) {
            Msg.bar(p, ability.name() + " ready in " + ((end - now + 19) / 20) + "s");
            return;
        }
        if (Scheduler.busy(p.getUuid())) {
            Msg.bar(p, "Another ability is still active.");
            return;
        }
        boolean started;
        try {
            started = ability.exec().run(p);
        } catch (Throwable t) {
            GodForged.LOG.error("Ability {} failed for {}", key, p.getName().getString(), t);
            Msg.chat(p, "That ability failed (" + t.getClass().getSimpleName() + "). The server log has the details.");
            started = false;
        }
        if (started) {
            long newEnd = now + ability.cooldownTicks();
            data.cooldowns.put(key, newEnd);
            ServerNetworking.syncCooldown(p, key, newEnd);
            GemFx.activation(p, gem, abilitySlot);   // build-up, flash, gem animation + layered sound + 3D props
            Msg.bar(p, ability.name() + "!");
        }
    }
}
