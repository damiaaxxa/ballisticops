package com.ballisticops.block;

import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModItems;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.manager.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.6: state of a blast hatch (kept by its core block). The leaves take longer to swing the bigger the hatch
 * (a 5x5 silo door: 5 seconds of machinery); the square stays solid until they are fully up, and turns solid
 * again only once they are fully down.
 */
public class BlastHatchBlockEntity extends BlockEntity implements GeoBlockEntity {
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private boolean open;
    private boolean powered;
    /** 0 = closed, 1 = fully open. */
    private float progress;
    // client
    public float clientProgress;
    public float lastClientProgress;

    public BlastHatchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BLAST_HATCH, pos, state);
    }

    public int size() {
        return getCachedState().getBlock() instanceof BlastHatchBlock b ? b.size : 1;
    }

    public Item item() {
        return switch (size()) {
            case 2 -> ModItems.BLAST_HATCH_2;
            case 3 -> ModItems.BLAST_HATCH_3;
            case 4 -> ModItems.BLAST_HATCH_4;
            case 5 -> ModItems.BLAST_HATCH_5;
            default -> ModItems.BLAST_HATCH_1;
        };
    }

    public boolean isOpen() {
        return open;
    }

    /** Ticks for the leaves to swing all the way. */
    public int travelTicks() {
        return 20 * size();
    }

    // ------------------------------------------------------------------ geometry

    /** Every block of the square, for a hatch of this size with its core at {@code core} facing {@code facing}. */
    public static List<BlockPos> area(BlockPos core, Direction facing, int size) {
        int lo = (size - 1) / 2;
        int hi = size - 1 - lo;
        Direction right = facing.rotateYClockwise();
        List<BlockPos> out = new ArrayList<>(size * size);
        for (int r = -lo; r <= hi; r++) {
            for (int f = -lo; f <= hi; f++) {
                out.add(core.offset(right, r).offset(facing, f));
            }
        }
        return out;
    }

    public List<BlockPos> area() {
        return area(getPos(), getCachedState().get(BlastHatchBlock.FACING), size());
    }

    /** The hatch a part block belongs to (or the core itself). */
    public static BlastHatchBlockEntity coreOf(World world, BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof BlastHatchBlockEntity be) return be;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                BlockPos c = pos.add(dx, 0, dz);
                if (world.getBlockEntity(c) instanceof BlastHatchBlockEntity be && be.area().contains(pos)) return be;
            }
        }
        return null;
    }

    /** True if the hatch covers that column (x, z). */
    public boolean covers(int x, int z) {
        for (BlockPos p : area()) if (p.getX() == x && p.getZ() == z) return true;
        return false;
    }

    // ------------------------------------------------------------------ control

    public void toggle(ServerWorld world) {
        setOpen(world, !open);
    }

    /** Powered anywhere on its square: open; power gone: close. */
    public void redstone(ServerWorld world) {
        boolean p = false;
        for (BlockPos q : area()) {
            if (world.isReceivingRedstonePower(q)) {
                p = true;
                break;
            }
        }
        if (p != powered) {
            powered = p;
            setOpen(world, p);
        }
    }

    public void setOpen(ServerWorld world, boolean o) {
        if (o == open) return;
        open = o;
        Vec3d c = Vec3d.ofCenter(getPos()).add(0.0, 0.5, 0.0);
        int n = size();
        if (n >= 3) {
            Fx.soundAround(world, c, open ? ModSounds.HATCH_MACHINE : ModSounds.HATCH_MACHINE_CLOSE, 64 + n * 16, 1.0f, 1.0f + (5 - n) * 0.06f);
        } else {
            Fx.soundAround(world, c, ModSounds.HATCH_OPEN, 32, 0.8f, open ? 1.15f : 1.0f);
        }
        if (!open) setSolid(world, true);
        sync();
    }

    private void setSolid(ServerWorld world, boolean solid) {
        BlockState core = world.getBlockState(getPos());
        if (core.getBlock() instanceof BlastHatchBlock && core.get(BlastHatchBlock.OPEN) == solid) {
            world.setBlockState(getPos(), core.with(BlastHatchBlock.OPEN, !solid), Block.NOTIFY_LISTENERS);
        }
        for (BlockPos q : area()) {
            BlockState s = world.getBlockState(q);
            if (s.isOf(ModBlocks.BLAST_HATCH_PART) && s.get(BlastHatchPartBlock.OPEN) == solid) {
                world.setBlockState(q, s.with(BlastHatchPartBlock.OPEN, !solid), Block.NOTIFY_LISTENERS);
            }
        }
    }

    /** Breaking any block of the hatch takes the whole hatch down (and gives it back). */
    public void dismantle(ServerWorld world, BlockPos broken, PlayerEntity player) {
        List<BlockPos> area = area();
        for (BlockPos q : area) {
            if (q.equals(broken)) continue;
            BlockState s = world.getBlockState(q);
            if (s.isOf(ModBlocks.BLAST_HATCH_PART) || s.getBlock() instanceof BlastHatchBlock) {
                world.setBlockState(q, net.minecraft.block.Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL | Block.SKIP_DROPS);
            }
        }
        if (player == null || !player.isCreative()) {
            Vec3d c = Vec3d.ofCenter(getPos());
            world.spawnEntity(new ItemEntity(world, c.x, c.y, c.z, new ItemStack(item())));
        }
    }

    // ------------------------------------------------------------------ ticking

    public static void serverTick(World world, BlockPos pos, BlockState state, BlastHatchBlockEntity be) {
        if (!(world instanceof ServerWorld sw)) return;
        float step = 1.0f / be.travelTicks();
        float before = be.progress;
        be.progress = Math.max(0.0f, Math.min(1.0f, be.progress + (be.open ? step : -step)));
        if (be.progress == before) return;
        if (be.open && be.progress >= 1.0f) {
            be.setSolid(sw, false);
            if (be.size() >= 3) Fx.soundAround(sw, Vec3d.ofCenter(pos), ModSounds.HATCH_OPEN, 64, 1.0f, 0.7f);
        }
        if (!be.open && be.progress <= 0.0f && be.size() >= 3) {
            // the leaves slam shut
            Fx.soundAround(sw, Vec3d.ofCenter(pos), ModSounds.HATCH_OPEN, 64, 1.0f, 0.6f);
            Fx.particles(sw, ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 6 * be.size(), be.size() * 0.4, 0.1,
                    be.size() * 0.4, 0.02, 64, false);
        }
        // machinery: sparks and steam from the hinges while they move
        if (be.size() >= 3 && sw.getRandom().nextInt(4) == 0) {
            List<BlockPos> a = be.area();
            BlockPos q = a.get(sw.getRandom().nextInt(a.size()));
            Fx.particles(sw, ParticleTypes.CLOUD, q.getX() + 0.5, q.getY() + 0.9, q.getZ() + 0.5, 1, 0.3, 0.05, 0.3, 0.01, 48, false);
        }
        be.markDirty();
    }

    public static void clientTick(World world, BlockPos pos, BlockState state, BlastHatchBlockEntity be) {
        be.lastClientProgress = be.clientProgress;
        float step = 1.0f / be.travelTicks();
        be.clientProgress = Math.max(0.0f, Math.min(1.0f, be.clientProgress + (be.open ? step : -step)));
    }

    private void sync() {
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), 3);
    }

    // ------------------------------------------------------------------ save / sync

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        view.putInt("Open", open ? 1 : 0);
        view.putInt("Powered", powered ? 1 : 0);
        view.putFloat("Progress", progress);
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        open = view.getInt("Open", 0) == 1;
        powered = view.getInt("Powered", 0) == 1;
        progress = view.getFloat("Progress", 0.0f);
        if (world == null || !world.isClient()) {
            clientProgress = progress;
            lastClientProgress = progress;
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

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
