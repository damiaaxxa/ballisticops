package com.ballisticops.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.block.WireOrientation;
import org.jetbrains.annotations.Nullable;

/** 0.6: the rest of a blast hatch's square. Invisible (the core draws the leaves); passes clicks and redstone to the core. */
public class BlastHatchPartBlock extends Block {
    public static final MapCodec<BlastHatchPartBlock> CODEC = createCodec(BlastHatchPartBlock::new);
    public static final BooleanProperty OPEN = BlastHatchBlock.OPEN;

    public BlastHatchPartBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(OPEN, false));
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(OPEN);
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.INVISIBLE;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return BlastHatchBlock.CLOSED;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(OPEN) ? VoxelShapes.empty() : BlastHatchBlock.CLOSED;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        BlastHatchBlockEntity core = BlastHatchBlockEntity.coreOf(world, pos);
        if (core != null && world instanceof ServerWorld sw) core.toggle(sw);
        return core != null ? ActionResult.SUCCESS : ActionResult.PASS;
    }

    @Override
    protected void neighborUpdate(BlockState state, World world, BlockPos pos, Block sourceBlock, @Nullable WireOrientation wireOrientation,
                                  boolean notify) {
        if (!(world instanceof ServerWorld sw)) return;
        BlastHatchBlockEntity core = BlastHatchBlockEntity.coreOf(world, pos);
        if (core != null) core.redstone(sw);
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (world instanceof ServerWorld sw) {
            BlastHatchBlockEntity core = BlastHatchBlockEntity.coreOf(world, pos);
            if (core != null) core.dismantle(sw, pos, player);
        }
        return super.onBreak(world, pos, state, player);
    }

    @Override
    protected ItemStack getPickStack(WorldView world, BlockPos pos, BlockState state, boolean includeData) {
        BlastHatchBlockEntity core = world instanceof World w ? BlastHatchBlockEntity.coreOf(w, pos) : null;
        return core != null ? new ItemStack(core.item()) : ItemStack.EMPTY;
    }
}
