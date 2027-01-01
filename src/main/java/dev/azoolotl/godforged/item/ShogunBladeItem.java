package dev.azoolotl.godforged.item;

import net.minecraft.item.Item;

/**
 * The Shogun Blade. Plain weapon item: netherite-axe damage and netherite-sword attack speed come from the attribute
 * modifiers set in {@link ModItems}; the shield stun, bloodthirst and the two abilities are server events.
 * It has no durability, so it never breaks. It is not a registry gem: more than one can exist.
 */
public class ShogunBladeItem extends Item {
    public ShogunBladeItem(Settings settings) {
        super(settings);
    }
}
