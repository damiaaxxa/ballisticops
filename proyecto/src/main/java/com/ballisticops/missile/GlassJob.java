package com.ballisticops.missile;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.List;

/**
 * Windows shatter much farther away than the crater: the blast wave travels outward at the speed of
 * sound and breaks glass blocks and panes in loaded chunks as it passes. Only chunk sections that
 * actually contain glass are scanned, so this is cheap.
 */
public class GlassJob implements ImpactManager.Job {
    private static final int LOUD_BREAKS_PER_TICK = 24;
    private final Vec3d c;
    private final double radius;
    private final List<long[]> chunks = new ArrayList<>();
    private final Random rand;
    private int index;
    private int t;

    public GlassJob(ServerWorld world, Vec3d center, double radius) {
        this.c = center;
        this.radius = radius;
        this.rand = Random.create(world.getRandom().nextLong());
        int cr = (int) Math.ceil(radius / 16.0) + 1;
        int ccx = ((int) Math.floor(c.x)) >> 4;
        int ccz = ((int) Math.floor(c.z)) >> 4;
        for (int dx = -cr; dx <= cr; dx++) {
            for (int dz = -cr; dz <= cr; dz++) {
                double nx = Math.max(Math.abs((ccx + dx) * 16 + 8 - c.x) - 8, 0);
                double nz = Math.max(Math.abs((ccz + dz) * 16 + 8 - c.z) - 8, 0);
                double near = Math.sqrt(nx * nx + nz * nz);
                if (near > radius) continue;
                chunks.add(new long[]{ccx + dx, ccz + dz, (long) near});
            }
        }
        chunks.sort((a, b) -> Long.compare(a[2], b[2]));
    }

    private static boolean isGlass(BlockState s) {
        return s.isIn(ConventionalBlockTags.GLASS_BLOCKS) || s.isIn(ConventionalBlockTags.GLASS_PANES)
                || s.isOf(Blocks.GLASS) || s.isOf(Blocks.GLASS_PANE);
    }

    @Override
    public boolean tick(ServerWorld world) {
        t++;
        double front = t * 17.0;
        int loud = 0;
        int bottomSection = world.getBottomY() >> 4;
        while (index < chunks.size() && chunks.get(index)[2] <= front) {
            long[] ch = chunks.get(index++);
            int cx = (int) ch[0];
            int cz = (int) ch[1];
            if (!world.isChunkLoaded(cx, cz)) continue;
            WorldChunk chunk = world.getChunk(cx, cz);
            ChunkSection[] sections = chunk.getSectionArray();
            for (int i = 0; i < sections.length; i++) {
                ChunkSection section = sections[i];
                if (section == null || section.isEmpty()) continue;
                int sy = (bottomSection + i) << 4;
                if (sy + 16 < c.y - radius || sy > c.y + radius) continue;
                if (!section.hasAny(GlassJob::isGlass)) continue;
                BlockPos.Mutable p = new BlockPos.Mutable();
                for (int ly = 0; ly < 16; ly++) {
                    for (int lz = 0; lz < 16; lz++) {
                        for (int lx = 0; lx < 16; lx++) {
                            BlockState s = section.getBlockState(lx, ly, lz);
                            if (!isGlass(s)) continue;
                            p.set((cx << 4) + lx, sy + ly, (cz << 4) + lz);
                            double ddx = p.getX() + 0.5 - c.x;
                            double ddy = p.getY() + 0.5 - c.y;
                            double ddz = p.getZ() + 0.5 - c.z;
                            double d = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
                            if (d > radius) continue;
                            double chance = 0.97 * Math.pow(1.0 - d / radius, 0.6);
                            if (rand.nextDouble() > chance) continue;
                            if (loud < LOUD_BREAKS_PER_TICK && rand.nextFloat() < 0.5f) {
                                world.breakBlock(p, false);
                                loud++;
                            } else {
                                world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
                            }
                        }
                    }
                }
            }
        }
        return index >= chunks.size() || t > 40;
    }
}
