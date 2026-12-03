package com.ballisticops.client.particle;

import com.ballisticops.client.ClientWind;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.LightType;

/**
 * 0.5 patch: one big, dense puff of an explosion cloud. Spawned by {@link com.ballisticops.client.ExplosionCloud}
 * with everything set from code: size, colour (it can start lit orange by the fire and cool down to smoke),
 * how long it lives, how much it swells, buoyancy and drag. It goes through blocks and drifts with the wind.
 */
public class CloudParticle extends BillboardParticle {
    private final float baseScale;
    private final float growth;
    private final float startAlpha;
    private final float hold;
    private final float r0, g0, b0, r1, g1, b1;
    private final int coolTicks;
    private final float glow0;
    private final float drift;
    private float glow;

    public CloudParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz, Sprite sprite,
                         float scale, int life, float growth, float alpha, float hold,
                         float r1, float g1, float b1, float hotR, float hotG, float hotB, int coolTicks, float glow,
                         float drag, float buoyancy, float drift) {
        super(world, x, y, z, sprite);
        this.velocityX = vx;
        this.velocityY = vy;
        this.velocityZ = vz;
        this.baseScale = scale;
        this.scale = scale;
        this.maxAge = life;
        this.growth = growth;
        this.startAlpha = alpha;
        this.hold = hold;
        this.r1 = r1;
        this.g1 = g1;
        this.b1 = b1;
        this.coolTicks = coolTicks;
        if (coolTicks > 0) {
            this.r0 = hotR;
            this.g0 = hotG;
            this.b0 = hotB;
        } else {
            this.r0 = r1;
            this.g0 = g1;
            this.b0 = b1;
        }
        this.glow0 = coolTicks > 0 ? glow : 0.0f;
        this.glow = this.glow0;
        this.velocityMultiplier = drag;
        this.gravityStrength = buoyancy;
        this.drift = drift;
        this.collidesWithWorld = false;
        this.setColor(r0, g0, b0);
        this.setAlpha(0.0f);
        // 0.6: every puff turned its own way and slowly rolling, so the cloud never looks built from round blobs
        this.zRotation = (float) (Math.random() * Math.PI * 2.0);
        this.lastZRotation = this.zRotation;
        this.spin = (float) ((Math.random() - 0.5) * 0.02);
    }

    private final float spin;

    @Override
    public BillboardParticle.RenderType getRenderType() {
        return BillboardParticle.RenderType.PARTICLE_ATLAS_TRANSLUCENT;
    }

    @Override
    public void tick() {
        this.lastZRotation = this.zRotation;
        this.zRotation += spin * (1.0f - (float) this.age / Math.max(1, this.maxAge));
        super.tick();
        if (drift > 0.0f) {
            this.velocityX += ClientWind.x * drift;
            this.velocityZ += ClientWind.z * drift;
        }
        float life = this.maxAge <= 0 ? 1.0f : (float) this.age / (float) this.maxAge;
        float a = startAlpha;
        if (this.age < 4) a *= this.age / 4.0f;
        if (life > hold) a *= 1.0f - (life - hold) / (1.0f - hold);
        this.setAlpha(MathHelper.clamp(a, 0.0f, 1.0f));
        // smoke diffuses: swells fast at first, then slowly
        this.scale = baseScale * (1.0f + growth * MathHelper.sqrt(life));
        if (coolTicks > 0) {
            float k = MathHelper.clamp((float) this.age / coolTicks, 0.0f, 1.0f);
            float s = k * k * (3.0f - 2.0f * k);
            this.setColor(MathHelper.lerp(s, r0, r1), MathHelper.lerp(s, g0, g1), MathHelper.lerp(s, b0, b1));
            this.glow = glow0 * (1.0f - s) * (1.0f - s);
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
}
