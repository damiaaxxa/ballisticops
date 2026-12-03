package com.ballisticops.client;

import com.ballisticops.client.particle.CloudParticle;
import com.ballisticops.missile.MissileTier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticlesMode;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 0.5 patch: the smoke of an explosion, simulated on each client (one small packet per explosion instead of
 * thousands of particle packets, so it can be as thick as a real one).
 *
 * 1) The blast throws up a compact, opaque mass of smoke and dust that hides the fireball inside it; it is lit
 *    orange from within for a moment and swells slowly instead of flying apart.
 * 2) A dark column keeps rising out of the crater and thins out over time.
 * 3) Only the strongest warheads (MK3, ICBM, thermobaric): the hot cloud rises and rolls into a mushroom: a
 *    rolling cap (lit from below by the fire at first) on top of a stem of dust sucked up from the ground.
 * Every puff lives for half a minute or more, so the cloud dissolves slowly and drifts with the wind.
 */
public final class ExplosionCloud {
    public static SpriteProvider sprites;
    private static final List<Cloud> CLOUDS = new ArrayList<>();

    private ExplosionCloud() {
    }

    public static void start(double x, double y, double z, int tierIndex, long seed) {
        if (sprites == null) return;
        MissileTier[] tiers = MissileTier.values();
        if (tierIndex < 0 || tierIndex >= tiers.length) return;
        if (CLOUDS.size() >= 10) CLOUDS.remove(0);
        CLOUDS.add(new Cloud(x, y, z, tiers[tierIndex], seed));
    }

    public static void tick(MinecraftClient mc) {
        if (mc.world == null) {
            CLOUDS.clear();
            return;
        }
        if (mc.isPaused() || CLOUDS.isEmpty()) return;
        float density = switch (mc.options.getParticles().getValue()) {
            case ALL -> 1.0f;
            case DECREASED -> 0.6f;
            case MINIMAL -> 0.3f;
        };
        for (Iterator<Cloud> it = CLOUDS.iterator(); it.hasNext(); ) {
            if (it.next().tick(mc, mc.world, density)) it.remove();
        }
    }

    private static final class Cloud {
        final double x, y, z;
        final MissileTier tier;
        final Random r;
        /** Overall size of the blast (blocks). */
        final double b;
        /** Radius of the first smoke mass. */
        final double r0;
        final boolean mushroom;
        final double capTop;
        final int riseTicks;
        final int columnTicks;
        final int lifeBase;
        int t;

        Cloud(double x, double y, double z, MissileTier tier, long seed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.tier = tier;
            this.r = Random.create(seed);
            this.b = Math.max(tier.r1, tier.r2 * 0.45);
            this.r0 = MathHelper.clamp(b * 0.38, 4.5, 22.0);
            this.mushroom = tier.huge() || tier == MissileTier.TITAN || tier.kind == MissileTier.Kind.THERMOBARIC;
            this.capTop = Math.max(30.0, tier.capHeight * 1.5);
            this.riseTicks = (int) (150 + b);
            this.columnTicks = (int) (tier.smokeTicks * 0.6);
            this.lifeBase = b >= 40 ? 500 : b >= 20 ? 380 : 260;
        }

        /** @return true when finished */
        boolean tick(MinecraftClient mc, ClientWorld w, float density) {
            // 1) the first, opaque mass of smoke and dust
            if (t < 5) {
                int total = (int) (MathHelper.clamp(30 + b * 3.2, 50, 260) * density);
                for (int i = 0; i < total / 5; i++) firstPuff(mc, w);
            }
            // 2) the column rising from the crater
            if (t >= 4 && t < columnTicks && !(mushroom && t < riseTicks + 60)) {
                double f = 1.0 - (double) t / columnTicks;
                double n = (0.5 + b / 40.0) * Math.pow(f, 1.3) * density * (mushroom ? 0.4 : 1.0);
                int k = (int) n + (r.nextDouble() < n - Math.floor(n) ? 1 : 0);
                for (int i = 0; i < k; i++) columnPuff(mc, w);
            }
            // 3) the mushroom
            int mushroomEnd = riseTicks + 60;
            if (mushroom && t >= 6 && t < mushroomEnd) mushroom(mc, w, density);
            t++;
            return t >= Math.max(columnTicks, mushroom ? mushroomEnd : 0);
        }

