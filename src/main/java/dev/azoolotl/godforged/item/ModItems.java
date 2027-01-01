package dev.azoolotl.godforged.item;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DamageResistantComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModItems {
    public static final Map<String, GemItem> GEMS = new LinkedHashMap<>();
    public static Item FORGEMASTERS_CORE;
    public static Item SHOGUN_BLADE;
    public static Item SHOGUNS_OATH;

    private ModItems() {}

    private static <T extends Item> T reg(String name, java.util.function.Function<Item.Settings, T> factory, Item.Settings base) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, GodForged.id(name));
        return Registry.register(Registries.ITEM, key, factory.apply(base.registryKey(key)));
    }

    public static void register() {
        // gems are immune to explosions (the damage-type tag is data/godforged/tags/damage_type/gem_immune.json)
        TagKey<net.minecraft.entity.damage.DamageType> immune = TagKey.of(RegistryKeys.DAMAGE_TYPE, GodForged.id("gem_immune"));
        for (Gem g : Gems.ALL.values()) {
            Item.Settings settings = new Item.Settings()
                    .maxCount(1)
                    .rarity(Rarity.EPIC)
                    .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)
                    .component(DataComponentTypes.DAMAGE_RESISTANT, new DamageResistantComponent(immune))
                    .component(DataComponentTypes.LORE, new LoreComponent(GemLore.lines(g, false)));
            GEMS.put(g.id, reg(g.id, s -> new GemItem(s, g), settings));
        }
        FORGEMASTERS_CORE = reg("forgemasters_core", ForgemasterCoreItem::new, new Item.Settings()
                .maxCount(1).rarity(Rarity.EPIC)
                .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)
                .component(DataComponentTypes.LORE, new LoreComponent(List.of(
                        Text.literal("A fragment of the First Forgemaster's heart.").formatted(Formatting.GRAY, Formatting.ITALIC),
                        Text.literal(" "),
                        Text.literal("Right-click to choose ONE gem.").formatted(Formatting.GOLD),
                        Text.literal("Gems already claimed are locked.").formatted(Formatting.GRAY),
                        Text.literal("Only one exists. Hold it if you can.").formatted(Formatting.RED)))));
        SHOGUNS_OATH = reg("shogun_oath", ShogunsOathItem::new, new Item.Settings()
                .maxCount(1).rarity(Rarity.EPIC)
                .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)
                .component(DataComponentTypes.LORE, new LoreComponent(List.of(
                        Text.literal("A vow sealed in the last guardian's blood.").formatted(Formatting.GRAY, Formatting.ITALIC),
                        Text.literal(" "),
                        Text.literal("Right-click to swear it and receive").formatted(Formatting.GOLD),
                        Text.literal("the Shogun Blade. The oath is used up.").formatted(Formatting.GOLD)))));
        SHOGUN_BLADE = reg("shogun_blade", ShogunBladeItem::new, new Item.Settings()
                .maxCount(1).rarity(Rarity.EPIC)
                .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)
                .component(DataComponentTypes.LORE, new LoreComponent(GemLore.lines(dev.azoolotl.godforged.gem.ShogunBlade.GEM, false)))
                // netherite axe damage (10) with netherite sword attack speed (1.6)
                .attributeModifiers(net.minecraft.component.type.AttributeModifiersComponent.builder()
                        .add(net.minecraft.entity.attribute.EntityAttributes.ATTACK_DAMAGE,
                                new net.minecraft.entity.attribute.EntityAttributeModifier(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID, 9.0,
                                        net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_VALUE),
                                net.minecraft.component.type.AttributeModifierSlot.MAINHAND)
                        .add(net.minecraft.entity.attribute.EntityAttributes.ATTACK_SPEED,
                                new net.minecraft.entity.attribute.EntityAttributeModifier(Item.BASE_ATTACK_SPEED_MODIFIER_ID, -2.4,
                                        net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_VALUE),
                                net.minecraft.component.type.AttributeModifierSlot.MAINHAND)
                        .build()));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            GEMS.values().forEach(entries::add);
            entries.add(FORGEMASTERS_CORE);
            entries.add(SHOGUN_BLADE);
            entries.add(SHOGUNS_OATH);
        });
    }
}
