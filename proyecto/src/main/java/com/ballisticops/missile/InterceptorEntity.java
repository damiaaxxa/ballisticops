package com.ballisticops.missile;

import com.ballisticops.registry.ModParticles;
import com.ballisticops.util.Fx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Small, fast surface-to-air missile. Climbs out of the launcher, then flies a lead-pursuit course
 * (aims where the target WILL be) and detonates with a proximity fuse. 0.6: the kill chance comes from the
 * radar guiding it (55% with a MK I to 92% with a MK V), and it flies far enough for the longer radar ranges.
 */
public class InterceptorEntity extends Entity implements RenderedProjectile {
    private static final int MAX_LIFE = 240;
    private UUID targetId;
    private float hitChance = 0.85f;
    private int life;

    public InterceptorEntity(EntityType<? extends InterceptorEntity> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
    }

    public void launch(Vec3d pos, UUID target, float hitChance) {
        this.hitChance = hitChance;
        this.setPosition(pos.x, pos.y, pos.z);
        this.targetId = target;
        this.setVelocity(new Vec3d(0, 0.6, 0));
        this.setPitch(-90.0f);
    }

    @Override
    public int renderKind() {
        return 7;
    }

    @Override
    public int renderSegments() {
        return 1;
    }

    @Override
    public float renderScale() {
        return 0.75f;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 400.0 * 400.0;
    }

    @Override
    protected void readCustomData(ReadView view) {
    }

    @Override
    protected void writeCustomData(WriteView view) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.getEntityWorld() instanceof ServerWorld world)) return;
        Vec3d pos = new Vec3d(getX(), getY(), getZ());
        if (targetId == null) {
            this.discard();
            return;
        }
        life++;
        Entity t = world.getEntity(targetId);
        if (!(t instanceof MissileEntity m) || !m.isAlive() || life > MAX_LIFE) {
            ImpactManager.interceptFizzle(world, pos);
            this.discard();
            return;
        }
        Vec3d vel = getVelocity();
        double speed = vel.length();
        Vec3d dir = speed > 1.0E-4 ? vel.multiply(1.0 / speed) : new Vec3d(0, 1, 0);
        Vec3d tc = new Vec3d(m.getX(), m.getY(), m.getZ()).add(m.headingDir().multiply(m.length() * 0.5));
        double dist = pos.distanceTo(tc);
        double lead = Math.min(30.0, dist / Math.max(1.0, speed));
        Vec3d aim = life < 5 ? new Vec3d(0, 1, 0) : tc.add(m.getVelocity().multiply(lead)).subtract(pos);
        Vec3d desired = aim.lengthSquared() < 1.0E-6 ? dir : aim.normalize();
        Vec3d newDir = dir.add(desired.subtract(dir).multiply(0.35));
        newDir = newDir.lengthSquared() < 1.0E-6 ? desired : newDir.normalize();
        double newSpeed = Math.min(4.8, Math.max(0.6, speed) + 0.4);
        Vec3d next = pos.add(newDir.multiply(newSpeed));

        if (dist < 4.0 || segmentDistance(pos, next, tc) < 3.5) {
            ImpactManager.interceptBlast(world, tc);
            if (world.getRandom().nextFloat() < hitChance) m.intercept(world);
            this.discard();
            return;
        }
        if (life > 3) {
            BlockHitResult hit = world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.ANY, this));
            if (hit.getType() == HitResult.Type.BLOCK) {
                ImpactManager.interceptFizzle(world, hit.getPos());
                this.discard();
                return;
            }
        }
        this.setVelocity(newDir.multiply(newSpeed));
        this.setPosition(next.x, next.y, next.z);
        if (Math.abs(newDir.x) + Math.abs(newDir.z) > 1.0E-3) {
            this.setYaw((float) (MathHelper.atan2(-newDir.x, newDir.z) * (180.0 / Math.PI)));
        }
        this.setPitch((float) (-Math.asin(MathHelper.clamp(newDir.y, -1.0, 1.0)) * (180.0 / Math.PI)));
        Fx.particles(world, ModParticles.FLAME_BIG, next.x, next.y, next.z, 1, 0.05, 0.05, 0.05, 0.02, 256, false);
        if (life % 2 == 0) {
            Fx.particles(world, ModParticles.SMOKE_LIGHT, pos.x, pos.y, pos.z, 0, 0, 0.01, 0, 1.0, 256, true);
        }
    }

    private static double segmentDistance(Vec3d a, Vec3d b, Vec3d p) {
        Vec3d ab = b.subtract(a);
        double len2 = ab.lengthSquared();
        if (len2 < 1.0E-6) return a.distanceTo(p);
        double t = MathHelper.clamp(p.subtract(a).dotProduct(ab) / len2, 0.0, 1.0);
        return a.add(ab.multiply(t)).distanceTo(p);
    }
}
