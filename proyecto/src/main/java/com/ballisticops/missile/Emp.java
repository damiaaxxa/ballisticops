package com.ballisticops.missile;

import com.ballisticops.network.EmpPayload;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RedstoneLampBlock;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Electromagnetic pulse of the mobile ICBM: radars, interceptor launchers, jammers, sirens and laptops
 * inside the zone stop working for a while, redstone lamps go dark and screens fill with static.
 */
public final class Emp {
    private record Zone(Vec3d c, double r, long until) {
    }

    private static final Map<RegistryKey<World>, List<Zone>> ZONES = new HashMap<>();

    private Emp() {
    }

    public static void pulse(ServerWorld world, Vec3d c, double radius, int ticks) {
        long now = world.getTime();
        List<Zone> list = ZONES.computeIfAbsent(world.getRegistryKey(), k -> new ArrayList<>());
        list.removeIf(z -> z.until < now);
        list.add(new Zone(c, radius, now + ticks));
        for (ServerPlayerEntity p : world.getPlayers()) {
            double d = Math.sqrt(p.squaredDistanceTo(c));
            if (d > radius) continue;
            int delay = (int) Math.min(40, d / 40.0);
            ImpactManager.delay(world, delay, () -> {
                if (p.isRemoved()) return;
                Fx.soundFrom(p, ModSounds.EMP_BURST, c, (float) MathHelper.clamp(1.1 - d / radius, 0.35, 1.0), 1.0f);
                ServerPlayNetworking.send(p, new EmpPayload((int) (60 + 140 * (1.0 - d / radius))));
                Fx.actionBar(p, Text.literal("⚡ ELECTROMAGNETIC PULSE - electronics offline for " + ticks / 20 + " s")
                        .formatted(Formatting.AQUA, Formatting.BOLD));
            });
        }
        ImpactManager.add(world, new LampJob(BlockPos.ofFloored(c), 40));
    }

    /** Is the electronics at this position knocked out by a pulse? */
    public static boolean disabled(World world, BlockPos pos) {
        if (world == null) return false;
        List<Zone> list = ZONES.get(world.getRegistryKey());
        if (list == null || list.isEmpty()) return false;
        long now = world.getTime();
        for (Zone z : list) {
            if (z.until >= now && z.c.squaredDistanceTo(Vec3d.ofCenter(pos)) < z.r * z.r) return true;
        }
        return false;
    }

    /** Seconds until the electronics at this position work again (0 if not affected). */
    public static int secondsLeft(World world, BlockPos pos) {
        List<Zone> list = ZONES.get(world.getRegistryKey());
        if (list == null) return 0;
        long now = world.getTime();
        long best = 0;
        for (Zone z : list) {
            if (z.until >= now && z.c.squaredDistanceTo(Vec3d.ofCenter(pos)) < z.r * z.r) best = Math.max(best, z.until - now);
        }
        return (int) ((best + 19) / 20);
    }

    public static void clear() {
        ZONES.clear();
    }

    /** Switches off the lit redstone lamps around the blast, a slice at a time. */
    private static final class LampJob implements ImpactManager.Job {
        private final BlockPos c;
        private final int r;
        private int x;

        LampJob(BlockPos c, int r) {
            this.c = c;
            this.r = r;
            this.x = -r;
        }

        @Override
        public boolean tick(ServerWorld world) {
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int k = 0; k < 4 && x <= r; k++, x++) {
                for (int z = -r; z <= r; z++) {
                    if (x * x + z * z > r * r) continue;
                    for (int y = -24; y <= 24; y++) {
                        m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                        BlockState s = world.getBlockState(m);
                        if (s.isOf(Blocks.REDSTONE_LAMP) && s.get(RedstoneLampBlock.LIT)) {
                            world.setBlockState(m, s.with(RedstoneLampBlock.LIT, false), Block.NOTIFY_LISTENERS);
                        }
                    }
                }
            }
            return x > r;
        }
    }
}
