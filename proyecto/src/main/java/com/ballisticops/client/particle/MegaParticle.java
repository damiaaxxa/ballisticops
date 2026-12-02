package com.ballisticops.client.particle;

import com.ballisticops.client.ClientWind;
import net.minecraft.client.particle.AnimatedParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LightType;

/**
 * Big, long-lived billboard particles: thick smoke you can't see through that slowly dissolves,
 * dust clouds, fireballs, water spray, glowing shrapnel, the blast wave, falling ash, contrails and
 * the oversized versions used for missiles far away. Minecraft-style pixel textures, just bigger.
 * Smoke-like particles drift with the wind; rain makes smoke clear faster.
 */
public class MegaParticle extends AnimatedParticle {
    public enum Style {
        SMOKE_DARK, SMOKE_LIGHT, DUST_CLOUD, FLAME_BIG, SPLASH, SPARK, SHOCKWAVE, FALLOUT, CONTRAIL, FAR_GLOW, FAR_TRAIL,
        TRAIL, MACH_DIAMOND, VAPOR, TRAIL_BIG, FIREBALL, EMBER_SMOKE, STREAK, STREAK_TAIL, TRAIL_BROWN, TRAIL_THIN
    }

    /** How much the particle glows by itself (0 = only lit by the world, 1 = full bright), changes over its life. */
    private float emissive;

    private final Style style;
    private final float baseScale;
    private final float growth;
    private final float startAlpha;
    private final int fadeIn;
    private final float holdFraction;
    private final float windDrift;
    private final boolean glow;

