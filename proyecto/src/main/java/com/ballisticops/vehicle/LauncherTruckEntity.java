package com.ballisticops.vehicle;

import com.ballisticops.item.MissileItem;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.network.TruckDataPayload;
import com.ballisticops.registry.ModDamage;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.registry.ModItems;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.List;

/**
 * Transporter-erector-launcher (after the MAZ-543 "Scud" launcher and the MZKT-79221 of the Topol-M):
 * an 8-wheel truck that carries one missile. Drive it (W/S throttle, A/D steering, sneak to get out),
 * park, then from its control panel (sneak + right-click) deploy the stabilizer legs, raise the missile
 * vertical with the hydraulic erector, and fire. Afterwards lower the erector and drive away.
 *
 * Solid-fuel missiles come ready to fire (no fuel tank needed). The Mobile ICBM is cold-launched.
 */
public class LauncherTruckEntity extends Entity {
    public static final int STOWED = 0;
    public static final int DEPLOYING = 1;
    public static final int RAISING = 2;
    public static final int READY = 3;
    public static final int COUNTDOWN = 4;
    public static final int LOWERING = 5;
    public static final int RETRACTING = 6;

    public static final int LEG_TICKS = 30;
    public static final int ERECT_TICKS = 110;
    public static final int COUNTDOWN_TICKS = 70;
    /** Pivot of the erector, truck-local (x right, y up, z forward), in blocks. */
    public static final Vec3d PIVOT = new Vec3d(0.0, 1.75, -4.1);
    /** How far above the rail the missile's axis sits. */
    public static final double RAIL_GAP = 0.75;

