package com.ballisticops.block;

import com.ballisticops.missile.Emp;
import com.ballisticops.missile.ImpactManager;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * 0.5 flak gun: tracks the nearest enemy bomber, leads it and fires time-fused shells that burst in black puffs.
 * Planes flown by the owner of the gun are left alone.
 */
public class FlakBlockEntity extends BlockEntity implements GeoBlockEntity {
    public static final double RANGE = 220.0;
    public static final double SHELL_SPEED = 9.0;
    public static final int RELOAD = 24;
    /** Barrel pivot above the block (blocks) and the barrel length. */
    public static final double PIVOT_Y = 18.0 / 16.0;
    public static final double BARREL = 2.55;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private UUID owner;
    /** Aim, MC yaw convention (0 = south) and elevation in degrees (positive = up). */
    private float yaw;
    private float elev = 10.0f;
    private long lastShot = -100;
    private int cooldown;
    private int syncTimer;
    private boolean tracking;
    // client smoothing
    public float clientYaw;
    public float clientElev = 10.0f;
    public float lastClientYaw;
    public float lastClientElev = 10.0f;

    public FlakBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLAK, pos, state);
    }

    public void setOwner(UUID id) {
        owner = id;
        markDirty();
    }

    public long lastShot() {
        return lastShot;
    }

    public static void clientTick(World world, BlockPos pos, BlockState state, FlakBlockEntity be) {
        be.lastClientYaw = be.clientYaw;
        be.lastClientElev = be.clientElev;
        float dy = MathHelper.wrapDegrees(be.yaw - be.clientYaw);
        be.clientYaw += dy * 0.3f;
        be.clientElev += (be.elev - be.clientElev) * 0.3f;
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, FlakBlockEntity be) {
        if (world instanceof ServerWorld sw) be.tick(sw);
    }

    private Vec3d pivot() {
        return new Vec3d(pos.getX() + 0.5, pos.getY() + PIVOT_Y, pos.getZ() + 0.5);
    }

    private Vec3d muzzle() {
        return pivot().add(Vec3d.fromPolar(-elev, yaw).multiply(BARREL));
    }

    private void tick(ServerWorld world) {
        if (cooldown > 0) cooldown--;
        if (Emp.disabled(world, pos)) return;
        if (world.getTime() % 2 != 0 && !tracking) return;
        PlaneEntity target = findTarget(world);
        boolean was = tracking;
        tracking = target != null;
        if (target == null) {
            if (was) sync();
            return;
        }
        Vec3d m = pivot();
        Vec3d t = target.getEntityPos().add(0.0, target.type.axisY, 0.0);
        Vec3d v = target.getMovement();
        Vec3d aim = lead(m, t, v);
        Vec3d d = aim.subtract(m);
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        float wantYaw = (float) (MathHelper.atan2(-d.x, d.z) * MathHelper.DEGREES_PER_RADIAN);
        float wantElev = (float) MathHelper.clamp(MathHelper.atan2(d.y, h) * MathHelper.DEGREES_PER_RADIAN, 3.0, 85.0);
        float dy = MathHelper.wrapDegrees(wantYaw - yaw);
        yaw += MathHelper.clamp(dy, -7.0f, 7.0f);
        elev += MathHelper.clamp(wantElev - elev, -5.0f, 5.0f);
        if (++syncTimer >= 3) {
            syncTimer = 0;
            sync();
        }
        if (cooldown <= 0 && Math.abs(dy) < 5.0f && Math.abs(wantElev - elev) < 5.0f) fire(world, aim);
    }

    private PlaneEntity findTarget(ServerWorld world) {
        Vec3d c = pivot();
        PlaneEntity best = null;
        double bestD = RANGE * RANGE;
        for (PlaneEntity p : world.getEntitiesByClass(PlaneEntity.class, new Box(c, c).expand(RANGE), e -> e.isAlive() && e.airborne())) {
            LivingEntity pilot = p.getControllingPassenger();
            if (pilot == null) continue;
            if (owner != null && pilot.getUuid().equals(owner)) continue;
            if (p.getY() < c.y + 6.0) continue;
            double d = p.squaredDistanceTo(c);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Where to aim so a shell flying at SHELL_SPEED meets a target moving at v. */
    private static Vec3d lead(Vec3d m, Vec3d t, Vec3d v) {
        Vec3d d = t.subtract(m);
        double a = v.dotProduct(v) - SHELL_SPEED * SHELL_SPEED;
        double b = 2.0 * d.dotProduct(v);
        double c = d.dotProduct(d);
        double disc = b * b - 4.0 * a * c;
        double time = Math.sqrt(c) / SHELL_SPEED;
        if (disc >= 0.0 && Math.abs(a) > 1.0e-6) {
            double r1 = (-b - Math.sqrt(disc)) / (2.0 * a);
            double r2 = (-b + Math.sqrt(disc)) / (2.0 * a);
            double best = Double.MAX_VALUE;
            if (r1 > 0.0) best = r1;
            if (r2 > 0.0 && r2 < best) best = r2;
            if (best != Double.MAX_VALUE) time = best;
        }
        return t.add(v.multiply(time));
    }

    private void fire(ServerWorld world, Vec3d aim) {
        cooldown = RELOAD;
        lastShot = world.getTime();
        sync();
        Random r = world.getRandom();
        Vec3d mz = muzzle();
        Vec3d dir = Vec3d.fromPolar(-elev, yaw);
        Fx.soundAround(world, mz, ModSounds.FLAK_FIRE, 260, 1.0f, 0.9f + r.nextFloat() * 0.15f);
        Fx.particles(world, ModParticles.FLAME_BIG, mz.x, mz.y, mz.z, 0, dir.x * 0.6, dir.y * 0.6, dir.z * 0.6, 1.0, 192, true);
        Fx.particles(world, ModParticles.FLAME_BIG, mz.x, mz.y, mz.z, 3, 0.2, 0.2, 0.2, 0.05, 192, true);
        Fx.particles(world, ModParticles.SMOKE_LIGHT, mz.x, mz.y, mz.z, 6, 0.4, 0.4, 0.4, 0.04, 192, false);
        Fx.shakeAround(world, mz, 12, 0.25f, 6);
        double dist = aim.distanceTo(mz);
        int ticks = Math.max(2, (int) Math.round(dist / SHELL_SPEED));
        double spread = 2.0 + dist / 55.0;
        Vec3d burst = aim.add(r.nextGaussian() * spread, r.nextGaussian() * spread * 0.7, r.nextGaussian() * spread);
        ImpactManager.delay(world, ticks, () -> burst(world, burst, owner));
    }

    /** The time fuse goes off: a black puff and a cloud of splinters. */
    private static void burst(ServerWorld world, Vec3d p, UUID owner) {
        Random r = world.getRandom();
        Fx.soundAround(world, p, ModSounds.FLAK_BURST, 320, 1.0f, 0.85f + r.nextFloat() * 0.3f);
        Fx.particles(world, ParticleTypes.EXPLOSION, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0, 320, true);
        Fx.particles(world, ModParticles.FLAME_BIG, p.x, p.y, p.z, 4, 0.4, 0.4, 0.4, 0.06, 320, true);
        Fx.particles(world, ModParticles.SMOKE_DARK, p.x, p.y, p.z, 14, 0.9, 0.9, 0.9, 0.03, 400, true);
        Fx.particles(world, ModParticles.SPARK, p.x, p.y, p.z, 12, 0.3, 0.3, 0.3, 0.6, 200, false);
        for (Entity e : world.getOtherEntities(null, new Box(p, p).expand(9.0), e -> e.isAlive())) {
            Vec3d c = e instanceof PlaneEntity pl ? pl.getEntityPos().add(0.0, pl.type.axisY, 0.0) : e.getBoundingBox().getCenter();
            double d = c.distanceTo(p);
            if (e instanceof PlaneEntity plane) {
                if (d < 8.5) plane.hurt(world, (float) (26.0 * (1.0 - d / 9.0)));
            } else if (e instanceof LivingEntity le && d < 5.0 && !(le.getVehicle() instanceof PlaneEntity && d > 2.5)) {
                le.damage(world, world.getDamageSources().explosion(null, null), (float) (10.0 * (1.0 - d / 5.0)));
            }
        }
    }

    private void sync() {
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), 3);
    }

    // ------------------------------------------------------------------ save / sync

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        view.putFloat("Yaw", yaw);
        view.putFloat("Elev", elev);
        view.putLong("LastShot", lastShot);
        if (owner != null) view.putString("Owner", owner.toString());
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        yaw = view.getFloat("Yaw", 0.0f);
        elev = view.getFloat("Elev", 10.0f);
        lastShot = view.getLong("LastShot", -100L);
        String o = view.getString("Owner", "");
        try {
            owner = o.isEmpty() ? null : UUID.fromString(o);
        } catch (IllegalArgumentException e) {
            owner = null;
        }
    }

    @Override
    public net.minecraft.network.packet.Packet<net.minecraft.network.listener.ClientPlayPacketListener> toUpdatePacket() {
        return net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public net.minecraft.nbt.NbtCompound toInitialChunkDataNbt(net.minecraft.registry.RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }

    // ------------------------------------------------------------------ GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
