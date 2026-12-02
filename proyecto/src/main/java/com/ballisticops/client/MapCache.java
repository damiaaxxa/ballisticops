package com.ballisticops.client;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;

/** Remembers the colors and heights of the terrain you have explored this session, for the laptop map. */
public final class MapCache {
    private static final Long2ObjectOpenHashMap<int[]> COLORS = new Long2ObjectOpenHashMap<>();
    private static final Long2ObjectOpenHashMap<short[]> HEIGHTS = new Long2ObjectOpenHashMap<>();
    private static final Long2LongOpenHashMap SAMPLED = new Long2LongOpenHashMap();
    private static ClientWorld lastWorld;
    private static int timer;

    private MapCache() {
    }

    private static void clear() {
        COLORS.clear();
        HEIGHTS.clear();
        SAMPLED.clear();
    }

    public static void tick(MinecraftClient c) {
        ClientWorld w = c.world;
        if (w == null || c.player == null) {
            if (lastWorld != null) clear();
            lastWorld = null;
            return;
        }
        if (w != lastWorld) {
            clear();
            lastWorld = w;
        }
        if (++timer % 4 != 0) return;
        int pcx = c.player.getBlockX() >> 4;
        int pcz = c.player.getBlockZ() >> 4;
        int radius = Math.min(16, c.options.getClampedViewDistance());
        long now = w.getTime();
        int budget = 4;
        for (int ring = 0; ring <= radius && budget > 0; ring++) {
            for (int dx = -ring; dx <= ring && budget > 0; dx++) {
                for (int dz = -ring; dz <= ring && budget > 0; dz++) {
                    if (Math.abs(dx) != ring && Math.abs(dz) != ring) continue;
                    int cx = pcx + dx;
                    int cz = pcz + dz;
                    if (!w.isChunkLoaded(cx, cz)) continue;
                    long key = ChunkPos.toLong(cx, cz);
                    if (SAMPLED.containsKey(key) && now - SAMPLED.get(key) < 600) continue;
                    sample(w, cx, cz, key);
                    SAMPLED.put(key, now);
                    budget--;
                }
            }
        }
    }

    private static void sample(ClientWorld w, int cx, int cz, long key) {
        int[] col = new int[256];
        short[] hts = new short[256];
        BlockPos.Mutable p = new BlockPos.Mutable();
        int bottom = w.getBottomY();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = (cx << 4) + lx;
                int z = (cz << 4) + lz;
                int y = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
                int i = lz * 16 + lx;
                if (y <= bottom) {
                    col[i] = 0;
                    hts[i] = Short.MIN_VALUE;
                    continue;
                }
                p.set(x, y, z);
                BlockState s = w.getBlockState(p);
                MapColor mc = s.getMapColor(w, p);
                int guard = 0;
                while (mc == MapColor.CLEAR && y > bottom + 1 && guard++ < 10) {
                    y--;
                    p.set(x, y, z);
                    s = w.getBlockState(p);
                    mc = s.getMapColor(w, p);
                }
                col[i] = 0xFF000000 | mc.color;
                hts[i] = (short) y;
            }
        }
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int i = lz * 16 + lx;
                if (col[i] == 0) continue;
                int north = lz > 0 ? hts[i - 16] : hts[i];
                float f = hts[i] > north ? 1.12f : hts[i] < north ? 0.82f : 1.0f;
                col[i] = shade(col[i], f);
            }
        }
        COLORS.put(key, col);
        HEIGHTS.put(key, hts);
    }

    private static int shade(int argb, float f) {
        int r = Math.min(255, (int) (((argb >> 16) & 0xFF) * f));
        int g = Math.min(255, (int) (((argb >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((argb & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** ARGB color of the column, or 0 if unexplored. */
    public static int color(int x, int z) {
        int[] a = COLORS.get(ChunkPos.toLong(x >> 4, z >> 4));
        return a == null ? 0 : a[(z & 15) * 16 + (x & 15)];
    }

    /** Surface height of the column, or Integer.MIN_VALUE if unexplored. */
    public static int height(int x, int z) {
        short[] a = HEIGHTS.get(ChunkPos.toLong(x >> 4, z >> 4));
        if (a == null) return Integer.MIN_VALUE;
        short h = a[(z & 15) * 16 + (x & 15)];
        return h == Short.MIN_VALUE ? Integer.MIN_VALUE : h;
    }
}
