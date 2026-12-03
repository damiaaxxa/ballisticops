package com.ballisticops.block;

import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModItems;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Rocket fuel tank. Fill it with Rocket Fuel Canisters; place it next to a launch pad (up to 3 blocks
 * from the pad's edge) and the pad pumps fuel into every missile loaded on it.
 */
public class FuelTankBlock extends BlockWithEntity {
    public static final MapCodec<FuelTankBlock> CODEC = createCodec(FuelTankBlock::new);
    private static final VoxelShape SHAPE = Block.createCuboidShape(1, 0, 1, 15, 16, 15);

    public FuelTankBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.INVISIBLE; // 0.6: drawn by GeckoLib
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new FuelTankBlockEntity(pos, state);
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!stack.isOf(ModItems.FUEL_CANISTER)) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
        if (world instanceof ServerWorld sw && sw.getBlockEntity(pos) instanceof FuelTankBlockEntity tank) {
            if (tank.fuel() >= FuelTankBlockEntity.CAPACITY) {
                Fx.actionBar(player, Text.literal("Fuel tank is full (" + tank.fuel() + "/" + FuelTankBlockEntity.CAPACITY + ")").formatted(Formatting.YELLOW));
            } else {
                tank.add(1);
                stack.decrementUnlessCreative(1, player);
                Fx.soundAround(sw, Vec3d.ofCenter(pos), ModSounds.FUEL_PUMP, 16, 0.6f, 1.3f);
                Fx.actionBar(player, Text.literal("Rocket fuel: " + tank.fuel() + "/" + FuelTankBlockEntity.CAPACITY).formatted(Formatting.GOLD));
            }
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world instanceof ServerWorld sw && sw.getBlockEntity(pos) instanceof FuelTankBlockEntity tank) {
            Fx.actionBar(player, Text.literal("Rocket fuel: " + tank.fuel() + "/" + FuelTankBlockEntity.CAPACITY
                    + "  (right-click with Rocket Fuel Canisters to fill)").formatted(Formatting.GOLD));
        }
        return ActionResult.SUCCESS;
    }
}
