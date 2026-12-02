package com.ballisticops.util;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LightBlock;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Short-lived invisible light blocks: the engine flame lighting up the ground at launch and the
 * fireball lighting up the area at night. They only ever replace air and are always cleaned up.
 */
public final class TempLights {
    private static final Map<RegistryKey<World>, Map<BlockPos, int[]>> LIGHTS = new HashMap<>();

    private TempLights() {
    }

    /**
     * Light up a block for a while.
     * @param hold ticks at full level
     * @param fade ticks to fade out afterwards (0 = switch off at once)
     */
    public static void set(ServerWorld world, BlockPos pos, int level, int hold, int fade) {
        if (level <= 0 || !world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) return;
        Map<BlockPos, int[]> map = LIGHTS.computeIfAbsent(world.getRegistryKey(), k -> new HashMap<>());
        BlockPos key = pos.toImmutable();
        int[] cur = map.get(key);
        BlockState here = world.getBlockState(key);
        if (cur == null && !here.isAir()) return;
        if (cur != null && !here.isOf(Blocks.LIGHT)) {
            map.remove(key);
            return;
        }
        int lvl = Math.min(15, level);
        if (cur == null) {
            map.put(key, new int[]{lvl, hold, fade, fade});
        } else {
            cur[0] = Math.max(cur[0], lvl);
            cur[1] = Math.max(cur[1], hold);
            cur[2] = Math.max(cur[2], fade);
            cur[3] = cur[2];
        }
        apply(world, key, map.get(key)[0]);
    }

    public static void tick(ServerWorld world) {
        Map<BlockPos, int[]> map = LIGHTS.get(world.getRegistryKey());
        if (map == null || map.isEmpty()) return;
        Iterator<Map.Entry<BlockPos, int[]>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, int[]> e = it.next();
            int[] v = e.getValue();
            BlockPos p = e.getKey();
            if (!world.getBlockState(p).isOf(Blocks.LIGHT)) {
                it.remove();
                continue;
            }
            if (v[1] > 0) {
                v[1]--;
                continue;
            }
            if (v[3] > 0) {
                v[3]--;
                int lvl = (int) Math.ceil(v[0] * (v[3] / (double) Math.max(1, v[2])));
                if (lvl > 0) {
                    BlockState s = world.getBlockState(p);
                    if (s.get(LightBlock.LEVEL_15) != lvl) apply(world, p, lvl);
                    continue;
                }
            }
            world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
            it.remove();
        }
    }

    private static void apply(ServerWorld world, BlockPos p, int level) {
        world.setBlockState(p, Blocks.LIGHT.getDefaultState().with(LightBlock.LEVEL_15, level), Block.NOTIFY_LISTENERS);
    }

    /** Removes every temporary light (server stopping). */
    public static void clearAll(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            Map<BlockPos, int[]> map = LIGHTS.get(world.getRegistryKey());
            if (map == null) continue;
            for (BlockPos p : map.keySet()) {
                if (world.getBlockState(p).isOf(Blocks.LIGHT)) world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
        }
        LIGHTS.clear();
    }
}
