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

public class SirenBlockEntity extends BlockEntity {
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

    private void tick(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!state.contains(SirenBlock.ACTIVE)) return;
        if (com.ballisticops.missile.Emp.disabled(world, pos)) activeTicks = 0;
        if (activeTicks > 0) {
            if (soundTimer <= 0) {
                Fx.soundAround(world, Vec3d.ofCenter(pos), ModSounds.SIREN, 240, 1.0f, 1.0f);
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
