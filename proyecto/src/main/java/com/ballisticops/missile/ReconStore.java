package com.ballisticops.missile;

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/** Last satellite images (before / after) per launch pad. Kept in memory until the server stops. */
public final class ReconStore {
    public record Image(BlockPos center, int size, int blocksPerPixel, String label, long time, byte[] before, byte[] after) {
    }

    private static final Map<RegistryKey<World>, Map<BlockPos, Image>> IMAGES = new HashMap<>();

    private ReconStore() {
    }

    public static void put(ServerWorld world, BlockPos pad, Image image) {
        IMAGES.computeIfAbsent(world.getRegistryKey(), k -> new HashMap<>()).put(pad.toImmutable(), image);
    }

    public static Image get(ServerWorld world, BlockPos pad) {
        Map<BlockPos, Image> map = IMAGES.get(world.getRegistryKey());
        return map == null ? null : map.get(pad);
    }

    public static void clear() {
        IMAGES.clear();
    }
}
