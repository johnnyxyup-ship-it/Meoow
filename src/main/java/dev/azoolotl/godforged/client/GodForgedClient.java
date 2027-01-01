package dev.azoolotl.godforged.client;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.gem.Ability;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import dev.azoolotl.godforged.network.AbilityPayload;
import dev.azoolotl.godforged.network.CameraFxPayload;
import dev.azoolotl.godforged.network.CooldownPayload;
import dev.azoolotl.godforged.network.GlidePayload;
import dev.azoolotl.godforged.network.VfxPayload;
import dev.azoolotl.godforged.client.boss.ForgemasterModel;
import dev.azoolotl.godforged.client.boss.ForgemasterRenderer;
import dev.azoolotl.godforged.entity.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

/** Two shared keybinds. The client only reports "key N pressed"; the server validates and executes. */
public class GodForgedClient implements ClientModInitializer {
    private static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(GodForged.id("main"));
    private static KeyBinding ability1;
    private static KeyBinding ability2;
    private static KeyBinding ability3;
    private static KeyBinding ability4;

    @Override
    public void onInitializeClient() {
        ClientSettings.load();
        EntityModelLayerRegistry.registerModelLayer(ForgemasterModel.LAYER, ForgemasterModel::getTexturedModelData);
        EntityRendererRegistry.register(ModEntities.FORGEMASTER, ForgemasterRenderer::new);
        EntityRendererRegistry.register(ModEntities.SHOGUN, dev.azoolotl.godforged.client.boss.LastShogunRenderer::new);
        ClientCommands.register();

        ability1 = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.godforged.ability1", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY));
        ability2 = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.godforged.ability2", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY));
        ability3 = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.godforged.ability3", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY));
        ability4 = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.godforged.ability4", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY));

        ClientPlayNetworking.registerGlobalReceiver(CooldownPayload.ID,
                (payload, context) -> ClientCooldowns.set(payload.key(), payload.endTime()));
        ClientPlayNetworking.registerGlobalReceiver(VfxPayload.ID, (payload, context) -> VfxClient.handle(payload));
        ClientPlayNetworking.registerGlobalReceiver(CameraFxPayload.ID,
                (payload, context) -> CameraShake.add(payload.shake(), payload.fov(), payload.ticks()));
        ClientPlayNetworking.registerGlobalReceiver(GlidePayload.ID, (payload, context) -> ClientGlide.set(payload.entityId(), payload.on()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientCooldowns.clear();
            ClientGlide.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(GodForgedClient::tick);
    }

    private static void tick(MinecraftClient mc) {
        VfxClient.tick(mc);
        ClientGlide.tick(mc);
        if (mc.player == null || mc.world == null) return;
        while (ability1.wasPressed()) press(mc, 1);
        while (ability2.wasPressed()) press(mc, 2);
        while (ability3.wasPressed()) press(mc, 3);
        while (ability4.wasPressed()) press(mc, 4);
        readyFeedback(mc);
    }

    /** Soft chime + action-bar line when a carried gem's ability comes off cooldown. */
    private static void readyFeedback(MinecraftClient mc) {
        for (String key : ClientCooldowns.pollReady(mc.world.getTime())) {
            int colon = key.indexOf(':');
            if (colon < 0) continue;
            boolean blade = key.startsWith("shogun_blade:");
            Gem gem = blade ? dev.azoolotl.godforged.gem.ShogunBlade.GEM : Gems.get(key.substring(0, colon));
            if (gem == null || (!blade && !Gems.carries(mc.player, gem.id))) continue;
            int slot = "2".equals(key.substring(colon + 1)) ? 2 : 1;
            mc.getSoundManager().play(new PositionedSoundInstance(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.MASTER, 0.9f + 0.3f * slot, 0.7f, net.minecraft.util.math.random.Random.create(), mc.player.getX(), mc.player.getY(), mc.player.getZ()));
            mc.player.sendMessage(Text.literal(gem.ability(slot).name() + " ready").formatted(Formatting.GREEN), true);
        }
    }

    private static void press(MinecraftClient mc, int slot) {
        if (mc.currentScreen != null) return;
        Gem gem;
        int s = slot; // the ability number inside the gem (1 or 2)
        if (slot >= 3) {
            gem = dev.azoolotl.godforged.gem.ShogunBlade.heldBy(mc.player);
            s = slot - 2;
            if (gem == null) {
                mc.player.sendMessage(Text.literal("Hold the Shogun Blade to use its abilities").formatted(Formatting.RED), true);
                return;
            }
        } else {
            gem = Gems.activeGem(mc.player);
        }
        if (gem == null) return; // not carrying a gem: keys do nothing
        Ability ability = gem.ability(s);
        long remaining = ClientCooldowns.remaining(gem.id + ":" + s, mc.world.getTime());
        if (remaining > 0) {
            mc.getSoundManager().play(new PositionedSoundInstance(SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.MASTER, 0.7f, 0.6f, net.minecraft.util.math.random.Random.create(), mc.player.getX(), mc.player.getY(), mc.player.getZ()));
            mc.player.sendMessage(Text.literal(ability.name() + " ready in " + ((remaining + 19) / 20) + "s")
                    .formatted(Formatting.RED), true);
            return;
        }
        ClientPlayNetworking.send(new AbilityPayload(slot));
    }
}
