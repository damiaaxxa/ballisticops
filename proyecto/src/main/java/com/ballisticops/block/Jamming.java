package com.ballisticops.block;

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/** Active radar jammers per dimension (each one refreshes itself every second). */
public final class Jamming {
    private static final Map<RegistryKey<World>, Map<BlockPos, Long>> ACTIVE = new HashMap<>();

    private Jamming() {
    }

    static void refresh(ServerWorld world, BlockPos pos) {
        ACTIVE.computeIfAbsent(world.getRegistryKey(), k -> new HashMap<>()).put(pos.toImmutable(), world.getTime() + 45);
    }

    static void remove(ServerWorld world, BlockPos pos) {
        Map<BlockPos, Long> map = ACTIVE.get(world.getRegistryKey());
        if (map != null) map.remove(pos);
    }

    public static boolean isJammed(ServerWorld world, BlockPos radar) {
        Map<BlockPos, Long> map = ACTIVE.get(world.getRegistryKey());
        if (map == null || map.isEmpty()) return false;
        long now = world.getTime();
        map.values().removeIf(exp -> exp < now);
        for (BlockPos j : map.keySet()) {
            double dx = j.getX() - radar.getX();
            double dz = j.getZ() - radar.getZ();
            if (dx * dx + dz * dz <= (double) JammerBlock.RANGE * JammerBlock.RANGE) return true;
        }
        return false;
    }

    public static void clear() {
        ACTIVE.clear();
    }
}
