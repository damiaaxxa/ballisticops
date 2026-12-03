package com.ballisticops.missile;

import com.ballisticops.ServerConfig;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.PositionInterpolator;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** A falling bomb (0.5): plain ballistics, the nose follows the flight path, and a long whistle on the way down. */
public class BombEntity extends Entity implements GeoEntity {
    private static final TrackedData<Integer> KIND = DataTracker.registerData(BombEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> CHUTE = DataTracker.registerData(BombEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    /** Client side: starts the whistle and the trail (set by the client entry point). */
    public static Consumer<BombEntity> CLIENT_TICK;

    private final PositionInterpolator interpolator = new PositionInterpolator(this, 2);
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    private int life;
    private UUID plane;
    private boolean burst;
    private boolean inWater;
    private double waterTravel;
    // digging (Tallboy / Grand Slam)
    private boolean digging;
    private double digLeft;
    private Vec3d digDir;
    private Vec3d entry;
    private BlockState entryState;
    private int digTicks;
    // client
    public boolean clientStarted;
    public float chuteAnim;
    public float lastChuteAnim;

    public BombEntity(EntityType<? extends BombEntity> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(KIND, 0);
        builder.add(CHUTE, false);
    }

    public BombType bomb() {
        return BombType.byIndex(this.dataTracker.get(KIND));
    }

    public boolean chuteOpen() {
        return this.dataTracker.get(CHUTE);
    }

    public int life() {
        return life;
    }

    public void launch(BombType type, Vec3d pos, Vec3d vel, PlaneEntity from) {
        this.dataTracker.set(KIND, type.ordinal());
        this.plane = from != null ? from.getUuid() : null;
        this.setPosition(pos.x, pos.y, pos.z);
        this.setVelocity(vel);
        orient(vel);
        this.setLastPositionAndAngles(pos, getYaw(), getPitch());
    }

    private void orient(Vec3d v) {
        double h = Math.sqrt(v.x * v.x + v.z * v.z);
        if (h < 1.0e-4 && Math.abs(v.y) < 1.0e-4) return;
        this.setYaw((float) (MathHelper.atan2(-v.x, v.z) * MathHelper.DEGREES_PER_RADIAN));
        this.setPitch((float) (-MathHelper.atan2(v.y, h) * MathHelper.DEGREES_PER_RADIAN));
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        return false;
    }

    @Override
    public PositionInterpolator getInterpolator() {
        return interpolator;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 400.0 * 400.0;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        lastChuteAnim = chuteAnim;
        super.tick();
        life++;
        if (!(this.getEntityWorld() instanceof ServerWorld world)) {
            interpolator.tick();
            chuteAnim = Math.min(1.0f, chuteAnim + (chuteOpen() ? 0.08f : 0.0f));
            if (CLIENT_TICK != null) CLIENT_TICK.accept(this);
            return;
        }
        BombType type = bomb();
        if (digging) {
            tickDig(world, type);
            return;
        }
        Vec3d pos = this.getEntityPos();
        Vec3d vel = this.getVelocity();
        if (type.parachute() && life == 30) {
            this.dataTracker.set(CHUTE, true);
            Fx.soundAround(world, pos, ModSounds.HATCH_OPEN, 96, 1.0f, 0.6f);
        }
        if (chuteOpen()) {
            vel = new Vec3d(vel.x * 0.93, vel.y * 0.9 - 0.05, vel.z * 0.93);
        } else if (inWater) {
            vel = vel.multiply(0.8).add(0.0, -0.03, 0.0);
        } else {
            vel = vel.multiply(0.996).add(0.0, -0.05, 0.0);
        }
        Vec3d next = pos.add(vel);
        double ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(next.x), MathHelper.floor(next.z));
        // Incendiary: bursts high and rains fire.
        if (type == BombType.INCENDIARY && !burst && next.y - ground < 30.0 && vel.y < 0.0 && life > 10) {
            burst = true;
            incendiaryBurst(world, pos, vel);
        }
        // MOAB: air burst a few blocks above the ground.
        if (type.parachute() && next.y - ground < 5.0 && life > 20) {
            detonate(world, BlockPos.ofFloored(next.x, ground, next.z), vel.length(), null);
            return;
        }
        BlockHitResult hit = world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            if (type.dig > 0.0 && !inWater) {
                startDig(world, hit, vel, type);
            } else {
                detonate(world, hit.getBlockPos(), vel.length(), null);
            }
            return;
        }
        if (!inWater && world.getFluidState(BlockPos.ofFloored(next)).isIn(net.minecraft.registry.tag.FluidTags.WATER)) {
            inWater = true;
            ImpactManager.smallSplash(world, next);
            Fx.soundAround(world, next, ModSounds.SPLASH_BIG, 160, 1.0f, 1.2f);
        }
        if (inWater) {
            waterTravel += vel.length();
            if (waterTravel > 4.0) {
                detonate(world, BlockPos.ofFloored(next), vel.length(), null);
                return;
            }
        }
        if (life > 6) {
            List<Entity> victims = world.getOtherEntities(this, new Box(pos, next).expand(0.6),
                    e -> e.isAlive() && !e.isSpectator() && (e instanceof LivingEntity || e instanceof PlaneEntity)
                            && !(e instanceof PlaneEntity p && p.getUuid().equals(plane))
                            && !(e.getVehicle() instanceof PlaneEntity p2 && p2.getUuid().equals(plane)));
            if (!victims.isEmpty()) {
                detonate(world, victims.get(0).getBlockPos(), vel.length(), null);
                return;
            }
        }
        if (life > 20 * 120 || next.y < world.getBottomY() + 2) {
            detonate(world, BlockPos.ofFloored(next), vel.length(), null);
            return;
        }
        this.setVelocity(vel);
        this.setPosition(next.x, next.y, next.z);
        orient(vel);
    }

