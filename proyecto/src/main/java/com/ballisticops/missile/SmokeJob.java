package com.ballisticops.missile;

import com.ballisticops.registry.ModParticles;
import com.ballisticops.util.Fx;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;

/**
 * After-effects of a detonation.
 * AIR: dust ring racing outward, a thick column of big dark smoke (and a mushroom cap for the big
 *      missiles) that gets thinner over time; each smoke puff lives 15-35 s so the cloud keeps
 *      dissolving slowly after the job ends. Embers and falling ash.
 * UNDERWATER: a geyser of water spray, then mist on the surface.
 * UNDERGROUND: smoke and dust venting from the entry hole.
 */
public class SmokeJob implements ImpactManager.Job {
    private final double cx;
    private final double cy;
    private final double cz;
    private final MissileTier tier;
    private final ImpactManager.Mode mode;
    private final int duration;
    private final int smokeTicks;
    private final double waterTop;
    private final Random rand;
    private int t;

    public SmokeJob(ServerWorld world, Vec3d origin, MissileTier tier, ImpactManager.Mode mode, int waterLevel) {
        this.cx = origin.x;
        this.cy = origin.y + 0.5;
        this.cz = origin.z;
        this.tier = tier;
        this.mode = mode;
        this.smokeTicks = mode == ImpactManager.Mode.AIR ? tier.smokeTicks : tier.smokeTicks / 2;
        int fallout = mode == ImpactManager.Mode.AIR ? (tier.big() ? 1200 : 500) : 0;
        this.duration = Math.max(smokeTicks, fallout);
        this.waterTop = waterLevel + 1.0;
        this.rand = Random.create(world.getRandom().nextLong());
    }

    @Override
    public boolean tick(ServerWorld w) {
        switch (mode) {
            case UNDERWATER -> geyser(w);
            case UNDERGROUND -> vent(w);
            default -> air(w);
        }
        t++;
        return t >= duration;
    }

    private void air(ServerWorld w) {
        fallout(w);
        if (t >= smokeTicks) return;
        double f = 1.0 - (double) t / smokeTicks;
        double range = 720;

        // 1) Dust ring racing outward along the ground.
        if (t < 40 && t % 2 == 0) {
            double rr = tier.r3 * (t + 1) / 40.0;
            int pts = (int) Math.min(26, 6 + rr * 0.2);
            for (int i = 0; i < pts; i++) {
                double a = rand.nextDouble() * Math.PI * 2;
                double x = cx + Math.cos(a) * rr;
                double z = cz + Math.sin(a) * rr;
                int gy = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
                double y = gy > w.getBottomY() + 1 ? gy + 0.4 : cy;
                Fx.particles(w, ModParticles.DUST_CLOUD, x, y, z, 0, Math.cos(a), 0.04, Math.sin(a), 0.25 + rand.nextDouble() * 0.2, range, true);
            }
        }

        // 2) Thick smoke column, thinning out over time.
        double puffs = tier.smokeScale * 1.4 * Math.pow(f, 1.3);
        int column = (int) puffs + (rand.nextDouble() < puffs - Math.floor(puffs) ? 1 : 0);
        for (int i = 0; i < column; i++) {
            double x = cx + rand.nextGaussian() * tier.r1 * 0.22;
            double z = cz + rand.nextGaussian() * tier.r1 * 0.22;
            // the first seconds the column is still lit orange by the fire at its base
            boolean lit = t < Math.min(80, smokeTicks * 0.2) && rand.nextFloat() < 0.6f;
            Fx.particles(w, lit ? ModParticles.EMBER_SMOKE : ModParticles.SMOKE_DARK, x, cy + rand.nextDouble() * 3, z, 0,
                    rand.nextGaussian() * 0.03, 0.12 + rand.nextDouble() * 0.18, rand.nextGaussian() * 0.03, 1.0, range, true);
        }

        // 3) Mushroom cap for the bigger missiles.
        if (tier.capHeight > 0 && f > 0.35 && t % 2 == 0) {
            double grow = Math.min(1.0, t / 70.0);
            int cap = (int) Math.ceil(tier.smokeScale * 1.2 * f);
            for (int i = 0; i < cap; i++) {
                double a = rand.nextDouble() * Math.PI * 2;
                double rad = tier.r1 * (0.15 + rand.nextDouble() * 0.55) * grow;
                double y = cy + tier.capHeight * grow + rand.nextGaussian() * 3;
                Fx.particles(w, rand.nextFloat() < 0.7f ? ModParticles.SMOKE_DARK : ModParticles.SMOKE_LIGHT,
                        cx + Math.cos(a) * rad, y, cz + Math.sin(a) * rad, 0, Math.cos(a) * 0.08, 0.02, Math.sin(a) * 0.08, 1.0, range, true);
            }
        }

        // 4) Embers and fire glow inside the crater.
        if (t < smokeTicks * 0.4 && t % 3 == 0) {
            double s = tier.r1 * 0.35;
            Fx.particles(w, ParticleTypes.LAVA, cx, cy, cz, 2, s, 1.0, s, 0.0, 200, false);
            Fx.particles(w, ModParticles.FLAME_BIG, cx + rand.nextGaussian() * s, cy + 0.5, cz + rand.nextGaussian() * s, 0,
                    0, 0.08, 0, 1.0, 260, false);
        }

        // 5) Ash raining down over the blast zone.
        if (t % 3 == 0) {
            int ash = (int) (18 * f) + 2;
            Fx.particles(w, ParticleTypes.ASH, cx, cy + 14, cz, ash, tier.r2 * 0.5, 8, tier.r2 * 0.5, 0.0, 260, false);
            Fx.particles(w, ParticleTypes.WHITE_ASH, cx, cy + 14, cz, ash / 2, tier.r2 * 0.5, 8, tier.r2 * 0.5, 0.0, 260, false);
        }
    }

