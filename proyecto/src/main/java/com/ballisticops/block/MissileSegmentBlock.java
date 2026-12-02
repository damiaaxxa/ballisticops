package com.ballisticops.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * One block-tall slice of a missile standing on a launch pad.
 * KIND = missile model (1..13, see MissileTier.renderKind), SEG = height index above the pad (0 = engine).
 * The same block models are reused by the flying missile renderer, so the missile
 * looks identical on the pad and in the air.
 */
public class MissileSegmentBlock extends Block {
    public static final IntProperty KIND = IntProperty.of("kind", 1, 13);
    public static final IntProperty SEG = IntProperty.of("seg", 0, 7);
    private static final VoxelShape THIN = Block.createCuboidShape(3, 0, 3, 13, 16, 13);
    private static final VoxelShape WIDE = Block.createCuboidShape(0, 0, 0, 16, 16, 16);

    public MissileSegmentBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(KIND, 1).with(SEG, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(KIND, SEG);
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        // 0.5: the missile on the pad is drawn as one smooth round model by the pad's renderer
        return BlockRenderType.INVISIBLE;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(KIND) == 3 ? WIDE : THIN;
    }

    private static BlockPos core(BlockPos pos, BlockState state) {
        return pos.down(state.get(SEG) + 1);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        return LaunchPadCoreBlock.showStatus(world, core(pos, state), player);
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (world instanceof ServerWorld sw) LaunchPadHelper.unloadMissile(sw, core(pos, state), pos, !player.isCreative());
        return super.onBreak(world, pos, state, player);
    }
}