        private void firstPuff(MinecraftClient mc, ClientWorld w) {
            double dx = r.nextGaussian(), dy = Math.abs(r.nextGaussian()) * 0.8 + 0.05, dz = r.nextGaussian();
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= len;
            dy /= len;
            dz /= len;
            double dist = r0 * Math.cbrt(r.nextDouble()) * 0.8;
            double px = x + dx * dist, py = y + r0 * 0.25 + dy * dist, pz = z + dz * dist;
            double vexp = (0.1 + r0 * 0.018) * dist / r0;
            float scale = (float) (r0 * (0.42 + r.nextDouble() * 0.18));
            float[] c = smokeColor(0.55, 0.3);
            boolean inner = dist < r0 * 0.55;
            // big blasts: this first mass only hides the fireball, then thins out while the mushroom forms above
            int life = mushroom ? 140 + r.nextInt(90) : lifeBase + r.nextInt(lifeBase / 2);
            // the hot core of a big blast rises and becomes the mushroom cap; the dust around the base stays low
            float lift = mushroom && (inner || dy > 0.35) ? -0.25f : -0.04f;
            spawn(mc, w, px, py, pz, dx * vexp, dy * vexp + 0.03, dz * vexp, scale, life, 1.5f, 0.96f, mushroom ? 0.35f : 0.45f, c,
                    inner ? 1.0f : 0.95f, inner ? 0.55f : 0.42f, inner ? 0.2f : 0.18f, inner ? 50 + r.nextInt(30) : 18 + r.nextInt(14),
                    inner ? 0.9f : 0.45f, 0.9f, lift);
        }

        private void columnPuff(MinecraftClient mc, ClientWorld w) {
            double rad = r0 * 0.45;
            double px = x + r.nextGaussian() * rad, pz = z + r.nextGaussian() * rad;
            double py = y + r0 * 0.2 + r.nextDouble() * r0 * 0.3;
            double vy = 0.08 + b / 400.0 + r.nextDouble() * 0.06;
            float scale = (float) (r0 * (0.36 + r.nextDouble() * 0.12) * (mushroom ? 0.55 : 1.0));
            boolean hot = t < 60 && r.nextFloat() < 0.5f;
            float[] c = smokeColor(0.65, 0.25);
            spawn(mc, w, px, py, pz, r.nextGaussian() * 0.02, vy, r.nextGaussian() * 0.02, scale, lifeBase + r.nextInt(lifeBase / 2),
                    1.8f, 0.9f, 0.4f, c, 0.95f, 0.5f, 0.2f, hot ? 40 : 0, hot ? 0.6f : 0.0f, 0.985f, -0.02f);
        }

