package com.ballisticops.missile;

import com.ballisticops.registry.ModParticles;
import com.ballisticops.util.Fx;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;

/**
 * The visible blast wave: a ring of dust/condensation racing outward along the ground, and for the
 * big missiles a short-lived white condensation dome (the "Wilson cloud") around the fireball.
 * Underwater it is a white ring of spray spreading on the surface.
 */
public class ShockwaveJob implements ImpactManager.Job {
    private final Vec3d c;
    private final MissileTier tier;
    private final ImpactManager.Mode mode;
    private final double waterTop;
    private final double maxRadius;
    private final double speed;
    private final Random rand;
    private int t;

    public ShockwaveJob(ServerWorld world, Vec3d center, MissileTier tier, ImpactManager.Mode mode, int waterLevel) {
        this.c = center;
        this.tier = tier;
        this.mode = mode;
        this.waterTop = waterLevel + 1.1;
        double reach = mode == ImpactManager.Mode.UNDERGROUND ? tier.r2 : tier.r3 * 1.35;
        this.maxRadius = Math.max(10.0, reach);
        this.speed = Math.max(2.5, maxRadius / 14.0);
        this.rand = Random.create(world.getRandom().nextLong());
    }

    @Override
    public boolean tick(ServerWorld w) {
        double rr = speed * (t + 1);
        double range = 720;
        if (rr <= maxRadius) {
            int pts = (int) MathHelper.clamp(rr * 0.9, 10, 56);
            double fade = 1.0 - rr / maxRadius;
            for (int i = 0; i < pts; i++) {
                double a = (i + rand.nextDouble()) * Math.PI * 2 / pts;
                double x = c.x + Math.cos(a) * rr;
                double z = c.z + Math.sin(a) * rr;
                double y;
                if (mode == ImpactManager.Mode.UNDERWATER) {
                    y = waterTop;
                    Fx.particles(w, ModParticles.SPLASH, x, y, z, 0, Math.cos(a) * 0.3, 0.35 + rand.nextDouble() * 0.3, Math.sin(a) * 0.3,
                            1.0, range, true);
                    continue;
                }
                int gy = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
                y = gy > w.getBottomY() + 1 && Math.abs(gy - c.y) < 40 ? gy + 0.6 : c.y;
                double out = 0.35 + 0.4 * fade;
                Fx.particles(w, ModParticles.SHOCKWAVE, x, y, z, 0, Math.cos(a) * out, 0.02 + rand.nextDouble() * 0.05,
                        Math.sin(a) * out, 1.0, range, true);
                if (rand.nextFloat() < 0.35f) {
                    Fx.particles(w, ModParticles.DUST_CLOUD, x, y, z, 0, Math.cos(a) * out * 0.6, 0.05, Math.sin(a) * out * 0.6,
                            1.0, range, true);
                }
            }
        }
        // Condensation dome around the fireball (big missiles only, very short).
        if (mode == ImpactManager.Mode.AIR && tier.big() && t < 8) {
            double dome = tier.r1 * (0.35 + 0.16 * t);
            int pts = 40;
            for (int i = 0; i < pts; i++) {
                double a = rand.nextDouble() * Math.PI * 2;
                double up = rand.nextDouble() * 0.95;
                double h = Math.sqrt(1 - up * up);
                double x = c.x + Math.cos(a) * h * dome;
                double y = c.y + up * dome * 0.8;
                double z = c.z + Math.sin(a) * h * dome;
                Fx.particles(w, ModParticles.SHOCKWAVE, x, y, z, 0, Math.cos(a) * h * 0.2, up * 0.15, Math.sin(a) * h * 0.2, 1.0, range, true);
            }
        }
        t++;
        return speed * t > maxRadius && t >= 8;
    }
}
