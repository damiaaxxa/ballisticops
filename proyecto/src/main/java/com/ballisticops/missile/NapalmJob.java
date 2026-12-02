package com.ballisticops.missile;

import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;

import java.util.Arrays;

/**
 * NP-6 Inferno: a wave of burning gel spreads from the impact, setting the ground, plants and trees
 * on fire, leaving burning scorched earth. Napalm sticks: anyone inside keeps catching fire for 15 s.
 */
public class NapalmJob implements ImpactManager.Job {
    private static final int DURATION = 300;
    private final BlockPos center;
    private final int radius;
    private final int[] order;
    private int index;
    private int t;
    private final Random rand;
    private final BlockPos.Mutable m = new BlockPos.Mutable();

    public NapalmJob(ServerWorld world, BlockPos center, MissileTier tier) {
        this.center = center.toImmutable();
        this.radius = tier.special;
        this.rand = Random.create(world.getRandom().nextLong());
        int r = radius;
        long[] keys = new long[(2 * r + 1) * (2 * r + 1)];
        int n = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > r * r) continue;
                keys[n++] = ((long) d2 << 32) | ((((dx & 0xFFFF) << 16) | (dz & 0xFFFF)) & 0xFFFFFFFFL);
            }
        }
        keys = Arrays.copyOf(keys, n);
        Arrays.sort(keys);
        order = new int[n];
        for (int i = 0; i < n; i++) order[i] = (int) keys[i];
    }

    @Override
    public boolean tick(ServerWorld w) {
        Vec3d c = Vec3d.ofCenter(center).add(0, 0.5, 0);
        if (t == 0) {
            Fx.soundAround(w, c, ModSounds.NAPALM_ROAR, 320, 1.0f, 1.0f);
            for (int i = 0; i < 180; i++) {
                double a = rand.nextDouble() * Math.PI * 2;
                double sp = 0.3 + rand.nextDouble() * radius / 18.0;
                Fx.particles(w, ModParticles.FLAME_BIG, c.x, c.y + 0.5, c.z, 0, Math.cos(a) * sp, 0.1 + rand.nextDouble() * 0.5,
                        Math.sin(a) * sp, 1.0, 400, true);
            }
            Fx.particles(w, ModParticles.SMOKE_DARK, c.x, c.y + 2, c.z, 40, 3, 2, 3, 0.1, 400, true);
        }
        // Burning wave front moves outward ~1.3 blocks per tick.
        double front = t * 1.3;
        int budget = 500;
        while (index < order.length && budget-- > 0) {
            int packed = order[index];
            int dx = (short) (packed >> 16);
            int dz = (short) packed;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > front) break;
            index++;
            igniteColumn(w, center.getX() + dx, center.getZ() + dz, d);
        }
        if (t < 120) {
            for (int i = 0; i < 6; i++) {
                double a = rand.nextDouble() * Math.PI * 2;
                double rr = Math.sqrt(rand.nextDouble()) * Math.min(front, radius);
                double x = c.x + Math.cos(a) * rr;
                double z = c.z + Math.sin(a) * rr;
                int gy = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
                Fx.particles(w, ModParticles.FLAME_BIG, x, gy + 0.3, z, 0, 0, 0.06, 0, 1.0, 320, false);
            }
            if (t % 2 == 0) {
                Fx.particles(w, ModParticles.SMOKE_DARK, c.x + rand.nextGaussian() * radius * 0.3, c.y + 2,
                        c.z + rand.nextGaussian() * radius * 0.3, 0, 0, 0.18, 0, 1.0, 480, true);
            }
        }
        if (t % 10 == 0 && t < DURATION) {
            double r = Math.min(front, radius) * 0.9;
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, new Box(center).expand(r, 6, r), LivingEntity::isAlive)) {
                if (e.isTouchingWater() || e.squaredDistanceTo(c) > r * r) continue;
                e.setOnFireFor(8.0f);
                e.damage(w, w.getDamageSources().inFire(), 1.5f);
            }
        }
        t++;
        return t >= DURATION && index >= order.length;
    }

    private void igniteColumn(ServerWorld w, int x, int z, double d) {
        double p = 0.85 * Math.pow(Math.max(0.0, 1.0 - d / radius), 0.6) + 0.08;
        if (rand.nextDouble() > p) return;
        int gy = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        m.set(x, gy, z);
        BlockState ground = w.getBlockState(m);
        if (!ground.getFluidState().isEmpty()) return;
        if (rand.nextDouble() < 0.4 && CraterJob.isSoilLike(ground)) {
            w.setBlockState(m, ModBlocks.HOT_SCORCHED_DIRT.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        m.set(x, gy + 1, z);
        BlockState above = w.getBlockState(m);
        if (above.isAir() || above.isIn(BlockTags.REPLACEABLE)) {
            w.setBlockState(m, AbstractFireBlock.getState(w, m), Block.NOTIFY_ALL);
        }
        // Set tree crowns on fire too.
        int top = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
        if (top > gy + 3 && rand.nextDouble() < 0.4) {
            m.set(x, top - 1, z);
            if (w.getBlockState(m).isIn(BlockTags.LEAVES)) {
                m.set(x, top, z);
                if (w.getBlockState(m).isAir()) w.setBlockState(m, AbstractFireBlock.getState(w, m), Block.NOTIFY_ALL);
            }
        }
    }
}
