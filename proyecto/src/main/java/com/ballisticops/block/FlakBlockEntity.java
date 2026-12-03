package com.ballisticops.block;

import com.ballisticops.missile.Emp;
import com.ballisticops.missile.ImpactManager;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.ballisticops.vehicle.PlaneEntity;
import net.minecraft.block.BlockState;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.vehicle.GunSeatEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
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
 * Flak gun (0.6: manned). A player sits at the gun (right click), lays it with the mouse and fires with the
 * left button. The shells are time-fused: they burst at the fuse distance (set by the gun's rangefinder on the
 * aircraft under the sight, or by hand with the wheel) in a black puff whose splinters tear planes apart.
 */
public class FlakBlockEntity extends BlockEntity implements GeoBlockEntity {
    public static final double RANGE = 420.0;
    public static final double MIN_FUSE = 30.0;
    public static final double SHELL_SPEED = 9.0;
    public static final int RELOAD = 14;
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
    // the gunner
    private UUID gunner;
    private boolean trigger;
    private float fuse = 200.0f;
    private float lastFuse = 200.0f;
    /** Client: somebody is on the gun (the gun then moves smoothly with him). */
    public boolean mannedClient;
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

    public float lastFuse() {
        return lastFuse;
    }

    public float yaw() {
        return yaw;
    }

    public float elev() {
        return elev;
    }

    public int cooldown() {
        return cooldown;
    }

    /** A player takes the gun: sits on the layer's seat. */
    public void man(ServerWorld world, ServerPlayerEntity player) {
        if (gunner != null) {
            PlayerEntity other = world.getPlayerByUuid(gunner);
            if (other != null && other != player && other.getVehicle() instanceof GunSeatEntity seat && seat.gun().equals(pos)) {
                Fx.actionBar(player, Text.literal("Someone is already on this gun").formatted(Formatting.RED));
                return;
            }
        }
        GunSeatEntity seat = new GunSeatEntity(ModEntities.GUN_SEAT, world);
        seat.setGun(pos);
        Vec3d at = GunSeatEntity.seatPos(pos, yaw);
        seat.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0.0f);
        world.spawnEntity(seat);
        if (!player.startRiding(seat, true, true)) {
            seat.discard();
            return;
        }
        player.setYaw(yaw);
        player.setPitch(-elev);
        gunner = player.getUuid();
        trigger = false;
        Fx.actionBar(player, Text.literal("Mouse: aim   Left click: fire   Wheel: fuse   R: auto fuse   Right click: zoom   Shift: leave")
                .formatted(Formatting.GRAY));
    }

    public void gunnerLeft(net.minecraft.entity.Entity e) {
        if (gunner != null && gunner.equals(e.getUuid())) {
            gunner = null;
            trigger = false;
        }
    }

    /** From the gunner's client every tick. */
    public void control(ServerPlayerEntity player, boolean trigger, float fuse) {
        if (gunner == null || !gunner.equals(player.getUuid())) return;
        this.trigger = trigger;
        if (Float.isFinite(fuse)) this.fuse = (float) MathHelper.clamp(fuse, MIN_FUSE, RANGE);
    }

    private long seenShot = -100;
    /** Client hook: the shell's tracer when the gun fires (set by the client entrypoint). */
    public static java.util.function.Consumer<FlakBlockEntity> SHOT_FX;

    public static void clientTick(World world, BlockPos pos, BlockState state, FlakBlockEntity be) {
        be.lastClientYaw = be.clientYaw;
        be.lastClientElev = be.clientElev;
        float dy = MathHelper.wrapDegrees(be.yaw - be.clientYaw);
        be.clientYaw += dy * 0.45f;
        be.clientElev += (be.elev - be.clientElev) * 0.45f;
        if (be.lastShot != be.seenShot) {
            boolean fresh = be.seenShot != -100 && world.getTime() - be.lastShot < 10;
            be.seenShot = be.lastShot;
            if (fresh && SHOT_FX != null) SHOT_FX.accept(be);
        }
    }

    /** Barrel direction (client, smoothed). */
    public Vec3d clientDir() {
        return Vec3d.fromPolar(-clientElev, clientYaw);
    }

    public Vec3d clientMuzzle() {
        return pivot().add(clientDir().multiply(BARREL));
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
        PlayerEntity player = gunner == null ? null : world.getPlayerByUuid(gunner);
        GunSeatEntity seat = player != null && player.getVehicle() instanceof GunSeatEntity s && s.gun().equals(pos) ? s : null;
        if (seat == null) {
            if (gunner != null) {
                gunner = null;
                trigger = false;
            }
            tracking = false;
            return;
        }
        tracking = true;
        if (Emp.disabled(world, pos)) {
            if (world.getTime() % 20 == 0) Fx.actionBar(player, Text.literal("Gun knocked out by an EMP").formatted(Formatting.RED));
            return;
        }
        // the heavy carriage follows the gunner's eye at its own pace
        float wantYaw = player.getYaw();
        float wantElev = (float) MathHelper.clamp(-player.getPitch(), -4.0, 86.0);
        float dy = MathHelper.wrapDegrees(wantYaw - yaw);
        yaw = MathHelper.wrapDegrees(yaw + MathHelper.clamp(dy, -9.0f, 9.0f));
        elev += MathHelper.clamp(wantElev - elev, -6.0f, 6.0f);
        Vec3d at = GunSeatEntity.seatPos(pos, yaw);
        seat.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0.0f);
        if (++syncTimer >= 2) {
            syncTimer = 0;
            sync();
        }
        if (trigger && cooldown <= 0) fire(world, fuse);
    }

    @SuppressWarnings("unused")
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

    private void fire(ServerWorld world, double fuseDist) {
        cooldown = RELOAD;
        lastShot = world.getTime();
        lastFuse = (float) fuseDist;
        sync();
        Random r = world.getRandom();
        Vec3d mz = muzzle();
        Vec3d dir = Vec3d.fromPolar(-elev, yaw);
        Fx.soundAround(world, mz, ModSounds.FLAK_FIRE, 260, 1.0f, 0.9f + r.nextFloat() * 0.15f);
        Fx.particles(world, ModParticles.FLAME_BIG, mz.x, mz.y, mz.z, 0, dir.x * 0.6, dir.y * 0.6, dir.z * 0.6, 1.0, 192, true);
        Fx.particles(world, ModParticles.FLAME_BIG, mz.x, mz.y, mz.z, 3, 0.2, 0.2, 0.2, 0.05, 192, true);
        Fx.particles(world, ModParticles.SMOKE_LIGHT, mz.x, mz.y, mz.z, 6, 0.4, 0.4, 0.4, 0.04, 192, false);
        Fx.shakeAround(world, mz, 12, 0.25f, 6);
        // the shell flies along the barrel, drops a little, and its time fuse fires at the set distance
        int ticks = Math.max(2, (int) Math.round(fuseDist / SHELL_SPEED));
        Vec3d aim = mz.add(dir.multiply(fuseDist)).add(0.0, -0.5 * 0.02 * ticks * ticks, 0.0);
        double spread = 0.8 + fuseDist / 140.0;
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
        view.putFloat("LastFuse", lastFuse);
        view.putInt("Manned", gunner != null ? 1 : 0);
        if (owner != null) view.putString("Owner", owner.toString());
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        yaw = view.getFloat("Yaw", 0.0f);
        elev = view.getFloat("Elev", 10.0f);
        lastShot = view.getLong("LastShot", -100L);
        lastFuse = view.getFloat("LastFuse", 200.0f);
        mannedClient = view.getInt("Manned", 0) == 1;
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
