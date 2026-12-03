package com.ballisticops.client.particle;

import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.BillboardParticleSubmittable;
import net.minecraft.client.render.Camera;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Quaternionf;

/**
 * 0.6: the glowing tracer of a fighter's bullet. It flies as fast as the bullet and is drawn as a short bright
 * streak (a row of small glowing quads along its path), so a burst reads as lines of fire across the sky.
 * It stops at the first block it meets with a tiny flash.
 */
public class TracerParticle extends BillboardParticle {
    private static final int QUADS = 9;
    private final float length;
    private final float r0, g0, b0;

    public TracerParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz, Sprite sprite, int life,
                          float size, float length, float r, float g, float b) {
        super(world, x, y, z, sprite);
        this.velocityX = vx;
        this.velocityY = vy;
        this.velocityZ = vz;
        this.maxAge = life;
        this.scale = size;
        this.length = length;
        this.r0 = r;
        this.g0 = g;
        this.b0 = b;
        this.collidesWithWorld = false;
        this.gravityStrength = 0.0f;
        this.velocityMultiplier = 1.0f;
        this.setColor(r, g, b);
        this.setAlpha(1.0f);
    }

    @Override
    public BillboardParticle.RenderType getRenderType() {
        return BillboardParticle.RenderType.PARTICLE_ATLAS_TRANSLUCENT;
    }

    @Override
    public void tick() {
        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        if (this.age++ >= this.maxAge) {
            this.markDead();
            return;
        }
        Vec3d from = new Vec3d(this.x, this.y, this.z);
        Vec3d to = from.add(this.velocityX, this.velocityY, this.velocityZ);
        BlockHitResult hit = this.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.ANY, net.minecraft.block.ShapeContext.absent()));
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3d p = hit.getPos();
            this.x = p.x;
            this.y = p.y;
            this.z = p.z;
            this.world.addParticleClient(com.ballisticops.registry.ModParticles.SPARK, p.x, p.y, p.z, 0.0, 0.05, 0.0);
            this.markDead();
            return;
        }
        this.x = to.x;
        this.y = to.y;
        this.z = to.z;
        this.velocityY -= 0.02;
        // the burning tracer compound fades from white-yellow to orange-red
        float life = (float) this.age / this.maxAge;
        this.setColor(r0, MathHelper.lerp(life, g0, g0 * 0.6f), MathHelper.lerp(life, b0, b0 * 0.3f));
        if (life > 0.8f) this.setAlpha(1.0f - (life - 0.8f) / 0.2f);
    }

    @Override
    protected void render(BillboardParticleSubmittable submittable, Camera camera, Quaternionf rotation, float tickProgress) {
        Vec3d cam = camera.getCameraPos();
        double hx = MathHelper.lerp(tickProgress, this.lastX, this.x);
        double hy = MathHelper.lerp(tickProgress, this.lastY, this.y);
        double hz = MathHelper.lerp(tickProgress, this.lastZ, this.z);
        double vl = Math.sqrt(velocityX * velocityX + velocityY * velocityY + velocityZ * velocityZ);
        if (vl < 1.0E-4) {
            renderVertex(submittable, rotation, (float) (hx - cam.x), (float) (hy - cam.y), (float) (hz - cam.z), tickProgress);
            return;
        }
        // the streak trails behind the head, never further back than where the bullet left the gun
        double len = Math.min(length, (this.age + tickProgress) * vl);
        double dx = -velocityX / vl * len / (QUADS - 1);
        double dy = -velocityY / vl * len / (QUADS - 1);
        double dz = -velocityZ / vl * len / (QUADS - 1);
        for (int i = 0; i < QUADS; i++) {
            renderVertex(submittable, rotation, (float) (hx + dx * i - cam.x), (float) (hy + dy * i - cam.y), (float) (hz + dz * i - cam.z),
                    tickProgress);
        }
    }

    @Override
    public int getBrightness(float tint) {
        return 0xF000F0;
    }
}
