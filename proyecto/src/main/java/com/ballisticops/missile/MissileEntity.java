package com.ballisticops.missile;

import com.ballisticops.registry.ModEntities;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Flying missile. Position = tail of the missile; the model points along the velocity.
 *
 * BALLISTIC profile: lifts off vertically, climbs on a high arc (apex ~30% of the range) and comes
 * down steeply. CRUISE profile: flies a few blocks above the terrain, then dives on the target.
 * It never "explodes in mid-air at the target": once it reaches the aim point it keeps flying
 * straight until its nose touches the first block (so the Perforator can dig in).
 *
 * Realism: CEP dispersion (aim point a few blocks off the target), rare malfunctions (engine cut
 * or guidance drift), stage separation for the bigger missiles, limited range.
 * All visual trails are spawned client side (see ClientMissileFx), the server only simulates.
 */
public class MissileEntity extends Entity implements RenderedProjectile {
    public static final int FLAG_ENGINE = 1;
    public static final int FLAG_TERMINAL = 2;
    public static final int FLAG_WATER = 4;
    public static final int FLAG_FAILED = 8;
    /** Booster phase: small motor pushing the missile off the launcher and pitching it over. */
    public static final int FLAG_BOOST = 16;
    /** First seconds of the main motor: longest, brightest flame. */
    public static final int FLAG_MAIN_BURST = 32;
    /** 0.5: cruise missile circling over the target, waiting for the attack order from the laptop. */
    public static final int FLAG_LOITER = 64;
    /** 0.5: radar decoy released by a tactical missile (small, no motor, harmless). */
    public static final int FLAG_DECOY = 128;
    /** 0.5: re-entry vehicle released by the MK3 (MIRV). */
    public static final int FLAG_RV = 256;
    /** 0.5: MK2 radar seeker has locked onto something moving. */
    public static final int FLAG_HOMING = 512;
    public static final int ROLE_MISSILE = 0;
    public static final int ROLE_DECOY = 1;
    public static final int ROLE_RV = 2;
    private static final int BOOST_TICKS = 24;
    private static final int PITCH_TICKS = 26;
    private static final int MAIN_BURST_TICKS = 40;
    /** Radius (blocks) of the area covered by the cluster submunitions. */
    public static final double CLUSTER_FOOTPRINT = 9.0;

