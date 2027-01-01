package dev.azoolotl.godforged.entity;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.entity.boss.ForgemasterEntity;
import dev.azoolotl.godforged.entity.boss.LastShogunEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;

public final class ModEntities {
    public static final RegistryKey<EntityType<?>> FORGEMASTER_KEY =
            RegistryKey.of(RegistryKeys.ENTITY_TYPE, GodForged.id("forgemaster"));

    public static final EntityType<ForgemasterEntity> FORGEMASTER = Registry.register(Registries.ENTITY_TYPE, FORGEMASTER_KEY,
            EntityType.Builder.create(ForgemasterEntity::new, SpawnGroup.MONSTER)
                    .dimensions(1.4f, 3.0f)
                    .maxTrackingRange(16)
                    .makeFireImmune()
                    .build(FORGEMASTER_KEY));

    public static final RegistryKey<EntityType<?>> SHOGUN_KEY =
            RegistryKey.of(RegistryKeys.ENTITY_TYPE, GodForged.id("last_shogun"));

    public static final EntityType<LastShogunEntity> SHOGUN = Registry.register(Registries.ENTITY_TYPE, SHOGUN_KEY,
            EntityType.Builder.create(LastShogunEntity::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.95f)
                    .maxTrackingRange(16)
                    .build(SHOGUN_KEY));

    private ModEntities() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(FORGEMASTER, ForgemasterEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(SHOGUN, LastShogunEntity.createAttributes());
    }
}
