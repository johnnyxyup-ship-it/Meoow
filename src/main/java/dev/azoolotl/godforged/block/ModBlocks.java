package dev.azoolotl.godforged.block;

import dev.azoolotl.godforged.GodForged;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Rarity;

public final class ModBlocks {
    public static Block RITUAL_CORE;
    public static Item RITUAL_CORE_ITEM;

    private ModBlocks() {}

    public static void register() {
        RegistryKey<Block> bk = RegistryKey.of(RegistryKeys.BLOCK, GodForged.id("ritual_core"));
        RITUAL_CORE = Registry.register(Registries.BLOCK, bk, new RitualCoreBlock(AbstractBlock.Settings.create()
                .registryKey(bk).strength(3.0f, 1200.0f).luminance(s -> 13).sounds(BlockSoundGroup.AMETHYST_BLOCK)
                .pistonBehavior(PistonBehavior.BLOCK)));
        RegistryKey<Item> ik = RegistryKey.of(RegistryKeys.ITEM, GodForged.id("ritual_core"));
        RITUAL_CORE_ITEM = Registry.register(Registries.ITEM, ik, new BlockItem(RITUAL_CORE,
                new Item.Settings().registryKey(ik).useBlockPrefixedTranslationKey().rarity(Rarity.RARE)));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.FUNCTIONAL).register(e -> e.add(RITUAL_CORE_ITEM));
    }
}
