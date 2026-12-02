package com.ballisticops.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** The 24 outer pieces of the 5x5 launch pad. OX/OZ store the position inside the 5x5 grid. */
public class LaunchPadFrameBlock extends Block {
    public static final IntProperty OX = IntProperty.of("ox", 0, 4);
    public static final IntProperty OZ = IntProperty.of("oz", 0, 4);
    private static final VoxelShape SLAB = Block.createCuboidShape(0, 0, 0, 16, 4, 16);
    private static final VoxelShape POST = VoxelShapes.union(SLAB, Block.createCuboidShape(5, 4, 5, 11, 25, 11));

    public LaunchPadFrameBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(OX, 0).with(OZ, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(OX, OZ);
    }

    public static boolean isCorner(BlockState s) {
        int x = s.get(OX);
        int z = s.get(OZ);
        return (x == 0 || x == 4) && (z == 0 || z == 4);
    }

    public static BlockPos corePos(BlockPos pos, BlockState state) {
        return pos.add(2 - state.get(OX), 0, 2 - state.get(OZ));
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return isCorner(state) ? POST : SLAB;
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        return LaunchPadCoreBlock.useWithItem(stack, world, corePos(pos, state), player);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        return LaunchPadCoreBlock.showStatus(world, corePos(pos, state), player);
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (world instanceof ServerWorld sw) LaunchPadHelper.destroyStructure(sw, corePos(pos, state), pos, !player.isCreative());
        return super.onBreak(world, pos, state, player);
    }
}
