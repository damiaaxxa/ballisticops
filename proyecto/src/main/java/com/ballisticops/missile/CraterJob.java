package com.ballisticops.missile;

import com.ballisticops.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FluidBlock;
import net.minecraft.block.MapColor;
import net.minecraft.fluid.Fluids;
import net.minecraft.state.property.Properties;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Carves the crater column by column, from the center outward, over several ticks (a shockwave).
 *
 * Every column gets a target ground height = bowl floor + a slope that starts at 0.8 * r1 and rises
 * ~49 degrees in irregular 2-block terraces. Terrain above that line is cut away, so hitting a mountain
 * leaves a sloped, stepped bite instead of a vertical wall.
 *
 * Zone 1 (d <= r1): crater bowl (sphere for the Striker / Perforator).
 * Zone 2 (r1..r2):  broken ground, structures knocked down, raised rim, burning scorched ground.
 * Zone 3 (r2..r3):  radial fissures, flattened plants, burned grass, ash.
 * Water: if the crater touches a lake/river/sea, everything carved below the water line becomes water
 * (the crater floods up to the surface level, like a real one) and the edges are told to flow, so no
 * vertical "walls" of water are left standing. Underground (Perforator): only the buried sphere is
 * destroyed, with cracks at the surface.
 * Heat: sand fuses to glass at the core, snow melts, ice turns to water, trees at the edge are left as
 * charred trunks and flammable things catch fire (less in the rain).
 * Recon: every column is photographed before and after, for the laptop's satellite view.
 */
public class CraterJob implements ImpactManager.Job {
    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final int OPS_PER_TICK = 12000;
    private static final int COLUMNS_PER_TICK = 1600;
    private static final double SLOPE = 1.15;
    private static final int MAX_CUT = 160;

    private record Crack(double start, double length, double base, double amp, double freq, double phase, double width) {
        double angleAt(double d) {
            return base + amp * Math.sin(d * freq + phase) + amp * 0.5 * Math.sin(d * freq * 2.3 + phase * 1.7);
        }
    }

    private final BlockPos center;
    private final MissileTier tier;
    private final int waterLevel;
    private final boolean underground;
    private final double cutRadius;
    private final int[] order;
    private int index;
    private final List<Crack> cracks = new ArrayList<>();
    private final long seed;
    private final Random rand;
    private final LongOpenHashSet touchedChunks = new LongOpenHashSet();
    private final BlockPos.Mutable m = new BlockPos.Mutable();
    private final BlockPos.Mutable m2 = new BlockPos.Mutable();
    private final int bottomY;
    private final int topY;
    /** Blast strength at the column being processed: 1 = crater core, ~0 = outer cracks. */
    private double power;
    private final boolean raining;
    private final List<BlockPos> settle = new ArrayList<>();
    private final BlockPos pad;
    private final int reconSize = 96;
    private final int bpp;
    private final byte[] before;
    private final byte[] after;
    private final boolean[] shot;

    /** 0.6: crater size scaled by the server's block damage level. */
    private final int sr1, sr2, sr3, sDepth, sRim, sBroken, sCrack;
    private final boolean fires;

    public CraterJob(ServerWorld world, BlockPos center, MissileTier tier, int waterLevel, boolean underground, BlockPos pad) {
        this(world, center, tier, waterLevel, underground, pad, 1.0);
    }

