package com.ballisticops.block;

import com.ballisticops.registry.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.function.Supplier;

/**
 * Freshly scorched ground: burns whoever walks on it and cools down after ~30 seconds,
 * turning into the normal scorched block (sometimes leaving a layer of ash on top).
 */
public class HotScorchedBlock extends Block {
    private final Supplier<Block> cooled;

    public HotScorchedBlock(Settings settings, Supplier<Block> cooled) {
        super(settings);
        this.cooled = cooled;
    }

    @Override
    protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        // Rain cools the ground twice as fast.
        int delay = world.hasRain(pos.up()) ? 260 + world.getRandom().nextInt(80) : 560 + world.getRandom().nextInt(120);
        world.scheduleBlockTick(pos, this, delay);
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        world.setBlockState(pos, cooled.get().getDefaultState(), Block.NOTIFY_ALL);
        BlockPos up = pos.up();
        if (random.nextFloat() < 0.35f && world.getBlockState(up).isAir()) {
            world.setBlockState(up, ModBlocks.ASH_LAYER.getDefaultState(), Block.NOTIFY_ALL);
        }
    }

    @Override
    public void onSteppedOn(World world, BlockPos pos, BlockState state, Entity entity) {
        if (world instanceof ServerWorld sw && entity instanceof LivingEntity living && !entity.bypassesSteppingEffects()) {
            living.damage(sw, world.getDamageSources().hotFloor(), 1.0f);
            if (world.getRandom().nextFloat() < 0.15f) living.setOnFireFor(2.0f);
        }
        super.onSteppedOn(world, pos, state, entity);
    }
}
