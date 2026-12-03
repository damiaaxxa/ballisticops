package com.ballisticops.block;

import com.ballisticops.item.MissileItem;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModItems;
import com.ballisticops.util.Fx;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Center of the 5x5 launch pad. Holds the missile, the target and the countdown. */
public class LaunchPadCoreBlock extends BlockWithEntity {
    public static final MapCodec<LaunchPadCoreBlock> CODEC = createCodec(LaunchPadCoreBlock::new);
    private static final VoxelShape SHAPE = Block.createCuboidShape(0, 0, 0, 16, 6, 16);

    public LaunchPadCoreBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.INVISIBLE; // 0.6: drawn by GeckoLib
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new LaunchPadBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world instanceof ServerWorld ? validateTicker(type, ModBlockEntities.LAUNCH_PAD, LaunchPadBlockEntity::serverTick) : null;
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        return useWithItem(stack, world, pos, player);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        return showStatus(world, pos, player);
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (world instanceof ServerWorld sw) LaunchPadHelper.destroyStructure(sw, pos, pos, !player.isCreative());
        return super.onBreak(world, pos, state, player);
    }

    public static ActionResult useWithItem(ItemStack stack, World world, BlockPos core, PlayerEntity player) {
        if (stack.getItem() instanceof MissileItem missile) {
            if (world instanceof ServerWorld sw) LaunchPadHelper.loadMissile(sw, core, missile.tier, player, stack);
            return ActionResult.SUCCESS;
        }
        if (stack.isOf(ModItems.SIGNAL_LINKER)) return LinkHelper.use(world, core, player, stack);
        return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
    }

    public static ActionResult showStatus(World world, BlockPos core, PlayerEntity player) {
        if (world instanceof ServerWorld sw && sw.getBlockEntity(core) instanceof LaunchPadBlockEntity be) {
            Fx.actionBar(player, be.describe());
        }
        return ActionResult.SUCCESS;
    }
}