    public CraterJob(ServerWorld world, BlockPos center, MissileTier tier, int waterLevel, boolean underground, BlockPos pad, double scale) {
        this.center = center.toImmutable();
        this.tier = tier;
        this.sr1 = Math.max(2, (int) Math.round(tier.r1 * scale));
        this.sr2 = Math.max(3, (int) Math.round(tier.r2 * scale));
        this.sr3 = Math.max(4, (int) Math.round(tier.r3 * scale));
        this.sDepth = Math.max(1, (int) Math.round(tier.depth * scale));
        this.sRim = (int) Math.round(tier.rimHeight * scale);
        this.sBroken = Math.max(1, (int) Math.round(tier.brokenDepth * scale));
        this.sCrack = Math.max(1, (int) Math.round(tier.crackDepth * scale));
        this.fires = com.ballisticops.ServerConfig.fires();
        this.underground = underground;
        this.pad = pad;
        this.raining = world.isRaining();
        this.waterLevel = underground ? waterLevel : Math.max(waterLevel, floodLevel(world, this.center, tier));
        this.cutRadius = underground ? 0 : Math.max(sr2, sr3 * 0.75);
        this.seed = world.getRandom().nextLong();
        this.rand = Random.create(seed);
        this.bottomY = world.getBottomY();
        this.topY = world.getTopYInclusive();

        int r = (int) Math.ceil(Math.max(sr3, cutRadius) * 1.06) + 1;
        long[] keys = new long[(2 * r + 1) * (2 * r + 1)];
        int n = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > r * r) continue;
                int packed = ((dx & 0xFFFF) << 16) | (dz & 0xFFFF);
                keys[n++] = ((long) d2 << 32) | (packed & 0xFFFFFFFFL);
            }
        }
        keys = Arrays.copyOf(keys, n);
        Arrays.sort(keys);
        order = new int[n];
        for (int i = 0; i < n; i++) order[i] = (int) keys[i];
        buildCracks();
        double reach = Math.max(sr3, cutRadius) * 1.1;
        this.bpp = Math.max(1, (int) Math.ceil(reach * 2.0 / reconSize));
        this.before = new byte[reconSize * reconSize * 3];
        this.after = new byte[reconSize * reconSize * 3];
        this.shot = new boolean[reconSize * reconSize];
    }

    /**
     * Surface level of the water the crater touches (the most common water surface height inside the
     * crater), or MIN_VALUE if there is no real body of water there. Only loaded chunks are sampled.
     */
    private static int floodLevel(ServerWorld w, BlockPos c, MissileTier tier) {
        int r = (int) Math.ceil(tier.r1 * 1.1) + 1;
        int step = r > 24 ? 3 : 2;
        Map<Integer, Integer> counts = new HashMap<>();
        int sampled = 0;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -r; dx <= r; dx += step) {
            for (int dz = -r; dz <= r; dz += step) {
                if (dx * dx + dz * dz > r * r) continue;
                int x = c.getX() + dx;
                int z = c.getZ() + dz;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                sampled++;
                int y = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
                m.set(x, y, z);
                if (w.getFluidState(m).isIn(FluidTags.WATER) && Math.abs(y - c.getY()) <= tier.r1 + 4) counts.merge(y, 1, Integer::sum);
            }
        }
        int best = Integer.MIN_VALUE;
        int bestCount = 0;
        for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return bestCount >= Math.max(3, sampled / 25) ? best : Integer.MIN_VALUE;
    }

    private void buildCracks() {
        int main = 9 + sr3 / 10;
        double widthScale = tier.huge() ? 1.5 : tier == MissileTier.TEMPEST ? 1.2 : 1.0;
        for (int i = 0; i < main; i++) {
            double base = (Math.PI * 2 * i) / main + (rand.nextDouble() - 0.5) * (Math.PI * 2 / main) * 0.7;
            double start = sr2 - 2 - rand.nextDouble() * 3;
            double length = (sr3 - start) * (0.55 + 0.45 * rand.nextDouble());
            Crack c = new Crack(start, length, base, 0.04 + rand.nextDouble() * 0.07, 0.07 + rand.nextDouble() * 0.12,
                    rand.nextDouble() * Math.PI * 2, (1.0 + rand.nextDouble() * 0.9) * widthScale);
            cracks.add(c);
            int branches = rand.nextInt(3);
            for (int b = 0; b < branches; b++) {
                double bs = start + length * (0.2 + 0.5 * rand.nextDouble());
                double bLen = (start + length - bs) * (0.4 + 0.5 * rand.nextDouble());
                double side = rand.nextBoolean() ? 1 : -1;
                cracks.add(new Crack(bs, bLen, c.angleAt(bs) + side * (0.12 + rand.nextDouble() * 0.22),
                        0.03 + rand.nextDouble() * 0.05, 0.1 + rand.nextDouble() * 0.1, rand.nextDouble() * Math.PI * 2, 0.7 * widthScale));
            }
        }
    }

    @Override
    public boolean tick(ServerWorld world) {
        int ops = 0;
        int cols = 0;
        while (index < order.length && ops < OPS_PER_TICK && cols < COLUMNS_PER_TICK) {
            int packed = order[index++];
            int dx = (short) (packed >> 16);
            int dz = (short) packed;
            int pix = pixel(dx, dz);
            if (pix >= 0) photo(world, before, pix, center.getX() + dx, center.getZ() + dz);
            ops += column(world, dx, dz);
            if (pix >= 0) {
                photo(world, after, pix, center.getX() + dx, center.getZ() + dz);
                shot[pix] = true;
            }
            cols++;
        }
        if (index < order.length) return false;
        finish(world);
        return true;
    }

    private void finish(ServerWorld w) {
        // Let water flow into the holes next to it, so there are no standing walls of water.
        int n = 0;
        BlockPos.Mutable q = new BlockPos.Mutable();
        for (BlockPos p : settle) {
            for (net.minecraft.util.math.Direction d : net.minecraft.util.math.Direction.values()) {
                if (d == net.minecraft.util.math.Direction.DOWN) continue;
                q.set(p.getX() + d.getOffsetX(), p.getY() + d.getOffsetY(), p.getZ() + d.getOffsetZ());
                if (w.getFluidState(q).isIn(FluidTags.WATER)) {
                    w.scheduleFluidTick(q.toImmutable(), Fluids.WATER, 2 + (n++ % 10));
                }
            }
        }
        settle.clear();
        // Satellite image: fill the corners outside the crater from the (unchanged) world.
        if (pad != null) {
            int half = reconSize * bpp / 2;
            for (int py = 0; py < reconSize; py++) {
                for (int px = 0; px < reconSize; px++) {
                    int pix = py * reconSize + px;
                    if (shot[pix]) continue;
                    int x = center.getX() - half + px * bpp;
                    int z = center.getZ() - half + py * bpp;
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    photo(w, before, pix, x, z);
                    System.arraycopy(before, pix * 3, after, pix * 3, 3);
                }
            }
            ReconStore.put(w, pad, new ReconStore.Image(center, reconSize, bpp, tier.displayName, w.getTime(), before, after));
        }
    }

    private int pixel(int dx, int dz) {
        if (pad == null) return -1;
        int half = reconSize * bpp / 2;
        int ox = dx + half;
        int oz = dz + half;
        if (ox < 0 || oz < 0 || ox % bpp != 0 || oz % bpp != 0) return -1;
        int px = ox / bpp;
        int py = oz / bpp;
        if (px >= reconSize || py >= reconSize) return -1;
        return py * reconSize + px;
    }

    private void photo(ServerWorld w, byte[] img, int pix, int x, int z) {
        int y = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
        int color = 0x101010;
        if (y > bottomY) {
            m2.set(x, y, z);
            BlockState s = w.getBlockState(m2);
            MapColor mc = s.getMapColor(w, m2);
            int guard = 0;
            while (mc == MapColor.CLEAR && y > bottomY + 1 && guard++ < 10) {
                y--;
                m2.set(x, y, z);
                s = w.getBlockState(m2);
                mc = s.getMapColor(w, m2);
            }
            color = mc.color;
            double f = 1.0 + Math.max(-0.35, Math.min(0.3, (y - center.getY()) / 50.0));
            int r = Math.min(255, (int) (((color >> 16) & 0xFF) * f));
            int g = Math.min(255, (int) (((color >> 8) & 0xFF) * f));
            int b = Math.min(255, (int) ((color & 0xFF) * f));
            color = (r << 16) | (g << 8) | b;
        }
        img[pix * 3] = (byte) (color >> 16);
        img[pix * 3 + 1] = (byte) (color >> 8);
        img[pix * 3 + 2] = (byte) color;
    }

    private int column(ServerWorld w, int dx, int dz) {
        int x = center.getX() + dx;
        int z = center.getZ() + dz;
        int cx = x >> 4;
        int cz = z >> 4;
        long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
        if (touchedChunks.add(key) && !w.isChunkLoaded(cx, cz)) w.getChunk(cx, cz);

        double d = Math.sqrt(dx * dx + dz * dz);
        double n = noise(x, z);
        double r1 = sr1 * (1 + 0.07 * n);
        double r2 = sr2 * (1 + 0.05 * n);
        double r3 = sr3 * (1 + 0.05 * n);
        if (d <= r1) return crater(w, x, z, d, r1, n);
        if (!underground && d <= cutRadius) {
            int cut = slopeCut(w, x, z, d, r1, r2, n);
            if (cut >= 0) return cut;
        }
        if (d <= r2) return underground ? cracked(w, x, z, d, dx, dz, r2 * 0.5, r3) : broken(w, x, z, d, r1, r2, n);
        if (d <= r3) return cracked(w, x, z, d, dx, dz, r2, r3);
        return 0;
    }

    // ---------------------------------------------------------------- zones

    /** Extra height of the crater wall at distance d: a ~49 degree slope in irregular terraces. */
    private int rise(double d, double r1, double n) {
        double base = Math.max(0.0, d - r1 * 0.8) * SLOPE;
        int v = (int) (Math.floor(base / 2.0) * 2.0);
        if (n > 0.35) v++;
        if (rand.nextDouble() < 0.15) v++;
        return v;
    }

    private int crater(ServerWorld w, int x, int z, double d, double r1, double n) {
        power = 1.0 - 0.5 * d / r1;
        int y0 = center.getY();
        double floorD;
        if (tier.sphere) floorD = y0 - Math.sqrt(Math.max(0, r1 * r1 - d * d)) * (0.92 + 0.08 * n);
        else floorD = y0 - (sDepth * (1.0 - (d * d) / (r1 * r1)) + n * 1.3);
        int floor = Math.max((int) Math.round(floorD), bottomY + 1);

        int ops = 0;
        int ground;
        boolean mountainCut = false;
        if (underground) {
            int top = Math.min(topY, y0 + (int) Math.round(Math.sqrt(Math.max(0, r1 * r1 - d * d))));
            for (int y = top; y > floor; y--) ops += remove(w, x, y, z);
            ground = floor;
        } else {
            int g = floor + rise(d, r1, n);
            int surface = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
            int top = Math.min(surface, g + MAX_CUT);
            for (int y = top; y > g; y--) ops += remove(w, x, y, z);
            ground = Math.min(g, surface);
            mountainCut = surface - g > 3;
        }
        boolean wet = ground + 1 <= waterLevel;
        ops += scorch(w, x, ground, z, 1.0, !wet && !underground);
        ops += scorch(w, x, ground - 1, z, 0.7, false);
        if (wet || underground) return ops;

        if (mountainCut && rand.nextDouble() < 0.18) ops += place(w, x, ground + 1, z, ejecta());
        m.set(x, ground + 1, z);
        if (w.getBlockState(m).isAir()) {
            float roll = rand.nextFloat();
            if (roll < (fires ? tier.fireChance : 0.0f) * (raining ? 0.25f : 1.0f)) {
                w.setBlockState(m, Blocks.FIRE.getDefaultState(), FLAGS);
                ops++;
            } else if ((fires && tier.magma) && roll < (fires ? tier.fireChance : 0.0f) + 0.05f) {
                m.set(x, ground, z);
                if (!w.getBlockState(m).isAir()) {
                    w.setBlockState(m, Blocks.MAGMA_BLOCK.getDefaultState(), FLAGS);
                    ops++;
                }
            }
        }
        return ops;
    }

    /** Cuts mountain slopes back to the crater's sloped wall. @return -1 if this column needs no cut. */
    private int slopeCut(ServerWorld w, int x, int z, double d, double r1, double r2, double n) {
        int g = center.getY() + rise(d, r1, n);
        int surface = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
        if (surface <= g + 1) return -1;
        power = d <= r2 ? 0.45 * (1.0 - (d - r1) / Math.max(1.0, r2 - r1)) : 0.1;
        int ops = 0;
        int top = Math.min(surface, g + MAX_CUT);
        for (int y = top; y > g; y--) ops += remove(w, x, y, z);
        boolean wet = g + 1 <= waterLevel;
        double intensity = d <= r2 ? 0.8 : 0.35;
        ops += scorch(w, x, g, z, intensity, !wet && d <= r2);
        if (!wet) {
            if (rand.nextDouble() < 0.14) ops += place(w, x, g + 1, z, ejecta());
            else ops += ash(w, x, g + 1, z, d <= r2 ? 0.12 : 0.05);
        }
        return ops;
    }

    private int broken(ServerWorld w, int x, int z, double d, double r1, double r2, double n) {
        double t = (d - r1) / Math.max(1.0, r2 - r1);
        power = 0.45 * (1.0 - t);
        int ops = 0;
        int y = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
        double pStruct = t < 0.45 ? 1.0 : 1.0 - (t - 0.45) * 1.3;
        int scanned = 0;
        // Knock down everything standing on the ground (trees, buildings...). Farther out, tree trunks
        // stay standing but charred, and flammable things catch fire.
        while (y > bottomY && scanned < 64) {
            m.set(x, y, z);
            BlockState s = w.getBlockState(m);
            if (!s.isAir()) {
                if (s.isOf(Blocks.ICE) || s.isOf(Blocks.PACKED_ICE) || s.isOf(Blocks.BLUE_ICE)) {
                    if (t < 0.6) {
                        w.setBlockState(m, Blocks.WATER.getDefaultState(), Block.NOTIFY_ALL);
                        ops++;
                    }
                    break;
                }
                if (!s.getFluidState().isEmpty() || isTerrain(s)) break;
                if (s.isOf(Blocks.SNOW) || s.isOf(Blocks.POWDER_SNOW)) {
                    ops += remove(w, x, y, z);
                } else if (s.isIn(BlockTags.LOGS) && t > 0.35 && rand.nextDouble() < 0.85) {
                    ops += charLog(w, s);
                } else if (rand.nextDouble() < pStruct) {
                    ops += remove(w, x, y, z);
                } else {
                    ops += ignite(w, s, x, y, z, 0.15 * (1.0 - t));
                }
            }
            y--;
            scanned++;
        }
        int ground = y;
        m.set(x, ground, z);
        if (!w.getBlockState(m).getFluidState().isEmpty()) return ops;
        boolean wet = ground + 1 <= waterLevel;

        int top;
        double rimW = tier.sphere ? 0 : Math.max(3.0, (r2 - r1) * 0.45);
        if (rimW > 0 && d - r1 < rimW) {
            // Raised crater lip made of ejected rubble.
            double u = (d - r1) / rimW;
            ops += scorch(w, x, ground, z, 1.0 - u, !wet);
            int h = (int) Math.round(sRim * (1.0 - u) * (0.75 + 0.25 * n) + rand.nextDouble() * 0.8);
            top = ground;
            for (int i = 1; i <= h; i++) {
                m.set(x, ground + i, z);
                if (w.getBlockState(m).isAir()) {
                    w.setBlockState(m, ejecta(), FLAGS);
                    ops++;
                    top = ground + i;
                }
            }
        } else {
            // Torn-up surface: strip the top layers, deeper near the crater.
            int k = (int) Math.round(sBroken * Math.pow(1.0 - t, 1.25) * (0.65 + 0.35 * rand.nextDouble()) + (n > 0.35 ? 1 : 0));
            for (int i = 0; i < k; i++) ops += remove(w, x, ground - i, z);
            top = ground - k;
            ops += scorch(w, x, top, z, 1.0 - t, !wet && t < 0.7);
            if (rand.nextDouble() < 0.03 * (1.0 - t)) ops += place(w, x, top + 1, z, ejecta());
        }
        if (wet) return ops;
        if (rand.nextFloat() < (fires ? tier.fireChance : 0.0f) * (1.0 - t) * (raining ? 0.25 : 0.9)) {
            m.set(x, top + 1, z);
            if (w.getBlockState(m).isAir()) {
                w.setBlockState(m, Blocks.FIRE.getDefaultState(), FLAGS);
                ops++;
            }
        } else {
            ops += ash(w, x, top + 1, z, 0.08 * (1.0 - t) + 0.03);
        }
        return ops;
    }

    private int cracked(ServerWorld w, int x, int z, double d, int dx, int dz, double r2, double r3) {
        double t = (d - r2) / Math.max(1.0, r3 - r2);
        power = 0.1;
        int ops = 0;
        int y = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
        int scanned = 0;
        // Shockwave flattens plants and strips leaves.
        while (y > bottomY && scanned < 48) {
            m.set(x, y, z);
            BlockState s = w.getBlockState(m);
            if (!s.isAir()) {
                if (!s.getFluidState().isEmpty() || isTerrain(s)) break;
                double p;
                if (s.isIn(BlockTags.LOGS) && !underground) {
                    if (rand.nextDouble() < 0.9 * (1.0 - t)) ops += charLog(w, s);
                    y--;
                    scanned++;
                    continue;
                }
                if (s.isIn(BlockTags.LEAVES)) p = 0.75 * (1.0 - t) + 0.1;
                else if (s.isIn(BlockTags.REPLACEABLE) || s.isIn(BlockTags.FLOWERS) || s.isIn(BlockTags.SAPLINGS)) p = 0.92 * (1.0 - t) + 0.05;
                else if (s.isOf(Blocks.SNOW)) p = 0.9 * (1.0 - t);
                else p = 0.12 * (1.0 - t) * (1.0 - t);
                if (underground) p *= 0.3;
                if (rand.nextDouble() < p) ops += remove(w, x, y, z);
                else if (!underground) ops += ignite(w, s, x, y, z, 0.03 * Math.max(0.0, 1.0 - 2.0 * t));
            }
            y--;
            scanned++;
        }
        int ground = y;
        m.set(x, ground, z);
        BlockState gs = w.getBlockState(m);
        if (gs.isAir() || !gs.getFluidState().isEmpty()) return ops;
        boolean wet = ground + 1 <= waterLevel;

        double ang = Math.atan2(dz, dx);
        double best = Double.MAX_VALUE;
        double bestU = 1.0;
        for (Crack c : cracks) {
            if (d < c.start() || d > c.start() + c.length()) continue;
            double u = (d - c.start()) / c.length();
            double diff = Math.IEEEremainder(ang - c.angleAt(d), Math.PI * 2);
            double lateral = Math.abs(diff) * d - (c.width() * (1.0 - u) + 0.45);
            if (lateral < best) {
                best = lateral;
                bestU = u;
            }
        }
        if (best <= 0) {
            int depth = (int) Math.round(sCrack * (1.0 - bestU) + 1 + rand.nextInt(2));
            for (int i = 0; i < depth; i++) ops += remove(w, x, ground - i, z);
            int bottom = ground - depth;
            if ((fires && tier.magma) && bestU < 0.35 && rand.nextFloat() < 0.3f && !wet) {
                m.set(x, bottom, z);
                BlockState b = w.getBlockState(m);
                if (!b.isAir() && b.getFluidState().isEmpty() && b.getHardness(w, m) >= 0) {
                    w.setBlockState(m, Blocks.MAGMA_BLOCK.getDefaultState(), FLAGS);
                    ops++;
                }
            } else {
                ops += scorch(w, x, bottom, z, 0.9, !wet && bestU < 0.5);
            }
        } else if (best <= 1.3) {
            ops += scorch(w, x, ground, z, 0.75, false);
        } else if (gs.isOf(Blocks.GRASS_BLOCK) || gs.isOf(Blocks.PODZOL) || gs.isOf(Blocks.MYCELIUM)) {
            double r = rand.nextDouble();
            double k = 1.0 - t;
            m.set(x, ground, z);
            if (r < 0.1 * k) {
                w.setBlockState(m, ModBlocks.SCORCHED_DIRT.getDefaultState(), FLAGS);
                ops++;
                if (!wet) ops += ash(w, x, ground + 1, z, 0.4);
            } else if (r < 0.32 * k) {
                w.setBlockState(m, Blocks.COARSE_DIRT.getDefaultState(), FLAGS);
                ops++;
            } else if (r < 0.55 * k) {
                w.setBlockState(m, Blocks.DIRT.getDefaultState(), FLAGS);
                ops++;
            }
        }
        return ops;
    }

    // ---------------------------------------------------------------- helpers

    private int remove(ServerWorld w, int x, int y, int z) {
        if (y <= bottomY) return 0;
        m.set(x, y, z);
        BlockState s = w.getBlockState(m);
        if (s.isAir()) return 0;
        if (s.getBlock() instanceof FluidBlock) return 0;
        if (s.getHardness(w, m) < 0) return 0;
        float res = s.getBlock().getBlastResistance();
        if (res >= 600f && power < 0.85) return 0;
        if ((s.isOf(ModBlocks.REINFORCED_CONCRETE) || s.isOf(ModBlocks.BLAST_DOOR)) && power < 0.6) return 0;
        boolean wet = isWet(w, x, y, z);
        w.setBlockState(m, wet ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), FLAGS);
        if (!wet && settle.size() < 30000 && touchesWater(w, x, y, z)) settle.add(new BlockPos(x, y, z));
        return 1;
    }

    private boolean touchesWater(ServerWorld w, int x, int y, int z) {
        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};
        for (int[] a : around) {
            m2.set(x + a[0], y + a[1], z + a[2]);
            if (w.getFluidState(m2).isIn(FluidTags.WATER)) return true;
        }
        return false;
    }

    /** Below the water line, or touching water: the hole fills with water instead of air. */
    private boolean isWet(ServerWorld w, int x, int y, int z) {
        if (y <= waterLevel) return true;
        m2.set(x, y + 1, z);
        if (w.getFluidState(m2).isIn(FluidTags.WATER)) return true;
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] s : sides) {
            m2.set(x + s[0], y, z + s[1]);
            if (w.getFluidState(m2).isIn(FluidTags.WATER) && w.getFluidState(m2).isStill()) return true;
        }
        return false;
    }

    /** Tree trunk left standing but burnt black (keeps its orientation). m must point at the log. */
    private int charLog(ServerWorld w, BlockState log) {
        BlockState charred = ModBlocks.CHARRED_LOG.getDefaultState();
        if (log.contains(Properties.AXIS)) charred = charred.with(Properties.AXIS, log.get(Properties.AXIS));
        w.setBlockState(m, charred, FLAGS);
        return 1;
    }

    /** Sets fire on top of / next to a flammable block (less likely in the rain). */
    private int ignite(ServerWorld w, BlockState s, int x, int y, int z, double chance) {
        if (!s.isBurnable()) return 0;
        if (raining) chance *= 0.2;
        if (rand.nextDouble() > chance) return 0;
        m2.set(x, y + 1, z);
        if (!w.getBlockState(m2).isAir()) return 0;
        w.setBlockState(m2, Blocks.FIRE.getDefaultState(), FLAGS);
        return 1;
    }

    private int place(ServerWorld w, int x, int y, int z, BlockState state) {
        m.set(x, y, z);
        if (!w.getBlockState(m).isAir()) return 0;
        w.setBlockState(m, state, FLAGS);
        return 1;
    }

    private int ash(ServerWorld w, int x, int y, int z, double chance) {
        if (rand.nextDouble() > chance || y <= waterLevel) return 0;
        m.set(x, y, z);
        if (!w.getBlockState(m).isAir()) return 0;
        m2.set(x, y - 1, z);
        BlockState below = w.getBlockState(m2);
        if (below.getBlock() instanceof com.ballisticops.block.HotScorchedBlock || !below.isFullCube(w, m2)) return 0;
        w.setBlockState(m, ModBlocks.ASH_LAYER.getDefaultState(), FLAGS);
        return 1;
    }

    private int scorch(ServerWorld w, int x, int y, int z, double intensity, boolean hot) {
        m.set(x, y, z);
        BlockState s = w.getBlockState(m);
        BlockState ns = scorched(s, intensity, hot && y >= waterLevel);
        if (ns == s) return 0;
        w.setBlockState(m, ns, FLAGS);
        return 1;
    }

    private BlockState scorched(BlockState s, double intensity, boolean hot) {
        if (s.isAir() || !s.getFluidState().isEmpty()) return s;
        if (s.isOf(ModBlocks.SCORCHED_STONE) || s.isOf(ModBlocks.SCORCHED_DIRT) || s.isOf(Blocks.MAGMA_BLOCK)
                || s.isOf(ModBlocks.HOT_SCORCHED_STONE) || s.isOf(ModBlocks.HOT_SCORCHED_DIRT)) return s;
        if (rand.nextDouble() > 0.35 + 0.65 * intensity) return s;
        float r = rand.nextFloat();
        if (isStoneLike(s)) {
            if ((fires && tier.magma) && hot && r < 0.05f * intensity) return Blocks.MAGMA_BLOCK.getDefaultState();
            if (r < 0.62f) return (hot ? ModBlocks.HOT_SCORCHED_STONE : ModBlocks.SCORCHED_STONE).getDefaultState();
            if (r < 0.80f) return Blocks.BLACKSTONE.getDefaultState();
            if (r < 0.92f) return Blocks.BASALT.getDefaultState();
            return Blocks.TUFF.getDefaultState();
        }
        if (hot && intensity > 0.85 && (s.isOf(Blocks.SAND) || s.isOf(Blocks.RED_SAND)) && r < 0.3f) {
            return Blocks.GLASS.getDefaultState();
        }
        if (s.isOf(Blocks.SNOW_BLOCK) || s.isOf(Blocks.ICE) || s.isOf(Blocks.PACKED_ICE)) {
            return hot ? ModBlocks.SCORCHED_DIRT.getDefaultState() : Blocks.WATER.getDefaultState();
        }
        if (isSoilLike(s)) {
            if (r < 0.58f) return (hot ? ModBlocks.HOT_SCORCHED_DIRT : ModBlocks.SCORCHED_DIRT).getDefaultState();
            if (r < 0.82f) return Blocks.COARSE_DIRT.getDefaultState();
            if (r < 0.93f) return Blocks.GRAVEL.getDefaultState();
            return ModBlocks.SCORCHED_STONE.getDefaultState();
        }
        return s;
    }

    private BlockState ejecta() {
        float r = rand.nextFloat();
        if (r < 0.40f) return ModBlocks.SCORCHED_DIRT.getDefaultState();
        if (r < 0.65f) return Blocks.COARSE_DIRT.getDefaultState();
        if (r < 0.80f) return Blocks.GRAVEL.getDefaultState();
        if (r < 0.92f) return Blocks.COBBLESTONE.getDefaultState();
        return ModBlocks.SCORCHED_STONE.getDefaultState();
    }

    static boolean isStoneLike(BlockState s) {
        return s.isIn(BlockTags.BASE_STONE_OVERWORLD) || s.isIn(BlockTags.BASE_STONE_NETHER) || s.isIn(BlockTags.TERRACOTTA)
                || s.isOf(Blocks.COBBLESTONE) || s.isOf(Blocks.MOSSY_COBBLESTONE) || s.isOf(Blocks.SANDSTONE) || s.isOf(Blocks.RED_SANDSTONE);
    }

    static boolean isSoilLike(BlockState s) {
        return s.isIn(BlockTags.DIRT) || s.isIn(BlockTags.SAND) || s.isOf(Blocks.GRAVEL) || s.isOf(Blocks.CLAY)
                || s.isOf(Blocks.SNOW_BLOCK) || s.isOf(Blocks.MUD) || s.isOf(Blocks.FARMLAND) || s.isOf(Blocks.DIRT_PATH);
    }

    static boolean isTerrain(BlockState s) {
        return isStoneLike(s) || isSoilLike(s) || s.isOf(ModBlocks.SCORCHED_STONE) || s.isOf(ModBlocks.SCORCHED_DIRT)
                || s.isOf(ModBlocks.HOT_SCORCHED_STONE) || s.isOf(ModBlocks.HOT_SCORCHED_DIRT)
                || s.isOf(Blocks.BEDROCK) || s.isIn(BlockTags.ICE) || s.isOf(Blocks.MAGMA_BLOCK) || s.isOf(Blocks.BLACKSTONE)
                || s.isOf(Blocks.BASALT) || s.isOf(Blocks.OBSIDIAN) || s.isOf(Blocks.TUFF) || s.isOf(ModBlocks.REINFORCED_CONCRETE);
    }

    /** Smooth value noise in [-1, 1] so crater edges are irregular instead of perfect circles. */
    private double noise(int x, int z) {
        double fx = x / 7.0;
        double fz = z / 7.0;
        int x0 = (int) Math.floor(fx);
        int z0 = (int) Math.floor(fz);
        double tx = fx - x0;
        double tz = fz - z0;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = hash(x0, z0);
        double b = hash(x0 + 1, z0);
        double c = hash(x0, z0 + 1);
        double e = hash(x0 + 1, z0 + 1);
        double top = a + (b - a) * tx;
        double bottom = c + (e - c) * tx;
        return top + (bottom - top) * tz;
    }

    private double hash(int x, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h ^= (h >>> 33);
        h *= 0xFF51AFD7ED558CCDL;
        h ^= (h >>> 33);
        return ((h >>> 11) * 0x1.0p-53) * 2.0 - 1.0;
    }
}