    protected MegaParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz,
                           SpriteProvider sprites, Style style, Random random) {
        super(world, x, y, z, sprites, 0.0f);
        this.style = style;
        this.velocityX = vx;
        this.velocityY = vy;
        this.velocityZ = vz;
        float s;
        float drift = 0.0f;
        boolean lit = false;
        switch (style) {
            case SMOKE_DARK -> {
                float g = 0.13f + random.nextFloat() * 0.14f;
                this.setColor(g, g * 0.97f, g * 0.94f);
                s = 1.6f + random.nextFloat() * 1.6f;
                this.maxAge = 300 + random.nextInt(400);
                this.gravityStrength = -0.006f;
                this.velocityMultiplier = 0.955f;
                this.startAlpha = 0.92f;
                this.fadeIn = 6;
                this.holdFraction = 0.35f;
                this.growth = 1.4f;
                drift = 0.05f;
            }
            case SMOKE_LIGHT -> {
                float g = 0.72f + random.nextFloat() * 0.18f;
                this.setColor(g, g, g * 0.98f);
                s = 1.0f + random.nextFloat() * 1.3f;
                this.maxAge = 160 + random.nextInt(220);
                this.gravityStrength = -0.004f;
                this.velocityMultiplier = 0.95f;
                this.startAlpha = 0.75f;
                this.fadeIn = 5;
                this.holdFraction = 0.3f;
                this.growth = 1.2f;
                drift = 0.05f;
            }
            case DUST_CLOUD -> {
                float g = 0.85f + random.nextFloat() * 0.15f;
                this.setColor(0.62f * g, 0.53f * g, 0.42f * g);
                s = 1.2f + random.nextFloat() * 1.3f;
                this.maxAge = 100 + random.nextInt(140);
                this.gravityStrength = 0.004f;
                this.velocityMultiplier = 0.9f;
                this.startAlpha = 0.8f;
                this.fadeIn = 3;
                this.holdFraction = 0.25f;
                this.growth = 1.0f;
                drift = 0.03f;
            }
            case FLAME_BIG -> {
                this.setColor(1.0f, 0.85f + random.nextFloat() * 0.15f, 0.7f + random.nextFloat() * 0.3f);
                s = 0.6f + random.nextFloat() * 0.9f;
                this.maxAge = 14 + random.nextInt(18);
                this.gravityStrength = -0.02f;
                this.velocityMultiplier = 0.9f;
                this.startAlpha = 0.95f;
                this.fadeIn = 1;
                this.holdFraction = 0.4f;
                this.growth = 0.6f;
                lit = true;
            }
            case SPARK -> {
                this.setColor(1.0f, 0.72f + random.nextFloat() * 0.2f, 0.25f + random.nextFloat() * 0.2f);
                s = 0.07f + random.nextFloat() * 0.07f;
                this.maxAge = 25 + random.nextInt(35);
                this.gravityStrength = 0.9f;
                this.velocityMultiplier = 0.975f;
                this.startAlpha = 1.0f;
                this.fadeIn = 1;
                this.holdFraction = 0.6f;
                this.growth = -0.4f;
                lit = true;
            }
            case SHOCKWAVE -> {
                float g = 0.88f + random.nextFloat() * 0.1f;
                this.setColor(g, g, g);
                s = 1.6f + random.nextFloat() * 1.6f;
                this.maxAge = 14 + random.nextInt(10);
                this.gravityStrength = 0.0f;
                this.velocityMultiplier = 0.88f;
                this.startAlpha = 0.55f;
                this.fadeIn = 1;
                this.holdFraction = 0.2f;
                this.growth = 1.5f;
            }
            case FALLOUT -> {
                float g = 0.32f + random.nextFloat() * 0.25f;
                this.setColor(g, g * 0.98f, g * 0.95f);
                s = 0.07f + random.nextFloat() * 0.08f;
                this.maxAge = 220 + random.nextInt(140);
                this.gravityStrength = 0.012f;
                this.velocityMultiplier = 0.99f;
                this.startAlpha = 0.9f;
                this.fadeIn = 4;
                this.holdFraction = 0.75f;
                this.growth = 0.0f;
                drift = 0.12f;
            }
            case CONTRAIL -> {
                float g = 0.86f + random.nextFloat() * 0.1f;
                this.setColor(g, g, g);
                s = 1.0f + random.nextFloat() * 0.8f;
                this.maxAge = 500 + random.nextInt(300);
                this.gravityStrength = -0.0008f;
                this.velocityMultiplier = 0.96f;
                this.startAlpha = 0.5f;
                this.fadeIn = 4;
                this.holdFraction = 0.25f;
                this.growth = 3.0f;
                drift = 0.05f;
            }
            case FAR_GLOW -> {
                // engine seen from far away: a white-hot point with an orange halo
                this.setColor(1.0f, 0.97f, 0.9f);
                s = 5.0f + random.nextFloat() * 0.8f;
                this.maxAge = 3;
                this.gravityStrength = 0.0f;
                this.velocityMultiplier = 1.0f;
                this.startAlpha = 1.0f;
                this.fadeIn = 1;
                this.holdFraction = 0.6f;
                this.growth = 0.0f;
                lit = true;
            }
            case FAR_TRAIL -> {
                // the long white line a missile draws across the sky when seen from far away
                float g = 0.9f + random.nextFloat() * 0.08f;
                this.setColor(g, g, g);
                s = 2.2f + random.nextFloat() * 0.8f;
                this.maxAge = 400 + random.nextInt(200);
                this.gravityStrength = -0.0005f;
                this.velocityMultiplier = 0.97f;
                this.startAlpha = 0.62f;
                this.fadeIn = 4;
                this.holdFraction = 0.3f;
                this.growth = 1.5f;
                drift = 0.05f;
            }
            case TRAIL -> {
                // Dense exhaust trail: starts as a thin, nearly opaque line right behind the flame and
                // slowly swells into a wide, soft plume that drifts with the wind (like a real rocket).
                float g = 0.80f + random.nextFloat() * 0.12f;
                this.setColor(g, g, g * 0.985f);
                s = 0.30f + random.nextFloat() * 0.16f;
                this.maxAge = 260 + random.nextInt(200);
                this.gravityStrength = -0.0006f;
                this.velocityMultiplier = 0.94f;
                this.startAlpha = 0.92f;
                this.fadeIn = 1;
                this.holdFraction = 0.12f;
                this.growth = 6.5f;
                drift = 0.05f;
            }
            case MACH_DIAMOND -> {
                this.setColor(1.0f, 0.86f + random.nextFloat() * 0.1f, 0.62f + random.nextFloat() * 0.15f);
                s = 0.42f;
                this.maxAge = 2;
                this.gravityStrength = 0.0f;
                this.velocityMultiplier = 1.0f;
                this.startAlpha = 0.85f;
                this.fadeIn = 1;
                this.holdFraction = 0.9f;
                this.growth = 0.0f;
                lit = true;
            }
            case VAPOR -> {
                // Condensation collar when the missile goes through the sound barrier.
                float g = 0.93f + random.nextFloat() * 0.06f;
                this.setColor(g, g, g);
                s = 0.45f + random.nextFloat() * 0.35f;
                this.maxAge = 10 + random.nextInt(10);
                this.gravityStrength = 0.0f;
                this.velocityMultiplier = 0.86f;
                this.startAlpha = 0.75f;
                this.fadeIn = 1;
                this.holdFraction = 0.25f;
                this.growth = 1.6f;
            }
            case TRAIL_BIG -> {
                // Thick white exhaust of the big motors right after ignition.
                float g = 0.86f + random.nextFloat() * 0.1f;
                this.setColor(g, g, g * 0.99f);
                s = 0.6f + random.nextFloat() * 0.35f;
                this.maxAge = 320 + random.nextInt(240);
                this.gravityStrength = -0.0008f;
                this.velocityMultiplier = 0.93f;
                this.startAlpha = 0.95f;
                this.fadeIn = 1;
                this.holdFraction = 0.15f;
                this.growth = 5.5f;
                drift = 0.05f;
            }
            case TRAIL_BROWN -> {
                // liquid-fuel motor (Scud): dirty orange-brown smoke that thins out quickly
                float g = 0.85f + random.nextFloat() * 0.1f;
                this.setColor(0.66f * g, 0.5f * g, 0.36f * g);
                s = 0.32f + random.nextFloat() * 0.16f;
                this.maxAge = 180 + random.nextInt(140);
                this.gravityStrength = -0.0006f;
                this.velocityMultiplier = 0.94f;
                this.startAlpha = 0.8f;
                this.fadeIn = 1;
                this.holdFraction = 0.1f;
                this.growth = 6.0f;
                drift = 0.05f;
            }
            case TRAIL_THIN -> {
                // ramjet: a thin, faint line
                float g = 0.9f + random.nextFloat() * 0.08f;
                this.setColor(g, g, g);
                s = 0.14f + random.nextFloat() * 0.06f;
                this.maxAge = 120 + random.nextInt(80);
                this.gravityStrength = -0.0004f;
                this.velocityMultiplier = 0.96f;
                this.startAlpha = 0.55f;
                this.fadeIn = 1;
                this.holdFraction = 0.15f;
                this.growth = 3.0f;
                drift = 0.04f;
            }
            case FIREBALL -> {
                // Explosion fireball: blinding yellow-white, cools to orange and turns into smoke.
                this.setColor(1.0f, 0.95f, 0.75f);
                s = 1.6f + random.nextFloat() * 1.8f;
                this.maxAge = 90 + random.nextInt(90);
                this.gravityStrength = -0.012f;
                this.velocityMultiplier = 0.86f;
                this.startAlpha = 0.97f;
                this.fadeIn = 1;
                this.holdFraction = 0.45f;
                this.growth = 1.6f;
                drift = 0.03f;
            }
            case EMBER_SMOKE -> {
                // Smoke lit orange from the fire inside it for the first seconds, then plain grey.
                this.setColor(0.95f, 0.5f, 0.2f);
                s = 1.8f + random.nextFloat() * 1.8f;
                this.maxAge = 220 + random.nextInt(220);
                this.gravityStrength = -0.008f;
                this.velocityMultiplier = 0.92f;
                this.startAlpha = 0.9f;
                this.fadeIn = 3;
                this.holdFraction = 0.4f;
                this.growth = 1.5f;
                drift = 0.05f;
            }
            case STREAK -> {
                // Burning fragment thrown out of the explosion, leaving a thin bright trail as it falls.
                this.setColor(1.0f, 0.93f, 0.7f);
                s = 0.12f + random.nextFloat() * 0.1f;
                this.maxAge = 35 + random.nextInt(45);
                this.gravityStrength = 0.55f;
                this.velocityMultiplier = 0.985f;
                this.startAlpha = 1.0f;
                this.fadeIn = 1;
                this.holdFraction = 0.75f;
                this.growth = -0.3f;
                lit = true;
            }
            case STREAK_TAIL -> {
                this.setColor(1.0f, 0.86f, 0.5f);
                s = 0.09f + random.nextFloat() * 0.05f;
                this.maxAge = 14 + random.nextInt(10);
                this.gravityStrength = -0.002f;
                this.velocityMultiplier = 0.9f;
                this.startAlpha = 0.9f;
                this.fadeIn = 1;
                this.holdFraction = 0.2f;
                this.growth = 2.2f;
            }
            default -> {
                this.setColor(0.6f + random.nextFloat() * 0.15f, 0.8f + random.nextFloat() * 0.1f, 1.0f);
                s = 0.25f + random.nextFloat() * 0.35f;
                this.maxAge = 30 + random.nextInt(30);
                this.gravityStrength = 1.5f;
                this.velocityMultiplier = 0.98f;
                this.startAlpha = 0.9f;
                this.fadeIn = 1;
                this.holdFraction = 0.6f;
                this.growth = 0.4f;
            }
        }
        if (drift > 0 && world.isRaining() && style != Style.FALLOUT) this.maxAge = (int) (this.maxAge * 0.7f);
        this.windDrift = drift;
        this.glow = lit;
        this.emissive = style == Style.FIREBALL || style == Style.STREAK_TAIL ? 1.0f : style == Style.EMBER_SMOKE ? 0.7f : 0.0f;
        this.baseScale = s;
        this.scale = s;
        this.setAlpha(fadeIn > 1 ? 0.0f : startAlpha);
        this.setSprite(sprites.getSprite(random));
    }

    @Override
    public void tick() {
        super.tick();
        if (windDrift > 0) {
            this.velocityX += ClientWind.x * windDrift;
            this.velocityZ += ClientWind.z * windDrift;
        }
        float life = this.maxAge <= 0 ? 1.0f : (float) this.age / (float) this.maxAge;
        float a = startAlpha;
        if (this.age < fadeIn) a *= (float) this.age / (float) fadeIn;
        if (life > holdFraction) a *= 1.0f - (life - holdFraction) / (1.0f - holdFraction);
        this.setAlpha(MathHelper.clamp(a, 0.0f, 1.0f));
        this.scale = Math.max(0.01f, baseScale * (1.0f + growth * life));
        if (style == Style.SPARK) this.setColor(1.0f, Math.max(0.25f, 0.85f - life * 0.6f), Math.max(0.1f, 0.4f - life * 0.4f));
        if (style == Style.FIREBALL) {
            // white-yellow -> orange -> dark red-brown glow -> grey smoke
            float k = MathHelper.clamp(life / 0.5f, 0.0f, 1.0f);
            float hot = 1.0f - k;
            if (k < 0.3f) this.setColor(1.0f, 0.95f - k * 1.2f, 0.75f - k * 2.0f);
            else this.setColor(MathHelper.lerp((k - 0.3f) / 0.7f, 1.0f, 0.36f), MathHelper.lerp((k - 0.3f) / 0.7f, 0.59f, 0.33f),
                    MathHelper.lerp((k - 0.3f) / 0.7f, 0.15f, 0.31f));
            this.emissive = hot * hot;
        }
        if (style == Style.EMBER_SMOKE) {
            float k = MathHelper.clamp(life / 0.45f, 0.0f, 1.0f);
            this.setColor(MathHelper.lerp(k, 0.95f, 0.4f), MathHelper.lerp(k, 0.5f, 0.38f), MathHelper.lerp(k, 0.2f, 0.36f));
            this.emissive = 0.7f * (1.0f - k) * (1.0f - k);
        }
        if (style == Style.STREAK_TAIL) {
            float k = MathHelper.clamp(life / 0.6f, 0.0f, 1.0f);
            this.setColor(1.0f - 0.55f * k, 0.86f - 0.5f * k, 0.5f - 0.15f * k);
            this.emissive = 1.0f - k;
        }
        if (style == Style.STREAK && this.age > 1 && !this.dead) {
            // leave a thin glowing trail behind (filled in between frames' positions)
            for (int i = 0; i < 2; i++) {
                double f = i / 2.0;
                this.world.addParticleClient(com.ballisticops.registry.ModParticles.STREAK_TAIL, true, true,
                        MathHelper.lerp(f, this.lastX, this.x), MathHelper.lerp(f, this.lastY, this.y), MathHelper.lerp(f, this.lastZ, this.z),
                        0.0, 0.0, 0.0);
            }
        }
        if ((style == Style.TRAIL || style == Style.TRAIL_BIG) && this.age <= 4) {
            // Lit orange by the engine flame for the first instants, then plain smoke.
            float k = this.age / 4.0f;
            this.setColor(1.0f - 0.14f * k, 0.66f + 0.2f * k, 0.38f + 0.47f * k);
        }
    }

    @Override
    public int getBrightness(float tint) {
        if (glow || ((style == Style.TRAIL || style == Style.TRAIL_BIG) && this.age <= 3) || emissive >= 0.99f) return 0xF000F0;
        BlockPos p = BlockPos.ofFloored(this.x, this.y, this.z);
        int self = (int) (emissive * 15.0f + 0.5f);
        // Far away (unloaded) or above the world: lit by the sky.
        if (!this.world.isChunkLoaded(p.getX() >> 4, p.getZ() >> 4) || p.getY() >= this.world.getTopYInclusive()) return 15 << 20 | self << 4;
        int sky = Math.max(this.world.getLightLevel(LightType.SKY, p), self);
        int block = Math.max(this.world.getLightLevel(LightType.BLOCK, p), self);
        return sky << 20 | block << 4;
    }

    public static class Factory implements ParticleFactory<SimpleParticleType> {
        private final SpriteProvider sprites;
        private final Style style;

        public Factory(SpriteProvider sprites, Style style) {
            this.sprites = sprites;
            this.style = style;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientWorld world, double x, double y, double z,
                                       double vx, double vy, double vz, Random random) {
            return new MegaParticle(world, x, y, z, vx, vy, vz, sprites, style, random);
        }
    }
}
