package com.ballisticops.block;

import com.ballisticops.network.RadarService;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModItems;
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
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

public class RadarBlock extends BlockWithEntity {
    public static final MapCodec<RadarBlock> CODEC = createCodec(s -> new RadarBlock(s, 1));
    private static final VoxelShape SHAPE = Block.createCuboidShape(1, 0, 1, 15, 16, 15);
    public final int tier;

    public RadarBlock(Settings settings, int tier) {
        super(settings);
        this.tier = tier;
    }

    /** Horizontal detection radius in blocks, Mk I to Mk V (0.6: long range, about 20 s of warning or more). */
    public static int rangeFor(int tier) {
        return switch (tier) {
            case 1 -> 600;
            case 2 -> 1000;
            case 3 -> 1500;
            case 4 -> 2200;
            default -> 3000;
        };
    }

    /** Low flyers (cruise, supersonic) hug the ground: they pop up on the scope only this close. */
    public static int lowRangeFor(int tier) {
        return (int) (rangeFor(tier) * 0.18);
    }

    /** MK IV and MK V early warning: they see the flash of a launch this far away. 0 = no early warning. */
    public static int launchRangeFor(int tier) {
        return tier >= 4 ? rangeFor(tier) * 2 : 0;
    }

    /** Interceptor launchers linked to this radar engage up to a quarter of its range. */
    public static int interceptRangeFor(int tier) {
        return rangeFor(tier) / 4;
    }

    /** A better radar guides the interceptors better. */
    public static float hitChanceFor(int tier) {
        return switch (tier) {
            case 1 -> 0.55f;
            case 2 -> 0.65f;
            case 3 -> 0.75f;
            case 4 -> 0.85f;
            default -> 0.92f;
        };
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        // 0.5: drawn by GeckoLib (3D dish that turns)
        return BlockRenderType.INVISIBLE;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new RadarBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world instanceof ServerWorld ? validateTicker(type, ModBlockEntities.RADAR, RadarBlockEntity::serverTick) : null;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world instanceof ServerWorld sw && player instanceof ServerPlayerEntity sp) RadarService.open(sw, pos, sp);
        return ActionResult.SUCCESS;
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (stack.isOf(ModItems.SIGNAL_LINKER)) return LinkHelper.use(world, pos, player, stack);
        return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
    }
}
