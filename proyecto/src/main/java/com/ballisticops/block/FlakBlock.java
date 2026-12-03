package com.ballisticops.block;

import com.ballisticops.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Anti-aircraft gun (0.6: manned by a player, right click to take it). Drawn by GeckoLib. */
public class FlakBlock extends BlockWithEntity {
    public static final MapCodec<FlakBlock> CODEC = createCodec(FlakBlock::new);
    private static final VoxelShape SHAPE = Block.createCuboidShape(0, 0, 0, 16, 12, 16);

    public FlakBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.INVISIBLE;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    protected net.minecraft.util.ActionResult onUse(BlockState state, World world, BlockPos pos, net.minecraft.entity.player.PlayerEntity player,
                                                    net.minecraft.util.hit.BlockHitResult hit) {
        if (world instanceof ServerWorld sw && player instanceof net.minecraft.server.network.ServerPlayerEntity sp
                && world.getBlockEntity(pos) instanceof FlakBlockEntity be && !player.hasVehicle()) {
            be.man(sw, sp);
        }
        return net.minecraft.util.ActionResult.SUCCESS;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new FlakBlockEntity(pos, state);
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);
        if (placer != null && world.getBlockEntity(pos) instanceof FlakBlockEntity be) be.setOwner(placer.getUuid());
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world instanceof ServerWorld
                ? validateTicker(type, ModBlockEntities.FLAK, FlakBlockEntity::serverTick)
                : validateTicker(type, ModBlockEntities.FLAK, FlakBlockEntity::clientTick);
    }
}