    private void incendiaryBurst(ServerWorld world, Vec3d p, Vec3d vel) {
        Random r = world.getRandom();
        Fx.soundAround(world, p, ModSounds.CLUSTER_BURST, 300, 1.0f, 1.1f);
        Fx.particles(world, ModParticles.FIREBALL, p.x, p.y, p.z, 6, 0.6, 0.6, 0.6, 0.05, 400, true);
        for (int i = 0; i < 36; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double sp = 0.25 + r.nextDouble() * 0.55;
            Fx.particles(world, ModParticles.STREAK, p.x, p.y, p.z, 0, vel.x * 0.4 + Math.cos(a) * sp, -0.4 - r.nextDouble() * 0.5,
                    vel.z * 0.4 + Math.sin(a) * sp, 1.0, 400, true);
            Fx.particles(world, ModParticles.FLAME_BIG, p.x, p.y, p.z, 0, vel.x * 0.4 + Math.cos(a) * sp * 0.8, -0.3 - r.nextDouble() * 0.4,
                    vel.z * 0.4 + Math.sin(a) * sp * 0.8, 1.0, 400, true);
        }
    }

    // ------------------------------------------------------------------ earthquake bombs

    private void startDig(ServerWorld world, BlockHitResult hit, Vec3d vel, BombType type) {
        digging = true;
        digLeft = type.dig;
        Vec3d d = vel.normalize();
        digDir = d.y > -0.75 ? new Vec3d(d.x * 0.5, -0.86, d.z * 0.5).normalize() : d;
        entry = hit.getPos();
        entryState = world.getBlockState(hit.getBlockPos());
        if (entryState.isAir()) entryState = Blocks.DIRT.getDefaultState();
        Random r = world.getRandom();
        BlockStateParticleEffect chunks = new BlockStateParticleEffect(ParticleTypes.BLOCK, entryState);
        for (int i = 0; i < 200; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double up = 0.5 + r.nextDouble() * 1.4;
            double out = 0.3 + r.nextDouble() * 1.0;
            Fx.particles(world, chunks, entry.x, entry.y + 0.3, entry.z, 0, Math.cos(a) * out, up, Math.sin(a) * out, 1.0, 256, true);
        }
        Fx.particles(world, ModParticles.DUST_CLOUD, entry.x, entry.y + 0.5, entry.z, 30, 1.5, 0.5, 1.5, 0.15, 256, true);
        Fx.soundAround(world, entry, ModSounds.PENETRATE, 260, 1.0f, 0.8f);
        Fx.shakeAround(world, entry, 80, 0.7f, 25);
        this.setPosition(entry.x, entry.y, entry.z);
    }

