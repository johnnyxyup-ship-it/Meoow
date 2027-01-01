package dev.azoolotl.godforged.ritual;

import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One ritual per gem: the ingredients (all consumed at activation) and the ritual's own soundscape and altar
 * animation. Particle palettes come from GemFx. There is no crafting recipe for any gem.
 */
public final class RitualRecipes {
    public record Ing(Item item, int count) {}

    /** ambient: loops while it burns; pulse: on every stage; finish: on manifestation. points/spin shape the altar sigil. */
    public record Style(String ambient, String pulse, String finish, float pitch, int points, double spin) {}

    public record Recipe(String gem, List<Ing> ingredients, Style style) {}

    public static final Map<String, Recipe> ALL = new LinkedHashMap<>();

    private static void add(String gem, Style style, Ing... ing) {
        ALL.put(gem, new Recipe(gem, List.of(ing), style));
    }

    static {
        add("godforged", new Style("minecraft:block.beacon.ambient", "minecraft:block.bell.resonate", "minecraft:item.totem.use", 1.2f, 8, 0.6),
                new Ing(Items.NETHER_STAR, 1), new Ing(Items.GOLD_BLOCK, 8), new Ing(Items.DIAMOND_BLOCK, 2), new Ing(Items.TOTEM_OF_UNDYING, 1));
        add("crimson", new Style("minecraft:block.fire.ambient", "minecraft:entity.blaze.shoot", "minecraft:entity.wither.spawn", 0.7f, 5, -0.8),
                new Ing(Items.WITHER_SKELETON_SKULL, 1), new Ing(Items.BLAZE_ROD, 16), new Ing(Items.NETHERITE_INGOT, 1), new Ing(Items.CRYING_OBSIDIAN, 8));
        add("azure_void", new Style("minecraft:block.portal.ambient", "minecraft:block.end_portal.spawn", "minecraft:entity.ender_dragon.growl", 0.8f, 7, 0.4),
                new Ing(Items.ENDER_EYE, 12), new Ing(Items.DRAGON_BREATH, 2), new Ing(Items.ECHO_SHARD, 4), new Ing(Items.CRYING_OBSIDIAN, 8));
        add("vitalis", new Style("minecraft:block.conduit.ambient", "minecraft:entity.player.levelup", "minecraft:item.totem.use", 1.4f, 6, 0.3),
                new Ing(Items.TOTEM_OF_UNDYING, 1), new Ing(Items.GOLDEN_APPLE, 8), new Ing(Items.EMERALD_BLOCK, 4), new Ing(Items.HEART_OF_THE_SEA, 1));
        add("dominion", new Style("minecraft:entity.evoker.prepare_summon", "minecraft:entity.warden.heartbeat", "minecraft:entity.warden.emerge", 0.6f, 6, -0.5),
                new Ing(Items.NETHERITE_INGOT, 2), new Ing(Items.EMERALD_BLOCK, 8), new Ing(Items.DIAMOND_BLOCK, 4), new Ing(Items.NETHERITE_SCRAP, 8));
        add("cataclysm", new Style("minecraft:entity.tnt.primed", "minecraft:entity.generic.explode", "minecraft:entity.dragon_fireball.explode", 0.5f, 4, 1.0),
                new Ing(Items.TNT, 64), new Ing(Items.FIRE_CHARGE, 16), new Ing(Items.NETHERITE_INGOT, 2), new Ing(Items.OBSIDIAN, 16));
        add("tempest", new Style("minecraft:weather.rain.above", "minecraft:entity.lightning_bolt.thunder", "minecraft:entity.lightning_bolt.thunder", 1.3f, 3, 1.2),
                new Ing(Items.LIGHTNING_ROD, 8), new Ing(Items.HEART_OF_THE_SEA, 1), new Ing(Items.PRISMARINE_CRYSTALS, 16), new Ing(Items.AMETHYST_BLOCK, 8));
        add("chronos", new Style("minecraft:block.comparator.click", "minecraft:block.bell.resonate", "minecraft:item.totem.use", 1.0f, 12, 0.1),
                new Ing(Items.CLOCK, 8), new Ing(Items.ECHO_SHARD, 4), new Ing(Items.GOLD_BLOCK, 8), new Ing(Items.ENDER_PEARL, 16));
        add("umbra", new Style("minecraft:entity.enderman.stare", "minecraft:block.sculk_shrieker.shriek", "minecraft:entity.wither.death", 0.5f, 5, -0.3),
                new Ing(Items.WITHER_SKELETON_SKULL, 1), new Ing(Items.SCULK_CATALYST, 2), new Ing(Items.INK_SAC, 16), new Ing(Items.PHANTOM_MEMBRANE, 8));
        add("glacies", new Style("minecraft:entity.player.hurt_freeze", "minecraft:block.glass.break", "minecraft:block.amethyst_block.resonate", 1.6f, 6, 0.25),
                new Ing(Items.BLUE_ICE, 32), new Ing(Items.PACKED_ICE, 32), new Ing(Items.ECHO_SHARD, 4), new Ing(Items.SCULK, 16));
        add("mirage", new Style("minecraft:block.amethyst_block.chime", "minecraft:block.amethyst_cluster.break", "minecraft:entity.illusioner.cast_spell", 1.0f, 9, 0.5),
                new Ing(Items.ENDER_EYE, 8), new Ing(Items.PHANTOM_MEMBRANE, 16), new Ing(Items.DRAGON_BREATH, 4), new Ing(Items.AMETHYST_SHARD, 32), new Ing(Items.SPYGLASS, 1));
        add("kragon", new Style("minecraft:entity.ender_dragon.ambient", "minecraft:entity.ender_dragon.flap", "minecraft:entity.ender_dragon.growl", 0.6f, 5, -1.0),
                new Ing(Items.DRAGON_BREATH, 6), new Ing(Items.NETHERITE_INGOT, 2), new Ing(Items.MAGMA_BLOCK, 32), new Ing(Items.BLAZE_ROD, 16));
    }

    private RitualRecipes() {}

    public static Recipe get(String gem) {
        return ALL.get(gem);
    }

    /** Resolves a sound id; never null (falls back to the beacon). */
    public static SoundEvent sound(String id) {
        SoundEvent s = Registries.SOUND_EVENT.get(Identifier.tryParse(id));
        return s != null ? s : SoundEvents.BLOCK_BEACON_AMBIENT;
    }
}
