package dev.azoolotl.godforged.registry;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Entities the mod itself is about to remove on purpose (so the destruction detector does not free their gem). */
public final class RegistryHooks {
    private static final Set<UUID> EXPECTED = new HashSet<>();

    private RegistryHooks() {}

    public static void expectRemoval(UUID id) {
        EXPECTED.add(id);
    }

    public static boolean isExpectedRemoval(UUID id) {
        return EXPECTED.remove(id);
    }
}
