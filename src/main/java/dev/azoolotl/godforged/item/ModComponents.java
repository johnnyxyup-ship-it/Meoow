package dev.azoolotl.godforged.item;

import com.mojang.serialization.Codec;
import dev.azoolotl.godforged.GodForged;
import net.minecraft.component.ComponentType;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModComponents {
    /** Unique id of the single legitimate item of a gem. Checked against the Divine Registry. */
    public static final ComponentType<String> GEM_SERIAL = Registry.register(Registries.DATA_COMPONENT_TYPE,
            GodForged.id("gem_serial"),
            ComponentType.<String>builder().codec(Codec.STRING).packetCodec(PacketCodecs.STRING).build());

    /** Present until the holder right-clicks the gem (attunes it to themselves). */
    public static final ComponentType<Boolean> UNATTUNED = Registry.register(Registries.DATA_COMPONENT_TYPE,
            GodForged.id("unattuned"),
            ComponentType.<Boolean>builder().codec(Codec.BOOL).packetCodec(PacketCodecs.BOOLEAN).build());

    private ModComponents() {}

    public static void init() {
        // forces class loading so the components are registered during mod init
    }
}
