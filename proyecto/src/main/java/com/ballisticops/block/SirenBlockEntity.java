package com.ballisticops.block;

import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class SirenBlockEntity extends BlockEntity implements software.bernie.geckolib.animatable.GeoBlockEntity {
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

    private int activeTicks;
    private int soundTimer;

    public SirenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SIREN, pos, state);
    }

    public void activate(int ticks) {
        activeTicks = Math.max(activeTicks, ticks);
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, SirenBlockEntity be) {
        if (world instanceof ServerWorld sw) be.tick(sw, pos);
    }

    /** 0.6: heard far away, fading slowly with the distance; far off only the deep, muffled wail is left. */
    public static final double RANGE = 640.0;

    private static void wail(ServerWorld world, Vec3d at) {
        for (net.minecraft.server.network.ServerPlayerEntity p : world.getPlayers()) {
            double d = Math.sqrt(p.squaredDistanceTo(at.x, at.y, at.z));
            if (d > RANGE) continue;
            float v = (float) Math.pow(1.0 - d / RANGE, 1.6);
            if (v < 0.02f) continue;
            float near = (float) net.minecraft.util.math.MathHelper.clamp(1.0 - (d - 60.0) / 140.0, 0.0, 1.0);
            if (near > 0.02f) Fx.soundFrom(p, ModSounds.SIREN, at, v * near, 1.0f);
            if (near < 0.98f) Fx.soundFrom(p, ModSounds.SIREN_FAR, at, v * (1.0f - near * 0.7f), 1.0f);
        }
    }

    private void tick(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!state.contains(SirenBlock.ACTIVE)) return;
        if (com.ballisticops.missile.Emp.disabled(world, pos)) activeTicks = 0;
        if (activeTicks > 0) {
            if (soundTimer <= 0) {
                wail(world, Vec3d.ofCenter(pos).add(0.0, 1.0, 0.0));
                soundTimer = 118;
            }
            soundTimer--;
            activeTicks--;
            if (!state.get(SirenBlock.ACTIVE)) world.setBlockState(pos, state.with(SirenBlock.ACTIVE, true), Block.NOTIFY_ALL);
        } else if (state.get(SirenBlock.ACTIVE)) {
            soundTimer = 0;
            world.setBlockState(pos, state.with(SirenBlock.ACTIVE, false), Block.NOTIFY_ALL);
        }
    }
}
