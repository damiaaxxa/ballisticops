package com.ballisticops.missile;

import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/** Empty first stage dropped by the bigger missiles. It tumbles down and smashes into the ground. */
public class SpentStageEntity extends Entity implements RenderedProjectile {
    private static final TrackedData<Integer> KIND = DataTracker.registerData(SpentStageEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> COUNT = DataTracker.registerData(SpentStageEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private int age;
    private float spin;

    public SpentStageEntity(EntityType<? extends SpentStageEntity> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
    }

    public void setup(int kind, int count, float yaw, float pitch) {
        this.dataTracker.set(KIND, kind);
        this.dataTracker.set(COUNT, Math.max(1, count));
        this.setYaw(yaw);
        this.setPitch(pitch);
        this.spin = 3.0f + this.getRandom().nextFloat() * 4.0f;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(KIND, 1);
        builder.add(COUNT, 1);
    }

    @Override
    public int renderKind() {
        return this.dataTracker.get(KIND);
    }

    @Override
    public int renderSegments() {
        return this.dataTracker.get(COUNT);
    }

    @Override
    public float renderScale() {
        return 1.0f;
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 512.0 * 512.0;
    }

    @Override
    protected void readCustomData(ReadView view) {
        this.dataTracker.set(KIND, view.getInt("Kind", 1));
        this.dataTracker.set(COUNT, view.getInt("Count", 1));
        age = view.getInt("Age", 0);
    }

    @Override
    protected void writeCustomData(WriteView view) {
        view.putInt("Kind", renderKind());
        view.putInt("Count", renderSegments());
        view.putInt("Age", age);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.getEntityWorld() instanceof ServerWorld world)) return;
        age++;
        Vec3d pos = new Vec3d(getX(), getY(), getZ());
        Vec3d vel = getVelocity().multiply(0.985).add(0, -0.06, 0);
        Vec3d next = pos.add(vel);
        if (age > 2400 || next.y < world.getBottomY() - 8) {
            discard();
            return;
        }
        BlockHitResult hit = world.raycast(new RaycastContext(pos, next.add(vel.normalize().multiply(renderSegments())),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            crash(world, hit.getPos(), world.getFluidState(hit.getBlockPos()).isIn(FluidTags.WATER));
            return;
        }
        setVelocity(vel);
        setPosition(next.x, next.y, next.z);
        // Tumble: the empty tube flips over while it falls.
        this.setYaw(this.getYaw() + spin);
        float pitch = (float) (-Math.asin(MathHelper.clamp(-vel.normalize().y, -1.0, 1.0)) * (180.0 / Math.PI));
        this.setPitch(MathHelper.clamp(pitch, -89.0f, 89.0f));
        if (age % 3 == 0 && age < 120) {
            Fx.particles(world, ModParticles.SMOKE_LIGHT, getX(), getY(), getZ(), 0, 0, 0.02, 0, 1.0, 256, false);
        }
    }

    private void crash(ServerWorld world, Vec3d at, boolean water) {
        if (water) {
            ImpactManager.smallSplash(world, at);
        } else {
            Fx.particles(world, ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 1, 0.3, 0.3, 0.3, 0.0, 256, true);
            Fx.particles(world, ModParticles.DUST_CLOUD, at.x, at.y + 0.5, at.z, 8, 1.2, 0.4, 1.2, 0.1, 256, true);
            Fx.particles(world, ParticleTypes.LAVA, at.x, at.y + 0.5, at.z, 6, 0.6, 0.3, 0.6, 0.0, 128, false);
        }
        Fx.soundAround(world, at, ModSounds.STAGE_CRASH, 160, 1.0f, 0.9f + world.getRandom().nextFloat() * 0.2f);
        Fx.shakeAround(world, at, 40, 0.3f, 10);
        DamageSource src = world.getDamageSources().create(com.ballisticops.registry.ModDamage.MISSILE_BLAST);
        for (Entity e : world.getOtherEntities(this, new Box(BlockPos.ofFloored(at)).expand(3.0), Entity::isAlive)) {
            if (e instanceof LivingEntity) e.damage(world, src, 14.0f);
        }
        discard();
    }
}
