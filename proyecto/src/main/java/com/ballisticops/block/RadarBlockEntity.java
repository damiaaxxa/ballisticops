package com.ballisticops.block;

import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileKeeper;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.missile.Tracking;
import com.ballisticops.network.RadarBlip;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.ballisticops.util.LinkFx;
import com.ballisticops.util.RadarVoice;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Radar (0.6). Scans the sky for missiles and runs the alert of its base:
 * - long range (MK I 600 to MK V 3000 blocks); low flyers (cruise, supersonic) only show up close, as a dot,
 *   without alarm; MK IV and MK V also see launches far away (early warning);
 * - alert phases with a voice: missile detected, impact in 30 / 20 / 10 seconds, 5-4-3-2-1, missile intercepted,
 *   all clear. The voice is heard about 200 blocks around the radar and its sirens, and on tuned radios;
 * - sirens and interceptor launchers linked to it; per-radar settings (ignore own missiles, only missiles coming
 *   down near the base, voice and sirens on/off).
 */
public class RadarBlockEntity extends BlockEntity implements software.bernie.geckolib.animatable.GeoBlockEntity {
    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache geoCache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(software.bernie.geckolib.animatable.manager.AnimatableManager.ControllerRegistrar controllers) {
        // the dish is turned in code by the renderer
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

    public static final int MAX_DEVICES = 8;
    /** "Near the base": missiles coming down within this distance of the radar. */
    public static final int BASE_RADIUS = 300;

    private boolean enabled = true;
    private boolean voiceOn = true;
    private boolean sirenOn = true;
    private boolean ignoreOwn = true;
    private boolean nearOnly = false;
    private int voice = 0;
    private final List<BlockPos> sirens = new ArrayList<>();
    private final List<BlockPos> defenses = new ArrayList<>();

    private boolean alert;
    private boolean jammed;
    private final List<RadarBlip> blips = new ArrayList<>();
    private final List<UUID> contacts = new ArrayList<>();
    // alert state
    private IntOpenHashSet threats = new IntOpenHashSet();
    private final IntOpenHashSet seen = new IntOpenHashSet();
    private final Int2IntOpenHashMap said = new Int2IntOpenHashMap();
    private final ArrayDeque<long[]> queue = new ArrayDeque<>();
    private long busyUntil;
    private long lastThreat = -100000L;
    private boolean alertRunning;
    private long nowTick;
    private final long[] lastSaid = new long[]{-1000, -1000, -1000, -1000, -1000, -1000, -1000, -1000, -1000, -1000, -1000, -1000,
            -1000, -1000, -1000, -1000};

    public RadarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RADAR, pos, state);
    }

    public int tier() {
        return getCachedState().getBlock() instanceof RadarBlock rb ? rb.tier : 1;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (!on) {
            alert = false;
            jammed = false;
            blips.clear();
            contacts.clear();
            threats.clear();
            seen.clear();
            queue.clear();
            alertRunning = false;
        }
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), 3);
    }

    public boolean isVoiceOn() {
        return voiceOn;
    }

    public void setVoiceOn(boolean on) {
        voiceOn = on;
        if (!on) queue.clear();
        markDirty();
    }

    public boolean isSirenOn() {
        return sirenOn;
    }

    public void setSirenOn(boolean on) {
        sirenOn = on;
        markDirty();
    }

    public boolean ignoresOwn() {
        return ignoreOwn;
    }

    public void setIgnoreOwn(boolean on) {
        ignoreOwn = on;
        markDirty();
    }

    public boolean nearOnly() {
        return nearOnly;
    }

    public void setNearOnly(boolean on) {
        nearOnly = on;
        markDirty();
    }

    public int voice() {
        return voice;
    }

    public void setVoice(int v) {
        voice = Math.floorMod(v, 3);
        markDirty();
    }

    public boolean isAlert() {
        return alert;
    }

    public boolean isJammed() {
        return jammed;
    }

    public List<RadarBlip> blips() {
        return blips;
    }

    public List<BlockPos> sirens() {
        return sirens;
    }

    public List<BlockPos> defenses() {
        return defenses;
    }

    public int addSiren(BlockPos p) {
        return add(sirens, p);
    }

    public int addDefense(BlockPos p) {
        return add(defenses, p);
    }

    private int add(List<BlockPos> list, BlockPos pos) {
        BlockPos p = pos.toImmutable();
        if (list.contains(p)) return -1;
        if (list.size() >= MAX_DEVICES) return -2;
        list.add(p);
        markDirty();
        return list.size() - 1;
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        view.putInt("enabled", enabled ? 1 : 0);
        view.putInt("voiceOn", voiceOn ? 1 : 0);
        view.putInt("sirenOn", sirenOn ? 1 : 0);
        view.putInt("ignoreOwn", ignoreOwn ? 1 : 0);
        view.putInt("nearOnly", nearOnly ? 1 : 0);
        view.putInt("voice", voice);
        view.put("sirens", BlockPos.CODEC.listOf(), new ArrayList<>(sirens));
        view.put("defenses", BlockPos.CODEC.listOf(), new ArrayList<>(defenses));
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        enabled = view.getInt("enabled", 1) == 1;
        voiceOn = view.getInt("voiceOn", 1) == 1;
        sirenOn = view.getInt("sirenOn", 1) == 1;
        ignoreOwn = view.getInt("ignoreOwn", 1) == 1;
        nearOnly = view.getInt("nearOnly", 0) == 1;
        voice = view.getInt("voice", 0);
        sirens.clear();
        defenses.clear();
        view.read("sirens", BlockPos.CODEC.listOf()).ifPresent(sirens::addAll);
        view.read("defenses", BlockPos.CODEC.listOf()).ifPresent(defenses::addAll);
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, RadarBlockEntity be) {
        if (world instanceof ServerWorld sw) be.tick(sw);
    }

    private void tick(ServerWorld world) {
        BlockPos pos = getPos();
        if (com.ballisticops.missile.Emp.disabled(world, pos)) {
            // knocked out by an electromagnetic pulse
            blips.clear();
            alert = false;
            queue.clear();
            return;
        }
        LinkFx.tick(world, pos, sirens, ParticleTypes.WAX_OFF);
        LinkFx.tick(world, pos, defenses, ParticleTypes.GLOW);
        if (!enabled) return;
        long now = world.getTime();
        nowTick = now;
        if (Math.floorMod(now + pos.hashCode(), 10) == 0) scan(world, now);
        if (!jammed && now % 2 == 0) announce(world, now);
    }

    // ------------------------------------------------------------------ scanning

    private void scan(ServerWorld world, long now) {
        BlockPos pos = getPos();
        jammed = Jamming.isJammed(world, pos);
        if (jammed) {
            // A jammed radar only sees noise: no contacts, no sirens, no interceptors.
            blips.clear();
            contacts.clear();
            threats.clear();
            seen.clear();
            queue.clear();
            alert = false;
            return;
        }
        int tier = tier();
        int range = RadarBlock.rangeFor(tier);
        int low = RadarBlock.lowRangeFor(tier);
        int early = RadarBlock.launchRangeFor(tier);
        Vec3d c = Vec3d.ofCenter(pos);
        Vec3d antenna = c.add(0, 1.6, 0);
        blips.clear();
        contacts.clear();
        IntOpenHashSet nowThreats = new IntOpenHashSet();
        IntOpenHashSet nowSeen = new IntOpenHashSet();
        boolean fresh = false;
        boolean launchAlarm = false;
        for (MissileEntity m : MissileKeeper.all(world)) {
            if (!m.isAlive()) continue;
            Vec3d mp = new Vec3d(m.getX(), m.getY(), m.getZ());
            double hd = horizontal(mp, c);
            boolean lowFlyer = lowFlyer(m.getTier());
            boolean inRange = hd <= (lowFlyer ? low : range) && lineOfSight(world, antenna, mp);
            boolean launch = !inRange && !lowFlyer && early > 0 && hd <= early && m.flightTicks() < 240;
            if (!inRange && !launch) continue;
            int kind;
            if (ignoreOwn && own(m, c)) kind = RadarBlip.OWN;
            else if (launch) kind = RadarBlip.LAUNCH;
            else if (lowFlyer) kind = RadarBlip.SILENT;
            else kind = !nearOnly || aimNear(m, c) ? RadarBlip.THREAT : RadarBlip.OTHER;
            Vec3d v = m.getVelocity();
            blips.add(new RadarBlip(m.getId(), mp.x, mp.y, mp.z, (float) v.x, (float) v.z, kind));
            int id = m.getId();
            nowSeen.add(id);
            if (!seen.contains(id)) fresh = true;
            if (inRange) {
                Tracking.markDetected(world, id);
                if (kind != RadarBlip.OWN) contacts.add(m.getUuid());
            }
            if (kind == RadarBlip.THREAT) {
                nowThreats.add(id);
                if (!said(id, RadarVoice.DETECTED)) {
                    mark(id, RadarVoice.DETECTED);
                    enqueue(RadarVoice.DETECTED, id);
                }
            } else if (kind == RadarBlip.LAUNCH && !said(id, RadarVoice.LAUNCH)) {
                mark(id, RadarVoice.LAUNCH);
                enqueue(RadarVoice.LAUNCH, id);
                launchAlarm = true;
            }
        }
        // threats that are gone: shot down?
        for (int id : threats) {
            if (!nowThreats.contains(id) && Tracking.wasIntercepted(world, id)) enqueue(RadarVoice.INTERCEPTED, id);
        }
        threats = nowThreats;
        seen.clear();
        seen.addAll(nowSeen);
        said.keySet().removeIf((int id) -> !nowSeen.contains(id) && !(world.getEntityById(id) instanceof MissileEntity));
        alert = !threats.isEmpty();
        if (alert) {
            alertRunning = true;
            lastThreat = now;
        } else if (alertRunning && now - lastThreat > 200) {
            alertRunning = false;
            enqueue(RadarVoice.CLEAR, -1);
        }

        Vec3d top = c.add(0, 1.0, 0);
        if (launchAlarm && (voiceOn || sirenOn)) {
            RadarVoice.alarm(world, this);
        }
        if (alert && sirenOn) {
            for (BlockPos s : sirens) {
                if (world.getBlockEntity(s) instanceof SirenBlockEntity sb) sb.activate(60);
            }
        }
        if (!contacts.isEmpty()) {
            for (BlockPos d : defenses) {
                if (world.getBlockEntity(d) instanceof DefenseBlockEntity db) db.offerTargets(contacts, now, tier);
            }
        }
        if (fresh) Fx.soundAround(world, top, ModSounds.RADAR_PING, 32, 0.8f, 1.0f);
    }

    private static boolean lowFlyer(MissileTier tier) {
        return tier.profile == MissileTier.Profile.CRUISE || tier == MissileTier.SUPERSONIC;
    }

    /** Ours: launched from a pad of this base. */
    private static boolean own(MissileEntity m, Vec3d c) {
        BlockPos pad = m.launchPad();
        return pad != null && horizontal(Vec3d.ofCenter(pad), c) <= BASE_RADIUS;
    }

    private static boolean aimNear(MissileEntity m, Vec3d c) {
        Vec3d aim = m.aimPoint();
        if (aim == null) {
            BlockPos t = m.target();
            if (t == null) return true;
            aim = Vec3d.ofCenter(t);
        }
        return horizontal(aim, c) <= BASE_RADIUS;
    }

    // ------------------------------------------------------------------ voice alert

    private boolean said(int id, int line) {
        return (said.get(id) & (1 << line)) != 0;
    }

    private void mark(int id, int line) {
        said.put(id, said.get(id) | (1 << line));
    }

    private void enqueue(int line, int id) {
        if (!voiceOn) return;
        // a salvo is announced once, not once per missile
        if (line == RadarVoice.DETECTED || line == RadarVoice.LAUNCH || line == RadarVoice.INTERCEPTED || line == RadarVoice.CLEAR) {
            for (long[] e : queue) if (e[0] == line) return;
            if (line != RadarVoice.CLEAR && nowTick - lastSaid[line] < 160) return;
        }
        queue.add(new long[]{line, id});
    }

    /** The phases of the alert follow the threat that will hit first. */
    private void announce(ServerWorld world, long now) {
        MissileEntity lead = null;
        int leadEta = Integer.MAX_VALUE;
        for (int id : threats) {
            if (world.getEntityById(id) instanceof MissileEntity m && m.isAlive()) {
                int eta = m.eta();
                if (eta >= 0 && eta < leadEta) {
                    lead = m;
                    leadEta = eta;
                }
            }
        }
        if (lead != null) {
            int id = lead.getId();
            int s = (leadEta + 19) / 20;
            if (s >= 1 && s <= 5) {
                int line = RadarVoice.N5 + (5 - s);
                if (!said(id, line)) {
                    for (int l = RadarVoice.IMPACT30; l <= line; l++) mark(id, l);
                    // the countdown is said on time, whatever else was waiting
                    queue.clear();
                    if (voiceOn) say(world, line, now);
                }
            } else if (s <= 10 && s > 5 && !said(id, RadarVoice.IMPACT10)) {
                mark(id, RadarVoice.IMPACT30);
                mark(id, RadarVoice.IMPACT20);
                mark(id, RadarVoice.IMPACT10);
                queue.removeIf(e -> e[0] == RadarVoice.DETECTED);
                enqueue(RadarVoice.IMPACT10, id);
            } else if (s <= 20 && s > 10 && !said(id, RadarVoice.IMPACT20)) {
                mark(id, RadarVoice.IMPACT30);
                mark(id, RadarVoice.IMPACT20);
                enqueue(RadarVoice.IMPACT20, id);
            } else if (s <= 30 && s > 20 && !said(id, RadarVoice.IMPACT30)) {
                mark(id, RadarVoice.IMPACT30);
                enqueue(RadarVoice.IMPACT30, id);
            }
            // tuned radios also get the on-screen warning
            if (s <= 30 && now % 10 == 0) RadarVoice.radioWarning(world, this, leadEta, lead.getTier().shortName);
        }
        if (now < busyUntil || queue.isEmpty()) return;
        long[] e = queue.poll();
        int line = (int) e[0];
        // a time call that is already out of date is dropped
        if (line == RadarVoice.IMPACT30 || line == RadarVoice.IMPACT20 || line == RadarVoice.IMPACT10) {
            if (!(world.getEntityById((int) e[1]) instanceof MissileEntity m) || !m.isAlive()) return;
            int s = (m.eta() + 19) / 20;
            int hi = line == RadarVoice.IMPACT30 ? 30 : line == RadarVoice.IMPACT20 ? 20 : 10;
            if (s > hi + 1 || s <= hi - 8) return;
        }
        say(world, line, now);
    }

    private void say(ServerWorld world, int line, long now) {
        if (line >= 0 && line < lastSaid.length) lastSaid[line] = now;
        RadarVoice.say(world, this, line);
        busyUntil = now + RadarVoice.duration(line) + 4;
    }

    // ------------------------------------------------------------------ line of sight

    /**
     * Radar waves travel in straight lines: a missile hidden behind a hill or mountain (or flying very
     * low behind terrain, like a cruise missile) is not seen. Uses the heightmap of loaded chunks only.
     */
    static boolean lineOfSight(ServerWorld world, Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 12) return true;
        int steps = (int) Math.min(256, len / 4.0);
        for (int i = 2; i < steps - 1; i++) {
            double t = i / (double) steps;
            int x = MathHelper.floor(from.x + dx * t);
            int z = MathHelper.floor(from.z + dz * t);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            double y = from.y + dy * t;
            if (world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) > y + 1.0) return false;
        }
        return true;
    }

    private static double horizontal(Vec3d a, Vec3d c) {
        double dx = a.x - c.x;
        double dz = a.z - c.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
