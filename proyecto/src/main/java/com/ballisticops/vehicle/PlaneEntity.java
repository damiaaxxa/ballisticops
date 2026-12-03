package com.ballisticops.vehicle;

import com.ballisticops.ServerConfig;
import com.ballisticops.item.BombItem;
import com.ballisticops.missile.BombEntity;
import com.ballisticops.missile.BombType;
import com.ballisticops.missile.ImpactManager;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.registry.ModItems;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.PositionInterpolator;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * A pilotable WWII-style bomber (0.5).
 *
 * The pilot's own client flies the plane (like a boat), so the controls answer at once even on a laggy server:
 * the plane turns toward where the pilot looks (mouse aim), W/S set the throttle, A/D add rudder, Ctrl opens the
 * dive brakes / flaps, Space drops bombs (hold for a salvo), Shift bails out. The client sends its throttle,
 * roll and speed to the server, which shares them with the other players and handles bombs, damage and crashes.
 *
 * Bombs are not missiles: radars and interceptors never see them. Only the flak gun can stop a bomber.
 */
public class PlaneEntity extends Entity implements GeoEntity {
    public static final int F_AIRBORNE = 1;
    public static final int F_GEAR_UP = 2;
    public static final int F_DOORS = 4;
    public static final int F_BRAKES = 8;
    public static final int F_BURNING = 16;
    public static final int F_YOKE = 32;
    public static final int F_DEAD = 64;
    /** 0.6 fighters: the guns are firing (set by the server, every client draws tracers and plays the guns). */
    public static final int F_GUNS = 128;
    /** Pilot holds the trigger (control packet only). */
    public static final int F_TRIGGER = 256;
    /** Guns overheated, cooling down. */
    public static final int F_JAMMED = 512;

    private static final float RAD = MathHelper.RADIANS_PER_DEGREE;

