package com.ballisticops.block;

import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModItems;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class LaunchPadHelper {
    private LaunchPadHelper() {
    }

    public static boolean canPlace(World world, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!world.getBlockState(center.add(dx, 0, dz)).isReplaceable()) return false;
            }
        }
        return true;
    }

    public static void place(ServerWorld world, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockState state = (dx == 0 && dz == 0)
                        ? ModBlocks.LAUNCH_PAD_CORE.getDefaultState()
                        : ModBlocks.LAUNCH_PAD_FRAME.getDefaultState()
                        .with(LaunchPadFrameBlock.OX, dx + 2)
                        .with(LaunchPadFrameBlock.OZ, dz + 2);
                world.setBlockState(center.add(dx, 0, dz), state, Block.NOTIFY_ALL);
            }
        }
    }

    /** Breaking any piece removes the whole 5x5 pad (and drops the missile + pad item). */
    public static void destroyStructure(ServerWorld world, BlockPos core, BlockPos brokenPos, boolean drop) {
        if (world.getBlockEntity(core) instanceof LaunchPadBlockEntity be) {
            if (be.tier >= 0) unloadMissile(world, core, null, drop);
            be.shutdown(world);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos p = core.add(dx, 0, dz);
                if (p.equals(brokenPos)) continue;
                BlockState s = world.getBlockState(p);
                if (s.isOf(ModBlocks.LAUNCH_PAD_FRAME) || s.isOf(ModBlocks.LAUNCH_PAD_CORE)) {
                    world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
                }
            }
        }
        if (drop) Block.dropStack(world, core, new ItemStack(ModItems.LAUNCH_PAD));
        Fx.soundAround(world, Vec3d.ofCenter(core), SoundEvents.BLOCK_ANVIL_DESTROY, 24, 0.8f, 0.8f);
    }

    public static void loadMissile(ServerWorld world, BlockPos core, MissileTier tier, PlayerEntity player, ItemStack stack) {
        if (!(world.getBlockEntity(core) instanceof LaunchPadBlockEntity be)) return;
        if (be.tier >= 0) {
            Fx.actionBar(player, Text.literal("This launch pad already holds a missile").formatted(Formatting.RED));
            return;
        }
        if (be.countdown >= 0 || be.postLaunch > 0) {
            Fx.actionBar(player, Text.literal("The launch pad is still busy").formatted(Formatting.RED));
            return;
        }
        for (int i = 1; i <= tier.segments; i++) {
            if (!world.getBlockState(core.up(i)).isReplaceable()) {
                Fx.actionBar(player, Text.literal("The " + tier.displayName + " needs " + tier.segments
                        + " free blocks above the pad").formatted(Formatting.RED));
                return;
            }
        }
        for (int i = 0; i < tier.segments; i++) {
            world.setBlockState(core.up(i + 1), ModBlocks.MISSILE_SEGMENT.getDefaultState()
                    .with(MissileSegmentBlock.KIND, tier.renderKind)
                    .with(MissileSegmentBlock.SEG, i), Block.NOTIFY_ALL);
        }
        be.tier = tier.ordinal();
        be.resetFuel();
        be.markDirty();
        stack.decrementUnlessCreative(1, player);
        Fx.soundAround(world, Vec3d.ofCenter(core), ModSounds.MISSILE_LOAD, 32, 1.0f, 1.0f);
        Fx.actionBar(player, Text.literal(tier.displayName + " loaded. It needs " + tier.fuel
                + " fuel from a Fuel Tank next to the pad. Link the pad to a Laptop to launch it.").formatted(Formatting.GREEN));
    }

    public static void unloadMissile(ServerWorld world, BlockPos core, BlockPos skip, boolean drop) {
        LaunchPadBlockEntity be = world.getBlockEntity(core) instanceof LaunchPadBlockEntity p ? p : null;
        MissileTier tier = be != null ? MissileTier.byIndex(be.tier) : null;
        for (int i = 1; i <= 8; i++) {
            BlockPos p = core.up(i);
            if (p.equals(skip)) continue;
            if (world.getBlockState(p).isOf(ModBlocks.MISSILE_SEGMENT)) {
                world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
            }
        }
        if (be != null) {
            be.abortCountdown(world);
            be.tier = -1;
            be.resetFuel();
            be.markDirty();
        }
        if (drop && tier != null) Block.dropStack(world, core.up(), new ItemStack(ModItems.missileFor(tier)));
    }
}