    /** Dust and ash slowly settling over the whole zone for up to a minute after big blasts. */
    private void fallout(ServerWorld w) {
        if (t < 40 || t % 4 != 0) return;
        double f = 1.0 - (double) t / duration;
        int n = (int) Math.ceil((tier.big() ? 10 : 5) * f);
        double spread = Math.max(8.0, tier.r2 * 0.9);
        for (int i = 0; i < n; i++) {
            double x = cx + rand.nextGaussian() * spread * 0.6;
            double z = cz + rand.nextGaussian() * spread * 0.6;
            double y = cy + 16 + rand.nextDouble() * (tier.big() ? 40 : 18);
            Fx.particles(w, ModParticles.FALLOUT, x, y, z, 0, rand.nextGaussian() * 0.01, -0.02, rand.nextGaussian() * 0.01, 1.0, 300, false);
        }
    }

    private void geyser(ServerWorld w) {
        double range = 720;
        if (t >= smokeTicks) return;
        // Gas bubble rising from the depth for a few seconds.
        if (t < 100 && t % 2 == 0) {
            double depth = Math.max(1.0, waterTop - cy);
            for (int i = 0; i < 6; i++) {
                double y = cy + rand.nextDouble() * depth;
                Fx.particles(w, ParticleTypes.BUBBLE_COLUMN_UP, cx + rand.nextGaussian() * 1.5, y, cz + rand.nextGaussian() * 1.5, 2,
                        0.4, 0.4, 0.4, 0.1, 200, false);
            }
            if (t < 30) Fx.particles(w, ParticleTypes.BUBBLE, cx, cy, cz, 20, tier.r1 * 0.2, 1.0, tier.r1 * 0.2, 0.3, 200, false);
        }
        // White dome of water lifting off the surface right at the start.
        if (t < 6) {
            double dome = Math.max(3.0, tier.r1 * (0.25 + 0.08 * t));
            for (int i = 0; i < 26; i++) {
                double a = rand.nextDouble() * Math.PI * 2;
                double rr = rand.nextDouble() * dome;
                Fx.particles(w, ModParticles.SPLASH, cx + Math.cos(a) * rr, waterTop, cz + Math.sin(a) * rr, 0,
                        Math.cos(a) * 0.15, 0.9 + rand.nextDouble() * 0.6 * (1.0 - rr / dome), Math.sin(a) * 0.15, 1.0, range, true);
            }
        }
        double height = Math.min(55.0, 10.0 + tier.r1 * 0.7);
        if (t < 45) {
            double strength = 1.0 - t / 45.0;
            int n = (int) ((6 + tier.r1 / 2.0) * strength) + 1;
            for (int i = 0; i < n; i++) {
                double x = cx + rand.nextGaussian() * tier.r1 * 0.18;
                double z = cz + rand.nextGaussian() * tier.r1 * 0.18;
                double vy = Math.sqrt(0.12 * height) * (0.7 + rand.nextDouble() * 0.4);
                Fx.particles(w, ModParticles.SPLASH, x, waterTop, z, 0, rand.nextGaussian() * 0.08, vy, rand.nextGaussian() * 0.08, 1.0, range, true);
            }
            Fx.particles(w, ParticleTypes.SPLASH, cx, waterTop, cz, 25, tier.r1 * 0.3, 0.3, tier.r1 * 0.3, 0.4, range, false);
            Fx.particles(w, ParticleTypes.BUBBLE, cx, cy, cz, 10, tier.r1 * 0.3, 2, tier.r1 * 0.3, 0.2, range, false);
        }
        if (t % 3 == 0) {
            Fx.particles(w, ModParticles.SMOKE_LIGHT, cx + rand.nextGaussian() * tier.r1 * 0.3, waterTop + 0.5,
                    cz + rand.nextGaussian() * tier.r1 * 0.3, 0, 0, 0.04, 0, 1.0, range, true);
        }
    }

    private void vent(ServerWorld w) {
        if (t >= smokeTicks) return;
        double f = 1.0 - (double) t / smokeTicks;
        if (t % 2 == 0) {
            Fx.particles(w, ModParticles.SMOKE_DARK, cx + rand.nextGaussian() * 0.6, cy, cz + rand.nextGaussian() * 0.6, 0,
                    0, 0.15 + rand.nextDouble() * 0.1, 0, 1.0, 480, true);
        }
        if (t < 60) {
            Fx.particles(w, ModParticles.DUST_CLOUD, cx, cy, cz, 1, 1.5, 0.3, 1.5, 0.1, 480, true);
            Fx.particles(w, ParticleTypes.LARGE_SMOKE, cx, cy, cz, (int) (6 * f) + 1, 0.8, 0.5, 0.8, 0.05, 256, false);
        }
    }
}