        private void mushroom(MinecraftClient mc, ClientWorld w, float density) {
            double k = Math.min(1.0, (double) t / riseTicks);
            double e = 1.0 - Math.pow(1.0 - k, 2.2);
            double rise = t < riseTicks ? capTop * 2.2 * Math.pow(1.0 - k, 1.2) / riseTicks : 0.01;
            double capY = y + r0 * 0.6 + capTop * e;
            double ring = r0 * (0.6 + 1.0 * e);
            double tube = ring * 0.42;
            double fade = t < riseTicks ? 1.0 : 1.0 - (t - riseTicks) / 60.0;
            boolean early = t < riseTicks * 0.4;
            double roll = 0.06 + b / 1500.0;
            // rolling cap: a doughnut of smoke turning outward over the top, plus fill so the top isn't hollow
            double nCap = (2.0 + b / 15.0) * fade * density;
            int capN = (int) nCap + (r.nextDouble() < nCap - Math.floor(nCap) ? 1 : 0);
            for (int i = 0; i < capN; i++) {
                double phi = r.nextDouble() * Math.PI * 2;
                double px, py, pz, vx, vy, vz;
                double sinT;
                if (r.nextFloat() < 0.25f) {
                    // rounded dome over the middle of the cap
                    double u = Math.sqrt(r.nextDouble());
                    double rr = ring * 0.75 * u;
                    px = x + Math.cos(phi) * rr;
                    pz = z + Math.sin(phi) * rr;
                    py = capY + tube * (0.15 + 0.6 * Math.sqrt(Math.max(0.0, 1.0 - u * u)) * (0.7 + r.nextDouble() * 0.3));
                    sinT = 1.0;
                    vx = Math.cos(phi) * roll * 0.5;
                    vz = Math.sin(phi) * roll * 0.5;
                    vy = rise;
                } else {
                    double th = r.nextDouble() * Math.PI * 2;
                    double rho = tube * Math.sqrt(r.nextDouble());
                    double cosT = Math.cos(th);
                    sinT = Math.sin(th);
                    double rad = ring + rho * cosT;
                    px = x + Math.cos(phi) * rad;
                    pz = z + Math.sin(phi) * rad;
                    py = capY + rho * sinT * 0.6;
                    // toroidal roll: out over the top, down the outside, in underneath, up the middle
                    double radial = sinT * roll;
                    vx = Math.cos(phi) * radial;
                    vz = Math.sin(phi) * radial;
                    vy = rise * 0.9 - cosT * roll;
                }
                float scale = (float) (tube * (0.55 + r.nextDouble() * 0.2));
                float[] c = sinT > 0.3 ? smokeColor(0.35, 0.55) : smokeColor(0.6, 0.2);
                boolean lit = early && sinT < 0.2;
                spawn(mc, w, px, py, pz, vx, vy, vz, scale, lifeBase + 200 + r.nextInt(lifeBase / 2), 1.2f, 0.93f, 0.5f, c,
                        1.0f, 0.5f, 0.18f, lit ? 50 + r.nextInt(30) : 0, lit ? 0.75f : 0.0f, 0.985f, -0.02f);
            }
            // stem: dust and smoke sucked up from the ground into the cap
            double nStem = (1.5 + b / 30.0) * fade * density;
            int stemN = (int) nStem + (r.nextDouble() < nStem - Math.floor(nStem) ? 1 : 0);
            double top = Math.max(y + 2.0, capY - tube * 0.6);
            for (int i = 0; i < stemN; i++) {
                double h = r.nextDouble();
                double py = y + 1.0 + (top - y - 1.0) * h;
                double rs = r0 * (0.22 + 0.14 * (1.0 - h));
                double px = x + r.nextGaussian() * rs * 0.5, pz = z + r.nextGaussian() * rs * 0.5;
                float scale = (float) (rs * (0.8 + r.nextDouble() * 0.2));
                float[] c = h < 0.4 ? dustColor() : smokeColor(0.5, 0.35);
                spawn(mc, w, px, py, pz, (x - px) * 0.004, rise * (0.5 + 0.5 * h) + 0.04, (z - pz) * 0.004, scale,
                        lifeBase + r.nextInt(lifeBase / 2), 0.7f, 0.9f, 0.45f, c, 0, 0, 0, 0, 0.0f, 0.95f, -0.005f);
            }
        }

        /** Dark smoke, brown dust or lighter grey. */
        private float[] smokeColor(double dark, double dust) {
            double p = r.nextDouble();
            if (p < dark) {
                float g = 0.15f + r.nextFloat() * 0.11f;
                return new float[]{g, g * 0.95f, g * 0.9f};
            }
            if (p < dark + dust) return dustColor();
            float g = 0.4f + r.nextFloat() * 0.12f;
            return new float[]{g, g * 0.97f, g * 0.94f};
        }

        private float[] dustColor() {
            float k = 0.8f + r.nextFloat() * 0.3f;
            return new float[]{0.42f * k, 0.36f * k, 0.29f * k};
        }

        private void spawn(MinecraftClient mc, ClientWorld w, double px, double py, double pz, double vx, double vy, double vz,
                           float scale, int life, float growth, float alpha, float hold, float[] c,
                           float hotR, float hotG, float hotB, int coolTicks, float glow, float drag, float buoyancy) {
            CloudParticle p = new CloudParticle(w, px, py, pz, vx, vy, vz, sprites.getSprite(r), scale, life, growth, alpha, hold,
                    c[0], c[1], c[2], hotR, hotG, hotB, coolTicks, glow, drag, buoyancy, 0.04f);
            mc.particleManager.addParticle(p);
        }
    }
}
