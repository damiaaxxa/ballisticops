package com.ballisticops.client.particle;

import com.ballisticops.client.ClientWind;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LightType;

/**
 * 0.6: one piece of a rocket's exhaust trail, made to look like the real thing:
 * - irregular, torn wisps (never round puffs), each turned at random and slowly rolling;
 * - laid so densely along the path that they merge into one continuous, uneven ribbon;
 * - right behind the motor the smoke is lit orange by the flame, then cools to white or grey;
 * - as it ages, slow coherent turbulence (neighbouring pieces move together) bends and twists the ribbon,
 *   and the wind carries it away.
 */
public class TrailParticle extends BillboardParticle {
    public enum Kind { WHITE, BIG, BROWN, THIN }

    public static SpriteProvider sprites;
    private static final Random RNG = Random.create();

    private final float baseScale;
    private final float growth;
    private final float startAlpha;
    private final float hold;
    private final float r1, g1, b1;
    private final int hotTicks;
    private final float hot;
    private final float turb;
    private final float spin;
    private final float drift;
    private final double phase;
    private float glow;

    private TrailParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz,
                          float scale, int life, float growth, float alpha, float hold, float r, float g, float b,
                          int hotTicks, float hot, float turb, float drag, float buoyancy, float drift, double phase) {
        super(world, x, y, z, sprites.getSprite(RNG));
        this.velocityX = vx;
        this.velocityY = vy;
        this.velocityZ = vz;
        this.baseScale = scale;
        this.scale = scale;
        this.maxAge = life;
        this.growth = growth;
        this.startAlpha = alpha;
        this.hold = hold;
        this.r1 = r;
        this.g1 = g;
        this.b1 = b;
        this.hotTicks = hotTicks;
        this.hot = hot;
        this.glow = hot;
        this.turb = turb;
        this.velocityMultiplier = drag;
        this.gravityStrength = buoyancy;
        this.drift = drift;
        this.phase = phase;
        this.collidesWithWorld = false;
        this.zRotation = RNG.nextFloat() * (float) (Math.PI * 2.0);
        this.lastZRotation = this.zRotation;
        this.spin = (float) RNG.nextGaussian() * 0.012f;
        if (hotTicks > 0 && hot > 0.0f) this.setColor(1.0f, 0.62f, 0.3f);
        else this.setColor(r, g, b);
        this.setAlpha(0.0f);
    }

    /**
     * A piece of trail. {@code hotTicks}: how long it stays lit by the flame (0 = never); {@code phase}: per missile,
     * so two trails side by side don't twist the same way.
     */
    public static void spawn(Kind kind, double x, double y, double z, double vx, double vy, double vz, double scaleMul, int hotTicks,
                             double phase) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (sprites == null || mc.world == null) return;
        float v = 0.9f + RNG.nextFloat() * 0.1f;
        TrailParticle p = switch (kind) {
            case WHITE -> {
                float g = (0.82f + RNG.nextFloat() * 0.12f);
                yield new TrailParticle(mc.world, x, y, z, vx, vy, vz, (float) ((0.36f + RNG.nextFloat() * 0.18f) * scaleMul),
                        260 + RNG.nextInt(200), 6.0f, 0.9f, 0.14f, g, g, g * 0.985f, hotTicks, 0.9f, 0.0048f, 0.94f, -0.0006f, 0.05f, phase);
            }
            case BIG -> {
                float g = (0.86f + RNG.nextFloat() * 0.1f);
                yield new TrailParticle(mc.world, x, y, z, vx, vy, vz, (float) ((0.65f + RNG.nextFloat() * 0.35f) * scaleMul),
                        320 + RNG.nextInt(240), 5.2f, 0.94f, 0.16f, g, g, g * 0.99f, hotTicks, 1.0f, 0.0052f, 0.93f, -0.0008f, 0.05f, phase);
            }
            case BROWN -> new TrailParticle(mc.world, x, y, z, vx, vy, vz, (float) ((0.36f + RNG.nextFloat() * 0.18f) * scaleMul),
                    180 + RNG.nextInt(140), 5.8f, 0.82f, 0.1f, 0.66f * v, 0.5f * v, 0.36f * v, hotTicks, 0.85f, 0.005f, 0.94f, -0.0006f, 0.05f, phase);
            case THIN -> {
                float g = 0.9f + RNG.nextFloat() * 0.08f;
                yield new TrailParticle(mc.world, x, y, z, vx, vy, vz, (float) ((0.16f + RNG.nextFloat() * 0.07f) * scaleMul),
                        120 + RNG.nextInt(80), 3.0f, 0.55f, 0.15f, g, g, g, 0, 0.0f, 0.003f, 0.96f, -0.0004f, 0.04f, phase);
            }
        };
        mc.particleManager.addParticle(p);
    }

    @Override
    public BillboardParticle.RenderType getRenderType() {
        return BillboardParticle.RenderType.PARTICLE_ATLAS_TRANSLUCENT;
    }

    @Override
    public void tick() {
        this.lastZRotation = this.zRotation;
        this.zRotation += spin;
        super.tick();
        float life = this.maxAge <= 0 ? 1.0f : (float) this.age / (float) this.maxAge;
        // slow, coherent turbulence: grows as the trail ages, bends and twists whole sections of it
        if (turb > 0.0f) {
            float amp = turb * MathHelper.clamp(life / 0.2f, 0.0f, 1.0f);
            double t = (this.age + phase * 37.0) * 0.0045;
            double sx = this.x * 0.05 + phase;
            double sy = this.y * 0.05;
            double sz = this.z * 0.05 - phase;
            this.velocityX += (noise(sx, sy + 17.3, sz + t) - 0.5) * 2.0 * amp;
            this.velocityY += (noise(sx + 31.7, sy, sz - t) - 0.5) * 1.4 * amp;
            this.velocityZ += (noise(sx - t, sy - 11.1, sz + 43.9) - 0.5) * 2.0 * amp;
        }
        if (drift > 0.0f) {
            this.velocityX += ClientWind.x * drift;
            this.velocityZ += ClientWind.z * drift;
        }
        float a = startAlpha;
        if (this.age < 2) a *= (this.age + 1) / 3.0f;
        if (life > hold) a *= 1.0f - (life - hold) / (1.0f - hold);
        this.setAlpha(MathHelper.clamp(a, 0.0f, 1.0f));
        this.scale = baseScale * (1.0f + growth * MathHelper.sqrt(life));
        // lit by the flame right behind the motor, then cools to the colour of the smoke
        if (hotTicks > 0 && this.age <= hotTicks * 2) {
            float k = MathHelper.clamp((float) this.age / hotTicks, 0.0f, 1.0f);
            float s = k * k * (3.0f - 2.0f * k);
            this.setColor(MathHelper.lerp(s, 1.0f, r1), MathHelper.lerp(s, 0.62f, g1), MathHelper.lerp(s, 0.3f, b1));
            this.glow = hot * (1.0f - s);
        } else {
            this.glow = 0.0f;
        }
    }

    @Override
    public int getBrightness(float tint) {
        int self = (int) (glow * 15.0f + 0.5f);
        if (self >= 15) return 0xF000F0;
        BlockPos p = BlockPos.ofFloored(this.x, this.y, this.z);
        if (!this.world.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4) || p.getY() >= this.world.getTopYInclusive()) return 15 << 20 | self << 4;
        int sky = Math.max(this.world.getLightLevel(LightType.SKY, p), self);
        int block = Math.max(this.world.getLightLevel(LightType.BLOCK, p), self);
        return sky << 20 | block << 4;
    }

    // ------------------------------------------------------------------ smooth 3D value noise, 0..1

    private static double noise(double x, double y, double z) {
        int xi = MathHelper.floor(x);
        int yi = MathHelper.floor(y);
        int zi = MathHelper.floor(z);
        double xf = x - xi;
        double yf = y - yi;
        double zf = z - zi;
        double u = xf * xf * (3.0 - 2.0 * xf);
        double v = yf * yf * (3.0 - 2.0 * yf);
        double w = zf * zf * (3.0 - 2.0 * zf);
        double x00 = MathHelper.lerp(u, hash(xi, yi, zi), hash(xi + 1, yi, zi));
        double x10 = MathHelper.lerp(u, hash(xi, yi + 1, zi), hash(xi + 1, yi + 1, zi));
        double x01 = MathHelper.lerp(u, hash(xi, yi, zi + 1), hash(xi + 1, yi, zi + 1));
        double x11 = MathHelper.lerp(u, hash(xi, yi + 1, zi + 1), hash(xi + 1, yi + 1, zi + 1));
        return MathHelper.lerp(w, MathHelper.lerp(v, x00, x10), MathHelper.lerp(v, x01, x11));
    }

    private static double hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }
}
