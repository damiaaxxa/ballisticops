package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import net.minecraft.component.ComponentType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.math.BlockPos;

public final class ModComponents {
    /** Legacy (0.1) components, kept registered so old items still load. */
    public static final ComponentType<BlockPos> LINK_PAD = register("link_pad");
    public static final ComponentType<BlockPos> LINK_LAPTOP = register("link_laptop");
    /** Device selected with the Signal Linker, waiting for the second click. */
    public static final ComponentType<BlockPos> LINK_SOURCE = register("link_source");
    /** 0.6: the radar a radio is tuned to. */
    public static final ComponentType<net.minecraft.util.math.GlobalPos> RADIO_RADAR = Registry.register(Registries.DATA_COMPONENT_TYPE,
            BallisticOps.id("radio_radar"), ComponentType.<net.minecraft.util.math.GlobalPos>builder()
                    .codec(net.minecraft.util.math.GlobalPos.CODEC).packetCodec(net.minecraft.util.math.GlobalPos.PACKET_CODEC).build());

    private ModComponents() {
    }

    private static ComponentType<BlockPos> register(String name) {
        return Registry.register(Registries.DATA_COMPONENT_TYPE, BallisticOps.id(name),
                ComponentType.<BlockPos>builder().codec(BlockPos.CODEC).packetCodec(BlockPos.PACKET_CODEC).build());
    }

    public static void init() {
    }
}
