package com.ballisticops.block;

import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.Tracking;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.ballisticops.util.LinkFx;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Scans for missiles; triggers linked sirens, feeds linked interceptor launchers and speaks a warning. */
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
    private boolean enabled = true;
    private boolean voiceOn = true;
    private int voice = 0;
    private final List<BlockPos> sirens = new ArrayList<>();
    private final List<BlockPos> defenses = new ArrayList<>();

    private boolean alert;
    private boolean jammed;
    private long lastVoice = -100000L;
    private final IntOpenHashSet seen = new IntOpenHashSet();
    private final List<Vec3d> blips = new ArrayList<>();
    private final List<UUID> contacts = new ArrayList<>();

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
            seen.clear();
        }
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), 3);
    }

    public boolean isVoiceOn() {
        return voiceOn;
    }

    public void setVoiceOn(boolean on) {
        voiceOn = on;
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

    public List<Vec3d> blips() {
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
        view.putInt("voice", voice);
        view.put("sirens", BlockPos.CODEC.listOf(), new ArrayList<>(sirens));
        view.put("defenses", BlockPos.CODEC.listOf(), new ArrayList<>(defenses));
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        enabled = view.getInt("enabled", 1) == 1;
        voiceOn = view.getInt("voiceOn", 1) == 1;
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
            return;
        }
        LinkFx.tick(world, pos, sirens, ParticleTypes.WAX_OFF);
        LinkFx.tick(world, pos, defenses, ParticleTypes.GLOW);
        if (Math.floorMod(world.getTime() + pos.hashCode(), 10) != 0) return;
        if (!enabled) return;
        jammed = Jamming.isJammed(world, pos);
        if (jammed) {
            // A jammed radar only sees noise: no contacts, no sirens, no interceptors.
            blips.clear();
            contacts.clear();
            seen.clear();
            alert = false;
            return;
        }

        int range = RadarBlock.rangeFor(tier());
        Vec3d c = Vec3d.ofCenter(pos);
        Vec3d antenna = c.add(0, 1.6, 0);
        List<MissileEntity> found = world.getEntitiesByClass(MissileEntity.class, new Box(pos).expand(range, Math.max(range, 512), range),
                m -> m.isAlive() && horizontal(m, c) <= range && lineOfSight(world, antenna, new Vec3d(m.getX(), m.getY(), m.getZ())));
        blips.clear();
        contacts.clear();
        boolean fresh = false;
        IntOpenHashSet now = new IntOpenHashSet();
        for (MissileEntity m : found) {
            Tracking.markDetected(world, m.getId());
            blips.add(new Vec3d(m.getX(), m.getY(), m.getZ()));
            contacts.add(m.getUuid());
            now.add(m.getId());
            if (!seen.contains(m.getId())) fresh = true;
        }
        seen.clear();
        seen.addAll(now);
        alert = !found.isEmpty();
        if (!alert) return;

        for (BlockPos s : sirens) {
            if (world.getBlockEntity(s) instanceof SirenBlockEntity sb) sb.activate(60);
        }
        for (BlockPos d : defenses) {
            if (world.getBlockEntity(d) instanceof DefenseBlockEntity db) db.offerTargets(contacts, world.getTime());
        }
        if (fresh) Fx.soundAround(world, c, ModSounds.RADAR_PING, 32, 0.8f, 1.0f);
        if (voiceOn && (fresh || world.getTime() - lastVoice > 260)) {
            lastVoice = world.getTime();
            Fx.soundAround(world, c, ModSounds.voice(voice), 64, 1.0f, 1.0f);
            for (BlockPos s : sirens) {
                if (world.getBlockEntity(s) instanceof SirenBlockEntity) {
                    Fx.soundAround(world, Vec3d.ofCenter(s), ModSounds.voice(voice), 192, 1.0f, 1.0f);
                }
            }
        }
    }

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

    private static double horizontal(MissileEntity m, Vec3d c) {
        double dx = m.getX() - c.x;
        double dz = m.getZ() - c.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