    private void tickDig(ServerWorld world, BombType type) {
        digTicks++;
        Vec3d next = this.getEntityPos().add(digDir.multiply(0.9));
        BlockPos np = BlockPos.ofFloored(next);
        BlockState s = world.getBlockState(np);
        if (s.getHardness(world, np) < 0) {
            detonate(world, np, 1.0, entry);
            return;
        }
        digLeft -= 0.9 * cost(world, np, s);
        if (ServerConfig.blockDamage()) {
            int rad = type == BombType.GRAND_SLAM ? 1 : 1;
            for (BlockPos q : BlockPos.iterate(np.add(-rad, -1, -rad), np.add(rad, 1, rad))) {
                if (q.getManhattanDistance(np) > 2) continue;
                BlockState qs = world.getBlockState(q);
                if (!qs.isAir() && qs.getHardness(world, q) >= 0 && qs.getHardness(world, q) < 30 && !qs.hasBlockEntity()) {
                    world.setBlockState(q, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                }
            }
        }
        if (digTicks % 2 == 0 && entry != null) {
            Random r = world.getRandom();
            BlockStateParticleEffect chunks = new BlockStateParticleEffect(ParticleTypes.BLOCK, entryState);
            for (int i = 0; i < 16; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                Fx.particles(world, chunks, entry.x, entry.y + 0.3, entry.z, 0, Math.cos(a) * 0.4, 0.5 + r.nextDouble() * 0.6,
                        Math.sin(a) * 0.4, 1.0, 192, false);
            }
            if (digTicks % 8 == 0) Fx.shakeAround(world, entry, 48, 0.35f, 10);
        }
        if (digLeft <= 0.0 || digTicks > 60 || next.y < world.getBottomY() + 3) {
            detonate(world, np, 1.0, entry);
            return;
        }
        this.setPosition(next.x, next.y, next.z);
    }

    private static double cost(ServerWorld world, BlockPos p, BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty()) return 0.2;
        float hardness = s.getHardness(world, p);
        float res = s.getBlock().getBlastResistance();
        if (res >= 600f) return 4.0;
        if (res >= 15f) return 2.0;
        if (hardness <= 0.8f) return 0.5;
        if (hardness <= 2.0f) return 0.8;
        if (hardness <= 4.0f) return 1.2;
        return 1.6;
    }

    // ------------------------------------------------------------------ detonation

    private void detonate(ServerWorld world, BlockPos at, double impactSpeed, Vec3d vent) {
        BombType type = bomb();
        // free-fall bombs are subsonic: no supersonic slam on top of the blast (it sounded like a second explosion)
        ImpactManager.detonate(world, at, type.tier, vent, null, 0.0);
        if (type == BombType.INCENDIARY && ServerConfig.fires()) scatterFire(world, at, 14, 46);
        this.discard();
    }

    /** The incendiary's burning filling lands all around the impact point. */
    private static void scatterFire(ServerWorld world, BlockPos c, int radius, int count) {
        Random r = world.getRandom();
        for (int i = 0; i < count; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double d = Math.sqrt(r.nextDouble()) * radius;
            int x = c.getX() + (int) Math.round(Math.cos(a) * d);
            int z = c.getZ() + (int) Math.round(Math.sin(a) * d);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos p = new BlockPos(x, y, z);
            if (world.getBlockState(p).isAir() && Blocks.FIRE.getDefaultState().canPlaceAt(world, p)) {
                world.setBlockState(p, Blocks.FIRE.getDefaultState(), Block.NOTIFY_ALL);
            }
        }
    }

    // ------------------------------------------------------------------ save / load

    @Override
    protected void readCustomData(ReadView view) {
        this.dataTracker.set(KIND, view.getInt("Kind", 0));
        life = view.getInt("Life", 0);
    }

    @Override
    protected void writeCustomData(WriteView view) {
        view.putInt("Kind", this.dataTracker.get(KIND));
        view.putInt("Life", life);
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