    private static final TrackedData<Integer> STATE = DataTracker.registerData(LauncherTruckEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> LOADED = DataTracker.registerData(LauncherTruckEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> ERECT = DataTracker.registerData(LauncherTruckEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> LEGS = DataTracker.registerData(LauncherTruckEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> WHEEL_SPIN = DataTracker.registerData(LauncherTruckEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private double speed;
    private int timer;
    private BlockPos target;
    private float wheelSpin;
    // client-side smoothing for the renderer
    public float lastErect;
    public float lastLegs;
    public float lastWheel;

    public LauncherTruckEntity(EntityType<? extends LauncherTruckEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(STATE, STOWED);
        builder.add(LOADED, -1);
        builder.add(ERECT, 0.0f);
        builder.add(LEGS, 0.0f);
        builder.add(WHEEL_SPIN, 0.0f);
    }

    public int state() {
        return this.dataTracker.get(STATE);
    }

    public MissileTier loaded() {
        return MissileTier.byIndex(this.dataTracker.get(LOADED));
    }

    /** 0 = erector down, 1 = missile vertical. */
    public float erect() {
        return this.dataTracker.get(ERECT);
    }

    public float legs() {
        return this.dataTracker.get(LEGS);
    }

    public float wheelSpin() {
        return this.dataTracker.get(WHEEL_SPIN);
    }

    public BlockPos target() {
        return target;
    }

    /** Which missiles fit on the erector (everything but the silo-only MK3). */
    public static boolean canCarry(MissileTier tier) {
        return tier != null && tier != MissileTier.TITAN && tier.segments <= 7;
    }

    // ------------------------------------------------------------------ interaction

    @Override
    public boolean canHit() {
        return !this.isRemoved();
    }

    @Override
    public boolean isCollidable(Entity other) {
        return true;
    }

    @Override
    public float getStepHeight() {
        return 1.05f;
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (!(this.getEntityWorld() instanceof ServerWorld world)) return ActionResult.SUCCESS;
        ItemStack stack = player.getStackInHand(hand);
        if (stack.getItem() instanceof MissileItem mi) {
            if (loaded() != null) {
                Fx.actionBar(player, Text.literal("The launcher already carries a missile").formatted(Formatting.RED));
            } else if (!canCarry(mi.tier)) {
                Fx.actionBar(player, Text.literal("The " + mi.tier.displayName + " is too big for the truck (silo only)").formatted(Formatting.RED));
            } else if (state() != STOWED) {
                Fx.actionBar(player, Text.literal("Lower the erector first").formatted(Formatting.RED));
            } else {
                this.dataTracker.set(LOADED, mi.tier.ordinal());
                stack.decrementUnlessCreative(1, player);
                Fx.soundAround(world, getTruckPos(), ModSounds.MISSILE_LOAD, 32, 1.0f, 0.9f);
                Fx.soundAround(world, getTruckPos(), ModSounds.HYDRAULICS, 32, 0.6f, 1.2f);
                Fx.actionBar(player, Text.literal(mi.tier.displayName + " loaded. Sneak + right-click the truck for the launch panel.")
                        .formatted(Formatting.GREEN));
            }
            return ActionResult.SUCCESS;
        }
        if (player.isSneaking()) {
            if (player instanceof ServerPlayerEntity sp) sendPanel(sp, true);
            return ActionResult.SUCCESS;
        }
        if (state() != STOWED) {
            Fx.actionBar(player, Text.literal("Lower the erector and retract the legs before driving").formatted(Formatting.YELLOW));
            return ActionResult.SUCCESS;
        }
        if (!this.hasPassengers() && player.startRiding(this)) {
            Fx.actionBar(player, Text.literal("W/S: throttle  A/D: steer  Sneak: get out").formatted(Formatting.GRAY));
        }
        return ActionResult.SUCCESS;
    }

    public void sendPanel(ServerPlayerEntity player, boolean open) {
        MissileTier t = loaded();
        BlockPos tg = target;
        ServerPlayNetworking.send(player, new TruckDataPayload(this.getId(), open, state(), t == null ? -1 : t.ordinal(),
                tg != null, tg == null ? BlockPos.ORIGIN : tg, MathHelper.floor(getX()), MathHelper.floor(getZ())));
    }

    /** Actions from the launch panel. */
    public void handle(ServerPlayerEntity player, int action, int x, int z) {
        if (!(this.getEntityWorld() instanceof ServerWorld world)) return;
        if (player.squaredDistanceTo(this) > 16 * 16) return;
        MissileTier t = loaded();
        switch (action) {
            case 0 -> {
                int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                target = new BlockPos(x, y, z);
                Fx.actionBar(player, Text.literal("Target set: " + x + " " + y + " " + z).formatted(Formatting.GREEN));
            }
            case 1 -> {
                if (state() != STOWED) break;
                if (this.hasPassengers()) {
                    Fx.actionBar(player, Text.literal("Everybody out of the truck first").formatted(Formatting.RED));
                    break;
                }
                if (Math.abs(speed) > 0.02) break;
                setState(DEPLOYING);
                Fx.soundAround(world, getTruckPos(), ModSounds.HYDRAULICS, 64, 1.0f, 0.9f);
            }
            case 2 -> {
                if (state() == READY || state() == RAISING) {
                    setState(LOWERING);
                    Fx.soundAround(world, getTruckPos(), ModSounds.HYDRAULICS, 64, 1.0f, 0.85f);
                } else if (state() == COUNTDOWN) {
                    setState(READY);
                    Fx.actionBar(player, Text.literal("Launch aborted").formatted(Formatting.GOLD));
                }
            }
            case 3 -> {
                if (t == null) {
                    Fx.actionBar(player, Text.literal("No missile on the launcher").formatted(Formatting.RED));
                } else if (target == null) {
                    Fx.actionBar(player, Text.literal("Set a target first").formatted(Formatting.RED));
                } else if (state() != READY) {
                    Fx.actionBar(player, Text.literal("Raise the missile first (DEPLOY)").formatted(Formatting.RED));
                } else if (Math.hypot(target.getX() - getX(), target.getZ() - getZ()) > t.range) {
                    Fx.actionBar(player, Text.literal("Target out of range (" + t.range + " blocks max)").formatted(Formatting.RED));
                } else {
                    setState(COUNTDOWN);
                    Fx.soundAround(world, getTruckPos(), ModSounds.PAD_RELAY, 48, 0.9f, 1.0f);
                }
            }
            case 4 -> {
                if (t != null && state() == STOWED) {
                    this.dataTracker.set(LOADED, -1);
                    dropItem(world, new ItemStack(ModItems.missileFor(t)));
                }
            }
            default -> {
            }
        }
        sendPanel(player, false);
    }

    private void setState(int s) {
        this.dataTracker.set(STATE, s);
        timer = 0;
    }

    private Vec3d getTruckPos() {
        return new Vec3d(getX(), getY() + 1.5, getZ());
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (this.isRemoved()) return false;
        // Pick it up: sneak + hit it.
        if (source.getAttacker() instanceof PlayerEntity p && p.isSneaking() && state() == STOWED) {
            MissileTier t = loaded();
            if (t != null) dropItem(world, new ItemStack(ModItems.missileFor(t)));
            dropItem(world, new ItemStack(ModItems.LAUNCHER_TRUCK));
            this.discard();
            return true;
        }
        // A missile strike close by wrecks it.
        if (source.getAttacker() == null && amount >= 60.0f) {
            Vec3d c = getTruckPos();
            Fx.particles(world, ParticleTypes.EXPLOSION, c.x, c.y, c.z, 6, 1.5, 1.0, 1.5, 0.0, 256, true);
            Fx.particles(world, ModParticles.SMOKE_DARK, c.x, c.y, c.z, 30, 1.5, 1.0, 1.5, 0.05, 512, true);
            Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y, c.z, 30, 1.2, 0.8, 1.2, 0.05, 256, true);
            Fx.soundAround(world, c, ModSounds.STAGE_CRASH, 200, 1.0f, 0.7f);
            this.discard();
            return true;
        }
        return false;
    }

    private void dropItem(ServerWorld world, ItemStack stack) {
        ItemEntity item = new ItemEntity(world, getX(), getY() + 1.5, getZ(), stack);
        world.spawnEntity(item);
    }

    // ------------------------------------------------------------------ passengers

    @Override
    public Vec3d getPassengerAttachmentPos(Entity passenger, net.minecraft.entity.EntityDimensions dimensions, float scaleFactor) {
        // driver's seat, left side of the cab (+x = left), turned with the truck
        return new Vec3d(0.55, 1.45, 3.4).rotateY(-this.getYaw() * MathHelper.RADIANS_PER_DEGREE);
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        // Step out next to the driver's door, on the ground.
        Vec3d side = toWorld(new Vec3d(-2.3, 0.0, 3.4));
        int y = this.getEntityWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(side.x), MathHelper.floor(side.z));
        return new Vec3d(side.x, Math.max(y, getY()), side.z);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        // The server drives the truck from the driver's key presses (see tick), so nobody "controls" it client side.
        return null;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        lastErect = erect();
        lastLegs = legs();
        lastWheel = wheelSpin();
        super.tick();
        if (!(this.getEntityWorld() instanceof ServerWorld world)) return;
        timer++;
        drive(world);
        int s = state();
        switch (s) {
            case DEPLOYING -> {
                this.dataTracker.set(LEGS, Math.min(1.0f, timer / (float) LEG_TICKS));
                if (timer >= LEG_TICKS) {
                    Fx.soundAround(world, getTruckPos(), ModSounds.HATCH_OPEN, 48, 0.8f, 0.7f);
                    setState(loaded() != null ? RAISING : READY);
                    if (loaded() != null) Fx.soundAround(world, getTruckPos(), ModSounds.HYDRAULICS, 64, 1.0f, 0.8f);
                }
            }
            case RAISING -> {
                float e = Math.min(1.0f, timer / (float) ERECT_TICKS);
                this.dataTracker.set(ERECT, ease(e));
                if (timer % 40 == 0 && timer < ERECT_TICKS) Fx.soundAround(world, getTruckPos(), ModSounds.HYDRAULICS, 64, 0.7f, 0.8f);
                if (timer >= ERECT_TICKS) {
                    setState(READY);
                    Fx.soundAround(world, getTruckPos(), ModSounds.HATCH_OPEN, 48, 0.9f, 0.6f);
                }
            }
            case COUNTDOWN -> {
                if (timer == 30) Fx.soundAround(world, getTruckPos(), ModSounds.VAPOR_VENT, 64, 0.8f, 1.1f);
                if (timer % 20 == 0) {
                    Text text = Text.literal("T-" + Math.max(0, (COUNTDOWN_TICKS - timer) / 20)).formatted(Formatting.GRAY);
                    for (ServerPlayerEntity p : world.getPlayers()) {
                        if (p.squaredDistanceTo(this) < 32 * 32) Fx.actionBar(p, text);
                    }
                }
                if (timer >= COUNTDOWN_TICKS) launch(world);
            }
            case LOWERING -> {
                float e = 1.0f - Math.min(1.0f, timer / (float) (ERECT_TICKS * 0.8f));
                this.dataTracker.set(ERECT, ease(e));
                if (timer % 40 == 0) Fx.soundAround(world, getTruckPos(), ModSounds.HYDRAULICS, 64, 0.7f, 0.9f);
                if (e <= 0.0f) {
                    setState(RETRACTING);
                    Fx.soundAround(world, getTruckPos(), ModSounds.HYDRAULICS, 64, 0.8f, 1.0f);
                }
            }
            case RETRACTING -> {
                this.dataTracker.set(LEGS, Math.max(0.0f, 1.0f - timer / (float) LEG_TICKS));
                if (timer >= LEG_TICKS) setState(STOWED);
            }
            default -> {
            }
        }
        // A READY launcher with nothing on it folds back up by itself.
        if (s == READY && loaded() == null && erect() > 0.0f) setState(LOWERING);
        if (s == READY && loaded() == null && erect() <= 0.0f) setState(RETRACTING);
    }

    private static float ease(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    /** W/S throttle, A/D steering, read from the driver's key presses on the server. */
    private void drive(ServerWorld world) {
        double fwd = 0;
        double steer = 0;
        Entity driver = this.getFirstPassenger();
        if (driver instanceof ServerPlayerEntity sp && state() == STOWED) {
            PlayerInput in = sp.getPlayerInput();
            if (in.forward()) fwd += 1;
            if (in.backward()) fwd -= 1;
            if (in.left()) steer -= 1;
            if (in.right()) steer += 1;
        }
        boolean wet = world.getFluidState(this.getBlockPos()).isIn(FluidTags.WATER);
        double max = wet ? 0.08 : 0.34;
        speed += fwd * (fwd * speed < 0 ? 0.03 : 0.012);
        speed *= fwd == 0 ? 0.92 : 0.985;
        speed = MathHelper.clamp(speed, -0.12, max);
        if (Math.abs(speed) < 0.002) speed = 0;
        if (Math.abs(steer) > 0 && Math.abs(speed) > 0.01) {
            float rate = (float) (2.6 * Math.min(1.0, Math.abs(speed) / 0.12) * Math.signum(speed));
            this.setYaw(this.getYaw() + (float) steer * rate);
        }
        double yaw = Math.toRadians(this.getYaw());
        double dx = -Math.sin(yaw) * speed;
        double dz = Math.cos(yaw) * speed;
        Vec3d v = getVelocity();
        double vy = this.isOnGround() ? -0.04 : Math.max(-1.5, v.y - 0.08);
        Vec3d motion = new Vec3d(dx, vy, dz);
        this.move(MovementType.SELF, motion);
        this.setVelocity(new Vec3d(dx, this.isOnGround() ? 0.0 : vy, dz));
        if (this.horizontalCollision) speed *= 0.3;
        wheelSpin = (float) ((wheelSpin + speed * 90.0) % 360.0);
        this.dataTracker.set(WHEEL_SPIN, wheelSpin);
        if (Math.abs(speed) > 0.05 && this.age % 4 == 0 && !wet) {
            Vec3d back = new Vec3d(getX() + Math.sin(yaw) * 3.5, getY() + 0.3, getZ() - Math.cos(yaw) * 3.5);
            Fx.particles(world, ModParticles.DUST_CLOUD, back.x, back.y, back.z, 1, 0.6, 0.1, 0.6, 0.02, 96, false);
        }
        if (driver != null && this.age % 30 == 0 && Math.abs(speed) > 0.02) {
            Fx.soundAround(world, getTruckPos(), ModSounds.ENGINE_SPOOL, 48, 0.25f, 0.55f + (float) Math.abs(speed));
        }
    }

    /** Where the tail of the missile sits on the erector, in world coordinates, for an erector at {@code e} (0..1). */
    public Vec3d missileTail(float e) {
        double ang = Math.toRadians(90.0 * e);
        // rail direction (truck local): forward when down, up when raised; the missile sits on the "outer" side
        Vec3d along = new Vec3d(0, Math.sin(ang), Math.cos(ang));
        Vec3d outer = new Vec3d(0, Math.cos(ang), -Math.sin(ang));
        Vec3d local = PIVOT.add(outer.multiply(RAIL_GAP)).add(along.multiply(0.3));
        return toWorld(local);
    }

    public Vec3d toWorld(Vec3d local) {
        double yaw = Math.toRadians(this.getYaw());
        double c = Math.cos(yaw);
        double s = Math.sin(yaw);
        // local x = right, z = forward; forward in world = (-sin, cos)
        double wx = local.x * -c + local.z * -s;
        double wz = local.x * -s + local.z * c;
        return new Vec3d(getX() + wx, getY() + local.y, getZ() + wz);
    }

    private void launch(ServerWorld world) {
        MissileTier t = loaded();
        if (t == null || target == null) {
            setState(READY);
            return;
        }
        Vec3d tail = missileTail(1.0f);
        MissileEntity missile = new MissileEntity(ModEntities.typeOf(t), world);
        missile.prepare(tail, target, List.of(), null);
        world.spawnEntity(missile);
        this.dataTracker.set(LOADED, -1);
        setState(READY);
        Random r = world.getRandom();
        if (!t.coldLaunch()) {
            // Stage 1: the booster kicks it off the rail; the main motor lights in the air after the pitch-over.
            Fx.soundAround(world, tail, ModSounds.BOOSTER_KICK, 380, 1.0f, t.big() ? 1.0f : 1.12f);
            for (int i = 0; i < 30; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double sp = 0.3 + r.nextDouble() * 0.7;
                Fx.particles(world, ModParticles.FLAME_BIG, tail.x, tail.y - 0.5, tail.z, 0, Math.cos(a) * sp, 0.05 + r.nextDouble() * 0.2,
                        Math.sin(a) * sp, 1.0, 320, true);
            }
            for (int i = 0; i < 40; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double sp = 0.4 + r.nextDouble() * 0.6;
                Fx.particles(world, ModParticles.DUST_CLOUD, tail.x, getY() + 0.2, tail.z, 0, Math.cos(a) * sp, 0.04, Math.sin(a) * sp, 1.0, 320, true);
            }
            Fx.shakeAround(world, tail, 64, 0.55f, 30);
            DamageSource src = world.getDamageSources().create(ModDamage.STEAM);
            for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new Box(BlockPos.ofFloored(tail)).expand(4.0, 3.0, 4.0), LivingEntity::isAlive)) {
                e.damage(world, src, 6.0f);
                e.setOnFireFor(3.0f);
            }
        }
    }

    // ------------------------------------------------------------------ save / load

    @Override
    protected void readCustomData(ReadView view) {
        this.dataTracker.set(LOADED, view.getInt("Loaded", -1));
        int s = view.getInt("State", STOWED);
        // A launcher saved mid-sequence comes back folded and safe.
        boolean up = s == READY || s == COUNTDOWN || s == RAISING;
        this.dataTracker.set(STATE, up ? READY : STOWED);
        this.dataTracker.set(ERECT, up ? 1.0f : 0.0f);
        this.dataTracker.set(LEGS, up ? 1.0f : 0.0f);
        if (view.getInt("HasTarget", 0) == 1) {
            target = new BlockPos(view.getInt("TargetX", 0), view.getInt("TargetY", 0), view.getInt("TargetZ", 0));
        }
    }

    @Override
    protected void writeCustomData(WriteView view) {
        MissileTier t = loaded();
        view.putInt("Loaded", t == null ? -1 : t.ordinal());
        view.putInt("State", state());
        if (target != null) {
            view.putInt("HasTarget", 1);
            view.putInt("TargetX", target.getX());
            view.putInt("TargetY", target.getY());
            view.putInt("TargetZ", target.getZ());
        }
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 512.0 * 512.0;
    }
}