    private static final TrackedData<Float> THROTTLE = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ROLL = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> SPEED = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> HEALTH = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> FLAGS = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> BOMBS = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.STRING);
    /** 0.6: full 3D attitude (free flight: loops, rolls, inverted). */
    private static final TrackedData<Integer> AMMO = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> HEAT = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<org.joml.Quaternionfc> ATTITUDE = DataTracker.registerData(PlaneEntity.class, TrackedDataHandlerRegistry.QUATERNION_F);

    /** What the pilot does this tick (the mouse look and the movement keys). */
    public record PilotInput(float lookYaw, float lookPitch, boolean forward, boolean back, boolean left, boolean right,
                             boolean drop, boolean brake, boolean free, float stickPitch, float stickRoll, boolean fire) {
        /** Nobody at the controls: hold the heading. */
        public static PilotInput idle(float yaw, float pitch) {
            return new PilotInput(yaw, pitch, false, false, false, false, false, false, false, 0.0f, 0.0f, false);
        }
    }

    /** Client side behaviour (input, sounds, particles), installed by the client entry point. */
    public interface ClientHook {
        /** The local player's input when they fly this plane, otherwise null. */
        PilotInput input(PlaneEntity plane);

        void sendControl(PlaneEntity plane, int flags, float crashSpeed);

        void tick(PlaneEntity plane);
    }

    public static ClientHook CLIENT;

    public final PlaneType type;
    private final PositionInterpolator interpolator = new PositionInterpolator(this, 3);
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    // flight state, owned by whoever moves the plane (the pilot's client, or the server when nobody flies it)
    private double speed;
    private float throttle;
    private float roll;
    private float yawRate;
    private double sink;
    private boolean airborne;
    private boolean gearUp;
    private boolean brakes;
    private int airTicks;
    private int noGround;
    private boolean crashed;
    private boolean controlled;
    /** 0.6: attitude of the model (model frame -> world), and the one of the previous tick for smooth rendering. */
    private final Quaternionf orient = new Quaternionf();
    public final Quaternionf lastOrient = new Quaternionf();
    /** Velocity of the free flight model (world, blocks per tick). */
    private Vec3d vel = Vec3d.ZERO;
    private boolean freeFlight;
    // render helpers (client)
    public float lastRoll;
    public float pitchInput;
    public float rollInput;
    public float yawInput;
    public float propAngle;
    public float lastPropAngle;
    public float rpm;
    public float gearAnim;
    public float lastGearAnim;
    public float doorAnim;
    public float lastDoorAnim;
    public float yokeAnim;
    public float lastYokeAnim;
    public float brakeAnim;
    public float lastBrakeAnim;
    public Object clientData;
    // server
    private int dropTimer;
    private int doorsIdle;
    private int yokeTimer;
    private int deadTicks;
    private int smokeTimer;
    // guns
    private boolean fireInput;
    private boolean trigger;
    private float heat;
    private int gunTimer;
    private int volley;
    private int rearmTicks;
    private int noAmmoTimer;

    public PlaneEntity(EntityType<? extends PlaneEntity> entityType, World world, PlaneType type) {
        super(entityType, world);
        this.type = type;
        this.dataTracker.set(HEALTH, type.health);
        this.dataTracker.set(AMMO, type.ammo);
        this.setNoGravity(true);
        this.setPitch(-type.groundPitch);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(THROTTLE, 0.0f);
        builder.add(ROLL, 0.0f);
        builder.add(SPEED, 0.0f);
        builder.add(HEALTH, 100.0f);
        builder.add(FLAGS, 0);
        builder.add(BOMBS, "");
        builder.add(ATTITUDE, new Quaternionf());
        builder.add(AMMO, 0);
        builder.add(HEAT, 0.0f);
    }

    // ------------------------------------------------------------------ getters

    public boolean flag(int f) {
        return (this.dataTracker.get(FLAGS) & f) != 0;
    }

    private void setPlaneFlag(int f, boolean on) {
        int v = this.dataTracker.get(FLAGS);
        int n = on ? v | f : v & ~f;
        if (n != v) this.dataTracker.set(FLAGS, n);
    }

    public float health() {
        return this.dataTracker.get(HEALTH);
    }

    public float throttle() {
        return throttle;
    }

    public double speed() {
        return speed;
    }

    public float roll() {
        return roll;
    }

    public float roll(float tickDelta) {
        return MathHelper.lerp(tickDelta, lastRoll, roll);
    }

    public boolean airborne() {
        return airborne;
    }

    public boolean gearUp() {
        return gearUp;
    }

    public boolean brakes() {
        return brakes;
    }

    public boolean dead() {
        return flag(F_DEAD) || health() <= 0.0f;
    }

    public int ammo() {
        return this.dataTracker.get(AMMO);
    }

    /** Gun barrel heat, 0..1 (1 = jammed). */
    public float heat() {
        return this.dataTracker.get(HEAT) / 100.0f;
    }

    /** World position of a gun muzzle. */
    public Vec3d muzzle(int i) {
        return toWorld(type.guns[i]);
    }

    /** The point ahead where the guns converge (the gunsight). */
    public Vec3d gunAim() {
        return toWorld(new Vec3d(0.0, type.axisY, -Bullets.convergence()));
    }

    public boolean engineRunning() {
        return !dead() && throttle > 0.01f;
    }

    // ------------------------------------------------------------------ bombs

    public List<BombType> bombs() {
        String s = this.dataTracker.get(BOMBS);
        List<BombType> out = new ArrayList<>();
        if (s.isEmpty()) return out;
        for (String part : s.split(",")) {
            try {
                out.add(BombType.byIndex(Integer.parseInt(part.trim())));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private void setBombs(List<BombType> list) {
        StringBuilder sb = new StringBuilder();
        for (BombType b : list) {
            if (!sb.isEmpty()) sb.append(',');
            sb.append(b.ordinal());
        }
        this.dataTracker.set(BOMBS, sb.toString());
    }

    public int loadedKg() {
        int kg = 0;
        for (BombType b : bombs()) kg += b.kg;
        return kg;
    }

    /** Null if the bomb fits, otherwise why it does not. */
    public String cannotLoad(BombType bomb) {
        List<BombType> list = bombs();
        if (bomb.kg > type.capacityKg) return "The " + bomb.displayName + " is too heavy for the " + type.displayName;
        if (list.size() >= type.maxBombs) return "The bomb bay is full (" + type.maxBombs + " bombs)";
        if (loadedKg() + bomb.kg > type.capacityKg) return "Too heavy: " + loadedKg() + " + " + bomb.kg + " kg > " + type.capacityKg + " kg";
        return null;
    }

    // ------------------------------------------------------------------ interaction

    @Override
    public boolean canHit() {
        return !this.isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isCollidable(Entity other) {
        return !airborne && speed < 0.05;
    }

    @Override
    public boolean isFlyingVehicle() {
        return true;
    }

    @Override
    public float getStepHeight() {
        return 1.0f;
    }

    @Override
    public ItemStack getPickBlockStack() {
        return new ItemStack(ModItems.planeFor(type));
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (!(this.getEntityWorld() instanceof ServerWorld world)) return ActionResult.SUCCESS;
        ItemStack stack = player.getStackInHand(hand);
        if (stack.getItem() instanceof BombItem bi) {
            String why = cannotLoad(bi.bomb);
            if (why != null) {
                Fx.actionBar(player, Text.literal(why).formatted(Formatting.RED));
            } else {
                List<BombType> list = bombs();
                list.add(bi.bomb);
                setBombs(list);
                stack.decrementUnlessCreative(1, player);
                Fx.soundAround(world, getEntityPos().add(0, 1, 0), ModSounds.MISSILE_LOAD, 24, 0.8f, 1.2f);
                Fx.actionBar(player, Text.literal(bi.bomb.displayName + " loaded (" + loadedKg() + "/" + type.capacityKg + " kg, "
                        + list.size() + "/" + type.maxBombs + " bombs)").formatted(Formatting.GREEN));
            }
            return ActionResult.SUCCESS;
        }
        if (player.isSneaking() && stack.isEmpty()) {
            List<BombType> list = bombs();
            if (!list.isEmpty() && !airborne) {
                BombType b = list.remove(list.size() - 1);
                setBombs(list);
                ItemEntity item = new ItemEntity(world, player.getX(), player.getY() + 0.5, player.getZ(), new ItemStack(ModItems.bombFor(b)));
                world.spawnEntity(item);
                Fx.actionBar(player, Text.literal(b.displayName + " unloaded").formatted(Formatting.YELLOW));
            }
            return ActionResult.SUCCESS;
        }
        if (dead()) return ActionResult.SUCCESS;
        if (canAddPassenger(player) && player.startRiding(this)) {
            boolean pilot = getFirstPassenger() == player;
            String help = type.fighter()
                    ? "Mouse: stick (V: mouse aim)  Click: guns  W/S: throttle  A/D: rudder  Ctrl: flaps" + (type.maxBombs > 0 ? "  Space: bombs" : "")
                    + "  C: look  Shift: bail out"
                    : "Mouse: stick (V: mouse aim)  W/S: throttle  A/D: rudder  Ctrl: brakes  Space: bombs  C: look  Shift: bail out";
            Fx.actionBar(player, Text.literal(pilot ? help : "You're aboard as crew. Shift: get out").formatted(Formatting.GRAY));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (this.isRemoved()) return false;
        if (source.getAttacker() instanceof PlayerEntity p && p.isSneaking() && !airborne && !hasPassengers() && speed < 0.05) {
            for (BombType b : bombs()) dropItem(world, new ItemStack(ModItems.bombFor(b)));
            dropItem(world, new ItemStack(ModItems.planeFor(type)));
            this.discard();
            return true;
        }
        if (source.getAttacker() instanceof PlayerEntity && source.getSource() == source.getAttacker()) amount *= 0.25f;
        hurt(world, amount);
        return true;
    }

    /** Flak, explosions and crashes land here. */
    public void hurt(ServerWorld world, float amount) {
        hurt(world, amount, true);
    }

    /** @param loud false for bullets (they make their own small hit sounds) */
    public void hurt(ServerWorld world, float amount, boolean loud) {
        if (isRemoved() || amount <= 0.0f || flag(F_DEAD)) return;
        float h = Math.max(0.0f, health() - amount);
        this.dataTracker.set(HEALTH, h);
        Vec3d c = getEntityPos().add(0, type.axisY, 0);
        if (loud) {
            Fx.soundAround(world, c, ModSounds.DEBRIS, 64, 0.6f, 1.3f);
            Fx.particles(world, ModParticles.SPARK, c.x, c.y, c.z, 8, 0.8, 0.4, 0.8, 0.2, 128, false);
        }
        if (h <= 0.0f) {
            setPlaneFlag(F_DEAD, true);
            setPlaneFlag(F_BURNING, true);
            Fx.soundAround(world, c, ModSounds.ENGINE_FAIL, 160, 1.0f, 0.7f);
            if (!airborne) crash(world, 0.0);
        } else if (h < type.health * 0.2f) {
            setPlaneFlag(F_BURNING, true);
        }
    }

    private void dropItem(ServerWorld world, ItemStack stack) {
        world.spawnEntity(new ItemEntity(world, getX(), getY() + 1.0, getZ(), stack));
    }

    // ------------------------------------------------------------------ passengers

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengerList().size() < type.seats.length;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof PlayerEntity p ? p : null;
    }

    /** A point of the model frame (blocks: x right, y up, z to the tail) to world coordinates. */
    public Vec3d toWorld(Vec3d local, float yaw, float pitch, float rollDeg) {
        Quaternionf q = eulerQuat(yaw, pitch, rollDeg);
        return toWorld(local, q);
    }

    public Vec3d toWorld(Vec3d local) {
        return toWorld(local, orient);
    }

    private Vec3d toWorld(Vec3d local, Quaternionf q) {
        Vector3f v = new Vector3f((float) local.x, (float) local.y - type.axisY, (float) local.z);
        q.transform(v);
        v.add(0.0f, type.axisY, 0.0f);
        return getEntityPos().add(v.x, v.y, v.z);
    }

    /** Attitude from heading, pitch (positive = nose down) and bank (positive = right wing down). */
    public static Quaternionf eulerQuat(float yaw, float pitch, float rollDeg) {
        return new Quaternionf().rotateY((180.0f - yaw) * RAD).rotateX(-pitch * RAD).rotateZ(-rollDeg * RAD);
    }

    public Quaternionf orientation() {
        return orient;
    }

    /** Smoothed attitude for rendering. */
    public Quaternionf orientation(float tickDelta) {
        return new Quaternionf(lastOrient).slerp(orient, tickDelta);
    }

    public boolean freeFlight() {
        return freeFlight;
    }

    /** Nose direction. */
    public Vec3d forward() {
        Vector3f f = orient.transform(new Vector3f(0.0f, 0.0f, -1.0f));
        return new Vec3d(f.x, f.y, f.z);
    }

    public Vec3d upVector() {
        Vector3f u = orient.transform(new Vector3f(0.0f, 1.0f, 0.0f));
        return new Vec3d(u.x, u.y, u.z);
    }

    private void orientFromEuler() {
        orient.set(eulerQuat(getYaw(), getPitch(), roll));
    }

    /** Entity yaw / pitch / roll from the 3D attitude (vanilla systems and the simple flight model use them). */
    private void eulerFromOrient() {
        Vec3d f = forward();
        float yaw = (float) (MathHelper.atan2(-f.x, f.z) * MathHelper.DEGREES_PER_RADIAN);
        float pitch = (float) (-Math.asin(MathHelper.clamp(f.y, -1.0, 1.0)) * MathHelper.DEGREES_PER_RADIAN);
        setYaw(getYaw() + MathHelper.wrapDegrees(yaw - getYaw()));
        setPitch(pitch);
        Quaternionf residual = eulerQuat(getYaw(), pitch, 0.0f).conjugate().mul(orient);
        Vector3f u = residual.transform(new Vector3f(0.0f, 1.0f, 0.0f));
        roll = (float) (MathHelper.atan2(u.x, u.y) * MathHelper.DEGREES_PER_RADIAN);
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, Entity.PositionUpdater updater) {
        int idx = this.getPassengerList().indexOf(passenger);
        if (idx < 0) return;
        Vec3d eye = toWorld(type.seats[Math.min(idx, type.seats.length - 1)]);
        updater.accept(passenger, eye.x, eye.y - passenger.getStandingEyeHeight(), eye.z);
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        if (airborne) {
            Vec3d out = toWorld(new Vec3d(0.0, -1.5, type.seats[0].z), getYaw(), 0.0f, 0.0f);
            return new Vec3d(out.x, out.y - 1.0, out.z);
        }
        Vec3d side = toWorld(new Vec3d(-(type.width * 0.5 + 1.0), 0.0, type.seats[0].z), getYaw(), 0.0f, 0.0f);
        int y = this.getEntityWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(side.x), MathHelper.floor(side.z));
        return new Vec3d(side.x, Math.max(y, getY()), side.z);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!this.getEntityWorld().isClient() && airborne && !isRemoved() && passenger instanceof LivingEntity le) {
            // Bail out: everybody on board has a parachute.
            le.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 45, 0, false, false, true));
            if (le instanceof PlayerEntity p) Fx.actionBar(p, Text.literal("Bailed out! Parachute open").formatted(Formatting.GOLD));
        }
    }

    @Override
    protected void fall(double heightDifference, boolean onGround, BlockState state, BlockPos landedPosition) {
        // Landing is handled by the flight model; never fall damage for the crew.
        this.onLanding();
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public PositionInterpolator getInterpolator() {
        return interpolator;
    }

    @Override
    public void tick() {
        lastRoll = roll;
        lastOrient.set(orient);
        lastPropAngle = propAngle;
        lastGearAnim = gearAnim;
        lastDoorAnim = doorAnim;
        lastYokeAnim = yokeAnim;
        lastBrakeAnim = brakeAnim;
        super.tick();
        interpolator.tick();
        World w = this.getEntityWorld();
        boolean mine = this.isLogicalSideForUpdatingMovement();
        if (mine && !crashed) {
            if (w.isClient()) {
                if (!controlled) takeStateFromTracker();
                controlled = true;
                PilotInput in = CLIENT != null ? CLIENT.input(this) : null;
                if (in == null) in = PilotInput.idle(getYaw(), getPitch());
                fly(in, true);
                if (CLIENT != null && !crashed) CLIENT.sendControl(this, flagsForPacket(), 0.0f);
            } else {
                fly(autopilot(), getControllingPassenger() != null);
                publish();
            }
        } else if (w.isClient()) {
            controlled = false;
            takeStateFromTracker();
            this.setVelocity(Vec3d.ZERO);
        }
        if (w instanceof ServerWorld sw) {
            serverTick(sw);
        } else if (CLIENT != null) {
            CLIENT.tick(this);
        }
    }

    /** Remote players (and a pilot who just got in) see the plane as the server shares it. */
    private void takeStateFromTracker() {
        Quaternionf q = new Quaternionf(this.dataTracker.get(ATTITUDE));
        if (q.lengthSquared() > 0.5f) orient.slerp(q, 0.5f).normalize();
        throttle = this.dataTracker.get(THROTTLE);
        float r = this.dataTracker.get(ROLL);
        roll += (r - roll) * 0.5f;
        speed = this.dataTracker.get(SPEED);
        int f = this.dataTracker.get(FLAGS);
        airborne = (f & F_AIRBORNE) != 0;
        gearUp = (f & F_GEAR_UP) != 0;
        brakes = (f & F_BRAKES) != 0;
    }

    private int flagsForPacket() {
        return (airborne ? F_AIRBORNE : 0) | (gearUp ? F_GEAR_UP : 0) | (brakes ? F_BRAKES : 0)
                | (fireInput && type.fighter() ? F_TRIGGER : 0);
    }

    /** What the plane does with nobody at the controls: holds its heading while the nose slowly drops. */
    private PilotInput autopilot() {
        return PilotInput.idle(getYaw(), getPitch() + (airborne ? 4.0f : 0.0f));
    }

    private void publish() {
        this.dataTracker.set(THROTTLE, throttle);
        this.dataTracker.set(ROLL, roll);
        this.dataTracker.set(SPEED, (float) speed);
        this.dataTracker.set(ATTITUDE, new Quaternionf(orient));
        setPlaneFlag(F_AIRBORNE, airborne);
        setPlaneFlag(F_GEAR_UP, gearUp);
        setPlaneFlag(F_BRAKES, brakes);
    }

    /** The control packet of the pilot's client. */
    public void applyControl(ServerPlayerEntity sender, float thr, float rl, float spd, int flags, float crashSpeed, Quaternionf q) {
        if (getControllingPassenger() != sender || isRemoved()) return;
        if (q.isFinite() && q.lengthSquared() > 0.5f) orient.set(q).normalize();
        throttle = MathHelper.clamp(thr, 0.0f, 1.0f);
        roll = MathHelper.clamp(rl, -120.0f, 120.0f);
        speed = MathHelper.clamp(spd, 0.0f, 4.0f);
        airborne = (flags & F_AIRBORNE) != 0;
        gearUp = (flags & F_GEAR_UP) != 0;
        brakes = (flags & F_BRAKES) != 0;
        trigger = (flags & F_TRIGGER) != 0;
        publish();
        if (crashSpeed > 0.0f && this.getEntityWorld() instanceof ServerWorld world) crash(world, crashSpeed);
    }

    // ------------------------------------------------------------------ flight model

    private void fly(PilotInput in, boolean piloted) {
        boolean dead = dead();
        fireInput = in.fire();
        if (in.forward()) throttle = Math.min(1.0f, throttle + 0.02f);
        if (in.back()) throttle = Math.max(0.0f, throttle - 0.025f);
        if (dead || (!piloted && !airborne)) throttle = Math.max(0.0f, throttle - 0.05f);
        brakes = in.brake() || (!airborne && in.back() && throttle <= 0.0f) || (!piloted && !airborne);
        double thrust = dead ? 0.0 : throttle * type.accel * altitudeFactor();
        boolean free = in.free() && !dead;
        if (airborne && free) {
            if (!freeFlight) vel = forward().multiply(speed);
            freeFlight = true;
            flyFree(in, thrust);
        } else {
            if (freeFlight) eulerFromOrient();
            freeFlight = false;
            if (airborne) flyAir(in, thrust);
            else taxi(in, thrust);
            orientFromEuler();
            vel = this.getVelocity();
        }
    }

    /**
     * 0.6 free flight: the stick rotates the plane around its own axes (mouse up/down = pitch, mouse left/right =
     * roll, A/D = rudder), so it can loop, roll, fly inverted and turn hard the real way: bank, then pull.
     * The wings only hold the plane up while they are level and fast enough; the velocity follows the nose quicker
     * at speed; below stall speed the nose drops on its own.
     */
    private void flyFree(PilotInput in, double thrust) {
        airTicks++;
        double cruise = type.cruiseSpeed();
        double stall = type.stallSpeed;
        double s = vel.length();
        double lift = MathHelper.clamp((s - stall * 0.75) / (stall * 0.35), 0.0, 1.0);
        float auth = (float) MathHelper.clamp((s - stall * 0.55) / (cruise - stall * 0.55), 0.15, 1.0);
        float rudder = (in.right() ? 1.0f : 0.0f) - (in.left() ? 1.0f : 0.0f);
        float pr = MathHelper.clamp(in.stickPitch(), -1.0f, 1.0f) * type.pitchRate * 1.5f * auth;
        float rr = MathHelper.clamp(in.stickRoll(), -1.0f, 1.0f) * type.rollRate * auth;
        float yr = rudder * type.turnRate * 0.6f * auth;
        orient.rotateX(pr * RAD).rotateZ(-rr * RAD).rotateY(-yr * RAD);
        // weathervane: the nose drifts toward where the plane is really going (strongly when stalled)
        Vector3f f = orient.transform(new Vector3f(0.0f, 0.0f, -1.0f));
        if (s > 0.05) {
            Vector3f vd = new Vector3f((float) vel.x, (float) vel.y, (float) vel.z).normalize();
            float w = (float) (0.012 + (1.0 - lift) * 0.09);
            Quaternionf toVel = new Quaternionf().rotationTo(f, vd);
            orient.premul(new Quaternionf().slerp(toVel, w)).normalize();
            f = orient.transform(new Vector3f(0.0f, 0.0f, -1.0f));
        }
        Vector3f u = orient.transform(new Vector3f(0.0f, 1.0f, 0.0f));
        Vec3d fwd = new Vec3d(f.x, f.y, f.z);
        // gravity, and the lift of level wings at flying speed
        double g = 0.035;
        Vec3d v = vel.add(0.0, -g + g * lift * Math.max(0.0, u.y), 0.0);
        // engine and drag
        v = v.add(fwd.multiply(thrust));
        double sp = v.length();
        double drag = type.accel / (type.maxSpeed * type.maxSpeed);
        if (brakes) drag *= type.diveBrakes ? 3.4 : 2.2;
        sp = Math.max(0.0, sp - drag * sp * sp);
        // the velocity follows the nose (quicker when fast); pulling hard bleeds speed
        Vec3d vdir = v.lengthSquared() > 1.0E-6 ? v.normalize() : fwd;
        double k = Math.max(0.02, MathHelper.clamp(0.03 + 0.15 * sp / cruise, 0.03, 0.22) * lift);
        Vec3d nd = vdir.lerp(fwd, k).normalize();
        sp = Math.max(0.05, sp - (1.0 - vdir.dotProduct(fwd)) * 0.08 * sp);
        sp = Math.min(sp, type.maxSpeed * (type.diveBrakes ? 1.6 : 1.4));
        vel = nd.multiply(sp);
        speed = sp;
        pitchInput = MathHelper.clamp(-in.stickPitch(), -1.0f, 1.0f);
        rollInput = MathHelper.clamp(in.stickRoll(), -1.0f, 1.0f);
        yawInput = rudder;
        eulerFromOrient();
        this.setVelocity(vel);
        this.move(MovementType.SELF, vel);
        double agl = getY() - groundBelow();
        if (gearUp && agl < 10.0) gearUp = false;
        else if (!gearUp && agl > 14.0 && airTicks > 30) gearUp = true;
        if (this.horizontalCollision && sp > 0.3) {
            crashHere(sp);
            return;
        }
        if (this.verticalCollision && vel.y > 0.0) {
            crashHere(sp);
            return;
        }
        if (this.verticalCollision && vel.y <= 0.0) {
            double down = -vel.y;
            boolean upright = u.y > 0.9;
            boolean noseOk = f.y > -0.28 && f.y < 0.34;
            if (!gearUp && down < 0.55 && upright && noseOk && !dead()) {
                airborne = false;
                gearUp = false;
                sink = 0.0;
                freeFlight = false;
                eulerFromOrient();
                roll = 0.0f;
                setPitch(Math.min(getPitch(), 2.0f));
                orientFromEuler();
            } else {
                crashHere(Math.max(down, sp));
            }
            return;
        }
        if (this.isTouchingWater()) crashHere(sp);
    }

    /** Thin air above the clouds: the engines lose power, there is a ceiling around y = 480. */
    private double altitudeFactor() {
        return MathHelper.clamp((480.0 - getY()) / 120.0, 0.0, 1.0);
    }

    private void taxi(PilotInput in, double thrust) {
        double rolling = 0.002 + speed * 0.012;
        speed += thrust * 1.15 - rolling;
        if (brakes) speed -= 0.03;
        speed = MathHelper.clamp(speed, 0.0, type.takeoffSpeed * 1.35);
        float steer = (in.right() ? 1.0f : 0.0f) - (in.left() ? 1.0f : 0.0f);
        if (in.free()) steer = MathHelper.clamp(steer + in.stickRoll(), -1.0f, 1.0f);
        float rate = steer * 1.8f;
        if (!in.free() && (speed > 0.03 || throttle > 0.05f)) {
            // the nose follows the pilot's view, gently (tail wheel / nose wheel steering)
            float dy = MathHelper.wrapDegrees(in.lookYaw() - getYaw());
            float max = (float) (1.0 + 2.2 * Math.min(1.0, speed / 0.35));
            rate += MathHelper.clamp(dy * 0.12f, -max, max);
        }
        yawRate = rate;
        setYaw(getYaw() + rate);
        // A taildragger sits nose-up; at speed the tail lifts. Looking up at take-off speed rotates the nose up.
        float tailUp = type.taildragger() ? (float) MathHelper.clamp((speed - type.takeoffSpeed * 0.45) / (type.takeoffSpeed * 0.4), 0.0, 1.0) : 0.0f;
        float target = -type.groundPitch * (1.0f - tailUp * 0.85f);
        boolean pull = in.free() ? in.stickPitch() > 0.25f : in.lookPitch() < -4.0f;
        boolean rotate = speed >= type.takeoffSpeed && pull && !dead();
        if (rotate) target = -9.0f;
        setPitch(approach(getPitch(), target, rotate ? 1.2f : 1.5f));
        roll = approach(roll, 0.0f, 3.0f);
        pitchInput = rotate ? -1.0f : 0.0f;
        yawInput = MathHelper.clamp(rate / 2.0f, -1.0f, 1.0f);
        rollInput = 0.0f;
        double yawR = getYaw() * RAD;
        Vec3d motion = new Vec3d(-Math.sin(yawR) * speed, rotate ? 0.14 : -0.2, Math.cos(yawR) * speed);
        this.setVelocity(motion);
        this.move(MovementType.SELF, motion);
        if (rotate && !this.isOnGround()) {
            takeOff();
        } else if (!this.isOnGround()) {
            if (++noGround > 6 && speed > type.stallSpeed * 0.6) takeOff();
        } else {
            noGround = 0;
        }
        if (this.horizontalCollision) {
            if (speed > 0.4) crashHere(speed);
            else speed *= 0.2;
        }
        if (this.isTouchingWater() && speed > 0.3) crashHere(speed);
    }

    private void takeOff() {
        airborne = true;
        airTicks = 0;
        sink = 0.0;
        noGround = 0;
    }

    private void flyAir(PilotInput in, double thrust) {
        airTicks++;
        double cruise = type.cruiseSpeed();
        double low = type.stallSpeed * 0.6;
        float authority = (float) MathHelper.clamp((speed - low) / (cruise - low), 0.12, 1.0);
        boolean stalled = speed < type.stallSpeed;
        float maxDive = type == PlaneType.DIVE || type.fighter() ? 82.0f : 60.0f;
        // pitch: the nose follows the pilot's view
        float want = MathHelper.clamp(in.lookPitch(), -40.0f, maxDive);
        float dp = want - getPitch();
        float pRate = MathHelper.clamp(dp * 0.16f, -type.pitchRate, type.pitchRate) * authority;
        if (stalled) pRate += (float) ((type.stallSpeed - speed) / type.stallSpeed) * 2.4f;
        float newPitch = MathHelper.clamp(getPitch() + pRate, -40.0f, maxDive);
        // turn: bank toward where the pilot looks, A/D add rudder
        float dy = MathHelper.wrapDegrees(in.lookYaw() - getYaw());
        float rudder = (in.right() ? 1.0f : 0.0f) - (in.left() ? 1.0f : 0.0f);
        float wantRate = (MathHelper.clamp(dy * 0.1f, -type.turnRate, type.turnRate) + rudder * type.turnRate * 0.4f) * authority;
        yawRate += (wantRate - yawRate) * 0.22f;
        float newYaw = getYaw() + yawRate;
        float rollTarget = MathHelper.clamp(yawRate / type.turnRate, -1.1f, 1.1f) * type.rollMax + rudder * 6.0f;
        if (dead()) rollTarget += 25.0f;
        float lastR = roll;
        roll += (rollTarget - roll) * 0.14f;
        // energy: thrust against drag, gravity along the flight path, a little drag from turning
        double drag = type.accel / (type.maxSpeed * type.maxSpeed);
        if (brakes) drag *= type == PlaneType.DIVE ? 3.4 : 2.2;
        double pRad = newPitch * RAD;
        speed += thrust - drag * speed * speed + Math.sin(pRad) * 0.03 - Math.abs(yawRate) / type.turnRate * 0.0025;
        speed = MathHelper.clamp(speed, 0.05, type.maxSpeed * (type == PlaneType.DIVE ? 1.55 : type.fighter() ? 1.45 : 1.35));
        // below flying speed the wings stop lifting
        double deficit = Math.max(0.0, type.stallSpeed * 1.08 - speed) / type.stallSpeed;
        sink = sink * 0.85 + deficit * 0.12;
        setYaw(newYaw);
        setPitch(newPitch);
        pitchInput = MathHelper.clamp(pRate / type.pitchRate, -1.0f, 1.0f);
        yawInput = MathHelper.clamp(rudder + yawRate / type.turnRate * 0.3f, -1.0f, 1.0f);
        rollInput = MathHelper.clamp((roll - lastR) / 2.5f, -1.0f, 1.0f);
        Vec3d motion = Vec3d.fromPolar(newPitch, newYaw).multiply(speed).add(0.0, -sink, 0.0);
        this.setVelocity(motion);
        this.move(MovementType.SELF, motion);
        // retractable gear: up after take-off, down again near the ground
        double agl = getY() - groundBelow();
        if (gearUp && agl < 10.0) gearUp = false;
        else if (!gearUp && agl > 14.0 && airTicks > 30) gearUp = true;
        // contact with the world
        if (this.horizontalCollision && speed > 0.3) {
            crashHere(speed);
            return;
        }
        if (this.verticalCollision && motion.y > 0.0) {
            crashHere(speed);
            return;
        }
        if (this.verticalCollision && motion.y <= 0.0) {
            double down = -motion.y;
            boolean gentle = !gearUp && down < 0.55 && newPitch < 16.0f && Math.abs(roll) < 30.0f && !dead();
            if (gentle) {
                airborne = false;
                gearUp = false;
                sink = 0.0;
                setPitch(Math.min(newPitch, 2.0f));
            } else {
                crashHere(Math.max(down, speed));
            }
            return;
        }
        if (this.isTouchingWater()) crashHere(speed);
    }

    private double groundBelow() {
        return this.getEntityWorld().getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(getX()), MathHelper.floor(getZ()));
    }

    private void crashHere(double impact) {
        if (crashed) return;
        crashed = true;
        this.setVelocity(Vec3d.ZERO);
        World w = this.getEntityWorld();
        if (w instanceof ServerWorld sw) {
            crash(sw, impact);
        } else if (CLIENT != null) {
            CLIENT.sendControl(this, flagsForPacket(), (float) Math.max(0.01, impact));
        }
    }

    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    // ------------------------------------------------------------------ server side

    private void serverTick(ServerWorld world) {
        // bombs
        LivingEntity pilot = getControllingPassenger();
        boolean dropKey = pilot instanceof ServerPlayerEntity sp && sp.getPlayerInput().jump();
        List<BombType> list = bombs();
        if (dropTimer > 0) dropTimer--;
        if (type.wingBombs()) {
            if (dropKey && airborne && !list.isEmpty() && dropTimer <= 0) {
                release(world, list);
                dropTimer = 12;
            }
        } else if (type == PlaneType.DIVE) {
            if (yokeTimer > 0) {
                yokeTimer--;
                if (yokeTimer == 6 && !list.isEmpty()) release(world, list);
                if (yokeTimer == 0) setPlaneFlag(F_YOKE, false);
            } else if (dropKey && airborne && !list.isEmpty() && dropTimer <= 0) {
                setPlaneFlag(F_YOKE, true);
                yokeTimer = 14;
                dropTimer = 18;
                Fx.soundAround(world, getEntityPos(), ModSounds.HATCH_OPEN, 48, 0.5f, 1.4f);
            }
        } else {
            boolean doors = flag(F_DOORS);
            if (dropKey && airborne && !list.isEmpty()) {
                doorsIdle = 0;
                if (!doors) {
                    setPlaneFlag(F_DOORS, true);
                    dropTimer = 12;
                    Fx.soundAround(world, getEntityPos(), ModSounds.HYDRAULICS, 64, 0.7f, 1.3f);
                } else if (dropTimer <= 0) {
                    release(world, list);
                    dropTimer = type == PlaneType.HEAVY ? 5 : 7;
                }
            } else if (doors && ++doorsIdle > 50) {
                setPlaneFlag(F_DOORS, false);
                Fx.soundAround(world, getEntityPos(), ModSounds.HYDRAULICS, 64, 0.6f, 1.2f);
            }
        }
        // damage effects
        if (flag(F_BURNING) && this.age % 10 == 0) {
            this.dataTracker.set(HEALTH, Math.max(0.0f, health() - 0.5f));
            if (health() <= 0.0f) setPlaneFlag(F_DEAD, true);
        }
        if (flag(F_DEAD)) {
            if (++deadTicks > 20 * 40) crash(world, 0.0);
            if (!airborne && deadTicks > 40) crash(world, 0.0);
        }
        if (smokeTimer > 0) smokeTimer--;
        if (type.fighter()) guns(world, pilot);
        if (this.age % 2 == 0) PlaneTracking.broadcast(world, this);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (this.getEntityWorld() instanceof ServerWorld world) PlaneTracking.removed(world, this);
        super.remove(reason);
    }

    /** Flags as shared with the clients. */
    public int trackedFlags() {
        return this.dataTracker.get(FLAGS);
    }

    // ------------------------------------------------------------------ 0.6 far planes (client)

    /**
     * A stand-in for a plane too far away to be a real entity on this client. It is never added to the world:
     * the client moves it every tick from the server's long-range reports, and draws and plays it like a real one.
     */
    public void farStep(Vec3d pos, Quaternionf q, float thr, float spd, int flags, float hp) {
        lastRoll = roll;
        lastOrient.set(orient);
        lastPropAngle = propAngle;
        lastGearAnim = gearAnim;
        lastDoorAnim = doorAnim;
        lastYokeAnim = yokeAnim;
        lastBrakeAnim = brakeAnim;
        this.resetPosition();
        this.age++;
        this.setPosition(pos.x, pos.y, pos.z);
        orient.set(q).normalize();
        eulerFromOrient();
        throttle = thr;
        speed = spd;
        airborne = (flags & F_AIRBORNE) != 0;
        gearUp = (flags & F_GEAR_UP) != 0;
        brakes = (flags & F_BRAKES) != 0;
        this.dataTracker.set(FLAGS, flags);
        this.dataTracker.set(HEALTH, hp);
    }

    /** First placement of a far stand-in. */
    public void farInit(Vec3d pos, Quaternionf q) {
        this.setPosition(pos.x, pos.y, pos.z);
        orient.set(q).normalize();
        lastOrient.set(orient);
        eulerFromOrient();
        lastRoll = roll;
        this.resetPosition();
    }

    // ------------------------------------------------------------------ 0.6 guns

    private void guns(ServerWorld world, LivingEntity pilot) {
        if (pilot == null) trigger = false;
        boolean jammed = flag(F_JAMMED);
        int ammo = ammo();
        boolean firing = trigger && !jammed && ammo > 0 && !dead();
        // barrels cool down, faster in the airstream
        heat = Math.max(0.0f, heat - (firing ? 0.25f : 0.8f) - (airborne ? (float) speed * 0.06f : 0.0f));
        if (firing && --gunTimer <= 0) {
            gunTimer = 2;
            fireVolley(world);
            ammo = Math.max(0, ammo - 2);
            this.dataTracker.set(AMMO, ammo);
            heat += 2.4f;
            if (heat >= 100.0f) {
                heat = 100.0f;
                setPlaneFlag(F_JAMMED, true);
                firing = false;
                Fx.soundAround(world, getEntityPos().add(0.0, type.axisY, 0.0), ModSounds.GUN_OVERHEAT, 48, 0.9f, 1.0f);
                if (pilot instanceof PlayerEntity p) Fx.actionBar(p, Text.literal("Guns overheated! Let them cool down").formatted(Formatting.RED));
            }
        }
        if (jammed && heat < 35.0f) {
            setPlaneFlag(F_JAMMED, false);
            if (pilot instanceof PlayerEntity p) Fx.actionBar(p, Text.literal("Guns ready").formatted(Formatting.GREEN));
        }
        if (Math.abs(heat - this.dataTracker.get(HEAT)) > 0.5f || (heat == 0.0f && this.dataTracker.get(HEAT) != 0.0f)) {
            this.dataTracker.set(HEAT, heat);
        }
        setPlaneFlag(F_GUNS, firing);
        if (trigger && ammo <= 0 && pilot instanceof PlayerEntity p && noAmmoTimer-- <= 0) {
            noAmmoTimer = 40;
            Fx.actionBar(p, Text.literal("Out of ammo! Land and stop to rearm").formatted(Formatting.RED));
        }
        // rearm on the ground, standing still
        if (!airborne && speed < 0.05 && ammo < type.ammo && !dead()) {
            if (++rearmTicks > 40) {
                ammo = Math.min(type.ammo, ammo + Math.max(2, type.ammo / 100));
                this.dataTracker.set(AMMO, ammo);
                if (rearmTicks % 10 == 0) Fx.soundAround(world, getEntityPos().add(0, 1, 0), ModSounds.MISSILE_LOAD, 16, 0.25f, 1.6f);
                if (pilot instanceof PlayerEntity p) {
                    Fx.actionBar(p, Text.literal(ammo >= type.ammo ? "Guns rearmed (" + ammo + " rounds)" : "Rearming... " + ammo + "/" + type.ammo)
                            .formatted(ammo >= type.ammo ? Formatting.GREEN : Formatting.YELLOW));
                }
            }
        } else {
            rearmTicks = 0;
        }
    }

    /** One pair of guns (left and right) fires; the pairs take turns. */
    private void fireVolley(ServerWorld world) {
        int pairs = type.guns.length / 2;
        int k = volley++ % pairs;
        Vec3d aim = gunAim();
        Vec3d planeVel = this.getMovement();
        for (int side = 0; side < 2; side++) {
            Vec3d m = muzzle(k * 2 + side);
            Vec3d dir = aim.subtract(m).normalize();
            dir = dir.add(world.getRandom().nextGaussian() * 0.006, world.getRandom().nextGaussian() * 0.006,
                    world.getRandom().nextGaussian() * 0.006).normalize();
            Bullets.fire(world, m.add(dir.multiply(0.4)), dir.multiply(Bullets.SPEED).add(planeVel), this, type.gunDamage);
        }
    }

    /** Drops the next bomb out of the bay. */
    private void release(ServerWorld world, List<BombType> list) {
        if (list.isEmpty()) return;
        BombType b = list.remove(0);
        setBombs(list);
        Vec3d at = type.wingBombs()
                ? toWorld(type.bay.add(list.isEmpty() ? -1.25 : 1.25, -0.25, 0.0))
                : toWorld(type.bay.add(type == PlaneType.HEAVY ? (list.size() % 2 == 0 ? 0.18 : -0.18) : 0.0, -0.3, 0.0));
        Vec3d vel = this.getMovement();
        if (vel.lengthSquared() < 1.0e-4) vel = Vec3d.fromPolar(getPitch(), getYaw()).multiply(speed);
        BombEntity bomb = new BombEntity(ModEntities.BOMB, world);
        bomb.launch(b, at, vel.add(0.0, -0.06, 0.0), this);
        world.spawnEntity(bomb);
        Fx.soundAround(world, at, ModSounds.BOMB_RELEASE, 64, 1.0f, 0.9f + world.getRandom().nextFloat() * 0.2f);
        LivingEntity pilot = getControllingPassenger();
        if (pilot instanceof PlayerEntity p) {
            Fx.actionBar(p, Text.literal(b.displayName + " away!" + (list.isEmpty() ? "  Bomb bay empty" : "  " + list.size() + " left"))
                    .formatted(Formatting.GOLD));
        }
    }

    /** The plane hits the ground (or is shot down): wreck, fire, and whatever bombs are still on board. */
    public void crash(ServerWorld world, double impact) {
        if (isRemoved()) return;
        crashed = true;
        Vec3d c = getEntityPos().add(0.0, 1.0, 0.0);
        int kg = loadedKg();
        List<Entity> crew = new ArrayList<>(getPassengerList());
        this.removeAllPassengers();
        for (Entity e : crew) e.damage(world, world.getDamageSources().flyIntoWall(), (float) (8.0 + impact * 10.0));
        this.discard();
        float power = type == PlaneType.HEAVY ? 6.0f : type == PlaneType.MEDIUM ? 5.0f : type.fighter() ? 3.5f : 4.0f;
        world.createExplosion(null, c.x, c.y, c.z, power, true,
                ServerConfig.blockDamage() ? World.ExplosionSourceType.BLOCK : World.ExplosionSourceType.NONE);
        if (kg >= 250) {
            MissileTier tier = kg >= 5000 ? MissileTier.TITAN : kg >= 1500 ? MissileTier.TEMPEST : MissileTier.STRIKER;
            ImpactManager.detonate(world, BlockPos.ofFloored(c), tier, null, null, impact);
        }
        Fx.soundAround(world, c, ModSounds.STAGE_CRASH, 320, 1.0f, 0.6f);
        Fx.particles(world, ModParticles.FIREBALL, c.x, c.y, c.z, 30, 2.0, 1.0, 2.0, 0.08, 400, true);
        Fx.particles(world, ModParticles.SMOKE_DARK, c.x, c.y, c.z, 60, 3.0, 1.5, 3.0, 0.05, 512, true);
        Fx.particles(world, ParticleTypes.LAVA, c.x, c.y, c.z, 20, 2.0, 0.5, 2.0, 0.1, 128, false);
        Fx.shakeAround(world, c, 80, 0.6f, 25);
    }

    // ------------------------------------------------------------------ save / load

    @Override
    protected void readCustomData(ReadView view) {
        this.dataTracker.set(BOMBS, view.getString("Bombs", ""));
        this.dataTracker.set(HEALTH, view.getFloat("Health", type.health));
        airborne = view.getInt("Airborne", 0) == 1;
        speed = view.getDouble("Speed", 0.0);
        throttle = view.getFloat("Throttle", 0.0f);
        this.dataTracker.set(AMMO, view.getInt("Ammo", type.ammo));
        publish();
    }

    @Override
    protected void writeCustomData(WriteView view) {
        view.putString("Bombs", this.dataTracker.get(BOMBS));
        view.putFloat("Health", health());
        view.putInt("Airborne", airborne ? 1 : 0);
        view.putDouble("Speed", speed);
        view.putFloat("Throttle", throttle);
        view.putInt("Ammo", ammo());
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 1200.0 * 1200.0;
    }

    // ------------------------------------------------------------------ GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // every moving part is driven from code by the renderer
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