    private static final TrackedData<Integer> SEG_START = DataTracker.registerData(MissileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> FLAGS = DataTracker.registerData(MissileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> ETA = DataTracker.registerData(MissileEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private BlockPos target;
    private Vec3d aim;
    private Vec3d launch;
    private BlockPos padPos;
    private final List<BlockPos> route = new ArrayList<>();
    private int wpIndex;
    private double totalDist = 1;
    private double apexY = 200;
    private int flightTicks;
    private boolean terminal;
    /** Supersonic terrain avoidance: heading offset it is flying around an obstacle with. */
    private double avoidOff;
    /** World time of the last server tick (see {@link MissileKeeper}). */
    private long lastServerTick = -1;
    private boolean locked;
    private boolean inWater;
    private double waterTravel;
    private boolean penetrating;
    private Vec3d penDir = new Vec3d(0, -1, 0);
    private double penetrationLeft;
    private int penTicks;
    private Vec3d entryPoint;
    private BlockState entryState = Blocks.DIRT.getDefaultState();
    private int hits;
    private int malfunction;
    private int failAt = -1;
    private boolean failed;
    /** Cold launch: ejected from the canister by gas, motor not lit yet. */
    private boolean coasting;
    private int eta = -1;
    private final Set<UUID> cracked = new HashSet<>();
    // ---- 0.5 special abilities
    private int role = ROLE_MISSILE;
    /** MK3 has released its warheads / tactical missile has released its decoys. */
    private boolean released;
    /** MK2 radar seeker target. */
    private UUID homing;
    private int homingScan;
    /** Cruise: may circle over the target until the attack is confirmed from the laptop. */
    private boolean loiterAllowed;
    private boolean strikeConfirmed;
    private int loiterTicks;
    private boolean loitering;
    /** Supersonic: how many wall blocks it can still smash through, and where it blows up after a wall. */
    private double wallBudget = 14.0;
    private Vec3d fusePoint;
    private final LongOpenHashSet forcedChunks = new LongOpenHashSet();

    public MissileEntity(EntityType<? extends MissileEntity> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
    }

    public MissileTier getTier() {
        return ModEntities.tierOf(this.getType());
    }

    public int flightTicks() {
        return flightTicks;
    }

    public BlockPos target() {
        return target;
    }

    /** Where the missile will actually come down (target + dispersion). */
    public Vec3d aimPoint() {
        return aim;
    }

    public int eta() {
        return this.dataTracker.get(ETA);
    }

    /** The launch pad it left from (null for trucks and unknown). */
    public BlockPos launchPad() {
        return padPos;
    }

    public int flags() {
        return this.dataTracker.get(FLAGS);
    }

    // ------------------------------------------------------------------ engine flame (client side, smoothed)

    /** Flame length as a multiple of the missile length (smoothed every tick on the client). */
    public float plume;
    public float plumePrev;
    /** Brightness of the engine glow, 0..1. */
    public float glow;
    public float glowPrev;

    private void clientPlume() {
        plumePrev = plume;
        glowPrev = glow;
        int f = flags();
        MissileTier tier = getTier();
        boolean on = (f & FLAG_ENGINE) != 0 && (f & FLAG_WATER) == 0;
        double speed = new Vec3d(getX() - lastX, getY() - lastY, getZ() - lastZ).length();
        float target;
        float glowTarget;
        if (!on) {
            target = 0.0f;
            glowTarget = 0.0f;
        } else if ((f & FLAG_BOOST) != 0) {
            target = 0.85f;
            glowTarget = 0.65f;
        } else if ((f & FLAG_MAIN_BURST) != 0) {
            target = 2.7f;
            glowTarget = 1.0f;
        } else if (tier.profile == MissileTier.Profile.CRUISE) {
            if (tier.supersonic && tier.maxSpeed > 2.4) {
                // ramjet: the flame stretches out the faster it goes
                target = (float) MathHelper.clamp(0.5 + 0.45 * speed / 2.4, 0.5, 2.2);
                glowTarget = 0.9f;
            } else {
                target = 0.22f; // small turbojet
                glowTarget = 0.45f;
            }
        } else {
            // rocket motor: the plume grows as the air thins out up high
            double thin = MathHelper.clamp((getY() - 150.0) / 220.0, 0.0, 1.0);
            target = (float) (1.75 + 0.9 * thin);
            glowTarget = 1.0f;
        }
        plume += (target - plume) * (target > plume ? 0.4f : 0.15f);
        glow += (glowTarget - glow) * 0.3f;
    }

    public boolean engineFailed() {
        return failed && malfunction == 1;
    }

    public boolean guidanceFailed() {
        return failed && malfunction == 2;
    }

    public int segStart() {
        return this.dataTracker.get(SEG_START);
    }

    public int length() {
        return Math.max(1, getTier().segments - segStart());
    }

    @Override
    public int renderKind() {
        return getTier().renderKind;
    }

    @Override
    public int renderSegments() {
        return length();
    }

    @Override
    public int renderSegStart() {
        return segStart();
    }

    @Override
    public float renderScale() {
        return (flags() & FLAG_DECOY) != 0 ? 0.45f : 1.0f;
    }

    public Vec3d headingDir() {
        Vec3d v = getVelocity();
        return v.lengthSquared() < 1.0E-6 ? new Vec3d(0, 1, 0) : v.normalize();
    }

    public void prepare(Vec3d tail, BlockPos target, List<BlockPos> waypoints, BlockPos pad) {
        MissileTier tier = getTier();
        Random r = this.getEntityWorld().getRandom();
        this.setPosition(tail.x, tail.y, tail.z);
        this.launch = tail;
        this.padPos = pad == null ? null : pad.toImmutable();
        this.target = target.toImmutable();
        // CEP: real missiles land a few blocks away from the exact point (Gaussian, plus a little wind).
        Vec3d wind = Wind.vector(this.getEntityWorld());
        double ox = r.nextGaussian() * tier.cep * 0.85 + wind.x * 40.0;
        double oz = r.nextGaussian() * tier.cep * 0.85 + wind.z * 40.0;
        this.aim = new Vec3d(target.getX() + 0.5 + ox, target.getY() + 0.5, target.getZ() + 0.5 + oz);
        this.route.clear();
        this.route.addAll(waypoints);
        this.wpIndex = 0;
        double length = 0;
        double px = tail.x;
        double pz = tail.z;
        for (BlockPos wp : route) {
            length += Math.hypot(wp.getX() + 0.5 - px, wp.getZ() + 0.5 - pz);
            px = wp.getX() + 0.5;
            pz = wp.getZ() + 0.5;
        }
        length += Math.hypot(aim.x - px, aim.z - pz);
        this.totalDist = Math.max(1.0, length);
        double base = Math.max(tail.y, aim.y);
        this.apexY = base + MathHelper.clamp(length * tier.extra.apexFactor(), 70.0, tier.huge() ? 520.0 : 420.0);
        if (r.nextFloat() < tier.failChance) {
            this.malfunction = 1 + r.nextInt(2);
            int est = (int) (totalDist / tier.maxSpeed * 1.2);
            this.failAt = ignitionTick(tier) + 20 + r.nextInt(Math.max(1, (int) (est * 0.6)));
        }
        this.loiterAllowed = tier == MissileTier.CRUISE && pad != null;
        this.setVelocity(new Vec3d(0, 0.08, 0));
        this.setYaw(0.0f);
        this.setPitch(-90.0f);
    }

    public boolean isDecoy() {
        return role == ROLE_DECOY;
    }

    public boolean isWarhead() {
        return role == ROLE_RV;
    }

    /** Cruise missile: new target while in flight (from the laptop). */
    public void retarget(BlockPos t) {
        this.target = t.toImmutable();
        Random r = this.getEntityWorld().getRandom();
        double c = getTier().cep * 0.85;
        this.aim = new Vec3d(t.getX() + 0.5 + r.nextGaussian() * c, t.getY() + 0.5, t.getZ() + 0.5 + r.nextGaussian() * c);
        this.wpIndex = route.size();
        this.terminal = false;
        this.locked = false;
        this.loiterTicks = 0;
        this.loitering = false;
        this.strikeConfirmed = false;
        this.totalDist = Math.max(1.0, Math.hypot(aim.x - getX(), aim.z - getZ()));
    }

    /** Cruise missile: attack order after loitering over the target. */
    public void confirmStrike() {
        this.strikeConfirmed = true;
    }

    /** A copy of this missile in flight, used for decoys and MIRV warheads. */
    private MissileEntity child(ServerWorld world, int childRole, Vec3d childAim, Vec3d velocity) {
        MissileEntity m = new MissileEntity(ModEntities.typeOf(getTier()), world);
        m.role = childRole;
        m.target = BlockPos.ofFloored(childAim);
        m.aim = childAim;
        m.launch = launch;
        m.padPos = null;
        m.wpIndex = route.size();
        m.route.addAll(route);
        m.totalDist = totalDist;
        m.apexY = apexY;
        m.flightTicks = flightTicks;
        m.released = true;
        m.entryPoint = null;
        m.setPosition(getX(), getY(), getZ());
        m.setVelocity(velocity);
        m.setYaw(getYaw());
        m.setPitch(getPitch());
        if (childRole == ROLE_RV) m.dataTracker.set(SEG_START, Math.max(0, getTier().segments - 1));
        return m;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(SEG_START, 0);
        builder.add(FLAGS, FLAG_ENGINE);
        builder.add(ETA, -1);
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 1024.0 * 1024.0;
    }

    // ------------------------------------------------------------------ save / load

    private static void putVec(WriteView view, String key, Vec3d v) {
        if (v == null) return;
        view.put(key + "X", Codec.DOUBLE, v.x);
        view.put(key + "Y", Codec.DOUBLE, v.y);
        view.put(key + "Z", Codec.DOUBLE, v.z);
    }

    private static Vec3d readVec(ReadView view, String key) {
        var x = view.read(key + "X", Codec.DOUBLE);
        var y = view.read(key + "Y", Codec.DOUBLE);
        var z = view.read(key + "Z", Codec.DOUBLE);
        if (x.isEmpty() || y.isEmpty() || z.isEmpty()) return null;
        return new Vec3d(x.get(), y.get(), z.get());
    }

    @Override
    protected void readCustomData(ReadView view) {
        if (view.getInt("HasTarget", 0) == 1) {
            target = new BlockPos(view.getInt("TargetX", 0), view.getInt("TargetY", 0), view.getInt("TargetZ", 0));
        }
        flightTicks = view.getInt("FlightTicks", 0);
        terminal = view.getInt("Terminal", 0) == 1;
        locked = view.getInt("Locked", 0) == 1;
        wpIndex = view.getInt("Waypoint", 0);
        hits = view.getInt("Hits", 0);
        malfunction = view.getInt("Malfunction", 0);
        failAt = view.getInt("FailAt", -1);
        failed = view.getInt("Failed", 0) == 1;
        this.dataTracker.set(SEG_START, view.getInt("SegStart", 0));
        aim = readVec(view, "Aim");
        launch = readVec(view, "Launch");
        totalDist = view.read("TotalDist", Codec.DOUBLE).orElse(1.0);
        apexY = view.read("ApexY", Codec.DOUBLE).orElse(220.0);
        padPos = view.read("Pad", BlockPos.CODEC).orElse(null);
        if (aim == null && target != null) aim = Vec3d.ofCenter(target);
        if (launch == null) launch = new Vec3d(getX(), getY(), getZ());
        route.clear();
        view.read("Route", BlockPos.CODEC.listOf()).ifPresent(route::addAll);
        role = view.getInt("Role", ROLE_MISSILE);
        released = view.getInt("Released", 0) == 1;
        loiterAllowed = view.getInt("Loiter", 0) == 1;
        strikeConfirmed = view.getInt("Strike", 0) == 1;
        loiterTicks = view.getInt("LoiterTicks", 0);
        wallBudget = view.read("WallBudget", Codec.DOUBLE).orElse(14.0);
        forcedChunks.clear();
        view.read("ForcedChunks", Codec.LONG.listOf()).ifPresent(list -> {
            for (Long k : list) forcedChunks.add(k.longValue());
        });
    }

    @Override
    protected void writeCustomData(WriteView view) {
        if (target != null) {
            view.putInt("HasTarget", 1);
            view.putInt("TargetX", target.getX());
            view.putInt("TargetY", target.getY());
            view.putInt("TargetZ", target.getZ());
        }
        view.putInt("FlightTicks", flightTicks);
        view.putInt("Terminal", terminal ? 1 : 0);
        view.putInt("Locked", locked ? 1 : 0);
        view.putInt("Waypoint", wpIndex);
        view.putInt("Hits", hits);
        view.putInt("Malfunction", malfunction);
        view.putInt("FailAt", failAt);
        view.putInt("Failed", failed ? 1 : 0);
        view.putInt("SegStart", segStart());
        putVec(view, "Aim", aim);
        putVec(view, "Launch", launch);
        view.put("TotalDist", Codec.DOUBLE, totalDist);
        view.put("ApexY", Codec.DOUBLE, apexY);
        if (padPos != null) view.put("Pad", BlockPos.CODEC, padPos);
        view.put("Route", BlockPos.CODEC.listOf(), new ArrayList<>(route));
        view.putInt("Role", role);
        view.putInt("Released", released ? 1 : 0);
        view.putInt("Loiter", loiterAllowed ? 1 : 0);
        view.putInt("Strike", strikeConfirmed ? 1 : 0);
        view.putInt("LoiterTicks", loiterTicks);
        view.put("WallBudget", Codec.DOUBLE, wallBudget);
        List<Long> list = new ArrayList<>();
        LongIterator it = forcedChunks.iterator();
        while (it.hasNext()) list.add(it.nextLong());
        view.put("ForcedChunks", Codec.LONG.listOf(), list);
    }

    private static boolean isWater(World world, Vec3d p) {
        return world.getFluidState(BlockPos.ofFloored(p)).isIn(FluidTags.WATER);
    }

    // ------------------------------------------------------------------ flight

    @Override
    public void tick() {
        super.tick();
        if (!(this.getEntityWorld() instanceof ServerWorld world)) {
            clientPlume();
            return;
        }
        if (lastServerTick < 0) MissileKeeper.track(world, this);
        lastServerTick = world.getTime();
        if (target == null) {
            this.discard();
            return;
        }
        if (aim == null) aim = Vec3d.ofCenter(target);
        if (launch == null) launch = new Vec3d(getX(), getY(), getZ());
        MissileTier tier = getTier();
        flightTicks++;

        Vec3d pos = new Vec3d(getX(), getY(), getZ());
        if (penetrating) {
            tickPenetration(world, tier, pos);
            return;
        }
        if (tier.coldLaunch() && flightTicks <= tier.extra.coldLaunchTicks()) {
            coldLaunch(world, tier, pos);
            return;
        }
        Vec3d vel = getVelocity();
        double speed = vel.length();
        Vec3d dir = speed > 1.0E-4 ? vel.multiply(1.0 / speed) : new Vec3d(0, 1, 0);

        checkMalfunction(world, pos, dir);
        if (segStart() == 0 && tier.stageDrop > 0 && !engineFailed() && flightTicks == stageTick(tier) && role == ROLE_MISSILE) {
            pos = stage(world, tier, pos, dir, vel);
        }
        // 0.5: abilities that act during the flight
        if (role == ROLE_MISSILE && !engineFailed() && !inWater) {
            if (tier == MissileTier.TITAN && !released && dir.y < -0.15 && (pos.y - aim.y < 260 || remainingGround(pos) < 170)) {
                releaseWarheads(world, tier, pos, vel);
                return;
            }
            if (tier == MissileTier.TACTICAL && !released && dir.y < -0.2 && pos.y - aim.y < 220) releaseDecoys(world, pos, vel);
            if (tier == MissileTier.TEMPEST) radarSeeker(world, pos, dir);
        }

        Vec3d newVel;
        Vec3d newDir;
        double newSpeed;
        if (engineFailed()) {
            // Dead motor: no thrust, no steering, it just falls.
            newVel = vel.multiply(0.992).add(0, -0.05, 0);
            newSpeed = newVel.length();
            newDir = newSpeed > 1.0E-4 ? newVel.multiply(1.0 / newSpeed) : dir;
        } else {
            int ign = ignitionTick(tier);
            boolean booster = flightTicks < ign;
            boolean pitching = booster && flightTicks > boostEnd(tier);
            Vec3d desired = guidance(world, tier, pos, dir, speed);
            double turn = terminal ? (tier.profile == MissileTier.Profile.CRUISE ? 0.2 : 0.14) : tier.turnRate;
            if (booster) turn = pitching ? 0.075 : 0.3;
            if (homing != null && terminal) turn = 0.24;
            if (tier == MissileTier.SUPERSONIC && !terminal && !booster) turn = Math.max(turn, 0.22); // agile: pulls up hard
            if (locked) turn = 0.0;
            Vec3d nd = dir.add(desired.subtract(dir).multiply(turn));
            newDir = nd.lengthSquared() < 1.0E-6 ? desired : nd.normalize();
            double cap;
            double acc;
            if (booster) {
                // 1) small booster lifts it off the launcher, 2) it pitches over toward the target
                cap = pitching ? 0.8 : 0.45;
                acc = pitching ? 0.035 : 0.03;
            } else {
                // 3) main motor at full thrust: a hard kick of acceleration right after ignition
                cap = topSpeed(tier, pos.y);
                acc = tier.accel * (flightTicks < ign + MAIN_BURST_TICKS ? 1.8 : 1.0);
            }
            newSpeed = inWater ? Math.max(0.3, speed * 0.8) : Math.min(cap, Math.max(0.12, speed) + acc);
            newVel = newDir.multiply(newSpeed);
            if (flightTicks == ign && !inWater) mainIgnition(world, tier, pos, dir);
        }

        double length = length();
        Vec3d nose = pos.add(dir.multiply(length));
        Vec3d nextPos = pos.add(newVel);
        Vec3d nextNose = nextPos.add(newDir.multiply(length));

        // Cluster: open up above the target and rain bomblets.
        if (tier.kind == MissileTier.Kind.CLUSTER && terminal && !inWater && !engineFailed()
                && (pos.y - aim.y < 34 || nose.squaredDistanceTo(aim) < 38 * 38)) {
            burst(world, nose, newVel, tier);
            return;
        }

        // 1) First solid block in the flight path (water is ignored here).
        BlockHitResult hit = world.raycast(new RaycastContext(nose, nextNose.add(newDir.multiply(0.6)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
        // Supersonic: blows up a few blocks inside the building after smashing through a wall
        if (fusePoint != null) {
            double toFuse = fusePoint.subtract(nose).dotProduct(newDir);
            double toHit = hit.getType() == HitResult.Type.BLOCK ? hit.getPos().distanceTo(nose) : Double.MAX_VALUE;
            if (toFuse <= nose.distanceTo(nextNose) + 0.6 && toFuse < toHit) {
                detonate(world, BlockPos.ofFloored(fusePoint));
                return;
            }
        }
        if (hit.getType() == HitResult.Type.BLOCK && role == ROLE_DECOY) {
            decoyImpact(world, hit.getPos());
            return;
        }
        if (hit.getType() == HitResult.Type.BLOCK && tier == MissileTier.SUPERSONIC && role == ROLE_MISSILE && !inWater
                && newDir.y > -0.55 && com.ballisticops.ServerConfig.blockDamage() && smashWall(world, hit, newDir)) {
            // went through: keep flying this tick
            hit = BlockHitResult.createMissed(nextNose, net.minecraft.util.math.Direction.UP, BlockPos.ofFloored(nextNose));
        }
        if (hit.getType() == HitResult.Type.BLOCK) {
            if (tier.kind == MissileTier.Kind.PERFORATOR && !inWater) {
                startPenetration(world, hit, newDir, tier);
            } else {
                detonate(world, hit.getBlockPos());
            }
            return;
        }
        // 2) Splashdown: keep going underwater for a few blocks, then explode.
        if (!inWater && isWater(world, nextNose)) {
            inWater = true;
            ImpactManager.splash(world, nextNose, newDir, tier);
        }
        if (inWater) {
            waterTravel += newSpeed;
            if (waterTravel >= tier.underwaterTravel) {
                detonate(world, BlockPos.ofFloored(nextNose));
                return;
            }
        }
        // 3) Living things in the path (after leaving the pad).
        if (flightTicks > 30 && role != ROLE_DECOY) {
            Box sweep = new Box(nose, nextNose).expand(0.8);
            List<Entity> victims = world.getOtherEntities(this, sweep,
                    ent -> ent instanceof LivingEntity && ent.isAlive() && !ent.isSpectator());
            if (!victims.isEmpty()) {
                detonate(world, victims.get(0).getBlockPos());
                return;
            }
        }
        // 4) Safety limits.
        if (nextPos.y < world.getBottomY() - 16 || flightTicks > 20 * 60 * 6) {
            detonate(world, BlockPos.ofFloored(nextPos));
            return;
        }

        this.setVelocity(newVel);
        this.setPosition(nextPos.x, nextPos.y, nextPos.z);
        orient(newDir);
        if (!engineFailed() && !inWater && flightTicks < ignitionTick(tier) + 60) groundGlow(world, tier, nextPos, newDir);
        keepChunksLoaded(world, nextPos, newDir);
        updateTracked(tier, nextPos, nextNose, newSpeed);
        if (flightTicks % 2 == 0) Tracking.broadcast(world, this);
        if (flightTicks % 10 == 0) Tracking.warn(world, this);
        // (0.4) The sonic boom is now heard on each client when the missile's shock cone reaches the player.
        if (inWater && flightTicks % 2 == 0) {
            Fx.particles(world, ParticleTypes.BUBBLE, nextPos.x, nextPos.y, nextPos.z, 8, 0.4, 0.4, 0.4, 0.05, 160, false);
        }
    }

    /**
     * Cold launch (mobile ICBMs): a gas generator throws the missile out of its canister, it rises and slows
     * down for a moment with the motor off, then the first stage lights up in mid-air.
     */
    private void coldLaunch(ServerWorld world, MissileTier tier, Vec3d pos) {
        int t = flightTicks;
        int lightAt = tier.extra.coldLaunchTicks();
        coasting = t < lightAt;
        double up = Math.max(0.06, 0.9 - 0.055 * t);
        Vec3d next = pos.add(0, up, 0);
        Random r = world.getRandom();
        if (t == 1) {
            // the gas "pop" out of the canister
            Fx.soundAround(world, pos, ModSounds.VAPOR_VENT, 160, 1.0f, 0.6f);
            Fx.soundAround(world, pos, ModSounds.STAGE_SEP, 200, 1.0f, 0.55f);
            for (int i = 0; i < 40; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double sp = 0.3 + r.nextDouble() * 0.6;
                Fx.particles(world, ModParticles.SMOKE_LIGHT, pos.x, pos.y, pos.z, 0, Math.cos(a) * sp, 0.05 + r.nextDouble() * 0.2,
                        Math.sin(a) * sp, 1.0, 320, true);
            }
            Fx.shakeAround(world, pos, 48, 0.5f, 20);
        }
        if (t == lightAt) {
            // Booster lights in the air, a few blocks above the launcher (the main motor comes after the pitch-over).
            coasting = false;
            Fx.soundAround(world, next, ModSounds.BOOSTER_KICK, 360, 1.0f, 0.85f);
            for (int i = 0; i < 36; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double sp = 0.2 + r.nextDouble() * 0.5;
                Fx.particles(world, ModParticles.FLAME_BIG, next.x, next.y, next.z, 0, Math.cos(a) * sp, -0.4 - r.nextDouble() * 0.6,
                        Math.sin(a) * sp, 1.0, 320, true);
            }
            for (int i = 0; i < 30; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                Fx.particles(world, ModParticles.SMOKE_LIGHT, next.x, next.y - 1.0, next.z, 0, Math.cos(a) * 0.5, -0.2,
                        Math.sin(a) * 0.5, 1.0, 320, true);
            }
            Fx.shakeAround(world, next, 64, 0.6f, 25);
        }
        this.setVelocity(new Vec3d(0, coasting ? up : 0.3, 0));
        this.setPosition(next.x, next.y, next.z);
        orient(new Vec3d(0, 1, 0));
        keepChunksLoaded(world, next, new Vec3d(0, 1, 0));
        updateTracked(tier, next, next.add(0, length(), 0), up);
        Tracking.broadcast(world, this);
    }

    private int stageTick(MissileTier tier) {
        return ignitionTick(tier) + (tier.profile == MissileTier.Profile.CRUISE ? 2 : 50);
    }

    /** The flame lights up the ground (and the smoke around it) while the missile is still low. */
    private void groundGlow(ServerWorld world, MissileTier tier, Vec3d tail, Vec3d dir) {
        boolean booster = flightTicks < ignitionTick(tier);
        Vec3d flame = tail.subtract(dir.multiply(booster ? 1.5 : 3.0));
        int x = MathHelper.floor(flame.x);
        int z = MathHelper.floor(flame.z);
        int ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
        double h = flame.y - ground;
        int max = booster ? 13 : 15;
        if (h >= 0 && h < 30) {
            com.ballisticops.util.TempLights.set(world, new BlockPos(x, ground, z), max - (int) (h / 3.0), 1, 3);
        }
        BlockPos in = BlockPos.ofFloored(flame);
        if (h < 60) com.ballisticops.util.TempLights.set(world, in, max, 0, 2);
    }

    /** Last tick of the vertical booster climb. */
    private static int boostEnd(MissileTier tier) {
        return tier.coldLaunch() ? tier.extra.coldLaunchTicks() + 6 : BOOST_TICKS;
    }

    /** Tick the main motor lights at full thrust (after the booster climb and the pitch-over). */
    public static int ignitionTick(MissileTier tier) {
        return boostEnd(tier) + PITCH_TICKS;
    }

    /** Stage 3 of the launch: the main motor lights up in the air with a flash, a roar and a long flame. */
    private void mainIgnition(ServerWorld world, MissileTier tier, Vec3d pos, Vec3d dir) {
        float pitch = tier.huge() ? 0.8f : tier.big() ? 0.9f : 1.05f;
        Fx.soundAround(world, pos, ModSounds.LAUNCH_IGNITION, 480, 1.0f, pitch);
        Fx.soundAround(world, pos, ModSounds.LIFTOFF_ROAR, 600, 1.0f, pitch);
        Random r = world.getRandom();
        int n = tier.huge() ? 70 : tier.big() ? 55 : 40;
        for (int i = 0; i < n; i++) {
            double sp = 0.5 + r.nextDouble() * 1.1;
            Fx.particles(world, ModParticles.FLAME_BIG, pos.x, pos.y, pos.z, 0,
                    -dir.x * sp + r.nextGaussian() * 0.18, -dir.y * sp + r.nextGaussian() * 0.18, -dir.z * sp + r.nextGaussian() * 0.18,
                    1.0, 480, true);
        }
        for (int i = 0; i < 26; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            Fx.particles(world, ModParticles.SMOKE_LIGHT, pos.x - dir.x * 2, pos.y - dir.y * 2, pos.z - dir.z * 2, 0,
                    Math.cos(a) * 0.45 - dir.x * 0.3, -dir.y * 0.3, Math.sin(a) * 0.45 - dir.z * 0.3, 1.0, 480, true);
        }
        Fx.shakeAround(world, pos, 96, tier.huge() ? 1.1f : 0.8f, 40);
    }

    /** Fastest speed at this height: thin air up high lets ballistic missiles go much faster. */
    private static double topSpeed(MissileTier tier, double y) {
        if (tier.profile == MissileTier.Profile.CRUISE) return tier.maxSpeed;
        double k = MathHelper.clamp((y - 200.0) / 220.0, 0.0, 1.0);
        return tier.maxSpeed * (1.0 + 0.6 * k);
    }

    private Vec3d guidance(ServerWorld world, MissileTier tier, Vec3d pos, Vec3d dir, double speed) {
        if (inWater || locked) return dir;
        if (flightTicks <= boostEnd(tier)) return new Vec3d(0, 1, 0);
        if (flightTicks < ignitionTick(tier)) {
            // Pitch-over: lean toward the target (first waypoint) before the main motor lights.
            Vec3d to = wpIndex < route.size() ? Vec3d.ofCenter(route.get(wpIndex)) : aim;
            double tx = to.x - pos.x;
            double tz = to.z - pos.z;
            double tl = Math.sqrt(tx * tx + tz * tz);
            if (tl < 1.0E-3) return new Vec3d(0, 1, 0);
            double el = Math.toRadians(tier.profile == MissileTier.Profile.CRUISE ? 22.0 : tier.extra.evasive() ? 48.0 : 62.0);
            return new Vec3d(tx / tl * Math.cos(el), Math.sin(el), tz / tl * Math.cos(el));
        }
        Vec3d nose = pos.add(dir.multiply(length()));
        // Waypoints (only the horizontal part matters).
        if (wpIndex < route.size()) {
            BlockPos wp = route.get(wpIndex);
            double wx = wp.getX() + 0.5 - pos.x;
            double wz = wp.getZ() + 0.5 - pos.z;
            if (Math.sqrt(wx * wx + wz * wz) < Math.max(16.0, speed * 8.0)) wpIndex++;
        }
        double hx = aim.x - pos.x;
        double hz = aim.z - pos.z;
        double horiz = Math.sqrt(hx * hx + hz * hz);
        boolean lastLeg = wpIndex >= route.size();
        if (!terminal && lastLeg) {
            double drop = pos.y - aim.y;
            boolean go = tier.profile == MissileTier.Profile.CRUISE ? horiz < Math.max(28.0, speed * 7.0) : horiz < Math.max(20.0, drop * 0.9);
            if (loiterAllowed && !strikeConfirmed && role == ROLE_MISSILE) go = false;
            if (go) terminal = true;
        }
        if (terminal) {
            Vec3d to = aim.subtract(nose);
            boolean passed = to.dotProduct(dir) < 0 && dir.y < -0.3 && to.y > -2.0;
            if (to.lengthSquared() < (speed + 1.5) * (speed + 1.5) || passed) {
                // Passed the aim point: keep going straight until it hits something.
                locked = true;
                return dir;
            }
            Vec3d desired = to.normalize();
            if (tier.extra.evasive()) {
                // Quasi-ballistic missiles weave in the terminal dive to throw off interceptors,
                // then straighten out for the last blocks so they still hit where they were aimed.
                double dist = to.length();
                Vec3d side = desired.crossProduct(new Vec3d(0, 1, 0));
                if (dist > 24.0 && side.lengthSquared() > 1.0E-4) {
                    double amp = Math.min(0.32, (dist - 24.0) / 160.0);
                    desired = desired.add(side.normalize().multiply(Math.sin(flightTicks * 0.32) * amp)).normalize();
                }
            }
            return desired;
        }
        Vec3d next = lastLeg ? aim : Vec3d.ofCenter(route.get(wpIndex));
        double nx = next.x - pos.x;
        double nz = next.z - pos.z;
        double nl = Math.sqrt(nx * nx + nz * nz);
        if (nl < 1.0E-3) return dir;
        nx /= nl;
        nz /= nl;
        // Cruise (Tomahawk): circles over the target until the attack order comes from the laptop (or fuel runs low).
        loitering = false;
        if (loiterAllowed && !strikeConfirmed && role == ROLE_MISSILE && lastLeg && horiz < 110.0) {
            loitering = true;
            if (++loiterTicks > 20 * 90) strikeConfirmed = true;
            double rx = (pos.x - aim.x) / Math.max(1.0, horiz);
            double rz = (pos.z - aim.z) / Math.max(1.0, horiz);
            double tx = -rz;
            double tz = rx;
            double pull = MathHelper.clamp((horiz - 45.0) / 25.0, -1.0, 1.5);
            double ox = tx - rx * pull;
            double oz = tz - rz * pull;
            double hl = Math.max(1.0E-3, Math.sqrt(ox * ox + oz * oz));
            int ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(pos.x), MathHelper.floor(pos.z));
            double dy = MathHelper.clamp(Math.max(ground, aim.y) + 24.0 - pos.y, -4.0, 6.0);
            return new Vec3d(ox / hl * 16.0, dy, oz / hl * 16.0).normalize();
        }
        if (tier == MissileTier.SUPERSONIC) return smartCruise(world, pos, nx, nz, speed, lastLeg, horiz);
        if (tier.profile == MissileTier.Profile.CRUISE) {
            int terrain = Integer.MIN_VALUE;
            double reachK = Math.max(1.0, speed / 2.2); // faster missiles look further ahead
            for (int k : new int[]{0, 6, 14, 24, 36, 48, 64}) {
                int x = MathHelper.floor(pos.x + nx * k * reachK);
                int z = MathHelper.floor(pos.z + nz * k * reachK);
                terrain = Math.max(terrain, world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z));
            }
            double cruiseH = tier.extra.cruiseHeight();
            double desiredY = terrain + cruiseH;
            if (lastLeg && horiz < Math.max(70.0, speed * 16.0)) desiredY = Math.max(desiredY, terrain + (cruiseH < 6.0 ? 10.0 : 20.0)); // pop-up before the dive
            double dy = MathHelper.clamp(desiredY - pos.y, -5.0, 9.0);
            return new Vec3d(nx * 16.0, dy, nz * 16.0).normalize();
        }
        // Ballistic arc: steer toward the point of the planned arc a little ahead of us.
        double look = Math.max(24.0, speed * 10.0);
        double s = MathHelper.clamp(1.0 - remainingGround(pos) / totalDist, 0.0, 1.0);
        double sAhead = MathHelper.clamp(s + look / totalDist, 0.0, 1.0);
        double desiredY = Math.min(profileY(sAhead), world.getTopYInclusive() + 380.0);
        return new Vec3d(nx * look, desiredY - pos.y, nz * look).normalize();
    }

    /** Height the supersonic missile keeps over the ground, hills, trees and buildings. */
    private static final double SMART_CLEARANCE = 8.0;
    /** Headings it may take to fly around an obstacle instead of over it (radians off the target bearing). */
    private static final double[] SMART_HEADINGS = {0.0, -0.3, 0.3, -0.6, 0.6};

    /**
     * 0.5 patch: terrain-following radar for the supersonic cruise missile. Every tick it scans the next ~3 s of
     * ground (every 4 blocks, a 5-block-wide corridor) along five headings, works out how steeply it would have to
     * climb to clear everything with {@link #SMART_CLEARANCE} blocks to spare, and picks the cheapest way: straight
     * over a low hill, or around a mountain or a tall building. Between obstacles it drops back down to skim the
     * ground. It only stops avoiding things in the terminal dive, where it goes through walls into the target.
     */
    private Vec3d smartCruise(ServerWorld world, Vec3d pos, double nx, double nz, double speed, boolean lastLeg, double horiz) {
        double bearing = Math.atan2(nz, nx);
        double look = MathHelper.clamp(speed * 32.0, 64.0, 200.0);
        double near = Math.max(28.0, speed * 7.0);
        int bottom = world.getBottomY();
        double bestCost = Double.MAX_VALUE;
        double bestOff = 0.0;
        double bestClimb = 0.0;
        double bestNear = pos.y - SMART_CLEARANCE;
        for (double off : SMART_HEADINGS) {
            double a = bearing + off;
            double cx = Math.cos(a);
            double cz = Math.sin(a);
            double climb = -1.0;          // steepest climb needed (radians), -1 = nothing above us
            double nearTop = bottom;      // highest ground within the next few ticks
            int unknown = 0;
            int samples = 0;
            for (double d = 4.0; d <= look; d += 4.0) {
                samples++;
                int top = bottom;
                for (double lat = -2.5; lat <= 2.5; lat += 2.5) {
                    int x = MathHelper.floor(pos.x + cx * d - cz * lat);
                    int z = MathHelper.floor(pos.z + cz * d + cx * lat);
                    top = Math.max(top, world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z));
                }
                if (top <= bottom) { // not loaded: unknown ground
                    unknown++;
                    continue;
                }
                double need = top + SMART_CLEARANCE;
                if (d <= near * 1.5) nearTop = Math.max(nearTop, top);
                if (need > pos.y) climb = Math.max(climb, Math.atan2(need - pos.y, Math.max(d, near * 0.6)));
            }
            double climbDeg = climb < 0.0 ? 0.0 : Math.toDegrees(climb);
            double cost = Math.max(0.0, climbDeg - 6.0) + Math.abs(Math.toDegrees(off)) * 0.35;
            if (off != 0.0 && unknown * 4 > samples) cost += 25.0; // never dodge into terrain we can't see
            // don't flip from one side to the other every tick
            if (Math.signum(off) != 0.0 && Math.signum(off) != Math.signum(avoidOff) && avoidOff != 0.0) cost += 6.0;
            if (cost < bestCost) {
                bestCost = cost;
                bestOff = off;
                bestClimb = climb;
                bestNear = nearTop;
            }
        }
        avoidOff = bestOff;
        // height to come back down to between obstacles; pop up before the final dive onto the target
        double floor = bestNear > bottom ? bestNear + SMART_CLEARANCE : pos.y;
        if (lastLeg && horiz < Math.max(70.0, speed * 16.0)) floor = Math.max(floor, bestNear + 18.0);
        double descend = Math.atan2(floor - pos.y, near);
        double angle = bestClimb >= 0.0 ? Math.max(bestClimb + Math.toRadians(3.0), descend) : descend;
        angle = MathHelper.clamp(angle, Math.toRadians(-28.0), Math.toRadians(65.0));
        double a = bearing + bestOff;
        return new Vec3d(Math.cos(a) * Math.cos(angle), Math.sin(angle), Math.sin(a) * Math.cos(angle)).normalize();
    }

    /** Planned height of the arc at fraction s (0 = launch, 1 = impact). */
    private double profileY(double s) {
        double sa = 0.5;
        if (s <= sa) {
            double u = s / sa;
            return launch.y + (apexY - launch.y) * (1.0 - (1.0 - u) * (1.0 - u));
        }
        double u = (s - sa) / (1.0 - sa);
        return apexY - (apexY - aim.y) * Math.pow(u, 2.2);
    }

    private double remainingGround(Vec3d pos) {
        double sum = 0;
        double px = pos.x;
        double pz = pos.z;
        for (int i = wpIndex; i < route.size(); i++) {
            BlockPos wp = route.get(i);
            sum += Math.hypot(wp.getX() + 0.5 - px, wp.getZ() + 0.5 - pz);
            px = wp.getX() + 0.5;
            pz = wp.getZ() + 0.5;
        }
        return sum + Math.hypot(aim.x - px, aim.z - pz);
    }

    private void updateTracked(MissileTier tier, Vec3d pos, Vec3d nose, double speed) {
        int f = 0;
        if (!engineFailed() && !coasting && role == ROLE_MISSILE) f |= FLAG_ENGINE;
        if (loitering) f |= FLAG_LOITER;
        if (role == ROLE_DECOY) f |= FLAG_DECOY;
        if (role == ROLE_RV) f |= FLAG_RV;
        if (homing != null) f |= FLAG_HOMING;
        if (!engineFailed() && flightTicks < ignitionTick(tier) && role == ROLE_MISSILE) f |= FLAG_BOOST;
        int ignAt = ignitionTick(tier);
        if (!engineFailed() && flightTicks >= ignAt && flightTicks < ignAt + MAIN_BURST_TICKS) f |= FLAG_MAIN_BURST;
        if (terminal || locked) f |= FLAG_TERMINAL;
        if (inWater) f |= FLAG_WATER;
        if (failed) f |= FLAG_FAILED;
        if (this.dataTracker.get(FLAGS) != f) this.dataTracker.set(FLAGS, f);

        double path;
        if (terminal || locked || engineFailed()) {
            path = nose.distanceTo(aim);
        } else {
            double ground = remainingGround(pos);
            path = ground * (tier.profile == MissileTier.Profile.BALLISTIC ? 1.25 : 1.05) + Math.max(0.0, pos.y - aim.y) * 0.3;
        }
        double v = Math.max(0.6, (speed + topSpeed(tier, pos.y)) * 0.5);
        eta = (int) Math.min(20 * 60 * 10, path / v);
        if (this.dataTracker.get(ETA) != eta) this.dataTracker.set(ETA, eta);
    }

    private void orient(Vec3d d) {
        if (Math.abs(d.x) + Math.abs(d.z) > 1.0E-3) {
            this.setYaw((float) (MathHelper.atan2(-d.x, d.z) * (180.0 / Math.PI)));
        }
        this.setPitch((float) (-Math.asin(MathHelper.clamp(d.y, -1.0, 1.0)) * (180.0 / Math.PI)));
    }

    // ------------------------------------------------------------------ malfunctions & staging

    private void checkMalfunction(ServerWorld world, Vec3d pos, Vec3d dir) {
        if (malfunction == 0 || failed || flightTicks < failAt) return;
        failed = true;
        Random r = world.getRandom();
        if (malfunction == 1) {
            Fx.soundAround(world, pos, ModSounds.ENGINE_FAIL, 320, 1.0f, 1.0f);
            for (int i = 0; i < 16; i++) {
                Fx.particles(world, ModParticles.SMOKE_DARK, pos.x, pos.y, pos.z, 0, r.nextGaussian() * 0.15, r.nextGaussian() * 0.15,
                        r.nextGaussian() * 0.15, 1.0, 512, true);
            }
        } else {
            double a = r.nextDouble() * Math.PI * 2;
            double off = 25.0 + r.nextDouble() * 45.0;
            aim = aim.add(Math.cos(a) * off, 0, Math.sin(a) * off);
        }
    }

    private Vec3d stage(ServerWorld world, MissileTier tier, Vec3d pos, Vec3d dir, Vec3d vel) {
        int drop = Math.min(tier.stageDrop, tier.segments - 1);
        SpentStageEntity spent = new SpentStageEntity(ModEntities.SPENT_STAGE, world);
        spent.setup(tier.renderKind, drop, getYaw(), getPitch());
        spent.setPosition(pos.x, pos.y, pos.z);
        Random r = world.getRandom();
        spent.setVelocity(vel.multiply(0.55).add(r.nextGaussian() * 0.06, -0.05, r.nextGaussian() * 0.06));
        world.spawnEntity(spent);
        this.dataTracker.set(SEG_START, drop);
        Vec3d np = pos.add(dir.multiply(drop));
        this.setPosition(np.x, np.y, np.z);
        Fx.soundAround(world, np, ModSounds.STAGE_SEP, 360, 1.0f, tier.huge() ? 0.8f : 1.0f);
        for (int i = 0; i < 10; i++) {
            Fx.particles(world, ModParticles.SMOKE_LIGHT, np.x, np.y, np.z, 0, r.nextGaussian() * 0.2, r.nextGaussian() * 0.2,
                    r.nextGaussian() * 0.2, 1.0, 512, true);
        }
        return np;
    }

    private void sonicCrack(ServerWorld world, Vec3d nose) {
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (cracked.contains(p.getUuid())) continue;
            double d = Math.sqrt(p.squaredDistanceTo(nose));
            if (d > 120) continue;
            cracked.add(p.getUuid());
            float vol = (float) MathHelper.clamp(1.1 - d / 140.0, 0.3, 1.0);
            Fx.soundFrom(p, ModSounds.SONIC_CRACK, nose, vol, 0.9f + p.getRandom().nextFloat() * 0.2f);
            Fx.shake(p, (float) (0.25 * (1.0 - d / 120.0)), 8);
        }
    }

    // ------------------------------------------------------------------ perforator

    private void startPenetration(ServerWorld world, BlockHitResult hit, Vec3d dir, MissileTier tier) {
        penetrating = true;
        penetrationLeft = tier.special;
        penDir = dir.y > -0.45 ? new Vec3d(dir.x, -0.6, dir.z).normalize() : dir;
        BlockPos bp = hit.getBlockPos();
        entryState = world.getBlockState(bp);
        if (entryState.isAir()) entryState = Blocks.DIRT.getDefaultState();
        entryPoint = hit.getPos();
        setVelocity(penDir.multiply(0.8));
        Vec3d e = entryPoint;
        Random r = world.getRandom();
        // Big burst of debris in the colour of the block it went into.
        BlockStateParticleEffect chunks = new BlockStateParticleEffect(ParticleTypes.BLOCK, entryState);
        for (int i = 0; i < 160; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double up = 0.4 + r.nextDouble() * 1.3;
            double out = 0.3 + r.nextDouble() * 0.9;
            Fx.particles(world, chunks, e.x, e.y + 0.3, e.z, 0, Math.cos(a) * out, up, Math.sin(a) * out, 1.0, 256, true);
        }
        Fx.particles(world, new BlockStateParticleEffect(ParticleTypes.DUST_PILLAR, entryState), e.x, e.y + 0.3, e.z, 120, 1.5, 0.4, 1.5, 0.6, 256, true);
        Fx.particles(world, ModParticles.DUST_CLOUD, e.x, e.y + 0.5, e.z, 24, 1.2, 0.4, 1.2, 0.15, 256, true);
        Fx.soundAround(world, e, ModSounds.PENETRATE, 220, 1.0f, 1.0f);
        Fx.shakeAround(world, e, 64, 0.6f, 25);
        // Bore the entry hole right away so the missile visibly goes INTO the ground.
        BlockPos hole = BlockPos.ofFloored(e);
        if (com.ballisticops.ServerConfig.blockDamage()) for (BlockPos q : BlockPos.iterate(hole.add(-1, -1, -1), hole.add(1, 0, 1))) {
            BlockState qs = world.getBlockState(q);
            if (!qs.isAir() && qs.getHardness(world, q) >= 0 && qs.getHardness(world, q) < 30 && !qs.hasBlockEntity()) {
                world.setBlockState(q, Blocks.AIR.getDefaultState(), net.minecraft.block.Block.NOTIFY_LISTENERS);
            }
        }
    }

    private void tickPenetration(ServerWorld world, MissileTier tier, Vec3d pos) {
        penTicks++;
        Vec3d next = pos.add(penDir.multiply(0.8));
        Vec3d nose = next.add(penDir.multiply(length()));
        BlockPos np = BlockPos.ofFloored(nose);
        BlockState s = world.getBlockState(np);
        if (s.getHardness(world, np) < 0) {
            detonate(world, np);
            return;
        }
        penetrationLeft -= 0.8 * penetrationCost(world, np, s);
        // Bore a narrow shaft behind the warhead.
        if (com.ballisticops.ServerConfig.blockDamage()) for (BlockPos q : BlockPos.iterate(np.add(-1, -1, -1), np.add(1, 1, 1))) {
            if (q.getManhattanDistance(np) > 1) continue;
            BlockState qs = world.getBlockState(q);
            if (!qs.isAir() && qs.getHardness(world, q) >= 0 && qs.getHardness(world, q) < 30 && !qs.hasBlockEntity()) {
                world.setBlockState(q, Blocks.AIR.getDefaultState(), net.minecraft.block.Block.NOTIFY_LISTENERS);
            }
        }
        if (entryPoint != null && penTicks % 2 == 0) {
            Random r = world.getRandom();
            BlockStateParticleEffect chunks = new BlockStateParticleEffect(ParticleTypes.BLOCK, entryState);
            for (int i = 0; i < 20; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                Fx.particles(world, chunks, entryPoint.x, entryPoint.y + 0.3, entryPoint.z, 0,
                        Math.cos(a) * 0.4, 0.5 + r.nextDouble() * 0.6, Math.sin(a) * 0.4, 1.0, 192, false);
            }
            Fx.particles(world, ModParticles.DUST_CLOUD, entryPoint.x, entryPoint.y + 0.6, entryPoint.z, 1, 0.4, 0.2, 0.4, 0.05, 192, false);
            if (penTicks % 10 == 0) Fx.shakeAround(world, entryPoint, 40, 0.3f, 12);
        }
        if (penetrationLeft <= 0 || penTicks > 70 || next.y < world.getBottomY() + 3) {
            detonate(world, np);
            return;
        }
        setPosition(next.x, next.y, next.z);
        if (penTicks % 2 == 0) Tracking.broadcast(world, this);
    }

    private static double penetrationCost(ServerWorld world, BlockPos p, BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty()) return 0.2;
        float hardness = s.getHardness(world, p);
        float res = s.getBlock().getBlastResistance();
        if (res >= 600f) return 6.0;
        if (res >= 15f) return 3.0;
        if (hardness <= 0.8f) return 0.5;
        if (hardness <= 2.0f) return 1.0;
        if (hardness <= 4.0f) return 1.5;
        return 2.0;
    }

    // ------------------------------------------------------------------ cluster

    private void burst(ServerWorld world, Vec3d at, Vec3d vel, MissileTier tier) {
        Random r = world.getRandom();
        // Real cluster warheads spread their submunitions in an even footprint around the aim point.
        // Each bomblet gets the exact throw it needs (its own gravity and drag are simulated) to land on a
        // point of a sunflower pattern, so the centre of the strike always gets about the same punishment.
        int n = tier.special;
        double radius = CLUSTER_FOOTPRINT;
        double golden = Math.PI * (3.0 - Math.sqrt(5.0));
        double rot = r.nextDouble() * Math.PI * 2.0;
        Vec3d centre = aim != null ? aim : at;
        for (int i = 0; i < n; i++) {
            double rr = Math.max(0.0, radius * Math.sqrt((i + 0.5) / n) + r.nextGaussian() * 0.6);
            double a = i * golden + rot + r.nextGaussian() * 0.08;
            double tx = centre.x + Math.cos(a) * rr;
            double tz = centre.z + Math.sin(a) * rr;
            int ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(tx), MathHelper.floor(tz));
            double vy0 = Math.min(0.0, vel.y * 0.25) + r.nextDouble() * 0.08;
            double y = at.y;
            double vy = vy0;
            int ticks = 0;
            while (y > ground && ticks < 190) {
                vy = (vy - 0.05) * 0.99;
                y += vy;
                ticks++;
            }
            ticks = Math.max(1, ticks);
            double reach = 0.99 * (1.0 - Math.pow(0.99, ticks)) / 0.01;
            BombletEntity b = new BombletEntity(ModEntities.BOMBLET, world);
            b.setPosition(at.x, at.y, at.z);
            b.setVelocity(new Vec3d((tx - at.x) / reach, vy0, (tz - at.z) / reach));
            world.spawnEntity(b);
        }
        ImpactManager.clusterBurst(world, at);
        releaseChunks(world);
        this.discard();
    }

