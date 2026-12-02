package com.ballisticops.block;

import com.ballisticops.missile.InterceptorEntity;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Air defense. Standalone it watches 48 blocks around itself. Linked to radars it engages
 * anything they see (up to 192 blocks away), and goes to STANDBY when all its radars are off,
 * so you can open a safe corridor for your own missiles from the laptop.
 */
public class DefenseBlockEntity extends BlockEntity {
    public static final int MAX_AMMO = 8;
    public static final int SENSOR_RANGE = 48;
    public static final int ENGAGE_RANGE = 192;

    private int ammo;
    private int cooldown;
    private final List<BlockPos> radars = new ArrayList<>();
    private final Map<UUID, Long> offered = new HashMap<>();
    private final Map<UUID, Long> engaged = new HashMap<>();

    public DefenseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DEFENSE, pos, state);
    }

    public void offerTargets(List<UUID> ids, long now) {
        for (UUID id : ids) offered.put(id, now);
    }

    public boolean addRadar(BlockPos p) {
        BlockPos r = p.toImmutable();
        if (radars.contains(r)) return false;
        radars.add(r);
        markDirty();
        return true;
    }

    public void loadAmmo(ServerWorld world, PlayerEntity player, ItemStack stack) {
        int add = Math.min(stack.getCount(), MAX_AMMO - ammo);
        if (add <= 0) {
            Fx.actionBar(player, Text.literal("Launcher is full (" + MAX_AMMO + "/" + MAX_AMMO + ")").formatted(Formatting.YELLOW));
            return;
        }
        ammo += add;
        stack.decrementUnlessCreative(add, player);
        markDirty();
        Fx.soundAround(world, Vec3d.ofCenter(getPos()), ModSounds.MISSILE_LOAD, 24, 0.8f, 1.4f);
        Fx.actionBar(player, Text.literal("Interceptors loaded: " + ammo + "/" + MAX_AMMO).formatted(Formatting.GREEN));
    }

    private boolean isActive(ServerWorld world) {
        if (radars.isEmpty()) return true;
        for (BlockPos r : radars) {
            if (world.getBlockEntity(r) instanceof RadarBlockEntity rb && rb.isEnabled()) return true;
        }
        return false;
    }

    public Text statusText(ServerWorld world) {
        String mode = radars.isEmpty() ? "standalone (48 m)" : radars.size() + " radar(s)";
        boolean active = isActive(world);
        return Text.literal("Interceptors: " + ammo + "/" + MAX_AMMO + " | " + mode + " | " + (active ? "ACTIVE" : "STANDBY"))
                .formatted(active ? Formatting.GREEN : Formatting.GRAY);
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        view.putInt("ammo", ammo);
        view.put("radars", BlockPos.CODEC.listOf(), new ArrayList<>(radars));
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        ammo = view.getInt("ammo", 0);
        radars.clear();
        view.read("radars", BlockPos.CODEC.listOf()).ifPresent(radars::addAll);
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, DefenseBlockEntity be) {
        if (world instanceof ServerWorld sw) be.tick(sw);
    }

    private void tick(ServerWorld world) {
        if (cooldown > 0) cooldown--;
        long now = world.getTime();
        if (now % 4 != 0) return;
        offered.values().removeIf(t -> now - t > 30);
        engaged.values().removeIf(t -> t < now);
        if (ammo <= 0 || cooldown > 0 || !isActive(world) || com.ballisticops.missile.Emp.disabled(world, getPos())) return;

        Vec3d c = Vec3d.ofCenter(getPos()).add(0, 0.9, 0);
        MissileEntity best = null;
        double bestD = Double.MAX_VALUE;
        List<MissileEntity> candidates = new ArrayList<>(world.getEntitiesByClass(MissileEntity.class,
                new Box(getPos()).expand(SENSOR_RANGE), Entity::isAlive));
        for (UUID id : offered.keySet()) {
            if (world.getEntity(id) instanceof MissileEntity m && m.isAlive()) candidates.add(m);
        }
        for (MissileEntity m : candidates) {
            if (engaged.containsKey(m.getUuid()) || m.flightTicks() < 6) continue;
            double d = Math.sqrt(m.squaredDistanceTo(c));
            if (d > ENGAGE_RANGE || d >= bestD) continue;
            best = m;
            bestD = d;
        }
        if (best == null) return;

        InterceptorEntity interceptor = new InterceptorEntity(ModEntities.INTERCEPTOR, world);
        interceptor.launch(c, best.getUuid());
        world.spawnEntity(interceptor);
        ammo--;
        cooldown = 30;
        engaged.put(best.getUuid(), now + 50);
        markDirty();
        Fx.soundAround(world, c, ModSounds.INTERCEPTOR_LAUNCH, 192, 1.0f, 0.95f + world.getRandom().nextFloat() * 0.1f);
        Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y, c.z, 10, 0.4, 0.2, 0.4, 0.05, 192, true);
        Fx.particles(world, ModParticles.SMOKE_LIGHT, c.x, c.y, c.z, 8, 0.8, 0.3, 0.8, 0.05, 192, true);
    }
}
