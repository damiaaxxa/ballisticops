package com.ballisticops.missile;

import com.ballisticops.util.Fx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

/** One submunition of the CM-4 Hailstorm: falls, and explodes on contact. Anti-personnel. */
public class BombletEntity extends Entity implements RenderedProjectile {
    private int life;

    public BombletEntity(EntityType<? extends BombletEntity> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
    }

    @Override
    public int renderKind() {
        return 8;
    }

    @Override
    public int renderSegments() {
        return 1;
    }

    @Override
    public float renderScale() {
        return 1.0f;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        return false;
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
        life++;
        Vec3d pos = new Vec3d(getX(), getY(), getZ());
        Vec3d vel = getVelocity().add(0, -0.05, 0).multiply(0.99);
        Vec3d next = pos.add(vel);
        BlockHitResult hit = world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.ANY, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            explode(world, hit.getPos());
            return;
        }
        if (life > 4) {
            List<Entity> victims = world.getOtherEntities(this, new Box(pos, next).expand(0.4),
                    e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
            if (!victims.isEmpty()) {
                explode(world, pos);
                return;
            }
        }
        if (life > 200 || next.y < world.getBottomY()) {
            explode(world, pos);
            return;
        }
        this.setVelocity(vel);
        this.setPosition(next.x, next.y, next.z);
        double h = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
        this.setYaw((float) (MathHelper.atan2(-vel.x, vel.z) * (180.0 / Math.PI)));
        this.setPitch((float) (-MathHelper.atan2(vel.y, h) * (180.0 / Math.PI)));
        if (life % 2 == 0) Fx.particles(world, ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 1, 0.02, 0.02, 0.02, 0.0, 128, false);
    }

    private void explode(ServerWorld world, Vec3d p) {
        ImpactManager.bomblet(world, p);
        this.discard();
    }
}