    // ------------------------------------------------------------------ interception

    /** Hit by an interceptor. @return true if the missile was destroyed. */
    public boolean intercept(ServerWorld world) {
        hits++;
        Vec3d p = new Vec3d(getX(), getY(), getZ());
        if (hits < getTier().interceptHits) {
            Fx.particles(world, ParticleTypes.LAVA, p.x, p.y, p.z, 20, 0.5, 0.5, 0.5, 0.0, 256, true);
            Fx.particles(world, ModParticles.SMOKE_DARK, p.x, p.y, p.z, 6, 0.5, 0.5, 0.5, 0.05, 256, true);
            return false;
        }
        Tracking.markIntercepted(world, getId());
        ImpactManager.missileDestroyed(world, p, getTier());
        releaseChunks(world);
        this.discard();
        return true;
    }

    // ------------------------------------------------------------------ chunk loading

    public long lastServerTick() {
        return lastServerTick;
    }

    /**
     * Force-loads the chunks the missile is in and the next ~3 seconds of its path (plus the target area), so the
     * terrain is ready long before it gets there and it keeps flying at full speed far from players.
     * Low cruise missiles also get the chunks beside their path, which their terrain-avoidance looks at.
     */
    private void keepChunksLoaded(ServerWorld world, Vec3d pos, Vec3d dir) {
        LongOpenHashSet want = new LongOpenHashSet();
        double sp = getVelocity().length();
        int reach = (int) MathHelper.clamp(sp * 60.0, 96.0, 480.0);
        Vec3d flat = new Vec3d(dir.x, 0.0, dir.z);
        Vec3d side = flat.lengthSquared() > 1.0E-4 ? new Vec3d(-flat.z, 0.0, flat.x).normalize() : Vec3d.ZERO;
        boolean wide = getTier().profile == MissileTier.Profile.CRUISE;
        for (int s = 0; s <= reach; s += 12) {
            Vec3d q = pos.add(dir.multiply(s));
            want.add(pack(MathHelper.floor(q.x) >> 4, MathHelper.floor(q.z) >> 4));
            if (wide && s <= 200) {
                for (int o : new int[]{-28, 28}) {
                    Vec3d w = q.add(side.multiply(o));
                    want.add(pack(MathHelper.floor(w.x) >> 4, MathHelper.floor(w.z) >> 4));
                }
            }
        }
        if (aim != null) {
            int ax = MathHelper.floor(aim.x) >> 4;
            int az = MathHelper.floor(aim.z) >> 4;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) want.add(pack(ax + dx, az + dz));
        }
        LongIterator add = want.iterator();
        // re-assert now and then: another missile (MIRV warheads, decoys) may have released a shared chunk
        boolean refresh = flightTicks % 10 == 0;
        while (add.hasNext()) {
            long k = add.nextLong();
            if (forcedChunks.add(k) || refresh) world.setChunkForced(unpackX(k), unpackZ(k), true);
        }
        LongIterator old = forcedChunks.iterator();
        while (old.hasNext()) {
            long k = old.nextLong();
            if (!want.contains(k)) {
                world.setChunkForced(unpackX(k), unpackZ(k), false);
                old.remove();
            }
        }
    }

    private void releaseChunks(ServerWorld world) {
        LongIterator it = forcedChunks.iterator();
        while (it.hasNext()) {
            long k = it.nextLong();
            world.setChunkForced(unpackX(k), unpackZ(k), false);
        }
        forcedChunks.clear();
    }

    private static long pack(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static int unpackX(long k) {
        return (int) (k >> 32);
    }

    private static int unpackZ(long k) {
        return (int) k;
    }

    private void detonate(ServerWorld world, BlockPos impact) {
        releaseChunks(world);
        if (role == ROLE_DECOY) {
            decoyImpact(world, Vec3d.ofCenter(impact));
            return;
        }
        // MIRV warheads are smaller than the whole MK3 warhead (but there are six of them)
        MissileTier t = role == ROLE_RV ? MissileTier.TEMPEST : getTier();
        ImpactManager.detonate(world, impact, t, entryPoint, padPos, getVelocity().length());
        this.discard();
    }

    // ------------------------------------------------------------------ 0.5 abilities

    /** MK3 (Peacekeeper): the bus opens over the target area and six re-entry vehicles fall on a ring around it. */
    private void releaseWarheads(ServerWorld world, MissileTier tier, Vec3d pos, Vec3d vel) {
        released = true;
        Random r = world.getRandom();
        double rot = r.nextDouble() * Math.PI * 2;
        MissileEntity first = null;
        for (int i = 0; i < 6; i++) {
            Vec3d a;
            if (i == 0) {
                a = aim;
            } else {
                double ang = rot + (i - 1) * Math.PI * 2 / 5;
                double rad = 30 + r.nextDouble() * 10;
                a = new Vec3d(aim.x + Math.cos(ang) * rad, aim.y, aim.z + Math.sin(ang) * rad);
                int ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(a.x), MathHelper.floor(a.z));
                a = new Vec3d(a.x, ground, a.z);
            }
            Vec3d kick = new Vec3d(r.nextGaussian() * 0.12, 0, r.nextGaussian() * 0.12);
            MissileEntity rv = child(world, ROLE_RV, a, vel.multiply(0.92).add(kick));
            world.spawnEntity(rv);
            if (first == null) first = rv;
        }
        Fx.soundAround(world, pos, ModSounds.STAGE_SEP, 700, 1.0f, 0.7f);
        for (int i = 0; i < 24; i++) {
            Fx.particles(world, ModParticles.SMOKE_LIGHT, pos.x, pos.y, pos.z, 0, r.nextGaussian() * 0.25, r.nextGaussian() * 0.25,
                    r.nextGaussian() * 0.25, 1.0, 900, true);
        }
        if (padPos != null && first != null && world.getBlockEntity(padPos) instanceof com.ballisticops.block.LaunchPadBlockEntity pad) {
            pad.trackMissile(first.getUuid());
        }
        releaseChunks(world);
        this.discard();
    }

    /** Tactical (Iskander): throws out three radar decoys that fly alongside and draw the interceptors. */
    private void releaseDecoys(ServerWorld world, Vec3d pos, Vec3d vel) {
        released = true;
        Random r = world.getRandom();
        Vec3d side = vel.crossProduct(new Vec3d(0, 1, 0));
        side = side.lengthSquared() < 1.0E-6 ? new Vec3d(1, 0, 0) : side.normalize();
        for (int i = 0; i < 3; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double rad = 14 + r.nextDouble() * 16;
            Vec3d a = new Vec3d(aim.x + Math.cos(ang) * rad, aim.y, aim.z + Math.sin(ang) * rad);
            Vec3d kick = side.multiply((i - 1) * 0.35 + r.nextGaussian() * 0.1).add(0, r.nextGaussian() * 0.08, 0);
            world.spawnEntity(child(world, ROLE_DECOY, a, vel.add(kick)));
        }
        Fx.soundAround(world, pos, ModSounds.VAPOR_VENT, 400, 0.8f, 1.5f);
        for (int i = 0; i < 12; i++) {
            Fx.particles(world, ModParticles.SPARK, pos.x, pos.y, pos.z, 0, r.nextGaussian() * 0.4, r.nextGaussian() * 0.4,
                    r.nextGaussian() * 0.4, 1.0, 600, true);
        }
    }

    private void decoyImpact(ServerWorld world, Vec3d p) {
        releaseChunks(world);
        Fx.soundAround(world, p, ModSounds.BOMBLET, 160, 0.7f, 1.3f);
        Fx.particles(world, ModParticles.DUST_CLOUD, p.x, p.y + 0.5, p.z, 6, 0.6, 0.3, 0.6, 0.05, 256, true);
        Fx.particles(world, ModParticles.SMOKE_LIGHT, p.x, p.y + 0.5, p.z, 4, 0.4, 0.3, 0.4, 0.03, 256, true);
        this.discard();
    }

    /** MK2 (Pershing II): radar seeker in the nose locks onto the closest moving thing near the aim point. */
    private void radarSeeker(ServerWorld world, Vec3d pos, Vec3d dir) {
        if (homing != null) {
            Entity e = world.getEntity(homing);
            if (e == null || !e.isAlive() || e.squaredDistanceTo(aim) > 70 * 70) {
                homing = null;
                return;
            }
            double speed = Math.max(1.0, getVelocity().length());
            double tgo = Math.min(30.0, pos.distanceTo(new Vec3d(e.getX(), e.getY(), e.getZ())) / speed);
            Vec3d ev = new Vec3d(e.getX() - e.lastX, e.getY() - e.lastY, e.getZ() - e.lastZ);
            aim = new Vec3d(e.getX() + ev.x * tgo, e.getY() + 0.3, e.getZ() + ev.z * tgo);
            target = BlockPos.ofFloored(aim);
            if (e instanceof ServerPlayerEntity p && flightTicks % 8 == 0) {
                Fx.soundFrom(p, ModSounds.LINK_BEEP, pos, 1.0f, 1.8f);
                Fx.actionBar(p, net.minecraft.text.Text.literal("⚠ MISSILE LOCK - MOVE!").formatted(net.minecraft.util.Formatting.RED,
                        net.minecraft.util.Formatting.BOLD));
            }
            return;
        }
        if (dir.y > -0.1 || remainingGround(pos) > 170 || ++homingScan % 5 != 0) return;
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        Box zone = new Box(aim.x - 40, aim.y - 30, aim.z - 40, aim.x + 40, aim.y + 40, aim.z + 40);
        for (Entity e : world.getOtherEntities(this, zone, x -> x.isAlive() && !(x instanceof MissileEntity))) {
            boolean vehicle = e instanceof com.ballisticops.vehicle.LauncherTruckEntity
                    || e instanceof net.minecraft.entity.vehicle.AbstractBoatEntity
                    || e instanceof net.minecraft.entity.vehicle.AbstractMinecartEntity;
            if (!(e instanceof LivingEntity) && !vehicle) continue;
            if (e instanceof ServerPlayerEntity p && (p.isCreative() || p.isSpectator())) continue;
            double moved = Math.hypot(e.getX() - e.lastX, e.getZ() - e.lastZ) + e.getVelocity().horizontalLength();
            if (moved < 0.03 && !vehicle) continue;
            double score = Math.hypot(e.getX() - aim.x, e.getZ() - aim.z) - (vehicle ? 15 : 0) - (e instanceof ServerPlayerEntity ? 8 : 0);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        if (best != null) {
            homing = best.getUuid();
            Fx.soundAround(world, pos, ModSounds.RADAR_PING, 300, 1.0f, 1.6f);
        }
    }

    /** Supersonic: kinetic energy smashes a hole through the wall; it blows up a few blocks further in. */
    private boolean smashWall(ServerWorld world, BlockHitResult hit, Vec3d dir) {
        if (wallBudget <= 0) return false;
        BlockPos c = hit.getBlockPos();
        BlockState first = world.getBlockState(c);
        if (first.getHardness(world, c) < 0 || first.getBlock().getBlastResistance() > 600) return false;
        Vec3d side = dir.crossProduct(new Vec3d(0, 1, 0));
        side = side.lengthSquared() < 1.0E-6 ? new Vec3d(1, 0, 0) : side.normalize();
        Vec3d up = side.crossProduct(dir).normalize();
        double cost = 0;
        Vec3d at = hit.getPos();
        for (int d = 0; d < 2; d++) {
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    BlockPos p = BlockPos.ofFloored(at.add(dir.multiply(0.5 + d)).add(side.multiply(a)).add(up.multiply(b)));
                    BlockState s = world.getBlockState(p);
                    if (s.isAir() || !s.getFluidState().isEmpty()) continue;
                    float h = s.getHardness(world, p);
                    if (h < 0 || s.getBlock().getBlastResistance() > 600) continue;
                    world.breakBlock(p, false);
                    cost += MathHelper.clamp(h / 2.0, 0.3, 3.0);
                }
            }
        }
        wallBudget -= Math.max(1.0, cost);
        fusePoint = at.add(dir.multiply(3.5));
        Fx.soundAround(world, at, ModSounds.PENETRATE, 200, 1.0f, 1.2f);
        Fx.particles(world, new BlockStateParticleEffect(ParticleTypes.BLOCK, first), at.x, at.y, at.z, 60, 0.8, 0.8, 0.8, 0.6, 256, true);
        Fx.particles(world, ModParticles.DUST_CLOUD, at.x, at.y, at.z, 8, 0.6, 0.6, 0.6, 0.15, 256, true);
        return true;
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (this.getEntityWorld() instanceof ServerWorld world) {
            releaseChunks(world);
            Tracking.removed(world, this);
        }
        super.remove(reason);
    }
}
