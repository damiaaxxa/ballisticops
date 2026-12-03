package com.ballisticops.block;

import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.network.PadInfo;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModDamage;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class LaunchPadBlockEntity extends BlockEntity implements software.bernie.geckolib.animatable.GeoBlockEntity {
    // 0.6: drawn by GeckoLib
    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache geoCache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(software.bernie.geckolib.animatable.manager.AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    @Override
    public net.minecraft.network.packet.Packet<net.minecraft.network.listener.ClientPlayPacketListener> toUpdatePacket() {
        return net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public net.minecraft.nbt.NbtCompound toInitialChunkDataNbt(net.minecraft.registry.RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }

    /** Sends the new state to the clients (for the model). */
    protected void syncClients() {
        markDirty();
        if (world != null && !world.isClient()) world.updateListeners(pos, getCachedState(), getCachedState(), 3);
    }

    public static final int COUNTDOWN_TICKS = 200; // 0.6: 10 seconds, with the launch control's voice
    public static final int POST_LAUNCH_TICKS = 160;
    public static final int MAX_WAYPOINTS = 8;
    /** How far (blocks, horizontally from the pad center) a Fuel Tank may stand. */
    public static final int TANK_REACH = 5;
    public static final int SILO_DEPTH = 48;

    public int tier = -1;
    public BlockPos target;
    public int countdown = -1;
    public int postLaunch = 0;
    private int scheduled = 0;
    private int fuel = 0;
    private int fueling = 0;
    private int fuelingTotal = 1;
    private boolean hatchesOpen = false;
    private boolean chunkForced = false;
    private final List<BlockPos> route = new ArrayList<>();
    private UUID lastMissile;

    public LaunchPadBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAUNCH_PAD, pos, state);
    }

    public MissileTier loaded() {
        return MissileTier.byIndex(tier);
    }

    public boolean fueled() {
        MissileTier t = loaded();
        return t != null && fuel >= t.fuel;
    }

    public void resetFuel() {
        fuel = 0;
        fueling = 0;
        markDirty();
    }

    /** 0..100 */
    public int fuelPercent() {
        MissileTier t = loaded();
        if (t == null) return 0;
        if (fueled()) return 100;
        if (fueling > 0) return (int) (100.0 * (fuelingTotal - fueling) / fuelingTotal);
        return 0;
    }

    public int scheduledTicks() {
        return scheduled;
    }

    public int status() {
        if (countdown >= 0) return PadInfo.COUNTDOWN;
        if (scheduled > 0) return PadInfo.SCHEDULED;
        if (postLaunch > 0) return PadInfo.LAUNCHED;
        if (tier < 0) return PadInfo.EMPTY;
        if (fueling > 0) return PadInfo.FUELING;
        if (!fueled()) return PadInfo.NO_FUEL;
        if (target == null) return PadInfo.NO_TARGET;
        return PadInfo.READY;
    }

    public List<BlockPos> route() {
        return route;
    }

    public void setRoute(List<BlockPos> waypoints) {
        route.clear();
        route.addAll(waypoints);
        markDirty();
    }

    /** Ground distance the missile would fly (through the waypoints) to reach the target. */
    public double plannedDistance(BlockPos t) {
        double sum = 0;
        double px = getPos().getX() + 0.5;
        double pz = getPos().getZ() + 0.5;
        for (BlockPos wp : route) {
            sum += Math.hypot(wp.getX() + 0.5 - px, wp.getZ() + 0.5 - pz);
            px = wp.getX() + 0.5;
            pz = wp.getZ() + 0.5;
        }
        return sum + Math.hypot(t.getX() + 0.5 - px, t.getZ() + 0.5 - pz);
    }

    /** Follow another entity as "the missile of this pad" (e.g. the MK3 warheads after the bus opens). */
    public void trackMissile(UUID id) {
        lastMissile = id;
        markDirty();
    }

    /** The missile launched from here, while it is still flying; null otherwise. */
    public MissileEntity missile(ServerWorld world) {
        if (lastMissile == null) return null;
        Entity e = world.getEntity(lastMissile);
        return e instanceof MissileEntity m && m.isAlive() ? m : null;
    }

    /** Network id of the last missile launched from here, while it is still flying; -1 otherwise. */
    public int missileEntityId(ServerWorld world) {
        MissileEntity m = missile(world);
        return m != null ? m.getId() : -1;
    }

    public Text describe() {
        MissileTier t = loaded();
        String payload = t == null ? "empty" : t.displayName;
        String tgt = target == null ? "not set" : target.getX() + " " + target.getY() + " " + target.getZ();
        String rt = route.isEmpty() ? "direct" : route.size() + " waypoints";
        String fl = t == null ? "-" : fueled() ? "full" : fueling > 0 ? fuelPercent() + "%" : "EMPTY (needs a Fuel Tank)";
        return Text.literal("Launch Pad | Payload: " + payload + " | Fuel: " + fl + " | Target: " + tgt + " | Route: " + rt)
                .formatted(Formatting.AQUA);
    }

    public void setTarget(BlockPos t) {
        target = t.toImmutable();
        markDirty();
    }

    public boolean startCountdown(ServerWorld world) {
        if (status() != PadInfo.READY) return false;
        countdown = COUNTDOWN_TICKS;
        forceChunk(world, true);
        beginSequence(world);
        markDirty();
        return true;
    }

    /** Starts the countdown after a delay (scheduled launches and salvos). */
    public boolean schedule(ServerWorld world, int delayTicks) {
        if (delayTicks <= 0) return startCountdown(world);
        if (status() != PadInfo.READY) return false;
        scheduled = delayTicks;
        forceChunk(world, true);
        markDirty();
        return true;
    }

    public void abortCountdown(ServerWorld world) {
        if (countdown < 0 && scheduled <= 0) return;
        boolean wasCounting = countdown >= 0;
        countdown = -1;
        scheduled = 0;
        forceChunk(world, false);
        setHatches(world, false);
        markDirty();
        syncClients();
        if (wasCounting) {
            com.ballisticops.util.RadarVoice.sayAt(world, center().add(0, 1, 0), 0, com.ballisticops.util.RadarVoice.ABORT, VOICE_RANGE);
            Vec3d c = center();
            Text text = Text.literal("Launch sequence aborted").formatted(Formatting.GOLD);
            for (net.minecraft.server.network.ServerPlayerEntity p : world.getPlayers()) {
                if (p.squaredDistanceTo(c.x, c.y, c.z) < 48 * 48) Fx.actionBar(p, text);
            }
        }
    }

    public void shutdown(ServerWorld world) {
        countdown = -1;
        scheduled = 0;
        postLaunch = 0;
        forceChunk(world, false);
    }

    private void forceChunk(ServerWorld world, boolean on) {
        if (on == chunkForced) return;
        chunkForced = on;
        world.setChunkForced(getPos().getX() >> 4, getPos().getZ() >> 4, on);
    }

    private Vec3d center() {
        return new Vec3d(getPos().getX() + 0.5, getPos().getY() + 0.5, getPos().getZ() + 0.5);
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        view.putInt("tier", tier);
        view.putInt("countdown", countdown);
        view.putInt("postLaunch", postLaunch);
        view.putInt("scheduled", scheduled);
        view.putInt("fuel", fuel);
        view.putInt("fueling", fueling);
        view.putInt("fuelingTotal", fuelingTotal);
        view.putInt("hatchesOpen", hatchesOpen ? 1 : 0);
        view.putInt("chunkForced", chunkForced ? 1 : 0);
        if (target != null) view.put("target", BlockPos.CODEC, target);
        view.put("route", BlockPos.CODEC.listOf(), new ArrayList<>(route));
        if (lastMissile != null) view.put("lastMissile", Codec.STRING, lastMissile.toString());
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        tier = view.getInt("tier", -1);
        countdown = view.getInt("countdown", -1);
        clientCountdown = countdown;
        clientSyncTime = world != null ? world.getTime() : -1L;
        postLaunch = view.getInt("postLaunch", 0);
        scheduled = view.getInt("scheduled", 0);
        fuel = view.getInt("fuel", 0);
        fueling = view.getInt("fueling", 0);
        fuelingTotal = Math.max(1, view.getInt("fuelingTotal", 1));
        hatchesOpen = view.getInt("hatchesOpen", 0) == 1;
        chunkForced = view.getInt("chunkForced", 0) == 1;
        target = view.read("target", BlockPos.CODEC).orElse(null);
        route.clear();
        view.read("route", BlockPos.CODEC.listOf()).ifPresent(route::addAll);
        lastMissile = view.read("lastMissile", Codec.STRING).map(s -> {
            try {
                return UUID.fromString(s);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }).orElse(null);
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, LaunchPadBlockEntity be) {
        if (world instanceof ServerWorld sw) be.tickServer(sw);
    }

    private void tickServer(ServerWorld world) {
        tickFuel(world);
        if (scheduled > 0) {
            scheduled--;
            if (scheduled == 0) {
                if (status() == PadInfo.READY) {
                    countdown = COUNTDOWN_TICKS;
                    beginSequence(world);
                } else {
                    forceChunk(world, false);
                }
            }
            markDirty();
        }
        if (countdown >= 0) {
            MissileTier t = loaded();
            if (t == null || target == null) {
                countdown = -1;
                forceChunk(world, false);
                setHatches(world, false);
                syncClients();
                return;
            }
            Vec3d c = center();
            if (countdown % 20 == 0 && countdown > 0) announce(world, countdown / 20, t);
            cinematic(world, c, t);
            // Umbilicals retract, valves vent the tanks, the turbopumps spool up.
            if (countdown == 90) Fx.soundAround(world, c, ModSounds.HYDRAULICS, 64, 0.9f, 1.0f);
            if (countdown <= 70) steam(world, c, 1.0f - countdown / 70.0f);
            if (countdown == 70) Fx.soundAround(world, c, ModSounds.VAPOR_VENT, 72, 1.0f, 1.0f);
            if (countdown == 30) Fx.soundAround(world, c, ModSounds.ENGINE_SPOOL, 220, 1.0f, enginePitch(t));
            if (countdown <= 60 && countdown % 10 == 0) hurtNearby(world, 4.0, 2.0f, false);
            if (countdown == 0) {
                launch(world, t);
                countdown = -1;
            } else {
                countdown--;
            }
            markDirty();
        }
        if (postLaunch > 0) {
            exhaust(world, POST_LAUNCH_TICKS - postLaunch);
            postLaunch--;
            if (postLaunch == POST_LAUNCH_TICKS - 70) setHatches(world, false);
            if (postLaunch == 0) forceChunk(world, false);
            markDirty();
        }
    }

    private static float enginePitch(MissileTier t) {
        return switch (t) {
            case TITAN, ICBM -> 0.78f;
            case SUPERSONIC -> 1.15f;
            case TEMPEST, PERFORATOR, NAPALM -> 0.92f;
            case CRUISE -> 1.25f;
            default -> 1.08f;
        };
    }

    // ------------------------------------------------------------------ fuel

    private void tickFuel(ServerWorld world) {
        MissileTier t = loaded();
        if (t == null || countdown >= 0 || postLaunch > 0) return;
        if (fueling > 0) {
            fueling--;
            Vec3d c = center();
            if (fueling % 40 == 0) Fx.soundAround(world, c, ModSounds.FUEL_PUMP, 24, 0.7f, 1.0f);
            if (fueling % 4 == 0) {
                Random r = world.getRandom();
                Fx.particles(world, ParticleTypes.CLOUD, c.x + r.nextGaussian() * 0.4, c.y + 1.0 + r.nextDouble() * t.segments, c.z + r.nextGaussian() * 0.4,
                        0, 0, 0.02, 0, 1.0, 48, false);
            }
            if (fueling == 0) {
                fuel = t.fuel;
                Fx.soundAround(world, c, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, 24, 0.8f, 0.7f);
            }
            markDirty();
            return;
        }
        if (fueled() || world.getTime() % 40 != Math.floorMod(getPos().hashCode(), 40)) return;
        int need = t.fuel - fuel;
        FuelTankBlockEntity tank = findTank(world, need);
        if (tank != null && tank.take(need)) {
            fuelingTotal = Math.max(20, t.fuelTicks);
            fueling = fuelingTotal;
            markDirty();
        }
    }

    private FuelTankBlockEntity findTank(ServerWorld world, int need) {
        BlockPos p = getPos();
        for (BlockPos q : BlockPos.iterate(p.add(-TANK_REACH, -1, -TANK_REACH), p.add(TANK_REACH, 2, TANK_REACH))) {
            if (world.getBlockEntity(q) instanceof FuelTankBlockEntity tank && tank.fuel() >= need) return tank;
        }
        return null;
    }

    // ------------------------------------------------------------------ silo

    /** Client: countdown when last synced, and the world time of that sync (for the clamps and the umbilical arm). */
    public int clientCountdown = -1;
    public long clientSyncTime = -1L;

    /** Client: ticks left before lift-off, or -1. */
    public float clientTicksLeft(float partialTick) {
        if (clientCountdown < 0) return -1.0f;
        if (world == null || clientSyncTime < 0) return clientCountdown;
        return Math.max(0.0f, clientCountdown - (world.getTime() - clientSyncTime + partialTick));
    }

    /** The launch control's voice is heard this far from the pad. */
    public static final double VOICE_RANGE = 120.0;
    private boolean siloDoors;

    /** T-10: power up, the voice starts the sequence and the silo doors open. */
    private void beginSequence(ServerWorld world) {
        // Realistic launch control: relays and contactors closing, power coming up.
        Fx.soundAround(world, center(), ModSounds.PAD_RELAY, 48, 0.9f, 1.0f);
        siloDoors = setHatches(world, true);
        syncClients();
        com.ballisticops.util.RadarVoice.sayAt(world, center().add(0, 1, 0), 0, com.ballisticops.util.RadarVoice.SEQUENCE, VOICE_RANGE);
    }

    /** 0.6: the last ten seconds, like the real thing: voice, steam, sparks of the igniters, the ground shaking. */
    private void cinematic(ServerWorld world, Vec3d c, MissileTier t) {
        Vec3d mouth = c.add(0, 1, 0);
        if (countdown == COUNTDOWN_TICKS - 60 && siloDoors) {
            com.ballisticops.util.RadarVoice.sayAt(world, mouth, 0, com.ballisticops.util.RadarVoice.HATCH, VOICE_RANGE);
        }
        if (countdown % 20 == 0 && countdown >= 20 && countdown <= 100) {
            int n = countdown / 20;
            com.ballisticops.util.RadarVoice.sayAt(world, mouth, 0, com.ballisticops.util.RadarVoice.N5 + (5 - n), VOICE_RANGE);
        }
        if (countdown == 12) {
            com.ballisticops.util.RadarVoice.sayAt(world, mouth, 0, com.ballisticops.util.RadarVoice.LIFTOFF, VOICE_RANGE);
        }
        Random r = world.getRandom();
        if (countdown <= 16 && !t.coldLaunch()) {
            // igniters: showers of sparks and the first tongues of flame under the missile
            Fx.particles(world, ModParticles.SPARK, c.x, c.y + 0.6, c.z, 6, 0.4, 0.1, 0.4, 0.35, 160, true);
            if (countdown <= 6) Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y + 0.5, c.z, 2, 0.3, 0.05, 0.3, 0.05, 192, true);
        }
        if (countdown <= 40 && countdown % 4 == 0) {
            float k = 1.0f - countdown / 40.0f;
            Fx.shakeAround(world, c, 24 + (t.huge() ? 24 : 0), 0.05f + 0.35f * k * k, 6);
        }
        if (countdown <= 30 && countdown % 6 == 0) {
            // loose gravel and dust jumping on the pad
            Fx.particles(world, ParticleTypes.POOF, c.x, c.y + 0.6, c.z, 4, 2.0, 0.1, 2.0, 0.02, 96, false);
        }
    }

    /** Opens / closes the Silo Hatches stacked over the pad (any height up to SILO_DEPTH blocks); true if there are any. */
    private boolean setHatches(ServerWorld world, boolean open) {
        boolean found = false;
        // 0.6 blast hatches (a 5x5 over the pad is the silo door)
        BlockPos p0 = getPos();
        for (int dy = 1; dy <= SILO_DEPTH; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    BlockPos q = p0.add(dx, dy, dz);
                    if (world.getBlockEntity(q) instanceof BlastHatchBlockEntity h && h.covers(p0.getX(), p0.getZ())) {
                        h.setOpen(world, open);
                        found = true;
                    }
                }
            }
        }
        if (open == hatchesOpen) return found;
        hatchesOpen = open;
        BlockPos p = getPos();
        boolean any = false;
        BlockPos.Mutable q = new BlockPos.Mutable();
        for (int dy = 1; dy <= SILO_DEPTH; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    q.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
                    BlockState s = world.getBlockState(q);
                    if (s.isOf(ModBlocks.SILO_HATCH) && s.get(TrapdoorBlock.OPEN) != open) {
                        world.setBlockState(q, s.with(TrapdoorBlock.OPEN, open), Block.NOTIFY_ALL);
                        if (!any) Fx.soundAround(world, Vec3d.ofCenter(q), ModSounds.HATCH_OPEN, 96, 1.0f, open ? 1.0f : 0.85f);
                        any = true;
                    }
                }
            }
        }
        markDirty();
        return found || any;
    }

    // ------------------------------------------------------------------ countdown & launch

    /** A quiet "T-5" in the action bar for people standing at the pad. No titles, no beeps (0.4). */
    private void announce(ServerWorld world, int seconds, MissileTier t) {
        Vec3d c = center();
        Text text = Text.literal("T-" + seconds + "  " + t.shortName).formatted(Formatting.GRAY);
        for (net.minecraft.server.network.ServerPlayerEntity p : world.getPlayers()) {
            if (p.squaredDistanceTo(c.x, c.y, c.z) < 24 * 24) Fx.actionBar(p, text);
        }
    }

    /** Steam venting from the flame trench during the last seconds of the countdown. */
    private void steam(ServerWorld world, Vec3d c, float f) {
        Random r = world.getRandom();
        int n = 1 + (int) (f * 4);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double rad = 1.0 + r.nextDouble() * 1.4;
            Fx.particles(world, ModParticles.SMOKE_LIGHT, c.x + Math.cos(a) * rad, c.y, c.z + Math.sin(a) * rad, 0,
                    Math.cos(a) * 0.5, 0.3 + r.nextDouble() * 0.5, Math.sin(a) * 0.5, 0.15 + f * 0.2, 160, false);
        }
        Fx.particles(world, ParticleTypes.WHITE_SMOKE, c.x, c.y + 0.2, c.z, (int) (4 + 10 * f), 1.4, 0.2, 1.4, 0.04, 128, false);
    }

    private void hurtNearby(ServerWorld world, double radius, float amount, boolean fire) {
        Box box = new Box(getPos()).expand(radius, 3.0, radius);
        DamageSource source = world.getDamageSources().create(ModDamage.STEAM);
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            e.damage(world, source, amount);
            if (fire) e.setOnFireFor(3.0f);
        }
    }

    private void launch(ServerWorld world, MissileTier t) {
        BlockPos pos = getPos();
        for (int i = 1; i <= t.segments; i++) {
            BlockPos p = pos.up(i);
            if (world.getBlockState(p).isOf(ModBlocks.MISSILE_SEGMENT)) {
                world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
            }
        }
        MissileEntity missile = new MissileEntity(ModEntities.typeOf(t), world);
        missile.prepare(new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5), target, route, pos);
        world.spawnEntity(missile);
        lastMissile = missile.getUuid();

        tier = -1;
        fuel = 0;
        postLaunch = POST_LAUNCH_TICKS;
        countdown = -1;
        syncClients();

        Vec3d c = center().add(0, 0.6, 0);
        Random r = world.getRandom();
        float pitch = enginePitch(t);
        if (t.coldLaunch()) {
            // Cold launch: no fire on the pad, the missile is pushed out by gas and lights up in the air.
            postLaunch = POST_LAUNCH_TICKS / 2;
            return;
        }
        // Stage 1: only the booster lights on the pad (the main motor ignites in the air after the pitch-over).
        Fx.soundAround(world, c, ModSounds.BOOSTER_KICK, 380, 1.0f, pitch + 0.1f);
        // Fireball rolling out of the flame trench in every direction.
        int big = t.huge() ? 80 : t.big() ? 60 : 45;
        for (int i = 0; i < big; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double sp = 0.4 + r.nextDouble() * 0.9;
            Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y, c.z, 0, Math.cos(a) * sp, 0.05 + r.nextDouble() * 0.25,
                    Math.sin(a) * sp, 1.0, 320, true);
        }
        for (int i = 0; i < 20; i++) {
            Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y, c.z, 0, r.nextGaussian() * 0.15, 0.5 + r.nextDouble() * 0.9,
                    r.nextGaussian() * 0.15, 1.0, 320, true);
        }
        for (int i = 0; i < 40; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            Fx.particles(world, ModParticles.SMOKE_LIGHT, c.x, c.y, c.z, 0, Math.cos(a), 0.08, Math.sin(a), 0.6 + r.nextDouble() * 0.6, 320, true);
        }
        Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y, c.z, 30, 1.5, 0.3, 1.5, 0.15, 256, true);
        // Ground debris and dust blasted out of the flame trench.
        for (int i = 0; i < 36; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double sp = 0.5 + r.nextDouble() * 0.7;
            Fx.particles(world, ModParticles.DUST_CLOUD, c.x, c.y - 0.2, c.z, 0, Math.cos(a) * sp, 0.04 + r.nextDouble() * 0.06,
                    Math.sin(a) * sp, 1.0, 320, true);
        }
        Fx.shakeAround(world, c, 64, t.huge() ? 0.8f : 0.6f, 35);
        hurtNearby(world, 6.0, 4.0f, true);
    }

    /** Huge billowing launch cloud that spreads across the ground and slowly fades. */
    private void exhaust(ServerWorld world, int age) {
        Random r = world.getRandom();
        Vec3d c = center().add(0, 0.3, 0);
        double f = 1.0 - age / (double) POST_LAUNCH_TICKS;
        if (age < 40) {
            for (int i = 0; i < 4; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y, c.z, 0, Math.cos(a) * 0.6, 0.15, Math.sin(a) * 0.6, 1.0, 200, false);
            }
        }
        if (age % 2 == 0) {
            double a = r.nextDouble() * Math.PI * 2;
            Fx.particles(world, ModParticles.SMOKE_LIGHT, c.x + Math.cos(a), c.y, c.z + Math.sin(a), 0,
                    Math.cos(a), 0.05 + r.nextDouble() * 0.08, Math.sin(a), 0.4 + r.nextDouble() * 0.5 * f, 240, false);
        }
        if (age < 60 && age % 10 == 0) hurtNearby(world, 6.5, 3.0f, true);
    }
}
